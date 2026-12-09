package net.tfminecraft.armourshop.restore;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import io.lumine.mythic.lib.api.item.NBTItem;
import java.util.*;
import net.tfminecraft.tlibs.objects.api.subapi.ArmorMerger;
import net.tfminecraft.tlibs.objects.api.subapi.ItemSkinPreserver;
import org.bukkit.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.mockito.MockedStatic;

/**
 * Test doubles for the item boundary: MythicLib NBT tags live in the PDC under "nbt:" (so clones keep them),
 * ArmorMerger puts {@code ia.<ns>:<id>} looks on as a diamond helmet with model 7, and applyAppearance sets
 * type, model and dye like TLibs does.
 */
@SuppressWarnings("deprecation")
public final class RestoreKit implements AutoCloseable {
    public final MockedStatic<NBTItem> nbt = mockStatic(NBTItem.class);
    public final MockedStatic<ItemSkinPreserver> preserver = mockStatic(ItemSkinPreserver.class);
    public final ArmorMerger merger = mock(ArmorMerger.class);

    public RestoreKit() {
        nbt.when(() -> NBTItem.get(any(ItemStack.class))).thenAnswer(call -> wrap(call.getArgument(0)));
        preserver.when(() -> ItemSkinPreserver.applyAppearance(any(), any(), any(), any())).thenAnswer(call -> {
            ItemStack item = call.getArgument(0); item.setType(call.getArgument(1));
            var meta = item.getItemMeta(); Integer model = call.getArgument(2); Color colour = call.getArgument(3);
            if (model != null) meta.setCustomModelData(model);
            if (colour != null) ((LeatherArmorMeta) meta).setColor(colour);
            item.setItemMeta(meta); return null;
        });
        when(merger.merge(any(), any(), anyString())).thenAnswer(call -> {
            ItemStack item = call.getArgument(0); String path = call.getArgument(2);
            if (!path.startsWith("ia.tfmc:")) return item;
            item.setType(Material.DIAMOND_HELMET); var meta = item.getItemMeta(); meta.setCustomModelData(7); item.setItemMeta(meta);
            tag(item, "ia", path.substring(3).replace(':', '.')); return item;
        });
    }

    public static NamespacedKey key(String tag) { return new NamespacedKey("nbt", tag.toLowerCase(Locale.ROOT)); }
    public static ItemStack tag(ItemStack item, String tag, String value) {
        var meta = item.getItemMeta(); meta.getPersistentDataContainer().set(key(tag), PersistentDataType.STRING, value); item.setItemMeta(meta); return item;
    }
    public static String read(ItemStack item, String tag) {
        return item.getItemMeta().getPersistentDataContainer().getOrDefault(key(tag), PersistentDataType.STRING, "");
    }
    public static ItemStack modelled(Material type, Integer model, String name) {
        var item = new ItemStack(type); var meta = item.getItemMeta();
        if (model != null) meta.setCustomModelData(model);
        if (name != null) meta.setDisplayName(name);
        item.setItemMeta(meta); return item;
    }
    public static ItemStack mmo(ItemStack item, String type, String id) { tag(item, "MMOITEMS_ITEM_TYPE", type); return tag(item, "MMOITEMS_ITEM_ID", id); }

    private static NBTItem wrap(ItemStack original) {
        ItemStack[] copy = { original.clone() };
        NBTItem wrapper = mock(NBTItem.class);
        when(wrapper.hasTag(anyString())).thenAnswer(c -> !read(copy[0], c.getArgument(0)).isEmpty());
        when(wrapper.getString(anyString())).thenAnswer(c -> read(copy[0], c.getArgument(0)));
        when(wrapper.hasType()).thenAnswer(c -> !read(copy[0], "MMOITEMS_ITEM_TYPE").isEmpty());
        when(wrapper.getType()).thenAnswer(c -> read(copy[0], "MMOITEMS_ITEM_TYPE"));
        when(wrapper.removeTag(any(String[].class))).thenAnswer(c -> {
            var meta = copy[0].getItemMeta();
            for (Object arg : c.getArguments()) for (String tag : arg instanceof String[] all ? all : new String[] { (String) arg })
                meta.getPersistentDataContainer().remove(key(tag));
            copy[0].setItemMeta(meta); return wrapper;
        });
        when(wrapper.toItem()).thenAnswer(c -> copy[0]);
        return wrapper;
    }

    @Override public void close() { nbt.close(); preserver.close(); }
}
