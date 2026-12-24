package net.tfminecraft.armourshop.managers;

import net.tfminecraft.armourshop.Said;
import org.junit.jupiter.api.extension.ExtendWith;
import static net.tfminecraft.armourshop.restore.RestoreKit.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.*;
import net.tfminecraft.armourshop.*;
import net.tfminecraft.armourshop.enums.ArmorType;
import net.tfminecraft.armourshop.holder.ResetHolder;
import net.tfminecraft.armourshop.loaders.*;
import net.tfminecraft.armourshop.objects.*;
import net.tfminecraft.armourshop.restore.RestoreKit;
import net.tfminecraft.tlibs.TLibs;
import net.tfminecraft.tlibs.objects.api.ItemAPI;
import net.tfminecraft.tlibs.objects.api.subapi.ItemCreator;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.junit.jupiter.api.*;
import org.mockbukkit.mockbukkit.*;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.MockedStatic;

@SuppressWarnings("deprecation")
@ExtendWith(Said.class)
class ResetMenuTest {
    private PlayerMock player;
    private ArmourShop previous;
    private RestoreKit kit;
    private MockedStatic<TLibs> tlibs;
    private MockedStatic<CategoryLoader> categoryLoader;
    private MockedStatic<BaseSetLoader> baseLoader;
    private final List<SkinCategory> categories = new ArrayList<>();
    private final InventoryManager menus = new InventoryManager();
    private final SkinManager listener = new SkinManager();

    @BeforeEach void setup() {
        ServerMock server = MockBukkit.mock(); player = server.addPlayer(); previous = ArmourShop.plugin;
        var plugin = mock(ArmourShop.class); when(plugin.getName()).thenReturn("ArmourShop"); when(plugin.namespace()).thenReturn("armourshop");
        when(plugin.getServer()).thenReturn(server); when(plugin.getLogger()).thenReturn(java.util.logging.Logger.getAnonymousLogger()); ArmourShop.plugin = plugin;
        kit = new RestoreKit(); var api = mock(ItemAPI.class); var creator = mock(ItemCreator.class);
        when(api.getArmorMerger()).thenReturn(kit.merger); when(api.getCreator()).thenReturn(creator);
        tlibs = mockStatic(TLibs.class); tlibs.when(TLibs::getItemAPI).thenReturn(api);
        var base = mock(BaseSet.class);
        when(base.contains(any(), any())).thenAnswer(call -> call.getArgument(1) == ArmorType.HELMET && !read(call.getArgument(0), "MMOITEMS_ITEM_TYPE").isEmpty());
        var piece = mock(ArmorPiece.class); when(piece.getPath()).thenReturn("m.ARMORS.LIGHT_CHAINMAIL_HELMET");
        var wholeType = mock(ArmorPiece.class); when(wholeType.getPath()).thenReturn("m.HELMETS");
        when(base.getPieces()).thenReturn(List.of(piece, wholeType));
        baseLoader = mockStatic(BaseSetLoader.class); baseLoader.when(() -> BaseSetLoader.getByString("light iron")).thenReturn(base);
        baseLoader.when(BaseSetLoader::get).thenReturn(List.of(base));
        categoryLoader = mockStatic(CategoryLoader.class); categoryLoader.when(CategoryLoader::get).thenReturn(categories);
        categoryLoader.when(() -> CategoryLoader.getByString(anyString())).thenAnswer(call -> categories.stream().filter(c -> c.getId().equalsIgnoreCase(call.getArgument(0))).findFirst().orElse(null));
        var defaults = category("a_default", null);
        var yaml = new YamlConfiguration(); yaml.set("name", "Light Iron"); yaml.set("set", "light iron"); yaml.set("helmet", "v.chainmail_helmet");
        defaults.addSet(new SkinSet("iron_light", yaml));
        player.openInventory(server.createInventory(null, 9));
    }
    @AfterEach void teardown() {
        categoryLoader.close(); baseLoader.close(); tlibs.close(); kit.close(); ArmourShop.plugin = previous; MockBukkit.unmock();
    }

    private SkinCategory category(String id, String permission) {
        var yaml = new YamlConfiguration(); yaml.set("name", id); yaml.set("item", "icon"); yaml.set("permission", permission);
        var cat = new SkinCategory(id, yaml); categories.add(cat); return cat;
    }
    private static ItemStack helmet(boolean skinned, String... lore) {
        var item = modelled(skinned ? Material.DIAMOND_HELMET : Material.CHAINMAIL_HELMET, skinned ? 7 : null, null);
        if (lore.length > 0) { var meta = item.getItemMeta(); meta.setLore(List.of(lore)); item.setItemMeta(meta); }
        if (skinned) tag(item, "ia", "tfmc.knight_helmet");
        return mmo(item, "ARMORS", "LIGHT_CHAINMAIL_HELMET");
    }
    private Inventory top() { return player.getOpenInventory().getTopInventory(); }
    private void click(int slot) {
        listener.invenClick(new InventoryClickEvent(player.getOpenInventory(), InventoryType.SlotType.CONTAINER, slot, ClickType.LEFT, InventoryAction.PICKUP_ALL));
    }

    @Test void typeMenuOffersTheResetAndTheShopHidesTheDefaultLooks() {
        menus.typeView(player); assertEquals(Material.GRINDSTONE, top().getItem(InventoryManager.RESET_SLOT).getType());
        var defaults = categories.getFirst(); categories.clear();
        category("Restricted", "no"); categories.add(defaults); var medieval = category("Medieval", null);
        menus.categoryView(player, false); // the permission walk skips past the default looks too
        assertEquals("Medieval", top().getItem(0).getItemMeta().getDisplayName()); assertNull(top().getItem(1));
        categories.clear(); categories.add(defaults); categories.add(medieval);
        menus.categoryView(player, false); assertEquals("Medieval", top().getItem(0).getItemMeta().getDisplayName());
    }

    @Test void theResetMenuListsSkinnedShopPiecesAndResetsTheOneClicked() {
        var inventory = player.getInventory();
        inventory.setItem(0, helmet(true)); inventory.setItem(1, helmet(false)); inventory.setItem(2, new ItemStack(Material.STONE));
        inventory.setItem(5, helmet(true, "Knight")); inventory.setItem(6, modelled(Material.DIAMOND_HELMET, 7, null));
        inventory.setItem(7, mmo(helmet(true), "HELMETS", "ANY_HELMET")); inventory.setItem(8, mmo(helmet(true), "SWORDS", "IRON_SWORD"));
        menus.typeView(player); click(InventoryManager.RESET_SLOT);
        assertInstanceOf(ResetHolder.class, top().getHolder());
        assertEquals(Material.DIAMOND_HELMET, top().getItem(0).getType());
        assertEquals("Click to take the skin off", Said.lore(top().getItem(0)).getLast());
        assertEquals("Knight", top().getItem(1).getItemMeta().getLore().getFirst());
        assertNotNull(top().getItem(2), "a whole MMOItems type listed counts"); assertNull(top().getItem(3), "not in any base set"); assertEquals(Material.BARRIER, top().getItem(ResetMenu.BACK).getType());

        click(0);
        assertEquals(Material.CHAINMAIL_HELMET, inventory.getItem(0).getType()); assertEquals("", read(inventory.getItem(0), "ia"));
        assertTrue(Said.next(player).contains("own look again"));
        assertEquals(Material.DIAMOND_HELMET, top().getItem(0).getType()); assertNotNull(top().getItem(1)); assertNull(top().getItem(2), "only the other skinned pieces are left");

        inventory.setItem(7, null); inventory.setItem(5, helmet(false)); click(0);
        assertTrue(Said.next(player).contains("changed"));
        assertEquals(Material.PAPER, top().getItem(22).getType(), "nothing left to reset");
        var holder = (ResetHolder) top().getHolder();
        assertDoesNotThrow(() -> new ResetMenu().click(player, holder, 30)); assertDoesNotThrow(() -> new ResetMenu().click(player, holder, -1));
        click(ResetMenu.BACK); assertEquals("Armourshop Type", Said.plain(player.getOpenInventory().title()));
    }

    @Test void aStackKeepsItsSizeAndAnEmptiedSlotCountsAsChanged() {
        var inventory = player.getInventory(); var stack = helmet(true); stack.setAmount(3); inventory.setItem(4, stack);
        new ResetMenu().open(player); var holder = (ResetHolder) top().getHolder();
        inventory.setItem(4, null); new ResetMenu().click(player, holder, 0); assertTrue(Said.next(player).contains("changed"));
        inventory.setItem(4, stack); new ResetMenu().open(player); click(0);
        assertEquals(3, inventory.getItem(4).getAmount());
    }
}
