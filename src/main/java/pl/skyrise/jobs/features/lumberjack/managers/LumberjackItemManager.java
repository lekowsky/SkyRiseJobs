package pl.skyrise.jobs.features.lumberjack.managers;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import pl.skyrise.jobs.core.util.ColorUtil;
import pl.skyrise.jobs.features.lumberjack.LumberjackFeature;

import java.util.ArrayList;
import java.util.List;

/** Tworzenie i rozpoznawanie siekier drwala (poziom 1-5). */
public final class LumberjackItemManager {

    private final LumberjackFeature feature;

    public LumberjackItemManager(LumberjackFeature feature) { this.feature = feature; }

    public ItemStack createAxe(int level) {
        LumberjackConfig config = feature.configManager();
        ItemStack item = new ItemStack(config.toolMaterial(level));
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;

        meta.setDisplayName(ColorUtil.color(config.toolName(level)));
        int modelData = config.toolModelData(level);
        if (modelData > 0) meta.setCustomModelData(modelData);

        // Bonus kopania dajemy atrybutem, a nie enchantem: enchant sprawiałby, że siekiera się świeci.
        double miningBonus = config.toolMiningBonus(level);
        if (miningBonus > 0.0D) {
            meta.addAttributeModifier(org.bukkit.attribute.Attribute.MINING_EFFICIENCY,
                    new org.bukkit.attribute.AttributeModifier(
                            new org.bukkit.NamespacedKey(feature.plugin(), "lumberjack-axe-" + level),
                            miningBonus, org.bukkit.attribute.AttributeModifier.Operation.ADD_NUMBER));
            meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ATTRIBUTES); // opis narzędzia mamy w lore
        }

        List<String> lore = new ArrayList<>();
        lore.add(ColorUtil.color("&7Wymagany poziom pracy: &f" + level));
        lore.add(ColorUtil.color("&7Postęp na uderzenie: &e" + String.format("%.1f", config.toolProgress(level))));
        lore.add(ColorUtil.color("&7Zarobek za uderzenie: &6$" + String.format("%.2f", config.toolPayout(level))));
        meta.setLore(lore);

        item.setItemMeta(meta);
        return item;
    }

    /** Zwraca poziom narzędzia albo 0, gdy to nie jest siekiera drwala. */
    public int axeLevel(ItemStack item) {
        if (item == null || item.getType() == Material.AIR) return 0;
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasDisplayName()) return 0;

        String display = meta.getDisplayName();
        for (int level : feature.configManager().toolLevels()) {
            if (!feature.configManager().hasTool(level)) continue;
            if (item.getType() != feature.configManager().toolMaterial(level)) continue;
            if (display.equals(ColorUtil.color(feature.configManager().toolName(level)))) return level;
        }
        return 0;
    }

    /** Siekiera, której gracz może używać (najlepsza na jego poziom), albo 0 gdy brak. */
    public int allowedAxeLevel(Player player) {
        return feature.configManager().highestToolLevel(player);
    }
}
