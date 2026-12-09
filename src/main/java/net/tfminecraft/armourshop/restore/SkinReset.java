package net.tfminecraft.armourshop.restore;

import java.util.Objects;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import io.lumine.mythic.lib.api.item.NBTItem;

/** Takes a skin off: the item's default look and own name, with everything else it carries kept. */
public final class SkinReset {
	private static final NamespacedKey GUN_SKIN = NamespacedKey.fromString("gunsandgadgets:skin_id");

	private SkinReset() {
	}

	/** The item without its skin, or null when it wears no skin or its default look is unknown. */
	public static ItemStack of(ItemStack item) {
		// Books keep their pages through their own skin listeners; a reset could lose them.
		if (item == null || item.getType().isAir() || item.getItemMeta() instanceof BookMeta) {
			return null;
		}
		DefaultLook.Restored restored = DefaultLook.of(item);
		if (restored == null) {
			return null;
		}
		ItemStack result = restored.item();
		SkinNames.restore(item, result, restored.source());
		return differs(item, result) ? result : null;
	}

	/** Whether the two show a different look or name, or carry different skin tags (dye aside). */
	static boolean differs(ItemStack a, ItemStack b) {
		if (a.getType() != b.getType()) {
			return true;
		}
		ItemMeta first = a.getItemMeta();
		ItemMeta second = b.getItemMeta();
		NBTItem firstTags = NBTItem.get(a);
		NBTItem secondTags = NBTItem.get(b);
		// Dye alone is no skin (players dye leather), so it is not compared; a reset still clears a skin's dye.
		// Forged gun looks differ by model strings, but a gun skin also changes skin_id, compared below.
		return !Objects.equals(model(first), model(second))
				|| !Objects.equals(first.displayName(), second.displayName())
				|| !Objects.equals(gunSkin(first), gunSkin(second))
				|| !Objects.equals(firstTags.getString("ia"), secondTags.getString("ia"))
				|| !Objects.equals(firstTags.getString("amodel"), secondTags.getString("amodel"));
	}

	@SuppressWarnings("deprecation")
	private static Integer model(ItemMeta meta) {
		return meta.hasCustomModelData() ? meta.getCustomModelData() : null;
	}

	private static String gunSkin(ItemMeta meta) {
		return meta.getPersistentDataContainer().get(GUN_SKIN, PersistentDataType.STRING);
	}
}
