package pl.skyrise.jobs.features.archeology.managers;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import pl.skyrise.jobs.core.util.ColorUtil;
import pl.skyrise.jobs.features.archeology.ArcheologyFeature;

import java.util.ArrayList;
import java.util.List;

public final class ArcheologyItemManager {

    private final ArcheologyFeature feature;

    public ArcheologyItemManager(ArcheologyFeature feature) { this.feature = feature; }

    public ItemStack createBrush() {
        ItemStack item = new ItemStack(feature.configManager().brushMaterial());
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;

        meta.setDisplayName(ColorUtil.color(feature.configManager().brushName()));
        int modelData = feature.configManager().brushModelData();
        if (modelData > 0) meta.setCustomModelData(modelData);

        List<String> lore = new ArrayList<>();
        for (String line : feature.configManager().brushLore()) lore.add(ColorUtil.color(line));
        if (!lore.isEmpty()) meta.setLore(lore);

        item.setItemMeta(meta);
        return item;
    }

    public boolean isBrush(ItemStack item) {
        if (item == null || item.getType() != feature.configManager().brushMaterial()) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;
        if (!meta.hasDisplayName()) return false;
        return ColorUtil.color(feature.configManager().brushName()).equals(meta.getDisplayName());
    }

    public void removeBrush(Player player) {
        for (int i = 0; i < player.getInventory().getSize(); i++) {
            if (isBrush(player.getInventory().getItem(i))) player.getInventory().setItem(i, null);
        }
    }
}
