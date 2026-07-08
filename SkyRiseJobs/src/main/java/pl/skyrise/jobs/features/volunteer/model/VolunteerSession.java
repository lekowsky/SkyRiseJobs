package pl.skyrise.jobs.features.volunteer.model;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class VolunteerSession {

    private final UUID playerId;
    private final Location startLocation;
    private final Map<String, LivingEntity> animals = new LinkedHashMap<>();
    private final Set<String> visitedCells = new HashSet<>();
    private final ArrayDeque<String> recentCells = new ArrayDeque<>();
    private Location lastCountedLocation;
    private double walkedDistance;
    private double rawDistance;
    private boolean completed;
    private boolean readyToComplete;
    private boolean leftStartArea;
    private int pendingSkillPoints;
    private long lastSpeedWarningMillis;

    public VolunteerSession(UUID playerId, Location startLocation) {
        this.playerId = playerId;
        this.startLocation = startLocation.clone();
        this.lastCountedLocation = startLocation.clone();
        rememberCell(startLocation);
    }

    public UUID playerId() {
        return playerId;
    }

    public Location startLocation() {
        return startLocation;
    }

    public Map<String, LivingEntity> animals() {
        return animals;
    }

    public boolean hasAnimal(String animalId) {
        return animals.containsKey(animalId);
    }

    public void addAnimal(String animalId, LivingEntity entity) {
        animals.put(animalId, entity);
    }

    public double walkedDistance() {
        return walkedDistance;
    }

    public double rawDistance() {
        return rawDistance;
    }

    public boolean completed() {
        return completed;
    }

    public void setCompleted(boolean completed) {
        this.completed = completed;
    }

    public boolean readyToComplete() {
        return readyToComplete;
    }

    public void setReadyToComplete(boolean readyToComplete) {
        this.readyToComplete = readyToComplete;
    }

    public boolean leftStartArea() {
        return leftStartArea;
    }

    public void setLeftStartArea(boolean leftStartArea) {
        this.leftStartArea = leftStartArea;
    }

    public int pendingSkillPoints() {
        return pendingSkillPoints;
    }

    public void addPendingSkillPoint() {
        pendingSkillPoints++;
    }

    public boolean canWarnSpeedNow(long nowMillis) {
        if (nowMillis - lastSpeedWarningMillis < 2500L) return false;
        lastSpeedWarningMillis = nowMillis;
        return true;
    }

    public Location currentAnimalLocation() {
        return animals.values().stream()
                .filter(entity -> entity != null && !entity.isDead())
                .findFirst()
                .map(LivingEntity::getLocation)
                .orElse(null);
    }

    /**
     * Naliczanie dystansu opiera się o obszary terenu, a nie typ bloku.
     * Chodnik z jednego materiału normalnie działa. Marsz cały czas prosto także działa,
     * bo gracz odwiedza kolejne nowe komórki. Ograniczane jest tylko wracanie po tych
     * samych kilku komórkach, mikro-ruchy i teleportowe skoki.
     */
    public double recordMovement(Location current, double minStepDistance, double maxStepDistance) {
        if (current == null || current.getWorld() == null || lastCountedLocation == null) return 0.0D;
        if (!current.getWorld().equals(lastCountedLocation.getWorld())) {
            lastCountedLocation = current.clone();
            rememberCell(current);
            return 0.0D;
        }

        double distance = current.distance(lastCountedLocation);
        if (distance < minStepDistance) return 0.0D;
        if (distance > maxStepDistance) {
            lastCountedLocation = current.clone();
            rememberCell(current);
            return -1.0D;
        }

        rawDistance += distance;
        String cell = cellKey(current);
        boolean newCell = visitedCells.add(cell);
        boolean recentlyVisited = recentCells.contains(cell);

        double credited = 0.0D;
        if (newCell) credited = distance;
        else if (!recentlyVisited) credited = distance * 0.25D;

        if (credited > 0.0D) walkedDistance += credited;
        rememberCell(current);
        lastCountedLocation = current.clone();
        return credited;
    }

    private void rememberCell(Location location) {
        String cell = cellKey(location);
        recentCells.addLast(cell);
        while (recentCells.size() > 12) recentCells.removeFirst();
    }

    private String cellKey(Location location) {
        int grid = 4;
        return location.getWorld().getName()
                + ":" + Math.floorDiv(location.getBlockX(), grid)
                + ":" + Math.floorDiv(location.getBlockZ(), grid);
    }
}
