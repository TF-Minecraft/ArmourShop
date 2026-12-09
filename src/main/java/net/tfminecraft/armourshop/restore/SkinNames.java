package net.tfminecraft.armourshop.restore;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.tfminecraft.armourshop.ArmourShop;
import net.tfminecraft.armourshop.enums.ArmorType;
import net.tfminecraft.armourshop.loaders.CategoryLoader;
import net.tfminecraft.armourshop.objects.SkinCategory;
import net.tfminecraft.armourshop.objects.SkinSet;

/** Skins with {@code add-name} rename the item; this keeps the item's own name so a reset can give it back. */
public final class SkinNames {
	private SkinNames() {
	}

	static NamespacedKey key() {
		return new NamespacedKey(ArmourShop.plugin, "original_name");
	}

	/** On a renaming skin: the skinned copy keeps the name the item had before its first renaming skin. */
	public static void remember(ItemStack before, ItemStack after) {
		ItemMeta old = before.getItemMeta();
		ItemMeta meta = after.getItemMeta();
		if (old == null || meta == null) {
			return;
		}
		String saved = old.getPersistentDataContainer().get(key(), PersistentDataType.STRING);
		if (saved == null) {
			saved = old.hasDisplayName() ? GsonComponentSerializer.gson().serialize(old.displayName()) : "";
		}
		meta.getPersistentDataContainer().set(key(), PersistentDataType.STRING, saved);
		after.setItemMeta(meta);
	}

	/** Gives the restored copy its own name back when a skin renamed it. Other names (anvil, weapon names) stay. */
	static void restore(ItemStack current, ItemStack restored, DefaultLook.Source source) {
		ItemMeta meta = restored.getItemMeta();
		String saved = meta.getPersistentDataContainer().get(key(), PersistentDataType.STRING);
		if (saved != null) {
			meta.displayName(saved.isEmpty() ? null : GsonComponentSerializer.gson().deserialize(saved));
			meta.getPersistentDataContainer().remove(key());
		} else if (source != DefaultLook.Source.GUN && source != DefaultLook.Source.GEAR && wearsSkinName(current)) {
			// Renamed before names were kept: an MMOItem's own name is its template's.
			ItemStack template = DefaultLook.template(current);
			if (template == null) {
				return;
			}
			ItemMeta own = template.getItemMeta();
			meta.displayName(own.hasDisplayName() ? own.displayName() : null);
		} else {
			return;
		}
		restored.setItemMeta(meta);
	}

	/** The name a renaming skin gives, as the shop writes it. */
	// Skins set legacy display names, so they are compared as legacy text.
	@SuppressWarnings("deprecation")
	static boolean wearsSkinName(ItemStack item) {
		ItemMeta meta = item.getItemMeta();
		if (!meta.hasDisplayName()) {
			return false;
		}
		String name = meta.getDisplayName();
		for (SkinCategory category : CategoryLoader.get()) {
			for (SkinSet set : category.getSets()) {
				if (set != null && set.addName() && namesMatch(set, name)) {
					return true;
				}
			}
		}
		return false;
	}

	private static boolean namesMatch(SkinSet set, String name) {
		for (ArmorType type : ArmorType.values()) {
			if (set.getPiece(type) != null && name.equals(set.getFormattedPieceName(type))) {
				return true;
			}
		}
		return false;
	}
}
