package pl.skyrise.jobs.features.gardener.model;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

public final class GardenerSession {
    private final Player player;
    private final Instant startedAt = Instant.now();
    private final Map<String, SickPlant> sickPlants = new HashMap<>();
    private boolean inspecting;
    private String inspectingKey;
    private int healed;
    private int killed;

    public GardenerSession(Player player) { this.player = player; }
    public Player player() { return player; }
    public Instant startedAt() { return startedAt; }
    public int healed() { return healed; }
    public int killed() { return killed; }
    public void addHealed() { healed++; }
    public void addKilled() { killed++; }
    public boolean inspecting() { return inspecting; }
    public void setInspecting(boolean inspecting) { this.inspecting = inspecting; }
    public String inspectingKey() { return inspectingKey; }
    public void setInspectingKey(String inspectingKey) { this.inspectingKey = inspectingKey; }
    public Collection<SickPlant> plants() { return sickPlants.values(); }
    public int sickCount() { return (int) sickPlants.values().stream().filter(p -> p.state() != SickPlant.State.DEAD).count(); }
    public void addPlant(SickPlant plant) { sickPlants.put(key(plant.location()), plant); }
    public SickPlant getPlant(Location location) { return sickPlants.get(key(location)); }
    public void removePlant(Location location) { sickPlants.remove(key(location)); }
    public boolean isSick(Location location) { SickPlant p = getPlant(location); return p != null && p.state() != SickPlant.State.DEAD; }
    public boolean isExcluded(Location location) { SickPlant p = getPlant(location); return p != null && p.state() == SickPlant.State.DEAD; }
    public String key(Location l) { return l.getWorld().getName()+":"+l.getBlockX()+":"+l.getBlockY()+":"+l.getBlockZ(); }
}
