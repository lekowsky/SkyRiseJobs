package pl.skyrise.jobs.features.miner.managers;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import pl.skyrise.jobs.core.util.ColorUtil;
import pl.skyrise.jobs.features.miner.MinerFeature;

import java.util.ArrayList;
import java.util.List;

/** Tworzenie i rozpoznawanie wypożyczonych kilofów górnika. */
public final class MinerItemManager {

    private final MinerFeature feature;

    public MinerItemManager(MinerFeature feature) { this.feature = feature; }

    /**
     * Kilof jest wypożyczony od szefa: niezniszczalny, podpisany i (opcjonalnie) szybszy.
     * Bonus kopania dajemy atrybutem, a nie enchantem - dzięki temu kilof się nie świeci.
     */
    public ItemStack createPickaxe(String toolId) {
        MinerConfig config = feature.configManager();
        ItemStack item = new ItemStack(config.toolMaterial(toolId));
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;

        meta.setDisplayName(ColorUtil.color(config.toolName(toolId)));
        int modelData = config.toolModelData(toolId);
        if (modelData > 0) meta.setCustomModelData(modelData);
        meta.setUnbreakable(true);

        List<String> lore = new ArrayList<>();
        lore.add(ColorUtil.color("&7Kilof wypożyczony od szefa pracy"));
        lore.add(ColorUtil.color("&7Mnożnik zarobku: &6x" + String.format(java.util.Locale.US, "%.2f", config.toolPayoutMultiplier(toolId))));
        lore.add(ColorUtil.color("&7Kaucja: &e$" + money(config.toolDeposit(toolId))));
        lore.add(ColorUtil.color("&7Kara za zgubienie: &c$" + money(config.toolPenalty(toolId))));
        meta.setLore(lore);

        double miningBonus = config.toolMiningBonus(toolId);
        if (miningBonus > 0.0D) {
            meta.addAttributeModifier(Attribute.MINING_EFFICIENCY, new AttributeModifier(
                    new NamespacedKey(feature.plugin(), "miner-pickaxe-" + toolId.toLowerCase()),
                    miningBonus, AttributeModifier.Operation.ADD_NUMBER));
        }
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE);
        item.setItemMeta(meta);
        return item;
    }

    /** Zwraca id kilofa (np. "srebrny") albo null, gdy to nie nasz kilof. */
    public String pickaxeId(ItemStack item) {
        if (item == null || item.getType() == Material.AIR) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasDisplayName()) return null;

        String display = meta.getDisplayName();
        MinerConfig config = feature.configManager();
        for (String id : config.toolIds()) {
            if (item.getType() != config.toolMaterial(id)) continue;
            if (display.equals(ColorUtil.color(config.toolName(id)))) return id.toLowerCase();
        }
        return null;
    }

    /** Zabiera wszystkie nasze kilofy z ekwipunku (np. przy karze albo końcu pracy). */
    public void removePickaxes(Player player) {
        for (int i = 0; i < player.getInventory().getSize(); i++) {
            ItemStack item = player.getInventory().getItem(i);
            if (pickaxeId(item) != null) player.getInventory().setItem(i, null);
        }
    }

    /** Czy gracz trzyma nasz kilof w głównej ręce. */
    public String heldPickaxe(Player player) {
        return pickaxeId(player.getInventory().getItemInMainHand());
    }

    private static String money(double amount) {
        return String.format(java.util.Locale.US, "%.2f", amount);
    }
}
