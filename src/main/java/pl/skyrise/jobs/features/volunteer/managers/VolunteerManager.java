package pl.skyrise.jobs.features.volunteer.managers;

import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import pl.skyrise.jobs.core.bossbar.BossBarUtil;
import pl.skyrise.jobs.core.bossbar.JobBossBarProvider;
import pl.skyrise.jobs.features.volunteer.VolunteerFeature;
import pl.skyrise.jobs.features.volunteer.model.AnimalDefinition;
import pl.skyrise.jobs.features.volunteer.model.VolunteerSession;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class VolunteerManager {

    public static final String WORK_ANIMAL_METADATA = "skyrisejobs-volunteer-animal";
    public static final String WORK_ANIMAL_OWNER_METADATA = "skyrisejobs-volunteer-owner";

    private final VolunteerFeature feature;
    private final Map<UUID, VolunteerSession> sessions = new ConcurrentHashMap<>();
    private final Random random = new Random();
    private BukkitTask monitorTask;

    public VolunteerManager(VolunteerFeature feature) {
        this.feature = feature;
    }

    public void start() {
        stop();
        monitorTask = new BukkitRunnable() {
            @Override
            public void run() {
                tickSessions();
            }
        }.runTaskTimer(feature.plugin(), feature.configManager().monitorInterval(), feature.configManager().monitorInterval());
    }

    public void stop() {
        if (monitorTask != null) monitorTask.cancel();
        monitorTask = null;
        for (UUID uuid : new ArrayList<>(sessions.keySet())) cleanup(uuid, false);
        sessions.clear();
    }

    public Optional<VolunteerSession> session(Player player) {
        return Optional.ofNullable(sessions.get(player.getUniqueId()));
    }

    public boolean isWorkAnimal(LivingEntity entity) {
        return entity.hasMetadata(WORK_ANIMAL_METADATA);
    }

    public UUID ownerOf(LivingEntity entity) {
        if (!entity.hasMetadata(WORK_ANIMAL_OWNER_METADATA)) return null;
        try {
            return UUID.fromString(entity.getMetadata(WORK_ANIMAL_OWNER_METADATA).getFirst().asString());
        } catch (Exception ignored) {
            return null;
        }
    }

    public void addAnimal(Player player, AnimalDefinition definition) {
        if (feature.data().level(player) < definition.requiredLevel()) {
            feature.sendWarning(player, "Potrzebujesz poziomu pracy " + definition.requiredLevel() + ", aby wyprowadzać to zwierzę.");
            return;
        }
        if (!feature.data().unlocked(player, definition.id(), definition.unlockCostPu())) {
            tryUnlockAnimal(player, definition);
            return;
        }

        if (!feature.plugin().activeJobs().tryStart(player, feature.id(), feature.displayName())) return;
        VolunteerSession session = sessions.computeIfAbsent(player.getUniqueId(), uuid -> new VolunteerSession(uuid, startLocationFor(player)));
        if (session.completed()) {
            feature.texts().send(player, "already-active");
            return;
        }
        if (session.hasAnimal(definition.id())) {
            feature.sendWarning(player, "Nie możesz wyprowadzać dwóch takich samych zwierząt.");
            return;
        }
        int maxAnimals = feature.configManager().maxAnimalsFor(player);
        if (session.animals().size() >= maxAnimals) {
            feature.sendWarning(player, "Na Twoim poziomie pracy możesz wyprowadzać maksymalnie " + maxAnimals + " zwierzęta naraz.");
            return;
        }

        int beforeAnimals = session.animals().size();
        LivingEntity entity = spawnAnimal(player, definition);
        session.addAnimal(definition.id(), entity);
        if (beforeAnimals == 0) startBossBar(player);
        applySpeed(player);
        feature.configManager().playSound(player, "animal-added", Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
        if (beforeAnimals == 0) feature.texts().send(player, "started", "job", feature.displayName());
        else feature.texts().send(player, "animal-joined", "animal", definition.name());
    }

    public void tryUnlockAnimal(Player player, AnimalDefinition definition) {
        if (feature.data().level(player) < definition.requiredLevel()) {
            feature.sendWarning(player, "Potrzebujesz poziomu pracy " + definition.requiredLevel() + ", aby odblokować to zwierzę.");
            return;
        }
        int cost = definition.unlockCostPu();
        if (cost <= 0) return;
        int points = feature.data().points(player);
        if (points < cost) {
            feature.sendWarning(player, "Zwierzę " + definition.name() + " kosztuje " + cost + " punktów. Masz: " + points + ".");
            return;
        }
        feature.data().setPoints(player, points - cost);
        feature.data().unlock(player, definition.id());
        feature.sendSuccess(player, "Odblokowano zwierzę: §f" + definition.name() + "§a.");
    }

    public void upgradeSkill(Player player, String skillId) {
        String base = "skills." + skillId;
        if (!feature.config().contains(base)) {
            feature.texts().send(player, "skill-unknown");
            return;
        }
        int current = feature.data().skillLevel(player, skillId);
        int max = feature.config().getInt(base + ".max-level", 1);
        int requiredPlayerLevel = feature.config().getInt(base + ".required-player-level", 1);
        if (feature.data().level(player) < requiredPlayerLevel) {
            feature.texts().send(player, "skill-locked", "level", String.valueOf(requiredPlayerLevel));
            return;
        }
        if (current >= max) {
            feature.texts().send(player, "skill-max");
            return;
        }
        int next = current + 1;
        int cost = feature.config().getInt(base + ".cost-per-level." + next, 1);
        int points = feature.data().points(player);
        if (points < cost) {
            feature.texts().send(player, "skill-no-points", "cost", String.valueOf(cost), "points", String.valueOf(points));
            return;
        }
        feature.data().setPoints(player, points - cost);
        feature.data().setSkillLevel(player, skillId, next);
        applySpeed(player);
        feature.configManager().playSound(player, "skill-point", Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.8f);
        feature.texts().send(player, "skill-upgraded", "skill", feature.config().getString(base + ".name", skillId), "level", String.valueOf(next));
    }

    public void abandon(Player player, boolean penalty) {
        if (!sessions.containsKey(player.getUniqueId())) return;
        feature.texts().send(player, "cancelled");
        cleanup(player.getUniqueId(), true);
    }

    public void finishWalk(Player player) {
        VolunteerSession session = sessions.get(player.getUniqueId());
        if (session == null) {
            feature.texts().send(player, "no-active");
            return;
        }
        if (!session.readyToComplete()) {
            feature.sendWarning(player, "Spacer nie jest jeszcze gotowy do zakończenia. Oddal się od szefa, przejdź uczciwy dystans i wróć.");
            return;
        }
        if (!player.getWorld().equals(session.startLocation().getWorld())
                || player.getLocation().distance(session.startLocation()) > feature.configManager().returnRadius()) {
            feature.sendWarning(player, "Wróć do szefa pracy, aby zakończyć spacer.");
            return;
        }
        complete(player, session);
    }

    public void handleAnimalDeath(LivingEntity entity) {
        UUID ownerId = ownerOf(entity);
        if (ownerId == null) return;
        Player player = feature.plugin().getServer().getPlayer(ownerId);
        if (player != null) applyPenalty(player, feature.configManager().deathPenalty(), "Zwierzę zginęło podczas spaceru.");
        cleanup(ownerId, true);
    }

    public void resetAllProgress(Player player) {
        cleanup(player.getUniqueId(), true);
        feature.data().resetPlayer(player);
        feature.texts().send(player, "reset", "job", feature.displayName());
    }

    private Location startLocationFor(Player player) {
        Location npc = feature.configManager().npcLocation();
        return npc != null ? npc : player.getLocation();
    }

    private void startBossBar(Player player) {
        feature.plugin().bossBars().show(player, feature.id(), new JobBossBarProvider() {
            @Override
            public net.kyori.adventure.text.Component title(Player p, Duration elapsed) {
                VolunteerSession session = sessions.get(p.getUniqueId());
                int animals = session == null ? 0 : session.animals().size();
                int maxAnimals = feature.configManager().maxAnimalsFor(p);
                int distance = session == null ? 0 : (int) Math.round(session.walkedDistance());
                return BossBarUtil.text("§x§F§F§B§3§4§7§lWolontariusz §7| §fCzas: §e" + BossBarUtil.time(elapsed) + " §7| §fZwierzęta: §e" + animals + "§7/§e" + maxAnimals + " §7| §fDystans: §a" + distance + "m");
            }

            @Override
            public float progress(Player p, Duration elapsed) {
                VolunteerSession session = sessions.get(p.getUniqueId());
                if (session == null) return 0.0F;
                return (float) Math.min(1.0D, session.walkedDistance() / Math.max(1.0D, feature.configManager().minimumEffectiveDistance()));
            }

            @Override
            public BossBar.Color color() {
                return BossBar.Color.YELLOW;
            }
        });
    }

    private LivingEntity spawnAnimal(Player player, AnimalDefinition definition) {
        Location spawn = findSafeSpawn(player);
        LivingEntity entity = (LivingEntity) player.getWorld().spawnEntity(spawn, definition.entityType());
        entity.setCustomName("§e" + randomAnimalName(definition) + " §7(" + definition.name() + ")");
        entity.setCustomNameVisible(true);
        entity.setRemoveWhenFarAway(false);
        entity.setCanPickupItems(false);
        entity.setMetadata(WORK_ANIMAL_METADATA, new FixedMetadataValue(feature.plugin(), definition.id()));
        entity.setMetadata(WORK_ANIMAL_OWNER_METADATA, new FixedMetadataValue(feature.plugin(), player.getUniqueId().toString()));
        if (entity instanceof Ageable ageable) ageable.setAdult();
        try {
            var attribute = entity.getAttribute(Attribute.MOVEMENT_SPEED);
            if (attribute != null) attribute.setBaseValue(attribute.getBaseValue() * 1.15D);
        } catch (Exception ignored) {
        }
        entity.setLeashHolder(player);
        return entity;
    }

    private String randomAnimalName(AnimalDefinition definition) {
        if (definition.randomNames() == null || definition.randomNames().isEmpty()) return definition.name();
        return definition.randomNames().get(random.nextInt(definition.randomNames().size()));
    }

    private Location findSafeSpawn(Player player) {
        Location base = player.getLocation();
        for (int radius = 2; radius <= 6; radius++) {
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    Location candidate = base.clone().add(x, 0, z);
                    candidate.setY(player.getWorld().getHighestBlockYAt(candidate) + 1.0D);
                    if (isSafe(candidate)) return candidate.add(0.5D, 0.0D, 0.5D);
                }
            }
        }
        Location fallback = base.clone().add(0, 1.0D, 0);
        return fallback;
    }

    private boolean isSafe(Location location) {
        if (location.getWorld() == null) return false;
        var feet = location.getBlock();
        var head = location.clone().add(0, 1, 0).getBlock();
        var below = location.clone().add(0, -1, 0).getBlock();
        return below.getType().isSolid() && feet.isPassable() && head.isPassable();
    }

    private void tickSessions() {
        for (UUID uuid : new ArrayList<>(sessions.keySet())) {
            Player player = feature.plugin().getServer().getPlayer(uuid);
            VolunteerSession session = sessions.get(uuid);
            if (player == null || !player.isOnline()) {
                cleanup(uuid, true);
                continue;
            }
            if (session == null) continue;
            if (session.animals().values().stream().anyMatch(entity -> entity == null || entity.isDead() || !entity.isValid())) {
                applyPenalty(player, feature.configManager().deathPenalty(), "Jedno ze zwierząt zniknęło albo zginęło.");
                cleanup(uuid, true);
                continue;
            }
            if (tooFar(player, session)) {
                applyPenalty(player, feature.configManager().abandonPenalty(), "Oddaliłeś się za daleko od zwierząt.");
                cleanup(uuid, true);
                continue;
            }
            checkFreeWalkProgress(player, session);
        }
    }

    private boolean tooFar(Player player, VolunteerSession session) {
        double max = feature.configManager().maxDistanceFromAnimal();
        double maxSquared = max * max;

        Location playerLocation = player.getLocation();
        Location animalLocation = new Location(playerLocation.getWorld(), 0.0D, 0.0D, 0.0D);

        for (LivingEntity entity : session.animals().values()) {
            if (!entity.getWorld().equals(playerLocation.getWorld())) return true;
            entity.getLocation(animalLocation);
            if (animalLocation.distanceSquared(playerLocation) > maxSquared) return true;
            if (entity.getLeashHolder() == null) entity.setLeashHolder(player);
        }
        return false;
    }

    private void checkFreeWalkProgress(Player player, VolunteerSession session) {
        if (isSuspiciousMovementMode(player)) {
            warnSpeed(player, session);
            return;
        }

        double credited = session.recordMovement(player.getLocation(), feature.configManager().minStepDistance(), feature.configManager().maxStepDistance());
        if (credited < 0.0D) {
            warnSpeed(player, session);
            return;
        }
        if (credited > 0.0D) maybeGiveSkillPoint(player, session);

        if (!session.leftStartArea()
                && player.getWorld().equals(session.startLocation().getWorld())
                && player.getLocation().distance(session.startLocation()) >= feature.configManager().minimumLeaveDistance()) {
            session.setLeftStartArea(true);
            feature.send(player, "Oddaliłeś się od startu. Kontynuuj spacer i wróć do szefa po ukończeniu trasy.");
        }

        if (!session.readyToComplete()
                && session.leftStartArea()
                && session.walkedDistance() >= feature.configManager().minimumEffectiveDistance()
                && player.getWorld().equals(session.startLocation().getWorld())
                && player.getLocation().distance(session.startLocation()) <= feature.configManager().returnRadius()) {
            session.setReadyToComplete(true);
            feature.configManager().playSound(player, "checkpoint", Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.6f);
            feature.sendSuccess(player, "Spacer gotowy do zakończenia. Kliknij szefa pracy i wybierz zakończenie spaceru.");
        }
    }

    private boolean isSuspiciousMovementMode(Player player) {
        return player.isFlying() || player.isGliding() || player.isInsideVehicle();
    }

    private void warnSpeed(Player player, VolunteerSession session) {
        if (!session.canWarnSpeedNow(System.currentTimeMillis())) return;
        feature.sendWarning(player, "Zwolnij! Zwierzak nie nadąża.");
    }

    private void maybeGiveSkillPoint(Player player, VolunteerSession session) {
        if (random.nextDouble() > feature.configManager().skillPointChance(session.walkedDistance())) return;
        session.addPendingSkillPoint();
        feature.configManager().playSound(player, "skill-point", Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.8f);
        feature.sendSuccess(player, "Zdobyłeś punkt umiejętności. Zostanie dodany po zakończeniu spaceru.");
    }

    private void complete(Player player, VolunteerSession session) {
        session.setCompleted(true);
        double total = calculatePayout(player, session);
        feature.plugin().economy().deposit(player, total);
        if (session.pendingSkillPoints() > 0) feature.data().addPoints(player, session.pendingSkillPoints());
        feature.data().addCompleted(player, total);
        int gainedLevels = feature.data().addXp(player, 1);
        feature.configManager().playSound(player, "complete", Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
        feature.texts().send(player, "finished", "pay", String.format(Locale.US, "%.2f", total));
        if (gainedLevels > 0) feature.texts().send(player, "level-up", "level", String.valueOf(feature.data().level(player)));
        cleanup(player.getUniqueId(), true);
    }

    private double calculatePayout(Player player, VolunteerSession session) {
        double base = feature.configManager().payForDistance(session.walkedDistance());
        double skillBonus = feature.data().skillLevel(player, "better_pay") * feature.config().getDouble("skills.better_pay.payout-bonus-per-level", 0.08D);
        double total = 0.0D;
        Map<String, AnimalDefinition> animals = feature.configManager().animals();
        for (String animalId : session.animals().keySet()) {
            AnimalDefinition definition = animals.get(animalId);
            if (definition != null) total += base * definition.multiplier();
        }
        return Math.max(0.0D, total * (1.0D + skillBonus));
    }

    private void applyPenalty(Player player, double basePenalty, String reason) {
        double reduction = feature.data().skillLevel(player, "lower_penalty") * feature.config().getDouble("skills.lower_penalty.penalty-reduction-per-level", 0.20D);
        double penalty = Math.max(0.0D, basePenalty * (1.0D - reduction));
        feature.plugin().economy().withdraw(player, penalty);
        feature.configManager().playSound(player, "penalty", Sound.ENTITY_VILLAGER_NO, 1f, 0.7f);
        feature.sendWarning(player, reason + " Kara: §e$" + String.format(Locale.US, "%.2f", penalty) + "§c.");
    }

    private void cleanup(UUID playerId, boolean removeAnimals) {
        VolunteerSession session = sessions.remove(playerId);
        Player player = feature.plugin().getServer().getPlayer(playerId);
        if (session != null && removeAnimals) {
            for (LivingEntity entity : session.animals().values()) {
                if (entity != null && !entity.isDead()) entity.remove();
            }
        }
        feature.plugin().activeJobs().finish(playerId, feature.id());
        if (player != null) player.setWalkSpeed(0.2f);
    }

    private void applySpeed(Player player) {
        if (!feature.config().getBoolean("settings.apply-speed-skill", true)) return;
        int level = feature.data().skillLevel(player, "faster_walk");
        double perLevel = feature.config().getDouble("skills.faster_walk.speed-bonus-per-level", 0.025D);
        float speed = (float) Math.min(0.32D, 0.2D + level * perLevel);
        player.setWalkSpeed(speed);
    }
}
