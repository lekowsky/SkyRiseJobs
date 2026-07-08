package pl.skyrise.jobs.features.windowcleaning.managers;

import de.oliver.fancynpcs.api.FancyNpcsPlugin;
import de.oliver.fancynpcs.api.Npc;
import de.oliver.fancynpcs.api.NpcData;
import de.oliver.fancynpcs.api.NpcManager;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import pl.skyrise.jobs.features.windowcleaning.WindowCleaningFeature;

public class NPCManager {

    private static final String BOSS_ID = "skyrisejobs_window_cleaning_boss";
    private static final String ELEVATOR_UP_ID = "skyrisejobs_window_cleaning_elevator_up";
    private static final String ELEVATOR_DOWN_ID = "skyrisejobs_window_cleaning_elevator_down";

    private static final String BOSS_DISPLAY = "<gray>Praca: <blue><bold>Mycie Okien</bold>";
    private static final String ELEVATOR_UP_DISPLAY = "<aqua>Operator windy (<green>▲</green>)";
    private static final String ELEVATOR_DOWN_DISPLAY = "<aqua>Operator windy (<red>▼</red>)";

    private final WindowCleaningFeature plugin;
    private final NpcManager npcManager;
    private Npc bossNPC;
    private Npc elevatorUpNPC;
    private Npc elevatorDownNPC;

    public NPCManager(WindowCleaningFeature plugin) {
        this.plugin = plugin;
        this.npcManager = FancyNpcsPlugin.get().getNpcManager();
    }

    public void createNPCs() {
        removeNPCs();

        Location bossLoc = plugin.getConfigManager().getBossLocation();
        if (bossLoc != null) bossNPC = createNpc(BOSS_ID, BOSS_DISPLAY, bossLoc, plugin.getConfig().getString("npc.skins.boss", "Steve"));

        Location upLoc = plugin.getConfigManager().getElevatorUpLocation();
        if (upLoc != null) elevatorUpNPC = createNpc(ELEVATOR_UP_ID, ELEVATOR_UP_DISPLAY, upLoc, plugin.getConfig().getString("npc.skins.elevator", "Alex"));

        Location downLoc = plugin.getConfigManager().getElevatorDownLocation();
        if (downLoc != null) elevatorDownNPC = createNpc(ELEVATOR_DOWN_ID, ELEVATOR_DOWN_DISPLAY, downLoc, plugin.getConfig().getString("npc.skins.elevator", "Alex"));

        npcManager.saveNpcs(false);
    }

    public void removeNPCs() {
        removeNpc(BOSS_ID, bossNPC);
        removeNpc(ELEVATOR_UP_ID, elevatorUpNPC);
        removeNpc(ELEVATOR_DOWN_ID, elevatorDownNPC);
        bossNPC = null;
        elevatorUpNPC = null;
        elevatorDownNPC = null;
        npcManager.saveNpcs(false);
    }

    private Npc createNpc(String id, String displayName, Location location, String skin) {
        NpcData data = new NpcData(id, plugin.getPlugin().getServer().getOfflinePlayer("SkyRiseJobs").getUniqueId(), location);
        data.setDisplayName(displayName);
        data.setType(EntityType.PLAYER);
        if (skin != null && !skin.isBlank()) data.setSkin(skin);
        data.setShowInTab(false);
        data.setCollidable(false);
        data.setTurnToPlayer(true);
        data.setInteractionCooldown(0.5f);

        Npc npc = FancyNpcsPlugin.get().getNpcAdapter().apply(data);
        npc.setSaveToFile(false);
        npcManager.registerNpc(npc);
        npc.create();
        npc.spawnForAll();
        return npc;
    }

    private void removeNpc(String id, Npc cached) {
        if (cached != null) destroy(cached);
        Npc existing = npcManager.getNpc(id);
        if (existing != null) destroy(existing);
    }

    private void destroy(Npc npc) {
        try { npc.removeForAll(); } catch (Exception ignored) {}
        try { npcManager.removeNpc(npc); } catch (Exception ignored) {}
    }

    public Npc getBossNPC() { return bossNPC; }
    public Npc getElevatorUpNPC() { return elevatorUpNPC; }
    public Npc getElevatorDownNPC() { return elevatorDownNPC; }
}
