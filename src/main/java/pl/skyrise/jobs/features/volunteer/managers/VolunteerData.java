package pl.skyrise.jobs.features.volunteer.managers;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import pl.skyrise.jobs.features.volunteer.VolunteerFeature;

import java.util.UUID;

public final class VolunteerData {

    private final VolunteerFeature feature;
    private FileConfiguration data;

    public VolunteerData(VolunteerFeature feature) {
        this.feature = feature;
    }

    public void load() {
        this.data = feature.plugin().storage().data(feature.id());
    }

    public void save() {
        feature.plugin().storage().save(feature.id());
    }

    public int level(Player player) {
        return data.getInt(path(player.getUniqueId()) + ".level", 0);
    }

    public int xp(Player player) {
        return data.getInt(path(player.getUniqueId()) + ".xp", 0);
    }

    public void setLevel(Player player, int level) {
        data.set(path(player.getUniqueId()) + ".level", Math.max(0, Math.min(feature.configManager().maxLevel(), level)));
        data.set(path(player.getUniqueId()) + ".xp", 0);
        save();
    }

    public int addXp(Player player, int amount) {
        int oldLevel = level(player);
        int level = oldLevel;
        int xp = xp(player) + Math.max(0, amount);
        while (level < feature.configManager().maxLevel()) {
            int needed = feature.configManager().xpForNextLevel(level);
            if (needed <= 0 || xp < needed) break;
            xp -= needed;
            level++;
        }
        data.set(path(player.getUniqueId()) + ".level", level);
        data.set(path(player.getUniqueId()) + ".xp", level >= feature.configManager().maxLevel() ? 0 : xp);
        save();
        return level - oldLevel;
    }

    public int points(Player player) {
        return data.getInt(path(player.getUniqueId()) + ".skill-points", 0);
    }

    public void addPoints(Player player, int amount) {
        setPoints(player, points(player) + amount);
    }

    public void setPoints(Player player, int points) {
        data.set(path(player.getUniqueId()) + ".skill-points", Math.max(0, points));
        save();
    }

    public boolean unlocked(Player player, String animalId, int defaultCost) {
        return defaultCost <= 0 || data.getBoolean(path(player.getUniqueId()) + ".unlocked." + animalId, false);
    }

    public void unlock(Player player, String animalId) {
        data.set(path(player.getUniqueId()) + ".unlocked." + animalId, true);
        save();
    }

    public int skillLevel(Player player, String skillId) {
        return data.getInt(path(player.getUniqueId()) + ".skills." + skillId, 0);
    }

    public void setSkillLevel(Player player, String skillId, int level) {
        data.set(path(player.getUniqueId()) + ".skills." + skillId, Math.max(0, level));
        save();
    }

    public double totalEarned(Player player) {
        return data.getDouble(path(player.getUniqueId()) + ".total-earned", 0.0D);
    }

    public int completedWalks(Player player) {
        return data.getInt(path(player.getUniqueId()) + ".completed-walks", 0);
    }

    public void addCompleted(Player player, double earned) {
        String path = path(player.getUniqueId());
        data.set(path + ".completed-walks", data.getInt(path + ".completed-walks", 0) + 1);
        data.set(path + ".total-earned", totalEarned(player) + Math.max(0.0D, earned));
        save();
    }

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
            case "jobs" -> data.set(base + ".completed-walks", null);
            case "all" -> data.set(base, null); // wszystko
            default -> { return; } // nieznana statystyka - nie ruszamy danych
        }
        save();
    }

    public void resetPlayer(Player player) {
        data.set(path(player.getUniqueId()), null);
        save();
    }

    private String path(UUID uuid) {
        return "players." + uuid;
    }
}
