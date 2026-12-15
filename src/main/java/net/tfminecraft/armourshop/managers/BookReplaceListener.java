package net.tfminecraft.armourshop.managers;

import java.lang.reflect.Method;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.event.Event;
import org.bukkit.event.EventException;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.plugin.Plugin;

/**
 * MIReplacer swaps every vanilla Book and Quill that is picked up, pulled into a hopper or found in
 * a chest for a new, blank MMOItems one. Books with writing keep it. MIReplacer is not published to
 * a Maven repository, so its event is reached by reflection.
 */
public final class BookReplaceListener implements Listener {
	static final String EVENT = "eu.asangarin.mir.api.event.MIRReplaceEvent";

	private final Method getOriginal;
	private final Method getConverted;
	private final Method setConverted;

	private BookReplaceListener(Class<?> event) throws NoSuchMethodException {
		getOriginal = event.getMethod("getOriginal");
		getConverted = event.getMethod("getConverted");
		setConverted = event.getMethod("setConverted", ItemStack.class);
	}

	public static void register(Plugin plugin) {
		Plugin replacer = Bukkit.getPluginManager().getPlugin("MIReplacer");
		if (replacer == null) {
			return;
		}
		try {
			Class<? extends Event> event = Class.forName(EVENT, true, replacer.getClass().getClassLoader())
				.asSubclass(Event.class);
			BookReplaceListener listener = new BookReplaceListener(event);
			Bukkit.getPluginManager().registerEvent(event, listener, EventPriority.HIGHEST,
				(ignored, fired) -> listener.onReplace(fired), plugin, true);
		} catch (ReflectiveOperationException | LinkageError changed) {
			plugin.getLogger().warning("MIReplacer's replace event changed; unsigned vanilla books lose"
				+ " their writing when it converts them: " + changed);
		}
	}

	private void onReplace(Event event) throws EventException {
		try {
			ItemStack original = (ItemStack) getOriginal.invoke(event);
			ItemStack converted = (ItemStack) getConverted.invoke(event);
			if (hasWriting(original) && converted.getType() == Material.WRITABLE_BOOK) {
				setConverted.invoke(event, UnsignedBooks.withIdentity(original, converted));
			}
		} catch (ReflectiveOperationException failure) {
			throw new EventException(failure);
		}
	}

	private static boolean hasWriting(ItemStack item) {
		return item.getType() == Material.WRITABLE_BOOK
			&& item.getItemMeta() instanceof BookMeta book && book.hasPages();
	}
}
