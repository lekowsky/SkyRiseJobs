package pl.skyrise.jobs.features.gardener.model;

import org.bukkit.Location;
import org.bukkit.Material;

public final class SickPlant {
    public enum State { SICK, INSPECTING, DIAGNOSED, DEAD }

    private final Location location;
    private final Material originalMaterial;
    private Ailment ailment;
    private State state = State.SICK;
    private long deadUntilMillis;

    public SickPlant(Location location, Material originalMaterial) {
        this.location = location;
        this.originalMaterial = originalMaterial;
    }

    public Location location() { return location; }
    public Material originalMaterial() { return originalMaterial; }
    public Ailment ailment() { return ailment; }
    public void setAilment(Ailment ailment) { this.ailment = ailment; }
    public State state() { return state; }
    public void setState(State state) { this.state = state; }
    public long deadUntilMillis() { return deadUntilMillis; }
    public void setDeadUntilMillis(long deadUntilMillis) { this.deadUntilMillis = deadUntilMillis; }
    public boolean inspected() { return ailment != null && state == State.DIAGNOSED; }
}
