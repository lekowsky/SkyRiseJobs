package pl.skyrise.jobs.features.streetview.managers;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import pl.skyrise.jobs.features.streetview.StreetViewFeature;
import pl.skyrise.jobs.features.streetview.model.Route;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Nagrywanie tras z jazdy oraz podgląd trasy cząsteczkami dla administratora.
 */
public final class StreetViewRouteService {

    /** Co ile bloków dopisujemy kolejny checkpoint podczas nagrywania. */
    private static final double SAMPLE_DISTANCE = 4.0D;
    private static final int PREVIEW_SECONDS = 15;

    private final StreetViewFeature feature;
    private final Map<UUID, Recording> recordings = new ConcurrentHashMap<>();
    private BukkitTask sampler;

    public StreetViewRouteService(StreetViewFeature feature) {
        this.feature = feature;
    }

    public static final class Recording {
        private final String id;
        private final String name;
        private final boolean manual;
        private final List<Location> points = new ArrayList<>();

        private Recording(String id, String name, boolean manual) {
            this.id = id;
            this.name = name;
            this.manual = manual;
        }

        public String id() { return id; }
        public String name() { return name; }
        public List<Location> points() { return List.copyOf(points); }
        public int size() { return points.size(); }
    }

    public void start() {
        stop();
        sampler = feature.plugin().getServer().getScheduler().runTaskTimer(feature.plugin(), this::sample, 10L, 10L);
    }

    public void stop() {
        if (sampler != null) sampler.cancel();
        sampler = null;
        recordings.clear();
    }

    public boolean isRecording(Player player) {
        return recordings.containsKey(player.getUniqueId());
    }

    public Recording recording(Player player) {
        return recordings.get(player.getUniqueId());
    }

    public void startRecording(Player player, String id, String name, boolean manual) {
        Recording recording = new Recording(id.toLowerCase(), name, manual);
        recording.points.add(player.getLocation().clone());
        recordings.put(player.getUniqueId(), recording);
    }

    /** Ręczne dodanie checkpointu w miejscu stania (trasa tworzona pieszo). */
    public void addWaypoint(Player player, String id, String name) {
        Recording recording = recordings.get(player.getUniqueId());
        if (recording == null) {
            startRecording(player, id, name, true);
            return;
        }
        recording.points.add(player.getLocation().clone());
    }

    /**
     * Kończy nagrywanie i zapisuje trasę. Gdy trasa ma mniej niż 2 punkty,
     * nagrywanie ZOSTAJE aktywne (żeby administrator mógł dodać kolejne punkty).
     */
    public Route stopRecording(Player player) {
        Recording recording = recordings.get(player.getUniqueId());
        if (recording == null) return null;
        if (recording.size() < 2) return null;
        recordings.remove(player.getUniqueId());

        Route route = new Route(recording.id(), recording.name(), recording.points(),
                feature.configManager().defaultCorridorWidth(),
                feature.configManager().defaultCheckpointRadius(),
                1.0D, 0.0D, 0.0D);
        feature.configManager().saveRoute(route);
        return route;
    }

    public void cancelRecording(Player player) {
        recordings.remove(player.getUniqueId());
    }

    private void sample() {
        if (recordings.isEmpty()) return;
        for (Map.Entry<UUID, Recording> entry : recordings.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null || !player.isOnline()) continue;

            Recording recording = entry.getValue();
            if (recording.manual) continue; // tryb ręczny - punkty dodaje administrator
            List<Location> points = recording.points;
            Location last = points.isEmpty() ? null : points.get(points.size() - 1);
            if (last == null || player.getLocation().distance(last) >= SAMPLE_DISTANCE) {
                points.add(player.getLocation().clone());
            }
        }
    }

    /** Podgląd trasy: cząsteczki wzdłuż całej trasy przez kilkanaście sekund. */
    public void preview(Player player, Route route) {
        if (route == null) return;
        Particle.DustOptions dust = new Particle.DustOptions(Color.AQUA, 1.0F);
        new org.bukkit.scheduler.BukkitRunnable() {
            int ticks = 0;

            @Override
            public void run() {
                if (ticks++ > PREVIEW_SECONDS * 20) {
                    cancel();
                    return;
                }
                if (ticks % 10 != 0) return;

                for (int segment = 0; segment < route.segmentCount(); segment++) {
                    Location from = route.checkpoint(segment);
                    Location to = route.checkpoint(segment + 1);
                    double length = from.distance(to);
                    int steps = (int) Math.min(200, Math.max(2, length / 1.5D));
                    for (int i = 0; i <= steps; i++) {
                        Location point = route.pointOnSegment(segment, (double) i / steps);
                        if (point != null) player.spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, dust);
                    }
                }
            }
        }.runTaskTimer(feature.plugin(), 0L, 1L);
    }
}
