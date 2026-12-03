package pl.skyrise.jobs.core.storage;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import pl.skyrise.jobs.SkyRiseJobsPlugin;
import pl.skyrise.jobs.core.config.ConfigService;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

public final class JobStorage {

    private final SkyRiseJobsPlugin plugin;
    private final ConfigService configService;
    private final Map<String, FileConfiguration> dataFiles = new HashMap<>();

    public JobStorage(SkyRiseJobsPlugin plugin, ConfigService configService) {
        this.plugin = plugin;
        this.configService = configService;
    }

    public FileConfiguration data(String jobId) {
        return dataFiles.computeIfAbsent(jobId, id -> {
            File file = new File(configService.getJobFolder(id), "data.yml");
            if (!file.exists()) {
                try {
                    file.createNewFile();
                } catch (IOException exception) {
                    plugin.getLogger().severe("Nie udało się utworzyć data.yml dla " + id);
                }
            }
            return YamlConfiguration.loadConfiguration(file);
        });
    }

    public void save(String jobId) {
        FileConfiguration data = dataFiles.get(jobId);
        if (data == null) return;
        try {
            data.save(new File(configService.getJobFolder(jobId), "data.yml"));
        } catch (IOException exception) {
            plugin.getLogger().severe("Nie udało się zapisać data.yml dla " + jobId + ": " + exception.getMessage());
        }
    }

    public void saveAll() {
        dataFiles.keySet().forEach(this::save);
    }
}
