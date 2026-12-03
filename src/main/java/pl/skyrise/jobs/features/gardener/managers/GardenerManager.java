package pl.skyrise.jobs.features.gardener.managers;

import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import pl.skyrise.jobs.core.bossbar.BossBarUtil;
import pl.skyrise.jobs.core.bossbar.JobBossBarProvider;
import pl.skyrise.jobs.features.gardener.GardenerFeature;
import pl.skyrise.jobs.features.gardener.model.Ailment;
import pl.skyrise.jobs.features.gardener.model.GardenerSession;
import pl.skyrise.jobs.features.gardener.model.SickPlant;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class GardenerManager {

    /** Cząsteczki stanów roślin - tworzone raz, a nie przy każdym ticku. */
    private static final Particle.DustOptions DUST_SICK = new Particle.DustOptions(Color.YELLOW, 1.45f);
    private static final Particle.DustOptions DUST_INSPECTING = new Particle.DustOptions(Color.fromRGB(85, 220, 255), 1.45f);
    private static final Particle.DustOptions DUST_DIAGNOSED = new Particle.DustOptions(Color.RED, 1.45f);
    private static final Particle.DustOptions DUST_DEAD = new Particle.DustOptions(Color.fromRGB(80, 80, 80), 1.05f);

    /** Materiał „chorej” rośliny - rozpoznawany raz przy starcie klasy. */
    private static final Material SICK_MATERIAL = resolveSickMaterial();

    private final GardenerFeature feature;
    private final Map<UUID, GardenerSession> sessions = new ConcurrentHashMap<>();
    private BukkitTask sicknessTask;
    private BukkitTask visualTask;

    public GardenerManager(GardenerFeature feature) { this.feature = feature; }

    public void start() {
        stop();
        sicknessTask = new BukkitRunnable(){ public void run(){ tickSickness(); }}.runTaskTimer(feature.plugin(), 100L, feature.configManager().sicknessIntervalTicks());
        visualTask = new BukkitRunnable(){ public void run(){ tickVisualsAndDeadPlants(); }}.runTaskTimer(feature.plugin(), 20L, 20L);
    }

    public void stop() {
        if (sicknessTask != null) sicknessTask.cancel();
        if (visualTask != null) visualTask.cancel();
        sicknessTask = null; visualTask = null;
        for (UUID id : new ArrayList<>(sessions.keySet())) cleanup(id);
        sessions.clear();
    }

    public Optional<GardenerSession> session(Player p) { return Optional.ofNullable(sessions.get(p.getUniqueId())); }
    public boolean isWorking(Player p) { return sessions.containsKey(p.getUniqueId()); }

    public void startJob(Player p) {
        if (isWorking(p)) { feature.texts().send(p, "already-active", "job", feature.displayName()); return; }
        if (!feature.plugin().activeJobs().tryStart(p, feature.id(), feature.displayName())) return;
        if (!feature.configManager().regionSet()) { feature.plugin().activeJobs().finish(p, feature.id()); feature.texts().send(p, "no-region"); return; }
        int free = 0; for (ItemStack item : p.getInventory().getStorageContents()) if (item == null || item.getType().isAir()) free++;
        if (free < 4) { feature.plugin().activeJobs().finish(p, feature.id()); feature.texts().send(p, "no-space", "slots", "4"); return; }
        sessions.put(p.getUniqueId(), new GardenerSession(p));
        startBossBar(p);
        p.getInventory().addItem(feature.items().createTool("watering-can"), feature.items().createTool("fertilizer"), feature.items().createTool("portable-lamp"), feature.items().createTool("sprayer"));
        feature.texts().send(p, "started", "job", feature.displayName());
    }

    public void endJob(Player p) {
        GardenerSession session = sessions.get(p.getUniqueId());
        if (session == null) { feature.texts().send(p, "no-active", "job", feature.displayName()); return; }
        double base = session.healed() * feature.configManager().rewardPerPlant();
        double bonus = feature.data().skillLevel(p, "higher_rates") * feature.config().getDouble("skills.higher_rates.payout-bonus-per-level", 0.12);
        double total = base * (1.0 + bonus);
        feature.plugin().economy().deposit(p, total);
        feature.data().addCompleted(p, session.healed(), total);
        int levelUps = feature.data().addXp(p, session.healed());
        feature.texts().send(p, "finished", "healed", String.valueOf(session.healed()), "pay", String.format(Locale.US, "%.2f", total));
        if (levelUps > 0) feature.texts().send(p, "level-up", "level", String.valueOf(feature.data().level(p)));
        cleanup(p.getUniqueId());
    }

    public void cancel(Player p) {
        if (!isWorking(p)) return;
        feature.texts().send(p, "cancelled");
        cleanup(p.getUniqueId());
    }

    private void cleanup(UUID id) {
        GardenerSession s = sessions.remove(id);
        Player p = feature.plugin().getServer().getPlayer(id);
        if (p != null) {
            if (s != null) s.plants().forEach(plant -> p.sendBlockChange(plant.location(), plant.originalMaterial().createBlockData()));
            p.sendActionBar("");
            removeTools(p);
        }
        feature.plugin().activeJobs().finish(id, feature.id());
    }

    private void removeTools(Player p) { for (int i=0;i<p.getInventory().getSize();i++) if (feature.items().isTool(p.getInventory().getItem(i))) p.getInventory().setItem(i, null); }

    private void startBossBar(Player player) {
        feature.plugin().bossBars().show(player, feature.id(), new JobBossBarProvider() {
            @Override
            public net.kyori.adventure.text.Component title(Player p, Duration elapsed) {
                GardenerSession session = sessions.get(p.getUniqueId());
                int healed = session == null ? 0 : session.healed();
                int sick = session == null ? 0 : session.sickCount();
                int killed = session == null ? 0 : session.killed();
                return BossBarUtil.text("§a§lOgrodnik §7| §fCzas: §a" + BossBarUtil.time(elapsed) + " §7| §fWyleczone: §a" + healed + " §7| §fChore: §e" + sick + " §7| §fUschnięte: §c" + killed);
            }

            @Override
            public float progress(Player p, Duration elapsed) {
                GardenerSession session = sessions.get(p.getUniqueId());
                if (session == null) return 0.0F;
                return (float) Math.min(1.0D, (double) session.healed() / Math.max(1, feature.configManager().maxSickPlants()));
            }

            @Override
            public BossBar.Color color() {
                return BossBar.Color.GREEN;
            }
        });
    }

    private void tickSickness() {
        for (GardenerSession session : sessions.values()) {
            Player p = session.player(); if (!p.isOnline()) continue;
            int can = Math.max(0, feature.configManager().maxSickPlants() - session.sickCount()); if (can <= 0) continue;
            List<Location> flowers = new ArrayList<>(feature.configManager().flowerBlocks()); Collections.shuffle(flowers);
            int limit = Math.min(can, feature.configManager().sickPerCycle());
            int added = 0;
            for (Location loc : flowers) {
                if (added >= limit) break;
                if (session.isSick(loc) || session.isExcluded(loc)) continue;
                SickPlant plant = new SickPlant(loc, loc.getBlock().getType()); session.addPlant(plant);
                p.sendBlockChange(loc, SICK_MATERIAL.createBlockData()); added++;
            }
        }
    }

    private void tickVisualsAndDeadPlants() {
        long now = System.currentTimeMillis();
        for (GardenerSession session : sessions.values()) {
            Player p = session.player(); if (!p.isOnline()) continue;
            for (SickPlant plant : new ArrayList<>(session.plants())) {
                if (plant.state() == SickPlant.State.DEAD) {
                    if (now >= plant.deadUntilMillis()) {
                        p.sendBlockChange(plant.location(), plant.originalMaterial().createBlockData());
                        session.removePlant(plant.location());
                    }
                    continue;
                }
                p.sendBlockChange(plant.location(), SICK_MATERIAL.createBlockData());
                Particle.DustOptions dust = switch (plant.state()) {
                    case SICK -> DUST_SICK;
                    case INSPECTING -> DUST_INSPECTING;
                    case DIAGNOSED -> DUST_DIAGNOSED;
                    case DEAD -> DUST_DEAD;
                };
                spawnDust(p, plant.location(), dust);
            }
        }
    }

    private void spawnDust(Player p, Location loc, Particle.DustOptions dust) {
        if (loc.getWorld() == null || !loc.getWorld().equals(p.getWorld()) || loc.distanceSquared(p.getLocation()) > 24 * 24) return;

        // Efekt jest w samej roślinie, mniej rozrzucony, ale liczniejszy i trochę większy.
        // Count nadal jest bezpieczny wydajnościowo, bo efekt widzi tylko pracujący gracz.
        p.spawnParticle(Particle.DUST, loc.getX() + 0.5D, loc.getY() + 0.34D, loc.getZ() + 0.5D,
                12, 0.24D, 0.18D, 0.24D, 0.0D, dust);
    }

    private static Material resolveSickMaterial() {
        try { return Material.valueOf("PALE_OAK_SAPLING"); }
        catch (IllegalArgumentException exception) { return Material.OAK_SAPLING; }
    }

    public void inspect(Player p, Location loc) {
        GardenerSession s = sessions.get(p.getUniqueId()); if (s == null) return;
        SickPlant plant = s.getPlant(loc);
        if (plant == null) { feature.sendWarning(p, "To nie jest chora roślina."); return; }
        if (plant.state() == SickPlant.State.DEAD) { refreshPlantVisual(p, plant); feature.sendWarning(p, "Ta roślina jest uschnięta. Poczekaj aż się odnowi."); return; }
        if (s.inspecting()) { refreshPlantVisual(p, plant); feature.sendWarning(p, "Już sprawdzasz roślinę."); return; }
        if (plant.inspected()) { refreshPlantVisual(p, plant); feature.send(p, "#03dffc" + plant.ailment().message()); return; }
        s.setInspecting(true); s.setInspectingKey(s.key(loc)); plant.setState(SickPlant.State.INSPECTING);
        p.sendBlockChange(loc, SICK_MATERIAL.createBlockData());
        feature.plugin().getServer().getScheduler().runTask(feature.plugin(), () -> p.sendBlockChange(loc, SICK_MATERIAL.createBlockData()));
        feature.send(p, "§eRozpoczęto inspekcję rośliny.");
        new BukkitRunnable() {
            int elapsed = 0;
            public void run() {
                if (!p.isOnline() || !isWorking(p)) { cancel(); return; }
                GardenerSession currentSession = sessions.get(p.getUniqueId());
                if (currentSession == null || currentSession.getPlant(loc) == null || currentSession.getPlant(loc).state() == SickPlant.State.DEAD) { cancel(); return; }
                p.sendBlockChange(loc, SICK_MATERIAL.createBlockData());
                p.sendActionBar(inspectionBar(elapsed, feature.configManager().inspectionDurationSeconds()));
                feature.configManager().playSound(p, "inspection-tick", Sound.BLOCK_NOTE_BLOCK_HAT, 0.25f, 1.8f);
                if (elapsed >= feature.configManager().inspectionDurationSeconds()) {
                    cancel();
                    GardenerSession cur = sessions.get(p.getUniqueId()); if (cur == null) return;
                    SickPlant current = cur.getPlant(loc); if (current == null || current.state() == SickPlant.State.DEAD) return;
                    current.setAilment(Ailment.random()); current.setState(SickPlant.State.DIAGNOSED);
                    cur.setInspecting(false); cur.setInspectingKey(null); p.sendActionBar("");
                    feature.send(p, "#03dffc" + current.ailment().message());
                    feature.configManager().playSound(p, "inspection-complete", Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.4f);
                    return;
                }
                elapsed++;
            }
        }.runTaskTimer(feature.plugin(), 0L, 20L);
    }

    private String inspectionBar(int elapsed, int total) {
        int segments = 12;
        double progress = Math.min(1.0D, Math.max(0.0D, (double) elapsed / Math.max(1, total)));
        int filled = (int) Math.round(progress * segments);
        StringBuilder bar = new StringBuilder("§eInspekcja §8[");
        for (int i = 0; i < segments; i++) {
            if (i < filled) bar.append(i < segments / 3 ? "§a" : (i < segments * 2 / 3 ? "§e" : "§b")).append("▌");
            else bar.append("§7▌");
        }
        bar.append("§8] §f").append(elapsed).append("§7/§f").append(total).append("s");
        return bar.toString();
    }

    public void useTool(Player p, Location loc, String toolId) {
        GardenerSession s = sessions.get(p.getUniqueId()); if (s == null) return;
        SickPlant plant = s.getPlant(loc);
        if (plant == null) { feature.sendWarning(p, "To nie jest chora roślina."); return; }
        if (plant.state() == SickPlant.State.DEAD) { refreshPlantVisual(p, plant); feature.sendWarning(p, "Ta roślina jest uschnięta. Poczekaj aż się odnowi."); return; }
        if (!plant.inspected()) { refreshPlantVisual(p, plant); feature.sendWarning(p, "Najpierw sprawdź roślinę pustą ręką."); return; }
        if (!plant.ailment().toolId().equals(toolId)) { killPlant(p, s, plant); return; }
        refreshPlantVisual(p, plant);
        feature.minigame().start(p, loc);
    }

    public void completeHealFromMinigame(Player p, Location loc) {
        GardenerSession s = sessions.get(p.getUniqueId()); if (s == null) return;
        SickPlant plant = s.getPlant(loc); if (plant == null || plant.state() == SickPlant.State.DEAD) return;
        s.removePlant(loc); s.addHealed(); p.sendBlockChange(loc, plant.originalMaterial().createBlockData());
        feature.sendSuccess(p, "Wyleczyłeś roślinę. Wyleczone: " + s.healed() + ".");
        p.playSound(p.getLocation(), Sound.BLOCK_COMPOSTER_FILL_SUCCESS, 1f, 1.2f);
    }

    public void failHealFromMinigame(Player p, Location loc) {
        GardenerSession s = sessions.get(p.getUniqueId()); if (s == null) return;
        SickPlant plant = s.getPlant(loc); if (plant == null || plant.state() == SickPlant.State.DEAD) return;
        killPlant(p, s, plant);
    }

    private void killPlant(Player p, GardenerSession s, SickPlant plant) {
        plant.setState(SickPlant.State.DEAD);
        plant.setDeadUntilMillis(System.currentTimeMillis() + feature.configManager().deadBushCooldownMillis());
        s.addKilled();
        refreshPlantVisual(p, plant);
        feature.sendWarning(p, "Uśmierciłeś/aś ją. Roślina odnowi się po kilku minutach.");
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 0.8f);
    }

    public boolean refreshPlantAt(Player p, Location loc) {
        GardenerSession s = sessions.get(p.getUniqueId());
        if (s == null) return false;
        SickPlant plant = s.getPlant(loc);
        if (plant == null) return false;
        refreshPlantVisual(p, plant);
        return true;
    }

    private void refreshPlantVisual(Player p, SickPlant plant) {
        Material material = plant.state() == SickPlant.State.DEAD ? Material.DEAD_BUSH : SICK_MATERIAL;
        p.sendBlockChange(plant.location(), material.createBlockData());
        feature.plugin().getServer().getScheduler().runTask(feature.plugin(), () -> {
            if (p.isOnline() && isWorking(p)) p.sendBlockChange(plant.location(), material.createBlockData());
        });
    }

    public void upgradeSkill(Player p, String skillId) {
        String base = "skills." + skillId; if (!feature.config().contains(base)) return;
        int req = feature.config().getInt(base + ".required-player-level", 0);
        if (feature.data().level(p) < req) { feature.texts().send(p, "skill-locked", "level", String.valueOf(req)); return; }
        int cur = feature.data().skillLevel(p, skillId), max = feature.config().getInt(base + ".max-level", 1); if (cur >= max) { feature.texts().send(p, "skill-max"); return; }
        int cost = feature.config().getInt(base + ".cost-per-level." + (cur+1), 1); if (feature.data().points(p) < cost) { feature.texts().send(p, "skill-no-points", "cost", String.valueOf(cost)); return; }
        feature.data().setPoints(p, feature.data().points(p)-cost); feature.data().setSkillLevel(p, skillId, cur+1); feature.texts().send(p, "skill-upgraded", "skill", feature.config().getString("skills." + skillId + ".name", skillId), "level", String.valueOf(cur + 1));
    }
}
