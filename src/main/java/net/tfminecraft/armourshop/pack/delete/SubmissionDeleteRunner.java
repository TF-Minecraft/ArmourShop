package net.tfminecraft.armourshop.pack.delete;


import net.tfminecraft.armourshop.pack.shop.LuckPermsGrant;
import net.tfminecraft.armourshop.pack.shop.ShopSubmissionWriter;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import net.tfminecraft.armourshop.ArmourShop;
import net.tfminecraft.armourshop.Texts;
import net.tfminecraft.armourshop.Texts.Reply;
import net.tfminecraft.tlibs.feedback.Arg;
import net.tfminecraft.armourshop.Cache;
import net.tfminecraft.armourshop.api.ProvinceSystemClient;
import net.tfminecraft.armourshop.api.ProvinceSystemClient.PluginSubmission;
import net.tfminecraft.armourshop.api.ProvinceSystemClient.PluginSubmissionResult;
import net.tfminecraft.armourshop.api.ProvinceSystemClient.SimpleResult;

/**
 * Player-lane delete: best-effort pack/shop/LP clear, then hard-delete on the skins API.
 */
public final class SubmissionDeleteRunner {

	private SubmissionDeleteRunner() {}

	public static Reply run(String submissionId) {
		Logger log = JavaPlugin.getPlugin(ArmourShop.class).getLogger();
		String id = submissionId == null ? "" : submissionId.trim();
		if (id.isEmpty()) {
			return new Reply("delete.submission-id-needed");
		}

		PluginSubmissionResult fetched = ProvinceSystemClient.getSubmission(id);
		if (!fetched.ok || fetched.submission == null) {
			return fetched.error != null ? new Reply("delete.failed", Arg.text("reason", fetched.error))
				: new Reply("delete.submission-not-loaded");
		}
		PluginSubmission sub = fetched.submission;
		if (sub.staff) {
			return new Reply("delete.is-staff", Arg.text("id", id));
		}

		String contents = Cache.iaContentsPath;
		List<String> tiers = sub.tiers == null ? List.of() : sub.tiers;

		if (contents != null && !contents.isBlank()) {
			try {
				PackSubmissionRemover.remove(
					Path.of(contents.trim()),
                    sub.resolveNamespace(),
					sub.kind,
					sub.slug,
					tiers,
					log
				);
			} catch (Exception e) {
				log.warning("[submission-delete] pack remove failed (continuing): "
					+ e.getMessage());
			}
		} else {
			log.warning("[submission-delete] ia-contents-path unset; skipping pack remove");
		}

		try {
			ShopSubmissionWriter.remove(sub.slug, sub.kind, tiers, log);
		} catch (Exception e) {
			log.warning("[submission-delete] shop remove failed (continuing): "
				+ e.getMessage());
		}

		// Shared LP grant lives on the submission id/slug (one node for all tiers).
		if (sub.playerUuid != null && !sub.playerUuid.isBlank()) {
			try {
				UUID uuid = UUID.fromString(sub.playerUuid.trim());
				LuckPermsGrant.revokeSubmission(uuid, sub.slug, log);
			} catch (IllegalArgumentException e) {
				log.warning("[submission-delete] invalid player uuid: " + sub.playerUuid);
			}
		}

		SimpleResult deleted = ProvinceSystemClient.revokeSubmission(id);
		if (!deleted.ok) {
			return new Reply("delete.website-failed", Texts.reason(deleted.error));
		}

		ArmourShop plugin = JavaPlugin.getPlugin(ArmourShop.class);
		Bukkit.getScheduler().runTask(plugin, () -> {
			plugin.reload();
			// Do not enqueue the revoked id. Flush only zips; it acks ids that
			// were already written, and it does not import other approvals.
			plugin.getDeferredIaReloadService().requestFlush(false, true);
		});

		String label = sub.displayName != null && !sub.displayName.isBlank()
			? sub.displayName
			: sub.slug;
		return new Reply("delete.submission-done", Arg.text("id", id), Arg.text("name", label));
	}
}
