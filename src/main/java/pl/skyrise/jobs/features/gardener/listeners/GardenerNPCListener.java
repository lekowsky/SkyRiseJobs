package pl.skyrise.jobs.features.gardener.listeners;

import de.oliver.fancynpcs.api.events.NpcInteractEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import pl.skyrise.jobs.features.gardener.GardenerFeature;

public final class GardenerNPCListener implements Listener {
    private final GardenerFeature feature;
    public GardenerNPCListener(GardenerFeature feature){this.feature=feature;}
    @EventHandler public void onClick(NpcInteractEvent e){ if(feature.npcManager()==null || feature.npcManager().npc()==null)return; if(!e.getNpc().equals(feature.npcManager().npc()))return; feature.gui().openMain(e.getPlayer()); }
}
