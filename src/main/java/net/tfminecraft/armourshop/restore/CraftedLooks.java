package net.tfminecraft.armourshop.restore;

import org.bukkit.inventory.ItemStack;

import net.tfminecraft.advancedcrafting.loaders.RecipeLoader;
import net.tfminecraft.advancedcrafting.objects.crafting.CraftingRecipe;
import net.tfminecraft.advancedcrafting.objects.data.CraftProvenance;
import net.tfminecraft.advancedcrafting.objects.schemes.ModelScheme;
import net.tfminecraft.advancedcrafting.utils.ModelApplier;
import net.tfminecraft.advancedcrafting.utils.ModelSchemeResolver;

/** A crafted piece's own look: its recipe's model in its main material's scheme. Loaded only with AdvancedCrafting. */
final class CraftedLooks {
	private CraftedLooks() {
	}

	/** The bare piece wearing its craft model, or null when it has no craft record or the scheme has no model. */
	static ItemStack restore(ItemStack item, ItemStack bare) {
		CraftProvenance provenance = CraftProvenance.readFrom(item);
		if (provenance == null) {
			return null;
		}
		CraftingRecipe recipe = RecipeLoader.getByString(provenance.getRecipeId());
		ModelScheme scheme = ModelSchemeResolver.resolve(recipe, provenance.getInputs());
		String path = scheme == null ? null : ModelApplier.modelFor(scheme, recipe);
		return path == null ? null : LookPaths.apply(bare, path);
	}
}
