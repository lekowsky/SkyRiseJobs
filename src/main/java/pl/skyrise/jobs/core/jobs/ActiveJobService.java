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
        return tryStart(player, jobId, displayName, true);
    }

    public boolean tryStart(Player player, String jobId, String displayName, boolean autoRentVehicle) {
        String current = activeJobs.get(player.getUniqueId());
        if (current != null && !current.equalsIgnoreCase(jobId)) {
            plugin.messages().sendWarning(player, "Nie możesz rozpocząć tej pracy, ponieważ wykonujesz już inne zlecenie.");
            return false;
        }
        activeJobs.put(player.getUniqueId(), jobId);
        if (autoRentVehicle && plugin.vehicles() != null) plugin.vehicles().rentForJob(player, jobId);
        return true;
    }

    public void finish(Player player, String jobId) {
        finish(player.getUniqueId(), jobId);
    }

    public void finish(UUID playerId, String jobId) {
        boolean removed = activeJobs.computeIfPresent(playerId, (uuid, current) -> current.equalsIgnoreCase(jobId) ? null : current) == null;
        if (removed) {
            if (plugin.vehicles() != null) plugin.vehicles().release(playerId);
            if (plugin.bossBars() != null) plugin.bossBars().hide(playerId);
        }
    }

    public Optional<String> activeJob(Player player) {
        return Optional.ofNullable(activeJobs.get(player.getUniqueId()));
    }

    public boolean isBusy(Player player) {
        return activeJobs.containsKey(player.getUniqueId());
    }

    public void clearAll() {
        if (plugin.vehicles() != null) plugin.vehicles().releaseAll();
        activeJobs.clear();
    }
}
