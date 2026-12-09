package net.tfminecraft.armourshop.restore;

import org.bukkit.inventory.ItemStack;

import net.tfminecraft.magic.gear.GearModelResolver;
import net.tfminecraft.magic.gear.GearProvenance;
import net.tfminecraft.magic.util.ItemRef;

/** A Magic weapon's own look: the model its parts pick. Loaded only with Magic enabled. */
final class GearLooks {
	private GearLooks() {
	}

	static boolean isGear(ItemStack item) {
		return GearProvenance.isGear(item);
	}

	/** The bare weapon wearing its parts' model, or null when the parts pick none. */
	static ItemStack restore(ItemStack item, ItemStack bare) {
		String path = GearModelResolver.path(GearProvenance.archetypeOf(item), GearProvenance.resolveParts(item));
		return path == null ? null : LookPaths.apply(bare, ItemRef.normalize(path));
	}
}
