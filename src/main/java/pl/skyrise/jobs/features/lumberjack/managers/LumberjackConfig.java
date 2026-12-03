package pl.skyrise.jobs.features.lumberjack.managers;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import pl.skyrise.jobs.core.util.LocationSerializer;
import pl.skyrise.jobs.features.lumberjack.LumberjackFeature;
import pl.skyrise.jobs.features.lumberjack.model.Station;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class LumberjackConfig {

    private final LumberjackFeature feature;

    public LumberjackConfig(LumberjackFeature feature) { this.feature = feature; }

    // ---------------- NPC ----------------

    public Location npcLocation() { return LocationSerializer.deserialize(feature.config().getString("npc.location", "")); }
    public void setNpcLocation(Location location) { feature.config().set("npc.location", LocationSerializer.serialize(location)); feature.saveConfig(); }
    public String npcSkin() { return feature.config().getString("npc.skin", "Steve"); }

    // ---------------- STANOWISKA ----------------

    public Map<String, Station> stations() {
        Map<String, Station> stations = new LinkedHashMap<>();
        ConfigurationSection section = feature.config().getConfigurationSection("stations");
        if (section == null) return stations;

        for (String id : section.getKeys(false)) {
            String base = "stations." + id;
            Location pos1 = LocationSerializer.deserialize(feature.config().getString(base + ".pos1", ""));
            Location pos2 = LocationSerializer.deserialize(feature.config().getString(base + ".pos2", ""));
            if (pos1 == null || pos1.getWorld() == null) continue;

            List<Station.Slot> slots = new ArrayList<>();
            for (String raw : feature.config().getStringList(base + ".blocks")) {
                Station.Slot slot = Station.Slot.deserialize(raw);
                if (slot != null) slots.add(slot);
            }
            if (slots.isEmpty()) continue;

            stations.put(id, new Station(id, pos1.getWorld().getName(), pos1, pos2,
                    Math.max(1, feature.config().getInt(base + ".cooldown-seconds", 120)), slots));
        }
        return stations;
    }

    /** Tworzy stanowisko z aktualnie zaznaczonego regionu (zbiera tylko bloki drewna). */
    public Station createStation(String id, Location pos1, Location pos2, int cooldownSeconds, List<String> blockData) {
        String base = "stations." + id;
        feature.config().set(base + ".pos1", LocationSerializer.serializeBlock(pos1));
        feature.config().set(base + ".pos2", LocationSerializer.serializeBlock(pos2));
        feature.config().set(base + ".cooldown-seconds", cooldownSeconds);
        feature.config().set(base + ".blocks", blockData);
        feature.saveConfig();

        List<Station.Slot> slots = new ArrayList<>();
        for (String raw : blockData) {
            Station.Slot slot = Station.Slot.deserialize(raw);
            if (slot != null) slots.add(slot);
        }
        return new Station(id, pos1.getWorld() == null ? "world" : pos1.getWorld().getName(), pos1, pos2, cooldownSeconds, slots);
    }

    public boolean removeStation(String id) {
        if (!feature.config().contains("stations." + id)) return false;
        feature.config().set("stations." + id, null);
        feature.saveConfig();
        return true;
    }

    /** Zbiera wszystkie bloki drewna w regionie (do zapisania jako stanowisko). */
    public List<Station.Slot> collectWoodSlots(Location pos1, Location pos2) {
        List<Station.Slot> slots = new ArrayList<>();
        if (pos1 == null || pos2 == null || pos1.getWorld() == null) return slots;

        World world = pos1.getWorld();
        int minX = Math.min(pos1.getBlockX(), pos2.getBlockX()), maxX = Math.max(pos1.getBlockX(), pos2.getBlockX());
        int minY = Math.min(pos1.getBlockY(), pos2.getBlockY()), maxY = Math.max(pos1.getBlockY(), pos2.getBlockY());
        int minZ = Math.min(pos1.getBlockZ(), pos2.getBlockZ()), maxZ = Math.max(pos1.getBlockZ(), pos2.getBlockZ());

        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    org.bukkit.block.Block block = world.getBlockAt(x, y, z);
                    Material material = block.getType();
                    if (!isWood(material)) continue;

                    String axis = "Y";
                    if (block.getBlockData() instanceof org.bukkit.block.data.Orientable orientable) axis = orientable.getAxis().name();
                    slots.add(new Station.Slot(x, y, z, material, axis));
                }
            }
        }
        return slots;
    }

    /** Drewno = kłoda lub pień (etykieta _LOG / _WOOD) oraz ich okorowane wersje i deski. */
    public static boolean isWood(Material material) {
        String name = material.name();
        return name.endsWith("_LOG") || name.endsWith("_WOOD") || name.endsWith("_PLANKS") || name.startsWith("STRIPPED_");
    }

    // ---------------- NARZĘDZIA ----------------

    /** Poziomy narzędzi z configu (klucz = poziom pracy). */
    public List<Integer> toolLevels() {
        ConfigurationSection section = feature.config().getConfigurationSection("tools");
        if (section == null) return List.of();
        List<Integer> levels = new ArrayList<>();
        for (String key : section.getKeys(false)) {
            try { levels.add(Integer.parseInt(key)); } catch (NumberFormatException ignored) {}
        }
        levels.sort(null);
        return levels;
    }

    public boolean hasTool(int level) { return feature.config().contains("tools." + level); }
    public String toolName(int level) { return feature.config().getString("tools." + level + ".name", "Siekiera"); }
    public Material toolMaterial(int level) {
        Material material = Material.matchMaterial(feature.config().getString("tools." + level + ".material", "WOODEN_AXE"));
        return material == null ? Material.WOODEN_AXE : material;
    }
    public int toolModelData(int level) { return feature.config().getInt("tools." + level + ".custom-model-data", 0); }
    public double toolPrice(int level) { return Math.max(0.0D, feature.config().getDouble("tools." + level + ".price", 0.0D)); }

    /** Postęp (praca) dodawany jednym uderzeniem - wyższy poziom = szybciej. */
    public double toolProgress(int level) { return Math.max(0.1D, feature.config().getDouble("tools." + level + ".progress-per-hit", 1.0D)); }

    /**
     * Dodatkowa wydajność kopania (atrybut, NIE enchant - dzięki temu siekiera się nie świeci).
     * 0 = bez zmian. Ustawiamy to tylko dla poziomu 1, żeby podstawowa siekiera rąbała trochę szybciej.
     */
    public double toolMiningBonus(int level) { return Math.max(0.0D, feature.config().getDouble("tools." + level + ".mining-bonus", 0.0D)); }

    /** Zarobek za jedno uderzenie. */
    public double toolPayout(int level) { return Math.max(0.0D, feature.config().getDouble("tools." + level + ".payout", 1.0D)); }

    /** Czy narzędzie wymaga trzymania w ręce (lewa/druga ręka nie liczy się). */
    public boolean requireAxeInHand() { return feature.config().getBoolean("settings.require-axe", true); }

    /** Czy siekiery drwala działają tylko podczas pracy drwala (poza nią nie da się nimi rąbać). */
    public boolean axeOnlyInJob() { return feature.config().getBoolean("settings.axe-only-in-job", true); }

    /** Czy podczas pracy można rąbać tylko drewno na stanowiskach (false = można też inne drzewa). */
    public boolean axeOnlyOnStations() { return feature.config().getBoolean("settings.axe-only-on-stations", true); }

    /** Odstęp między powtarzanymi komunikatami (ms) - żeby szybkie klikanie nie spamowało czatu. */
    public long messageCooldownMillis() {
        return Math.max(0L, (long) (feature.config().getDouble("settings.message-cooldown-seconds", 3.0D) * 1000.0D));
    }

    // ---------------- USTAWIENIA ----------------

    /**
     * Blok, w jaki zamienia się ostatni etap (deski) - domyślnie bedrock, czyli niezniszczalny marker.
     * Po cooldownie zamienia się z powrotem w drewno (materiał bazowy stanowiska).
     */
    public Material restingBlock() {
        Material material = Material.matchMaterial(feature.config().getString("settings.resting-block", "BEDROCK"));
        return material == null ? Material.BEDROCK : material;
    }

    /** Ile "pracy" potrzeba, żeby blok przeszedł do kolejnego etapu. */
    public double workPerStage() { return Math.max(1.0D, feature.config().getDouble("settings.work-per-stage", 10.0D)); }
    // ---------------- UMIEJĘTNOŚCI ----------------

    public boolean hasSkill(String skillId) { return skillId != null && feature.config().contains("skills." + skillId.toLowerCase()); }
    public String skillName(String skillId) { return feature.config().getString("skills." + skillId.toLowerCase() + ".name", skillId); }
    public String skillDescription(String skillId) { return feature.config().getString("skills." + skillId.toLowerCase() + ".description", ""); }
    public int skillMaxLevel(String skillId) { return Math.max(1, feature.config().getInt("skills." + skillId.toLowerCase() + ".max-level", 1)); }
    public int skillRequiredPlayerLevel(String skillId) { return feature.config().getInt("skills." + skillId.toLowerCase() + ".required-player-level", 0); }
    public int skillCost(String skillId, int nextLevel) { return feature.config().getInt("skills." + skillId.toLowerCase() + ".cost-per-level." + nextLevel, 1); }
    public double skillValue(String skillId, String key, double fallback) { return feature.config().getDouble("skills." + skillId.toLowerCase() + "." + key, fallback); }

    /** Identyfikatory ulepszeń z configu. */
    public java.util.List<String> skillIds() {
        ConfigurationSection section = feature.config().getConfigurationSection("skills");
        return section == null ? java.util.List.of() : new java.util.ArrayList<>(section.getKeys(false));
    }

    /** Wartość efektu: poziom × wartość z configu (0, gdy gracz nie ma poziomu). */
    public double skillEffect(Player player, String skillId, String key, double perLevelDefault) {
        int level = feature.data().skillLevel(player, skillId);
        if (level <= 0) return 0.0D;
        return level * skillValue(skillId, key, perLevelDefault);
    }

    public int maxLevel() { return feature.config().getInt("settings.max-level", 5); }
    public int xpForLevel(int level) { return feature.config().getInt("settings.xp-per-level." + level, 5 + level * 3); }
    public int xpPerStage() { return Math.max(0, feature.config().getInt("settings.xp-per-stage", 1)); }

    /**
     * Najwyższy poziom narzędzia, na jaki pozwala poziom pracy gracza.
     * Gdy poziom pracy jest niższy niż najniższe narzędzie (np. poziom 0) - zwracamy najniższe,
     * żeby gracz mógł w ogóle kupić podstawową siekierę i zacząć pracę.
     */
    public int highestToolLevel(Player player) {
        int jobLevel = feature.data().level(player);
        int best = 0;
        Integer lowest = null;
        for (int level : toolLevels()) {
            if (!hasTool(level)) continue;
            if (lowest == null) lowest = level;
            if (level <= jobLevel) best = level;
        }
        return best > 0 ? best : (lowest == null ? 0 : lowest);
    }

    /** Czy gracz może używać narzędzia z danego poziomu (poziom pracy wystarczający). */
    public boolean canUseTool(Player player, int level) {
        return hasTool(level) && (feature.data().level(player) >= level || level == highestToolLevel(player));
    }
}
