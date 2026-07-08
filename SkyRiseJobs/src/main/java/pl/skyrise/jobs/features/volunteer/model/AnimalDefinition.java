package pl.skyrise.jobs.features.volunteer.model;

import org.bukkit.Material;
import org.bukkit.entity.EntityType;

import java.util.List;

public record AnimalDefinition(
        String id,
        String name,
        String category,
        EntityType entityType,
        Material icon,
        double multiplier,
        int unlockCostPu,
        int requiredLevel,
        List<String> randomNames
) {
}
