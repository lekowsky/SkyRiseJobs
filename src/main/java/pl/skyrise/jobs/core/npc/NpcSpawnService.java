package pl.skyrise.jobs.core.npc;

import org.bukkit.plugin.Plugin;
import pl.skyrise.jobs.SkyRiseJobsPlugin;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Wspólny opóźniony spawner NPC dla wszystkich prac.
 *
 * FancyNPCs po starcie serwera potrafi nie być jeszcze gotowy do rejestracji NPC.
 * Dlatego każdy feature powinien planować spawn NPC przez ten serwis zamiast odpalać
 * createNpc/createNPCs natychmiast w onEnable.
 */
public final class NpcSpawnService {

    private final SkyRiseJobsPlugin plugin;
    private final Map<String, Runnable> pendingSpawns = new ConcurrentHashMap<>();

    public NpcSpawnService(SkyRiseJobsPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isFancyNpcsAvailable() {
        Plugin fancy = plugin.getServer().getPluginManager().getPlugin("FancyNpcs");
        return fancy != null && fancy.isEnabled();
    }

    public void schedule(String jobId, Runnable spawnTask) {
        if (jobId == null || spawnTask == null) return;
        pendingSpawns.put(jobId, spawnTask);
        long delay = Math.max(1L, plugin.getConfig().getLong("npc.spawn-delay-ticks", 100L));
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> trySpawn(jobId, 0), delay);
    }

    public void scheduleNow(String jobId, Runnable spawnTask) {
        if (jobId == null || spawnTask == null) return;
        pendingSpawns.put(jobId, spawnTask);
        plugin.getServer().getScheduler().runTask(plugin, () -> trySpawn(jobId, 0));
    }

    private void trySpawn(String jobId, int attempt) {
        Runnable task = pendingSpawns.get(jobId);
        if (task == null) return;

        if (!isFancyNpcsAvailable()) {
            int maxAttempts = Math.max(1, plugin.getConfig().getInt("npc.spawn-retry-attempts", 10));
            if (attempt >= maxAttempts) {
                plugin.getLogger().warning("Nie utworzono NPC dla " + jobId + ": FancyNpcs nie jest dostępne.");
                return;
            }
            long retryDelay = Math.max(1L, plugin.getConfig().getLong("npc.spawn-retry-delay-ticks", 40L));
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> trySpawn(jobId, attempt + 1), retryDelay);
            return;
        }

        try {
            task.run();
            pendingSpawns.remove(jobId);
        } catch (Throwable throwable) {
            plugin.getLogger().warning("Nie udało się utworzyć NPC dla " + jobId + ": " + throwable.getMessage());
        }
    }

    public void clear() {
        pendingSpawns.clear();
    }
}
