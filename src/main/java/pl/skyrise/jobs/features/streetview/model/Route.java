package pl.skyrise.jobs.features.streetview.model;

import org.bukkit.Location;

import java.util.ArrayList;
import java.util.List;

/**
 * Trasa pomiarowa StreetView: uporządkowana lista checkpointów (min. 2).
 * Między kolejnymi punktami powstaje odcinek (łamana), wokół którego jest korytarz.
 */
public final class Route {

    /** Wynik sprawdzenia pozycji gracza względem trasy. */
    public record Hit(int segmentIndex, double distance, double t) {
    }

    private final String id;
    private final String name;
    private final List<Location> checkpoints;
    private final double corridorWidth;
    private final double checkpointRadius;
    private final double payMultiplier;
    private final double speedMin;
    private final double speedMax;

    public Route(String id, String name, List<Location> checkpoints, double corridorWidth,
                 double checkpointRadius, double payMultiplier, double speedMin, double speedMax) {
        this.id = id;
        this.name = name;
        this.checkpoints = new ArrayList<>(checkpoints);
        this.corridorWidth = corridorWidth;
        this.checkpointRadius = checkpointRadius;
        this.payMultiplier = payMultiplier;
        this.speedMin = speedMin;
        this.speedMax = speedMax;
    }

    public String id() { return id; }
    public String name() { return name; }
    public List<Location> checkpoints() { return List.copyOf(checkpoints); }
    public double corridorWidth() { return corridorWidth; }
    public double checkpointRadius() { return checkpointRadius; }
    public double payMultiplier() { return payMultiplier; }

    /** Wartości <= 0 oznaczają "użyj globalnych ustawień z sekcji scan". */
    public double speedMin() { return speedMin; }
    public double speedMax() { return speedMax; }
    public boolean hasCustomSpeed() { return speedMin > 0 && speedMax > speedMin; }

    public int checkpointCount() { return checkpoints.size(); }
    public int segmentCount() { return Math.max(0, checkpoints.size() - 1); }
    public Location checkpoint(int index) { return checkpoints.get(index); }
    public Location start() { return checkpoints.isEmpty() ? null : checkpoints.get(0); }
    public Location finish() { return checkpoints.isEmpty() ? null : checkpoints.get(checkpoints.size() - 1); }

    public double length() {
        double total = 0.0D;
        for (int i = 0; i < segmentCount(); i++) total += checkpoint(i).distance(checkpoint(i + 1));
        return total;
    }

    /**
     * Najbliższy punkt na łamanej trasy. Przeszukujemy tylko 3 odcinki wokół ostatniego,
     * więc koszt jest stały i niezależny od długości trasy.
     */
    public Hit closest(Location position, int hintSegment) {
        int segments = segmentCount();
        if (segments <= 0 || position.getWorld() == null) return new Hit(0, Double.MAX_VALUE, 0.0D);

        int from = Math.max(0, hintSegment - 1);
        int to = Math.min(segments - 1, hintSegment + 1);

        double bestDistance = Double.MAX_VALUE;
        int bestIndex = from;
        double bestT = 0.0D;

        double px = position.getX(), py = position.getY(), pz = position.getZ();
        for (int i = from; i <= to; i++) {
            Location a = checkpoints.get(i);
            Location b = checkpoints.get(i + 1);
            if (a.getWorld() == null || !a.getWorld().equals(position.getWorld())) continue;

            double ax = a.getX(), ay = a.getY(), az = a.getZ();
            double bx = b.getX(), by = b.getY(), bz = b.getZ();
            double dx = bx - ax, dy = by - ay, dz = bz - az;
            double lengthSquared = dx * dx + dy * dy + dz * dz;

            double t = lengthSquared <= 0.0D ? 0.0D : ((px - ax) * dx + (py - ay) * dy + (pz - az) * dz) / lengthSquared;
            t = Math.max(0.0D, Math.min(1.0D, t));

            double cx = ax + dx * t, cy = ay + dy * t, cz = az + dz * t;
            double distance = Math.sqrt((px - cx) * (px - cx) + (py - cy) * (py - cy) + (pz - cz) * (pz - cz));

            if (distance < bestDistance) {
                bestDistance = distance;
                bestIndex = i;
                bestT = t;
            }
        }
        return new Hit(bestIndex, bestDistance, bestT);
    }

    /** Punkt na odcinku (t od 0 do 1) - używany do rysowania linii trasy cząsteczkami. */
    public Location pointOnSegment(int segmentIndex, double t) {
        if (segmentIndex < 0 || segmentIndex >= segmentCount()) return null;
        Location a = checkpoints.get(segmentIndex);
        Location b = checkpoints.get(segmentIndex + 1);
        if (a.getWorld() == null) return null;
        return new Location(a.getWorld(),
                a.getX() + (b.getX() - a.getX()) * t,
                a.getY() + (b.getY() - a.getY()) * t + 1.0D,
                a.getZ() + (b.getZ() - a.getZ()) * t);
    }

    /**
     * Wersja bez alokacji: wypełnia podaną lokację (używana w ticku, przy rysowaniu trasy).
     * Zwraca false, gdy odcinek nie istnieje - wtedy lokacja zostaje nietknięta.
     */
    public boolean pointOnSegment(int segmentIndex, double t, Location target) {
        if (segmentIndex < 0 || segmentIndex >= segmentCount() || target == null) return false;
        Location a = checkpoints.get(segmentIndex);
        Location b = checkpoints.get(segmentIndex + 1);
        if (a.getWorld() == null) return false;
        target.setWorld(a.getWorld());
        target.setX(a.getX() + (b.getX() - a.getX()) * t);
        target.setY(a.getY() + (b.getY() - a.getY()) * t + 1.0D);
        target.setZ(a.getZ() + (b.getZ() - a.getZ()) * t);
        return true;
    }

    /** Kierunek odcinka (do wykrywania jazdy pod prąd). */
    public double[] direction(int segmentIndex) {
        if (segmentIndex < 0 || segmentIndex >= segmentCount()) return new double[]{0.0D, 0.0D, 0.0D};
        Location a = checkpoints.get(segmentIndex);
        Location b = checkpoints.get(segmentIndex + 1);
        double dx = b.getX() - a.getX(), dy = b.getY() - a.getY(), dz = b.getZ() - a.getZ();
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length <= 0.0D) return new double[]{0.0D, 0.0D, 0.0D};
        return new double[]{dx / length, dy / length, dz / length};
    }
}
