package pl.skyrise.jobs.features.archeology.managers;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import pl.skyrise.jobs.core.util.LocationSerializer;
import pl.skyrise.jobs.features.archeology.ArcheologyFeature;
import pl.skyrise.jobs.features.archeology.model.LootEntry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ArcheologyConfig {

    private final ArcheologyFeature feature;
    /** Materiały, o których już ostrzegaliśmy - żeby nie spamować przy każdym losowaniu łupu. */
    private final java.util.Set<String> warnedMaterials = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public ArcheologyConfig(ArcheologyFeature feature) { this.feature = feature; }

    // ---------------- NPC ----------------

    public Location npcLocation() { return LocationSerializer.deserialize(feature.config().getString("npc.location", "")); }
    public void setNpcLocation(Location location) { feature.config().set("npc.location", LocationSerializer.serialize(location)); feature.saveConfig(); }
    public String npcSkin() { return feature.config().getString("npc.skin", "Steve"); }

    // ---------------- REGION ----------------

    public Location pos1() { return LocationSerializer.deserialize(feature.config().getString("region.pos1", "")); }
    public Location pos2() { return LocationSerializer.deserialize(feature.config().getString("region.pos2", "")); }
    public void setPos1(Location location) { feature.config().set("region.pos1", LocationSerializer.serializeBlock(location)); feature.saveConfig(); }
    public void setPos2(Location location) { feature.config().set("region.pos2", LocationSerializer.serializeBlock(location)); feature.saveConfig(); }

    public boolean regionSet() {
        Location a = pos1(), b = pos2();
        return a != null && b != null && a.getWorld() != null && a.getWorld().equals(b.getWorld());
    }

    public boolean inRegion(Location location) {
        if (!regionSet() || location == null || location.getWorld() == null || !location.getWorld().equals(pos1().getWorld())) return false;
        Location a = pos1(), b = pos2();
        int minX = Math.min(a.getBlockX(), b.getBlockX()), maxX = Math.max(a.getBlockX(), b.getBlockX());
        int minY = Math.min(a.getBlockY(), b.getBlockY()), maxY = Math.max(a.getBlockY(), b.getBlockY());
        int minZ = Math.min(a.getBlockZ(), b.getBlockZ()), maxZ = Math.max(a.getBlockZ(), b.getBlockZ());
        return location.getBlockX() >= minX && location.getBlockX() <= maxX
                && location.getBlockY() >= minY && location.getBlockY() <= maxY
                && location.getBlockZ() >= minZ && location.getBlockZ() <= maxZ;
    }

    // ---------------- PĘDZEL ----------------

    public Material brushMaterial() {
        try { return Material.valueOf(feature.config().getString("brush.material", "BRUSH").toUpperCase()); }
        catch (IllegalArgumentException exception) { return Material.BRUSH; }
    }

    public int brushModelData() { return feature.config().getInt("brush.custom-model-data", 0); }
    public String brushName() { return feature.config().getString("brush.name", "&ePędzel archeologa"); }
    public List<String> brushLore() { return new ArrayList<>(feature.config().getStringList("brush.lore")); }

    // ---------------- BLOKI ----------------

    public boolean allowSuspiciousSand() { return feature.config().getBoolean("blocks.suspicious-sand", true); }
    public boolean allowSuspiciousGravel() { return feature.config().getBoolean("blocks.suspicious-gravel", true); }
    /** Tylko gracz, który wykopał blok, może podnieść wyrzucone znalezisko. */
    public boolean claimFinds() { return feature.config().getBoolean("blocks.claim-finds", true); }

    public int respawnSeconds() { return Math.max(1, feature.config().getInt("blocks.respawn-seconds", 30)); }

    public boolean isExcavatable(Material material) {
        if (material == Material.SUSPICIOUS_SAND) return allowSuspiciousSand();
        if (material == Material.SUSPICIOUS_GRAVEL) return allowSuspiciousGravel();
        return false;
    }

    // ---------------- USTAWIENIA ----------------

    /**
     * O ile bloków poza obrys stanowiska można odejść, zanim pędzel zniknie.
     * 0 = znika od razu po wyjściu ze stanowiska, wartość ujemna = funkcja wyłączona.
     */
    public int workRadius() { return feature.config().getInt("blocks.work-radius", 5); }

    public double brushPrice() { return Math.max(0.0D, feature.config().getDouble("settings.brush-price", 40.0D)); }

    // ---------------- UMIEJĘTNOŚCI ----------------

    public boolean hasSkill(String skillId) { return skillId != null && feature.config().contains("skills." + skillId.toLowerCase()); }
    public String skillName(String skillId) { return feature.config().getString("skills." + skillId.toLowerCase() + ".name", skillId); }
    public String skillDescription(String skillId) { return feature.config().getString("skills." + skillId.toLowerCase() + ".description", ""); }
    public int skillMaxLevel(String skillId) { return Math.max(1, feature.config().getInt("skills." + skillId.toLowerCase() + ".max-level", 1)); }
    public int skillRequiredPlayerLevel(String skillId) { return feature.config().getInt("skills." + skillId.toLowerCase() + ".required-player-level", 0); }
    public int skillCost(String skillId, int nextLevel) { return feature.config().getInt("skills." + skillId.toLowerCase() + ".cost-per-level." + nextLevel, 1); }
    public double skillValue(String skillId, String key, double fallback) { return feature.config().getDouble("skills." + skillId.toLowerCase() + "." + key, fallback); }

    public int maxLevel() { return feature.config().getInt("settings.max-level", 5); }
    public int xpForLevel(int level) { return feature.config().getInt("settings.xp-per-level." + level, 5 + level * 3); }
    public int xpPerFind() { return Math.max(0, feature.config().getInt("settings.xp-per-find", 1)); }

    // ---------------- LOOT ----------------

    /** Wszystkie wpisy z sekcji loot (klucz = id). */
    public Map<String, LootEntry> loot() {
        Map<String, LootEntry> loot = new LinkedHashMap<>();
        ConfigurationSection section = feature.config().getConfigurationSection("loot");
        if (section == null) return loot;

        for (String id : section.getKeys(false)) {
            String base = "loot." + id;
            String materialName = feature.config().getString(base + ".material", "");
            Material material = Material.matchMaterial(materialName == null ? "" : materialName);
            if (material == null) {
                if (warnedMaterials.add(id + ":" + materialName)) {
                    feature.plugin().getLogger().warning("[archeology] Nieznany materiał w loot." + id + ": " + materialName
                            + " (wpis pomijany). Popraw nazwę w config/archeology/config.yml.");
                }
                continue;
            }
            loot.put(id, new LootEntry(
                    id,
                    feature.config().getString(base + ".name", ""),
                    material,
                    feature.config().getInt(base + ".custom-model-data", 0),
                    feature.config().getInt(base + ".amount", 1),
                    feature.config().getDouble(base + ".chance", 10.0D),
                    feature.config().getDouble(base + ".payout", 1.0D),
                    feature.config().getInt(base + ".xp", 1),
                    feature.config().getStringList(base + ".lore")));
        }
        return loot;
    }

    /** Losuje wpis zgodnie z szansami. Zwraca null, gdy nic nie wypadło (suma szans < 100). */
    public LootEntry rollLoot() {
        Map<String, LootEntry> loot = loot();
        if (loot.isEmpty()) return null;

        double total = 0.0D;
        for (LootEntry entry : loot.values()) total += Math.max(0.0D, entry.chance());
        if (total <= 0.0D) return null;

        double roll = Math.random() * total;
        double current = 0.0D;
        for (LootEntry entry : loot.values()) {
            current += Math.max(0.0D, entry.chance());
            if (roll <= current) return entry;
        }
        return null;
    }
}
