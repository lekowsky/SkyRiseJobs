package pl.skyrise.jobs.core.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import pl.skyrise.jobs.SkyRiseJobsPlugin;
import pl.skyrise.jobs.core.jobs.JobFeature;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public final class ConfigMigrationService {

    public static final int GLOBAL_CONFIG_VERSION = 3;
    public static final int JOB_CONFIG_VERSION = 16;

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
        if (version < 3) {
            migrateGlobalToV3(config);
            version = 3;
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
        if (version < 3) {
            migrateJobToV3(feature, config, defaults);
            version = 3;
        }
        if (version < 4) {
            migrateJobToV4(feature, config, defaults);
            version = 4;
        }
        if (version < 5) {
            migrateJobToV5(feature, config, defaults);
            version = 5;
        }
        if (version < 6) {
            migrateJobToV6(feature, config, defaults);
            version = 6;
        }
        if (version < 7) {
            migrateJobToV7(feature, config, defaults);
            version = 7;
        }
        if (version < 8) {
            migrateJobToV8(feature, config, defaults);
            version = 8;
        }
        if (version < 9) {
            version = 9;
        }
        if (version < 10) {
            migrateJobToV10(feature, config);
            version = 10;
        }
        if (version < 11) {
            migrateJobToV11(feature, config);
            version = 11;
        }
        if (version < 12) {
            migrateJobToV12(feature, config);
            version = 12;
        }
        if (version < 13) {
            migrateJobToV13(feature, config);
            version = 13;
        }
        if (version < 14) {
            migrateJobToV14(feature, config, plugin);
            version = 14;
        }
        if (version < 15) {
            migrateJobToV15(feature, config, plugin);
            version = 15;
        }
        if (version < 16) {
            migrateJobToV16(feature, config, plugin);
            version = 16;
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

    private static void migrateGlobalToV3(FileConfiguration config) {
        // v3: linia kropek GPS startuje dalej przed graczem (była przyklejona do twarzy).
        // Podnosimy tylko stare/bliskie wartości, własne ustawienia powyżej 2.0 zostają.
        double startDistance = config.getDouble("mini-gps.particle.start-distance", 3.5D);
        if (startDistance < 2.0D) {
            config.set("mini-gps.particle.start-distance", 3.5D);
        }
    }

    private static void migrateJobToV13(JobFeature feature, FileConfiguration config) {
        // v13: StreetView dostaje trasy pomiarowe (routes) i drzewko umiejętności.
        // Brakujące sekcje (routes/route-scan/skills) dopisuje copyMissing z nowego JAR-a -
        // tutaj tylko upewniamy się, że sekcja routes istnieje, żeby admin mógł od razu nagrywać.
        if (feature.id().equals("streetview") || feature.id().equals("widokulicy")) {
            if (!config.contains("routes")) config.createSection("routes");
        }
    }

    /**
     * v14: naprawa błędnych nazw materiałów w tabeli loot archeologa
     * (w pierwszej wersji domyślny config miał nieistniejący POTTERY_SHARD).
     */
    private static void migrateJobToV14(JobFeature feature, FileConfiguration config, SkyRiseJobsPlugin plugin) {
        if (!feature.id().equals("archeology")) return;

        ConfigurationSection section = config.getConfigurationSection("loot");
        if (section == null) return;

        for (String id : section.getKeys(false)) {
            String path = "loot." + id + ".material";
            String name = config.getString(path, "");
            if (name == null || name.isBlank()) continue;
            if (org.bukkit.Material.matchMaterial(name) != null) continue;

            String fixed = name.toUpperCase().contains("POTTERY") ? "ARCHER_POTTERY_SHERD" : "BRICK";
            config.set(path, fixed);
            plugin.getLogger().warning("[archeology] Naprawiono materiał loot." + id + ": " + name + " -> " + fixed);
        }
    }

    /**
     * v15: archeolog - work-radius liczony jest teraz od OBRYSU stanowiska, a nie od jego środka,
     * więc stara wartość (np. 60) byłaby ogromna. Ustawiamy nową, małą wartość.
     */
    private static void migrateJobToV15(JobFeature feature, FileConfiguration config, SkyRiseJobsPlugin plugin) {
        if (!feature.id().equals("archeology")) return;
        if (!config.contains("blocks.work-radius")) return;

        config.set("blocks.work-radius", 5);
        plugin.getLogger().info("[archeology] Zaktualizowano blocks.work-radius do 5 (dystans od obrysu stanowiska).");
    }

    /**
     * v16: archeolog - nazwy ulepszeń mają być bez koloru (kolor nakłada wspólny ekran: §b§l).
     * Czyścimy stare wpisy typu "&ePewna ręka", żeby nie nadpisywały koloru w skrzynce.
     */
    private static void migrateJobToV16(JobFeature feature, FileConfiguration config, SkyRiseJobsPlugin plugin) {
        if (!feature.id().equals("archeology")) return;

        ConfigurationSection section = config.getConfigurationSection("skills");
        if (section == null) return;

        for (String id : section.getKeys(false)) {
            String path = "skills." + id + ".name";
            String name = config.getString(path, "");
            if (name == null || name.isBlank()) continue;
            if (!name.contains("&") && !name.contains("§")) continue;

            config.set(path, net.md_5.bungee.api.ChatColor.stripColor(
                    pl.skyrise.jobs.core.util.ColorUtil.color(name)));
            plugin.getLogger().info("[archeology] Usunięto kolor z nazwy ulepszenia: " + id);
        }
    }

    private static void migrateJobToV2(JobFeature feature, FileConfiguration config) {
        // Miejsce na migracje per praca. Celowo nie nadpisujemy lokalizacji NPC/regionów/danych.
        if (feature.id().equals("window_cleaning")) {
            copyIfMissing(config, "enabled", true);
            copyIfMissing(config, "display-name", "Mycie okien");
        }
    }

    private static void migrateJobToV3(JobFeature feature, FileConfiguration config, FileConfiguration defaults) {
        if (!(feature.id().equals("volunteer") || feature.id().equals("wolontariusz"))) return;

        copyIfMissing(config, "levels.max-level", defaults.getInt("levels.max-level", 5));
        ConfigurationSection defaultXp = defaults.getConfigurationSection("levels.xp-per-level");
        if (defaultXp != null) copyMissing(defaultXp, getOrCreateSection(config, "levels.xp-per-level"));

        // Zmiana farmerskich zwierząt: stare Świnia/Owca/Krowa są usuwane, zostają Koza/Osioł/Lama.
        config.set("animals.pig", null);
        config.set("animals.sheep", null);
        config.set("animals.cow", null);
        copyAnimal(defaults, config, "dog");
        copyAnimal(defaults, config, "cat");
        copyAnimal(defaults, config, "rabbit");
        copyAnimal(defaults, config, "parrot");
        copyAnimal(defaults, config, "fox");
        copyAnimal(defaults, config, "goat");
        copyAnimal(defaults, config, "donkey");
        copyAnimal(defaults, config, "llama");
    }

    private static void migrateJobToV4(JobFeature feature, FileConfiguration config, FileConfiguration defaults) {
        if (!(feature.id().equals("volunteer") || feature.id().equals("wolontariusz"))) return;

        // Pies i kot mają ten sam, najniższy mnożnik. Farmerskie idą kolejno: Koza -> Osioł -> Lama.
        copyAnimal(defaults, config, "dog");
        copyAnimal(defaults, config, "cat");
        copyAnimal(defaults, config, "goat");
        copyAnimal(defaults, config, "donkey");
        copyAnimal(defaults, config, "llama");
    }

    private static void migrateJobToV5(JobFeature feature, FileConfiguration config, FileConfiguration defaults) {
        if (!(feature.id().equals("volunteer") || feature.id().equals("wolontariusz"))) return;
        ConfigurationSection source = defaults.getConfigurationSection("skills");
        ConfigurationSection target = getOrCreateSection(config, "skills");
        if (source != null) copyMissing(source, target);
    }

    private static void migrateJobToV6(JobFeature feature, FileConfiguration config, FileConfiguration defaults) {
        if (!(feature.id().equals("volunteer") || feature.id().equals("wolontariusz"))) return;

        ConfigurationSection defaultLevels = defaults.getConfigurationSection("levels");
        if (defaultLevels != null) config.set("levels", defaultLevels.getValues(true));
        copyAnimal(defaults, config, "dog");
        copyAnimal(defaults, config, "cat");
        copyAnimal(defaults, config, "rabbit");
        copyAnimal(defaults, config, "parrot");
        copyAnimal(defaults, config, "fox");
        copyAnimal(defaults, config, "goat");
        copyAnimal(defaults, config, "donkey");
        copyAnimal(defaults, config, "llama");

        ConfigurationSection defaultSkills = defaults.getConfigurationSection("skills");
        if (defaultSkills != null) {
            for (String skillId : defaultSkills.getKeys(false)) {
                config.set("skills." + skillId + ".required-player-level", defaults.getInt("skills." + skillId + ".required-player-level", 0));
            }
        }
    }

    private static void migrateJobToV7(JobFeature feature, FileConfiguration config, FileConfiguration defaults) {
        switch (feature.id()) {
            case "window_cleaning" -> {
                config.set("max-level", 5);
                copyMissing(defaults.getConfigurationSection("xp-per-level"), getOrCreateSection(config, "xp-per-level"));
                ConfigurationSection defaultSkills = defaults.getConfigurationSection("skills");
                if (defaultSkills != null) copyMissing(defaultSkills, getOrCreateSection(config, "skills"));
            }
            case "volunteer", "wolontariusz" -> {
                config.set("levels.max-level", 5);
                ConfigurationSection defaultVolunteerXp = defaults.getConfigurationSection("levels.xp-per-level");
                if (defaultVolunteerXp != null) config.set("levels.xp-per-level", defaultVolunteerXp.getValues(true));
                ConfigurationSection defaultSkills = defaults.getConfigurationSection("skills");
                if (defaultSkills != null) config.set("skills", defaultSkills.getValues(true));
            }
            case "gardener", "ogrodnik", "streetview", "widokulicy" -> {
                config.set("settings.max-level", 5);
                ConfigurationSection defaultXp = defaults.getConfigurationSection("settings.xp-per-level");
                if (defaultXp != null) config.set("settings.xp-per-level", defaultXp.getValues(true));
                ConfigurationSection defaultSkills = defaults.getConfigurationSection("skills");
                if (defaultSkills != null) copyMissing(defaultSkills, getOrCreateSection(config, "skills"));
            }
        }
    }

    private static void migrateJobToV8(JobFeature feature, FileConfiguration config, FileConfiguration defaults) {
        switch (feature.id()) {
            case "window_cleaning" -> {
                config.set("max-level", 5);
                config.set("skills.szybsze_szorowanie.required-player-level", 0);
                config.set("skills.wytrzymalosc.required-player-level", 1);
                config.set("skills.wieksza_strefa.required-player-level", 2);
                config.set("skills.czysta_robota.required-player-level", 3);
                config.set("skills.darmowe_namaczanie.required-player-level", 4);
                config.set("skills.bonus_za_komplet.required-player-level", 5);
            }
            case "volunteer", "wolontariusz" -> {
                config.set("levels.max-level", 5);
                ConfigurationSection defaultVolunteerXp = defaults.getConfigurationSection("levels.xp-per-level");
                if (defaultVolunteerXp != null) config.set("levels.xp-per-level", defaultVolunteerXp.getValues(true));
                for (String animal : new String[]{"dog", "cat", "rabbit", "parrot", "fox", "goat", "donkey", "llama"}) copyAnimal(defaults, config, animal);
                ConfigurationSection defaultVolunteerSkills = defaults.getConfigurationSection("skills");
                if (defaultVolunteerSkills != null) config.set("skills", defaultVolunteerSkills.getValues(true));
            }
            case "gardener", "ogrodnik", "streetview", "widokulicy" -> {
                config.set("settings.max-level", 5);
                ConfigurationSection defaultXp = defaults.getConfigurationSection("settings.xp-per-level");
                if (defaultXp != null) config.set("settings.xp-per-level", defaultXp.getValues(true));
                ConfigurationSection defaultSkills = defaults.getConfigurationSection("skills");
                if (defaultSkills != null) copyMissing(defaultSkills, getOrCreateSection(config, "skills"));
            }
        }
    }

    private static void migrateJobToV10(JobFeature feature, FileConfiguration config) {
        if (!(feature.id().equals("streetview") || feature.id().equals("widokulicy"))) return;

        // v10: domyślny przejazd pomiarowy StreetView wydłużony z 12s do 50s.
        // Nadpisujemy tylko starą wartość domyślną, żeby nie psuć ręcznie ustawionych configów.
        if (config.getInt("scan.duration-seconds", 12) == 12) {
            config.set("scan.duration-seconds", 50);
        }
    }

    private static void migrateJobToV11(JobFeature feature, FileConfiguration config) {
        if (!(feature.id().equals("streetview") || feature.id().equals("widokulicy"))) return;

        copyIfMissing(config, "scan.grace-seconds", 5);
        if (config.getDouble("scan.quality-penalty", 0.05D) >= 0.05D) {
            config.set("scan.quality-penalty", 0.01D);
        }
    }

    private static void migrateJobToV12(JobFeature feature, FileConfiguration config) {
        if (!(feature.id().equals("streetview") || feature.id().equals("widokulicy"))) return;

        // v12: domyślny czas skanu skrócony z 50s do 35s.
        // Nadpisujemy tylko poprzednią wartość domyślną.
        if (config.getInt("scan.duration-seconds", 50) == 50) {
            config.set("scan.duration-seconds", 35);
        }
    }

    private static void copyAnimal(FileConfiguration defaults, FileConfiguration config, String animalId) {
        ConfigurationSection source = defaults.getConfigurationSection("animals." + animalId);
        if (source == null) return;
        config.set("animals." + animalId, source.getValues(true));
    }

    private static ConfigurationSection getOrCreateSection(FileConfiguration config, String path) {
        ConfigurationSection section = config.getConfigurationSection(path);
        return section != null ? section : config.createSection(path);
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
