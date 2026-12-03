package pl.skyrise.jobs.features.archeology.model;

import org.bukkit.Location;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Sesja pracy gracza: co znalazł i ile to jest warte przy oddaniu szefowi.
 */
public final class ArcheologySession {

    /** Pojedyncze znalezisko zapamiętane do rozliczenia przy szefie. */
    public record Find(ItemStack item, double payout, int xp) {
    }

    private final List<Find> finds = new ArrayList<>();
    /** Blok przypisany do gracza - nie może w trakcie czyszczenia przejść na inny. */
    private Location lockedBlock;
    /** Czy gracz ma aktualnie pędzel (znika po oddaleniu się od stanowiska). */
    private boolean brushHeld = true;

    public void addFind(Find find) { finds.add(find); }

    public Location lockedBlock() { return lockedBlock; }
    public void lockedBlock(Location location) { this.lockedBlock = location; }
    public void clearLockedBlock() { this.lockedBlock = null; }

    public boolean brushHeld() { return brushHeld; }
    public void brushHeld(boolean brushHeld) { this.brushHeld = brushHeld; }
    public List<Find> finds() { return List.copyOf(finds); }
    public int findCount() { return finds.size(); }

    /** Wartość wszystkich znalezisk. */
    public double totalValue() {
        double total = 0.0D;
        for (Find find : finds) total += find.payout();
        return total;
    }
}
