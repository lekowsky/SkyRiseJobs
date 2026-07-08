package pl.skyrise.jobs.features.volunteer.listeners;

import de.oliver.fancynpcs.api.events.NpcInteractEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import pl.skyrise.jobs.features.volunteer.VolunteerFeature;

public final class VolunteerNPCListener implements Listener {

    private final VolunteerFeature feature;

    public VolunteerNPCListener(VolunteerFeature feature) {
        this.feature = feature;
    }

    @EventHandler
    public void onClick(NpcInteractEvent event) {
        if (feature.npcManager() == null || feature.npcManager().jobNpc() == null) return;
        if (!event.getNpc().equals(feature.npcManager().jobNpc())) return;
        feature.gui().openMainMenu(event.getPlayer());
    }
}
