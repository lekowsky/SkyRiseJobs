package pl.skyrise.jobs.features.streetview.managers;

import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import pl.skyrise.jobs.core.util.LocationSerializer;
import pl.skyrise.jobs.features.streetview.StreetViewFeature;
import pl.skyrise.jobs.features.streetview.model.Route;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public final class StreetViewConfig {

    private final StreetViewFeature feature;

    public StreetViewConfig(StreetViewFeature feature) { this.feature = feature; }

    public Location npcLocation() { return LocationSerializer.deserialize(feature.config().getString("npc.location", "")); }
    public void setNpcLocation(Location location) { feature.config().set("npc.location", LocationSerializer.serialize(location)); feature.saveConfig(); }
    public String npcSkin() { return feature.config().getString("npc.skin", "Steve"); }

    public Location vehicleSpawnLocation() { return LocationSerializer.deserialize(feature.config().getString("vehicle.spawn-location", "")); }
    public void setVehicleSpawnLocation(Location location) { feature.config().set("vehicle.spawn-location", LocationSerializer.serialize(location)); feature.saveConfig(); }
    public void clearVehicleSpawnLocation() { feature.config().set("vehicle.spawn-location", ""); feature.saveConfig(); }

    public List<Location> jobPoints() {
        List<Location> points = new ArrayList<>();
        for (String raw : feature.config().getStringList("points")) {
            Location loc = LocationSerializer.deserialize(raw);
            if (loc != null) points.add(loc);
        }
        return points;
    }

    /** Zwraca null, gdy nie ma ani jednego punktu zlecenia. */
    public Location randomJobPoint() {
        List<Location> points = jobPoints();
        return points.isEmpty() ? null : points.get(ThreadLocalRandom.current().nextInt(points.size()));
    }

    public Location randomJobPointExcluding(Location excluded) {
        List<Location> candidates = new ArrayList<>();
        for (Location point : jobPoints()) {
            if (!samePoint(point, excluded)) candidates.add(point);
        }
        return candidates.isEmpty() ? null : candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
    }

    public void addJobPoint(Location location) {
        List<String> points = new ArrayList<>(feature.config().getStringList("points"));
        points.add(LocationSerializer.serialize(location));
        feature.config().set("points", points);
        feature.saveConfig();
    }

    public boolean removeJobPoint(int indexOneBased) {
        List<String> points = new ArrayList<>(feature.config().getStringList("points"));
        int index = indexOneBased - 1;
        if (index < 0 || index >= points.size()) return false;
        points.remove(index);
        feature.config().set("points", points);
        feature.saveConfig();
        return true;
    }

    public void clearJobPoints() { feature.config().set("points", new ArrayList<String>()); feature.saveConfig(); }

    // ---------------- TRASY POMIAROWE ----------------

    public Map<String, Route> routes() {
        Map<String, Route> routes = new LinkedHashMap<>();
        ConfigurationSection section = feature.config().getConfigurationSection("routes");
        if (section == null) return routes;

        for (String id : section.getKeys(false)) {
            String base = "routes." + id;
            List<Location> points = new ArrayList<>();
            for (String raw : feature.config().getStringList(base + ".points")) {
                Location loc = LocationSerializer.deserialize(raw);
                if (loc != null) points.add(loc);
            }
            if (points.size() < 2) {
                // Trasa musi mieć start i metę - inaczej jest pomijana przy losowaniu.
                feature.plugin().getLogger().warning("[streetview] Trasa " + id + " ma tylko " + points.size()
                        + " punkt(y) i nie jest używana. Minimum to 2 (start i meta).");
                continue;
            }

            routes.put(id, new Route(
                    id,
                    feature.config().getString(base + ".name", id),
                    points,
                    feature.config().getDouble(base + ".corridor-width", defaultCorridorWidth()),
                    feature.config().getDouble(base + ".checkpoint-radius", defaultCheckpointRadius()),
                    feature.config().getDouble(base + ".pay-multiplier", 1.0D),
                    feature.config().getDouble(base + ".speed.min", 0.0D),
                    feature.config().getDouble(base + ".speed.max", 0.0D)));
        }
        return routes;
    }

    public Route route(String id) { return id == null ? null : routes().get(id.toLowerCase()); }
    public List<Route> routeList() { return new ArrayList<>(routes().values()); }

    public Route randomRoute() {
        List<Route> routes = routeList();
        return routes.isEmpty() ? null : routes.get(ThreadLocalRandom.current().nextInt(routes.size()));
    }

    /** Losuje trasę inną niż ostatnio używana. Zwraca null, gdy nie ma innej. */
    public Route randomRouteExcluding(String excludedId) {
        List<Route> candidates = new ArrayList<>();
        for (Route route : routeList()) {
            if (excludedId == null || !route.id().equalsIgnoreCase(excludedId)) candidates.add(route);
        }
        return candidates.isEmpty() ? null : candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
    }

    public void saveRoute(Route route) {
        String base = "routes." + route.id();
        feature.config().set(base + ".name", route.name());
        feature.config().set(base + ".corridor-width", route.corridorWidth());
        feature.config().set(base + ".checkpoint-radius", route.checkpointRadius());
        feature.config().set(base + ".pay-multiplier", route.payMultiplier());
        feature.config().set(base + ".speed.min", route.speedMin());
        feature.config().set(base + ".speed.max", route.speedMax());

        List<String> points = new ArrayList<>();
        for (Location location : route.checkpoints()) points.add(LocationSerializer.serialize(location));
        feature.config().set(base + ".points", points);
        feature.saveConfig();
    }

    public boolean removeRoute(String id) {
        if (id == null || !feature.config().contains("routes." + id.toLowerCase())) return false;
        feature.config().set("routes." + id.toLowerCase(), null);
        feature.saveConfig();
        return true;
    }

    // ---------------- USTAWIENIA SKANU TRASY ----------------

    public double defaultCorridorWidth() { return Math.max(1.0D, feature.config().getDouble("route-scan.corridor-width", 6.0D)); }
    public double defaultCheckpointRadius() { return Math.max(2.0D, feature.config().getDouble("route-scan.checkpoint-radius", 8.0D)); }
    public double offRoutePenalty() { return feature.config().getDouble("route-scan.off-route-penalty", 0.01D); }
    public double wrongWayPenalty() { return feature.config().getDouble("route-scan.wrong-way-penalty", 0.02D); }
    public double timeoutPenalty() { return feature.config().getDouble("route-scan.timeout-penalty", 0.10D); }
    public double coverageWeight() { return Math.max(0.0D, Math.min(1.0D, feature.config().getDouble("route-scan.coverage-weight", 1.0D))); }
    public int offRouteAbortTicks() { return Math.max(0, feature.config().getInt("route-scan.off-route-abort-seconds", 0)) * 20; }
    public boolean showPathParticles() { return feature.config().getBoolean("route-scan.show-path-particles", true); }
    public int pathParticleDistance() { return Math.max(5, feature.config().getInt("route-scan.path-particle-distance", 40)); }

    // ---------------- REGION ZWROTU ----------------

    public Location returnPos1() { return LocationSerializer.deserialize(feature.config().getString("vehicle.return-region.pos1", "")); }
    public Location returnPos2() { return LocationSerializer.deserialize(feature.config().getString("vehicle.return-region.pos2", "")); }
    public void setReturnPos1(Location location) { feature.config().set("vehicle.return-region.pos1", LocationSerializer.serializeBlock(location)); feature.saveConfig(); }
    public void setReturnPos2(Location location) { feature.config().set("vehicle.return-region.pos2", LocationSerializer.serializeBlock(location)); feature.saveConfig(); }
    public void clearReturnRegion() { feature.config().set("vehicle.return-region.pos1", ""); feature.config().set("vehicle.return-region.pos2", ""); feature.saveConfig(); }

    public boolean isInReturnRegion(Location location) {
        Location a = returnPos1(); Location b = returnPos2();
        if (a == null || b == null || location == null || location.getWorld() == null || a.getWorld() == null || !location.getWorld().equals(a.getWorld())) return false;
        int minX = Math.min(a.getBlockX(), b.getBlockX()), maxX = Math.max(a.getBlockX(), b.getBlockX());
        int minY = Math.min(a.getBlockY(), b.getBlockY()), maxY = Math.max(a.getBlockY(), b.getBlockY()) + 2;
        int minZ = Math.min(a.getBlockZ(), b.getBlockZ()), maxZ = Math.max(a.getBlockZ(), b.getBlockZ());
        return location.getBlockX() >= minX && location.getBlockX() <= maxX && location.getBlockY() >= minY && location.getBlockY() <= maxY && location.getBlockZ() >= minZ && location.getBlockZ() <= maxZ;
    }

    // ---------------- USTAWIENIA PRACY ----------------

    public double deposit() { return feature.config().getDouble("settings.deposit", 50.0D); }
    public double basePay() { return feature.config().getDouble("settings.base-pay", 25.0D); }
    /** Minimalna liczba przejazdów potrzebna do zwrotu pojazdu i zakończenia pracy. */
    public int minScans() { return Math.max(1, feature.config().getInt("settings.min-scans", 3)); }
    public double targetRadius() { return feature.config().getDouble("settings.target-radius", 6.0D); }
    public double scanMinSpeed() { return feature.config().getDouble("scan.min-speed", 20.0D); }
    public double scanMaxSpeed() { return feature.config().getDouble("scan.max-speed", 30.0D); }
    /** Maksymalny czas przejazdu pomiarowego (dla trybu punktów to czas trwania skanu). */
    public int scanDurationTicks() { return feature.config().getInt("scan.duration-seconds", 35) * 20; }
    public int scanGraceTicks() { return Math.max(0, feature.config().getInt("scan.grace-seconds", 5)) * 20; }
    public double scanQualityPenalty() { return feature.config().getDouble("scan.quality-penalty", 0.01D); }
    public double calibrationMissPenalty() { return feature.config().getDouble("calibration.miss-penalty", 0.10D); }
    /** before = kalibracja przed przejazdem pomiarowym (domyślnie), after = po przejeździe. */
    public boolean calibrationBefore() { return !"after".equalsIgnoreCase(feature.config().getString("calibration.mode", "before")); }
    /** Co ile ticków przesuwa się kursor kalibracji (mniej = szybciej). */
    public int calibrationPointerTicks() { return Math.max(1, feature.config().getInt("calibration.pointer-ticks", 5)); }

    /** Limit czasu na dojazd do celu w tickach (0 = bez limitu). */
    public int travelTimeTicks() { return Math.max(0, feature.config().getInt("settings.travel-time-seconds", 120)) * 20; }

    /** Ile ticków przed końcem limitu wysłać ostrzeżenie (0 = wyłączone). */
    public int travelWarningTicks() { return Math.max(0, feature.config().getInt("settings.travel-warning-seconds", 30)) * 20; }

    /** Limit czasu na dojazd do celu jako tekst (np. "2 min 0 s"). */
    public String travelTimeText() {
        int seconds = travelTimeTicks() / 20;
        if (seconds <= 0) return "bez limitu";
        int minutes = seconds / 60;
        int rest = seconds % 60;
        return minutes > 0 ? minutes + " min " + rest + " s" : seconds + " s";
    }

    public int calibrationRequiredHits() { return Math.max(1, feature.config().getInt("calibration.required-hits", 3)); }

    // ---------------- UMIEJĘTNOŚCI ----------------

    public boolean hasSkill(String skillId) { return skillId != null && feature.config().contains("skills." + skillId.toLowerCase()); }
    public String skillName(String skillId) { return feature.config().getString("skills." + skillId.toLowerCase() + ".name", skillId); }
    public int skillMaxLevel(String skillId) { return Math.max(1, feature.config().getInt("skills." + skillId.toLowerCase() + ".max-level", 1)); }
    public int skillRequiredPlayerLevel(String skillId) { return feature.config().getInt("skills." + skillId.toLowerCase() + ".required-player-level", 0); }
    public int skillCost(String skillId, int nextLevel) { return feature.config().getInt("skills." + skillId.toLowerCase() + ".cost-per-level." + nextLevel, 1); }
    public double skillValue(String skillId, String key, double fallback) { return feature.config().getDouble("skills." + skillId.toLowerCase() + "." + key, fallback); }
    public int skillIntValue(String skillId, String key, int fallback) { return feature.config().getInt("skills." + skillId.toLowerCase() + "." + key, fallback); }

    private boolean samePoint(Location first, Location second) {
        if (first == null || second == null || first.getWorld() == null || second.getWorld() == null) return false;
        if (!first.getWorld().equals(second.getWorld())) return false;
        return first.distanceSquared(second) < 0.01D;
    }

    public int maxLevel() { return feature.config().getInt("settings.max-level", 5); }
    public int xpForLevel(int level) { return feature.config().getInt("settings.xp-per-level." + level, 5 + level * 3); }
}
