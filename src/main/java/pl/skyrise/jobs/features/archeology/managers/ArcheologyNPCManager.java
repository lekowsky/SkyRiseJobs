package pl.skyrise.jobs.features.archeology.managers;

import de.oliver.fancynpcs.api.FancyNpcsPlugin;
import de.oliver.fancynpcs.api.Npc;
import de.oliver.fancynpcs.api.NpcData;
import de.oliver.fancynpcs.api.NpcManager;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import pl.skyrise.jobs.features.archeology.ArcheologyFeature;

import java.util.UUID;

public final class ArcheologyNPCManager {
    private static final String ID = "skyrisejobs_archeology_boss";
    /** Stały UUID twórcy NPC (żaden realny gracz) - wymagany przez FancyNpcs. */
    private static final UUID CREATOR_UUID = UUID.fromString("2b6f7b8a-4f5f-4fb2-9f6b-2ef9efc0b001");
    private final ArcheologyFeature feature;
    private final NpcManager manager;
    private Npc npc;
    
    public ArcheologyNPCManager(ArcheologyFeature feature) {
        this.feature = feature;
        this.manager = FancyNpcsPlugin.get().getNpcManager();
    }

    /**
     * Tworzy NPC szefa archeologów (FancyNpcs). Wywoływane z opóźnieniem przez NpcSpawnService,
     * żeby FancyNpcs zdążyło się załadować.
     */
    public void createNpc() {
        removeNpc();
        Location location = feature.configManager().npcLocation();
        if (location == null) return;

        NpcData data = new NpcData(ID, CREATOR_UUID, location);
        data.setDisplayName("<gray>Praca: &#e8e005<bold>Archeolog</bold>");
        data.setType(EntityType.PLAYER);
        data.setSkin(feature.configManager().npcSkin());
        data.setShowInTab(false);
        data.setCollidable(false);
        data.setTurnToPlayer(true);
        data.setInteractionCooldown(0.5f);

        npc = FancyNpcsPlugin.get().getNpcAdapter().apply(data);
        npc.setSaveToFile(false);
        manager.registerNpc(npc);
        npc.create();
        npc.spawnForAll();
        manager.saveNpcs(false);
    }
    /** Usuwa NPC z świata i z menedżera FancyNpcs. */
    public void removeNpc() {
        destroy(npc);
        destroy(manager.getNpc(ID));
        npc = null;
        manager.saveNpcs(false);
    }
    private void destroy(Npc npc) {
        if (npc == null) return;
        try { npc.removeForAll(); } catch (Exception ignored) {}
        try { manager.removeNpc(npc); } catch (Exception ignored) {}
    }

    public Npc npc() { return npc; }
}
