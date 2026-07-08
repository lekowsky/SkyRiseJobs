package pl.skyrise.jobs.features.volunteer.managers;

import de.oliver.fancynpcs.api.FancyNpcsPlugin;
import de.oliver.fancynpcs.api.Npc;
import de.oliver.fancynpcs.api.NpcData;
import de.oliver.fancynpcs.api.NpcManager;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import pl.skyrise.jobs.features.volunteer.VolunteerFeature;

public final class VolunteerNPCManager {

    private static final String NPC_ID = "skyrisejobs_volunteer_boss";

    private final VolunteerFeature feature;
    private final NpcManager manager;
    private Npc jobNpc;

    public VolunteerNPCManager(VolunteerFeature feature) {
        this.feature = feature;
        this.manager = FancyNpcsPlugin.get().getNpcManager();
    }

    public void createNpc() {
        removeNpc();
        Location location = feature.configManager().npcLocation();
        if (location == null) return;

        NpcData data = new NpcData(NPC_ID, feature.plugin().getServer().getOfflinePlayer("SkyRiseJobs").getUniqueId(), location);
        data.setDisplayName("<gray>Praca: <#FFB347><bold>Wolontariusz</bold>");
        data.setType(EntityType.PLAYER);
        String skin = feature.config().getString("npc.skin", "Steve");
        if (skin != null && !skin.isBlank()) data.setSkin(skin);
        data.setShowInTab(false);
        data.setCollidable(false);
        data.setTurnToPlayer(true);
        data.setInteractionCooldown(0.5f);

        jobNpc = FancyNpcsPlugin.get().getNpcAdapter().apply(data);
        jobNpc.setSaveToFile(false);
        manager.registerNpc(jobNpc);
        jobNpc.create();
        jobNpc.spawnForAll();
        manager.saveNpcs(false);
    }

    public void removeNpc() {
        destroy(jobNpc);
        destroy(manager.getNpc(NPC_ID));
        jobNpc = null;
        manager.saveNpcs(false);
    }

    private void destroy(Npc npc) {
        if (npc == null) return;
        try { npc.removeForAll(); } catch (Exception ignored) {}
        try { manager.removeNpc(npc); } catch (Exception ignored) {}
    }

    public Npc jobNpc() {
        return jobNpc;
    }
}
