package pl.skyrise.jobs.core.vehicles;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import pl.skyrise.jobs.SkyRiseJobsPlugin;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class VehicleRentalService {

    private final SkyRiseJobsPlugin plugin;
    private final Map<UUID, RentedVehicle> rentals = new ConcurrentHashMap<>();
    private final File rentalsFile;

    public VehicleRentalService(SkyRiseJobsPlugin plugin) {
        this.plugin = plugin;
        this.rentalsFile = new File(plugin.getDataFolder(), "rentals.yml");
    }

    public boolean isEnabled() {
        return plugin.getConfig().getBoolean("vehicles.enabled", false);
    }

    public Optional<RentedVehicle> rented(Player player) {
        return Optional.ofNullable(rentals.get(player.getUniqueId()));
    }

    public boolean hasRental(Player player) {
        return rentals.containsKey(player.getUniqueId());
    }

    /** Wypożyczenie po tablicy rejestracyjnej (np. żeby sprawdzić właściciela pojazdu). */
    public Optional<RentedVehicle> byPlate(String licensePlate) {
        if (licensePlate == null) return Optional.empty();
        return rentals.values().stream().filter(rented -> licensePlate.equals(rented.licensePlate())).findFirst();
    }

    /**
     * Odczytuje tablicę rejestracyjną z encji pojazdu MTVehicles (armor stand).
     * Zwraca puste Optional, gdy to nie jest pojazd albo MTVehicles jest niedostępne.
     */
    public Optional<String> plateOf(org.bukkit.entity.Entity entity) {
        if (entity == null || plugin.getServer().getPluginManager().getPlugin("MTVehicles") == null) return Optional.empty();
        try {
            Class<?> vehicleUtils = Class.forName("nl.mtvehicles.core.infrastructure.vehicle.VehicleUtils");
            Method plate = vehicleUtils.getMethod("getLicensePlate", org.bukkit.entity.Entity.class);
            Object result = plate.invoke(null, entity);
            return result instanceof String value && !value.isBlank() ? Optional.of(value) : Optional.empty();
        } catch (Throwable ignored) {
            return Optional.empty();
        }
    }

    public boolean rentForJob(Player player, String jobId) {
        if (!isEnabled()) return false;
        String rentalId = plugin.getConfig().getString("vehicles.job-rentals." + jobId, "");
        if (rentalId == null || rentalId.isBlank()) return false;
        return rent(player, rentalId);
    }

    public boolean rent(Player player, String rentalId) {
        return rent(player, rentalId, player.getLocation().clone().add(player.getLocation().getDirection().normalize().multiply(2.0)), false);
    }

    public boolean rent(Player player, String rentalId, Location spawnLocation, boolean enterVehicle) {
        return rent(player, rentalId, spawnLocation, enterVehicle, false);
    }

    /**
     * silent = true pomija chatową wiadomość "Wypożyczono pojazd..." (moduł pracy sam informuje gracza).
     */
    public boolean rent(Player player, String rentalId, Location spawnLocation, boolean enterVehicle, boolean silent) {
        if (!isEnabled()) {
            plugin.messages().sendWarning(player, "System pojazdów jest wyłączony.");
            return false;
        }
        if (hasRental(player)) {
            plugin.messages().sendWarning(player, "Masz już wypożyczony pojazd do aktywnego zlecenia.");
            return false;
        }
        String activeJob = plugin.activeJobs().activeJob(player).orElse(null);
        if (activeJob == null) {
            plugin.messages().sendWarning(player, "Pojazd można wypożyczyć tylko podczas aktywnego zlecenia.");
            return false;
        }
        if (plugin.getServer().getPluginManager().getPlugin("MTVehicles") == null) {
            plugin.messages().sendWarning(player, "MTVehicles nie jest dostępne na serwerze.");
            return false;
        }

        String path = "vehicles.rentals." + rentalId;
        String vehicleUuid = plugin.getConfig().getString(path + ".vehicle-uuid", "");
        if (vehicleUuid == null || vehicleUuid.isBlank()) {
            plugin.messages().sendWarning(player, "Nie skonfigurowano pojazdu: " + rentalId + ".");
            return false;
        }

        Location spawn = spawnLocation == null ? player.getLocation().clone().add(player.getLocation().getDirection().normalize().multiply(2.0)) : spawnLocation.clone();
        spawn.setYaw(spawnLocation == null ? player.getLocation().getYaw() : spawnLocation.getYaw());

        try {
            Class<?> vehicleUtils = Class.forName("nl.mtvehicles.core.infrastructure.vehicle.VehicleUtils");
            Method createItem = vehicleUtils.getMethod("createAndGetItemByUUID", org.bukkit.OfflinePlayer.class, String.class);
            Method getPlate = vehicleUtils.getMethod("getLicensePlate", ItemStack.class);
            Method spawnVehicle = vehicleUtils.getMethod("spawnVehicle", String.class, Location.class);

            ItemStack vehicleItem = (ItemStack) createItem.invoke(null, player, vehicleUuid);
            if (vehicleItem == null) {
                plugin.messages().sendWarning(player, "Nie znaleziono pojazdu MTVehicles o UUID: " + vehicleUuid + ".");
                return false;
            }
            String licensePlate = (String) getPlate.invoke(null, vehicleItem);
            if (licensePlate == null || licensePlate.isBlank()) {
                plugin.messages().sendWarning(player, "Nie udało się pobrać tablicy pojazdu.");
                return false;
            }

            spawnVehicle.invoke(null, licensePlate, spawn);
            rentals.put(player.getUniqueId(), new RentedVehicle(player.getUniqueId(), activeJob, rentalId, vehicleUuid, licensePlate));
            saveRentals();
            if (enterVehicle) {
                try {
                    Method enter = vehicleUtils.getMethod("enterVehicle", String.class, Player.class);
                    plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                        try { enter.invoke(null, licensePlate, player); }
                        catch (Throwable ignored) {}
                    }, 2L);
                } catch (NoSuchMethodException ignored) {}
            }
            if (!silent) plugin.messages().sendSuccess(player, "Wypożyczono pojazd na czas zlecenia.");
            return true;
        } catch (Throwable throwable) {
            plugin.getLogger().warning("Nie udało się wypożyczyć pojazdu MTVehicles: " + throwable.getMessage());
            plugin.messages().sendWarning(player, "Nie udało się wypożyczyć pojazdu.");
            return false;
        }
    }

    /**
     * Zbiera UUID pojazdów skonfigurowanych jako wypożyczalne (vehicles.rentals.*.vehicle-uuid).
     */
    public Set<String> configuredVehicleUuids() {
        Set<String> uuids = new LinkedHashSet<>();
        ConfigurationSection rentalsSection = plugin.getConfig().getConfigurationSection("vehicles.rentals");
        if (rentalsSection == null) return uuids;
        for (String rentalId : rentalsSection.getKeys(false)) {
            String uuid = plugin.getConfig().getString("vehicles.rentals." + rentalId + ".vehicle-uuid", "");
            if (uuid != null && !uuid.isBlank()) uuids.add(uuid);
        }
        return uuids;
    }

    /**
     * Usuwa "duchy" pojazdów wypożyczalnych, które zostały na świecie po craszu/restartcie serwera.
     * Zdejmuje tylko pojazdy o UUID skonfigurowanym w vehicles.rentals.* i tylko te, których nikt nie prowadzi.
     * Pojazd NIE jest usuwany z bazy MTVehicles - dalej da się go wypożyczyć.
     *
     * @param world świat do sprzątania (null = wszystkie światy)
     * @return liczba tablic, które zostały zdjęte ze świata
     */
    public int cleanupLeftovers(World world) {
        if (!isEnabled()) return 0;
        if (plugin.getServer().getPluginManager().getPlugin("MTVehicles") == null) return 0;
        Set<String> configuredUuids = configuredVehicleUuids();
        if (configuredUuids.isEmpty()) return 0;

        try {
            Class<?> vehicleUtils = Class.forName("nl.mtvehicles.core.infrastructure.vehicle.VehicleUtils");
            Method platesMethod = world == null
                    ? vehicleUtils.getMethod("getUniqueSpawnedVehiclePlates")
                    : vehicleUtils.getMethod("getUniqueSpawnedVehiclePlates", World.class);
            Method uuidMethod = vehicleUtils.getMethod("getUUID", String.class);
            Method occupiedMethod = vehicleUtils.getMethod("isOccupied", String.class);
            Method despawnMethod = vehicleUtils.getMethod("despawnVehicle", String[].class);

            @SuppressWarnings("unchecked")
            Set<String> plates = new HashSet<>((Set<String>) (world == null ? platesMethod.invoke(null) : platesMethod.invoke(null, world)));
            int removed = 0;
            for (String plate : plates) {
                if (plate == null || plate.isBlank()) continue;
                Object uuid = uuidMethod.invoke(null, plate);
                if (!(uuid instanceof String vehicleUuid) || !configuredUuids.contains(vehicleUuid)) continue;
                Object occupied = occupiedMethod.invoke(null, plate);
                if (occupied instanceof Boolean isOccupied && isOccupied) continue;
                despawnMethod.invoke(null, (Object) new String[]{plate});
                removed++;
            }
            if (removed > 0) plugin.getLogger().info("[vehicles] Usunięto osierocone pojazdy wypożyczalne: " + removed + ".");
            return removed;
        } catch (Throwable throwable) {
            plugin.getLogger().warning("Nie udało się posprzątać osieroconych pojazdów: " + throwable.getMessage());
            return 0;
        }
    }

    public int cleanupLeftovers() {
        return cleanupLeftovers(null);
    }

    public void release(Player player) {
        if (player == null) return;
        release(player.getUniqueId());
    }

    public void release(UUID playerId) {
        RentedVehicle rented = rentals.remove(playerId);
        if (rented == null) return;
        removeVehicle(rented.licensePlate());
        saveRentals();
    }

    public void releaseAll() {
        rentals.values().forEach(rented -> removeVehicle(rented.licensePlate()));
        rentals.clear();
        saveRentals();
    }

    /**
     * Zapisuje aktywne wypożyczenia do rentals.yml.
     * Dzięki temu po crashu/restartcie wiemy dokładnie, które auto było wypożyczone i tylko je sprzątamy.
     * Przy poprawnym wyłączeniu serwera plik zostaje pusty (pojazdy są zwracane w onDisable).
     */
    public void saveRentals() {
        if (rentals.isEmpty()) {
            if (rentalsFile.exists() && !rentalsFile.delete()) {
                plugin.getLogger().warning("Nie udało się usunąć rentals.yml.");
            }
            return;
        }
        FileConfiguration data = new YamlConfiguration();
        rentals.forEach((playerId, rented) -> {
            String path = "rentals." + playerId;
            data.set(path + ".job-id", rented.jobId());
            data.set(path + ".rental-id", rented.rentalId());
            data.set(path + ".vehicle-uuid", rented.vehicleUuid());
            data.set(path + ".license-plate", rented.licensePlate());
        });
        try {
            data.save(rentalsFile);
        } catch (IOException exception) {
            plugin.getLogger().warning("Nie udało się zapisać rentals.yml: " + exception.getMessage());
        }
    }

    /**
     * Wypożyczenia, które były aktywne w momencie crashu/restartu (odczyt z rentals.yml).
     */
    public List<RentedVehicle> pendingRentals() {
        List<RentedVehicle> pending = new ArrayList<>();
        if (!rentalsFile.exists()) return pending;
        FileConfiguration data = YamlConfiguration.loadConfiguration(rentalsFile);
        ConfigurationSection section = data.getConfigurationSection("rentals");
        if (section == null) return pending;
        for (String key : section.getKeys(false)) {
            try {
                UUID playerId = UUID.fromString(key);
                String plate = data.getString("rentals." + key + ".license-plate", "");
                if (plate == null || plate.isBlank()) continue;
                pending.add(new RentedVehicle(playerId,
                        data.getString("rentals." + key + ".job-id", ""),
                        data.getString("rentals." + key + ".rental-id", ""),
                        data.getString("rentals." + key + ".vehicle-uuid", ""),
                        plate));
            } catch (IllegalArgumentException ignored) {
                // stary/śmieciowy klucz - pomijamy
            }
        }
        return pending;
    }

    private void clearPendingRentals() {
        if (rentalsFile.exists() && !rentalsFile.delete()) {
            plugin.getLogger().warning("Nie udało się usunąć rentals.yml.");
        }
    }

    /**
     * Sprząta TYLKO te auta, które były wypożyczone w momencie crashu/restartu
     * (czyli nie zostały zwrócone, bo serwer padł). Reszta pojazdów graczy zostaje w spokoju.
     *
     * @return liczba zdjętych ze świata pojazdów
     */
    public int cleanupCrashedRentals() {
        List<RentedVehicle> pending = pendingRentals();
        if (pending.isEmpty()) {
            clearPendingRentals();
            return 0;
        }
        if (plugin.getServer().getPluginManager().getPlugin("MTVehicles") == null) {
            clearPendingRentals();
            return 0;
        }

        int removed = 0;
        for (RentedVehicle rented : pending) {
            String plate = rented.licensePlate();
            // Auto jest aktualnie wypożyczone w tej sesji - nie ruszamy go.
            if (rentals.containsKey(rented.playerId())) continue;
            if (isOccupied(plate)) {
                plugin.getLogger().info("[vehicles] Pomijam auto " + plate + " - ktoś nim jedzie.");
                continue;
            }
            despawnPlate(plate);
            removed++;
        }
        clearPendingRentals();
        if (removed > 0) {
            plugin.getLogger().info("[vehicles] Usunięto auta niezwrócone przez crash/restart serwera: " + removed + ".");
        }
        return removed;
    }

    private boolean isOccupied(String licensePlate) {
        if (licensePlate == null || licensePlate.isBlank()) return false;
        try {
            Class<?> vehicleUtils = Class.forName("nl.mtvehicles.core.infrastructure.vehicle.VehicleUtils");
            Method occupied = vehicleUtils.getMethod("isOccupied", String.class);
            Object result = occupied.invoke(null, licensePlate);
            return result instanceof Boolean value && value;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void despawnPlate(String licensePlate) {
        try {
            Class<?> vehicleUtils = Class.forName("nl.mtvehicles.core.infrastructure.vehicle.VehicleUtils");
            try {
                Method despawn = vehicleUtils.getMethod("despawnVehicle", String[].class);
                despawn.invoke(null, (Object) new String[]{licensePlate});
            } catch (NoSuchMethodException ignored) {
                Method delete = vehicleUtils.getMethod("deleteVehicle", String[].class);
                delete.invoke(null, (Object) new String[]{licensePlate});
            }
        } catch (Throwable throwable) {
            plugin.getLogger().warning("Nie udało się zdjąć pojazdu " + licensePlate + ": " + throwable.getMessage());
        }
    }

    private void removeVehicle(String licensePlate) {
        if (licensePlate == null || licensePlate.isBlank()) return;
        try {
            Class<?> vehicleUtils = Class.forName("nl.mtvehicles.core.infrastructure.vehicle.VehicleUtils");
            try {
                Method delete = vehicleUtils.getMethod("deleteVehicle", String[].class);
                delete.invoke(null, (Object) new String[]{licensePlate});
            } catch (NoSuchMethodException ignored) {
                Method despawn = vehicleUtils.getMethod("despawnVehicle", String[].class);
                despawn.invoke(null, (Object) new String[]{licensePlate});
            }
        } catch (Throwable throwable) {
            plugin.getLogger().warning("Nie udało się usunąć wypożyczonego pojazdu " + licensePlate + ": " + throwable.getMessage());
        }
    }
}
