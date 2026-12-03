package pl.skyrise.jobs.features.streetview.listeners;

import de.oliver.fancynpcs.api.events.NpcInteractEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import pl.skyrise.jobs.features.streetview.StreetViewFeature;

public final class StreetViewNPCListener implements Listener {

    private final StreetViewFeature feature;

    public StreetViewNPCListener(StreetViewFeature feature) {
        this.feature = feature;
    }

    @EventHandler
    public void onInteract(NpcInteractEvent event) {
        if (feature.npcManager() == null || feature.npcManager().npc() == null) return;
        if (!event.getNpc().equals(feature.npcManager().npc())) return;
        feature.gui().openMain(event.getPlayer());
    }
}
