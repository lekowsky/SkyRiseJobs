package pl.skyrise.jobs.core.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import pl.skyrise.jobs.SkyRiseJobsPlugin;
import pl.skyrise.jobs.core.jobs.JobFeature;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public final class ConfigMigrationService {

    public static final int GLOBAL_CONFIG_VERSION = 2;
    public static final int JOB_CONFIG_VERSION = 2;

    private ConfigMigrationService() {
    }

    /**
     * Aktualizuje główny config bez usuwania folderu pluginu.
     *
     * Zasada:
     * - brakujące ścieżki są dopisywane z aktualnego JAR-a,
     * - stare wartości zmieniane przez update są poprawiane przez migracje wersji,
     * - dane graczy i ustawienia spoza migracji zostają nietknięte.
     */
    public static void migrateGlobal(SkyRiseJobsPlugin plugin) {
        FileConfiguration config = plugin.getConfig();
        FileConfiguration defaults = loadResource(plugin, "config.yml");

        copyMissing(defaults, config);

        int version = config.getInt("config-version", 1);
        if (version < 2) {
            migrateGlobalToV2(config);
            version = 2;
        }

        config.set("config-version", Math.max(version, GLOBAL_CONFIG_VERSION));
        plugin.saveConfig();
        plugin.reloadConfig();
    }

    /**
     * Aktualizuje config konkretnego modułu pracy.
     */
    public static void migrateJob(SkyRiseJobsPlugin plugin, JobFeature feature, FileConfiguration config) {
        FileConfiguration defaults = loadResource(plugin, "jobs/" + feature.id() + "/config.yml");

        copyMissing(defaults, config);

        int version = config.getInt("config-version", 1);
        if (version < 2) {
            migrateJobToV2(feature, config);
            version = 2;
        }

        config.set("config-version", Math.max(version, JOB_CONFIG_VERSION));
    }

    private static void migrateGlobalToV2(FileConfiguration config) {
        // v2: pogrubiony prefix Praca. To jest świadoma zmiana starej wartości na nową.
        String prefix = config.getString("messages.prefix", "");
        if (prefix.equals("#fcba03Praca &7» &f") || prefix.isBlank()) {
            config.set("messages.prefix", "#fcba03&lPraca &7» &f");
        }
    }

    private static void migrateJobToV2(JobFeature feature, FileConfiguration config) {
        // Miejsce na migracje per praca. Celowo nie nadpisujemy lokalizacji NPC/regionów/danych.
        if (feature.id().equals("window_cleaning")) {
            copyIfMissing(config, "enabled", true);
            copyIfMissing(config, "display-name", "Mycie okien");
        }
    }

    private static void copyMissing(ConfigurationSection source, ConfigurationSection target) {
        if (source == null || target == null) return;

        for (String key : source.getKeys(false)) {
            String fullPath = source.getCurrentPath() == null || source.getCurrentPath().isBlank()
                    ? key
                    : source.getCurrentPath() + "." + key;

            Object sourceValue = source.get(key);
            if (sourceValue instanceof ConfigurationSection sourceSection) {
                ConfigurationSection targetSection = target.getConfigurationSection(key);
                if (targetSection == null) targetSection = target.createSection(key);
                copyMissing(sourceSection, targetSection);
            } else if (!target.contains(key)) {
                target.set(key, sourceValue);
            }
        }
    }

    private static void copyIfMissing(FileConfiguration config, String path, Object value) {
        if (!config.contains(path)) config.set(path, value);
    }

    private static FileConfiguration loadResource(SkyRiseJobsPlugin plugin, String path) {
        var resource = plugin.getResource(path);
        if (resource == null) return new YamlConfiguration();
        return YamlConfiguration.loadConfiguration(new InputStreamReader(resource, StandardCharsets.UTF_8));
    }
}
