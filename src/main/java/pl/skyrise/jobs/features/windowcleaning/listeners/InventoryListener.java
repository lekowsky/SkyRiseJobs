package pl.skyrise.jobs.features.windowcleaning.listeners;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.ItemStack;
import pl.skyrise.jobs.features.windowcleaning.WindowCleaningFeature;
import pl.skyrise.jobs.features.windowcleaning.minigame.WindowMinigame;

/**
 * Obsługuje wyłącznie skrzynkową minigierkę mycia okna.
 * Menu pracy i drzewko umiejętności zostały przeniesione na Dialog API.
 */
public class InventoryListener implements Listener {

    private final WindowCleaningFeature plugin;

    public InventoryListener(WindowCleaningFeature plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!event.getView().getTitle().contains("Mycie okna")) return;

        event.setCancelled(true);
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType() == Material.AIR) return;

        if (clicked.getType() == Material.LIME_WOOL) {
            if (!plugin.getJobManager().hasActiveSession(player)) return;
            WindowMinigame game = plugin.getJobManager().getSession(player).getCurrentMinigame();
            if (game != null) game.handleScrub();
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTitle().contains("Mycie okna")) event.setCancelled(true);
    }
}
