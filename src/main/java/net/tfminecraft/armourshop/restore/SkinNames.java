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

	/** The legacy name the renaming skin gave; a different name now means the player renamed the item since. */
	static NamespacedKey skinKey() {
		return new NamespacedKey(ArmourShop.plugin, "skin_name");
	}

	/** On a renaming skin: the skinned copy keeps the name the item had before its first renaming skin. */
	// Skins set legacy display names, so the skin's name is kept as legacy text.
	@SuppressWarnings("deprecation")
	public static void remember(ItemStack before, ItemStack after) {
		ItemMeta old = before.getItemMeta();
		ItemMeta meta = after.getItemMeta();
		if (old == null || meta == null) {
			return;
		}
		String saved = old.getPersistentDataContainer().get(key(), PersistentDataType.STRING);
		String lastSkin = old.getPersistentDataContainer().get(skinKey(), PersistentDataType.STRING);
		if (saved != null && lastSkin != null && !lastSkin.equals(old.hasDisplayName() ? old.getDisplayName() : "")) {
			// Renamed since the last renaming skin (anvil): that name is now the one to give back.
			saved = old.hasDisplayName() ? GsonComponentSerializer.gson().serialize(old.displayName()) : "";
		} else if (saved == null) {
			saved = old.hasDisplayName() ? GsonComponentSerializer.gson().serialize(old.displayName()) : "";
			// Already wearing a skin's name from before names were kept: save its own name, not the skin's.
			boolean gun = DefaultLook.enabled("GunsAndGadgets") && GunLooks.isGun(before);
			ItemMeta own = !gun && wearsSkinName(before) ? ownName(before) : null;
			if (own != null) {
				saved = own.hasDisplayName() ? GsonComponentSerializer.gson().serialize(own.displayName()) : "";
			}
		}
		meta.getPersistentDataContainer().set(key(), PersistentDataType.STRING, saved);
		meta.getPersistentDataContainer().set(skinKey(), PersistentDataType.STRING,
				meta.hasDisplayName() ? meta.getDisplayName() : "");
		after.setItemMeta(meta);
	}

	/**
	 * Gives the restored copy its own name back when a skin renamed it and the player has not renamed it since.
	 * Other names (anvil, weapon names) stay.
	 */
	@SuppressWarnings("deprecation")
	static void restore(ItemStack current, ItemStack restored, DefaultLook.Source source) {
		ItemMeta meta = restored.getItemMeta();
		String saved = meta.getPersistentDataContainer().get(key(), PersistentDataType.STRING);
		if (saved != null) {
			String skinName = meta.getPersistentDataContainer().get(skinKey(), PersistentDataType.STRING);
			String now = meta.hasDisplayName() ? meta.getDisplayName() : "";
			if (skinName == null || skinName.equals(now)) {
				meta.displayName(saved.isEmpty() ? null : GsonComponentSerializer.gson().deserialize(saved));
			}
			meta.getPersistentDataContainer().remove(key());
			meta.getPersistentDataContainer().remove(skinKey());
		} else if (source != DefaultLook.Source.GUN && wearsSkinName(current)) {
			// Renamed before names were kept: the item's own name is in its MMOItems data.
			ItemMeta own = ownName(current);
			if (own == null) {
				return;
			}
			meta.displayName(own.hasDisplayName() ? own.displayName() : null);
		} else {
			return;
		}
		restored.setItemMeta(meta);
	}

	/** The meta of the item rebuilt from its MMOItems data, which carries its own name, or null. */
	private static ItemMeta ownName(ItemStack item) {
		ItemStack own = DefaultLook.rebuild(item);
		return own == null ? null : own.getItemMeta();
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
		// The shop names a piece by its set and slot; /armourshop model apply by the set name alone.
		if (name.equals(set.getName())) {
			return true;
		}
		for (ArmorType type : ArmorType.values()) {
			if (set.getPiece(type) != null && name.equals(set.getFormattedPieceName(type))) {
				return true;
			}
		}
		return false;
	}
}
