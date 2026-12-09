package net.tfminecraft.armourshop.restore;

import java.util.function.Function;

import org.bukkit.Color;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;

import dev.lone.itemsadder.api.CustomStack;
import io.lumine.mythic.lib.api.item.NBTItem;
import net.Indyuce.mmoitems.api.item.mmoitem.LiveMMOItem;
import net.tfminecraft.armourshop.ArmourShop;
import net.tfminecraft.armourshop.Cache;
import net.tfminecraft.armourshop.enums.ArmorType;
import net.tfminecraft.armourshop.loaders.CategoryLoader;
import net.tfminecraft.armourshop.objects.SkinCategory;
import net.tfminecraft.armourshop.objects.SkinSet;
import net.tfminecraft.tlibs.TLibs;
import net.tfminecraft.tlibs.objects.api.subapi.ItemSkinPreserver;

/**
 * The look an item had before any skin. The plugin that made the item decides: a gun's parts pick its design,
 * a Magic weapon's parts its model, a crafted piece its recipe's model in its material's scheme. Pieces
 * without a craft record take their base set's look from the default-look category, and anything else its
 * MMOItems template's look.
 */
public final class DefaultLook {
	/** Where the look came from. */
	public enum Source { GUN, GEAR, CRAFTED, TABLE, TEMPLATE }

	/** A copy of the item wearing its default look. */
	public record Restored(ItemStack item, Source source) {
	}

	/** Builds an MMOItem from its data. MMOItems' builder only loads on a running server, so tests swap it. */
	static Function<NBTItem, ItemStack> builder = nbt -> new LiveMMOItem(nbt).newBuilder().build();

	private DefaultLook() {
	}

	/** The item wearing its default look, or null when that look is unknown. */
	public static Restored of(ItemStack item) {
		if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
			return null;
		}
		try {
			return resolve(item);
		} catch (RuntimeException | LinkageError broken) {
			// A changed AdvancedCrafting/Magic/GunsAndGadgets API must not break the menu: the item is just not offered.
			ArmourShop.plugin.getLogger().warning("[reset] no default look for " + item.getType() + ": " + broken);
			return null;
		}
	}

	private static Restored resolve(ItemStack item) {
		// Guns and Magic weapons always get their look from their parts, never from a template.
		if (enabled("GunsAndGadgets") && GunLooks.isGun(item)) {
			return found(GunLooks.restore(item, LookPaths.bare(item)), Source.GUN);
		}
		if (enabled("Magic") && GearLooks.isGear(item)) {
			// Parts that pick no model leave the weapon in its archetype template's look.
			ItemStack gear = GearLooks.restore(item, LookPaths.bare(item));
			return found(gear != null ? gear : fromTemplate(item), Source.GEAR);
		}
		ItemStack look = enabled("AdvancedCrafting") ? CraftedLooks.restore(item, LookPaths.bare(item)) : null;
		if (look != null) {
			return new Restored(look, Source.CRAFTED);
		}
		look = fromTable(item);
		if (look != null) {
			return new Restored(look, Source.TABLE);
		}
		return found(fromTemplate(item), Source.TEMPLATE);
	}

	private static Restored found(ItemStack look, Source source) {
		return look == null ? null : new Restored(look, source);
	}

	static boolean enabled(String plugin) {
		return ArmourShop.plugin.getServer().getPluginManager().isPluginEnabled(plugin);
	}

	/** The first default-look set whose base set holds this piece. */
	private static ItemStack fromTable(ItemStack item) {
		SkinCategory table = CategoryLoader.getByString(Cache.defaultLookCategory);
		if (table == null) {
			return null;
		}
		for (SkinSet set : table.getSets()) {
			if (set == null || set.getSet() == null) {
				continue;
			}
			for (ArmorType type : ArmorType.values()) {
				String path = set.getPiece(type);
				if (path != null && set.getSet().contains(item, type)) {
					return LookPaths.apply(LookPaths.bare(item), path);
				}
			}
		}
		return null;
	}

	// The integer model getter reads the first model float, as skins and the pack use it.
	@SuppressWarnings("deprecation")
	private static ItemStack fromTemplate(ItemStack item) {
		ItemStack template = template(item);
		if (template == null) {
			return null;
		}
		CustomStack custom = CustomStack.byItemStack(template);
		if (custom != null) {
			return LookPaths.apply(LookPaths.bare(item), "ia." + custom.getNamespacedID());
		}
		ItemMeta meta = template.getItemMeta();
		Integer model = meta.hasCustomModelData() ? meta.getCustomModelData() : null;
		Color colour = meta instanceof LeatherArmorMeta leather ? leather.getColor() : null;
		ItemStack bare = LookPaths.bare(item);
		ItemSkinPreserver.applyAppearance(bare, template.getType(), model, colour);
		return bare;
	}

	/**
	 * The item rebuilt from its own MMOItems data, or null. Its name is the item's own: AdvancedCrafting and
	 * Magic write the material name into that data, while skins only change the display name.
	 */
	static ItemStack rebuild(ItemStack item) {
		if (!enabled("MMOItems")) {
			return null;
		}
		try {
			NBTItem nbt = NBTItem.get(item);
			return nbt.hasType() ? builder.apply(nbt) : null;
		} catch (RuntimeException | LinkageError broken) {
			ArmourShop.plugin.getLogger().warning("[reset] could not rebuild " + item.getType() + ": " + broken);
			return null;
		}
	}

	/** A fresh build of the item's MMOItems template, or null when it is not an MMOItem. */
	static ItemStack template(ItemStack item) {
		if (!enabled("MMOItems")) {
			return null;
		}
		NBTItem nbt = NBTItem.get(item);
		String id = nbt.getString("MMOITEMS_ITEM_ID");
		if (!nbt.hasType() || id == null || id.isBlank()) {
			return null;
		}
		ItemStack template = TLibs.getItemAPI().getCreator().getItemFromPath("m." + nbt.getType() + "." + id);
		return template == null || template.getType().isAir() ? null : template;
	}
}
