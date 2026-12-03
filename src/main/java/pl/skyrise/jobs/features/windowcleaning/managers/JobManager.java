package pl.skyrise.jobs.features.windowcleaning.managers;

import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import pl.skyrise.jobs.core.bossbar.BossBarUtil;
import pl.skyrise.jobs.core.bossbar.JobBossBarProvider;
import pl.skyrise.jobs.features.windowcleaning.WindowCleaningFeature;
import pl.skyrise.jobs.features.windowcleaning.session.JobSession;
import pl.skyrise.jobs.features.windowcleaning.utils.ItemBuilder;

import java.time.Duration;
import java.util.*;

public class JobManager {

    private final WindowCleaningFeature plugin;
    private final Map<UUID, JobSession> activeSessions = new HashMap<>();

    public JobManager(WindowCleaningFeature plugin) {
        this.plugin = plugin;
    }

    public void startJob(Player player) {
        if (activeSessions.containsKey(player.getUniqueId())) {
            plugin.texts().send(player, "already-active", "job", plugin.displayName());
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
            plugin.texts().send(player, "no-space", "slots", "2");
            return;
        }

        int level = plugin.getDataManager().getPlayerLevel(player);
        double earningsMultiplier = 1.0 + (level * plugin.getConfigManager().getEarningsPerLevel());

        List<Location> allWindows = plugin.getParticleManager().generateWindowsInRegion(player.getWorld());
        int totalRequired = plugin.getConfigManager().getTotalWindowsToClean();
        if (allWindows.size() < totalRequired) {
            plugin.getPlugin().activeJobs().finish(player, plugin.id());
            plugin.texts().send(player, "no-windows");
            return;
        }
        Collections.shuffle(allWindows);
        List<Location> selectedWindows = allWindows.subList(0, totalRequired);

        JobSession session = new JobSession(player.getUniqueId(), level, earningsMultiplier, selectedWindows, totalRequired);
        activeSessions.put(player.getUniqueId(), session);
        giveJobItems(player);
        plugin.getParticleManager().startParticles(player);
        startBossBar(player);
        plugin.texts().send(player, "started", "job", plugin.displayName());
    }

    public void completeJob(Player player) {
        JobSession session = activeSessions.remove(player.getUniqueId());
        if (session == null) {
            plugin.texts().send(player, "no-active");
            return;
        }
        double baseEarnings = plugin.getConfigManager().getBaseEarnings();
        double total = baseEarnings * session.getEarningsMultiplier();

        int completionLevel = plugin.getSkillManager().getSkillLevel(player, "bonus_za_komplet");
        if (completionLevel > 0 && session.getPerfectWindows() == session.getTotalRequired()) {
            double mult = 1.0 + completionLevel * plugin.getConfigManager().getCompletionBonusMultiplierPerLevel();
            total *= mult;
            plugin.texts().send(player, "bonus-perfect", "multiplier", String.format("%.1f", mult));
        }
        int perfectLevel = plugin.getSkillManager().getSkillLevel(player, "czysta_robota");
        if (perfectLevel > 0 && session.getPerfectWindows() > 0) {
            int bonus = session.getPerfectWindows() * perfectLevel * plugin.getConfigManager().getPerfectBonusPerLevel();
            total += bonus;
            plugin.texts().send(player, "bonus-clean", "bonus", String.valueOf(bonus), "windows", String.valueOf(session.getPerfectWindows()));
        }

        plugin.getEconomy().depositPlayer(player, total);
        int xpGained = plugin.getConfigManager().getBaseXP();
        plugin.getLevelManager().addXP(player, xpGained);
        plugin.getDataManager().addCompletedJob(player, total);

        double chance = plugin.getConfigManager().getSkillPointDropChance();
        if (Math.random() < chance) {
            int points = plugin.getDataManager().getSkillPoints(player);
            plugin.getDataManager().setSkillPoints(player, points + 1);
            plugin.texts().send(player, "skill-point");
        }
        removeJobItems(player);
        plugin.getParticleManager().stopParticles(player);
        plugin.getPlugin().activeJobs().finish(player, plugin.id());
        plugin.texts().send(player, "finished", "pay", String.format("%.2f", total));
    }

    public void forceEndJob(Player player) {
        JobSession session = activeSessions.remove(player.getUniqueId());
        if (session != null) {
            removeJobItems(player);
            plugin.getParticleManager().stopParticles(player);
            plugin.texts().send(player, "cancelled", "job", plugin.displayName());
        }
        plugin.getPlugin().activeJobs().finish(player, plugin.id());
    }

    public void resetAllProgress(Player player) {
        forceEndJob(player);
        plugin.getDataManager().resetPlayer(player);
        plugin.texts().send(player, "reset", "job", plugin.displayName());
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

    private void startBossBar(Player player) {
        plugin.getPlugin().bossBars().show(player, plugin.id(), new JobBossBarProvider() {
            @Override
            public net.kyori.adventure.text.Component title(Player p, Duration elapsed) {
                JobSession session = getSession(p);
                int cleaned = session == null ? 0 : session.getCleanedCount();
                int total = session == null ? plugin.getConfigManager().getTotalWindowsToClean() : session.getTotalRequired();
                int left = Math.max(0, total - cleaned);
                return BossBarUtil.text("§9§lMycie Okien §7| §fCzas: §b" + BossBarUtil.time(elapsed) + " §7| §fDo umycia: §e" + left + "§7/§e" + total);
            }

            @Override
            public float progress(Player p, Duration elapsed) {
                JobSession session = getSession(p);
                if (session == null || session.getTotalRequired() <= 0) return 0.0F;
                return (float) session.getCleanedCount() / (float) session.getTotalRequired();
            }

            @Override
            public BossBar.Color color() {
                return BossBar.Color.BLUE;
            }
        });
    }

    public JobSession getSession(Player player) {
        return activeSessions.get(player.getUniqueId());
    }
    public boolean hasActiveSession(Player player) {
        return activeSessions.containsKey(player.getUniqueId());
    }
}