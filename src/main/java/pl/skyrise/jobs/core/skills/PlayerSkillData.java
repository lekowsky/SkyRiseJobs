package pl.skyrise.jobs.core.skills;

import java.util.HashMap;
import java.util.Map;

public final class PlayerSkillData {

    private int points;
    private final Map<String, Integer> levels = new HashMap<>();

    public int points() {
        return points;
    }

    public void setPoints(int points) {
        this.points = Math.max(0, points);
    }

    public void addPoints(int amount) {
        setPoints(points + amount);
    }

    public int level(String skillId) {
        return levels.getOrDefault(skillId, 0);
    }

    public void setLevel(String skillId, int level) {
        levels.put(skillId, Math.max(0, level));
    }

    public Map<String, Integer> levels() {
        return levels;
    }
}
