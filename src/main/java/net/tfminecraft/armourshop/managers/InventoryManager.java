package net.tfminecraft.armourshop.managers;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.kyori.adventure.text.Component;
import net.tfminecraft.tlibs.TLibs;
import net.tfminecraft.tlibs.objects.api.ItemAPI;
import net.tfminecraft.tlibs.feedback.Arg;
import net.tfminecraft.tlibs.shaded.lang3.text.WordUtils;
import net.tfminecraft.armourshop.ArmourShop;
import net.tfminecraft.armourshop.Cache;
import net.tfminecraft.armourshop.Texts;
import net.tfminecraft.armourshop.enums.ArmorType;
import net.tfminecraft.armourshop.holder.ASInventoryHolder;
import net.tfminecraft.armourshop.holder.ASInventoryHolder.Menu;
import net.tfminecraft.armourshop.loaders.CategoryLoader;
import net.tfminecraft.armourshop.objects.SkinCategory;
import net.tfminecraft.armourshop.objects.SkinSet;
import net.tfminecraft.gunsandgadgets.guns.skins.SkinData;
import net.tfminecraft.gunsandgadgets.guns.skins.SkinState;
import net.tfminecraft.gunsandgadgets.loader.SkinLoader;

public class InventoryManager {

	public void typeView(Player player) {
		Inventory i = ArmourShop.plugin.getServer().createInventory(new ASInventoryHolder(Menu.TYPE, false), 9, Texts.title("menu.shop"));
		i.setItem(0, createArmourItem());
		i.setItem(1, createItemItem());
		i.setItem(RESET_SLOT, createResetItem());
		player.openInventory(i);
	}

	/** The type menu slot of "Reset to Default". */
	public static final int RESET_SLOT = 8;

	/** The default-look category feeds the reset menu instead of being shopped from. */
	static boolean isDefaultLooks(SkinCategory cat) {
		return cat.getId().equalsIgnoreCase(Cache.defaultLookCategory);
	}
	public void categoryView(Player player, boolean item) {
		Inventory i = ArmourShop.plugin.getServer().createInventory(new ASInventoryHolder(Menu.CATEGORIES, item), 54, Texts.title("menu.categories"));
		int c = 0;
		for(int y = 0; y<CategoryLoader.get().size();y++) {
			if(c > 53) break;
			SkinCategory cat = CategoryLoader.get().get(y);
			if(!(cat.isItem() == item) || isDefaultLooks(cat)) continue;
			if(cat.hasPermission()) {
				while(cat.hasPermission() && !player.hasPermission(cat.getPermission())) {
					y++;
					if(y >= CategoryLoader.get().size()) break;
					SkinCategory next = CategoryLoader.get().get(y);
					if(!(next.isItem() == item) || isDefaultLooks(next)) continue;
					cat = next;
				}
			}
			if(!cat.hasPermission()) {
				i.setItem(c, createCategoryItem(cat));
			} else if(player.hasPermission(cat.getPermission())) {
				i.setItem(c, createCategoryItem(cat));
			}
			c++;
		}
		i.setItem(53, createBackButton());
		player.openInventory(i);
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void skinView(Player player, SkinCategory cat, int page, boolean item) {
		Inventory inv = ArmourShop.plugin.getServer().createInventory(new ASInventoryHolder(Menu.SKINS, item, cat.getId()), 54,
				Texts.title("menu.category", Texts.coloured("category", cat.getName())));
		int slot = 0;
		while (slot < 9) {
			ItemStack fill = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
			ItemMeta fm = fill.getItemMeta();
			fm.setDisplayName("\u00A78 ");
			fill.setItemMeta(fm);
			inv.setItem(slot, fill);
			slot++;
		}

		List<Integer> points = item ? Cache.itemPoints : Cache.points;
		// Pack only sets this player can see (no holes from skipped permission / bad base set).
		List<SkinSet> visible = visibleSets(player, cat);
		int pageSize = points.size();
		if (page < 0) {
			page = 0;
		}
		int start = page * pageSize;
		int pointIdx = 0;
		for (int i = start; i < visible.size() && pointIdx < pageSize; i++) {
			SkinSet set = visible.get(i);
			int x = points.get(pointIdx++);
			if (set.hasItem()) {
				ItemStack stack = createSkinItem(set, set.getItem(), ArmorType.ITEM);
				if (stack != null) {
					inv.setItem(x, stack);
				}
				continue;
			}
			if (set.hasHelmet()) {
				ItemStack stack = createSkinItem(set, set.getHelmet(), ArmorType.HELMET);
				if (stack != null) {
					inv.setItem(x, stack);
				}
			}
			if (set.hasChestplate()) {
				ItemStack stack = createSkinItem(set, set.getChestplate(), ArmorType.CHESTPLATE);
				if (stack != null) {
					inv.setItem(x + 1, stack);
				}
			}
			if (set.hasLeggings()) {
				ItemStack stack = createSkinItem(set, set.getLeggings(), ArmorType.LEGGINGS);
				if (stack != null) {
					inv.setItem(x + 2, stack);
				}
			}
			if (set.hasBoots()) {
				ItemStack stack = createSkinItem(set, set.getBoots(), ArmorType.BOOTS);
				if (stack != null) {
					inv.setItem(x + 3, stack);
				}
			}
		}

		inv.setItem(4, createBackButton());
		if (page > 0) {
			inv.setItem(3, getPageItem("mcicons:icon_back_orange", page, Texts.item("menu.previous")));
		}
		if (visible.size() - start > pageSize) {
			inv.setItem(5, getPageItem("mcicons:icon_next_orange", page, Texts.button("next")));
		}
		player.openInventory(inv);
	}

	/**
	 * Sets the player may see in this category: permission OK and base set resolved.
	 * Unresolved sets are logged once per view and omitted so the grid has no holes.
	 */
	private List<SkinSet> visibleSets(Player player, SkinCategory cat) {
		List<SkinSet> visible = new ArrayList<>();
		for (SkinSet set : cat.getSets()) {
			if (set == null) {
				continue;
			}
			if (set.hasPermission() && !player.hasPermission(set.getPermission())) {
				continue;
			}
			if (set.getSet() == null) {
				ArmourShop.plugin.getLogger().warning(
						"[shop] skipping skin '" + set.getId()
								+ "' in category '" + cat.getName()
								+ "': base set unresolved (missing/invalid 'set' in YAML "
								+ "or not present in live base-sets.yml)"
				);
				continue;
			}
			visible.add(set);
		}
		return visible;
	}

	/** The key of a tag on a menu icon. */
	static NamespacedKey key(String tag) {
		return new NamespacedKey(ArmourShop.plugin, tag);
	}

	private static ItemStack typeIcon(Material material, String name, String lore) {
		ItemStack i = new ItemStack(material, 1);
		ItemMeta m = i.getItemMeta();
		m.displayName(Texts.item(name));
		m.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
		List<Component> lines = new ArrayList<>(Texts.lore(lore));
		lines.addAll(Texts.click("menu.view"));
		m.lore(lines);
		i.setItemMeta(m);
		return i;
	}

	public ItemStack createArmourItem(){
		return typeIcon(Material.IRON_CHESTPLATE, "menu.armour", "menu.armour-lore");
	}

	public ItemStack createItemItem(){
		return typeIcon(Material.IRON_SWORD, "menu.items", "menu.items-lore");
	}
	
	public ItemStack createResetItem(){
		return typeIcon(Material.GRINDSTONE, "menu.reset", "menu.reset-lore");
	}

	// The name comes from the category files with section codes.
	@SuppressWarnings("deprecation")
	public ItemStack createCategoryItem(SkinCategory c) {
		ItemAPI api = TLibs.getItemAPI();
		ItemStack i = api.getCreator().getItemFromPath(c.getItem());
		if(i == null) i = new ItemStack(Material.DIRT, 1);
		ItemMeta meta = i.getItemMeta();
		meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
		meta.setDisplayName(c.getName());
		meta.lore(Texts.lore(c.isItem() ? "menu.item-count" : "menu.set-count", Arg.text("count", c.getSets().size())));
		meta.getPersistentDataContainer().set(key("category"), PersistentDataType.STRING, c.getId());
		i.setItemMeta(meta);
		return i;
	}
	
	// The name is what an add-name skin writes on the real item: it must stay exactly this string.
	@SuppressWarnings("deprecation")
	public ItemStack createSkinItem(SkinSet set, String id, ArmorType type) {
		if (set == null || id == null || id.isBlank()) {
			return null;
		}
		if (set.getSet() == null) {
			ArmourShop.plugin.getLogger().warning(
					"[shop] createSkinItem skipped '" + set.getId()
							+ "': base set is null"
			);
			return null;
		}
		ItemStack i = null;
		ItemAPI api = TLibs.getItemAPI();
		String[] path = id.split("\\(", 2);
		if(path[0].equalsIgnoreCase("localmodel")){
			try {
				String info = path[1].replace(")", "");
				i = new ItemStack(Material.valueOf(info.split("\\.")[0].toUpperCase(Locale.ROOT)), 1);
				ItemMeta m = i.getItemMeta();
				m.setCustomModelData(Integer.parseInt(info.split("\\.")[1]));
				i.setItemMeta(m);
			} catch (Exception e) {
				ArmourShop.plugin.getLogger().warning("[shop] invalid local model path: " + id);
				i = new ItemStack(Material.DIRT, 1);
			}
		} else if(path[0].equalsIgnoreCase("gunskin")) {
			String value = path.length > 1 ? path[1].replace(")", "") : "";
			SkinData gunskin = SkinLoader.getByString(value);
			if(gunskin == null) {
				ArmourShop.plugin.getLogger().warning("No gunskin called " + value);
				i = new ItemStack(Material.DIRT, 1);
			} else {
				i = gunskin.parseModel(SkinState.CARRY);
			}
		} else{
			i = api.getCreator().getItemFromPath(id);
		}
		if (i == null || i.getType().isAir()) {
			ArmourShop.plugin.getLogger().warning(
					"[shop] createSkinItem skipped '" + set.getId()
							+ "': could not resolve path '" + id + "'"
			);
			return null;
		}

		ItemMeta meta = i.getItemMeta();
		if (meta == null) {
			ArmourShop.plugin.getLogger().warning(
					"[shop] createSkinItem skipped '" + set.getId() + "': null ItemMeta"
			);
			return null;
		}
		meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
		meta.setDisplayName(set.getFormattedPieceName(type));
		List<Component> lore = new ArrayList<>(Texts.lore("menu.tier", Arg.text("tier", WordUtils.capitalize(set.getSet().getId()))));
		if(set.hasScroll()) {
			ItemStack scrollStack = api.getCreator().getItemFromPath(set.getScroll());
			String scrollName = set.getScroll();
			if (scrollStack != null && scrollStack.getItemMeta() != null
					&& scrollStack.getItemMeta().hasDisplayName()) {
				scrollName = scrollStack.getItemMeta().getDisplayName();
			}
			List<Component> scroll = Texts.lore("menu.scroll", Texts.coloured("scroll", scrollName));
			if (!scroll.isEmpty()) lore.add(Component.text(" "));
			lore.addAll(scroll);
		}
		meta.getPersistentDataContainer().set(key("set"), PersistentDataType.STRING, set.getId()+"."+type.toString().toLowerCase(Locale.ROOT));
		meta.lore(lore);
		i.setItemMeta(meta);
		return i;
	}
	
	public ItemStack getPageItem(String s, int page, Component name) {
		ItemAPI api = TLibs.getItemAPI();
		ItemStack i = api.getCreator().getItemsAdderItem(s);
		ItemMeta m = i.getItemMeta();
		m.displayName(name);
		m.getPersistentDataContainer().set(key("page"), PersistentDataType.INTEGER, page);
		i.setItemMeta(m);
		return i;
	}
	
	public ItemStack createBackButton() {
		ItemStack i = new ItemStack(Material.BARRIER, 1);
		ItemMeta m = i.getItemMeta();
		m.displayName(Texts.button("back"));
		i.setItemMeta(m);
		return i;
	}
}
