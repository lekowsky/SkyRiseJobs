package pl.skyrise.jobs.features.miner.listeners;

import de.oliver.fancynpcs.api.events.NpcInteractEvent;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageAbortEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import pl.skyrise.jobs.features.miner.MinerFeature;
import pl.skyrise.jobs.features.miner.managers.MinerConfig;
import pl.skyrise.jobs.features.miner.model.MineZone;
import pl.skyrise.jobs.features.miner.model.MinerSession;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Obsługa kopania, różdżki administratora i ochrony wypożyczonego kilofa. */
public final class MinerListener implements Listener {

    /** Różdżka administratora do zaznaczania stref i kopalni. */
    private static final Material WAND_MATERIAL = Material.GOLDEN_PICKAXE;

    private static final Map<UUID, Location[]> SELECTIONS = new HashMap<>();

    private final MinerFeature feature;

    public MinerListener(MinerFeature feature) { this.feature = feature; }

    public static Location[] selection(UUID uuid) {
        return SELECTIONS.computeIfAbsent(uuid, id -> new Location[2]);
    }

    public static boolean hasSelection(Player player) {
        Location[] selection = SELECTIONS.get(player.getUniqueId());
        return selection != null && selection[0] != null && selection[1] != null;
    }

    /**
     * Ochrona stref: w strefie wydobycia nie da się stawiać ani niszczyć bloków
     * (niszczenie w ramach pracy obsługuje niższy handler i kończy na work()).
     */
    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (!feature.configManager().protectZoneBlocks()) return;
        Player player = event.getPlayer();
        if (player.hasPermission("miner.admin") && feature.configManager().adminBypassZoneLock()) return;
        if (feature.manager().findZone(event.getBlock().getLocation()) == null) return;

        event.setCancelled(true);
        feature.manager().notify(player, "zone-protected");
    }

    /**
     * Blokady przy rozpoczęciu kopania:
     * - jeden górnik może kopać tylko jeden blok naraz,
     * - tego samego bloku nie może kopać dwóch graczy (nikt nie podbierze rudy).
     */
    @EventHandler(ignoreCancelled = true)
    public void onDamage(BlockDamageEvent event) {
        Player player = event.getPlayer();
        if (feature.items().heldPickaxe(player) == null) return;
        if (!feature.manager().isWorking(player)) return;

        Block block = event.getBlock();
        if (feature.manager().findZone(block.getLocation()) == null) return;

        if (feature.manager().isBlockTaken(block, player)) {
            event.setCancelled(true);
            feature.manager().notify(player, "block-busy");
            return;
        }
        if (feature.manager().isMiningOther(player, block)) {
            event.setCancelled(true);
            feature.manager().notify(player, "block-one-at-time");
            return;
        }
        feature.manager().lockBlock(player, block);
    }

    /** Gracz puścił blok - zdejmujemy blokadę. */
    @EventHandler
    public void onDamageAbort(BlockDamageAbortEvent event) {
        Player player = event.getPlayer();
        if (feature.manager().playerBlock(player) == null) return;
        if (!event.getBlock().getLocation().equals(feature.manager().playerBlock(player))) return;
        feature.manager().releasePlayerBlock(player);
    }

    /**
     * Kopanie: kilofem górnika tylko podczas pracy i tylko w strefach wydobycia.
     * Zwykłych narzędzi nie ruszamy (ochrona terenu należy do WorldGuard).
     */
    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();

        // Strefa jest zamknięta dla osób bez wymaganego poziomu - niezależnie od narzędzia.
        MineZone locked = feature.manager().findZone(event.getBlock().getLocation());
        if (locked != null && !feature.manager().canEnter(player, locked)) {
            event.setCancelled(true);
            feature.manager().notify(player, "zone-locked", "level", String.valueOf(locked.requiredLevel()));
            return;
        }

        // Ochrona strefy: własnym kilofem (albo bez pracy) nie rozkopiesz strefy wydobycia.
        if (locked != null && feature.configManager().protectZoneBlocks()
                && !(player.hasPermission("miner.admin") && feature.configManager().adminBypassZoneLock())) {
            if (feature.items().heldPickaxe(player) == null || !feature.manager().isWorking(player)) {
                event.setCancelled(true);
                feature.manager().notify(player, "zone-protected");
                return;
            }
        }

        if (feature.items().heldPickaxe(player) == null) return;

        if (!feature.manager().isWorking(player)) {
            event.setCancelled(true);
            feature.manager().notify(player, "tool-no-job");
            return;
        }

        Block block = event.getBlock();
        MineZone zone = feature.manager().findZone(block.getLocation());
        if (zone == null) {
            event.setCancelled(true);
            feature.manager().notify(player, "zone-other");
            return;
        }

        if (feature.data().level(player) < zone.requiredLevel()) {
            event.setCancelled(true);
            feature.manager().notify(player, "zone-locked", "level", String.valueOf(zone.requiredLevel()));
            return;
        }

        if (!MinerConfig.isMinable(block.getType())) return;

        // Praca: blok znika (zarobek dopisuje się do wypłaty), a po cooldownie odradza się jako surowiec.
        event.setCancelled(true);
        feature.manager().work(player, block);
    }

    /** Nie pozwalamy wejść do strefy, na którą gracz nie ma poziomu pracy. */
    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        Location to = event.getTo();
        if (to == null) return;
        Location from = event.getFrom();
        if (from.getBlockX() == to.getBlockX() && from.getBlockY() == to.getBlockY() && from.getBlockZ() == to.getBlockZ()) return;

        Player player = event.getPlayer();
        if (player.hasPermission("miner.admin") && feature.configManager().adminBypassZoneLock()) return;

        MineZone zone = feature.manager().findZone(to);
        if (zone == null) return;
        if (feature.data().level(player) >= zone.requiredLevel()) return;

        // Pozwalamy wyjść ze strefy (blokujemy tylko wchodzenie i ruch w środku).
        if (feature.manager().findZone(from) == null) {
            event.setCancelled(true);
            feature.manager().notify(player, "zone-locked", "level", String.valueOf(zone.requiredLevel()));
        }
    }

    /** To samo przy teleportacji, żeby nie dało się ominąć blokady. */
    @EventHandler
    public void onTeleport(PlayerTeleportEvent event) {
        Location to = event.getTo();
        if (to == null) return;

        Player player = event.getPlayer();
        if (player.hasPermission("miner.admin") && feature.configManager().adminBypassZoneLock()) return;

        MineZone zone = feature.manager().findZone(to);
        if (zone == null) return;
        if (feature.data().level(player) >= zone.requiredLevel()) return;

        event.setCancelled(true);
        feature.manager().notify(player, "zone-locked", "level", String.valueOf(zone.requiredLevel()));
    }

    /** Różdżka: LPM = róg 1, PPM = róg 2 (strefy wydobycia i obrys kopalni). */
    @EventHandler
    public void onWand(PlayerInteractEvent event) {
        ItemStack item = event.getItem();
        if (item == null || item.getType() != WAND_MATERIAL) return;

        Player player = event.getPlayer();
        if (!player.hasPermission("miner.admin")) return;
        if (event.getAction() != Action.LEFT_CLICK_BLOCK && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (event.getClickedBlock() == null) return;

        event.setCancelled(true);
        Location[] selection = selection(player.getUniqueId());
        if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
            selection[0] = event.getClickedBlock().getLocation();
            feature.sendSuccess(player, "Ustawiono róg 1 zaznaczenia.");
        } else {
            selection[1] = event.getClickedBlock().getLocation();
            feature.sendSuccess(player, "Ustawiono róg 2 zaznaczenia.");
        }
    }

    /**
     * Kilofa nie da się odłożyć do ramki na przedmiot ani na stojak
     * (inaczej gracz wypożyczyłby kolejny bez zwracania poprzedniego).
     */
    @EventHandler
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        Player player = event.getPlayer();
        if (feature.items().heldPickaxe(player) == null) return;
        if (!(event.getRightClicked() instanceof ItemFrame) && !(event.getRightClicked() instanceof ArmorStand)) return;

        event.setCancelled(true);
        feature.manager().notify(player, "pickaxe-protected");
    }

    /** Lejek nie może zabrać kilofa z ekwipunku. */
    @EventHandler
    public void onItemMove(InventoryMoveItemEvent event) {
        if (feature.items().pickaxeId(event.getItem()) == null) return;
        event.setCancelled(true);
    }

    /** Kilof nie może zostać wyrzucony - to by była próba kradzieży. */
    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        if (feature.items().pickaxeId(event.getItemDrop().getItemStack()) == null) return;
        event.setCancelled(true);
        feature.manager().notify(event.getPlayer(), "pickaxe-protected");
    }

    /** Kilofa nie da się schować do skrzyni, shulkera ani enderchesta. */
    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ItemStack item = event.getCurrentItem();
        if (feature.items().pickaxeId(item) == null) return;

        boolean foreignInventory = event.getClickedInventory() != null
                && !event.getClickedInventory().equals(player.getInventory());
        boolean movingOut = event.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY;

        if (foreignInventory || movingOut) {
            event.setCancelled(true);
            feature.manager().notify(player, "pickaxe-protected");
        }
    }

    /** Śmierć w kopalni = kilof przepada (kara). */
    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        if (!feature.configManager().penaltyOnDeath()) return;

        Player player = event.getEntity();
        MinerSession session = feature.manager().session(player);
        String tool = session != null ? session.toolId() : feature.manager().ownedPickaxe(player);
        if (tool == null) return;

        event.getDrops().removeIf(item -> feature.items().pickaxeId(item) != null);
        feature.manager().penalise(player, tool, true);
    }

    /**
     * Wyjście z serwera (wywaliło, crash, po prostu wyszedł): praca się anuluje,
     * kilof wraca do szefa i kaucja jest zwracana - bez żadnej kary.
     */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        SELECTIONS.remove(player.getUniqueId());
        feature.manager().releasePlayerBlock(player);

        if (feature.manager().isWorking(player)) feature.manager().cancelWithoutPenalty(player);
        else if (feature.manager().ownedPickaxe(player) != null) feature.manager().returnPickaxeAnywhere(player);
    }

    /** Kliknięcie dowolnego NPC tej pracy otwiera menu. */
    @EventHandler
    public void onNpcInteract(NpcInteractEvent event) {
        if (feature.npcManager() == null) return;
        if (!feature.npcManager().isOur(event.getNpc())) return;
        feature.gui().openMain(event.getPlayer());
    }
}
