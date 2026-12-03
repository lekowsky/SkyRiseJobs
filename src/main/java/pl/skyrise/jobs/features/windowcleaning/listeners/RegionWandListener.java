package pl.skyrise.jobs.features.windowcleaning.listeners;

import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import pl.skyrise.jobs.features.windowcleaning.WindowCleaningFeature;

public class RegionWandListener implements Listener {

    private final WindowCleaningFeature plugin;

    public RegionWandListener(WindowCleaningFeature plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onWandUse(PlayerInteractEvent event) {
        if (event.getItem() == null) return;
        if (event.getItem().getType() != Material.STICK) return;
        if (!event.getItem().hasItemMeta()) return;
        if (!event.getItem().getItemMeta().hasCustomModelData()) return;
        if (event.getItem().getItemMeta().getCustomModelData() != 9999) return;

        event.setCancelled(true);

        if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
            plugin.getConfigManager().setRegionPos1(event.getClickedBlock().getLocation());
            plugin.sendMessage(event.getPlayer(), "§aUstawiono §ePIERWSZY §apunkt regionu.");
        } else if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            plugin.getConfigManager().setRegionPos2(event.getClickedBlock().getLocation());
            plugin.sendMessage(event.getPlayer(), "§aUstawiono §eDRUGI §apunkt regionu.");
        }
    }
}