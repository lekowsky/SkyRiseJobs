package pl.skyrise.jobs.core.vehicles;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import pl.skyrise.jobs.SkyRiseJobsPlugin;

public final class VehicleRentalListener implements Listener {
    private final SkyRiseJobsPlugin plugin;

    public VehicleRentalListener(SkyRiseJobsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (plugin.vehicles() != null) plugin.vehicles().release(event.getPlayer());
    }
}
