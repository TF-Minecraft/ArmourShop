package net.tfminecraft.armourshop.managers;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import net.tfminecraft.tlibs.TLibs;
import net.tfminecraft.tlibs.armour.MmoItemTagPreserver;

/**
 * Signed books don't carry the MMOItems data of the Book and Quill they were written in, so
 * unsigning one leaves a vanilla book. Skins refuse those, and MIReplacer swaps them for a blank
 * MMOItems book. Giving the book its MMOItems data back keeps the writing and solves both.
 */
final class UnsignedBooks {
	static final String BOOK_AND_QUILL = "m.books.writable_book";

	private UnsignedBooks() {
	}

	/** The unsigned book as an MMOItems Book and Quill; anything else is returned as it is. */
	static ItemStack adopt(ItemStack book) {
		if (book.getType() != Material.WRITABLE_BOOK || MmoItemTagPreserver.hasItemType(book)) {
			return book;
		}
		ItemStack template = TLibs.getItemAPI().getCreator().getItemFromPath(BOOK_AND_QUILL);
		if (template == null || template.getType() != Material.WRITABLE_BOOK) {
			return book;
		}
		return withIdentity(book, template);
	}

	/** A copy of the book with the template's MMOItems data, and its name and lore where the book has none. */
	static ItemStack withIdentity(ItemStack book, ItemStack template) {
		ItemStack adopted = book.clone();
		MmoItemTagPreserver.restoreMissing(adopted, MmoItemTagPreserver.snapshot(template));
		ItemMeta meta = adopted.getItemMeta();
		ItemMeta look = template.getItemMeta();
		if (!meta.hasDisplayName()) {
			meta.displayName(look.displayName());
		}
		if (!meta.hasLore()) {
			meta.lore(look.lore());
		}
		adopted.setItemMeta(meta);
		return adopted;
	}
}
