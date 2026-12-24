package net.tfminecraft.armourshop.holder;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** Tells the shop's menus apart. Clicks go by this and never by a title, which servers can change. */
public class ASInventoryHolder implements InventoryHolder{

    public enum Menu { TYPE, CATEGORIES, SKINS, RESET }

    private final Menu menu;
    private final boolean item;
    private final String category;

    public ASInventoryHolder(Menu menu, boolean item) {
        this(menu, item, null);
    }

    /** @param category id of the category whose skins are shown */
    public ASInventoryHolder(Menu menu, boolean item, String category) {
        this.menu = menu;
        this.item = item;
        this.category = category;
    }

    public Menu getMenu() {
        return menu;
    }

    public boolean isItem() {
        return item;
    }

    public String getCategory() {
        return category;
    }

    @Override
    public Inventory getInventory() {
        return null; // Not used in this case
    }
    
}
