package pl.skyrise.jobs.features.miner.model;

import org.bukkit.Location;
import org.bukkit.Material;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * Strefa wydobycia w kopalni: region + lista bloków surowca (z materiałem bazowym).
 *
 * Głębsze strefy mają wyższy wymagany poziom pracy i wyższy mnożnik zarobku.
 * Strefa może mieć własny cykl resetu (reset-seconds) i hologram z odliczaniem.
 */
public final class MineZone {

    /** Pozycja bloku i jego materiał bazowy (po odrodzeniu wraca ten sam surowiec). */
    public record Slot(int x, int y, int z, Material base) {

        public String serialize() {
            return x + ";" + y + ";" + z + ";" + base.name();
        }

        public static Slot deserialize(String raw) {
            if (raw == null || raw.isBlank()) return null;
            String[] parts = raw.split(";");
            if (parts.length < 4) return null;
            Material material = Material.matchMaterial(parts[3]);
            if (material == null) return null;
            try {
                return new Slot(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]),
                        Integer.parseInt(parts[2]), material);
            } catch (NumberFormatException exception) {
                return null;
            }
        }
    }

    private final String id;
    private final String world;
    private final Location pos1;
    private final Location pos2;
    private final int requiredLevel;
    private final double payoutMultiplier;
    private final int respawnSeconds;
    private final int resetSeconds;
    private final String npcId;
    private final Location hologram;
    private final List<Slot> slots;

    public MineZone(String id, String world, Location pos1, Location pos2, int requiredLevel,
                    double payoutMultiplier, int respawnSeconds, int resetSeconds,
                    String npcId, Location hologram, List<Slot> slots) {
        this.id = id;
        this.world = world;
        this.pos1 = pos1;
        this.pos2 = pos2;
        this.requiredLevel = requiredLevel;
        this.payoutMultiplier = payoutMultiplier;
        this.respawnSeconds = respawnSeconds;
        this.resetSeconds = resetSeconds;
        this.npcId = npcId;
        this.hologram = hologram;
        this.slots = new ArrayList<>(slots);
    }

    public String id() { return id; }
    public String world() { return world; }
    public Location pos1() { return pos1; }
    public Location pos2() { return pos2; }
    public int requiredLevel() { return requiredLevel; }
    public double payoutMultiplier() { return payoutMultiplier; }
    public int respawnSeconds() { return respawnSeconds; }
    /** Co ile sekund cała strefa wraca do stanu początkowego (0 = wyłączone). */
    public int resetSeconds() { return resetSeconds; }
    /** NPC przypisany do strefy (puste = domyślny). */
    public String npcId() { return npcId; }
    public Location hologram() { return hologram; }
    public List<Slot> slots() { return Collections.unmodifiableList(slots); }
    public int size() { return slots.size(); }

    public Optional<Slot> slotAt(int x, int y, int z) {
        for (Slot slot : slots) {
            if (slot.x() == x && slot.y() == y && slot.z() == z) return Optional.of(slot);
        }
        return Optional.empty();
    }
}
