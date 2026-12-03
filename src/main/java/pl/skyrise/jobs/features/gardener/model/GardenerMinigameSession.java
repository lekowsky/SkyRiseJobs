package pl.skyrise.jobs.features.gardener.model;

import org.bukkit.Location;

public final class GardenerMinigameSession {
    private final Location plantLocation;
    private int remaining;

    public GardenerMinigameSession(Location plantLocation, int remaining) {
        this.plantLocation = plantLocation;
        this.remaining = remaining;
    }

    public Location plantLocation() { return plantLocation; }
    public int remaining() { return remaining; }
    public void decrement() { if (remaining > 0) remaining--; }
}
