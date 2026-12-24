package net.tfminecraft.armourshop.utils;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.tfminecraft.armourshop.Texts;
import net.tfminecraft.tlibs.feedback.Arg;

/**
 * Chat lines with something to click. The click is added here, so no wording can change what it does.
 */
public final class ChatMessages {

	private ChatMessages() {}

	/** A code that copies to the clipboard when clicked. */
	public static void sendCopyableCode(Player player, String code) {
		if (code == null || code.isEmpty()) {
			return;
		}
		Component copy = Component.text(code)
				.clickEvent(ClickEvent.copyToClipboard(code))
				.hoverEvent(HoverEvent.showText(Texts.component("token.copy-hover")));
		Texts.send(player, "token.copy", Arg.component("code", copy));
	}

	/**
	 * One active-token list line, for players with a red [Delete] that runs token delete.
	 */
	public static void sendTokenListLine(CommandSender sender, String code, String ownerLabel) {
		if (code == null || code.isEmpty()) {
			return;
		}
		String owner = ownerLabel == null || ownerLabel.isBlank() ? "?" : ownerLabel.trim();
		Component delete = !(sender instanceof Player) ? Component.empty() : Texts.component("token.delete-button")
				.clickEvent(ClickEvent.runCommand("/armourshop token delete " + code))
				.hoverEvent(HoverEvent.showText(Texts.component("token.delete-hover")));
		Texts.send(sender, "token.entry", Arg.text("code", code), Arg.text("owner", owner), Arg.component("delete", delete));
	}
}
