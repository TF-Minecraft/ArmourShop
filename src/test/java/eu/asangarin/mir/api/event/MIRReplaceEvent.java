package eu.asangarin.mir.api.event;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.bukkit.inventory.ItemStack;

/** Same name and methods as MIReplacer 3.2.2's event, which is not published to Maven. */
public class MIRReplaceEvent extends Event {
	private static final HandlerList HANDLERS = new HandlerList();
	private final ItemStack original;
	private ItemStack converted;

	public MIRReplaceEvent(ItemStack original, ItemStack converted) {
		this.original = original;
		this.converted = converted;
	}

	public ItemStack getOriginal() {
		return original;
	}

	public ItemStack getConverted() {
		if (converted == null) {
			throw new IllegalStateException("nothing converted");
		}
		return converted;
	}

	public void setConverted(ItemStack converted) {
		this.converted = converted;
	}

	@Override
	public HandlerList getHandlers() {
		return HANDLERS;
	}

	public static HandlerList getHandlerList() {
		return HANDLERS;
	}
}
