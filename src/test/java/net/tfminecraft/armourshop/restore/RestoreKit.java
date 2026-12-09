package net.tfminecraft.armourshop.restore;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import de.tr7zw.nbtapi.NBT;
import de.tr7zw.nbtapi.iface.ReadWriteItemNBT;
import de.tr7zw.nbtapi.iface.ReadWriteNBT;
import io.lumine.mythic.lib.api.item.NBTItem;
import java.util.function.Consumer;
import java.util.*;
import net.tfminecraft.tlibs.objects.api.subapi.ArmorMerger;
import net.tfminecraft.tlibs.objects.api.subapi.ItemSkinPreserver;
import org.bukkit.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.mockito.ArgumentMatchers;
import org.mockito.MockedStatic;

/**
 * Test doubles for the item boundary: MythicLib NBT tags live in the PDC under "nbt:" (so clones keep them),
 * ArmorMerger puts {@code ia.<ns>:<id>} looks on as a diamond helmet with model 7, and applyAppearance sets
 * type, model and dye like TLibs does. NBT-API compounds are "nbt:<compound>/<key>" PDC entries.
 */
@SuppressWarnings("deprecation")
public final class RestoreKit implements AutoCloseable {
    public final MockedStatic<NBTItem> nbt = mockStatic(NBTItem.class);
    public final MockedStatic<ItemSkinPreserver> preserver = mockStatic(ItemSkinPreserver.class);
    public final ArmorMerger merger = mock(ArmorMerger.class);
    public final MockedStatic<NBT> compounds = mockStatic(NBT.class);

    public RestoreKit() {
        nbt.when(() -> NBTItem.get(any(ItemStack.class))).thenAnswer(call -> wrap(call.getArgument(0)));
        preserver.when(() -> ItemSkinPreserver.applyAppearance(any(), any(), any(), any())).thenAnswer(call -> {
            ItemStack item = call.getArgument(0); item.setType(call.getArgument(1));
            var meta = item.getItemMeta(); Integer model = call.getArgument(2); Color colour = call.getArgument(3);
            if (model != null) meta.setCustomModelData(model);
            if (colour != null) ((LeatherArmorMeta) meta).setColor(colour);
            item.setItemMeta(meta); return null;
        });
        compounds.when(() -> NBT.modify(any(ItemStack.class), ArgumentMatchers.<Consumer<ReadWriteItemNBT>>any())).thenAnswer(call -> {
            Consumer<ReadWriteItemNBT> edit = call.getArgument(1); edit.accept(root(call.getArgument(0))); return null;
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

    private static Set<String> keys(ItemStack item, String compound) {
        Set<String> found = new HashSet<>();
        for (NamespacedKey key : item.getItemMeta().getPersistentDataContainer().getKeys())
            if (key.getNamespace().equals("nbt") && key.getKey().startsWith(compound + "/")) found.add(key.getKey().substring(compound.length() + 1));
        return found;
    }
    private static void remove(ItemStack item, String compound, Collection<String> names) {
        var meta = item.getItemMeta(); for (String name : names) meta.getPersistentDataContainer().remove(key(compound + "/" + name)); item.setItemMeta(meta);
    }
    private static ReadWriteItemNBT root(ItemStack item) {
        ReadWriteItemNBT root = mock(ReadWriteItemNBT.class);
        when(root.hasTag(anyString())).thenAnswer(c -> !keys(item, c.getArgument(0)).isEmpty());
        doAnswer(c -> { String name = c.getArgument(0); remove(item, name, keys(item, name)); return null; }).when(root).removeKey(anyString());
        when(root.getCompound(anyString())).thenAnswer(c -> {
            String name = c.getArgument(0); ReadWriteNBT compound = mock(ReadWriteNBT.class);
            when(compound.getKeys()).thenAnswer(k -> keys(item, name));
            doAnswer(k -> { remove(item, name, List.of((String) k.getArgument(0))); return null; }).when(compound).removeKey(anyString());
            return compound;
        });
        return root;
    }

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

    @Override public void close() { nbt.close(); preserver.close(); compounds.close(); }
}
