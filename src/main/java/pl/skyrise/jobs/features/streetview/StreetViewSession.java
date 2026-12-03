package pl.skyrise.jobs.features.streetview;

import org.bukkit.Location;
import pl.skyrise.jobs.features.streetview.model.Route;

import java.util.UUID;

public final class StreetViewSession {
    public enum Stage { DRIVING_TO_POINT, DRIVING_TO_START, SCANNING, CALIBRATION, RETURNING }

    /** Liczba komórek toru kalibracji (indeksy 0..TRACK_CELLS-1). */
    public static final int TRACK_CELLS = 13;
    /** Środkowa komórka = środek pola sukcesu. */
    public static final int GREEN_CELL = 6;
    /** Jakość nigdy nie spada poniżej tej wartości. */
    public static final double QUALITY_FLOOR = 0.25D;

    private final UUID playerId;
    private Location target;
    private Stage stage = Stage.DRIVING_TO_POINT;
    private double quality = 1.0D;
    private int scanTicks;
    private int scanWarmupTicks;
    private int completedScans;
    private double scoreSum;
    private int pointer;
    private int pointerDirection = 1;
    private int calibrationHits;
    private boolean canClick = true;

    // Trasa pomiarowa (null = stary tryb punktów)
    private Route route;
    private int nextCheckpoint = 1;
    private int missedCheckpoints;
    private int offRouteTicks;
    private int travelTicks;
    private boolean travelWarned;
    private Location lastPosition;

    // Zrzut ulepszeń gracza - liczony raz przy starcie zlecenia (tick nie dotyka configu)
    private double penaltyMultiplier = 1.0D;
    private double speedBonus;
    private int greenHalf;
    private int hitReduction;

    public StreetViewSession(UUID playerId, Location target) {
        this.playerId = playerId;
        this.target = target == null ? null : target.clone();
    }

    public UUID playerId() { return playerId; }
    public Location target() { return target; }
    public void target(Location target) { this.target = target == null ? null : target.clone(); }
    public Stage stage() { return stage; }
    public void stage(Stage stage) { this.stage = stage; }
    public double quality() { return quality; }
    public void reduceQuality(double amount) { quality = Math.max(QUALITY_FLOOR, quality - Math.max(0.0D, amount)); }
    public int scanTicks() { return scanTicks; }
    public void addScanTicks(int ticks) { scanTicks += Math.max(0, ticks); }
    public int scanWarmupTicks() { return scanWarmupTicks; }
    public void addScanWarmupTicks(int ticks) { scanWarmupTicks += Math.max(0, ticks); }
    public int completedScans() { return completedScans; }
    public double scoreSum() { return scoreSum; }
    public void addCompletedScan(double score) { completedScans++; scoreSum += Math.max(0.0D, score); }
    public void resetScan() { scanTicks = 0; scanWarmupTicks = 0; }
    public int pointer() { return pointer; }
    public int calibrationHits() { return calibrationHits; }
    public void addCalibrationHit() { calibrationHits++; }
    public boolean canClick() { return canClick; }
    public void canClick(boolean canClick) { this.canClick = canClick; }
    public void resetCalibration() { pointer = 0; pointerDirection = 1; calibrationHits = 0; canClick = true; }

    // ---------------- TRASA ----------------

    public Route route() { return route; }

    public void route(Route route) {
        this.route = route;
        resetRouteProgress();
    }

    public boolean hasRoute() { return route != null && route.segmentCount() > 0; }

    public int travelTicks() { return travelTicks; }
    public void addTravelTicks(int ticks) { travelTicks += Math.max(0, ticks); }
    public void resetTravel() { travelTicks = 0; travelWarned = false; }
    public boolean travelWarned() { return travelWarned; }
    public void travelWarned(boolean travelWarned) { this.travelWarned = travelWarned; }

    public void resetRouteProgress() {
        this.nextCheckpoint = 1;
        this.missedCheckpoints = 0;
        this.offRouteTicks = 0;
    }

    public int nextCheckpoint() { return nextCheckpoint; }
    public void nextCheckpoint(int index) { this.nextCheckpoint = Math.max(1, index); }
    public void addMissedCheckpoints(int amount) { missedCheckpoints += Math.max(0, amount); }
    public int missedCheckpoints() { return missedCheckpoints; }
    public int offRouteTicks() { return offRouteTicks; }
    public void addOffRouteTicks(int ticks) { offRouteTicks += Math.max(0, ticks); }
    public void resetOffRouteTicks() { offRouteTicks = 0; }

    /** Jaką część trasy gracz przejechał (0..1). Tryb punktów = 1.0. */
    public double coverage() {
        if (!hasRoute()) return 1.0D;
        int segments = route.segmentCount();
        int reached = Math.max(0, nextCheckpoint - 1 - missedCheckpoints);
        return Math.max(0.0D, Math.min(1.0D, (double) reached / (double) segments));
    }

    public Location lastPosition() { return lastPosition; }
    public void lastPosition(Location location) { this.lastPosition = location == null ? null : location.clone(); }

    // ---------------- ULEPSZENIA (zrzut) ----------------

    public void applySkills(double penaltyMultiplier, double speedBonus, int greenHalf, int hitReduction) {
        this.penaltyMultiplier = Math.max(0.0D, penaltyMultiplier);
        this.speedBonus = Math.max(0.0D, speedBonus);
        this.greenHalf = Math.max(0, greenHalf);
        this.hitReduction = Math.max(0, hitReduction);
    }

    public double penaltyMultiplier() { return penaltyMultiplier; }
    public double speedBonus() { return speedBonus; }
    public int greenHalf() { return greenHalf; }
    public int hitReduction() { return hitReduction; }

    /** Wymagana liczba trafień po uwzględnieniu ulepszenia. */
    public int effectiveRequiredHits(int configured) {
        return Math.max(1, configured - hitReduction);
    }

    // ---------------- KALIBRACJA ----------------

    public void movePointer() {
        boolean wasGreen = isInGreenZone();
        pointer += pointerDirection;
        if (pointer >= TRACK_CELLS - 1) { pointer = TRACK_CELLS - 1; pointerDirection = -1; }
        else if (pointer <= 0) { pointer = 0; pointerDirection = 1; }
        boolean nowGreen = isInGreenZone();
        if (!wasGreen && nowGreen) canClick = true;
        if (wasGreen && !nowGreen) canClick = false;
    }

    public boolean isInGreenZone() {
        return Math.abs(pointer - GREEN_CELL) <= greenHalf;
    }
}
