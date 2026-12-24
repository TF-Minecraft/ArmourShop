package net.tfminecraft.armourshop.managers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import net.tfminecraft.tlibs.TLibs;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.tfminecraft.tlibs.feedback.Arg;
import net.tfminecraft.tlibs.feedback.SharedText;
import net.tfminecraft.tlibs.objects.api.subapi.ArmorMerger;
import net.tfminecraft.armourshop.restore.SkinNames;
import net.tfminecraft.armourshop.ArmourShop;
import net.tfminecraft.armourshop.Texts;
import net.tfminecraft.armourshop.api.ProvinceSystemClient;
import net.tfminecraft.armourshop.loaders.CategoryLoader;
import net.tfminecraft.armourshop.objects.SkinCategory;
import net.tfminecraft.armourshop.objects.SkinSet;
import net.tfminecraft.armourshop.pack.apply.PackPullRunner;
import net.tfminecraft.armourshop.pack.delete.ActiveTokenCodeCache;
import net.tfminecraft.armourshop.pack.catalog.CatalogSyncService;
import net.tfminecraft.armourshop.pack.reload.DeferredIaReloadService;
import net.tfminecraft.armourshop.utils.ChatMessages;
import net.tfminecraft.armourshop.utils.Permissions;


public class CommandManager implements Listener, CommandExecutor, TabCompleter {
	public String cmd1 = "armourshop";

	@Override
	public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
		if (!cmd.getName().equalsIgnoreCase(cmd1)) {
			return false;
		}

		if (args.length == 0) {
			if (sender instanceof Player) {
				Player player = (Player) sender;
				InventoryManager i = new InventoryManager();
				i.typeView(player);
				return true;
			}
			return usage(sender, label);
		}

		if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
			if (Permissions.isAdmin(sender)) {
				if (sender instanceof Player) {
					Player p = (Player) sender;
					JavaPlugin.getPlugin(ArmourShop.class).reloadMessage(p);
				} else {
					JavaPlugin.getPlugin(ArmourShop.class).reload();
				}
				return true;
			}
			if (sender instanceof Player) {
				Player p = (Player) sender;
				Texts.send(p, SharedText.NO_PERMISSION);
			}
			return true;
		}

		if (args.length == 2
			&& args[0].equalsIgnoreCase("token")
			&& args[1].equalsIgnoreCase("create")) {
			Texts.send(sender, "command.token-create");
			return true;
		}

		if (args.length == 2
			&& args[0].equalsIgnoreCase("token")
			&& args[1].equalsIgnoreCase("delete")) {
			Texts.send(sender, "command.token-delete");
			return true;
		}

		if (args.length >= 3
			&& args[0].equalsIgnoreCase("token")
			&& args[1].equalsIgnoreCase("delete")) {
			return handleTokenDelete(sender, args[2]);
		}

		if (args.length == 1 && args[0].equalsIgnoreCase("listtokens")) {
			return handleListTokens(sender);
		}

		if (args.length == 2
			&& args[0].equalsIgnoreCase("pack")
			&& args[1].equalsIgnoreCase("pull")) {
			return handlePackPull(sender);
		}

		if (args.length == 2
			&& args[0].equalsIgnoreCase("pack")
			&& args[1].equalsIgnoreCase("sync")) {
			return handlePackSync(sender);
		}

		if (args.length == 2
			&& args[0].equalsIgnoreCase("catalog")
			&& args[1].equalsIgnoreCase("sync")) {
			return handleCatalogSync(sender);
		}

		if (args.length == 2
			&& args[0].equalsIgnoreCase("submission")
			&& args[1].equalsIgnoreCase("delete")) {
			Texts.send(sender, "command.submission-delete");
			return true;
		}

		if (args.length >= 3
			&& args[0].equalsIgnoreCase("submission")
			&& args[1].equalsIgnoreCase("delete")) {
			return handleSubmissionDelete(sender, args[2]);
		}

		if (args.length == 2
			&& args[0].equalsIgnoreCase("skin")
			&& args[1].equalsIgnoreCase("delete")) {
			Texts.send(sender, "command.skin-delete");
			return true;
		}

		if (args.length >= 3
			&& args[0].equalsIgnoreCase("skin")
			&& args[1].equalsIgnoreCase("delete")) {
			return handleSkinDelete(sender, args[2]);
		}

		if (args.length >= 1 && args[0].equalsIgnoreCase("model")) {
			if (args.length >= 4
				&& args[1].equalsIgnoreCase("apply")) {
				return handleModelApply(sender, args[2], args[3]);
			}
			Texts.send(sender, "command.model-apply");
			return true;
		}

		return usage(sender, label);
	}

	private static boolean usage(CommandSender sender, String label) {
		Texts.send(sender, "command.usage", Arg.text("command", "/" + label));
		return true;
	}

	private boolean handleModelApply(CommandSender sender, String categoryId, String skinId) {
		if (!Permissions.isAdmin(sender)) {
			Texts.send(sender, SharedText.NO_PERMISSION);
			return true;
		}
		if (!(sender instanceof Player)) {
			Texts.send(sender, SharedText.PLAYERS_ONLY);
			return true;
		}
		Player player = (Player) sender;
		ItemStack held = player.getInventory().getItemInMainHand();
		if (held == null || held.getType().isAir()) {
			Texts.send(player, "model.empty-hand");
			return true;
		}
		SkinCategory category = CategoryLoader.getByString(categoryId);
		if (category == null) {
			Texts.send(player, "model.unknown-category", Arg.text("category", categoryId));
			return true;
		}
		SkinSet set = null;
		for (SkinSet candidate : category.getSets()) {
			if (candidate.getId().equalsIgnoreCase(skinId)) {
				set = candidate;
				break;
			}
		}
		if (set == null) {
			Texts.send(player, "model.unknown-skin", Arg.text("skin", skinId));
			return true;
		}
		String path = modelPath(set, held);
		if (path == null) {
			Texts.send(player, "model.no-model", pieceList(set));
			return true;
		}
		ItemMeta previous = held.getItemMeta();
		BookMeta previousBook = null;
		if (previous instanceof BookMeta) {
			previousBook = (BookMeta) previous.clone();
		}
		Optional<String> name = set.addName()
			? Optional.of(set.getName())
			: Optional.empty();
		ItemStack merged;
		try {
			ArmorMerger merger = TLibs.getItemAPI().getArmorMerger();
			merged = merger.merge(held.clone(), name, path);
		} catch (Exception ex) {
			Texts.send(player, "model.failed");
			ArmourShop.plugin.getLogger().warning(
				"[model-apply] failed " + categoryId + " " + skinId + ": " + ex.getMessage()
			);
			return true;
		}
		if (merged == null || merged.getType().isAir()) {
			Texts.send(player, "model.failed");
			return true;
		}
		merged.setAmount(Math.max(1, held.getAmount()));
		if (set.addName()) {
			SkinNames.remember(held, merged);
		}
		if (previousBook != null) {
			restoreBook(merged, previousBook, set.addName());
		}
		player.getInventory().setItemInMainHand(merged);
		Texts.send(player, "model.applied", Arg.text("skin", set.getId()));
		return true;
	}

	/**
	 * Item skins (books included) use the set's item path. Armor sets pick the
	 * piece that matches the held material.
	 */
	private static String modelPath(SkinSet set, ItemStack held) {
		if (set.hasItem()) {
			return set.getItem();
		}
		String material = held.getType().name();
		if (material.endsWith("_HELMET") && set.hasHelmet()) {
			return set.getHelmet();
		}
		if (material.endsWith("_CHESTPLATE") && set.hasChestplate()) {
			return set.getChestplate();
		}
		if (material.endsWith("_LEGGINGS") && set.hasLeggings()) {
			return set.getLeggings();
		}
		if (material.endsWith("_BOOTS") && set.hasBoots()) {
			return set.getBoots();
		}
		return null;
	}

	private static Arg pieceList(SkinSet set) {
		List<Component> pieces = new ArrayList<>();
		if (set.hasHelmet()) {
			pieces.add(Texts.component("model.helmet"));
		}
		if (set.hasChestplate()) {
			pieces.add(Texts.component("model.chestplate"));
		}
		if (set.hasLeggings()) {
			pieces.add(Texts.component("model.leggings"));
		}
		if (set.hasBoots()) {
			pieces.add(Texts.component("model.boots"));
		}
		if (pieces.isEmpty()) {
			return Arg.component("pieces", Texts.component("model.no-pieces"));
		}
		return Arg.component("pieces", Component.join(JoinConfiguration.commas(true), pieces));
	}

	/** setType inside the merger clears book meta. Put the writing back. */
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	private static void restoreBook(ItemStack merged, BookMeta previous, boolean replaceName) {
		ItemMeta meta = merged.getItemMeta();
		if (!(meta instanceof BookMeta bookMeta)) {
			return;
		}
		if (previous.getPages() != null) {
			bookMeta.setPages(previous.getPages());
		}
		if (previous.hasTitle()) {
			bookMeta.setTitle(previous.getTitle());
		}
		if (previous.hasAuthor()) {
			bookMeta.setAuthor(previous.getAuthor());
		}
		// The merged ItemsAdder template defaults to Tattered; Original reports no generation.
		if (merged.getType() == Material.WRITTEN_BOOK) {
			bookMeta.setGeneration(previous.getGeneration());
		}
		if (!replaceName && previous.hasDisplayName()) {
			bookMeta.setDisplayName(previous.getDisplayName());
		}
		if (previous.hasLore() && previous.getLore() != null) {
			bookMeta.setLore(new ArrayList<>(previous.getLore()));
		}
		try {
			previous.getPersistentDataContainer().copyTo(bookMeta.getPersistentDataContainer(), true);
		} catch (NoSuchMethodError | UnsupportedOperationException ignored) {
			// Older API without copyTo. Name and lore are already copied.
		}
		merged.setItemMeta(bookMeta);
	}

	private boolean handleSubmissionDelete(CommandSender sender, String submissionId) {
		if (!Permissions.isAdmin(sender)) {
			Texts.send(sender, SharedText.NO_PERMISSION);
			return true;
		}
		Texts.send(sender, "delete.submission-start");
		JavaPlugin plugin = JavaPlugin.getPlugin(ArmourShop.class);
		Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
			Texts.Reply result = net.tfminecraft.armourshop.pack.delete.SubmissionDeleteRunner
				.run(submissionId);
			net.tfminecraft.armourshop.pack.delete.DeletableSubmissionCache.invalidate();
			Bukkit.getScheduler().runTask(plugin, () ->
				Texts.send(sender, result)
			);
		});
		return true;
	}

	private boolean handleSkinDelete(CommandSender sender, String skinId) {
		if (!Permissions.isAdmin(sender)) {
			Texts.send(sender, SharedText.NO_PERMISSION);
			return true;
		}
		Texts.send(sender, "delete.skin-start");
		JavaPlugin plugin = JavaPlugin.getPlugin(ArmourShop.class);
		Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
			Texts.Reply result = net.tfminecraft.armourshop.pack.delete.SkinDeleteRunner
				.run(skinId);
			net.tfminecraft.armourshop.pack.delete.DeletableStaffSkinCache.invalidate();
			Bukkit.getScheduler().runTask(plugin, () ->
				Texts.send(sender, result)
			);
		});
		return true;
	}

	private boolean handlePackPull(CommandSender sender) {
		if (!Permissions.isAdmin(sender)) {
			Texts.send(sender, SharedText.NO_PERMISSION);
			return true;
		}

		Texts.send(sender, "pack.start");
		boolean started = PackPullRunner.run(true, result -> {
			Texts.send(sender, result.summary());
			if (result.busy || result.failed) {
				return;
			}
			int shown = 0;
			for (Texts.Reply line : result.messages) {
				if (shown >= 8) {
					Texts.send(sender, "pack.more", Arg.text("count", result.messages.size() - shown));
					break;
				}
				Texts.send(sender, line);
				shown++;
			}
		});
		if (!started) {
			Texts.send(sender, "pack.busy");
		}
		return true;
	}

	private boolean handlePackSync(CommandSender sender) {
		if (!Permissions.isAdmin(sender)) {
			Texts.send(sender, SharedText.NO_PERMISSION);
			return true;
		}

		ArmourShop plugin = JavaPlugin.getPlugin(ArmourShop.class);
		Texts.send(sender, "pack.sync-start");
		Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
			DeferredIaReloadService.SyncResult sync =
				plugin.getDeferredIaReloadService().pruneQueueToApproved(plugin.getLogger());
			Bukkit.getScheduler().runTask(plugin, () -> {
				if (!sync.ok) {
					Texts.send(sender, "pack.sync-failed", Texts.reason(sync.error));
					return;
				}
				Texts.send(sender, "pack.sync-done", Arg.text("before", sync.before), Arg.text("after", sync.after));
			});
		});
		return true;
	}

	private boolean handleCatalogSync(CommandSender sender) {
		if (!Permissions.isAdmin(sender)) {
			Texts.send(sender, SharedText.NO_PERMISSION);
			return true;
		}
		ArmourShop plugin = JavaPlugin.getPlugin(ArmourShop.class);
		Texts.send(sender, "catalog.start");
		Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
			ProvinceSystemClient.CatalogPushResult result = CatalogSyncService.pushNow();
			Bukkit.getScheduler().runTask(plugin, () -> {
				if (result.ok) {
					Texts.send(sender, "catalog.done", Arg.text("categories", result.categories),
						Arg.text("skins", result.skinSets), Arg.text("scrolls", result.scrolls));
				} else {
					Texts.send(sender, "catalog.failed", Texts.reason(result.error));
				}
			});
		});
		return true;
	}

	private boolean handleListTokens(CommandSender sender) {
		if (!Permissions.isAdmin(sender)) {
			Texts.send(sender, SharedText.NO_PERMISSION);
			return true;
		}

		ArmourShop plugin = JavaPlugin.getPlugin(ArmourShop.class);
		Texts.send(sender, "token.start");
		Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
			ProvinceSystemClient.ActiveCodesResult result =
				ProvinceSystemClient.listActiveCodes();
			Bukkit.getScheduler().runTask(plugin, () -> {
				if (!result.ok) {
					Texts.send(sender, failure(result.error, "token.not-listed"));
					return;
				}
				if (result.codes.isEmpty()) {
					Texts.send(sender, "token.none-active");
					return;
				}
				Texts.send(sender, "token.active", Arg.text("count", result.codes.size()));
				for (ProvinceSystemClient.ActiveCode entry : result.codes) {
					ChatMessages.sendTokenListLine(sender, entry.code, ownerLabel(entry));
				}
			});
		});
		return true;
	}

	private boolean handleTokenDelete(CommandSender sender, String codeArg) {
		if (!Permissions.isAdmin(sender)) {
			Texts.send(sender, SharedText.NO_PERMISSION);
			return true;
		}

		String code = codeArg == null ? "" : codeArg.trim();
		if (code.startsWith("\"") && code.endsWith("\"") && code.length() >= 2) {
			code = code.substring(1, code.length() - 1).trim();
		}
		if (code.isEmpty()) {
			Texts.send(sender, "command.token-delete");
			return true;
		}

		ArmourShop plugin = JavaPlugin.getPlugin(ArmourShop.class);
		final String toRevoke = code;
		Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
			ProvinceSystemClient.SimpleResult result =
				ProvinceSystemClient.revokeCode(toRevoke);
			Bukkit.getScheduler().runTask(plugin, () -> {
				if (!result.ok) {
					Texts.send(sender, failure(result.error, "token.not-deleted"));
					return;
				}
				ActiveTokenCodeCache.invalidate();
				Texts.send(sender, "token.deleted", Arg.text("code", toRevoke));
			});
		});
		return true;
	}

	/** The reason the website gave, or this text when it gave none. */
	private static Texts.Reply failure(String error, String key) {
		return error != null ? new Texts.Reply("token.failed", Arg.text("reason", error)) : new Texts.Reply(key);
	}

	private static String ownerLabel(ProvinceSystemClient.ActiveCode entry) {
		if (entry.minecraftName != null && !entry.minecraftName.isBlank()) {
			return entry.minecraftName.trim();
		}
		String uuid = entry.playerUuid == null ? "" : entry.playerUuid.trim();
		if (uuid.isEmpty()) {
			return "?";
		}
		try {
			String name = Bukkit.getOfflinePlayer(UUID.fromString(uuid)).getName();
			if (name != null && !name.isBlank()) {
				return name;
			}
		} catch (IllegalArgumentException ignored) {
			// fall through
		}
		return uuid;
	}

	@Override
	public List<String> onTabComplete(
		CommandSender sender,
		Command command,
		String alias,
		String[] args
	) {
		if (!command.getName().equalsIgnoreCase(cmd1)) {
			return Collections.emptyList();
		}

		if (args.length == 1) {
			List<String> completions = new ArrayList<>();
			if (Permissions.isAdmin(sender)) {
				completions.add("token");
				completions.add("reload");
				completions.add("pack");
				completions.add("catalog");
				completions.add("listtokens");
				completions.add("submission");
				completions.add("skin");
				completions.add("model");
			}
			return filter(completions, args[0]);
		}

		if (args.length == 3 && args[0].equalsIgnoreCase("token")
			&& args[1].equalsIgnoreCase("delete") && Permissions.isAdmin(sender)) {
			return filter(ActiveTokenCodeCache.snapshot(), args[2]);
		}

		if (args.length == 2 && args[0].equalsIgnoreCase("token")) {
			List<String> completions = new ArrayList<>();
			if (Permissions.isAdmin(sender)) {
				completions.add("delete");
			}
			return filter(completions, args[1]);
		}

		if (args.length == 2
			&& args[0].equalsIgnoreCase("pack")
			&& Permissions.isAdmin(sender)) {
			return filter(List.of("pull", "sync"), args[1]);
		}

		if (args.length == 2
			&& args[0].equalsIgnoreCase("catalog")
			&& Permissions.isAdmin(sender)) {
			return filter(List.of("sync"), args[1]);
		}

		if (args.length == 2
			&& args[0].equalsIgnoreCase("submission")
			&& Permissions.isAdmin(sender)) {
			return filter(Collections.singletonList("delete"), args[1]);
		}

		if (args.length == 2
			&& args[0].equalsIgnoreCase("skin")
			&& Permissions.isAdmin(sender)) {
			return filter(Collections.singletonList("delete"), args[1]);
		}

		if (args.length == 2
			&& args[0].equalsIgnoreCase("model")
			&& Permissions.isAdmin(sender)) {
			return filter(Collections.singletonList("apply"), args[1]);
		}

		if (args.length == 3
			&& args[0].equalsIgnoreCase("model")
			&& args[1].equalsIgnoreCase("apply")
			&& Permissions.isAdmin(sender)) {
			List<String> ids = new ArrayList<>();
			for (SkinCategory category : CategoryLoader.get()) {
				ids.add(category.getId());
			}
			return filter(ids, args[2]);
		}

		if (args.length == 4
			&& args[0].equalsIgnoreCase("model")
			&& args[1].equalsIgnoreCase("apply")
			&& Permissions.isAdmin(sender)) {
			SkinCategory category = CategoryLoader.getByString(args[2]);
			List<String> ids = new ArrayList<>();
			if (category != null) {
				for (SkinSet set : category.getSets()) {
					ids.add(set.getId());
				}
			}
			return filter(ids, args[3]);
		}

		if (args.length == 3
			&& args[0].equalsIgnoreCase("submission")
			&& args[1].equalsIgnoreCase("delete")
			&& Permissions.isAdmin(sender)) {
			List<String> ids = new ArrayList<>(
				net.tfminecraft.armourshop.pack.delete.DeletableSubmissionCache.snapshot()
			);
			return filter(ids, args[2]);
		}

		if (args.length == 3
			&& args[0].equalsIgnoreCase("skin")
			&& args[1].equalsIgnoreCase("delete")
			&& Permissions.isAdmin(sender)) {
			List<String> ids = new ArrayList<>(
				net.tfminecraft.armourshop.pack.delete.DeletableStaffSkinCache.snapshot()
			);
			return filter(ids, args[2]);
		}

		return Collections.emptyList();
	}

	private List<String> filter(List<String> list, String input) {
		String prefix = input == null ? "" : input.toLowerCase(java.util.Locale.ROOT);
		return list.stream()
			.filter(s -> s.toLowerCase(java.util.Locale.ROOT).startsWith(prefix))
			.collect(Collectors.toList());
	}
}
