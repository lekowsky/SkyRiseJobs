package pl.skyrise.jobs.features.windowcleaning.managers;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import pl.skyrise.jobs.features.windowcleaning.WindowCleaningFeature;
import pl.skyrise.jobs.features.windowcleaning.session.JobSession;
import pl.skyrise.jobs.features.windowcleaning.utils.ItemBuilder;

import java.util.*;

public class JobManager {

    private final WindowCleaningFeature plugin;
    private final Map<UUID, JobSession> activeSessions = new HashMap<>();

    public JobManager(WindowCleaningFeature plugin) {
        this.plugin = plugin;
    }

    public void startJob(Player player) {
        if (activeSessions.containsKey(player.getUniqueId())) {
            plugin.sendMessage(player, "§cMasz już aktywną pracę!");
            return;
        }
        if (!plugin.getPlugin().activeJobs().tryStart(player, plugin.id(), plugin.displayName())) return;
        // Sprawdzenie miejsca w ekwipunku
        int freeSlots = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item == null || item.getType() == Material.AIR) freeSlots++;
        }
        if (freeSlots < 2) {
            plugin.getPlugin().activeJobs().finish(player, plugin.id());
            plugin.sendMessage(player, "§cNie masz wystarczająco wolnego miejsca w ekwipunku! Potrzebujesz 2 slotów.");
            return;
        }

        int level = plugin.getDataManager().getPlayerLevel(player);
        double earningsMultiplier = 1.0 + (level * plugin.getConfigManager().getEarningsPerLevel());

        List<Location> allWindows = plugin.getParticleManager().generateWindowsInRegion(player.getWorld());
        int totalRequired = plugin.getConfigManager().getTotalWindowsToClean();
        if (allWindows.size() < totalRequired) {
            plugin.getPlugin().activeJobs().finish(player, plugin.id());
            plugin.sendMessage(player, "§cW regionie jest za mało szyb! Skontaktuj się z administratorem.");
            return;
        }
        Collections.shuffle(allWindows);
        List<Location> selectedWindows = allWindows.subList(0, totalRequired);

        JobSession session = new JobSession(player.getUniqueId(), level, earningsMultiplier, selectedWindows, totalRequired);
        activeSessions.put(player.getUniqueId(), session);
        giveJobItems(player);
        plugin.getParticleManager().startParticles(player);
        plugin.sendMessage(player, "§aRozpocząłeś pracę! Udaj się do §bOperatora windy §a(▲§b), aby wjechać na platformę.");
    }

    public void completeJob(Player player) {
        JobSession session = activeSessions.remove(player.getUniqueId());
        if (session == null) {
            plugin.sendMessage(player, "§cNie masz aktywnej pracy.");
            return;
        }
        double baseEarnings = plugin.getConfigManager().getBaseEarnings();
        double total = baseEarnings * session.getEarningsMultiplier();

        int completionLevel = plugin.getSkillManager().getSkillLevel(player, "bonus_za_komplet");
        if (completionLevel > 0 && session.getPerfectWindows() == session.getTotalRequired()) {
            double mult = 1.0 + completionLevel * plugin.getConfigManager().getCompletionBonusMultiplierPerLevel();
            total *= mult;
            plugin.sendMessage(player, "§d★ Bonus za perfekcyjny komplet! ×" + String.format("%.1f", mult) + " ★");
        }
        int perfectLevel = plugin.getSkillManager().getSkillLevel(player, "czysta_robota");
        if (perfectLevel > 0 && session.getPerfectWindows() > 0) {
            int bonus = session.getPerfectWindows() * perfectLevel * plugin.getConfigManager().getPerfectBonusPerLevel();
            total += bonus;
            plugin.sendMessage(player, "§e★ Czysta robota: +" + bonus + " $ za " + session.getPerfectWindows() + " perfekcyjnych okien ★");
        }

        plugin.getEconomy().depositPlayer(player, total);
        int xpGained = plugin.getConfigManager().getBaseXP();
        plugin.getLevelManager().addXP(player, xpGained);
        plugin.getDataManager().addCompletedJob(player, total);

        double chance = plugin.getConfigManager().getSkillPointDropChance();
        if (Math.random() < chance) {
            int points = plugin.getDataManager().getSkillPoints(player);
            plugin.getDataManager().setSkillPoints(player, points + 1);
            plugin.sendMessage(player, "§b★ Zdobyłeś punkt umiejętności! ★");
        }
        removeJobItems(player);
        plugin.getParticleManager().stopParticles(player);
        plugin.getPlugin().activeJobs().finish(player, plugin.id());
        plugin.sendMessage(player, "§aPraca zakończona! Zarobiłeś: §e" + String.format("%.2f", total) + " $");
    }

    public void forceEndJob(Player player) {
        JobSession session = activeSessions.remove(player.getUniqueId());
        if (session != null) {
            removeJobItems(player);
            plugin.getParticleManager().stopParticles(player);
            plugin.sendMessage(player, "§cTwoja praca została anulowana.");
        }
        plugin.getPlugin().activeJobs().finish(player, plugin.id());
    }

    public void resetAllProgress(Player player) {
        forceEndJob(player);
        plugin.getDataManager().resetPlayer(player);
        plugin.sendMessage(player, "§cTwoje postępy w pracy mycia okien zostały całkowicie zresetowane.");
    }

    private void giveJobItems(Player player) {
        ItemStack brush = new ItemBuilder(Material.STICK)
                .setName(plugin.getConfigManager().getBrushName())
                .setCustomModelData(plugin.getConfigManager().getBrushModelData())
                .addLore("§7Narzędzie do mycia okien")
                .setUnbreakable(true)
                .build();
        ItemStack bucket = new ItemBuilder(Material.WATER_BUCKET)
                .setName(plugin.getConfigManager().getBucketName())
                .setCustomModelData(plugin.getConfigManager().getBucketModelData())
                .addLore("§7Płyn do mycia")
                .setUnbreakable(true)
                .build();
        player.getInventory().addItem(brush, bucket);
    }

    private void removeJobItems(Player player) {
        player.getInventory().remove(Material.STICK);
        player.getInventory().remove(Material.WATER_BUCKET);
    }

    public JobSession getSession(Player player) {
        return activeSessions.get(player.getUniqueId());
    }
    public boolean hasActiveSession(Player player) {
        return activeSessions.containsKey(player.getUniqueId());
    }
}