package pl.skyrise.jobs.features.lumberjack.listeners;

import de.oliver.fancynpcs.api.events.NpcInteractEvent;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import pl.skyrise.jobs.features.lumberjack.managers.LumberjackConfig;
import pl.skyrise.jobs.features.lumberjack.LumberjackFeature;
import pl.skyrise.jobs.features.lumberjack.managers.LumberjackConfig;
import pl.skyrise.jobs.features.lumberjack.model.Station;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class LumberjackListener implements Listener {

    /** Różdżka administratora do zaznaczania stanowisk. */
    private static final Material WAND_MATERIAL = Material.GOLDEN_AXE;

    private static final Map<UUID, Location[]> SELECTIONS = new HashMap<>();

    private final LumberjackFeature feature;

    public LumberjackListener(LumberjackFeature feature) { this.feature = feature; }

    public static Location[] selection(UUID uuid) {
        return SELECTIONS.computeIfAbsent(uuid, id -> new Location[2]);
    }

    /**
     * Praca: niszczenie bloku drewna na stanowisku.
     * Niszczenie NIE jest blokowane przez plugin (ochrona terenu należy do WorldGuard).
     * Gdy pracujący gracz zniszczy blok odpowiednią siekierą, blok przechodzi do kolejnego etapu
     * zamiast zniknąć.
     */
    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();

        // Siekiera drwala działa tylko podczas pracy drwala - poza nią blokujemy rąbanie.
        if (!feature.manager().canUseAxe(player)) {
            event.setCancelled(true);
            return;
        }

        Block block = event.getBlock();

        // Siekiera drwala zadziała TYLKO na drewnie stanowiska - poza nim nie da się rąbać.
        if (!feature.manager().canUseAxeOn(player, block)) {
            event.setCancelled(true);
            return;
        }

        boolean stationWood = LumberjackConfig.isWood(block.getType()) && feature.manager().isStationBlock(block);
        if (stationWood && feature.manager().isWorking(player)) {
            // Praca: zniszczenie zamienia blok w kolejny etap zamiast go usuwać.
            event.setCancelled(true);
            feature.manager().work(player, block);
        }
        // Bez naszej siekiery / poza stanowiskiem niszczenie jest zwyczajne (ewentualnie chroni WorldGuard).
    }

    /** Podpowiedź po kliknięciu PPM na drewno stanowiska (LPM = praca). */
    @EventHandler
    public void onRightClick(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player player = event.getPlayer();
        // Poza pracą blokujemy okorowywanie naszą siekierą (vanilla PPM siekierą na kłodę).
        if (!feature.manager().canUseAxe(player)) {
            event.setCancelled(true);
            return;
        }
        Block block = event.getClickedBlock();
        if (block == null) return;

        // PPM siekierą (vanilla okorowywanie) - też tylko na drewnie stanowiska.
        boolean ourAxe = feature.items().axeLevel(player.getInventory().getItemInMainHand()) > 0;
        if (!ourAxe || !LumberjackConfig.isWood(block.getType())) return;

        if (!feature.manager().canUseAxeOn(player, block)) {
            event.setCancelled(true);
            return;
        }
        if (feature.manager().isWorking(player) && feature.manager().isStationBlock(block)) {
            // PPM na drewnie stanowiska w trakcie pracy: vanilla okorowywanie od razu "robiło etap",
            // więc blokujemy je - praca idzie tylko przez rąbanie (LPM).
            event.setCancelled(true);
            feature.manager().notify(player, "hint", "axe", feature.configManager().toolName(Math.max(1, feature.items().allowedAxeLevel(player))));
        }
    }

    @EventHandler
    public void onNpcInteract(NpcInteractEvent event) {
        if (feature.npcManager() == null || feature.npcManager().npc() == null) return;
        if (!event.getNpc().equals(feature.npcManager().npc())) return;
        feature.gui().openMain(event.getPlayer());
    }

    /** Różdżka: LPM = róg 1, PPM = róg 2. */
    @EventHandler
    public void onWand(PlayerInteractEvent event) {
        if (event.getItem() == null || event.getItem().getType() != WAND_MATERIAL) return;
        if (!event.getPlayer().hasPermission("lumberjack.admin")) return;
        if (event.getClickedBlock() == null) return;

        event.setCancelled(true);
        Location[] selection = selection(event.getPlayer().getUniqueId());
        if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
            selection[0] = event.getClickedBlock().getLocation();
            feature.sendSuccess(event.getPlayer(), "Ustawiono róg 1 stanowiska.");
        } else if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            selection[1] = event.getClickedBlock().getLocation();
            feature.sendSuccess(event.getPlayer(), "Ustawiono róg 2 stanowiska.");
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        SELECTIONS.remove(event.getPlayer().getUniqueId());
        if (feature.manager().isWorking(event.getPlayer())) feature.manager().cancel(event.getPlayer());
    }

    public static boolean hasSelection(Player player) {
        Location[] selection = SELECTIONS.get(player.getUniqueId());
        return selection != null && selection[0] != null && selection[1] != null;
    }

    public static List<String> slotData(World world, List<Station.Slot> slots) {
        List<String> data = new ArrayList<>();
        for (Station.Slot slot : slots) data.add(slot.serialize());
        return data;
    }
}
