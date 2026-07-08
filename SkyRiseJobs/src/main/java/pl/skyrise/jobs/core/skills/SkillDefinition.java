package pl.skyrise.jobs.core.skills;

import java.util.Map;

public record SkillDefinition(
        String id,
        String displayName,
        int maxLevel,
        int requiredPlayerLevel,
        Map<Integer, Integer> costPerLevel,
        Map<String, Double> effects
) {

    public int costForLevel(int level) {
        return costPerLevel.getOrDefault(level, 1);
    }

    public double effect(String key, int level) {
        return effects.getOrDefault(key, 0.0D) * level;
    }
}
