package pl.skyrise.jobs.features.streetview.managers;

import de.oliver.fancynpcs.api.FancyNpcsPlugin;
import de.oliver.fancynpcs.api.Npc;
import de.oliver.fancynpcs.api.NpcData;
import de.oliver.fancynpcs.api.NpcManager;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import pl.skyrise.jobs.features.streetview.StreetViewFeature;

import java.util.UUID;

public final class StreetViewNPCManager {

    private static final String NPC_ID = "skyrisejobs_streetview_boss";
    private static final UUID CREATOR_UUID = UUID.fromString("2b6f7b8a-4f5f-4fb2-9f6b-2ef9efc0b001");

    private final StreetViewFeature feature;
    private final NpcManager manager;
    private Npc npc;

    public StreetViewNPCManager(StreetViewFeature feature) {
        this.feature = feature;
        this.manager = FancyNpcsPlugin.get().getNpcManager();
    }

    public void createNpc() {
        removeNpc();
        Location location = feature.configManager().npcLocation();
        if (location == null) return;

        NpcData data = new NpcData(NPC_ID, CREATOR_UUID, location);
        data.setDisplayName("<gray>Praca: <light_purple><bold>StreetView</bold>");
        data.setType(EntityType.PLAYER);
        data.setShowInTab(false);
        data.setCollidable(false);
        data.setTurnToPlayer(true);
        data.setInteractionCooldown(0.5f);
        String skin = feature.configManager().npcSkin();
        if (skin != null && !skin.isBlank()) data.setSkin(skin);

        npc = FancyNpcsPlugin.get().getNpcAdapter().apply(data);
        npc.setSaveToFile(false);
        manager.registerNpc(npc);
        npc.create();
        npc.spawnForAll();
        manager.saveNpcs(false);
    }

    public void removeNpc() {
        destroy(npc);
        destroy(manager.getNpc(NPC_ID));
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
