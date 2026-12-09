package net.tfminecraft.armourshop.restore;

import java.util.Optional;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;

import de.tr7zw.nbtapi.NBT;
import de.tr7zw.nbtapi.iface.ReadWriteNBT;
import io.lumine.mythic.lib.api.item.NBTItem;
import net.tfminecraft.tlibs.TLibs;
import net.tfminecraft.tlibs.objects.api.subapi.ItemSkinPreserver;

/** Takes a skin off an item and puts a look path ({@code v.<material>[.<model>]} or {@code ia.<ns>:<id>}) on it. */
final class LookPaths {
	private static final String IA_COMPOUND = "itemsadder";

	private LookPaths() {
	}

	/**
	 * A copy without the skin: no {@code ia}/{@code amodel} tags or ItemsAdder identity (rebuilds read
	 * those to put a skin back), no model data and no leather dye. The type stays until a look replaces it.
	 * The {@code itemsadder} compound itself stays: AdvancedCrafting's {@code override_auto_update} in it keeps
	 * ItemsAdder from rebuilding a piece that wears an ItemsAdder look, which would wipe its stats and gems.
	 */
	// The integer model setter clears the whole model data component, strings included.
	@SuppressWarnings("deprecation")
	static ItemStack bare(ItemStack item) {
		ItemStack bare = NBTItem.get(item).removeTag("ia", "amodel").toItem();
		NBT.modify(bare, nbt -> {
			ReadWriteNBT compound = nbt.hasTag(IA_COMPOUND) ? nbt.getCompound(IA_COMPOUND) : null;
			if (compound == null) {
				return;
			}
			compound.removeKey("namespace");
			compound.removeKey("id");
			if (compound.getKeys().isEmpty()) {
				nbt.removeKey(IA_COMPOUND);
			}
		});
		ItemMeta meta = bare.getItemMeta();
		meta.setCustomModelData(null);
		if (meta instanceof LeatherArmorMeta leather) {
			leather.setColor(null);
		}
		bare.setItemMeta(meta);
		return bare;
	}

	/** The bare item wearing the path's look, or null when the path does not resolve. */
	static ItemStack apply(ItemStack bare, String path) {
		if (path == null || path.isBlank()) {
			return null;
		}
		String[] parts = path.trim().split("\\.");
		if (parts[0].equalsIgnoreCase("v")) {
			return vanilla(bare, parts);
		}
		if (!parts[0].equalsIgnoreCase("ia")) {
			return null;
		}
		ItemStack merged = TLibs.getItemAPI().getArmorMerger().merge(bare, Optional.empty(), path.trim());
		// The merge leaves the item untouched (no ia tag) when the ItemsAdder item is unknown.
		return merged != null && NBTItem.get(merged).hasTag("ia") ? merged : null;
	}

	private static ItemStack vanilla(ItemStack bare, String[] parts) {
		Material material = parts.length >= 2 ? Material.matchMaterial(parts[1]) : null;
		if (material == null || material.isAir() || !material.isItem()) {
			return null;
		}
		Integer model = null;
		if (parts.length >= 3) {
			try {
				model = Integer.parseInt(parts[2]);
			} catch (NumberFormatException invalid) {
				return null;
			}
		}
		ItemSkinPreserver.applyAppearance(bare, material, model, null);
		return bare;
	}
}
