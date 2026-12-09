package net.tfminecraft.armourshop;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.tfminecraft.armourshop.objects.PermissionGroupDefinition;
import net.tfminecraft.armourshop.objects.ScrollOption;

public class Cache {
	public static List<Integer> points = new ArrayList<>();
	public static List<Integer> itemPoints = new ArrayList<>();

	/** Absolute path to ItemsAdder contents/ (parent of namespace folders). */
	public static String iaContentsPath = "";
	/** Absolute path to ArmourShop Categories/ (Step 8; may be empty). */
	public static String categoriesPath = "";

	/** GunsAndGadgets skins.yml (Step 15). */
	public static String gunsSkinsYmlPath = "";

	/**
	 * RPCharacters custom mask registry. Blank config falls back to this path
	 * so an existing live config.yml still registers masks.
	 */
	public static String masksYmlPath = "plugins/RPCharacters/custom-masks.yml";

	/** ModelEngine blueprints/ folder; website vehicle skins go in its tfmc_submissions/ subfolder. */
	public static String modelEngineBlueprintsPath = "plugins/ModelEngine/blueprints";
	/** VehicleFramework vehicles/ folder, read to find each vehicle's default model. */
	public static String vfVehiclesPath = "plugins/VehicleFramework/vehicles";
	/** VehicleFramework player-skins.yml (website vehicle skins). */
	public static String vfPlayerSkinsYmlPath = "plugins/VehicleFramework/player-skins.yml";
	/** Seconds between meg reload and the vf/IA steps when vehicle skins changed. */
	public static int modelEngineReloadDelaySeconds = 15;

	/** Daily force pull+reload at HH:mm server local; blank disables. */
	public static String forceReloadTime = "06:00";
	/** Seconds between iareload and iazip. */
	public static int iaReloadDelaySeconds = 5;

	/** False on servers that must not overwrite the website catalog (one shared catalog, Main's). */
	public static boolean catalogSync = true;

	/** The category listing each armour base set's own look; the reset menu uses it and the shop hides it. */
	public static String defaultLookCategory = "a_default";

	/** Scroll ids+labels from config.yml (staff skins catalog). */
	public static List<ScrollOption> scrolls = new ArrayList<>();

	/** Defaults from permission-groups.yml (int perks). */
	public static Map<String, Integer> permissionGroupDefaults = new HashMap<>();
	/** Default skin-kinds list from permission-groups.yml. */
	public static List<String> permissionGroupDefaultSkinKinds = new ArrayList<>();
	/** Default allow-armor-3d-helmet from permission-groups.yml. */
	public static boolean permissionGroupDefaultAllowArmor3dHelmet = false;
	/** Rank groups from permission-groups.yml (sorted by tier). */
	public static List<PermissionGroupDefinition> permissionGroups = new ArrayList<>();
}
