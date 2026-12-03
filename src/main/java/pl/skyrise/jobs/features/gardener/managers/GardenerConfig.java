package pl.skyrise.jobs.features.gardener.managers;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import pl.skyrise.jobs.core.util.LocationSerializer;
import pl.skyrise.jobs.features.gardener.GardenerFeature;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

public final class GardenerConfig {
    public static final Set<Material> FLOWERS = EnumSet.of(
            Material.DANDELION, Material.POPPY, Material.BLUE_ORCHID, Material.ALLIUM, Material.AZURE_BLUET,
            Material.RED_TULIP, Material.ORANGE_TULIP, Material.WHITE_TULIP, Material.PINK_TULIP,
            Material.OXEYE_DAISY, Material.CORNFLOWER, Material.LILY_OF_THE_VALLEY,
            Material.SUNFLOWER, Material.LILAC, Material.ROSE_BUSH, Material.PEONY
    );

    private final GardenerFeature feature;
    /** Bufor listy kwiatów (patrz flowerBlocks). */
    private List<Location> flowerCache;

    public GardenerConfig(GardenerFeature feature) { this.feature = feature; }

    public Location npcLocation() { return LocationSerializer.deserialize(feature.config().getString("npc.location", "")); }
    public void setNpcLocation(Location loc) { feature.config().set("npc.location", LocationSerializer.serialize(loc)); feature.saveConfig(); }
    public String npcSkin() { return feature.config().getString("npc.skin", "Farmer"); }

    public Location pos1() { return LocationSerializer.deserialize(feature.config().getString("region.pos1", "")); }
    public Location pos2() { return LocationSerializer.deserialize(feature.config().getString("region.pos2", "")); }
    public void setPos1(Location loc) { feature.config().set("region.pos1", LocationSerializer.serializeBlock(loc)); flowerCache = null; feature.saveConfig(); }
    public void setPos2(Location loc) { feature.config().set("region.pos2", LocationSerializer.serializeBlock(loc)); flowerCache = null; feature.saveConfig(); }
    public boolean regionSet() { return pos1() != null && pos2() != null && pos1().getWorld() != null && pos1().getWorld().equals(pos2().getWorld()); }

    public boolean inRegion(Location loc) {
        if (!regionSet() || loc == null || loc.getWorld() == null || !loc.getWorld().equals(pos1().getWorld())) return false;
        Location a = pos1(), b = pos2();
        int minX = Math.min(a.getBlockX(), b.getBlockX()), maxX = Math.max(a.getBlockX(), b.getBlockX());
        int minY = Math.min(a.getBlockY(), b.getBlockY()), maxY = Math.max(a.getBlockY(), b.getBlockY()) + 2;
        int minZ = Math.min(a.getBlockZ(), b.getBlockZ()), maxZ = Math.max(a.getBlockZ(), b.getBlockZ());
        return loc.getBlockX() >= minX && loc.getBlockX() <= maxX && loc.getBlockY() >= minY && loc.getBlockY() <= maxY && loc.getBlockZ() >= minZ && loc.getBlockZ() <= maxZ;
    }

    /**
     * Lista kwiatów w regionie. Skanowanie całego regionu jest kosztowne,
     * dlatego wynik jest buforowany i czyszczony przy reloadzie oraz zmianie regionu.
     */
    public List<Location> flowerBlocks() {
        if (flowerCache != null) return flowerCache;
        List<Location> result = new ArrayList<>();
        if (!regionSet()) { flowerCache = List.copyOf(result); return flowerCache; }
        Location a = pos1(), b = pos2();
        World w = a.getWorld();
        int minX = Math.min(a.getBlockX(), b.getBlockX()), maxX = Math.max(a.getBlockX(), b.getBlockX());
        int minY = Math.min(a.getBlockY(), b.getBlockY()), maxY = Math.max(a.getBlockY(), b.getBlockY()) + 2;
        int minZ = Math.min(a.getBlockZ(), b.getBlockZ()), maxZ = Math.max(a.getBlockZ(), b.getBlockZ());
        for (int x=minX; x<=maxX; x++) for (int y=minY; y<=maxY; y++) for (int z=minZ; z<=maxZ; z++) {
            Location loc = new Location(w, x, y, z);
            if (FLOWERS.contains(loc.getBlock().getType())) result.add(loc);
        }
        flowerCache = List.copyOf(result);
        return flowerCache;
    }

    /** Czyści bufor listy kwiatów (reload, zmiana regionu). */
    public void clearCache() { flowerCache = null; }

    public double rewardPerPlant() { return feature.config().getDouble("settings.reward-per-plant", 3.0); }
    public int sickPerCycle() { return feature.config().getInt("settings.sick-plants-per-cycle", 2); }
    public int maxSickPlants() { return feature.config().getInt("settings.max-sick-plants", 8); }
    public int inspectionDurationSeconds() { return feature.config().getInt("settings.inspection-duration-seconds", 5); }
    public long deadBushCooldownMillis() { return feature.config().getLong("settings.dead-bush-cooldown-seconds", 300L) * 1000L; }
    public long sicknessIntervalTicks() { return feature.config().getLong("settings.sickness-interval-seconds", 15L) * 20L; }
    public int maxLevel() { return feature.config().getInt("settings.max-level", 5); }
    public int xpForLevel(int level) { return feature.config().getInt("settings.xp-per-level." + level, 5 + level * 3); }

    public void playSound(Player player, String key, Sound fallback, float volume, float pitch) {
        String path = "sounds." + key;
        if (!feature.config().getBoolean(path + ".enabled", true)) return;
        String configured = feature.config().getString(path + ".name", "");
        float configuredVolume = (float) feature.config().getDouble(path + ".volume", volume);
        float configuredPitch = (float) feature.config().getDouble(path + ".pitch", pitch);
        if (configured == null || configured.isBlank()) player.playSound(player.getLocation(), fallback, configuredVolume, configuredPitch);
        else player.playSound(player.getLocation(), configured, configuredVolume, configuredPitch);
    }
}
