package pl.skyrise.jobs.features.windowcleaning.managers;

import org.bukkit.Sound;
import org.bukkit.entity.Player;
import pl.skyrise.jobs.features.windowcleaning.WindowCleaningFeature;

public class SkillManager {
    private final WindowCleaningFeature plugin;
    public SkillManager(WindowCleaningFeature plugin) { this.plugin = plugin; }

    public int getSkillLevel(Player player, String skillId) {
        return plugin.getDataManager().getSkillLevel(player, skillId);
    }

    public void upgradeSkill(Player player, String skillId) {
        int current = getSkillLevel(player, skillId);
        int max = plugin.getConfigManager().getMaxSkillLevel(skillId);
        if (current >= max) {
            plugin.sendMessage(player, "§cOsiągnąłeś maksymalny poziom tej umiejętności!");
            return;
        }
        int playerLevel = plugin.getDataManager().getPlayerLevel(player);
        int requiredLevel = plugin.getConfigManager().getRequiredPlayerLevel(skillId);
        if (playerLevel < requiredLevel) {
            plugin.sendMessage(player, "§cPotrzebujesz poziomu " + requiredLevel + " w pracy, aby odblokować tę umiejętność!");
            return;
        }
        int points = plugin.getDataManager().getSkillPoints(player);
        int cost = plugin.getConfigManager().getSkillCost(skillId, current + 1);
        if (points < cost) {
            plugin.sendMessage(player, "§cNie masz wystarczającej liczby punktów! Potrzebujesz " + cost);
            return;
        }
        plugin.getDataManager().setSkillPoints(player, points - cost);
        plugin.getDataManager().setSkillLevel(player, skillId, current + 1);
        plugin.sendMessage(player, "§aUlepszono §e" + getSkillName(skillId) + " §ado poziomu §e" + (current + 1));
        plugin.playSound(player, "skill-upgrade", Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
    }

    public String getSkillName(String skillId) {
        return plugin.getConfig().getString("skills." + skillId + ".name", skillId);
    }
    public int getMaxSkillLevel(String skillId) {
        return plugin.getConfigManager().getMaxSkillLevel(skillId);
    }
    public int getUpgradeCost(String skillId, int nextLevel) {
        return plugin.getConfigManager().getSkillCost(skillId, nextLevel);
    }
}