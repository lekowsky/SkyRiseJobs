package pl.skyrise.jobs.core.jobs;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import pl.skyrise.jobs.SkyRiseJobsPlugin;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

public final class JobRegistry {

    private final SkyRiseJobsPlugin plugin;
    private final Map<String, RegisteredJob> jobs = new LinkedHashMap<>();

    public JobRegistry(SkyRiseJobsPlugin plugin) {
        this.plugin = plugin;
    }

    public void register(JobFeature feature) {
        FileConfiguration config = plugin.configs().loadJobConfig(feature);
        JobContext context = new JobContext(plugin, feature, config);
        jobs.put(feature.id(), new RegisteredJob(feature, context));
        feature.onLoad(context);
    }

    public void enableAll() {
        jobs.values().forEach(registered -> {
            boolean enabled = registered.context().config().getBoolean("enabled", registered.feature().enabledByDefault());
            if (enabled) enable(registered.feature().id(), false);
        });
    }

    public boolean enable(String jobId, boolean saveState) {
        RegisteredJob registered = jobs.get(jobId);
        if (registered == null) return false;
        if (registered.enabled()) return true;

        if (saveState) {
            registered.context().config().set("enabled", true);
            plugin.configs().saveJobConfig(jobId);
        }

        registered.setEnabled(true);
        registered.feature().onEnable(registered.context());
        plugin.skills().loadTreeFromConfig(jobId, registered.context().config());
        return true;
    }

    public boolean disable(String jobId, boolean saveState) {
        RegisteredJob registered = jobs.get(jobId);
        if (registered == null) return false;
        if (!registered.enabled()) return true;

        registered.listeners().forEach(HandlerList::unregisterAll);
        registered.listeners().clear();
        registered.feature().onDisable(registered.context());
        plugin.skills().unregisterTree(jobId);
        registered.setEnabled(false);

        if (saveState) {
            registered.context().config().set("enabled", false);
            plugin.configs().saveJobConfig(jobId);
        }
        return true;
    }

    public void reloadAll() {
        jobs.values().forEach(registered -> reload(registered.feature().id()));
    }

    public boolean reload(String jobId) {
        RegisteredJob registered = jobs.get(jobId);
        if (registered == null) return false;

        boolean wasEnabled = registered.enabled();
        if (wasEnabled) disable(jobId, false);

        FileConfiguration config = plugin.configs().loadJobConfig(registered.feature());
        JobContext context = new JobContext(plugin, registered.feature(), config);
        registered.setContext(context);
        registered.feature().onReload(context);

        boolean shouldEnable = config.getBoolean("enabled", registered.feature().enabledByDefault());
        if (shouldEnable) enable(jobId, false);
        return true;
    }

    public void disableAll() {
        jobs.values().forEach(registered -> disable(registered.feature().id(), false));
    }

    public void registerListener(String jobId, Listener listener) {
        RegisteredJob registered = jobs.get(jobId);
        if (registered == null || !registered.enabled()) return;
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        registered.listeners().add(listener);
    }

    /** Czy moduł pracy jest aktualnie włączony. */
    public boolean isEnabled(String id) {
        RegisteredJob job = jobs.get(id);
        return job != null && job.enabled();
    }

    public Optional<RegisteredJob> get(String id) {
        return Optional.ofNullable(jobs.get(id));
    }

    public Collection<RegisteredJob> getJobs() {
        return jobs.values();
    }
}
