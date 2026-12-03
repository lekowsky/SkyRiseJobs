package pl.skyrise.jobs.features.gardener.managers;

import de.oliver.fancynpcs.api.FancyNpcsPlugin;
import de.oliver.fancynpcs.api.Npc;
import de.oliver.fancynpcs.api.NpcData;
import de.oliver.fancynpcs.api.NpcManager;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import pl.skyrise.jobs.features.gardener.GardenerFeature;

public final class GardenerNPCManager {
    private static final String ID = "skyrisejobs_gardener_boss";
    private final GardenerFeature feature;
    private final NpcManager manager;
    private Npc npc;
    public GardenerNPCManager(GardenerFeature feature) { this.feature = feature; this.manager = FancyNpcsPlugin.get().getNpcManager(); }
    public void createNpc() { removeNpc(); Location loc = feature.configManager().npcLocation(); if (loc == null) return; NpcData data = new NpcData(ID, java.util.UUID.fromString("2b6f7b8a-4f5f-4fb2-9f6b-2ef9efc0b001"), loc); data.setDisplayName("<gray>Praca: <green><bold>Ogrodnik</bold>"); data.setType(EntityType.PLAYER); data.setSkin(feature.configManager().npcSkin()); data.setShowInTab(false); data.setCollidable(false); data.setTurnToPlayer(true); data.setInteractionCooldown(0.5f); npc = FancyNpcsPlugin.get().getNpcAdapter().apply(data); npc.setSaveToFile(false); manager.registerNpc(npc); npc.create(); npc.spawnForAll(); manager.saveNpcs(false); }
    public void removeNpc() { destroy(npc); destroy(manager.getNpc(ID)); npc = null; manager.saveNpcs(false); }
    private void destroy(Npc npc) { if (npc == null) return; try { npc.removeForAll(); } catch (Exception ignored) {} try { manager.removeNpc(npc); } catch (Exception ignored) {} }
    public Npc npc() { return npc; }
}
