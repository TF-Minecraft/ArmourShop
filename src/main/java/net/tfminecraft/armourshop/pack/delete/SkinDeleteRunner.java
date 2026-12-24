package net.tfminecraft.armourshop.pack.delete;


import net.tfminecraft.armourshop.pack.shop.ShopSubmissionWriter;
import java.nio.file.Path;
import java.util.List;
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
 * Staff-lane delete: clear tfmc_armorshop pack + category.yml keys, then API hard-delete.
 * Never touches legacy tfmc_armor or player ps_* / LP.
 */
public final class SkinDeleteRunner {

	private SkinDeleteRunner() {}

	public static Reply run(String submissionId) {
		Logger log = JavaPlugin.getPlugin(ArmourShop.class).getLogger();
		String id = submissionId == null ? "" : submissionId.trim();
		if (id.isEmpty()) {
			return new Reply("delete.skin-id-needed");
		}

		PluginSubmissionResult fetched = ProvinceSystemClient.getSubmission(id);
		if (!fetched.ok || fetched.submission == null) {
			return fetched.error != null ? new Reply("delete.failed", Arg.text("reason", fetched.error))
				: new Reply("delete.skin-not-loaded");
		}
		PluginSubmission sub = fetched.submission;
		if (!sub.staff) {
			return new Reply("delete.not-staff", Arg.text("id", id));
		}
		if (sub.category == null || sub.category.isBlank()) {
			return new Reply("delete.no-category", Arg.text("id", id));
		}

		String contents = Cache.iaContentsPath;
		List<String> tiers = sub.tiers == null ? List.of() : sub.tiers;
		String ns = sub.resolveNamespace();

		if (contents != null && !contents.isBlank()) {
			try {
				PackSubmissionRemover.remove(
					Path.of(contents.trim()),
					ns,
					sub.kind,
					sub.slug,
					tiers,
					log
				);
			} catch (Exception e) {
				log.warning("[skin-delete] pack remove failed (continuing): "
					+ e.getMessage());
			}
		} else {
			log.warning("[skin-delete] ia-contents-path unset; skipping pack remove");
		}

		try {
			ShopSubmissionWriter.removeStaff(
				sub.slug,
				sub.kind,
				tiers,
				sub.category,
				log
			);
		} catch (Exception e) {
			log.warning("[skin-delete] shop remove failed (continuing): "
				+ e.getMessage());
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
		return new Reply("delete.skin-done", Arg.text("id", id), Arg.text("name", label));
	}
}
