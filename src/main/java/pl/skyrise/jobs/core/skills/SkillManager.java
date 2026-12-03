package pl.skyrise.jobs.core.skills;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import pl.skyrise.jobs.SkyRiseJobsPlugin;
import pl.skyrise.jobs.core.storage.JobStorage;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class SkillManager {

    private final SkyRiseJobsPlugin plugin;
    private final JobStorage storage;
    private final Map<String, SkillTree> trees = new HashMap<>();

    public SkillManager(SkyRiseJobsPlugin plugin, JobStorage storage) {
        this.plugin = plugin;
        this.storage = storage;
    }

    public void registerTree(SkillTree tree) {
        trees.put(tree.jobId(), tree);
    }

    public void unregisterTree(String jobId) {
        trees.remove(jobId);
    }

    public Optional<SkillTree> tree(String jobId) {
        return Optional.ofNullable(trees.get(jobId));
    }

    public SkillTree loadTreeFromConfig(String jobId, FileConfiguration config) {
        SkillTree tree = new SkillTree(jobId);
        ConfigurationSection section = config.getConfigurationSection("skills");
        if (section == null) return tree;

        for (String skillId : section.getKeys(false)) {
            ConfigurationSection skillSection = section.getConfigurationSection(skillId);
            if (skillSection == null) continue;

            Map<Integer, Integer> costs = new LinkedHashMap<>();
            ConfigurationSection costSection = skillSection.getConfigurationSection("cost-per-level");
            if (costSection != null) {
                for (String level : costSection.getKeys(false)) {
                    costs.put(Integer.parseInt(level), costSection.getInt(level));
                }
            }

            Map<String, Double> effects = new LinkedHashMap<>();
            ConfigurationSection effectSection = skillSection.getConfigurationSection("effects");
            if (effectSection != null) {
                for (String effect : effectSection.getKeys(false)) {
                    effects.put(effect, effectSection.getDouble(effect));
                }
            }

            tree.add(new SkillDefinition(
                    skillId,
                    skillSection.getString("name", skillId),
                    skillSection.getInt("max-level", 1),
                    skillSection.getInt("required-player-level", 1),
                    costs,
                    effects
            ));
        }
        registerTree(tree);
        return tree;
    }

    public PlayerSkillData getPlayerData(String jobId, UUID playerId) {
        FileConfiguration data = storage.data(jobId);
        String path = "players." + playerId + ".skills";
        PlayerSkillData skillData = new PlayerSkillData();
        skillData.setPoints(data.getInt(path + ".points", 0));
        ConfigurationSection levels = data.getConfigurationSection(path + ".levels");
        if (levels != null) {
            for (String skillId : levels.getKeys(false)) skillData.setLevel(skillId, levels.getInt(skillId));
        }
        return skillData;
    }

    public void savePlayerData(String jobId, UUID playerId, PlayerSkillData skillData) {
        FileConfiguration data = storage.data(jobId);
        String path = "players." + playerId + ".skills";
        data.set(path + ".points", skillData.points());
        for (var entry : skillData.levels().entrySet()) {
            data.set(path + ".levels." + entry.getKey(), entry.getValue());
        }
        storage.save(jobId);
    }

    public boolean upgrade(Player player, String jobId, String skillId, int playerJobLevel) {
        SkillTree tree = trees.get(jobId);
        if (tree == null) return false;
        SkillDefinition definition = tree.find(skillId).orElse(null);
        if (definition == null) return false;

        PlayerSkillData data = getPlayerData(jobId, player.getUniqueId());
        int nextLevel = data.level(skillId) + 1;
        if (nextLevel > definition.maxLevel()) {
            plugin.messages().sendWarning(player, "Ta umiejętność ma już maksymalny poziom.");
            return false;
        }
        if (playerJobLevel < definition.requiredPlayerLevel()) {
            plugin.messages().sendWarning(player, "Wymagany poziom pracy: " + definition.requiredPlayerLevel() + ".");
            return false;
        }
        int cost = definition.costForLevel(nextLevel);
        if (data.points() < cost) {
            plugin.messages().sendWarning(player, "Masz za mało punktów umiejętności.");
            return false;
        }

        data.setPoints(data.points() - cost);
        data.setLevel(skillId, nextLevel);
        savePlayerData(jobId, player.getUniqueId(), data);
        plugin.messages().sendSuccess(player, "Ulepszono " + definition.displayName() + " na poziom " + nextLevel + ".");
        return true;
    }
}
