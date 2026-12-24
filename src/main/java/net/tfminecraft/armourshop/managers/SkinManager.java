package net.tfminecraft.armourshop.managers;

import java.util.Optional;
import java.util.Locale;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import dev.lone.itemsadder.api.CustomStack;
import io.lumine.mythic.lib.api.item.ItemTag;
import io.lumine.mythic.lib.api.item.NBTItem;
import net.tfminecraft.tlibs.TLibs;
import net.tfminecraft.tlibs.objects.api.ItemAPI;
import net.tfminecraft.tlibs.objects.api.subapi.ArmorMerger;
import net.tfminecraft.armourshop.ArmourShop;
import net.tfminecraft.armourshop.Texts;
import net.tfminecraft.armourshop.enums.ArmorType;
import net.tfminecraft.armourshop.holder.ASInventoryHolder;
import net.tfminecraft.armourshop.holder.ResetHolder;
import net.tfminecraft.armourshop.restore.SkinNames;
import net.tfminecraft.armourshop.loaders.CategoryLoader;
import net.tfminecraft.armourshop.objects.SkinCategory;
import net.tfminecraft.armourshop.objects.SkinSet;

public class SkinManager implements Listener{
	InventoryManager inv = new InventoryManager();
	ResetMenu resetMenu = new ResetMenu();
	@EventHandler
	public void invenClick(InventoryClickEvent e) {
		if(!(e.getView().getTopInventory().getHolder() instanceof ASInventoryHolder holder)) return;
		e.setCancelled(true);
		if(e.getClickedInventory() != e.getView().getTopInventory()) return;
		if(e.getCurrentItem() == null) return;
		Player p = (Player) e.getWhoClicked();
		switch(holder.getMenu()) {
			case RESET -> resetMenu.click(p, (ResetHolder) holder, e.getSlot());
			case TYPE -> clickType(p, e.getSlot());
			case CATEGORIES -> clickCategory(p, holder, e.getSlot(), e.getCurrentItem());
			case SKINS -> clickSkin(p, holder, e.getSlot(), e.getCurrentItem());
		}
	}

	private void clickType(Player p, int slot) {
		if(slot == InventoryManager.RESET_SLOT) resetMenu.open(p);
		else inv.categoryView(p, slot == 1);
		playClick(p);
	}

	private void clickCategory(Player p, ASInventoryHolder holder, int slot, ItemStack item) {
		if(slot == 53) {
			inv.typeView(p);
			playClick(p);
			return;
		}
		String id = item.getItemMeta().getPersistentDataContainer().get(InventoryManager.key("category"), PersistentDataType.STRING);
		SkinCategory c = id == null ? null : CategoryLoader.getByString(id);
		if(c == null) return;
		inv.skinView(p, c, 0, holder.isItem());
		playClick(p);
	}

	private void clickSkin(Player p, ASInventoryHolder holder, int slot, ItemStack item) {
		SkinCategory c = CategoryLoader.getByString(holder.getCategory());
		// A reload can take the category away while its menu is open.
		if(c == null || item.getType().equals(Material.GRAY_STAINED_GLASS_PANE)) return;
		if(slot == 3 || slot == 5) {
			Integer page = item.getItemMeta().getPersistentDataContainer().get(InventoryManager.key("page"), PersistentDataType.INTEGER);
			if(page == null) return;
			inv.skinView(p, c, slot == 3 ? page-1 : page+1, holder.isItem());
			playClick(p);
		} else if(slot == 4) {
			inv.categoryView(p, holder.isItem());
			playClick(p);
		} else {
			applySkin(p, item);
		}
	}

	private static void playClick(Player p) {
		p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
	}
	
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	private void applySkin(Player p, ItemStack i) {
		ItemMeta m = i.getItemMeta();
		NamespacedKey key = InventoryManager.key("set");
		if(m.getPersistentDataContainer().get(key, PersistentDataType.STRING) == null) {
			return;
		}
		String info = m.getPersistentDataContainer().get(key, PersistentDataType.STRING);
		String[] parts = info.split("\\.", -1);
		if(parts.length != 2) return;
		SkinSet set = CategoryLoader.getByContainsSet(parts[0]);
		if(set == null) return;
		if(set.hasPermission() && !p.hasPermission(set.getPermission())) return;
		ArmorType type;
		try {
			type = ArmorType.valueOf(parts[1].toUpperCase(Locale.ROOT));
		} catch(IllegalArgumentException invalidType) {
			return;
		}
		ItemStack scroll = null;
		if(set.hasScroll()) {
			scroll = findScroll(p, set.getScroll());
			if(scroll == null) {
				Texts.send(p, "skin.scroll-needed");
				p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
				return;
			}
		}
		for(int y = 0; y<p.getInventory().getContents().length;y++) {
			ItemStack item = p.getInventory().getContents()[y];
			if(set.getSet().contains(item, type)) {
				String s = null;
				if(type.equals(ArmorType.HELMET)) {
					s = set.getHelmet();
				} else if(type.equals(ArmorType.CHESTPLATE)) {
					s = set.getChestplate();
				} else if(type.equals(ArmorType.LEGGINGS)) {
					s = set.getLeggings();
				} else if(type.equals(ArmorType.BOOTS)) {
					s = set.getBoots();
				} else if(type.equals(ArmorType.ITEM)){
					s = set.getItem();
				}
				Optional<String> name = Optional.empty();
				if(set.addName()) {
					name = Optional.of(i.getItemMeta().getDisplayName());
				}
				ArmorMerger merger = TLibs.getItemAPI().getArmorMerger();
				ItemStack merged;
				try {
					merged = merger.merge(item.clone(), name, s);
				} catch(Exception ex) {
					ArmourShop.plugin.getLogger().warning("[shop] could not apply skin '" + set.getId() + "': " + ex.getMessage());
					return;
				}
				if(merged == null || merged.getType().isAir()) return;
				// Changing a book's item type wipes its writing. Signed books can match too: /book keeps the unsigned id.
				if(item.getItemMeta() instanceof BookMeta && merged.getType() != item.getType()) continue;
				if(set.addName()) SkinNames.remember(item, merged);
				p.getInventory().setItem(y, merged);
				if(set.hasScroll()) scroll.setAmount(scroll.getAmount()-1);
				p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
				return;
			}
		}
		Texts.send(p, "skin.nothing-fits");
		p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
	}
	
	public ItemStack findScroll(Player p, String scroll) {
		ItemAPI api = TLibs.getItemAPI();
		for(ItemStack i : p.getInventory().getContents()) {
			if(api.getChecker().checkItemWithPath(i, scroll)) {
				return i;
			}
		}
		return null;
	}
	@EventHandler
	public void fixItem(InventoryClickEvent e) {
		ItemStack i = e.getCurrentItem();
		if(i == null) return;
		if(!NBTItem.get(i).hasType()) return;
		if(CustomStack.byItemStack(i) == null) return;
		NBTItem nbt = NBTItem.get(i);
		if(nbt.hasTag("ia")) return;
		CustomStack stack = CustomStack.byItemStack(i);
		nbt.addTag(new ItemTag("ia", stack.getNamespace()+"."+stack.getId()));
		e.setCurrentItem(nbt.toItem());
	}
}
