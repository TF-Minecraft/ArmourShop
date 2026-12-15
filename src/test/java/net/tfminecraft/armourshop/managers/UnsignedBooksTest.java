package net.tfminecraft.armourshop.managers;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.event.EventException;
import org.bukkit.event.EventPriority;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.plugin.EventExecutor;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import eu.asangarin.mir.api.event.MIRReplaceEvent;
import net.kyori.adventure.text.Component;
import net.tfminecraft.tlibs.TLibs;
import net.tfminecraft.tlibs.armour.MmoItemTagPreserver;
import net.tfminecraft.tlibs.objects.api.ItemAPI;
import net.tfminecraft.tlibs.objects.api.subapi.ItemCreator;

class UnsignedBooksTest {
	private final ItemCreator creator = mock(ItemCreator.class);
	private final List<MmoItemTagPreserver.SavedTag> identity = List.of(mock(MmoItemTagPreserver.SavedTag.class));
	private MockedStatic<MmoItemTagPreserver> tags;
	private MockedStatic<TLibs> tlibs;
	private ItemStack template;

	@BeforeEach
	void setup() {
		MockBukkit.mock();
		template = new ItemStack(Material.WRITABLE_BOOK);
		template.editMeta(meta -> {
			meta.displayName(Component.text("Book and Quill"));
			meta.lore(List.of(Component.text("Book")));
		});
		tags = mockStatic(MmoItemTagPreserver.class);
		tags.when(() -> MmoItemTagPreserver.snapshot(template)).thenReturn(identity);
		ItemAPI api = mock(ItemAPI.class);
		when(api.getCreator()).thenReturn(creator);
		when(creator.getItemFromPath("m.books.writable_book")).thenReturn(template);
		tlibs = mockStatic(TLibs.class);
		tlibs.when(TLibs::getItemAPI).thenReturn(api);
	}

	@AfterEach
	void close() {
		tlibs.close();
		tags.close();
		MockBukkit.unmock();
	}

	private static ItemStack written(Material type) {
		ItemStack book = new ItemStack(type);
		book.editMeta(BookMeta.class, meta -> meta.setPages("My will"));
		return book;
	}

	private void assertAdopted(ItemStack result) {
		BookMeta meta = (BookMeta) result.getItemMeta();
		assertEquals(List.of("My will"), meta.getPages());
		assertEquals(Component.text("Book and Quill"), meta.displayName());
		assertEquals(List.of(Component.text("Book")), meta.lore());
		tags.verify(() -> MmoItemTagPreserver.restoreMissing(any(), eq(identity)));
	}

	@Test
	void unsignedVanillaBooksGetTheMmoItemsDataAndKeepTheirWriting() {
		ItemStack book = written(Material.WRITABLE_BOOK);
		assertAdopted(UnsignedBooks.adopt(book));
		assertFalse(book.getItemMeta().hasDisplayName());
	}

	@Test
	void ownNameAndLoreWinOverTheTemplates() {
		ItemStack book = written(Material.WRITABLE_BOOK);
		book.editMeta(meta -> {
			meta.displayName(Component.text("Work Log"));
			meta.lore(List.of(Component.text("Skinned")));
		});
		var meta = UnsignedBooks.adopt(book).getItemMeta();
		assertEquals(Component.text("Work Log"), meta.displayName());
		assertEquals(List.of(Component.text("Skinned")), meta.lore());
	}

	@Test
	void signedBooksMmoItemsBooksAndMissingTemplatesAreLeftAlone() {
		ItemStack signed = written(Material.WRITTEN_BOOK);
		assertSame(signed, UnsignedBooks.adopt(signed));
		ItemStack book = written(Material.WRITABLE_BOOK);
		when(creator.getItemFromPath("m.books.writable_book")).thenReturn(null, new ItemStack(Material.DIRT));
		assertSame(book, UnsignedBooks.adopt(book));
		assertSame(book, UnsignedBooks.adopt(book));
		tags.when(() -> MmoItemTagPreserver.hasItemType(book)).thenReturn(true);
		assertSame(book, UnsignedBooks.adopt(book));
		verify(creator, times(2)).getItemFromPath(anyString());
	}

	/** Registers against a fake MIReplacer and returns the handler, or null when none was registered. */
	private EventExecutor register(Plugin plugin, Plugin replacer) {
		PluginManager manager = mock(PluginManager.class);
		when(manager.getPlugin("MIReplacer")).thenReturn(replacer);
		ArgumentCaptor<EventExecutor> handler = ArgumentCaptor.forClass(EventExecutor.class);
		try (var bukkit = mockStatic(Bukkit.class, CALLS_REAL_METHODS)) {
			bukkit.when(Bukkit::getPluginManager).thenReturn(manager);
			BookReplaceListener.register(plugin);
		}
		verify(manager, atMost(1)).registerEvent(eq(MIRReplaceEvent.class), any(), eq(EventPriority.HIGHEST),
			handler.capture(), eq(plugin), eq(true));
		return handler.getAllValues().isEmpty() ? null : handler.getValue();
	}

	@Test
	void replacedBooksKeepTheirWriting() throws Exception {
		EventExecutor handler = register(mock(Plugin.class), mock(Plugin.class));
		var event = new MIRReplaceEvent(written(Material.WRITABLE_BOOK), template);
		handler.execute(null, event);
		assertAdopted(event.getConverted());
	}

	@Test
	void blankBooksAndOtherItemsAreReplacedAsUsual() throws Exception {
		EventExecutor handler = register(mock(Plugin.class), mock(Plugin.class));
		ItemStack coin = new ItemStack(Material.GOLD_NUGGET);
		for (var event : List.of(new MIRReplaceEvent(new ItemStack(Material.WRITABLE_BOOK), template),
			new MIRReplaceEvent(new ItemStack(Material.ENDER_PEARL), coin),
			new MIRReplaceEvent(written(Material.WRITABLE_BOOK), coin))) {
			ItemStack before = event.getConverted();
			handler.execute(null, event);
			assertSame(before, event.getConverted());
		}
		assertThrows(EventException.class, () -> handler.execute(null,
			new MIRReplaceEvent(written(Material.WRITABLE_BOOK), null)));
	}

	@Test
	void missingOrChangedMiReplacerNeverBreaksStartup() {
		assertNull(register(mock(Plugin.class), null));
		Plugin plugin = mock(Plugin.class);
		var logger = mock(java.util.logging.Logger.class);
		when(plugin.getLogger()).thenReturn(logger);
		// A plugin class from a loader that can't see the event stands in for a renamed event.
		Plugin renamed = (Plugin) java.lang.reflect.Proxy.newProxyInstance(
			new ClassLoader(getClass().getClassLoader()) {
				@Override
				protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
					if (name.equals(BookReplaceListener.EVENT)) {
						throw new ClassNotFoundException(name);
					}
					return super.loadClass(name, resolve);
				}
			}, new Class<?>[] {Plugin.class}, (proxy, method, args) -> null);
		assertNull(register(plugin, renamed));
		verify(logger).warning(contains("lose their writing"));
	}
}
