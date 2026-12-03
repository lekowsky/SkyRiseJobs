package pl.skyrise.jobs.features.volunteer.managers;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import pl.skyrise.jobs.core.util.LocationSerializer;
import pl.skyrise.jobs.features.volunteer.VolunteerFeature;
import pl.skyrise.jobs.features.volunteer.model.AnimalDefinition;

import java.util.LinkedHashMap;
import java.util.Map;

public final class VolunteerConfig {

    private final VolunteerFeature feature;

    public VolunteerConfig(VolunteerFeature feature) {
        this.feature = feature;
    }

    public Map<String, AnimalDefinition> animals() {
        Map<String, AnimalDefinition> animals = new LinkedHashMap<>();
        ConfigurationSection section = feature.config().getConfigurationSection("animals");
        if (section == null) return animals;
        for (String id : section.getKeys(false)) {
            ConfigurationSection animal = section.getConfigurationSection(id);
            if (animal == null) continue;
            try {
                animals.put(id, new AnimalDefinition(
                        id,
                        animal.getString("name", id),
                        animal.getString("category", "basic"),
                        EntityType.valueOf(animal.getString("entity-type", "PIG").toUpperCase()),
                        Material.valueOf(animal.getString("icon", "LEAD").toUpperCase()),
                        animal.getDouble("multiplier", 1.0D),
                        animal.getInt("unlock-cost-pu", 0),
                        animal.getInt("required-level", 1),
                        animal.getStringList("names")
                ));
            } catch (IllegalArgumentException ignored) {
                feature.plugin().getLogger().warning("Pominięto błędne zwierzę w configu wolontariusza: " + id);
            }
        }
        return animals;
    }

    public String categoryName(String categoryId) {
        return feature.config().getString("categories." + categoryId + ".name", categoryId);
    }

    public Location npcLocation() {
        return LocationSerializer.deserialize(feature.config().getString("npc.location", ""));
    }

    public void setNpcLocation(Location location) {
        feature.config().set("npc.location", LocationSerializer.serialize(location));
        feature.saveConfig();
    }

    public double payForDistance(double effectiveDistance) {
        double min = feature.config().getDouble("settings.base-route-min", 5.0D);
        double max = feature.config().getDouble("settings.base-route-max", 40.0D);
        double perBlock = feature.config().getDouble("settings.money-per-block", 0.04D);
        double maxDistance = feature.config().getDouble("settings.max-paid-distance", 900.0D);
        double counted = Math.max(0.0D, Math.min(maxDistance, effectiveDistance));
        return Math.max(min, Math.min(max, min + counted * perBlock));
    }

    public double minimumEffectiveDistance() {
        return feature.config().getDouble("settings.minimum-effective-distance", 80.0D);
    }

    public double minimumLeaveDistance() {
        return feature.config().getDouble("settings.minimum-leave-distance", 25.0D);
    }

    public double returnRadius() {
        return feature.config().getDouble("settings.return-radius", 8.0D);
    }

    public double minStepDistance() {
        return feature.config().getDouble("settings.min-step-distance", 1.3D);
    }

    public double maxStepDistance() {
        return feature.config().getDouble("settings.max-step-distance", 8.5D);
    }

    public int maxAnimals() {
        return feature.config().getInt("settings.max-active-animals", 3);
    }

    public int maxAnimalsFor(org.bukkit.entity.Player player) {
        // Sloty wolontariusza:
        // poziom 0-2 = 1 zwierzę, poziom 3-4 = 2 zwierzęta, poziom 5 = 3 zwierzęta.
        int level = feature.data().level(player);
        if (level >= 5) return 3;
        if (level >= 3) return 2;
        return 1;
    }

    public int maxLevel() {
        return feature.config().getInt("levels.max-level", 5);
    }

    public int xpForNextLevel(int currentLevel) {
        if (currentLevel >= maxLevel()) return 0;
        return feature.config().getInt("levels.xp-per-level." + currentLevel, 5 * currentLevel);
    }

    public double maxDistanceFromAnimal() {
        return feature.config().getDouble("settings.max-distance-from-animal", 22.0D);
    }

    public long monitorInterval() {
        return feature.config().getLong("settings.monitor-interval-ticks", 20L);
    }

    public double skillPointChance(double walkedDistance) {
        double base = feature.config().getDouble("settings.skill-point-base-chance", 0.04D);
        double perBlock = feature.config().getDouble("settings.skill-point-chance-per-block", 0.0008D);
        return Math.min(0.75D, base + walkedDistance * perBlock);
    }

    public double deathPenalty() {
        return feature.config().getDouble("settings.death-penalty", 20.0D);
    }

    public double abandonPenalty() {
        return feature.config().getDouble("settings.abandon-penalty", 10.0D);
    }

    public void playSound(Player player, String key, Sound fallback, float volume, float pitch) {
        String path = "sounds." + key;
        if (!feature.config().getBoolean(path + ".enabled", true)) return;
        String sound = feature.config().getString(path + ".name", "");
        float configuredVolume = (float) feature.config().getDouble(path + ".volume", volume);
        float configuredPitch = (float) feature.config().getDouble(path + ".pitch", pitch);
        if (sound == null || sound.isBlank()) player.playSound(player.getLocation(), fallback, configuredVolume, configuredPitch);
        else player.playSound(player.getLocation(), sound, configuredVolume, configuredPitch);
    }
}
