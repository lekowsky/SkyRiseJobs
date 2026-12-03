package pl.skyrise.jobs.features.gardener.managers;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import pl.skyrise.jobs.core.util.ItemBuilder;
import pl.skyrise.jobs.features.gardener.GardenerFeature;

import java.util.Map;

public final class GardenerItemManager {
    private final GardenerFeature feature;
    private final Map<String, Integer> models = Map.of("watering-can",1001,"fertilizer",1002,"portable-lamp",1003,"sprayer",1004);
    public GardenerItemManager(GardenerFeature feature) { this.feature = feature; }
    public ItemStack createTool(String id) {
        String path = "items." + id;
        Material mat = Material.valueOf(feature.config().getString(path + ".material", "STICK"));
        return new ItemBuilder(mat).name(feature.config().getString(path + ".name", id)).modelData(feature.config().getInt(path + ".model-data", models.getOrDefault(id, 0))).lore("&7Narzędzie pracy ogrodnika").build();
    }
    public boolean isTool(ItemStack item) { return toolId(item) != null; }
    public String toolId(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        ItemMeta meta = item.getItemMeta();
        if (!meta.hasCustomModelData()) return null;
        for (var e : models.entrySet()) if (meta.getCustomModelData() == feature.config().getInt("items."+e.getKey()+".model-data", e.getValue())) return e.getKey();
        return null;
    }
}
