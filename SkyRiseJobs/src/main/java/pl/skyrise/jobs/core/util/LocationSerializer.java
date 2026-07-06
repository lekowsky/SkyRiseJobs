package pl.skyrise.jobs.core.util;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

public final class LocationSerializer {

    private LocationSerializer() {
    }

    public static String serialize(Location location) {
        if (location == null || location.getWorld() == null) return "";
        return location.getWorld().getName()
                + ";" + location.getX()
                + ";" + location.getY()
                + ";" + location.getZ()
                + ";" + location.getYaw()
                + ";" + location.getPitch();
    }

    public static String serializeBlock(Location location) {
        if (location == null || location.getWorld() == null) return "";
        return location.getWorld().getName()
                + ";" + location.getBlockX()
                + ";" + location.getBlockY()
                + ";" + location.getBlockZ();
    }

    public static Location deserialize(String value) {
        if (value == null || value.isBlank()) return null;
        String[] split = value.split(";");
        if (split.length < 4) return null;
        World world = Bukkit.getWorld(split[0]);
        if (world == null) return null;

        double x = Double.parseDouble(split[1]);
        double y = Double.parseDouble(split[2]);
        double z = Double.parseDouble(split[3]);
        float yaw = split.length > 4 ? Float.parseFloat(split[4]) : 0.0F;
        float pitch = split.length > 5 ? Float.parseFloat(split[5]) : 0.0F;
        return new Location(world, x, y, z, yaw, pitch);
    }
}
