package pl.skyrise.jobs.features.miner.managers;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import pl.skyrise.jobs.core.util.LocationSerializer;
import pl.skyrise.jobs.features.miner.MinerFeature;
import pl.skyrise.jobs.features.miner.model.MineZone;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Ustawienia pracy górnika: kopalnia, strefy wydobycia, kilofy, ceny surowców. */
public final class MinerConfig {

    private final MinerFeature feature;

    public MinerConfig(MinerFeature feature) { this.feature = feature; }

    // ---------------- NPC / KOPALNIA ----------------

    /** Kolor pracy z configu (np. #40E0D0) - nagłówki, komendy, nick NPC. */
    public String color() {
        String color = feature.config().getString("color", "#40E0D0");
        if (color == null || color.isBlank()) return "#40E0D0";
        return color.trim();
    }

    /** Kolor pracy w formacie dla FancyNpcs (&#RRGGBB). */
    public String colorForNpc() {
        String color = color();
        return color.startsWith("#") ? "&" + color : "&" + "#" + color;
    }

    // ---------------- NPC (jeden NPC może obsługiwać wiele stref) ----------------

    /** Identyfikatory wszystkich NPC tej pracy. */
    public List<String> npcIds() {
        ConfigurationSection section = feature.config().getConfigurationSection("npcs");
        return section == null ? List.of() : new ArrayList<>(section.getKeys(false));
    }

    public boolean hasNpc(String id) { return id != null && feature.config().contains("npcs." + id.toLowerCase()); }

    public Location npcLocation(String id) {
        return LocationSerializer.deserialize(feature.config().getString("npcs." + id.toLowerCase() + ".location", ""));
    }

    public String npcSkin(String id) {
        return feature.config().getString("npcs." + id.toLowerCase() + ".skin", "Steve");
    }

    /** Zapisuje (albo nadpisuje) NPC o danym id. */
    public void setNpc(String id, Location location, String skin) {
        String base = "npcs." + id.toLowerCase();
        feature.config().set(base + ".location", LocationSerializer.serialize(location));
        feature.config().set(base + ".skin", skin == null || skin.isBlank() ? "Steve" : skin);
        if (!feature.config().contains("default-npc")) feature.config().set("default-npc", id.toLowerCase());
        feature.saveConfig();
    }

    public boolean removeNpc(String id) {
        if (!hasNpc(id)) return false;
        feature.config().set("npcs." + id.toLowerCase(), null);
        feature.saveConfig();
        return true;
    }

    /** Domyślny NPC (dla stref bez przypisanego). */
    public String defaultNpc() { return feature.config().getString("default-npc", "szef"); }

    /** NPC przypisany do strefy (albo domyślny). */
    public String npcFor(String zoneId) {
        String npc = zoneId == null ? "" : feature.config().getString("zones." + zoneId.toLowerCase() + ".npc", "");
        return npc == null || npc.isBlank() ? defaultNpc() : npc.toLowerCase();
    }

    /** Lokalizacje wszystkich NPC (do sprawdzania, czy gracz stoi przy szefie). */
    public List<Location> npcLocations() {
        List<Location> locations = new ArrayList<>();
        for (String id : npcIds()) {
            Location location = npcLocation(id);
            if (location != null && location.getWorld() != null) locations.add(location);
        }
        // Zgodność wstecz: stare configi miały jedną sekcję "npc.location".
        if (locations.isEmpty()) {
            Location legacy = LocationSerializer.deserialize(feature.config().getString("npc.location", ""));
            if (legacy != null && legacy.getWorld() != null) locations.add(legacy);
        }
        return locations;
    }

    /** Pierwszy NPC (kompatybilność wstecz ze starym "npc.location"). */
    public Location npcLocation() {
        List<Location> locations = npcLocations();
        if (!locations.isEmpty()) return locations.get(0);
        return LocationSerializer.deserialize(feature.config().getString("npc.location", ""));
    }

    public Location minePos1() { return LocationSerializer.deserialize(feature.config().getString("mine.pos1", "")); }
    public Location minePos2() { return LocationSerializer.deserialize(feature.config().getString("mine.pos2", "")); }
    public void setMinePos1(Location loc) { feature.config().set("mine.pos1", LocationSerializer.serializeBlock(loc)); feature.saveConfig(); }
    public void setMinePos2(Location loc) { feature.config().set("mine.pos2", LocationSerializer.serializeBlock(loc)); feature.saveConfig(); }

    /** Czy obrys kopalni jest ustawiony (bez niego nie ma kar za wyniesienie kilofa). */
    public boolean mineSet() {
        Location a = minePos1(), b = minePos2();
        return a != null && b != null && a.getWorld() != null && a.getWorld().equals(b.getWorld());
    }

    // ---------------- STREFY WYDOBYCIA ----------------

    public Map<String, MineZone> zones() {
        Map<String, MineZone> zones = new LinkedHashMap<>();
        ConfigurationSection section = feature.config().getConfigurationSection("zones");
        if (section == null) return zones;

        for (String id : section.getKeys(false)) {
            String base = "zones." + id;
            Location pos1 = LocationSerializer.deserialize(feature.config().getString(base + ".pos1", ""));
            Location pos2 = LocationSerializer.deserialize(feature.config().getString(base + ".pos2", ""));
            if (pos1 == null || pos1.getWorld() == null) continue;

            List<MineZone.Slot> slots = new ArrayList<>();
            for (String raw : feature.config().getStringList(base + ".blocks")) {
                MineZone.Slot slot = MineZone.Slot.deserialize(raw);
                if (slot != null) slots.add(slot);
            }
            if (slots.isEmpty()) continue;

            zones.put(id, new MineZone(id, pos1.getWorld().getName(), pos1, pos2,
                    Math.max(0, feature.config().getInt(base + ".required-level", 0)),
                    Math.max(0.0D, feature.config().getDouble(base + ".payout-multiplier", 1.0D)),
                    Math.max(1, feature.config().getInt(base + ".respawn-seconds", 60)),
                    Math.max(0, feature.config().getInt(base + ".reset-seconds", 0)),
                    npcFor(id),
                    LocationSerializer.deserialize(feature.config().getString(base + ".hologram", "")),
                    slots));
        }
        return zones;
    }

    /** Zapisuje strefę z aktualnie zaznaczonego regionu (zbiera wszystkie pełne bloki). */
    public MineZone createZone(String id, Location pos1, Location pos2, int requiredLevel,
                               double payoutMultiplier, int respawnSeconds, List<String> blockData) {
        String base = "zones." + id;
        feature.config().set(base + ".pos1", LocationSerializer.serializeBlock(pos1));
        feature.config().set(base + ".pos2", LocationSerializer.serializeBlock(pos2));
        feature.config().set(base + ".required-level", Math.max(0, requiredLevel));
        feature.config().set(base + ".payout-multiplier", Math.max(0.0D, payoutMultiplier));
        feature.config().set(base + ".respawn-seconds", Math.max(1, respawnSeconds));
        feature.config().set(base + ".blocks", blockData);

        // Ułatwienie: nowa strefa od razu dostaje gotowy generator (wagi z presetu).
        if (generatorAutoFillOnCreate() && !feature.config().contains(base + ".generator.weights")) {
            for (Material material : generatorQuickAdd()) {
                feature.config().set(base + ".generator.weights." + material.name(), generatorDefaultWeight());
            }
            feature.config().set(base + ".generator.enabled", true);
            if (!feature.config().contains(base + ".generator.mode")) feature.config().set(base + ".generator.mode", "oboje");
        }
        feature.saveConfig();

        List<MineZone.Slot> slots = new ArrayList<>();
        for (String raw : blockData) {
            MineZone.Slot slot = MineZone.Slot.deserialize(raw);
            if (slot != null) slots.add(slot);
        }
        return new MineZone(id, pos1.getWorld() == null ? "world" : pos1.getWorld().getName(),
                pos1, pos2, Math.max(0, requiredLevel), Math.max(0.0D, payoutMultiplier),
                Math.max(1, respawnSeconds),
                Math.max(0, feature.config().getInt("zones." + id + ".reset-seconds", 0)),
                npcFor(id),
                LocationSerializer.deserialize(feature.config().getString("zones." + id + ".hologram", "")),
                slots);
    }

    /**
     * Edycja już istniejącej strefy bez jej usuwania.
     * Pola: poziom (wymagany poziom), mnoznik, cooldown (odradzanie bloku), reset (cykl strefy), npc.
     */
    public boolean editZone(String id, String field, String value) {
        if (!feature.config().contains("zones." + id)) return false;
        String base = "zones." + id + ".";

        switch (field.toLowerCase()) {
            case "poziom", "level", "poziom-pracy" -> {
                int level = parseInt(value);
                if (level < 0) return false;
                feature.config().set(base + "required-level", level);
            }
            case "mnoznik", "mnożnik", "multiplier" -> {
                double multiplier = parseDouble(value);
                if (multiplier < 0.0D) return false;
                feature.config().set(base + "payout-multiplier", multiplier);
            }
            case "cooldown", "respawn", "odradzanie" -> {
                int seconds = parseInt(value);
                if (seconds < 1) return false;
                feature.config().set(base + "respawn-seconds", seconds);
            }
            case "reset", "reset-seconds", "cykl" -> {
                int seconds = parseInt(value);
                if (seconds < 0) return false;
                feature.config().set(base + "reset-seconds", seconds);
            }
            case "npc" -> {
                if (value == null || value.isBlank() || !hasNpc(value)) return false;
                feature.config().set(base + "npc", value.toLowerCase());
            }
            default -> { return false; }
        }
        feature.saveConfig();
        return true;
    }

    /** Podmiana listy bloków strefy (np. po zmianie terenu). Zwraca liczbę bloków. */
    public int refreshZoneBlocks(String id, List<String> blockData) {
        if (!feature.config().contains("zones." + id)) return -1;
        feature.config().set("zones." + id + ".blocks", blockData);
        feature.saveConfig();
        return blockData.size();
    }

    /** Ustawia (albo usuwa, gdy location == null) pozycję hologramu strefy. */
    public boolean setHologram(String id, Location location) {
        if (!feature.config().contains("zones." + id)) return false;
        if (location == null || location.getWorld() == null) feature.config().set("zones." + id + ".hologram", null);
        else feature.config().set("zones." + id + ".hologram", LocationSerializer.serialize(location));
        feature.saveConfig();
        return true;
    }

    private static int parseInt(String value) {
        try { return Integer.parseInt(value.trim()); }
        catch (Exception exception) { return -1; }
    }

    private static double parseDouble(String value) {
        try { return Double.parseDouble(value.trim().replace(',', '.')); }
        catch (Exception exception) { return -1.0D; }
    }

    public boolean removeZone(String id) {
        if (!feature.config().contains("zones." + id)) return false;
        feature.config().set("zones." + id, null);
        feature.saveConfig();
        return true;
    }

    /** Zbiera wszystkie pełne bloki w regionie (do zapisania jako strefa wydobycia). */
    public List<MineZone.Slot> collectOreSlots(Location pos1, Location pos2) {
        List<MineZone.Slot> slots = new ArrayList<>();
        if (pos1 == null || pos2 == null || pos1.getWorld() == null) return slots;

        var world = pos1.getWorld();
        int minX = Math.min(pos1.getBlockX(), pos2.getBlockX()), maxX = Math.max(pos1.getBlockX(), pos2.getBlockX());
        int minY = Math.min(pos1.getBlockY(), pos2.getBlockY()), maxY = Math.max(pos1.getBlockY(), pos2.getBlockY());
        int minZ = Math.min(pos1.getBlockZ(), pos2.getBlockZ()), maxZ = Math.max(pos1.getBlockZ(), pos2.getBlockZ());

        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    Block block = world.getBlockAt(x, y, z);
                    if (!isMinable(block.getType())) continue;
                    slots.add(new MineZone.Slot(x, y, z, block.getType()));
                }
            }
        }
        return slots;
    }

    /** Surowiec = pełny blok, po którym da się kopać (bez powietrza, płynów i bedrocka). */
    public static boolean isMinable(Material material) {
        return material.isSolid() && material != Material.BEDROCK && !material.isAir();
    }

    // ---------------- KILOFY ----------------

    public List<String> toolIds() {
        ConfigurationSection section = feature.config().getConfigurationSection("tools");
        return section == null ? List.of() : new ArrayList<>(section.getKeys(false));
    }

    public boolean hasTool(String id) { return id != null && feature.config().contains("tools." + id.toLowerCase()); }
    public String toolName(String id) { return feature.config().getString("tools." + id.toLowerCase() + ".name", id); }
    public Material toolMaterial(String id) {
        Material material = Material.matchMaterial(feature.config().getString("tools." + id.toLowerCase() + ".material", "WOODEN_PICKAXE"));
        return material == null ? Material.WOODEN_PICKAXE : material;
    }
    public int toolModelData(String id) { return feature.config().getInt("tools." + id.toLowerCase() + ".custom-model-data", 0); }
    public double toolDeposit(String id) { return Math.max(0.0D, feature.config().getDouble("tools." + id.toLowerCase() + ".deposit", 0.0D)); }
    public double toolPenalty(String id) { return Math.max(0.0D, feature.config().getDouble("tools." + id.toLowerCase() + ".penalty", 0.0D)); }
    public int toolRequiredLevel(String id) { return Math.max(0, feature.config().getInt("tools." + id.toLowerCase() + ".required-level", 0)); }
    public double toolPayoutMultiplier(String id) { return Math.max(0.0D, feature.config().getDouble("tools." + id.toLowerCase() + ".payout-multiplier", 1.0D)); }
    public double toolMiningBonus(String id) { return Math.max(0.0D, feature.config().getDouble("tools." + id.toLowerCase() + ".mining-bonus", 0.0D)); }

    public boolean canUseTool(Player player, String id) {
        return hasTool(id) && feature.data().level(player) >= toolRequiredLevel(id);
    }

    // ---------------- BONUSOWA RUDA ----------------

    /** Czy przy kopaniu może wypaść dodatkowa ruda. */
    public boolean oreDropEnabled() { return feature.config().getBoolean("ore-drop.enabled", false); }

    /** Szansa na dodatkową rudę (0.05 = 5%). */
    public double oreDropChance() {
        return Math.max(0.0D, Math.min(1.0D, feature.config().getDouble("ore-drop.chance", 0.05D)));
    }

    /**
     * Jednorazowa migracja: domyślna szansa w pierwszej wersji bonusu wynosiła 15%.
     * Podmieniamy ją na 5%, ale tylko gdy nikt nie ustawił własnej wartości
     * (czyli gdy w configu nadal jest stara domyślna). Po migracji flaga blokuje kolejne zmiany.
     */
    public void migrateOreDropChance() {
        if (feature.config().getBoolean("ore-drop.migrated-5pct", false)) return;

        double chance = feature.config().getDouble("ore-drop.chance", 0.15D);
        if (Math.abs(chance - 0.15D) < 0.0001D) {
            feature.config().set("ore-drop.chance", 0.05D);
            feature.plugin().getLogger().info("[miner] Zmieniono szansę na bonusową rudę: 15% -> 5%.");
        }
        feature.config().set("ore-drop.migrated-5pct", true);
        feature.saveConfig();
    }

    /** Czy informować gracza o dodatkowej rudzie. */
    public boolean oreDropCommunicate() { return feature.config().getBoolean("ore-drop.communicate", true); }

    /**
     * Losuje dodatkową rudę z wag. Zwraca null, gdy bonus jest wyłączony,
     * nie trafił się albo tabela jest pusta.
     */
    public Material rollOreDrop() {
        if (!oreDropEnabled()) return null;
        if (Math.random() >= oreDropChance()) return null;

        Map<Material, Integer> weights = new LinkedHashMap<>();
        ConfigurationSection section = feature.config().getConfigurationSection("ore-drop.weights");
        if (section == null) return null;

        for (String key : section.getKeys(false)) {
            Material material = Material.matchMaterial(key);
            int weight = Math.max(0, section.getInt(key, 0));
            if (material != null && weight > 0) weights.put(material, weight);
        }
        if (weights.isEmpty()) return null;

        int total = 0;
        for (int weight : weights.values()) total += weight;

        int roll = (int) (Math.random() * total);
        for (Map.Entry<Material, Integer> entry : weights.entrySet()) {
            roll -= entry.getValue();
            if (roll < 0) return entry.getKey();
        }
        return weights.keySet().iterator().next();
    }

    /** Czy hologram strefy ma stanąć automatycznie nad środkiem strefy (gdy admin nie ustawił własnego). */
    public boolean hologramAuto() { return feature.config().getBoolean("settings.hologram-auto", true); }

    /** Czy w strefach wydobycia blokować niszczenie i stawianie bloków (ochrona przed rozkopaniem). */
    public boolean protectZoneBlocks() { return feature.config().getBoolean("settings.protect-zone-blocks", true); }

    /** Czy administrator (uprawnienie miner.admin) może wchodzić do stref bez wymaganego poziomu. */
    public boolean adminBypassZoneLock() { return feature.config().getBoolean("settings.admin-bypass-zone-lock", true); }

    /** Dokąd wyrzucić gracza, który stoi w strefie bez wymaganego poziomu: "npc" albo "spawn". */
    public Location zoneExit(String zoneId) {
        Location npc = npcLocation(npcFor(zoneId));
        String mode = feature.config().getString("settings.zone-kick-target", "npc");

        if (!"spawn".equalsIgnoreCase(mode) && npc != null && npc.getWorld() != null) return npc;

        var zoneWorld = feature.config().getString("zones." + zoneId + ".pos1", "");
        Location pos1 = LocationSerializer.deserialize(zoneWorld);
        if (pos1 != null && pos1.getWorld() != null) return pos1.getWorld().getSpawnLocation();
        return npc;
    }

    // ---------------- GENERATOR RUD ----------------

    /** Czy strefa losuje surowiec przy odrodzeniu bloku (true) czy wraca do materiału bazowego (false). */
    public boolean generatorEnabled(String zoneId) {
        return feature.config().getBoolean("zones." + zoneId.toLowerCase() + ".generator.enabled", false);
    }

    public void setGeneratorEnabled(String zoneId, boolean enabled) {
        feature.config().set("zones." + zoneId.toLowerCase() + ".generator.enabled", enabled);
        feature.saveConfig();
    }

    /**
     * Kiedy losować surowiec: "blok" (przy odrodzeniu pojedynczego bloku),
     * "strefa" (przy cyklicznym resecie strefy), "oboje".
     */
    public String generatorMode(String zoneId) {
        String mode = feature.config().getString("zones." + zoneId.toLowerCase() + ".generator.mode", "oboje");
        if (mode == null) return "oboje";
        return switch (mode.toLowerCase()) {
            case "blok", "per-block" -> "blok";
            case "strefa", "zone" -> "strefa";
            default -> "oboje";
        };
    }

    public void setGeneratorMode(String zoneId, String mode) {
        feature.config().set("zones." + zoneId.toLowerCase() + ".generator.mode", mode);
        feature.saveConfig();
    }

    /** Wagi surowców strefy (materiał -> waga). */
    public Map<Material, Integer> generatorWeights(String zoneId) {
        Map<Material, Integer> weights = new LinkedHashMap<>();
        ConfigurationSection section = feature.config()
                .getConfigurationSection("zones." + zoneId.toLowerCase() + ".generator.weights");
        if (section == null) return weights;

        for (String key : section.getKeys(false)) {
            Material material = Material.matchMaterial(key);
            int weight = Math.max(0, section.getInt(key, 0));
            if (material != null && weight > 0) weights.put(material, weight);
        }
        return weights;
    }

    /** Ustawia wagę (0 lub mniej = usuwa wpis). */
    public void setGeneratorWeight(String zoneId, Material material, int weight) {
        String base = "zones." + zoneId.toLowerCase() + ".generator.weights";
        if (weight <= 0) feature.config().set(base + "." + material.name(), null);
        else feature.config().set(base + "." + material.name(), weight);
        feature.saveConfig();
    }

    /** Suma wag (do liczenia szans w GUI). */
    public int generatorTotalWeight(String zoneId) {
        int total = 0;
        for (int weight : generatorWeights(zoneId).values()) total += weight;
        return total;
    }

    /** Czy generator strefy jest włączony i ma choć jeden surowiec (wtedy praca w strefie działa). */
    public boolean generatorReady(String zoneId) {
        return generatorEnabled(zoneId) && !generatorWeights(zoneId).isEmpty();
    }

    /** Materiały z tabeli generatora (do liczenia bloków na hologramie). */
    public java.util.Set<Material> generatorMaterials(String zoneId) {
        return generatorWeights(zoneId).keySet();
    }

    /**
     * Losuje surowiec z wagami strefy. Zwraca null, gdy generator jest wyłączony
     * albo nie ma wpisów - wtedy blok wraca do swojego materiału bazowego.
     */
    public Material rollMaterial(String zoneId) {
        if (!generatorEnabled(zoneId)) return null;

        Map<Material, Integer> weights = generatorWeights(zoneId);
        if (weights.isEmpty()) return null;

        int total = 0;
        for (int weight : weights.values()) total += weight;
        if (total <= 0) return null;

        int roll = (int) (Math.random() * total);
        for (Map.Entry<Material, Integer> entry : weights.entrySet()) {
            roll -= entry.getValue();
            if (roll < 0) return entry.getKey();
        }
        return weights.keySet().iterator().next();
    }

    /**
     * Skrócona lista rud z generatora (do hologramu), np. "Węgiel, Żelazo, Złoto, Diament +5".
     * Pokazujemy maksymalnie 4 nazwy, reszta jako "+N".
     */
    public String generatorSummary(String zoneId) {
        var weights = generatorWeights(zoneId);
        if (weights.isEmpty()) return "";

        List<String> names = new ArrayList<>();
        for (Material material : weights.keySet()) {
            names.add(shortOreName(material));
            if (names.size() >= 4) break;
        }
        int rest = weights.size() - names.size();
        return String.join(", ", names) + (rest > 0 ? " +" + rest : "");
    }

    /** Krótka nazwa surowca (bez _ORE i DEEPSLATE_, po polsku dla najczęstszych). */
    public static String shortOreName(Material material) {
        if (material == null) return "?";
        String name = material.name();
        if (name.startsWith("DEEPSLATE_")) name = name.substring("DEEPSLATE_".length());
        if (name.endsWith("_ORE")) name = name.substring(0, name.length() - 4);

        return switch (name) {
            case "COAL" -> "Węgiel";
            case "IRON" -> "Żelazo";
            case "COPPER" -> "Miedź";
            case "GOLD" -> "Złoto";
            case "LAPIS" -> "Lapis";
            case "REDSTONE" -> "Redstone";
            case "DIAMOND" -> "Diament";
            case "EMERALD" -> "Szmaragd";
            case "NETHER_QUARTZ" -> "Kwarc";
            case "NETHER_GOLD" -> "Złoto N";
            case "ANCIENT_DEBRIS" -> "Debris";
            case "STONE" -> "Kamień";
            case "COBBLESTONE", "COBBLED_DEEPSLATE" -> "Bruk";
            case "DEEPSLATE" -> "Deepslate";
            case "ANDESITE" -> "Andezyt";
            case "DIORITE" -> "Dioryt";
            case "GRANITE" -> "Granit";
            case "TUFF" -> "Tuf";
            case "CALCITE" -> "Kalcyt";
            case "DRIPSTONE_BLOCK" -> "Naciek";
            case "MOSSY_COBBLESTONE" -> "Mszysty bruk";
            case "SMOOTH_STONE" -> "Gładzik";
            case "STONE_BRICKS", "DEEPSLATE_BRICKS" -> "Cegła";
            case "NETHERRACK" -> "Netherrack";
            case "BASALT" -> "Bazalt";
            case "BLACKSTONE" -> "Blackstone";
            case "END_STONE" -> "Endstone";
            default -> prettyName(name);
        };
    }

    private static String prettyName(String name) {
        String[] parts = name.toLowerCase(java.util.Locale.ROOT).replace('_', ' ').split(" ");
        StringBuilder out = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return out.toString();
    }

    /** Szybkie ikony rud w generatorze (jednym kliknięciem zamiast szukania bloku). */
    public List<Material> generatorQuickAdd() {
        List<Material> materials = new ArrayList<>();
        List<String> names = feature.config().getStringList("generator.quick-add");
        if (names.isEmpty()) {
            names = List.of("COAL_ORE", "COPPER_ORE", "IRON_ORE", "GOLD_ORE",
                    "LAPIS_ORE", "REDSTONE_ORE", "DIAMOND_ORE", "EMERALD_ORE");
        }
        for (String name : names) {
            Material material = Material.matchMaterial(name.trim());
            if (material != null) materials.add(material);
        }
        return materials;
    }

    /** Waga, z jaką dodawany jest nowy surowiec do generatora. */
    public int generatorDefaultWeight() { return Math.max(1, feature.config().getInt("generator.default-weight", 10)); }

    /** Czy przy tworzeniu strefy od razu wypełnić i włączyć generator. */
    public boolean generatorAutoFillOnCreate() { return feature.config().getBoolean("generator.auto-fill-on-create", true); }

    /** Czy dany materiał nadaje się do generatora (pełny blok, nie bedrock). */
    public static boolean isGeneratorMaterial(Material material) {
        return material != null && material.isBlock() && isMinable(material);
    }

    /** Czy dźwięk jest włączony (sekcja sounds.<key>). */
    public boolean soundEnabled(String key) { return feature.config().getBoolean("sounds." + key + ".enabled", true); }
    public String soundName(String key) { return feature.config().getString("sounds." + key + ".name", ""); }
    public float soundVolume(String key) { return (float) feature.config().getDouble("sounds." + key + ".volume", 0.5D); }
    public float soundPitch(String key) { return (float) feature.config().getDouble("sounds." + key + ".pitch", 1.0D); }

    // ---------------- CENY SUROWCÓW ----------------

    public double price(Material material) {
        if (material == null) return defaultPrice();
        double price = feature.config().getDouble("prices.materials." + material.name(), Double.NaN);
        return Double.isNaN(price) ? defaultPrice() : price;
    }

    public double defaultPrice() { return feature.config().getDouble("prices.default-price", 0.20D); }

    /** Wszystkie ceny wpisane w configu (materiał -> cena). */
    public Map<Material, Double> configuredPrices() {
        Map<Material, Double> prices = new LinkedHashMap<>();
        ConfigurationSection section = feature.config().getConfigurationSection("prices.materials");
        if (section == null) return prices;

        for (String key : section.getKeys(false)) {
            Material material = Material.matchMaterial(key);
            if (material == null) continue;
            prices.put(material, Math.max(0.0D, section.getDouble(key, 0.0D)));
        }
        return prices;
    }

    /** Ustawia cenę surowca (null = usuń wpis, wtedy obowiązuje default-price). */
    public void setPrice(Material material, Double price) {
        if (material == null) return;
        if (price == null) feature.config().set("prices.materials." + material.name(), null);
        else feature.config().set("prices.materials." + material.name(), Math.max(0.0D, price));
        feature.saveConfig();
    }

    public void setDefaultPrice(double price) {
        feature.config().set("prices.default-price", Math.max(0.0D, price));
        feature.saveConfig();
    }

    // ---------------- USTAWIENIA ----------------

    public int maxLevel() { return feature.config().getInt("settings.max-level", 5); }
    public int xpForLevel(int level) { return feature.config().getInt("settings.xp-per-level." + level, 5 + level * 3); }
    public int xpPerBlock() { return Math.max(0, feature.config().getInt("settings.xp-per-block", 1)); }
    public double bossRadius() { return feature.config().getDouble("settings.boss-radius", 8.0D); }
    public long messageCooldownMillis() {
        return Math.max(0L, (long) (feature.config().getDouble("settings.message-cooldown-seconds", 3.0D) * 1000.0D));
    }
    public long checkIntervalTicks() { return Math.max(10L, feature.config().getLong("settings.check-interval-ticks", 40L)); }
    public boolean confiscateOnLeave() { return feature.config().getBoolean("settings.confiscate-on-leave", true); }

    /** Czy śmierć z kilofem w ekwipunku oznacza karę (zgubienie kilofa). */
    public boolean penaltyOnDeath() { return feature.config().getBoolean("settings.penalty-on-death", true); }

    // ---------------- UMIEJĘTNOŚCI ----------------

    public boolean hasSkill(String skillId) { return skillId != null && feature.config().contains("skills." + skillId.toLowerCase()); }
    public String skillName(String skillId) { return feature.config().getString("skills." + skillId.toLowerCase() + ".name", skillId); }
    public String skillDescription(String skillId) { return feature.config().getString("skills." + skillId.toLowerCase() + ".description", ""); }
    public int skillMaxLevel(String skillId) { return Math.max(1, feature.config().getInt("skills." + skillId.toLowerCase() + ".max-level", 1)); }
    public int skillRequiredPlayerLevel(String skillId) { return feature.config().getInt("skills." + skillId.toLowerCase() + ".required-player-level", 0); }
    public int skillCost(String skillId, int nextLevel) { return feature.config().getInt("skills." + skillId.toLowerCase() + ".cost-per-level." + nextLevel, 1); }
    public double skillValue(String skillId, String key, double fallback) { return feature.config().getDouble("skills." + skillId.toLowerCase() + "." + key, fallback); }

    /**
     * Usuwa ulepszenia, których już nie ma w pracy (np. dawny „Pojemny wagonik”).
     * Stare pliki configu nie są nadpisywane, więc czyścimy je przy starcie i reloaddzie.
     */
    public void removeObsoleteSkills() {
        java.util.Set<String> obsolete = java.util.Set.of("pojemny_wagonik");
        ConfigurationSection section = feature.config().getConfigurationSection("skills");
        if (section == null) return;

        boolean changed = false;
        for (String id : new ArrayList<>(section.getKeys(false))) {
            if (!obsolete.contains(id.toLowerCase())) continue;
            feature.config().set("skills." + id, null);
            changed = true;
            feature.plugin().getLogger().info("[miner] Usunięto nieaktualne ulepszenie: " + id);
        }
        if (changed) feature.saveConfig();
    }

    public List<String> skillIds() {
        ConfigurationSection section = feature.config().getConfigurationSection("skills");
        return section == null ? List.of() : new ArrayList<>(section.getKeys(false));
    }

    /** Wartość efektu: poziom × wartość z configu (0, gdy gracz nie ma poziomu). */
    public double skillEffect(Player player, String skillId, String key, double perLevelDefault) {
        int level = feature.data().skillLevel(player, skillId);
        if (level <= 0) return 0.0D;
        return level * skillValue(skillId, key, perLevelDefault);
    }

    /** Poziom pośpiechu (0 = brak, 1 = Haste I, 2 = Haste II...). */
    public int hasteAmplifier(Player player) {
        int level = feature.data().skillLevel(player, "szybkie_kopanie");
        if (level <= 0) return -1;
        return (int) Math.round(skillValue("szybkie_kopanie", "haste-amplifier-per-level", 1.0D) * level) - 1;
    }
}
