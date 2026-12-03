package pl.skyrise.jobs.core.gps;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import pl.skyrise.jobs.SkyRiseJobsPlugin;

public final class MiniGpsListener implements Listener {
    private final SkyRiseJobsPlugin plugin;

    public MiniGpsListener(SkyRiseJobsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (plugin.gps() != null) plugin.gps().remove(event.getPlayer().getUniqueId());
    }
}
