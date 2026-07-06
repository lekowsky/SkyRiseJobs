package pl.skyrise.jobs.features.windowcleaning.managers;

import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.NPC;
import net.citizensnpcs.api.npc.NPCRegistry;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import pl.skyrise.jobs.features.windowcleaning.WindowCleaningFeature;

import java.util.ArrayList;
import java.util.List;

public class NPCManager {

    private static final String BOSS_NAME = "§7Praca: §9§lMycie Okien";
    private static final String ELEVATOR_UP_NAME = "§bOperator windy (§a▲§b)";
    private static final String ELEVATOR_DOWN_NAME = "§bOperator windy (§c▼§b)";

    private final WindowCleaningFeature plugin;
    private final NPCRegistry npcRegistry;
    private NPC bossNPC;
    private NPC elevatorUpNPC;
    private NPC elevatorDownNPC;

    public NPCManager(WindowCleaningFeature plugin) {
        this.plugin = plugin;
        this.npcRegistry = CitizensAPI.getNPCRegistry();
    }

    public void createNPCs() {
        removeNPCs();

        Location bossLoc = plugin.getConfigManager().getBossLocation();
        if (bossLoc != null) {
            bossNPC = createAndSaveNpc("boss", BOSS_NAME, bossLoc);
        }

        Location upLoc = plugin.getConfigManager().getElevatorUpLocation();
        if (upLoc != null) {
            elevatorUpNPC = createAndSaveNpc("elevator-up", ELEVATOR_UP_NAME, upLoc);
        }

        Location downLoc = plugin.getConfigManager().getElevatorDownLocation();
        if (downLoc != null) {
            elevatorDownNPC = createAndSaveNpc("elevator-down", ELEVATOR_DOWN_NAME, downLoc);
        }

        npcRegistry.saveToStore();
        plugin.saveConfig();
    }

    /**
     * Usuwa zarówno NPC utworzone w aktualnej sesji pluginu, jak i stare NPC zapisane przez Citizens
     * po poprzednich wersjach JAR-a/restartach. Dzięki temu po podmianie JAR-a nie zostają duplikaty.
     */
    public void removeNPCs() {
        destroyAndDeregister(bossNPC);
        destroyAndDeregister(elevatorUpNPC);
        destroyAndDeregister(elevatorDownNPC);
        bossNPC = null;
        elevatorUpNPC = null;
        elevatorDownNPC = null;

        removeSavedNpcById("boss");
        removeSavedNpcById("elevator-up");
        removeSavedNpcById("elevator-down");
        removeLegacyWindowCleaningNPCsByName();

        npcRegistry.saveToStore();
        clearSavedNpcIds();
        plugin.saveConfig();
    }

    private NPC createAndSaveNpc(String key, String name, Location location) {
        NPC npc = npcRegistry.createNPC(EntityType.PLAYER, name);
        npc.spawn(location);
        npc.setProtected(true);
        plugin.getConfig().set("npc.ids." + key, npc.getId());
        return npc;
    }

    private void removeSavedNpcById(String key) {
        int id = plugin.getConfig().getInt("npc.ids." + key, -1);
        if (id < 0) return;
        NPC npc = npcRegistry.getById(id);
        destroyAndDeregister(npc);
    }

    private void removeLegacyWindowCleaningNPCsByName() {
        List<NPC> toRemove = new ArrayList<>();
        for (NPC npc : npcRegistry.sorted()) {
            if (isWindowCleaningNpc(npc)) toRemove.add(npc);
        }
        toRemove.forEach(this::destroyAndDeregister);
    }

    private boolean isWindowCleaningNpc(NPC npc) {
        if (npc == null) return false;
        String name = npc.getName();
        String fullName = npc.getFullName();
        String rawName = npc.getRawName();
        return isWindowCleaningNpcName(name) || isWindowCleaningNpcName(fullName) || isWindowCleaningNpcName(rawName);
    }

    private boolean isWindowCleaningNpcName(String name) {
        return BOSS_NAME.equals(name)
                || ELEVATOR_UP_NAME.equals(name)
                || ELEVATOR_DOWN_NAME.equals(name)
                || "Praca: Mycie Okien".equalsIgnoreCase(stripColor(name))
                || "Operator windy (▲)".equalsIgnoreCase(stripColor(name))
                || "Operator windy (▼)".equalsIgnoreCase(stripColor(name));
    }

    private String stripColor(String text) {
        if (text == null) return "";
        return text.replaceAll("§[0-9A-FK-ORa-fk-or]", "");
    }

    private void destroyAndDeregister(NPC npc) {
        if (npc == null) return;
        try {
            if (npc.isSpawned()) npc.despawn();
        } catch (Exception ignored) {
        }
        try {
            npc.destroy();
        } catch (Exception ignored) {
        }
        try {
            npcRegistry.deregister(npc);
        } catch (Exception ignored) {
        }
    }

    private void clearSavedNpcIds() {
        plugin.getConfig().set("npc.ids.boss", null);
        plugin.getConfig().set("npc.ids.elevator-up", null);
        plugin.getConfig().set("npc.ids.elevator-down", null);
    }

    public NPC getBossNPC() { return bossNPC; }
    public NPC getElevatorUpNPC() { return elevatorUpNPC; }
    public NPC getElevatorDownNPC() { return elevatorDownNPC; }
}
