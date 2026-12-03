package pl.skyrise.jobs.core.gps;

import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import pl.skyrise.jobs.SkyRiseJobsPlugin;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class MiniGpsService {
    private final SkyRiseJobsPlugin plugin;
    private final Map<UUID, NavigationSession> sessions = new HashMap<>();
    private BukkitTask task;
    private long currentTick;

    private int updateIntervalTicks;
    private double arrivalDistance;
    private int particleCount;
    private double particleStartDistance;
    private double particleSpacing;
    private Particle.DustOptions dustOptions;
    private String beepSound;
    private float beepVolume;
    private float nearPitch;
    private float farPitch;
    private int minBeepInterval;
    private int maxBeepInterval;
    private double scalingDistance;
    private String actionBarFormat;
    private String startSound;
    private String arrivalSound;

    public MiniGpsService(SkyRiseJobsPlugin plugin) {
        this.plugin = plugin;
    }

    public void reload() {
        stopTask();
        this.updateIntervalTicks = Math.max(1, plugin.getConfig().getInt("mini-gps.update-interval-ticks", 4));
        this.arrivalDistance = Math.max(0.5D, plugin.getConfig().getDouble("mini-gps.arrival-distance", 4.0D));
        this.particleCount = Math.max(1, plugin.getConfig().getInt("mini-gps.particle.count", 8));
        this.particleStartDistance = Math.max(0.1D, plugin.getConfig().getDouble("mini-gps.particle.start-distance", 3.5D));
        this.particleSpacing = Math.max(0.1D, plugin.getConfig().getDouble("mini-gps.particle.spacing", 0.7D));
        float particleSize = (float) Math.max(0.1D, plugin.getConfig().getDouble("mini-gps.particle.size", 1.0D));
        int red = clampColor(plugin.getConfig().getInt("mini-gps.particle.color.red", 255));
        int green = clampColor(plugin.getConfig().getInt("mini-gps.particle.color.green", 190));
        int blue = clampColor(plugin.getConfig().getInt("mini-gps.particle.color.blue", 45));
        this.dustOptions = new Particle.DustOptions(Color.fromRGB(red, green, blue), particleSize);
        this.beepSound = plugin.getConfig().getString("mini-gps.beep.sound", "minecraft:block.note_block.hat");
        this.beepVolume = (float) plugin.getConfig().getDouble("mini-gps.beep.volume", 0.65D);
        this.nearPitch = (float) plugin.getConfig().getDouble("mini-gps.beep.near-pitch", 1.8D);
        this.farPitch = (float) plugin.getConfig().getDouble("mini-gps.beep.far-pitch", 0.8D);
        this.minBeepInterval = Math.max(1, plugin.getConfig().getInt("mini-gps.beep.min-interval-ticks", 4));
        this.maxBeepInterval = Math.max(this.minBeepInterval, plugin.getConfig().getInt("mini-gps.beep.max-interval-ticks", 40));
        this.scalingDistance = Math.max(1.0D, plugin.getConfig().getDouble("mini-gps.beep.scaling-distance", 200.0D));
        this.actionBarFormat = plugin.getConfig().getString("mini-gps.action-bar-format", "§eGPS §7» §f{name} §7| §e{distance}m");
        this.startSound = plugin.getConfig().getString("mini-gps.start-sound", "minecraft:block.note_block.pling");
        this.arrivalSound = plugin.getConfig().getString("mini-gps.arrival-sound", "minecraft:entity.player.levelup");
        this.task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 0L, updateIntervalTicks);
    }

    public boolean start(Player player, Location target, String displayName) {
        return start(player, target, displayName, false);
    }

    /**
     * silent = true pomija chatowe komunikaty GPS (start i dotarcie do celu).
     * Dźwięki, actionbar i cząsteczki działają dalej.
     */
    public boolean start(Player player, Location target, String displayName, boolean silent) {
        return start(player, target, displayName, silent, true);
    }

    /**
     * showActionBar = false, gdy moduł pracy sam rysuje swój actionbar (np. StreetView: "Do celu: 45m").
     */
    public boolean start(Player player, Location target, String displayName, boolean silent, boolean showActionBar) {
        if (target == null || target.getWorld() == null) {
            plugin.messages().sendWarning(player, "Cel nawigacji nie jest ustawiony.");
            return false;
        }
        if (!player.getWorld().equals(target.getWorld())) {
            plugin.messages().sendWarning(player, "Cel GPS znajduje się w innym świecie.");
            return false;
        }
        sessions.put(player.getUniqueId(), new NavigationSession(target.clone(), displayName, currentTick - maxBeepInterval, silent, showActionBar));
        player.sendActionBar(Component.empty());
        player.playSound(player.getLocation(), startSound, SoundCategory.PLAYERS, 0.8F, 1.2F);
        if (!silent) plugin.messages().sendSuccess(player, "Nawigacja GPS ustawiona: " + displayName + ".");
        return true;
    }

    public boolean stop(Player player, boolean notify) {
        NavigationSession removed = sessions.remove(player.getUniqueId());
        if (removed == null) return false;
        player.sendActionBar(Component.empty());
        if (notify) plugin.messages().send(player, "Nawigacja GPS zatrzymana.");
        return true;
    }

    public void remove(UUID playerId) {
        sessions.remove(playerId);
    }

    public Optional<Location> target(Player player) {
        NavigationSession session = sessions.get(player.getUniqueId());
        return session == null ? Optional.empty() : Optional.of(session.target.clone());
    }

    public boolean isNavigating(Player player) {
        return sessions.containsKey(player.getUniqueId());
    }

    public void shutdown() {
        stopTask();
        sessions.clear();
        currentTick = 0L;
    }

    private void tick() {
        currentTick += updateIntervalTicks;
        Iterator<Map.Entry<UUID, NavigationSession>> iterator = sessions.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, NavigationSession> entry = iterator.next();
            Player player = plugin.getServer().getPlayer(entry.getKey());
            if (player == null || !player.isOnline()) {
                iterator.remove();
                continue;
            }
            NavigationSession session = entry.getValue();
            Location target = session.target;
            if (target.getWorld() == null || !player.getWorld().equals(target.getWorld())) {
                plugin.messages().sendWarning(player, "Nawigacja GPS przerwana - cel jest w innym świecie.");
                player.sendActionBar(Component.empty());
                iterator.remove();
                continue;
            }
            double distance = player.getLocation().distance(target);
            if (distance <= arrivalDistance) {
                player.playSound(player.getLocation(), arrivalSound, SoundCategory.PLAYERS, 1.0F, 1.0F);
                if (!session.silent) plugin.messages().sendSuccess(player, "Dotarłeś do celu GPS: " + session.displayName + ".");
                player.sendActionBar(Component.empty());
                iterator.remove();
                continue;
            }
            spawnDirectionParticles(player, target);
            if (session.showActionBar) {
                player.sendActionBar(Component.text(actionBarFormat
                        .replace("{name}", session.displayName)
                        .replace("{distance}", String.valueOf(Math.round(distance)))));
            }
            int interval = calculateBeepInterval(distance);
            if (currentTick - session.lastBeepTick >= interval) {
                float pitch = calculatePitch(distance);
                player.playSound(player.getLocation(), beepSound, SoundCategory.PLAYERS, beepVolume, pitch);
                session.lastBeepTick = currentTick;
            }
        }
    }

    private void spawnDirectionParticles(Player player, Location target) {
        Location origin = player.getEyeLocation().add(0.0D, -1.25D, 0.0D);
        Vector vectorToTarget = target.toVector().add(new Vector(0.0D, 0.8D, 0.0D)).subtract(origin.toVector());
        double targetDistance = vectorToTarget.length();
        if (targetDistance < 1.0E-4D) return;
        Vector direction = vectorToTarget.clone().normalize();
        double configuredLineLength = particleStartDistance + (particleCount - 1) * particleSpacing;
        double actualLineLength = Math.min(configuredLineLength, targetDistance);
        if (actualLineLength <= particleStartDistance) {
            Location particleLocation = origin.clone().add(direction.clone().multiply(actualLineLength));
            player.spawnParticle(Particle.DUST, particleLocation, 1, 0, 0, 0, 0, dustOptions);
            return;
        }
        for (int index = 0; index < particleCount; index++) {
            double particleDistance = particleStartDistance + index * particleSpacing;
            if (particleDistance >= actualLineLength) {
                Location location = origin.clone().add(direction.clone().multiply(actualLineLength));
                player.spawnParticle(Particle.DUST, location, 1, 0, 0, 0, 0, dustOptions);
                break;
            }
            Location particleLocation = origin.clone().add(direction.clone().multiply(particleDistance));
            player.spawnParticle(Particle.DUST, particleLocation, 1, 0, 0, 0, 0, dustOptions);
        }
    }

    private int calculateBeepInterval(double distance) {
        double ratio = Math.min(1.0D, distance / scalingDistance);
        return (int) Math.round(minBeepInterval + (maxBeepInterval - minBeepInterval) * ratio);
    }

    private float calculatePitch(double distance) {
        double ratio = Math.min(1.0D, distance / scalingDistance);
        return (float) (nearPitch + (farPitch - nearPitch) * ratio);
    }

    private int clampColor(int value) {
        return Math.max(0, Math.min(255, value));
    }

    private void stopTask() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    private static final class NavigationSession {
        private final Location target;
        private final String displayName;
        private final boolean silent;
        private final boolean showActionBar;
        private long lastBeepTick;

        private NavigationSession(Location target, String displayName, long lastBeepTick, boolean silent, boolean showActionBar) {
            this.target = target;
            this.displayName = displayName;
            this.lastBeepTick = lastBeepTick;
            this.silent = silent;
            this.showActionBar = showActionBar;
        }
    }
}
