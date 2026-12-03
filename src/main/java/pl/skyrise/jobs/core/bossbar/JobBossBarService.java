package pl.skyrise.jobs.core.bossbar;

import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import pl.skyrise.jobs.SkyRiseJobsPlugin;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class JobBossBarService {
    private final SkyRiseJobsPlugin plugin;
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();
    private BukkitTask task;

    public JobBossBarService(SkyRiseJobsPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stopTask();
        long interval = Math.max(5L, plugin.getConfig().getLong("bossbar.update-interval-ticks", 20L));
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 0L, interval);
    }

    public void show(Player player, String jobId, JobBossBarProvider provider) {
        if (player == null || provider == null || !plugin.getConfig().getBoolean("bossbar.enabled", true)) return;
        hide(player);
        BossBar bar = BossBar.bossBar(
                provider.title(player, Duration.ZERO),
                clamp(provider.progress(player, Duration.ZERO)),
                provider.color(),
                provider.overlay()
        );
        sessions.put(player.getUniqueId(), new Session(jobId, Instant.now(), bar, provider));
        player.showBossBar(bar);
    }

    public void hide(Player player) {
        if (player == null) return;
        hide(player.getUniqueId());
    }

    public void hide(UUID playerId) {
        Session session = sessions.remove(playerId);
        if (session == null) return;
        Player player = plugin.getServer().getPlayer(playerId);
        if (player != null) player.hideBossBar(session.bar());
    }

    public void hideAll() {
        for (UUID uuid : sessions.keySet()) hide(uuid);
        sessions.clear();
    }

    private void tick() {
        for (Map.Entry<UUID, Session> entry : sessions.entrySet()) {
            Player player = plugin.getServer().getPlayer(entry.getKey());
            if (player == null || !player.isOnline()) {
                hide(entry.getKey());
                continue;
            }
            Session session = entry.getValue();
            Duration elapsed = Duration.between(session.startedAt(), Instant.now());
            try {
                session.bar().name(session.provider().title(player, elapsed));
                session.bar().progress(clamp(session.provider().progress(player, elapsed)));
                session.bar().color(session.provider().color());
                session.bar().overlay(session.provider().overlay());
            } catch (Throwable throwable) {
                plugin.getLogger().warning("Nie udało się zaktualizować bossbara pracy " + session.jobId() + ": " + throwable.getMessage());
            }
        }
    }

    private void stopTask() {
        if (task != null) task.cancel();
        task = null;
    }

    private float clamp(float value) {
        if (Float.isNaN(value)) return 0.0F;
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    private record Session(String jobId, Instant startedAt, BossBar bar, JobBossBarProvider provider) {}
}
