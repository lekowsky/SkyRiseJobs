package pl.skyrise.jobs.features.gardener.listeners;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import pl.skyrise.jobs.core.gui.Gui;
import pl.skyrise.jobs.features.gardener.GardenerFeature;
import pl.skyrise.jobs.features.gardener.managers.GardenerMinigameManager;

public final class GardenerMinigameListener implements Listener {
    private final GardenerFeature feature;

    public GardenerMinigameListener(GardenerFeature feature) {
        this.feature = feature;
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        if (!(event.getInventory().getHolder() instanceof Gui gui)) return;
        if (!gui.id().equals(GardenerMinigameManager.GUI_ID)) return;
        // Zamknięcie GUI nie zabija rośliny — roślina zostaje zdiagnozowana i można spróbować ponownie.
        feature.minigame().abort(player);
    }
}
