package net.tfminecraft.armourshop.pack.apply;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.tfminecraft.armourshop.pack.model.BowFrames;
import net.tfminecraft.armourshop.pack.model.PackKind;
import net.tfminecraft.armourshop.pack.model.PackPaths;
import net.tfminecraft.armourshop.pack.model.PackSubmission;
import net.tfminecraft.armourshop.pack.util.Model3dUtil;
import net.tfminecraft.armourshop.pack.util.TextureFiles;
import net.tfminecraft.armourshop.pack.writer.armor.ArmorSetWriter;
import net.tfminecraft.armourshop.pack.writer.bow.Bow3dWriter;
import net.tfminecraft.armourshop.pack.writer.bow.BowWriter;
import net.tfminecraft.armourshop.pack.writer.bow.LargeBowWriter;
import net.tfminecraft.armourshop.pack.writer.flat.BookWriter;
import net.tfminecraft.armourshop.pack.writer.flat.FlatItemWriter;
import net.tfminecraft.armourshop.pack.writer.gun.GunWriter;
import net.tfminecraft.armourshop.pack.writer.large.LargeHandheldWriter;
import net.tfminecraft.armourshop.pack.writer.mask.MasksYml;
import net.tfminecraft.armourshop.pack.writer.model3d.Item3dWriter;
import net.tfminecraft.armourshop.pack.writer.model3d.ShieldWriter;
import net.tfminecraft.armourshop.pack.writer.vehicle.VehicleSkinWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

import net.tfminecraft.armourshop.Cache;
import net.tfminecraft.armourshop.Texts;
import net.tfminecraft.armourshop.Texts.Reply;
import net.tfminecraft.armourshop.api.ProvinceSystemClient;
import net.tfminecraft.armourshop.api.ProvinceSystemClient.ApprovedSubmission;
import net.tfminecraft.armourshop.api.ProvinceSystemClient.DownloadResult;
import net.tfminecraft.armourshop.api.ProvinceSystemClient.ListResult;
import net.tfminecraft.tlibs.feedback.Arg;

/**
 * Pull approved submissions and write IA pack files.
 * Shop YAML + LuckPerms run on the main thread after this returns.
 */
public final class PackApplyService {

	static final String VEHICLE_TEXTURE_STEM = "vehicle_texture_";

	private static final String[] ARMOR_BODY_STEMS = {
		"chestplate", "leggings", "boots", "layer_1", "layer_2"
	};

	private PackApplyService() {}

	public static final class ApplySummary {
		public final int written;
		public final int skipped;
		public final int failed;
		/** For staff. The log gets its own lines. */
		public final List<Reply> messages;
		/** Submissions that successfully wrote pack files (for shop/LP on main thread). */
		public final List<ApprovedSubmission> writtenSubmissions;

		public ApplySummary(
			int written,
			int skipped,
			int failed,
			List<Reply> messages,
			List<ApprovedSubmission> writtenSubmissions
		) {
			this.written = written;
			this.skipped = skipped;
			this.failed = failed;
			this.messages = messages;
			this.writtenSubmissions = writtenSubmissions == null
				? List.of()
				: List.copyOf(writtenSubmissions);
		}
	}

	/** The website may leave a field out. */
	private static Arg text(String name, Object value) {
		return Arg.text(name, String.valueOf(value));
	}

	public static ApplySummary pullAndWrite(Logger log) {
		List<Reply> messages = new ArrayList<>();
		String contents = Cache.iaContentsPath;
		if (contents == null || contents.isBlank()) {
			String msg = "pack-apply.ia-contents-path is not set in config.yml";
			messages.add(new Reply("pack.no-path"));
			if (log != null) {
				log.warning("[pack] " + msg);
			}
			return new ApplySummary(0, 0, 1, messages, List.of());
		}
		Path contentsRoot = Path.of(contents.trim());

		ListResult list = ProvinceSystemClient.listApproved();
		if (!list.ok) {
			String msg = "list approved failed: " + list.error;
			messages.add(new Reply("pack.list-failed", Texts.reason(list.error)));
			if (log != null) {
				log.warning("[pack] " + msg);
			}
			return new ApplySummary(0, 0, 1, messages, List.of());
		}

		int written = 0;
		int skipped = 0;
		int failed = 0;
		List<ApprovedSubmission> writtenSubs = new ArrayList<>();

		if (list.submissions.isEmpty()) {
			messages.add(new Reply("pack.none-waiting"));
			if (log != null) {
				log.info("[pack] No approved submissions pending apply.");
			}
			return new ApplySummary(0, 0, 0, messages, List.of());
		}

		for (ApprovedSubmission sub : list.submissions) {
			String kind = sub.kind == null ? "" : sub.kind.trim().toLowerCase(Locale.ROOT);
			try {
				if ("armor_set".equals(kind)) {
					List<String> tiers = resolveTiers(sub);
					Map<String, Map<String, byte[]>> tierFiles = downloadArmorFiles(sub, tiers);
					for (String tier : tiers) {
						writeArmorTier(contentsRoot, sub, tier, tierFiles.get(tier));
					}

					written++;
					writtenSubs.add(sub);
					String msg = "wrote armor_set id=" + sub.id
						+ " tiers=" + tiers
						+ " uuid=" + sub.playerUuid;
					messages.add(new Reply("pack.wrote-set", text("id", sub.id), text("tiers", tiers), text("uuid", sub.playerUuid)));
					if (log != null) {
						log.info("[pack] " + msg);
					}
				} else {
					Map<String, byte[]> files = downloadFiles(sub, kind);
					writeKind(contentsRoot, sub, kind, files);

					written++;
					writtenSubs.add(sub);
					String msg = "wrote " + kind + " slug=" + sub.slug
						+ " base_set=" + sub.baseSet
						+ " uuid=" + sub.playerUuid
						+ " id=" + sub.id;
					messages.add(new Reply("pack.wrote", text("kind", kind), text("slug", sub.slug), text("set", sub.baseSet),
						text("uuid", sub.playerUuid), text("id", sub.id)));
					if (log != null) {
						log.info("[pack] " + msg);
					}
				}
			} catch (Exception e) {
				failed++;
				String msg = "fail " + sub.id + " (" + kind + "): " + e.getMessage();
				messages.add(new Reply("pack.write-failed", text("id", sub.id), text("kind", kind), Texts.reason(e.getMessage())));
				if (log != null) {
					log.warning("[pack] " + msg);
				}
			}
		}

		return new ApplySummary(written, skipped, failed, messages, writtenSubs);
	}

	/** Armor tiers from the submission, falling back to a single-tier list from base_set. */
	static List<String> resolveTiers(ApprovedSubmission sub) {
		if (sub.tiers != null && !sub.tiers.isEmpty()) {
			return sub.tiers;
		}
		if (sub.baseSet != null && !sub.baseSet.isBlank()) {
			return List.of(sub.baseSet.trim());
		}
		throw new IllegalStateException("no tiers (and no base_set fallback) for armor submission");
	}

	/**
	 * Downloads per-tier armor files. Flat helmet → {@code {tier}_helmet.png};
	 * 3D helmet → {@code {tier}_helmet_model.json} + {@code {tier}_helmet_texture.png}.
	 */
	private static Map<String, Map<String, byte[]>> downloadArmorFiles(
		ApprovedSubmission sub,
		List<String> tiers
	) throws Exception {
		if (sub.files == null || sub.files.isEmpty()) {
			throw new IllegalStateException("no files listed");
		}
		Set<String> available = new HashSet<>(sub.files);
		Map<String, Map<String, byte[]>> out = new LinkedHashMap<>();
		for (String tier : tiers) {
			Map<String, byte[]> tierFiles = new LinkedHashMap<>();
			boolean h3d = sub.isHelmet3dTier(tier);
			if (h3d) {
				String modelName = tier + "_helmet_model.json";
				String texName = tier + "_helmet_texture.png";
				if (!available.contains(modelName)) {
					throw new IllegalStateException("missing armor file: " + modelName);
				}
				if (!available.contains(texName)) {
					throw new IllegalStateException("missing armor file: " + texName);
				}
				DownloadResult modelDl = ProvinceSystemClient.downloadSubmissionFile(
					sub.id, modelName
				);
				if (!modelDl.ok) {
					throw new IllegalStateException("download " + modelName + ": " + modelDl.error);
				}
				DownloadResult texDl = ProvinceSystemClient.downloadSubmissionFile(
					sub.id, texName
				);
				if (!texDl.ok) {
					throw new IllegalStateException("download " + texName + ": " + texDl.error);
				}
				tierFiles.put(Model3dUtil.HELMET_MODEL_STEM, modelDl.data);
				tierFiles.put(Model3dUtil.HELMET_TEXTURE_STEM, texDl.data);
				putOptionalMcmeta(sub, available, texName, Model3dUtil.HELMET_TEXTURE_STEM, tierFiles);
			} else {
				String filename = tier + "_helmet.png";
				if (!available.contains(filename)) {
					throw new IllegalStateException("missing armor file: " + filename);
				}
				DownloadResult dl = ProvinceSystemClient.downloadSubmissionFile(
					sub.id, filename
				);
				if (!dl.ok) {
					throw new IllegalStateException("download " + filename + ": " + dl.error);
				}
				tierFiles.put("helmet", dl.data);
				putOptionalMcmeta(sub, available, filename, "helmet", tierFiles);
			}
			for (String stem : ARMOR_BODY_STEMS) {
				String filename = tier + "_" + stem + ".png";
				if (!available.contains(filename)) {
					throw new IllegalStateException("missing armor file: " + filename);
				}
				DownloadResult dl = ProvinceSystemClient.downloadSubmissionFile(sub.id, filename);
				if (!dl.ok) {
					throw new IllegalStateException("download " + filename + ": " + dl.error);
				}
				tierFiles.put(stem, dl.data);
				if (!stem.startsWith("layer_")) {
					putOptionalMcmeta(sub, available, filename, stem, tierFiles);
				}
			}
			out.put(tier, tierFiles);
		}
		return out;
	}

	/** Downloads {@code pngFilename.mcmeta} into {@code stem.mcmeta} when the website lists one. */
	private static void putOptionalMcmeta(
		ApprovedSubmission sub,
		Set<String> available,
		String pngFilename,
		String stem,
		Map<String, byte[]> tierFiles
	) {
		String metaName = pngFilename + TextureFiles.MCMETA_SUFFIX;
		if (!available.contains(metaName)) {
			return;
		}
		DownloadResult dl = ProvinceSystemClient.downloadSubmissionFile(sub.id, metaName);
		if (!dl.ok) {
			throw new IllegalStateException("download " + metaName + ": " + dl.error);
		}
		tierFiles.put(TextureFiles.mcmetaStem(stem), dl.data);
	}

	/** Writes one tier's armor set as its own pack slug ({@code slug_tier}). */
	private static void writeArmorTier(
		Path contentsRoot,
		ApprovedSubmission sub,
		String tier,
		Map<String, byte[]> files
	) throws Exception {
		// downloadArmorFiles validates every required stem before any tier is written.
		String ns = sub.resolveNamespace();
		Map<String, byte[]> packFiles = rewriteModelFiles(files, ns);
		String packSlug = sub.slug + "_" + tier;
		// Legacy web models name this texture after the submission ID, while shop entries use the slug.
		if (!sub.slug.equals(sub.id) && packFiles.containsKey(Model3dUtil.HELMET_MODEL_STEM)) {
			JsonObject model = Model3dUtil.parseObject(packFiles.get(Model3dUtil.HELMET_MODEL_STEM));
			JsonElement textures = model.get("textures");
			if (textures != null && textures.isJsonObject()) {
				String oldTexture = ns + ":item/" + sub.id + "_" + tier + "_helmet";
				String newTexture = ns + ":item/" + packSlug + "_helmet";
				boolean changed = false;
				for (Map.Entry<String, JsonElement> entry : textures.getAsJsonObject().entrySet()) {
					JsonElement value = entry.getValue();
					if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
						&& oldTexture.equals(value.getAsString())) {
						textures.getAsJsonObject().addProperty(entry.getKey(), newTexture);
						changed = true;
					}
				}
				if (changed) {
					packFiles = new LinkedHashMap<>(packFiles);
					packFiles.put(Model3dUtil.HELMET_MODEL_STEM, (model.toString() + "\n").getBytes(StandardCharsets.UTF_8));
				}
			}
		}
		String display = sub.displayNameForTier(tier);
		ArmorSetWriter.write(
			contentsRoot,
			new PackSubmission(packSlug, display, PackKind.ARMOR_SET, packFiles),
			ns
		);
	}

	private static Map<String, byte[]> downloadFiles(ApprovedSubmission sub, String kind)
		throws Exception
	{
		if (sub.files == null || sub.files.isEmpty()) {
			throw new IllegalStateException("no files listed");
		}
		Map<String, byte[]> out = new LinkedHashMap<>();
		String slug = sub.slug == null ? "" : sub.slug.trim();
		for (String filename : sub.files) {
			String stem = stemFromFilename(kind, slug, filename);
			if (stem == null) {
				// e.g. slug_arrow.png duplicate of charged — skip unknown extras
				continue;
			}
			DownloadResult dl = ProvinceSystemClient.downloadSubmissionFile(sub.id, filename);
			if (!dl.ok) {
				throw new IllegalStateException(
					"download " + filename + ": " + dl.error
				);
			}
			out.put(stem, dl.data);
		}
		if (out.isEmpty()) {
			throw new IllegalStateException("no recognized files");
		}
		return out;
	}

	/**
	 * Maps a downloaded filename to its stem for non-armor kinds. armor_set files are
	 * tier-prefixed ({@code {tier}_helmet.png}) and are handled separately by
	 * {@link #downloadArmorFiles}, so armor_set is not resolved here.
	 */
	static String stemFromFilename(String kind, String slug, String filename) {
		if (filename == null) {
			return null;
		}
		String name = filename.trim();
		if ("vehicle".equals(kind)) {
			// Vehicle textures are still images; animation files are not used.
			return vehicleTextureStem(slug, name);
		}
		// {png}.mcmeta animates that PNG: stem is the PNG's stem + ".mcmeta"
		if (name.endsWith(".png" + TextureFiles.MCMETA_SUFFIX)) {
			String pngStem = stemFromFilename(
				kind, slug, name.substring(0, name.length() - TextureFiles.MCMETA_SUFFIX.length())
			);
			return pngStem == null ? null : TextureFiles.mcmetaStem(pngStem);
		}
		if ("bow_3d".equals(kind) || "crossbow_3d".equals(kind)) {
			if (name.equals(slug + ".png")) {
				return Model3dUtil.TEXTURE_STEM;
			}
			if (name.equals(slug + ".json")) {
				return Model3dUtil.MODEL_STEM;
			}
			String prefix = slug + "_";
			if (name.startsWith(prefix) && name.endsWith(".json")) {
				String suffix = name.substring(prefix.length(), name.length() - 5);
				if ("0".equals(suffix) || "1".equals(suffix) || "2".equals(suffix)
					|| ("crossbow_3d".equals(kind) && "charged".equals(suffix))) {
					return Model3dUtil.MODEL_STEM + "_" + suffix;
				}
			}
			return null;
		}
		if ("book".equals(kind)) {
			String prefix = slug + "_";
			if (name.startsWith(prefix) && name.endsWith(".png")) {
				String suffix = name.substring(prefix.length(), name.length() - 4);
				if (BookWriter.UNSIGNED_STEM.equals(suffix)
					|| BookWriter.SIGNED_STEM.equals(suffix)) {
					return suffix;
				}
			}
			return null;
		}
		if ("bow".equals(kind) || "large_bow".equals(kind) || "crossbow".equals(kind)) {
			if ("large_bow".equals(kind) && name.endsWith(".json")) {
				if (name.equals(slug + ".json")) {
					return LargeBowWriter.MODEL_STEM_PREFIX;
				}
				String prefix = slug + "_";
				if (name.startsWith(prefix) && name.endsWith(".json")) {
					String suffix = name.substring(prefix.length(), name.length() - 5);
					if ("0".equals(suffix)) {
						return LargeBowWriter.MODEL_STEM_PREFIX + "_0";
					}
					if ("1".equals(suffix)) {
						return LargeBowWriter.MODEL_STEM_PREFIX + "_1";
					}
					if ("2".equals(suffix)) {
						return LargeBowWriter.MODEL_STEM_PREFIX + "_2";
					}
				}
				return null;
			}
			if (name.equals(slug + ".png")) {
				return BowFrames.STANDBY;
			}
			String prefix = slug + "_";
			if (!name.startsWith(prefix) || !name.endsWith(".png")) {
				return null;
			}
			String suffix = name.substring(prefix.length(), name.length() - 4);
			if ("0".equals(suffix)) {
				return BowFrames.PULL_0;
			}
			if ("1".equals(suffix)) {
				return BowFrames.PULL_1;
			}
			if ("2".equals(suffix)) {
				return BowFrames.PULL_2;
			}
			if ("charged".equals(suffix) || "arrow".equals(suffix)) {
				return BowFrames.CHARGED;
			}
			return null;
		}
		// single-texture / 3D kinds: {slug}.png → texture, {slug}.json → model
		if (name.equals(slug + ".png")) {
			return FlatItemWriter.TEXTURE_STEM;
		}
		if ("gun".equals(kind)) {
			String prefix = slug + "_";
			if (name.startsWith(prefix) && name.endsWith(".json")) {
				String suffix = name.substring(prefix.length(), name.length() - 5);
				if (GunWriter.CARRY_STEM.equals(suffix)
					|| GunWriter.RELOAD_STEM.equals(suffix)
					|| GunWriter.AIM_STEM.equals(suffix)
					|| GunWriter.AIM_CHARGED_STEM.equals(suffix)) {
					return suffix;
				}
			}
			return null;
		}
		if ("shield".equals(kind) && name.equals(slug + "_blocking.json")) {
			return ShieldWriter.MODEL_BLOCKING_STEM;
		}
		if (name.equals(slug + ".json")) {
			return Model3dUtil.MODEL_STEM;
		}
		return null;
	}

	private static void writeKind(
		Path contentsRoot,
		ApprovedSubmission sub,
		String kind,
		Map<String, byte[]> files
	) throws Exception {
		String slug = sub.slug;
		String display = sub.displayName == null || sub.displayName.isBlank()
			? slug
			: sub.displayName;
		String ns = sub.resolveNamespace();
		Map<String, byte[]> packFiles = rewriteModelFiles(files, ns);

		switch (kind) {
			case "handheld":
				if (!packFiles.containsKey(FlatItemWriter.TEXTURE_STEM)) {
					throw new IllegalStateException("missing texture");
				}
				FlatItemWriter.write(
					contentsRoot,
					new PackSubmission(slug, display, PackKind.HANDHELD, packFiles),
					ns
				);
				return;
			case "large_handheld":
				if (!packFiles.containsKey(LargeHandheldWriter.TEXTURE_STEM)) {
					throw new IllegalStateException("missing texture");
				}
				if (!packFiles.containsKey(Model3dUtil.MODEL_STEM)) {
					throw new IllegalStateException("missing model");
				}
				LargeHandheldWriter.write(
					contentsRoot,
					new PackSubmission(slug, display, PackKind.LARGE_HANDHELD, packFiles),
					ns
				);
				return;
			case "bow":
				requireStems(packFiles, BowFrames.BOW_STEMS);
				BowWriter.write(
					contentsRoot,
					new PackSubmission(slug, display, PackKind.BOW, packFiles),
					ns
				);
				return;
			case "large_bow":
				requireStems(packFiles, BowFrames.BOW_STEMS);
				requireStems(packFiles, new String[]{
					LargeBowWriter.MODEL_STEM_PREFIX,
					LargeBowWriter.MODEL_STEM_PREFIX + "_0",
					LargeBowWriter.MODEL_STEM_PREFIX + "_1",
					LargeBowWriter.MODEL_STEM_PREFIX + "_2"
				});
				LargeBowWriter.write(
					contentsRoot,
					new PackSubmission(slug, display, PackKind.LARGE_BOW, packFiles),
					ns
				);
				return;
			case "crossbow":
				requireStems(packFiles, BowFrames.CROSSBOW_STEMS);
				BowWriter.writeCrossbow(
					contentsRoot,
					new PackSubmission(slug, display, PackKind.CROSSBOW, packFiles),
					ns
				);
				return;
			case "bow_3d":
			case "crossbow_3d": {
				PackKind packKind = "bow_3d".equals(kind) ? PackKind.BOW_3D : PackKind.CROSSBOW_3D;
				if (!packFiles.containsKey(Model3dUtil.TEXTURE_STEM)) {
					throw new IllegalStateException("missing texture");
				}
				requireStems(packFiles, Bow3dWriter.requiredModelStems(packKind));
				Bow3dWriter.write(
					contentsRoot,
					new PackSubmission(slug, display, packKind, packFiles),
					ns
				);
				return;
			}
			case "item_3d":
				requireModel3d(packFiles);
				Item3dWriter.write(
					contentsRoot,
					new PackSubmission(slug, display, PackKind.ITEM_3D, packFiles),
					ns
				);
				return;
			case "shield":
				requireModel3d(packFiles);
				if (!packFiles.containsKey(ShieldWriter.MODEL_BLOCKING_STEM)) {
					throw new IllegalStateException("missing model_blocking");
				}
				ShieldWriter.write(
					contentsRoot,
					new PackSubmission(slug, display, PackKind.SHIELD, packFiles),
					ns
				);
				return;
			case "helmet_3d":
				requireModel3d(packFiles);
				Item3dWriter.writeHelmet3d(
					contentsRoot,
					new PackSubmission(slug, display, PackKind.HELMET_3D, packFiles),
					ns
				);
				return;
			case "mask":
				requireModel3d(packFiles);
				Item3dWriter.writeMask(
					contentsRoot,
					new PackSubmission(slug, display, PackKind.MASK, packFiles),
					ns
				);
				MasksYml.upsert(requireMasksYml(), slug, ns);
				return;
			case "gun":
				requireGun(packFiles);
				GunWriter.write(
					contentsRoot,
					new PackSubmission(slug, display, PackKind.GUN, packFiles),
					sub.baseSet,
					requireGunsSkinsYml(),
					ns
				);
				return;
			case "vehicle":
				if (sub.staff) {
					// Staff skins are scroll items with no owner; a vehicle skin is one player's.
					throw new IllegalStateException("vehicle skins have no staff lane");
				}
				VehicleSkinWriter.write(
					Path.of(Cache.modelEngineBlueprintsPath),
					Path.of(Cache.vfVehiclesPath),
					Path.of(Cache.vfPlayerSkinsYmlPath),
					sub.baseSet,
					slug,
					display,
					ownerUuid(sub.playerUuid),
					vehicleTextures(files)
				);
				return;
			case "book":
				if (!packFiles.containsKey(BookWriter.UNSIGNED_STEM)) {
					throw new IllegalStateException("missing unsigned");
				}
				if (!packFiles.containsKey(BookWriter.SIGNED_STEM)) {
					throw new IllegalStateException("missing signed");
				}
				BookWriter.write(
					contentsRoot,
					new PackSubmission(slug, display, PackKind.BOOK, packFiles),
					ns
				);
				return;
			default:
				throw new IllegalStateException("unsupported kind: " + kind);
		}
	}

	/** Vehicle skins upload one PNG per texture of the vehicle: {@code {slug}_{index}.png}. */
	static String vehicleTextureStem(String slug, String name) {
		String prefix = slug + "_";
		if (!name.startsWith(prefix) || !name.endsWith(".png")) {
			return null;
		}
		String index = name.substring(prefix.length(), name.length() - 4);
		if (index.isEmpty() || index.length() > 3 || !index.chars().allMatch(Character::isDigit)) {
			return null;
		}
		return VEHICLE_TEXTURE_STEM + Integer.parseInt(index);
	}

	static java.util.UUID ownerUuid(String raw) {
		try {
			return java.util.UUID.fromString(raw == null ? "" : raw.trim());
		} catch (IllegalArgumentException e) {
			throw new IllegalStateException("vehicle skin needs the uploader's uuid, got: " + raw);
		}
	}

	/** The uploaded textures in model order; every index from 0 up must be present. */
	static List<byte[]> vehicleTextures(Map<String, byte[]> files) {
		List<byte[]> out = new ArrayList<>();
		for (int i = 0; files.containsKey(VEHICLE_TEXTURE_STEM + i); i++) {
			out.add(files.get(VEHICLE_TEXTURE_STEM + i));
		}
		long listed = files.keySet().stream().filter(k -> k.startsWith(VEHICLE_TEXTURE_STEM)).count();
		if (out.isEmpty() || listed != out.size()) {
			throw new IllegalStateException("vehicle textures must be numbered 0.." + (listed - 1) + " without gaps");
		}
		return out;
	}

	/** Rewrite the shared web-model namespace for staff and realm-specific packs. */
	static Map<String, byte[]> rewriteModelFiles(
		Map<String, byte[]> files,
		String namespace
	) {
		if (files == null || files.isEmpty()) {
			return files;
		}
		if (namespace == null
			|| namespace.isBlank()
			|| PackPaths.NAMESPACE.equals(namespace.trim())) {
			return files;
		}
		Map<String, byte[]> out = new LinkedHashMap<>();
		for (Map.Entry<String, byte[]> e : files.entrySet()) {
			String stem = e.getKey();
			byte[] data = e.getValue();
			if (data != null && isModelStem(stem)) {
				out.put(stem, Model3dUtil.rewriteNamespacePrefix(data, namespace));
			} else {
				out.put(stem, data);
			}
		}
		return out;
	}

	private static boolean isModelStem(String stem) {
		if (stem == null) {
			return false;
		}
		String s = stem.trim().toLowerCase(Locale.ROOT);
		if (TextureFiles.isMcmetaStem(s)) {
			return false;
		}
		return Model3dUtil.MODEL_STEM.equals(s)
			|| Model3dUtil.HELMET_MODEL_STEM.equals(s)
			|| ShieldWriter.MODEL_BLOCKING_STEM.equals(s)
			|| s.startsWith("model")
			|| GunWriter.CARRY_STEM.equals(s)
			|| GunWriter.RELOAD_STEM.equals(s)
			|| GunWriter.AIM_STEM.equals(s)
			|| GunWriter.AIM_CHARGED_STEM.equals(s);
	}

	private static void requireGun(Map<String, byte[]> files) {
		if (!files.containsKey(GunWriter.TEXTURE_STEM)) {
			throw new IllegalStateException("missing texture");
		}
		for (String stem : GunWriter.MODEL_STEMS) {
			if (!files.containsKey(stem)) {
				throw new IllegalStateException("missing stem: " + stem);
			}
		}
		if (!files.containsKey(GunWriter.AIM_CHARGED_STEM)) {
			throw new IllegalStateException("missing stem: aim_charged");
		}
	}

	static Path requireMasksYml() {
		String masks = Cache.masksYmlPath;
		if (masks == null || masks.isBlank()) {
			throw new IllegalStateException(
				"pack-apply.masks-yml is not set in config.yml"
			);
		}
		return Path.of(masks.trim());
	}

	static Path requireGunsSkinsYml() {
		String skins = Cache.gunsSkinsYmlPath;
		if (skins == null || skins.isBlank()) {
			throw new IllegalStateException(
				"pack-apply.guns-skins-yml is not set in config.yml"
			);
		}
		return Path.of(skins.trim());
	}

	private static void requireModel3d(Map<String, byte[]> files) {
		if (!files.containsKey(Model3dUtil.TEXTURE_STEM)) {
			throw new IllegalStateException("missing texture");
		}
		if (!files.containsKey(Model3dUtil.MODEL_STEM)) {
			throw new IllegalStateException("missing model");
		}
	}

	private static void requireStems(Map<String, byte[]> files, String[] stems) {
		for (String stem : stems) {
			if (!files.containsKey(stem)) {
				throw new IllegalStateException("missing stem: " + stem);
			}
		}
	}
}
