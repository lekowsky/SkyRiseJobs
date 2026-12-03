package pl.skyrise.jobs.features.streetview.listeners;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import pl.skyrise.jobs.features.streetview.StreetViewFeature;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class StreetViewVehicleListener implements Listener {
    public static final int RETURN_WAND_MODEL_DATA = 9401;

    private static final Map<UUID, Location[]> SELECTIONS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> RETURN_HINT_COOLDOWN = new ConcurrentHashMap<>();

    private final StreetViewFeature feature;

    public StreetViewVehicleListener(StreetViewFeature feature) {
        this.feature = feature;
    }

    public static Location[] selection(UUID uuid) {
        return SELECTIONS.computeIfAbsent(uuid, id -> new Location[2]);
    }

    /**
     * Blokada wsiadania do auta StreetView przez innych graczy.
     * Do auta może wsiąść tylko osoba, która ma je aktualnie wypożyczone do zlecenia.
     */
    @EventHandler
    public void onVehicleEnter(VehicleEnterEvent event) {
        if (!(event.getEntered() instanceof Player player)) return;

        String plate = feature.plugin().vehicles().plateOf(event.getVehicle()).orElse(null);
        if (plate == null) return; // to nie jest pojazd MTVehicles

        var rental = feature.plugin().vehicles().byPlate(plate);
        if (rental.isEmpty()) return; // auto prywatne - nie ruszamy

        if (rental.get().playerId().equals(player.getUniqueId())) return; // właściciel zlecenia
        event.setCancelled(true);
        feature.texts().send(player, "vehicle-locked");
    }

    @EventHandler
    public void onDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (!feature.work().isWorking(player)) return;
        if (!feature.plugin().vehicles().hasRental(player)) return;
        feature.plugin().getServer().getScheduler().runTask(feature.plugin(), () -> feature.work().cancelBecauseLeftVehicle(player));
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        if (!feature.work().isWorking(player)) return;
        if (!player.isInsideVehicle()) return;
        if (!feature.configManager().isInReturnRegion(player.getLocation())) return;
        long now = System.currentTimeMillis();
        long last = RETURN_HINT_COOLDOWN.getOrDefault(player.getUniqueId(), 0L);
        if (now - last < 2500L) return;
        RETURN_HINT_COOLDOWN.put(player.getUniqueId(), now);
        feature.work().notifyReturnPoint(player);
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        if (!feature.work().isWorking(player)) return;
        if (!feature.configManager().isInReturnRegion(player.getLocation())) return;
        event.setCancelled(true);
        feature.work().returnVehicle(player);
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (feature.work().isWorking(event.getPlayer()) && !isReturnWand(event.getItem())) {
            if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK || event.getAction() == Action.LEFT_CLICK_AIR || event.getAction() == Action.LEFT_CLICK_BLOCK) {
                event.setCancelled(true);
                feature.work().handleCalibrationClick(event.getPlayer());
                return;
            }
        }
        if (event.getClickedBlock() == null) return;
        if (!isReturnWand(event.getItem())) return;
        if (!event.getPlayer().hasPermission("streetview.admin")) return;

        event.setCancelled(true);
        Location[] selection = selection(event.getPlayer().getUniqueId());
        if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
            selection[0] = event.getClickedBlock().getLocation();
            feature.sendSuccess(event.getPlayer(), "Ustawiono punkt 1 regionu zwrotu pojazdu.");
        } else if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            selection[1] = event.getClickedBlock().getLocation();
            feature.sendSuccess(event.getPlayer(), "Ustawiono punkt 2 regionu zwrotu pojazdu.");
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        // Sprzątanie po wyjściu gracza - inaczej mapy rosną bez końca.
        SELECTIONS.remove(event.getPlayer().getUniqueId());
        RETURN_HINT_COOLDOWN.remove(event.getPlayer().getUniqueId());
    }

    private boolean isReturnWand(ItemStack item) {
        return item != null && item.getType() == Material.STICK && item.hasItemMeta()
                && item.getItemMeta().hasCustomModelData()
                && item.getItemMeta().getCustomModelData() == RETURN_WAND_MODEL_DATA;
    }
}
