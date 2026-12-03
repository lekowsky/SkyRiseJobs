package pl.skyrise.jobs.features.miner.managers;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import pl.skyrise.jobs.features.miner.MinerFeature;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Dane gracza w pracy górnika: poziom, XP, punkty, ulepszenia i zarobki. */
public final class MinerData {

    private final MinerFeature feature;
    private FileConfiguration data;

    public MinerData(MinerFeature feature) { this.feature = feature; }

    public void load() { data = feature.plugin().storage().data(feature.id()); }
    public void save() { feature.plugin().storage().save(feature.id()); }

    private String path(UUID uuid) { return "players." + uuid; }

    public int level(Player player) { return data.getInt(path(player.getUniqueId()) + ".level", 0); }
    public int xp(Player player) { return data.getInt(path(player.getUniqueId()) + ".xp", 0); }
    public int points(Player player) { return data.getInt(path(player.getUniqueId()) + ".skill-points", 0); }

    public void setPoints(Player player, int points) {
        data.set(path(player.getUniqueId()) + ".skill-points", Math.max(0, points));
        save();
    }

    public void addPoints(Player player, int points) { setPoints(player, points(player) + points); }

    public int skillLevel(Player player, String skillId) {
        return data.getInt(path(player.getUniqueId()) + ".skills." + skillId.toLowerCase(), 0);
    }

    public void setSkillLevel(Player player, String skillId, int level) {
        data.set(path(player.getUniqueId()) + ".skills." + skillId.toLowerCase(), Math.max(0, level));
        save();
    }

    public double totalEarned(Player player) { return data.getDouble(path(player.getUniqueId()) + ".total-earned", 0.0D); }
    public int completedShifts(Player player) { return data.getInt(path(player.getUniqueId()) + ".completed-shifts", 0); }

    public int addXp(Player player, int amount) {
        int oldLevel = level(player);
        int level = oldLevel;
        int xp = xp(player) + Math.max(0, amount);

        while (level < feature.configManager().maxLevel()) {
            int required = feature.configManager().xpForLevel(level);
            if (required <= 0 || xp < required) break;
            xp -= required;
            level++;
        }

        String base = path(player.getUniqueId());
        data.set(base + ".level", level);
        data.set(base + ".xp", level >= feature.configManager().maxLevel() ? 0 : xp);
        save();
        return level - oldLevel;
    }

    public void addCompleted(Player player, double earned) {
        String base = path(player.getUniqueId());
        data.set(base + ".completed-shifts", completedShifts(player) + 1);
        data.set(base + ".total-earned", totalEarned(player) + Math.max(0.0D, earned));
        save();
    }

    public void setLevel(Player player, int level) {
        String base = path(player.getUniqueId());
        data.set(base + ".level", Math.max(0, Math.min(feature.configManager().maxLevel(), level)));
        data.set(base + ".xp", 0);
        save();
    }

    // ---------------- CZYSZCZENIE ----------------

    /**
     * Usunięcie jednej statystyki gracza (reszta danych zostaje).
     * Klucz: level | xp | points | skills | earned | jobs | all (patrz JobCommandNames.statKey).
     */
    public void clear(Player player, String stat) {
        String base = path(player.getUniqueId());
        switch (stat == null ? "all" : stat) {
            case "level" -> { data.set(base + ".level", null); data.set(base + ".xp", null); }
            case "xp" -> data.set(base + ".xp", null);
            case "points" -> data.set(base + ".skill-points", null);
            case "skills" -> data.set(base + ".skills", null);
            case "earned" -> data.set(base + ".total-earned", null);
            case "jobs" -> data.set(base + ".completed-shifts", null);
            case "all" -> data.set(base, null); // wszystko
            default -> { return; } // nieznana statystyka - nie ruszamy danych
        }
        save();
    }

    public void reset(Player player) {
        data.set(path(player.getUniqueId()), null);
        save();
    }
}
