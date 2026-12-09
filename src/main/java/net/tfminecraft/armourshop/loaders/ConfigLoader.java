package net.tfminecraft.armourshop.loaders;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import net.tfminecraft.tlibs.interfaces.LoaderInterface;
import net.tfminecraft.armourshop.Cache;
import net.tfminecraft.armourshop.objects.ScrollOption;

public class ConfigLoader implements LoaderInterface{
	public void load(File configFile) {
		FileConfiguration config = new YamlConfiguration();
		boolean loaded = false;
        try {
        	config.load(configFile);
        	loaded = true;
        } catch (IOException | InvalidConfigurationException e) {
            e.printStackTrace();
        }
        Cache.points = config.getIntegerList("start-points");
        Cache.itemPoints = config.getIntegerList("item-start-points");

        String iaPath = config.getString("pack-apply.ia-contents-path", "");
        Cache.iaContentsPath = iaPath == null ? "" : iaPath.trim();

        String catPath = config.getString("pack-apply.categories-path", "");
        Cache.categoriesPath = catPath == null ? "" : catPath.trim();

        String gunsSkins = config.getString("pack-apply.guns-skins-yml", "");
        Cache.gunsSkinsYmlPath = gunsSkins == null ? "" : gunsSkins.trim();

        String masksYml = config.getString("pack-apply.masks-yml", "");
        if (masksYml == null || masksYml.isBlank()) {
            masksYml = "plugins/RPCharacters/custom-masks.yml";
        }
        Cache.masksYmlPath = masksYml.trim();

        String forceTime = config.getString("pack-apply.force-reload-time", "06:00");
        Cache.forceReloadTime = forceTime == null ? "" : forceTime.trim();

        Cache.iaReloadDelaySeconds = Math.max(0, config.getInt("pack-apply.ia-reload-delay-seconds", 5));

        // Website vehicle skins. Live configs predate these keys, so blanks use the defaults.
        Cache.modelEngineBlueprintsPath = pathOr(config.getString("pack-apply.modelengine-blueprints-path"),
            "plugins/ModelEngine/blueprints");
        Cache.vfVehiclesPath = pathOr(config.getString("pack-apply.vf-vehicles-path"),
            "plugins/VehicleFramework/vehicles");
        Cache.vfPlayerSkinsYmlPath = pathOr(config.getString("pack-apply.vf-player-skins-yml"),
            "plugins/VehicleFramework/player-skins.yml");
        Cache.modelEngineReloadDelaySeconds = Math.max(0,
            config.getInt("pack-apply.modelengine-reload-delay-seconds", 15));

        // A broken file keeps the loaded value, so it never turns a disabled sync back on.
        if (loaded) {
            Cache.catalogSync = config.getBoolean("catalog-sync", true);
        }
        Cache.defaultLookCategory = pathOr(config.getString("default-look-category"), "a_default");

        List<ScrollOption> scrolls = new ArrayList<>();
        List<Map<?, ?>> rawScrolls = config.getMapList("scrolls");
        if (rawScrolls != null) {
            for (Map<?, ?> row : rawScrolls) {
                if (row == null) {
                    continue;
                }
                Object idObj = row.get("id");
                if (idObj == null) {
                    continue;
                }
                String id = String.valueOf(idObj).trim();
                if (id.isEmpty()) {
                    continue;
                }
                Object labelObj = row.get("label");
                String label = labelObj == null ? id : String.valueOf(labelObj).trim();
                scrolls.add(new ScrollOption(id, label));
            }
        }
        Cache.scrolls = scrolls;
	}

    private static String pathOr(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}
