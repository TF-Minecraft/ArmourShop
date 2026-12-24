package net.tfminecraft.armourshop.holder;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.inventory.ItemStack;

/** The reset menu: menu slot i shows the player's inventory slot {@code slot(i)} as it was when the menu opened. */
public class ResetHolder extends ASInventoryHolder {
	private final List<Integer> slots = new ArrayList<>();
	private final List<ItemStack> originals = new ArrayList<>();

	public ResetHolder() {
		super(Menu.RESET, false);
	}

	public void add(int inventorySlot, ItemStack original) {
		slots.add(inventorySlot);
		originals.add(original);
	}

	public int size() {
		return slots.size();
	}

	public int slot(int index) {
		return slots.get(index);
	}

	public ItemStack original(int index) {
		return originals.get(index);
	}
}
