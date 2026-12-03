package pl.skyrise.jobs.features.miner.managers;

import de.oliver.fancynpcs.api.FancyNpcsPlugin;
import de.oliver.fancynpcs.api.Npc;
import de.oliver.fancynpcs.api.NpcData;
import de.oliver.fancynpcs.api.NpcManager;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import pl.skyrise.jobs.features.miner.MinerFeature;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * NPC szefów kopalni (FancyNpcs). Jeden NPC może obsługiwać wiele stref,
 * a strefa może wskazywać własnego NPC (pole "npc" w configu strefy).
 */
public final class MinerNPCManager {

    private static final String PREFIX = "skyrisejobs_miner_";
    /** Stały UUID twórcy NPC (żaden realny gracz) - wymagany przez FancyNpcs. */
    private static final UUID CREATOR_UUID = UUID.fromString("2b6f7b8a-4f5f-4fb2-9f6b-2ef9efc0b006");

    private final MinerFeature feature;
    private final NpcManager manager;
    private final Map<String, Npc> npcs = new HashMap<>();

    public MinerNPCManager(MinerFeature feature) {
        this.feature = feature;
        this.manager = FancyNpcsPlugin.get().getNpcManager();
    }

    /** Tworzy (albo odtwarza) wszystkich NPC z configu. */
    public void createNpcs() {
        removeAll();
        for (String id : feature.configManager().npcIds()) create(id);
    }

    /** Tworzy (albo odtwarza) jednego NPC. */
    public void create(String id) {
        if (id == null || id.isBlank()) return;
        String key = id.toLowerCase();
        remove(key);

        Location location = feature.configManager().npcLocation(key);
        if (location == null) return;

        NpcData data = new NpcData(PREFIX + key, CREATOR_UUID, location);
        data.setDisplayName("<gray>Praca: " + feature.configManager().colorForNpc() + "<bold>Gornik</bold>");
        data.setType(EntityType.PLAYER);
        data.setSkin(feature.configManager().npcSkin(key));
        data.setShowInTab(false);
        data.setCollidable(false);
        data.setTurnToPlayer(true);
        data.setInteractionCooldown(0.5f);

        Npc npc = FancyNpcsPlugin.get().getNpcAdapter().apply(data);
        npc.setSaveToFile(false);
        manager.registerNpc(npc);
        npc.create();
        npc.spawnForAll();
        npcs.put(key, npc);
        manager.saveNpcs(false);
    }

    public void remove(String id) {
        if (id == null) return;
        String key = id.toLowerCase();
        destroy(npcs.remove(key));
        destroy(manager.getNpc(PREFIX + key));
        manager.saveNpcs(false);
    }

    public void removeAll() {
        for (String key : new java.util.ArrayList<>(npcs.keySet())) remove(key);
    }

    private void destroy(Npc npc) {
        if (npc == null) return;
        try { npc.removeForAll(); } catch (Exception ignored) {}
        try { manager.removeNpc(npc); } catch (Exception ignored) {}
    }

    /** Czy dany NPC (po obiekcie FancyNpcs) należy do tej pracy. */
    public boolean isOur(Npc npc) {
        if (npc == null) return false;
        for (Npc ours : npcs.values()) {
            if (ours != null && ours.equals(npc)) return true;
        }
        return false;
    }

    public Npc npc(String id) { return npcs.get(id == null ? "" : id.toLowerCase()); }
}
