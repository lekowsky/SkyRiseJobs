package pl.skyrise.jobs.features.streetview.managers;

import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import pl.skyrise.jobs.core.bossbar.BossBarUtil;
import pl.skyrise.jobs.core.bossbar.JobBossBarProvider;
import pl.skyrise.jobs.features.streetview.StreetViewFeature;
import pl.skyrise.jobs.features.streetview.StreetViewSession;
import pl.skyrise.jobs.features.streetview.model.Route;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class StreetViewWorkManager {

    /** Tick pracy co 0.5 s. */
    private static final int TICK_INTERVAL = 10;
    /** Przelicznik prędkości MTVehicles (bloki/s) na km/h. */
    private static final double BLOCKS_PER_SECOND_TO_KMH = 3.6D;
    private static final String VEHICLE_UTILS = "nl.mtvehicles.core.infrastructure.vehicle.VehicleUtils";

    private static final Particle.DustOptions PATH_DUST = new Particle.DustOptions(Color.fromRGB(80, 220, 255), 0.9F);
    private static final Particle.DustOptions OFF_ROUTE_DUST = new Particle.DustOptions(Color.RED, 1.0F);

    // Refleksja MTVehicles - szukana raz, potem tylko invoke().
    private static boolean vehicleReflectionChecked;
    private static Method getDrivenVehicleMethod;
    private static final Map<Class<?>, Method> SPEED_METHODS = new HashMap<>(2);

    private final StreetViewFeature feature;
    private final Map<UUID, StreetViewSession> sessions = new ConcurrentHashMap<>();
    private BukkitTask task;
    private BukkitTask calibrationTask;
    private Settings settings;

    /**
     * Zrzut ustawień z configu. Odświeżany przy starcie i reloadzie,
     * dzięki czemu tick nie parsuje YAML-a przy każdym odczycie.
     */
    private record Settings(double minSpeed, double maxSpeed, int durationTicks, int graceTicks,
                            double qualityPenalty, double missPenalty, int requiredHits,
                            double basePay, double deposit, double targetRadius,
                            double offRoutePenalty, double wrongWayPenalty, double timeoutPenalty,
                            double coverageWeight, int offRouteAbortTicks,
                            boolean showPathParticles, int pathParticleDistance, boolean calibrationBefore, int minScans,
                            int calibrationPointerTicks, int travelTimeTicks, int travelWarningTicks) {
        int graceSeconds() { return graceTicks / 20; }
    }

    public StreetViewWorkManager(StreetViewFeature feature) {
        this.feature = feature;
        reloadSettings();
    }

    public void reloadSettings() {
        StreetViewConfig config = feature.configManager();
        this.settings = new Settings(
                config.scanMinSpeed(),
                config.scanMaxSpeed(),
                config.scanDurationTicks(),
                config.scanGraceTicks(),
                config.scanQualityPenalty(),
                config.calibrationMissPenalty(),
                config.calibrationRequiredHits(),
                config.basePay(),
                config.deposit(),
                config.targetRadius(),
                config.offRoutePenalty(),
                config.wrongWayPenalty(),
                config.timeoutPenalty(),
                config.coverageWeight(),
                config.offRouteAbortTicks(),
                config.showPathParticles(),
                config.pathParticleDistance(),
                config.calibrationBefore(),
                config.minScans(),
                config.calibrationPointerTicks(),
                config.travelTimeTicks(),
                config.travelWarningTicks());
    }

    public boolean isWorking(Player player) { return sessions.containsKey(player.getUniqueId()); }
    public StreetViewSession session(Player player) { return sessions.get(player.getUniqueId()); }

    public void startTask() {
        stopTask();
        task = new BukkitRunnable() { @Override public void run() { tick(); } }.runTaskTimer(feature.plugin(), 0L, TICK_INTERVAL);
        // Kalibracja ma własne zadanie, żeby kursor mógł chodzić szybciej niż co 0.5 s.
        calibrationTask = new BukkitRunnable() {
            @Override public void run() { tickCalibrationTask(); }
        }.runTaskTimer(feature.plugin(), 0L, Math.max(1, settings.calibrationPointerTicks()));
    }

    public void stopTask() {
        if (task != null) task.cancel();
        if (calibrationTask != null) calibrationTask.cancel();
        task = null;
        calibrationTask = null;
    }

    /** Przesuwa kursor kalibracji wszystkim graczom będącym na tym etapie. */
    private void tickCalibrationTask() {
        if (sessions.isEmpty()) return;
        for (Map.Entry<UUID, StreetViewSession> entry : sessions.entrySet()) {
            if (entry.getValue().stage() != StreetViewSession.Stage.CALIBRATION) continue;
            Player player = feature.plugin().getServer().getPlayer(entry.getKey());
            if (player != null && player.isOnline()) tickCalibration(player, entry.getValue());
        }
    }

    // ---------------- START ----------------

    public void start(Player player) {
        if (isWorking(player)) { feature.texts().send(player, "already-active", "job", feature.displayName()); return; }

        Route route = feature.configManager().randomRoute();
        Location target = route != null ? route.start() : feature.configManager().randomJobPoint();
        if (target == null) {
            feature.texts().send(player, "no-target", "job", feature.displayName());
            return;
        }

        double deposit = settings.deposit();
        if (!feature.plugin().economy().canAfford(player, deposit)) {
            feature.texts().send(player, "deposit-missing", "required", money(deposit),
                    "balance", money(feature.plugin().economy().balance(player)));
            return;
        }
        if (!feature.plugin().activeJobs().tryStart(player, feature.id(), feature.displayName(), false)) return;
        if (!feature.plugin().economy().withdraw(player, deposit)) {
            feature.plugin().activeJobs().finish(player, feature.id());
            feature.texts().send(player, "deposit-failed");
            return;
        }

        StreetViewSession session = new StreetViewSession(player.getUniqueId(), target);
        if (route != null) {
            session.route(route);
            session.stage(StreetViewSession.Stage.DRIVING_TO_START);
        } else {
            session.stage(StreetViewSession.Stage.DRIVING_TO_POINT);
        }
        applySkills(player, session);
        sessions.put(player.getUniqueId(), session);
        startBossBar(player);

        String rentalId = feature.plugin().getConfig().getString("vehicles.job-rentals." + feature.id(), "");
        Location spawn = feature.configManager().vehicleSpawnLocation();
        if (spawn == null) spawn = player.getLocation().clone().add(player.getLocation().getDirection().normalize().multiply(2.0));
        spawn = safeSpawn(spawn);
        boolean rented = rentalId != null && !rentalId.isBlank() && feature.plugin().vehicles().rent(player, rentalId, spawn, true, true);

        if (route != null) {
            feature.plugin().gps().start(player, route.start(), "Do celu", true);
        } else {
            feature.plugin().gps().start(player, target, "Do celu", true);
        }

        if (rented && deposit > 0) feature.texts().send(player, "started-with-car-deposit", "job", feature.displayName(), "amount", money(deposit));
        else if (rented) feature.texts().send(player, "started-with-car", "job", feature.displayName());
        else if (deposit > 0) feature.texts().send(player, "started-deposit", "job", feature.displayName(), "amount", money(deposit));
        else feature.texts().send(player, "started", "job", feature.displayName());

        if (settings.travelTimeTicks() > 0) {
            feature.texts().send(player, "travel-time", "time", feature.configManager().travelTimeText());
        }
    }

    /** Zrzut ulepszeń gracza do sesji - dzięki temu tick nie czyta danych gracza. */
    private void applySkills(Player player, StreetViewSession session) {
        StreetViewConfig config = feature.configManager();
        int stabilization = feature.data().skillLevel(player, "stabilizacja");
        int cruise = feature.data().skillLevel(player, "tempomat");
        int focus = feature.data().skillLevel(player, "ostrosc");

        double reduction = Math.min(0.9D, stabilization * config.skillValue("stabilizacja", "penalty-reduction-per-level", 0.20D));
        double speedBonus = cruise * config.skillValue("tempomat", "speed-bonus-per-level", 3.0D);
        int greenHalf = Math.min(3, focus);
        int hitReduction = focus >= 2 ? config.skillIntValue("ostrosc", "required-hits-reduction", 1) : 0;

        session.applySkills(1.0D - reduction, speedBonus, greenHalf, hitReduction);
    }

    // ---------------- TICK ----------------

    private void tick() {
        if (sessions.isEmpty()) return;
        Iterator<Map.Entry<UUID, StreetViewSession>> iterator = sessions.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, StreetViewSession> entry = iterator.next();
            Player player = feature.plugin().getServer().getPlayer(entry.getKey());
            if (player == null || !player.isOnline()) { iterator.remove(); continue; }
            try {
                switch (entry.getValue().stage()) {
                    case DRIVING_TO_START, DRIVING_TO_POINT -> tickTravel(player, entry.getValue());
                    case SCANNING -> tickScanning(player, entry.getValue());
                    // CALIBRATION obsługuje osobne, szybsze zadanie (calibrationTask).
                    case CALIBRATION -> {}
                    case RETURNING -> {}
                }
            } catch (Throwable throwable) {
                // Pojedynczy błąd nie może co tick wywalać zadania i blokować zlecenia.
                feature.plugin().getLogger().warning("[streetview] Błąd w ticku zlecenia (" + player.getName() + "): " + throwable.getMessage());
                endSession(player);
                feature.texts().send(player, "error", "job", feature.displayName());
            }
        }
    }

    /**
     * Dojazd do celu: pilnujemy limitu czasu. Po jego przekroczeniu zlecenie jest anulowane.
     */
    private void tickTravel(Player player, StreetViewSession session) {
        if (settings.travelTimeTicks() > 0) {
            session.addTravelTicks(TICK_INTERVAL);

            // Jednorazowe ostrzeżenie przed końcem limitu (żeby gracz wiedział, że musi przyspieszyć).
            int warningTicks = settings.travelWarningTicks();
            if (warningTicks > 0 && !session.travelWarned() && session.travelTicks() + warningTicks >= settings.travelTimeTicks()) {
                session.travelWarned(true);
                feature.texts().send(player, "travel-warning", "time", String.valueOf(warningTicks / 20));
            }

            if (session.travelTicks() >= settings.travelTimeTicks()) {
                endAtBoss(player, "travel-expired");
                return;
            }
        }
        if (session.stage() == StreetViewSession.Stage.DRIVING_TO_START) tickDrivingToStart(player, session);
        else tickDriving(player, session);
    }

    private void tickDrivingToStart(Player player, StreetViewSession session) {
        Route route = session.route();
        if (route == null || route.start() == null || route.start().getWorld() == null) return;
        if (!player.getWorld().equals(route.start().getWorld())) return;

        if (player.getLocation().distance(route.start()) <= route.checkpointRadius()) {
            session.resetScan();
            session.resetRouteProgress();
            onArriveAtTarget(player, session);
        }
    }

    private void tickDriving(Player player, StreetViewSession session) {
        Location target = session.target();
        if (target == null || target.getWorld() == null) return;
        if (!player.getWorld().equals(target.getWorld())) return;
        if (player.getLocation().distance(target) > settings.targetRadius()) return;

        session.resetScan();
        onArriveAtTarget(player, session);
    }

    /**
     * Po dojechaniu do celu: domyślnie najpierw kalibracja (ustawiasz kamerę, potem jedziesz),
     * a po przejeździe automatyczny zapis zdjęcia. Stary wariant: calibration.mode: after.
     */
    private void onArriveAtTarget(Player player, StreetViewSession session) {
        if (settings.calibrationBefore()) enterCalibration(player, session);
        else startMeasurementPass(player, session);
    }

    private void enterCalibration(Player player, StreetViewSession session) {
        session.stage(StreetViewSession.Stage.CALIBRATION);
        session.resetCalibration();
        feature.plugin().gps().stop(player, false);
        feature.texts().send(player, "calibrate-hint", "required",
                String.valueOf(session.effectiveRequiredHits(settings.requiredHits())));
    }

    private void startMeasurementPass(Player player, StreetViewSession session) {
        session.stage(StreetViewSession.Stage.SCANNING);
        session.resetScan();
        feature.plugin().gps().stop(player, false);

        double min = settings.minSpeed() - session.speedBonus();
        double max = settings.maxSpeed() + session.speedBonus();
        String range = rangeText(min, max);

        feature.texts().send(player, "drive-hint", "min", String.valueOf(Math.round(min)), "max", String.valueOf(Math.round(max)),
                "grace", String.valueOf(settings.graceSeconds()));
    }

    private void tickScanning(Player player, StreetViewSession session) {
        double speed = currentVehicleSpeed(player);
        double min = settings.minSpeed() - session.speedBonus();
        double max = settings.maxSpeed() + session.speedBonus();
        String range = rangeText(min, max);

        int graceTicks = settings.graceTicks();
        if (session.scanWarmupTicks() < graceTicks) {
            session.addScanWarmupTicks(TICK_INTERVAL);
            int warmupLeft = (int) Math.ceil(Math.max(0, graceTicks - session.scanWarmupTicks()) / 20.0D);
            player.sendActionBar("§ePrzygotowanie do skanu §7| §fRozpędź się do §e" + range + " km/h §7| §fStart za: §e" + warmupLeft
                    + "s §7| §fTeraz: §e" + Math.round(speed) + " km/h §7| §aBez utraty jakości");
            return;
        }

        if (session.hasRoute()) tickRouteScan(player, session, speed, min, max, range);
        else tickPointScan(player, session, speed, min, max, range);

        // Przejazd mógł się właśnie zakończyć (meta trasy albo przerwanie poza trasą).
        if (session.stage() != StreetViewSession.Stage.SCANNING) return;

        session.addScanTicks(TICK_INTERVAL);

        if (session.scanTicks() >= settings.durationTicks()) {
            boolean routeMode = session.hasRoute();
            if (routeMode) session.reduceQuality(settings.timeoutPenalty() * session.penaltyMultiplier());
            finishScan(player, session, routeMode);
        }
    }

    /** Przejazd po trasie: prędkość + trzymanie się osi + kierunek + checkpointy. */
    private void tickRouteScan(Player player, StreetViewSession session, double speed, double min, double max, String range) {
        Route route = session.route();
        Location position = player.getLocation();
        int hint = Math.max(0, session.nextCheckpoint() - 1);

        Route.Hit hit = route.closest(position, hint);
        boolean offRoute = hit.distance() > route.corridorWidth();
        boolean wrongWay = isWrongWay(player, route, hit.segmentIndex(), session);

        double penalty = 0.0D;
        if (speed < min || speed > max) penalty += settings.qualityPenalty();
        if (offRoute) {
            penalty += settings.offRoutePenalty();
            session.addOffRouteTicks(TICK_INTERVAL);
        } else {
            session.resetOffRouteTicks();
        }
        if (wrongWay) penalty += settings.wrongWayPenalty();
        if (penalty > 0.0D) session.reduceQuality(penalty * session.penaltyMultiplier());

        String status;
        if (wrongWay) status = "§c⚠ Jedziesz pod prąd - zawróć";
        else if (offRoute) status = "§c⚠ Zjechałeś z trasy §7| §fWróć na oś: §c" + Math.round(hit.distance()) + "m";
        else if (speed < min || speed > max) status = "§c⚠ " + speedWarning(speed, min, max);
        else status = "§aSkanowanie";

        int qualityPercent = (int) Math.round(session.quality() * 100);
        int coveragePercent = (int) Math.round(session.coverage() * 100);
        player.sendActionBar(status + " §7| §fWymagane: §e" + range + " km/h §7| §fTeraz: §e" + Math.round(speed)
                + " km/h §7| §fPokrycie: §e" + coveragePercent + "% §7| §fJakość: §e" + qualityPercent + "%");

        if (settings.showPathParticles()) drawPath(player, route, hit, offRoute);

        // Zaliczanie checkpointów (odporne na zgubienie punktu).
        if (hit.segmentIndex() > hint) {
            session.addMissedCheckpoints(hit.segmentIndex() - hint - 1);
            session.nextCheckpoint(hit.segmentIndex() + 1);
            onCheckpointReached(player, session);
        } else {
            Location next = route.checkpoint(Math.min(session.nextCheckpoint(), route.checkpointCount() - 1));
            if (next != null && next.getWorld() != null && position.getWorld().equals(next.getWorld())
                    && position.distance(next) <= route.checkpointRadius()) {
                session.nextCheckpoint(session.nextCheckpoint() + 1);
                onCheckpointReached(player, session);
            }
        }

        // Zabezpieczenie: gracz dojechał na koniec ostatniego odcinka - to meta,
        // nawet jeśli ostatni checkpoint został przegapiony przy dużej prędkości.
        if (session.stage() == StreetViewSession.Stage.SCANNING
                && hit.segmentIndex() == route.segmentCount() - 1
                && hit.t() >= 0.97D
                && session.nextCheckpoint() < route.checkpointCount()) {
            session.addMissedCheckpoints(route.checkpointCount() - 1 - session.nextCheckpoint());
            session.nextCheckpoint(route.checkpointCount());
            finishScan(player, session, false);
            return;
        }

        int abortTicks = settings.offRouteAbortTicks();
        if (abortTicks > 0 && session.offRouteTicks() >= abortTicks) {
            feature.texts().send(player, "off-route-abort");
            finishScan(player, session, false);
        }
    }

    /** Stary tryb punktów - skan trwa ustalony czas, liczy się tylko prędkość. */
    private void tickPointScan(Player player, StreetViewSession session, double speed, double min, double max, String range) {
        int remainingSeconds = remainingScanSeconds(session);
        if (speed < min || speed > max) {
            session.reduceQuality(settings.qualityPenalty() * session.penaltyMultiplier());
            player.sendActionBar("§c⚠ " + speedWarning(speed, min, max) + " §7| §fWymagane: §e" + range + " km/h §7| §fTeraz: §c"
                    + Math.round(speed) + " km/h §7| §fJeszcze: §e" + remainingSeconds + "s §7| §fJakość: §e"
                    + Math.round(session.quality() * 100) + "%");
        } else {
            player.sendActionBar("§aSkanowanie §7| §fWymagane: §e" + range + " km/h §7| §fTeraz: §a" + Math.round(speed)
                    + " km/h §7| §fJeszcze: §e" + remainingSeconds + "s §7| §fJakość: §e" + Math.round(session.quality() * 100) + "%");
        }
    }

    private void onCheckpointReached(Player player, StreetViewSession session) {
        Route route = session.route();
        if (route == null) return;

        if (session.nextCheckpoint() >= route.checkpointCount()) {
            finishScan(player, session, false);
            return;
        }
        // Checkpointy są wewnętrzne - gracz dostaje tylko dźwięk, prowadzi go linia trasy.
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.6f);
    }

    private void finishScan(Player player, StreetViewSession session, boolean routeMode) {
        feature.plugin().gps().stop(player, false);

        if (settings.calibrationBefore()) {
            savePhoto(player, session);
            return;
        }
        session.stage(StreetViewSession.Stage.CALIBRATION);
        if (routeMode) {
            feature.texts().send(player, "scan-finished", "coverage", String.valueOf((int) Math.round(session.coverage() * 100)));
        } else {
            feature.texts().send(player, "scan-finished", "coverage", String.valueOf((int) Math.round(session.coverage() * 100)));
        }
    }

    /** Meta = automatyczny zapis zdjęcia: dźwięk migawki, flash i podsumowanie na actionbarze. */
    private void savePhoto(Player player, StreetViewSession session) {
        double coverage = session.coverage();
        double weighted = settings.coverageWeight() >= 1.0D ? coverage : Math.pow(coverage, settings.coverageWeight());
        session.addCompletedScan(weighted * (session.hasRoute() && session.route() != null ? session.route().payMultiplier() : 1.0D));

        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.6f);

        // Najpierw losujemy kolejny cel (start GPS czyści actionbar), potem dajemy podsumowanie.
        continueAfterScan(player, session, false);

        int done = session.completedScans();
        int qualityPercent = (int) Math.round(session.quality() * 100);
        int coveragePercent = (int) Math.round(coverage * 100);
        feature.texts().send(player, "photo-saved", "done", String.valueOf(done), "min", String.valueOf(settings.minScans()),
                "quality", String.valueOf(qualityPercent), "coverage", String.valueOf(coveragePercent));
        player.sendActionBar("§dZdjęcie zapisane §7| §fJakość: §e" + qualityPercent + "% §7| §fPokrycie: §e" + coveragePercent + "%");

        // Tylko raz - w momencie spełnienia wymogu. Nigdzie indziej ten komunikat się nie pojawia.
        if (done == settings.minScans()) feature.texts().send(player, "return-unlocked");
    }


    // ---------------- KALIBRACJA ----------------

    private void tickCalibration(Player player, StreetViewSession session) {
        session.movePointer();
        StringBuilder bar = new StringBuilder("§dKalibracja §8[");
        for (int i = 0; i < StreetViewSession.TRACK_CELLS; i++) {
            if (i == session.pointer()) bar.append("§b▌");
            else if (Math.abs(i - StreetViewSession.GREEN_CELL) <= session.greenHalf()) bar.append("§a▌");
            else bar.append("§8▌");
        }
        bar.append("§8] §fTrafienia: §e")
                .append(session.calibrationHits()).append("/").append(session.effectiveRequiredHits(settings.requiredHits()))
                .append(" §7| §fKliknij PPM w zielonym polu");
        player.sendActionBar(bar.toString());
    }

    /** Losuje kolejną trasę/punkt po zakończonym przejeździe albo kończy zlecenie. */
    private void continueAfterScan(Player player, StreetViewSession session, boolean announce) {
        if (session.hasRoute()) {
            Route next = feature.configManager().randomRouteExcluding(session.route().id());
            // Tylko jedna trasa w configu - powtarzamy ją zamiast kończyć zlecenie.
            boolean repeated = false;
            if (next == null) { repeated = true; next = feature.configManager().randomRoute(); }
            if (next == null) {
                feature.plugin().getLogger().warning("[streetview] Brak kolejnej trasy po przejeździe. Widoczne trasy: "
                        + feature.configManager().routeList().size() + " (każda musi mieć min. 2 punkty i istniejący świat).");
                session.stage(StreetViewSession.Stage.RETURNING);
                feature.texts().send(player, "no-next-target");
                return;
            }
            session.route(next);
            session.target(next.start());
            session.resetScan();
            session.resetTravel();
            session.resetCalibration();
            session.stage(StreetViewSession.Stage.DRIVING_TO_START);
            feature.plugin().gps().start(player, next.start(), "Do celu", true);
            if (repeated) if (repeated) feature.texts().send(player, "repeat-target");
            else feature.texts().send(player, "next-target");
        } else {
            Location next = feature.configManager().randomJobPointExcluding(session.target());
            // Tylko jeden punkt w configu - powtarzamy go zamiast kończyć zlecenie.
            boolean repeated = false;
            if (next == null) { repeated = true; next = feature.configManager().randomJobPoint(); }
            if (next == null) {
                feature.plugin().getLogger().warning("[streetview] Brak kolejnego punktu po przejeździe. Wczytane punkty: "
                        + feature.configManager().jobPoints().size() + " (muszą być w różnych miejscach).");
                session.stage(StreetViewSession.Stage.RETURNING);
                feature.texts().send(player, "no-next-target");
                return;
            }
            session.target(next);
            session.resetScan();
            session.resetTravel();
            session.resetCalibration();
            session.stage(StreetViewSession.Stage.DRIVING_TO_POINT);
            feature.plugin().gps().start(player, next, "Do celu", true);
            if (repeated) if (repeated) feature.texts().send(player, "repeat-target");
            else feature.texts().send(player, "next-target");
        }
    }

    public void handleCalibrationClick(Player player) {
        StreetViewSession session = sessions.get(player.getUniqueId());
        if (session == null || session.stage() != StreetViewSession.Stage.CALIBRATION) return;

        if (session.isInGreenZone() && session.canClick()) {
            session.addCalibrationHit();
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.4f);

            int requiredHits = session.effectiveRequiredHits(settings.requiredHits());
            if (session.calibrationHits() >= requiredHits) {
                if (settings.calibrationBefore()) {
                    // Kalibracja przed przejazdem: po udanej kalibracji od razu ruszamy z pomiarem.
                    feature.texts().send(player, "calibration-done");
                    startMeasurementPass(player, session);
                } else {
                    // Stary wariant: kalibracja po przejeździe zamyka zdjęcie i losuje kolejny cel.
                    double coverage = session.coverage();
                    double weighted = settings.coverageWeight() >= 1.0D ? coverage : Math.pow(coverage, settings.coverageWeight());
                    session.addCompletedScan(weighted * (session.hasRoute() && session.route() != null ? session.route().payMultiplier() : 1.0D));
                    continueAfterScan(player, session, true);
                }
            }
        } else {
            session.reduceQuality(settings.missPenalty() * session.penaltyMultiplier());
            feature.texts().send(player, "calibration-miss", "quality", String.valueOf(Math.round(session.quality() * 100)));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 0.8f);
        }
        session.canClick(false);
    }

    // ---------------- ZAKOŃCZENIE ----------------

    public void cancel(Player player) {
        if (!isWorking(player)) return;
        endSession(player);
        feature.texts().send(player, "cancelled", "job", feature.displayName());
    }

    public void returnVehicle(Player player) {
        StreetViewSession session = sessions.get(player.getUniqueId());
        if (session == null) { feature.texts().send(player, "no-active"); return; }
        if (!feature.configManager().isInReturnRegion(player.getLocation())) { feature.texts().send(player, "not-in-return-region"); return; }

        int completed = session.completedScans();
        int minScans = settings.minScans();
        if (completed < minScans) {
            feature.texts().send(player, "return-blocked", "missing", String.valueOf(minScans - completed), "min", String.valueOf(minScans));
            return;
        }
        double pay = settings.basePay() * session.scoreSum() * session.quality();
        double deposit = settings.deposit();
        feature.plugin().economy().deposit(player, pay + deposit);

        if (completed > 0) {
            feature.data().addCompleted(player, pay);
            int levelUps = feature.data().addXp(player, completed);
            if (levelUps > 0) {
                feature.data().addPoints(player, levelUps);
                feature.texts().send(player, "level-up", "level", String.valueOf(feature.data().level(player)),
                        "points", String.valueOf(levelUps));
            }
        }

        endSession(player);
        feature.texts().send(player, "job-finished", "count", String.valueOf(completed),
                "quality", String.valueOf(Math.round(session.quality() * 100)), "pay", money(pay));
    }

    public void cancelBecauseLeftVehicle(Player player) {
        if (!isWorking(player)) return;
        endAtBoss(player, "left-vehicle");
    }

    /**
     * Kończy zlecenie i przenosi gracza do szefa - dokładnie tak, jak przy wysiadnięciu z pojazdu.
     * Używane też wtedy, gdy gracz nie dojedzie do celu w wyznaczonym czasie.
     */
    private void endAtBoss(Player player, String messageKey) {
        if (player.isInsideVehicle()) player.leaveVehicle();
        endSession(player);

        Location npc = feature.configManager().npcLocation();
        if (npc != null && npc.getWorld() != null) player.teleport(npc);
        feature.texts().send(player, messageKey);
    }

    public void notifyReturnPoint(Player player) {
        StreetViewSession session = sessions.get(player.getUniqueId());
        if (session == null) return;
        int missing = settings.minScans() - session.completedScans();
        if (missing > 0) player.sendActionBar("§7Wykonaj jeszcze §e" + missing + " §7przejazd(y), aby oddać pojazd");
        else player.sendActionBar("§aPunkt zwrotu pojazdu §7- §f/zwrocpojazd §7lub §fF");
    }

    public void stopAll() { sessions.keySet().forEach(this::endSession); sessions.clear(); }

    // ---------------- ULEPSZENIA ----------------

    public void upgradeSkill(Player player, String skillId) {
        StreetViewConfig config = feature.configManager();
        if (!config.hasSkill(skillId)) { feature.texts().send(player, "skill-unknown"); return; }

        String id = skillId.toLowerCase();
        int required = config.skillRequiredPlayerLevel(id);
        if (feature.data().level(player) < required) {
            feature.texts().send(player, "skill-locked", "level", String.valueOf(required));
            return;
        }
        int current = feature.data().skillLevel(player, id);
        int max = config.skillMaxLevel(id);
        if (current >= max) { feature.texts().send(player, "skill-max"); return; }

        int cost = config.skillCost(id, current + 1);
        if (feature.data().points(player) < cost) { feature.texts().send(player, "skill-no-points", "cost", String.valueOf(cost)); return; }

        feature.data().setPoints(player, feature.data().points(player) - cost);
        feature.data().setSkillLevel(player, id, current + 1);
        feature.texts().send(player, "skill-upgraded", "skill", config.skillName(id), "level", String.valueOf(current + 1));
    }

    // ---------------- POMOCNICZE ----------------

    private void endSession(Player player) {
        if (player == null) return;
        sessions.remove(player.getUniqueId());
        feature.plugin().gps().stop(player, false);
        feature.plugin().activeJobs().finish(player, feature.id());
        feature.plugin().bossBars().hide(player);
    }

    private void endSession(UUID playerId) {
        sessions.remove(playerId);
        Player player = feature.plugin().getServer().getPlayer(playerId);
        if (player != null) {
            feature.plugin().gps().stop(player, false);
            feature.plugin().bossBars().hide(player);
        }
        feature.plugin().activeJobs().finish(playerId, feature.id());
    }

    private void startBossBar(Player player) {
        feature.plugin().bossBars().show(player, feature.id(), new JobBossBarProvider() {
            @Override public net.kyori.adventure.text.Component title(Player p, Duration elapsed) {
                StreetViewSession s = sessions.get(p.getUniqueId());
                String stage = s == null ? "brak" : switch (s.stage()) {
                    case DRIVING_TO_START, DRIVING_TO_POINT -> "dojazd";
                    case SCANNING -> "skan";
                    case CALIBRATION -> "kalibracja";
                    case RETURNING -> "powrót";
                };
                int quality = s == null ? 0 : (int) Math.round(s.quality() * 100);
                String extra = s != null && s.hasRoute()
                        ? " §7| §fTrasa: §e" + Math.round(s.coverage() * 100) + "%"
                        : " §7| §fPrzejazdy: §e" + (s == null ? 0 : s.completedScans());
                return BossBarUtil.text("§d§lStreetView §7| §fCzas: §d" + BossBarUtil.time(elapsed) + " §7| §fEtap: §e" + stage + extra + " §7| §fJakość: §a" + quality + "%");
            }
            @Override public float progress(Player p, Duration elapsed) { StreetViewSession s = sessions.get(p.getUniqueId()); return s == null ? 0f : (float) s.quality(); }
            @Override public BossBar.Color color() { return BossBar.Color.PURPLE; }
        });
    }

    /**
     * Rysuje linię trasy OD aktualnej pozycji gracza na trasie w przód
     * (wcześniej licznik dystansu startował od początku odcinka, więc linia znikała za plecami).
     */
    private void drawPath(Player player, Route route, Route.Hit hit, boolean offRoute) {
        Particle.DustOptions dust = offRoute ? OFF_ROUTE_DUST : PATH_DUST;
        double maxDistance = settings.pathParticleDistance();
        double drawn = 0.0D;

        // Jedna lokacja wielokrotnego użytku - tick nie tworzy już nowej za każdym punktem trasy.
        Location point = new Location(player.getWorld(), 0.0D, 0.0D, 0.0D);
        double previousX = 0.0D, previousY = 0.0D, previousZ = 0.0D;
        boolean hasPrevious = false;

        int startSegment = Math.max(0, hit.segmentIndex());
        for (int segment = startSegment; segment < route.segmentCount(); segment++) {
            double from = segment == startSegment ? Math.max(0.0D, Math.min(1.0D, hit.t())) : 0.0D;
            double length = route.checkpoint(segment).distance(route.checkpoint(segment + 1)) * (1.0D - from);
            int steps = (int) Math.min(120, Math.max(2, length / 1.2D));
            for (int i = 0; i <= steps; i++) {
                double t = from + (1.0D - from) * ((double) i / steps);
                if (!route.pointOnSegment(segment, t, point)) continue;
                if (hasPrevious) {
                    double dx = point.getX() - previousX, dy = point.getY() - previousY, dz = point.getZ() - previousZ;
                    drawn += Math.sqrt(dx * dx + dy * dy + dz * dz);
                }
                previousX = point.getX(); previousY = point.getY(); previousZ = point.getZ();
                hasPrevious = true;
                if (drawn > maxDistance) return;
                player.spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, dust);
            }
        }
    }

    private boolean isWrongWay(Player player, Route route, int segmentIndex, StreetViewSession session) {
        Location last = session.lastPosition();
        Location now = player.getLocation();
        session.lastPosition(now);
        if (last == null || last.getWorld() == null || !last.getWorld().equals(now.getWorld())) return false;

        double dx = now.getX() - last.getX();
        double dy = now.getY() - last.getY();
        double dz = now.getZ() - last.getZ();
        double lengthSquared = dx * dx + dy * dy + dz * dz;
        if (lengthSquared < 0.04D) return false; // prawie stoi - nie karzemy za kierunek

        double[] direction = route.direction(segmentIndex);
        if (direction[0] == 0.0D && direction[1] == 0.0D && direction[2] == 0.0D) return false;

        double dot = (dx * direction[0] + dy * direction[1] + dz * direction[2]) / Math.sqrt(lengthSquared);
        return dot < -0.35D;
    }

    private int remainingScanSeconds(StreetViewSession session) {
        int remainingTicks = Math.max(0, settings.durationTicks() - session.scanTicks());
        return (int) Math.ceil(remainingTicks / 20.0D);
    }

    private String rangeText(double min, double max) {
        return Math.round(min) + "-" + Math.round(max);
    }

    private String speedWarning(double speed, double min, double max) {
        if (speed <= 1.0D) return "Stoisz, rusz pojazdem";
        if (speed < min) return "Za wolno";
        if (speed > max) return "Za szybko";
        return "Nieprawidłowa prędkość";
    }

    private static boolean initVehicleReflection() {
        if (vehicleReflectionChecked) return getDrivenVehicleMethod != null;
        vehicleReflectionChecked = true;
        try {
            getDrivenVehicleMethod = Class.forName(VEHICLE_UTILS).getMethod("getDrivenVehicle", Player.class);
        } catch (Throwable ignored) {
            getDrivenVehicleMethod = null;
        }
        return getDrivenVehicleMethod != null;
    }

    private double currentVehicleSpeed(Player player) {
        if (!initVehicleReflection()) return 0.0D;
        try {
            Object vehicle = getDrivenVehicleMethod.invoke(null, player);
            if (vehicle == null) return 0.0D;

            Method speedMethod = SPEED_METHODS.get(vehicle.getClass());
            if (speedMethod == null) {
                speedMethod = vehicle.getClass().getMethod("getCurrentSpeed");
                SPEED_METHODS.put(vehicle.getClass(), speedMethod);
            }
            Object speed = speedMethod.invoke(vehicle);
            if (!(speed instanceof Number number)) return 0.0D;
            return number.doubleValue() * BLOCKS_PER_SECOND_TO_KMH;
        } catch (Throwable ignored) {
            return 0.0D;
        }
    }

    private String money(double amount) {
        return String.format(Locale.US, "%.2f", amount);
    }

    private Location safeSpawn(Location input) {
        Location loc = input.clone();
        if (loc.getWorld() == null) return loc;
        loc.setX(loc.getBlockX() + 0.5);
        loc.setZ(loc.getBlockZ() + 0.5);
        int highest = loc.getWorld().getHighestBlockYAt(loc);
        if (loc.getY() < highest + 1) loc.setY(highest + 1.0);
        return loc;
    }
}
