package pl.skyrise.jobs.core.bossbar;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import pl.skyrise.jobs.SkyRiseJobsPlugin;

public final class JobBossBarListener implements Listener {
    private final SkyRiseJobsPlugin plugin;

    public JobBossBarListener(SkyRiseJobsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (plugin.bossBars() != null) plugin.bossBars().hide(event.getPlayer());
    }
}
