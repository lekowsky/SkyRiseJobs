package pl.skyrise.jobs.features.archeology.listeners;

import de.oliver.fancynpcs.api.events.NpcInteractEvent;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ItemDespawnEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemBreakEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import pl.skyrise.jobs.features.archeology.ArcheologyFeature;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class ArcheologyListener implements Listener {

    /** Różdżka do zaznaczania stanowiska. */
    private static final Material WAND_MATERIAL = Material.BONE;

    private static final Map<UUID, Location[]> SELECTIONS = new HashMap<>();

    private final ArcheologyFeature feature;

    public ArcheologyListener(ArcheologyFeature feature) { this.feature = feature; }

    public static Location[] selection(UUID uuid) {
        return SELECTIONS.computeIfAbsent(uuid, id -> new Location[2]);
    }

    /** Znalezisko może podnieść tylko gracz, który wykopał blok - bez komunikatów na czacie. */
    @EventHandler
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        org.bukkit.entity.Item item = event.getItem();
        if (!feature.manager().isClaimed(item.getUniqueId())) return;

        if (feature.manager().canPickUp(player, item.getUniqueId())) {
            feature.manager().clearFind(item.getUniqueId());
            return;
        }
        event.setCancelled(true);
        feature.manager().playDenySound(player);
    }

    @EventHandler
    public void onItemDespawn(ItemDespawnEvent event) {
        feature.manager().clearFind(event.getEntity().getUniqueId());
    }

    // ---------------- OCHRONA PĘDZLA ----------------

    /**
     * "Pewna ręka": szansa, że czyszczenie nie zabierze wytrzymałości pędzla.
     */
    @EventHandler
    public void onItemDamage(PlayerItemDamageEvent event) {
        if (!feature.items().isBrush(event.getItem())) return;
        double chance = feature.manager().skillBonus(event.getPlayer(), "steady_hand", "durability-save-chance-per-level", 0.20D);
        if (chance > 0.0D && Math.random() < chance) event.setCancelled(true);
    }

    /** Pędzel zużył się - informujemy, że nowy można kupić u szefa. */
    @EventHandler
    public void onItemBreak(PlayerItemBreakEvent event) {
        if (!feature.items().isBrush(event.getBrokenItem())) return;
        feature.manager().notifyBrushBroken(event.getPlayer());
    }

    /** Nie można wyrzucić pędzla. */
    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        if (!feature.items().isBrush(event.getItemDrop().getItemStack())) return;
        event.setCancelled(true);
    }

    /** Nie można przełożyć pędzla do skrzyni, enderchestu, shulkera ani w inne miejsce w ekwipunku. */
    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!feature.items().isBrush(event.getCurrentItem()) && !feature.items().isBrush(event.getCursor())) return;
        event.setCancelled(true);
    }

    /** Nie można przeciągać pędzla po ekwipunku. */
    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!feature.items().isBrush(event.getOldCursor()) && !feature.items().isBrush(event.getCursor())) return;
        event.setCancelled(true);
    }

    /** Nie można przełożyć pędzla do drugiej ręki. */
    @EventHandler
    public void onSwapHands(PlayerSwapHandItemsEvent event) {
        if (!feature.items().isBrush(event.getMainHandItem()) && !feature.items().isBrush(event.getOffHandItem())) return;
        event.setCancelled(true);
    }

    /** Różdżka regionu: LPM = punkt 1, PPM = punkt 2. */
    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (event.getClickedBlock() == null) return;

        if (feature.items().isBrush(event.getItem())) {
            handleBrush(event, player, event.getClickedBlock());
            return;
        }

        Block block = event.getClickedBlock();
        boolean suspicious = feature.configManager().isExcavatable(block.getType());

        // Ochrona stanowiska: nie wolno niszczyć podejrzanych bloków.
        if (suspicious && feature.configManager().inRegion(block.getLocation())
                && event.getAction() == Action.LEFT_CLICK_BLOCK && !player.hasPermission("archeology.admin")) {
            event.setCancelled(true);
            feature.texts().send(player, "use-brush");
        }
    }

    /** Użycie pędzla na podejrzanym bloku. */
    private void handleBrush(PlayerInteractEvent event, Player player, Block block) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        if (!feature.configManager().isExcavatable(block.getType())) return;

        if (!feature.manager().isWorking(player)) {
            event.setCancelled(true);
            feature.texts().send(player, "no-active");
            return;
        }
        if (!feature.configManager().inRegion(block.getLocation())) {
            event.setCancelled(true);
            feature.texts().send(player, "outside-region");
            return;
        }
        // Rejestracja czyszczenia. Zwraca false, gdy blok czyści już ktoś inny -
        // wtedy blokujemy użycie i dajemy tylko dźwięk (bez komunikatu na czacie).
        if (!feature.manager().registerBrushing(player, block)) {
            event.setCancelled(true);
            feature.manager().playDenySound(player);
        }
    }

    /** Ochrona stanowiska: nie wolno kopać podejrzanych bloków. */
    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (!feature.configManager().isExcavatable(block.getType())) return;
        if (!feature.configManager().inRegion(block.getLocation())) return;
        if (event.getPlayer().hasPermission("archeology.admin")) return;

        event.setCancelled(true);
        feature.texts().send(event.getPlayer(), "use-brush");
    }

    /** Kliknięcie szefa otwiera menu pracy. */
    @EventHandler
    public void onNpcInteract(NpcInteractEvent event) {
        if (feature.npcManager() == null || feature.npcManager().npc() == null) return;
        if (!event.getNpc().equals(feature.npcManager().npc())) return;
        feature.gui().openMain(event.getPlayer());
    }

    /** Po wyjściu gracza zwalniamy jego znaleziska i blokady bloków. */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        SELECTIONS.remove(event.getPlayer().getUniqueId());
        feature.manager().releasePlayer(event.getPlayer().getUniqueId());
        if (feature.manager().isWorking(event.getPlayer())) feature.manager().cancel(event.getPlayer());
    }

    /** Zaznaczanie stanowiska różdżką: LPM = punkt 1, PPM = punkt 2. */
    @EventHandler
    public void onWand(PlayerInteractEvent event) {
        if (event.getItem() == null || event.getItem().getType() != WAND_MATERIAL) return;
        if (!event.getPlayer().hasPermission("archeology.admin")) return;
        if (event.getClickedBlock() == null) return;

        event.setCancelled(true);
        Location[] selection = selection(event.getPlayer().getUniqueId());
        if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
            selection[0] = event.getClickedBlock().getLocation();
            feature.sendSuccess(event.getPlayer(), "Ustawiono punkt 1 stanowiska.");
        } else if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            selection[1] = event.getClickedBlock().getLocation();
            feature.sendSuccess(event.getPlayer(), "Ustawiono punkt 2 stanowiska.");
        }
    }
}
