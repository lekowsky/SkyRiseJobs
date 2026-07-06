package pl.skyrise.jobs.core.jobs;

import org.bukkit.configuration.file.FileConfiguration;
import pl.skyrise.jobs.SkyRiseJobsPlugin;

public record JobContext(
        SkyRiseJobsPlugin plugin,
        JobFeature feature,
        FileConfiguration config
) {

    public String id() {
        return feature.id();
    }

    public String displayName() {
        return feature.displayName();
    }
}
