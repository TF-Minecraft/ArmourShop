package net.tfminecraft.armourshop.managers;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import io.lumine.mythic.lib.api.item.NBTItem;
import net.tfminecraft.armourshop.ArmourShop;
import net.tfminecraft.armourshop.holder.ResetHolder;
import net.tfminecraft.armourshop.loaders.BaseSetLoader;
import net.tfminecraft.armourshop.objects.ArmorPiece;
import net.tfminecraft.armourshop.objects.BaseSet;
import net.tfminecraft.armourshop.restore.SkinReset;

/** "Reset to Default": lists the player's skinned armour and items; a click gives one its own look back for free. */
public class ResetMenu {
	static final int CAPACITY = 45;
	static final int BACK = 49;

	// Keep the existing legacy text representation used by the other shop menus.
	@SuppressWarnings("deprecation")
	public void open(Player player) {
		ResetHolder holder = new ResetHolder();
		Inventory menu = ArmourShop.plugin.getServer().createInventory(holder, 54, "\u00A77Armourshop Reset");
		ItemStack[] contents = player.getInventory().getContents();
		Set<String> shop = shopPaths();
		for (int slot = 0; slot < contents.length && holder.size() < CAPACITY; slot++) {
			ItemStack item = contents[slot];
			if (item == null || item.getType().isAir() || !inShop(item, shop) || SkinReset.of(item) == null) {
				continue;
			}
			menu.setItem(holder.size(), icon(item));
			holder.add(slot, item.clone());
		}
		if (holder.size() == 0) {
			menu.setItem(22, nothing());
		}
		menu.setItem(BACK, new InventoryManager().createBackButton());
		player.openInventory(menu);
	}

	public void click(Player player, ResetHolder holder, int slot) {
		if (slot == BACK) {
			new InventoryManager().typeView(player);
			player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			return;
		}
		if (slot < 0 || slot >= holder.size()) {
			return;
		}
		int inventorySlot = holder.slot(slot);
		ItemStack current = player.getInventory().getItem(inventorySlot);
		ItemStack reset = current != null && current.isSimilar(holder.original(slot)) ? SkinReset.of(current) : null;
		if (reset == null) {
			player.sendMessage("\u00A7cThat item has changed. Pick it again.");
			player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
			open(player);
			return;
		}
		reset.setAmount(current.getAmount());
		player.getInventory().setItem(inventorySlot, reset);
		player.sendMessage("\u00A7aThe skin is off: it wears its own look again.");
		player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
		open(player);
	}

	/** Every MMOItems path a base set lists ({@code m.<type>.<id>} or a whole type, {@code m.<type>}), lower case. */
	static Set<String> shopPaths() {
		Set<String> paths = new HashSet<>();
		for (BaseSet set : BaseSetLoader.get()) {
			for (ArmorPiece piece : set.getPieces()) {
				paths.add(piece.getPath().toLowerCase(Locale.ROOT));
			}
		}
		return paths;
	}

	/**
	 * Only pieces the shop can skin are offered, so looks other plugins change (food, tools) are left alone.
	 * One NBT read per item instead of a path check per base set entry.
	 */
	static boolean inShop(ItemStack item, Set<String> paths) {
		NBTItem nbt = NBTItem.get(item);
		if (!nbt.hasType()) {
			return false;
		}
		String type = "m." + nbt.getType().toLowerCase(Locale.ROOT);
		return paths.contains(type) || paths.contains(type + "." + nbt.getString("MMOITEMS_ITEM_ID").toLowerCase(Locale.ROOT));
	}

	@SuppressWarnings("deprecation")
	private static ItemStack icon(ItemStack item) {
		ItemStack icon = item.clone();
		ItemMeta meta = icon.getItemMeta();
		List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
		lore.add("");
		lore.add("\u00A7eClick to take the skin off");
		meta.setLore(lore);
		icon.setItemMeta(meta);
		return icon;
	}

	@SuppressWarnings("deprecation")
	private static ItemStack nothing() {
		ItemStack paper = new ItemStack(Material.PAPER);
		ItemMeta meta = paper.getItemMeta();
		meta.setDisplayName("\u00A77Nothing to reset");
		meta.setLore(List.of("\u00A78None of your items wears a skin."));
		paper.setItemMeta(meta);
		return paper;
	}
}
