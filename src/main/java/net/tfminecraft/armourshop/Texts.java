package net.tfminecraft.armourshop;

import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.bukkit.command.CommandSender;
import org.bukkit.plugin.Plugin;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.tfminecraft.tlibs.feedback.Arg;
import net.tfminecraft.tlibs.feedback.Message;
import net.tfminecraft.tlibs.feedback.MessageType;
import net.tfminecraft.tlibs.feedback.PluginMessages;
import net.tfminecraft.tlibs.feedback.SharedText;

/**
 * Every text ArmourShop shows, from {@code messages.yml}. The file gives each sent text its type, and with it the
 * colour and the place on screen. Until {@link #load} the copy in the jar is used.
 *
 * <p>Nothing here throws: a text that fails must not stop the start, or the work on a player's item around it.
 */
public final class Texts {

	/** A text picked on a worker thread and sent later. */
	public record Reply(String key, Arg... args) {}

	private static final LegacyComponentSerializer COLOURED = LegacyComponentSerializer.legacySection();
	private static final Logger LOGGER = Logger.getLogger("ArmourShop");
	static final PluginMessages BUNDLED = PluginMessages.bundled(ArmourShop.class);
	/** A blank text in the server's file does not silence these. */
	private static final Set<String> ALWAYS = Set.of("book.failed", "reload.problems", "delete.website-failed");
	static volatile PluginMessages messages = BUNDLED;

	private Texts() {}

	public static void load(Plugin plugin) {
		try {
			messages = PluginMessages.load(plugin);
		} catch (RuntimeException | LinkageError failed) {
			LOGGER.log(Level.SEVERE, "Could not load messages.yml, using the shipped texts", failed);
		}
	}

	/** Reads the server's file again. A file that cannot be read keeps the texts it had. */
	public static void reload() {
		try {
			messages.reload();
		} catch (RuntimeException failed) {
			LOGGER.log(Level.SEVERE, "Could not reload messages.yml, keeping the texts it had", failed);
		}
	}

	/** Everything wrong with the server's file, for staff. */
	public static List<String> problems() {
		return messages.problems();
	}

	/** Sends a text, unless it is empty or only spaces. */
	public static void send(CommandSender to, String key, Arg... args) {
		try {
			Message message = messages.get(key, MessageType.INFO, args);
			if (message.plain().isBlank()) {
				if (!ALWAYS.contains(key)) return;
				message = BUNDLED.get(key, MessageType.INFO, args);
			}
			message.send(to);
		} catch (RuntimeException | LinkageError failed) {
			warn(key, failed);
		}
	}

	public static void send(CommandSender to, Reply reply) {
		send(to, reply.key(), reply.args());
	}

	/** Sends wording every plugin shares, without the sound it has elsewhere. */
	public static void send(CommandSender to, SharedText text) {
		Message message = messages.shared(text);
		if (message.type() == MessageType.STAFF) message.send(to);
		else if (!message.plain().isBlank()) to.sendMessage(message.component());
	}

	public static Component component(String key, Arg... args) {
		return read(key, Message::component, Component.empty(), args);
	}

	/** The text as the name of a menu icon. */
	public static Component item(String key, Arg... args) {
		return read(key, Message::item, Component.empty(), args);
	}

	/** The text as item lore, or no line at all when it is blank. */
	public static List<Component> lore(String key, Arg... args) {
		return read(key, message -> message.plain().isBlank() ? List.of() : message.itemLines(), List.of(), args);
	}

	/** The text for a menu title, in the colours for light backgrounds. */
	public static Component title(String key, Arg... args) {
		return read(key, message -> message.onLightBackground().component(), Component.empty(), args);
	}

	/** An empty line and the shared "Click to ..." with the action from this key, or nothing when that is blank. */
	public static List<Component> click(String key) {
		return read(key, message -> message.plain().isBlank() ? List.of()
				: List.of(Component.empty(), messages.button("click", Arg.text("action", message.plain())).item()), List.of());
	}

	/** A button word every plugin shares, such as back or next. */
	public static Component button(String word) {
		return messages.button(word).item();
	}

	/** A name with section colours from a config file or item. They stay; anything else in it is shown as typed. */
	public static Arg coloured(String placeholder, String name) {
		return Arg.component(placeholder, COLOURED.deserialize(name));
	}

	/** Why something failed, as {@code {reason}}. The website or an exception may not say. */
	public static Arg reason(String error) {
		return error != null ? Arg.text("reason", error) : Arg.component("reason", component("command.unknown-error"));
	}

	private static <T> T read(String key, Function<Message, T> part, T fallback, Arg... args) {
		try {
			return part.apply(messages.get(key, MessageType.INFO, args));
		} catch (RuntimeException failed) {
			warn(key, failed);
			return fallback;
		}
	}

	private static void warn(String key, Throwable failed) {
		LOGGER.log(Level.WARNING, "Could not show message '" + key + "'", failed);
	}
}
