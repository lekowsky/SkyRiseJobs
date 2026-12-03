package pl.skyrise.jobs.core.config;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import pl.skyrise.jobs.SkyRiseJobsPlugin;
import pl.skyrise.jobs.core.jobs.JobFeature;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public final class ConfigService {

    private final SkyRiseJobsPlugin plugin;
    private final Map<String, FileConfiguration> jobConfigs = new HashMap<>();
    private File rootFolder;

    public ConfigService(SkyRiseJobsPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        this.rootFolder = new File(plugin.getDataFolder(), plugin.getConfig().getString("storage.root-folder", "config"));
        if (!rootFolder.exists()) rootFolder.mkdirs();
        jobConfigs.clear();
    }

    public File getRootFolder() {
        return rootFolder;
    }

    public File getJobFolder(String jobId) {
        File folder = new File(rootFolder, jobId);
        if (!folder.exists()) folder.mkdirs();
        return folder;
    }

    public FileConfiguration loadJobConfig(JobFeature feature) {
        File file = new File(getJobFolder(feature.id()), "config.yml");
        copyDefaultJobConfig(feature, file);

        FileConfiguration config = YamlConfiguration.loadConfiguration(file);
        ConfigMigrationService.migrateJob(plugin, feature, config);
        jobConfigs.put(feature.id(), config);
        saveJobConfig(feature.id());
        return config;
    }

    public FileConfiguration getJobConfig(String jobId) {
        return jobConfigs.get(jobId);
    }

    public void saveJobConfig(String jobId) {
        FileConfiguration config = jobConfigs.get(jobId);
        if (config == null) return;
        try {
            config.save(new File(getJobFolder(jobId), "config.yml"));
        } catch (IOException exception) {
            plugin.getLogger().severe("Nie udało się zapisać konfiguracji pracy " + jobId + ": " + exception.getMessage());
        }
    }

    private void copyDefaultJobConfig(JobFeature feature, File target) {
        if (target.exists()) return;

        String resourcePath = "jobs/" + feature.id() + "/config.yml";
        try (var input = plugin.getResource(resourcePath)) {
            if (input != null) {
                plugin.saveResource(resourcePath, false);
                File copied = new File(plugin.getDataFolder(), resourcePath);
                copied.renameTo(target);
                File parent = copied.getParentFile();
                if (parent != null && parent.isDirectory()) parent.delete();
                return;
            }
        } catch (IOException ignored) {
            // JavaPlugin#getResource stream close only; fallback below.
        }

        YamlConfiguration empty = new YamlConfiguration();
        empty.set("display-name", feature.displayName());
        empty.set("enabled", true);
        try {
            empty.save(target);
        } catch (IOException exception) {
            plugin.getLogger().severe("Nie udało się utworzyć config.yml dla " + feature.id());
        }
    }

    public FileConfiguration loadBundledJobConfig(String jobId) {
        String resourcePath = "jobs/" + jobId + "/config.yml";
        var resource = plugin.getResource(resourcePath);
        if (resource == null) return new YamlConfiguration();
        return YamlConfiguration.loadConfiguration(new InputStreamReader(resource, StandardCharsets.UTF_8));
    }
}
