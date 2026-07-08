package pl.skyrise.jobs.core.jobs;

import org.bukkit.entity.Player;
import pl.skyrise.jobs.SkyRiseJobsPlugin;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ActiveJobService {

    private final SkyRiseJobsPlugin plugin;
    private final Map<UUID, String> activeJobs = new ConcurrentHashMap<>();

    public ActiveJobService(SkyRiseJobsPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean tryStart(Player player, String jobId, String displayName) {
        String current = activeJobs.get(player.getUniqueId());
        if (current != null && !current.equalsIgnoreCase(jobId)) {
            plugin.messages().sendWarning(player, "Nie możesz rozpocząć tej pracy, ponieważ wykonujesz już inne zlecenie.");
            return false;
        }
        activeJobs.put(player.getUniqueId(), jobId);
        return true;
    }

    public void finish(Player player, String jobId) {
        finish(player.getUniqueId(), jobId);
    }

    public void finish(UUID playerId, String jobId) {
        activeJobs.computeIfPresent(playerId, (uuid, current) -> current.equalsIgnoreCase(jobId) ? null : current);
    }

    public Optional<String> activeJob(Player player) {
        return Optional.ofNullable(activeJobs.get(player.getUniqueId()));
    }

    public boolean isBusy(Player player) {
        return activeJobs.containsKey(player.getUniqueId());
    }

    public void clearAll() {
        activeJobs.clear();
    }
}
