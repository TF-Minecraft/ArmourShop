package net.tfminecraft.armourshop.restore;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.gunsandgadgets.GunsAndGadgets;
import net.tfminecraft.gunsandgadgets.guns.GunType;
import net.tfminecraft.gunsandgadgets.guns.data.GunCraftProvenance;
import net.tfminecraft.gunsandgadgets.guns.skins.SkinData;
import net.tfminecraft.gunsandgadgets.guns.skins.SkinResolver;
import net.tfminecraft.gunsandgadgets.guns.skins.SkinState;
import net.tfminecraft.gunsandgadgets.loader.SkinLoader;
import net.tfminecraft.gunsandgadgets.manager.GunManager;
import net.tfminecraft.gunsandgadgets.utils.GunStatRefresher;

/** A gun's own design: the one its parts pick when it is made. Loaded only with GunsAndGadgets enabled. */
final class GunLooks {
	private GunLooks() {
	}

	static boolean isGun(ItemStack item) {
		return GunStatRefresher.isGun(item);
	}

	/** The bare gun wearing the design its parts pick, or null when that design is unknown. */
	static ItemStack restore(ItemStack item, ItemStack bare) {
		GunCraftProvenance provenance = GunCraftProvenance.readFrom(item);
		if (provenance == null) {
			return null;
		}
		GunCraftProvenance.ResolvedParts parts = provenance.resolveStampedParts();
		GunType type = type(item);
		if (!parts.missingIds().isEmpty() || type == null) {
			return null;
		}
		SkinData skin = new SkinResolver(SkinLoader.get()).resolve(type, parts.live());
		if (skin == null) {
			return null;
		}
		GunsAndGadgets plugin = GunsAndGadgets.getInstance();
		ItemMeta meta = bare.getItemMeta();
		meta.getPersistentDataContainer().set(new NamespacedKey(plugin, "skin_id"), PersistentDataType.STRING, skin.getId());
		bare.setItemMeta(meta);
		GunManager guns = plugin.getGunManager();
		// A loaded gun shows its aimed model, and a crossbow gets its charged shot back, as after a reload.
		return guns.loadedBullets(bare) > 0 ? guns.showLoaded(bare, skin) : guns.applyModel(bare, skin, SkinState.CARRY);
	}

	private static GunType type(ItemStack item) {
		String stored = item.getItemMeta().getPersistentDataContainer()
				.get(new NamespacedKey(GunsAndGadgets.getInstance(), "gun_type"), PersistentDataType.STRING);
		try {
			return stored == null ? null : GunType.valueOf(stored);
		} catch (IllegalArgumentException unknown) {
			return null;
		}
	}
}
