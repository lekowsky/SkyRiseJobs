package pl.skyrise.jobs.features.lumberjack.model;

import org.bukkit.Location;
import org.bukkit.Material;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Stanowisko pracy drwala: region + lista bloków (z ich materiałem bazowym, czyli etapem 1).
 *
 * Etapy wynikają z materiału w świecie, więc nie trzeba trzymać osobnego stanu:
 * KŁODA -> OKOROWANE -> DESKI -> POWIETRZE (znika).
 */
public final class Station {

    /**
     * Pozycja bloku, jego materiał bazowy (etap 1 - drewno) oraz oś ułożenia (Orientable axis).
     * Dzięki osi kłoda leżąca bokiem po okorowaniu i odrodzeniu nadal leży w tym samym kierunku.
     */
    public record Slot(int x, int y, int z, Material base, String axis) {

        public Slot(int x, int y, int z, Material base) {
            this(x, y, z, base, "Y");
        }

        public String serialize() {
            return x + ";" + y + ";" + z + ";" + base.name() + ";" + axis();
        }

        public static Slot deserialize(String raw) {
            String[] parts = raw.split(";");
            if (parts.length < 4) return null;
            Material material = Material.matchMaterial(parts[3]);
            if (material == null) return null;

            String axis = "Y";
            if (parts.length >= 5) {
                String value = parts[4].trim().toUpperCase();
                if (value.equals("X") || value.equals("Y") || value.equals("Z")) axis = value;
            }
            return new Slot(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), material, axis);
        }
    }

    private final String id;
    private final String world;
    private final Location pos1;
    private final Location pos2;
    private final int cooldownSeconds;
    private final List<Slot> slots;

    public Station(String id, String world, Location pos1, Location pos2, int cooldownSeconds, List<Slot> slots) {
        this.id = id;
        this.world = world;
        this.pos1 = pos1;
        this.pos2 = pos2;
        this.cooldownSeconds = cooldownSeconds;
        this.slots = new ArrayList<>(slots);
    }

    public String id() { return id; }
    public String world() { return world; }
    public Location pos1() { return pos1; }
    public Location pos2() { return pos2; }
    public int cooldownSeconds() { return cooldownSeconds; }
    public List<Slot> slots() { return Collections.unmodifiableList(slots); }
    public int size() { return slots.size(); }

    /** Slot na danej pozycji (gdy stanowisko go zawiera). */
    public java.util.Optional<Slot> slotAt(int x, int y, int z) {
        for (Slot slot : slots) {
            if (slot.x() == x && slot.y() == y && slot.z() == z) return java.util.Optional.of(slot);
        }
        return java.util.Optional.empty();
    }

    /** Przywraca stanowisko do etapu 1 (wszystkie bloki jako drewno, z zachowaniem osi ułożenia). */
    public void respawn(org.bukkit.World bukkitWorld) {
        for (Slot slot : slots) {
            org.bukkit.block.Block block = bukkitWorld.getBlockAt(slot.x(), slot.y(), slot.z());
            block.setType(slot.base(), false);
            applyAxis(block, slot.axis());
        }
    }

    /** Ustawia oś kłody (Orientable), gdy blok ją obsługuje. */
    public static void applyAxis(org.bukkit.block.Block block, String axis) {
        org.bukkit.block.data.BlockData data = block.getBlockData();
        if (data instanceof org.bukkit.block.data.Orientable orientable) {
            try {
                orientable.setAxis(org.bukkit.Axis.valueOf(axis));
                block.setBlockData(orientable, false);
            } catch (IllegalArgumentException ignored) {
                // nieznana os - zostawiamy domyslna
            }
        }
    }
}
