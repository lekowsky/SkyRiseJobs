package pl.skyrise.jobs.features.archeology.model;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import pl.skyrise.jobs.core.util.ColorUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * Wpis z sekcji loot configu. Na jego podstawie powstaje fizyczny przedmiot
 * chowany w podejrzanym bloku (vanilla mechanika pędzla).
 */
public record LootEntry(String id, String name, Material material, int customModelData,
                        int amount, double chance, double payout, int xp, List<String> lore) {

    public ItemStack createItem() {
        ItemStack item = new ItemStack(material, Math.max(1, amount));
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;

        if (name != null && !name.isBlank()) meta.setDisplayName(ColorUtil.color(name));
        if (customModelData > 0) meta.setCustomModelData(customModelData);
        if (lore != null && !lore.isEmpty()) {
            List<String> colored = new ArrayList<>();
            for (String line : lore) colored.add(ColorUtil.color(line));
            meta.setLore(colored);
        }
        item.setItemMeta(meta);
        return item;
    }
}
