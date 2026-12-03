package pl.skyrise.jobs.features.gardener.managers;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import pl.skyrise.jobs.features.gardener.GardenerFeature;

import java.util.UUID;

public final class GardenerData {
    private final GardenerFeature feature;
    private FileConfiguration data;
    public GardenerData(GardenerFeature feature) { this.feature = feature; }
    public void load() { data = feature.plugin().storage().data(feature.id()); }
    public void save() { feature.plugin().storage().save(feature.id()); }
    private String path(UUID uuid) { return "players." + uuid; }

    public int level(Player p) { return data.getInt(path(p.getUniqueId()) + ".level", 0); }
    public int xp(Player p) { return data.getInt(path(p.getUniqueId()) + ".xp", 0); }
    public int points(Player p) { return data.getInt(path(p.getUniqueId()) + ".skill-points", 0); }
    public void setPoints(Player p, int points) { data.set(path(p.getUniqueId()) + ".skill-points", Math.max(0, points)); save(); }
    public void addPoints(Player p, int points) { setPoints(p, points(p) + points); }
    public int skillLevel(Player p, String skill) { return data.getInt(path(p.getUniqueId()) + ".skills." + skill, 0); }
    public void setSkillLevel(Player p, String skill, int level) { data.set(path(p.getUniqueId()) + ".skills." + skill, Math.max(0, level)); save(); }
    public double totalEarned(Player p) { return data.getDouble(path(p.getUniqueId()) + ".total-earned", 0.0); }
    public int healed(Player p) { return data.getInt(path(p.getUniqueId()) + ".healed", 0); }
    public void addCompleted(Player p, int healed, double earned) { String path = path(p.getUniqueId()); data.set(path + ".healed", healed(p) + healed); data.set(path + ".total-earned", totalEarned(p) + earned); save(); }
    public int addXp(Player p, int amount) { int old = level(p), lvl = old, xp = xp(p) + Math.max(0, amount); while (lvl < feature.configManager().maxLevel()) { int need = feature.configManager().xpForLevel(lvl); if (need <= 0 || xp < need) break; xp -= need; lvl++; } data.set(path(p.getUniqueId()) + ".level", lvl); data.set(path(p.getUniqueId()) + ".xp", lvl >= feature.configManager().maxLevel() ? 0 : xp); save(); return lvl - old; }
    public void setLevel(Player p, int level) { data.set(path(p.getUniqueId()) + ".level", Math.max(0, Math.min(feature.configManager().maxLevel(), level))); data.set(path(p.getUniqueId()) + ".xp", 0); save(); }
    /**
     * Usunięcie jednej statystyki gracza (reszta danych zostaje).
     * Klucz: level | xp | points | skills | earned | jobs | all (patrz JobCommandNames.statKey).
     */
    public void clear(Player p, String stat) {
        String base = path(p.getUniqueId());
        switch (stat == null ? "all" : stat) {
            case "level" -> { data.set(base + ".level", null); data.set(base + ".xp", null); }
            case "xp" -> data.set(base + ".xp", null);
            case "points" -> data.set(base + ".skill-points", null);
            case "skills" -> data.set(base + ".skills", null);
            case "earned" -> data.set(base + ".total-earned", null);
            case "jobs" -> data.set(base + ".healed", null);
            case "all" -> data.set(base, null); // wszystko
            default -> { return; } // nieznana statystyka - nie ruszamy danych
        }
        save();
    }

    public void reset(Player p) { data.set(path(p.getUniqueId()), null); save(); }
}
