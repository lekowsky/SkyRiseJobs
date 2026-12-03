package pl.skyrise.jobs.features.windowcleaning.managers;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import pl.skyrise.jobs.features.windowcleaning.WindowCleaningFeature;

public class DataManager {

    private final WindowCleaningFeature plugin;
    private FileConfiguration data;

    public DataManager(WindowCleaningFeature plugin) {
        this.plugin = plugin;
    }

    public void init() {
        this.data = plugin.getPlugin().storage().data(plugin.id());
    }

    public void close() {
        save();
    }

    public int getPlayerLevel(Player player) {
        return data.getInt(path(player) + ".level", 0);
    }

    public int getPlayerXP(Player player) {
        return data.getInt(path(player) + ".xp", 0);
    }

    public void setPlayerXP(Player player, int xp) {
        data.set(path(player) + ".xp", Math.max(0, xp));
        save();
    }

    public void setPlayerLevel(Player player, int level) {
        data.set(path(player) + ".level", Math.max(0, level));
        save();
    }

    public double getTotalEarned(Player player) {
        return data.getDouble(path(player) + ".total-earned", 0.0D);
    }

    public void addCompletedJob(Player player, double earned) {
        String path = path(player);
        data.set(path + ".total-earned", getTotalEarned(player) + Math.max(0.0D, earned));
        data.set(path + ".completed-jobs", data.getInt(path + ".completed-jobs", 0) + 1);
        save();
    }

    public int getSkillPoints(Player player) {
        return data.getInt(path(player) + ".skill-points", 0);
    }

    public void setSkillPoints(Player player, int points) {
        data.set(path(player) + ".skill-points", Math.max(0, points));
        save();
    }

    public int getSkillLevel(Player player, String skillId) {
        return data.getInt(path(player) + ".skills." + skillId, 0);
    }

    public void setSkillLevel(Player player, String skillId, int level) {
        data.set(path(player) + ".skills." + skillId, Math.max(0, level));
        save();
    }

    /**
     * Usunięcie jednej statystyki gracza (reszta danych zostaje).
     * Klucz: level | xp | points | skills | earned | jobs | all (patrz JobCommandNames.statKey).
     */
    public void clear(Player player, String stat) {
        String base = path(player);
        switch (stat == null ? "all" : stat) {
            case "level" -> { data.set(base + ".level", null); data.set(base + ".xp", null); }
            case "xp" -> data.set(base + ".xp", null);
            case "points" -> data.set(base + ".skill-points", null);
            case "skills" -> data.set(base + ".skills", null);
            case "earned" -> data.set(base + ".total-earned", null);
            case "jobs" -> data.set(base + ".completed-jobs", null);
            case "all" -> data.set(base, null); // wszystko
            default -> { return; } // nieznana statystyka - nie ruszamy danych
        }
        save();
    }

    public void resetPlayer(Player player) {
        data.set(path(player), null);
        save();
    }

    private String path(Player player) {
        return "players." + player.getUniqueId();
    }

    private void save() {
        plugin.getPlugin().storage().save(plugin.id());
    }
}
