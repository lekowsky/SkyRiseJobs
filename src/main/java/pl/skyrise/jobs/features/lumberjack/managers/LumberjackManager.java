package pl.skyrise.jobs.features.lumberjack.managers;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.Axis;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Orientable;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import pl.skyrise.jobs.core.bossbar.BossBarUtil;
import pl.skyrise.jobs.core.bossbar.JobBossBarProvider;
import pl.skyrise.jobs.features.lumberjack.LumberjackFeature;
import pl.skyrise.jobs.features.lumberjack.model.LumberjackSession;
import pl.skyrise.jobs.features.lumberjack.model.Station;

import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Serce pracy Drwala: rozpoczęcie/zakończenie, praca przy blokach stanowisk
 * (kłoda -> okorowane -> deski -> znika) oraz cooldown i odradzanie stanowisk.
 */
public final class LumberjackManager {

    /** Jak daleko od NPC można zakończyć pracę. */
    private static final double BOSS_RADIUS = 8.0D;

    /** Jak długo ważny jest bufor liczby pozostałych bloków stanowiska (ms). */
    private static final long REMAINING_CACHE_MS = 1000L;

    private final LumberjackFeature feature;

    private final Map<UUID, LumberjackSession> sessions = new ConcurrentHashMap<>();
    /** Postęp pracy nad konkretnym blokiem (wspólny dla wszystkich graczy). */
    private final Map<Location, Double> blockProgress = new HashMap<>();
    /** Bloki, które czekają na odrodzenie (klucz = pozycja bloku, wartość = zaplanowane zadanie). */
    private final Map<Location, BukkitTask> blockRespawns = new HashMap<>();
    /** Zbuforowane stanowiska i ich obrysy - odświeżane przy starcie, reloadzie i zmianach admina. */
    private final Map<String, Station> stationCache = new LinkedHashMap<>();
    private final Map<String, Bounds> boundsCache = new LinkedHashMap<>();
    /** Krótki bufor „ile drewna zostało” - bossbar pyta o to co sekundę dla każdego gracza. */
    private final Map<String, Remaining> remainingCache = new HashMap<>();
    /** Ostatni wysłany komunikat gracza (żeby szybkie klikanie nie spamowało czatu). */
    private final Map<UUID, Long> messageCooldowns = new HashMap<>();

    public LumberjackManager(LumberjackFeature feature) { this.feature = feature; }

    public boolean isWorking(Player player) { return sessions.containsKey(player.getUniqueId()); }
    public LumberjackSession session(Player player) { return sessions.get(player.getUniqueId()); }

    /** Wczytuje stanowiska z configu do pamięci (żeby nie parsować YAML-a przy każdym zniszczeniu bloku). */
    public void refreshStations() {
        stationCache.clear();
        boundsCache.clear();
        remainingCache.clear();
        stationCache.putAll(feature.configManager().stations());
        for (Map.Entry<String, Station> entry : stationCache.entrySet()) {
            Bounds bounds = Bounds.of(entry.getValue());
            if (bounds != null) boundsCache.put(entry.getKey(), bounds);
        }
    }

    /** Współrzędne obrysu stanowiska - szybkie sprawdzanie „czy pozycja jest na stanowisku”. */
    /** Wynik liczenia drewna z momentem pobrania (do krótkiego bufora). */
    private record Remaining(int value, long timeMillis) {}

    private record Bounds(World world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {

        static Bounds of(Station station) {
            Location a = station.pos1();
            Location b = station.pos2();
            if (a == null || a.getWorld() == null) return null;
            return new Bounds(a.getWorld(),
                    Math.min(a.getBlockX(), b.getBlockX()), Math.min(a.getBlockY(), b.getBlockY()), Math.min(a.getBlockZ(), b.getBlockZ()),
                    Math.max(a.getBlockX(), b.getBlockX()), Math.max(a.getBlockY(), b.getBlockY()), Math.max(a.getBlockZ(), b.getBlockZ()));
        }

        boolean contains(Block block) {
            return block.getWorld().equals(world)
                    && block.getX() >= minX && block.getX() <= maxX
                    && block.getY() >= minY && block.getY() <= maxY
                    && block.getZ() >= minZ && block.getZ() <= maxZ;
        }
    }

    // ---------------- START / KONIEC ----------------

    public void start(Player player) {
        if (isWorking(player)) { feature.texts().send(player, "already-active", "job", feature.displayName()); return; }
        if (stationCache.isEmpty()) { feature.texts().send(player, "no-stations"); return; }

        int allowed = feature.items().allowedAxeLevel(player);
        if (allowed <= 0) { feature.texts().send(player, "no-axe"); return; }
        if (feature.configManager().requireAxeInHand()) {
            // Gracz może pracować dowolną swoją siekierą (byle mieściła się w jego poziomie pracy).
            int held = feature.items().axeLevel(player.getInventory().getItemInMainHand());
            if (held <= 0 || held > allowed) {
                feature.texts().send(player, "need-axe-in-hand", "axe", feature.configManager().toolName(Math.max(1, allowed)));
                return;
            }
        }

        if (!feature.plugin().activeJobs().tryStart(player, feature.id(), feature.displayName(), false)) return;

        sessions.put(player.getUniqueId(), new LumberjackSession(player.getUniqueId()));
        startBossBar(player);
        feature.texts().send(player, "started", "job", feature.displayName());
    }

    /** Zakończenie pracy u NPC - wypłata tego, co gracz zarobił. */
    public void finish(Player player) {
        LumberjackSession session = sessions.get(player.getUniqueId());
        if (session == null) { feature.texts().send(player, "no-active"); return; }
        if (!nearBoss(player)) { feature.texts().send(player, "not-near-boss"); return; }

        double payout = session.pendingEarnings();
        sessions.remove(player.getUniqueId());
        clearNotifications(player);
        feature.plugin().bossBars().hide(player);
        feature.plugin().activeJobs().finish(player, feature.id());

        if (payout <= 0.0D) { feature.texts().send(player, "nothing-to-pay"); return; }

        feature.plugin().economy().deposit(player, payout);
        feature.data().addCompleted(player, payout);
        int levelUps = feature.data().addXp(player, session.stagesDone() * feature.configManager().xpPerStage());
        if (levelUps > 0) feature.data().addPoints(player, levelUps);

        feature.texts().send(player, "finished", "pay", money(payout));
        if (levelUps > 0) feature.texts().send(player, "level-up", "level", String.valueOf(feature.data().level(player)));
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.4f);
    }

    public void cancel(Player player) {
        if (!isWorking(player)) return;
        sessions.remove(player.getUniqueId());
        clearNotifications(player);
        feature.plugin().bossBars().hide(player);
        feature.plugin().activeJobs().finish(player, feature.id());
        feature.texts().send(player, "cancelled", "job", feature.displayName());
    }

    public void stopAll() {
        for (UUID id : sessions.keySet().stream().toList()) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) {
                sessions.remove(id);
                clearNotifications(player);
                feature.plugin().bossBars().hide(player);
                feature.plugin().activeJobs().finish(player, feature.id());
            }
        }
        sessions.clear();
        messageCooldowns.clear();
        blockProgress.clear();
        blockRespawns.values().forEach(BukkitTask::cancel);
        blockRespawns.clear();
    }

    // ---------------- UŻYWANIE SIEKIERY ----------------

    /**
     * Czy gracz może w tej chwili użyć swojej siekiery.
     * Siekiery drwala działają TYLKO podczas pracy drwala. Można używać dowolnej kupionej siekiery
     * (nie tylko najlepszej na swój poziom) - odrzucamy tylko narzędzia ponad poziom pracy.
     * Zwykłych narzędzi nie ruszamy - sprawdzamy tylko nasze siekiery (rozpoznajemy je po nazwie).
     */
    public boolean canUseAxe(Player player) {
        if (!feature.configManager().axeOnlyInJob()) return true;

        int held = feature.items().axeLevel(player.getInventory().getItemInMainHand());
        if (held <= 0) return true; // to nie nasza siekiera - nie ingerujemy

        if (!isWorking(player)) {
            notify(player, "axe-no-job");
            return false;
        }
        int allowed = feature.items().allowedAxeLevel(player);
        if (held > allowed) {
            notify(player, "axe-too-good", "axe", feature.configManager().toolName(held));
            return false;
        }
        return true;
    }

    /**
     * Czy siekiery można użyć na tym bloku: podczas pracy drwala tylko na drewnie stanowiska.
     * Poza stanowiskiem niszczenie i okorowywanie są blokowane.
     */
    public boolean canUseAxeOn(Player player, Block block) {
        if (!feature.configManager().axeOnlyOnStations()) return true;
        if (feature.items().axeLevel(player.getInventory().getItemInMainHand()) <= 0) return true; // nie nasza siekiera
        if (!isWorking(player)) return true; // zasada „tylko w pracy” działa już w canUseAxe

        boolean stationWood = LumberjackConfig.isWood(block.getType()) && isStationBlock(block);
        if (!stationWood) {
            notify(player, "axe-station-only");
            return false;
        }
        return true;
    }

    /**
     * Komunikat z cooldownem. Klikanie siekierą (LPM/PPM) nie wysyła wtedy tej samej
     * wiadomości co kliknięcie, tylko raz na ustalony czas z configu.
     */
    public void notify(Player player, String key, String... placeholders) {
        long cooldown = feature.configManager().messageCooldownMillis();
        if (cooldown <= 0L) { feature.texts().send(player, key, placeholders); return; }

        long now = System.currentTimeMillis();
        Long last = messageCooldowns.get(player.getUniqueId());
        if (last != null && now - last < cooldown) return;
        messageCooldowns.put(player.getUniqueId(), now);
        feature.texts().send(player, key, placeholders);
    }

    /** Czyści cooldown komunikatów gracza (np. po zakończeniu pracy). */
    private void clearNotifications(Player player) {
        if (player != null) messageCooldowns.remove(player.getUniqueId());
    }

    /** Bossbar pracy drwala: czas, zarobek do odbioru i liczba wykonanych etapów (pasek = postęp stanowiska). */
    private void startBossBar(Player player) {
        feature.plugin().bossBars().show(player, feature.id(), new JobBossBarProvider() {
            @Override public Component title(Player p, Duration elapsed) {
                LumberjackSession session = sessions.get(p.getUniqueId());
                double earned = session == null ? 0.0D : session.pendingEarnings();
                int stages = session == null ? 0 : session.stagesDone();
                return BossBarUtil.text("§a§lDrwal §7| §fCzas: §a" + BossBarUtil.time(elapsed)
                        + " §7| §fZarobek: §e$" + money(earned) + " §7| §fEtapów: §e" + stages);
            }

            /**
             * Pasek = postęp przerobienia stanowiska, przy którym stoi gracz:
             * bloki, które przeszły już wszystkie etapy / wszystkie bloki stanowiska.
             * Stanowisko jest wspólne, więc pasek pokazuje realny postęp pracy, nie poziom gracza.
             */
            @Override public float progress(Player p, Duration elapsed) {
                Station station = findStation(p.getLocation());
                if (station == null || station.size() <= 0) return 0.0F;
                int done = station.size() - remainingBlocks(station);
                return Math.max(0.0F, Math.min(1.0F, (float) done / (float) station.size()));
            }

            @Override public BossBar.Color color() { return BossBar.Color.GREEN; }
        });
    }

    // ---------------- ZAKUP NARZĘDZIA ----------------

    /** Kupno narzędzia z wybranego poziomu (używane przez skrzynkowy sklep). */
    public void buyAxe(Player player, int level) {
        if (!nearBoss(player)) { feature.texts().send(player, "not-near-boss"); return; }

        LumberjackConfig config = feature.configManager();
        if (!config.hasTool(level)) { feature.texts().send(player, "no-axe-level"); return; }
        if (!config.canUseTool(player, level)) {
            feature.texts().send(player, "axe-locked", "axe", config.toolName(level), "level", String.valueOf(level));
            return;
        }
        if (hasAxeInInventory(player, level)) { feature.texts().send(player, "axe-owned", "axe", config.toolName(level)); return; }

        double price = config.toolPrice(level);
        if (price > 0 && !feature.plugin().economy().canAfford(player, price)) {
            feature.texts().send(player, "axe-no-money", "price", money(price));
            return;
        }
        if (price > 0 && !feature.plugin().economy().withdraw(player, price)) {
            feature.texts().send(player, "axe-no-money", "price", money(price));
            return;
        }

        player.getInventory().addItem(feature.items().createAxe(level));
        feature.texts().send(player, "axe-bought", "axe", config.toolName(level), "price", money(price));
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.4f);
    }

    // ---------------- ULEPSZENIA ----------------

    /** Kupno kolejnego poziomu ulepszenia za punkty umiejętności. */
    public void upgradeSkill(Player player, String skillId) {
        LumberjackConfig config = feature.configManager();
        if (!config.hasSkill(skillId)) {
            feature.texts().send(player, "skill-unknown");
            return;
        }

        String id = skillId.toLowerCase();
        int required = config.skillRequiredPlayerLevel(id);
        if (feature.data().level(player) < required) {
            feature.texts().send(player, "skill-locked", "level", String.valueOf(required));
            return;
        }
        int current = feature.data().skillLevel(player, id);
        int max = config.skillMaxLevel(id);
        if (current >= max) {
            feature.texts().send(player, "skill-max");
            return;
        }

        int cost = config.skillCost(id, current + 1);
        if (feature.data().points(player) < cost) {
            feature.texts().send(player, "skill-no-points", "cost", String.valueOf(cost));
            return;
        }

        feature.data().setPoints(player, feature.data().points(player) - cost);
        feature.data().setSkillLevel(player, id, current + 1);
        feature.texts().send(player, "skill-upgraded", "skill", config.skillName(id), "level", String.valueOf(current + 1));
    }

    // ---------------- PRACA ----------------

    /**
     * Obróbka bloku po jego zniszczeniu przez pracującego gracza.
     * Gracz dostaje własny zarobek i własny postęp, a blok przechodzi do kolejnego etapu
     * (wygląd stanowiska jest wspólny dla wszystkich).
     */
    public void work(Player player, Block block) {
        LumberjackSession session = sessions.get(player.getUniqueId());
        if (session == null) return;

        int held = feature.items().axeLevel(player.getInventory().getItemInMainHand());
        int allowed = feature.items().allowedAxeLevel(player);
        if (held <= 0 && feature.configManager().requireAxeInHand()) {
            notify(player, "need-axe-in-hand", "axe", feature.configManager().toolName(Math.max(1, allowed)));
            return;
        }
        int toolLevel = held > 0 ? held : allowed;
        if (toolLevel > allowed) { notify(player, "axe-too-good", "axe", feature.configManager().toolName(toolLevel)); return; }

        Material current = block.getType();
        Material next = nextStage(current);
        if (next == null) return; // to nie drewno

        LumberjackConfig config = feature.configManager();
        Location location = block.getLocation();

        double progress = blockProgress.getOrDefault(location, 0.0D) + config.toolProgress(toolLevel);
        double required = config.workPerStage();

        // zarobek i własny postęp gracza („Siła drwala” podnosi zarobek)
        double payout = config.toolPayout(toolLevel)
                * (1.0D + config.skillEffect(player, "lumberjack_strength", "payout-bonus-per-level", 0.10D));
        session.addEarnings(payout);
        damageAxe(player);

        if (progress < required) {
            blockProgress.put(location, progress);
            player.sendActionBar("§7Obróbka drewna " + progressBar(progress / required));
            return;
        }

        // „Szczęście drwala”: szansa, że blok od razu przeskoczy o dwa etapy.
        if (next != feature.configManager().restingBlock()
                && Math.random() < feature.configManager().skillEffect(player, "lucky_chop", "double-stage-chance-per-level", 0.10D)) {
            Material skip = nextStage(next);
            if (skip != null) next = skip;
        }

        // kolejny etap - bez komunikatow (gracz widzi zmiane bloku)
        blockProgress.remove(location);
        Axis previousAxis = axisOf(block);
        block.setType(next, false);
        if (previousAxis != null) applyAxis(block, previousAxis);
        session.addStage();
        player.playSound(player.getLocation(), Sound.BLOCK_WOOD_BREAK, 0.8f, 1.2f);

        if (next == feature.configManager().restingBlock()) {
            // Ostatni etap: blok spoczywa (bedrock), a po swoim cooldownie odradza się jako drewno.
            scheduleBlockRespawn(block);
        }
    }

    /** Ładny pasek postępu, np. §8[§a||||§8......§8] 40%. */
    private static String progressBar(double ratio) {
        int percent = (int) Math.min(100.0D, Math.max(0.0D, Math.round(ratio * 100.0D)));
        int filled = (int) Math.round(percent / 10.0D);
        StringBuilder bar = new StringBuilder("§8[");
        for (int i = 0; i < 10; i++) bar.append(i < filled ? "§a|" : "§8|");
        return bar.append("§8] ").append("§e").append(percent).append("%").toString();
    }

    /** Odczytuje oś kłody (żeby po okorowaniu leżała w tym samym kierunku). */
    private static Axis axisOf(Block block) {
        if (block.getBlockData() instanceof Orientable orientable) return orientable.getAxis();
        return null;
    }

    private static void applyAxis(Block block, Axis axis) {
        if (block.getBlockData() instanceof Orientable orientable) {
            orientable.setAxis(axis);
            block.setBlockData(orientable, false);
        }
    }

    /** Czy blok należy do jakiegoś stanowiska. */
    public boolean isStationBlock(Block block) {
        for (Bounds bounds : boundsCache.values()) {
            if (bounds.contains(block)) return true;
        }
        return false;
    }

    /**
     * Odnawianie pojedynczego bloku: po cooldownie stanowiska bedrock zamienia się z powrotem w drewno
     * (z zachowaniem materiału bazowego i osi ułożenia).
     */
    public void scheduleBlockRespawn(Block block) {
        Location location = block.getLocation();
        if (blockRespawns.containsKey(location)) return;

        Station station = findStation(location);
        if (station == null || station.pos1().getWorld() == null) return;

        Station.Slot slot = station.slotAt(location.getBlockX(), location.getBlockY(), location.getBlockZ()).orElse(null);
        if (slot == null) return;

        long delay = station.cooldownSeconds() * 20L;
        BukkitTask pending = feature.plugin().getServer().getScheduler().runTaskLater(feature.plugin(), () -> {
            blockRespawns.remove(location);
            World world = station.pos1().getWorld();
            if (world == null) return;
            org.bukkit.block.Block target = world.getBlockAt(slot.x(), slot.y(), slot.z());
            target.setType(slot.base(), false);
            Station.applyAxis(target, slot.axis());
        }, delay);
        blockRespawns.put(location, pending);
    }

    /** Ręczne odnowienie całego stanowiska (anuluje odliczania i stawia drewno). */
    public boolean resetStation(String id) {
        Station station = stationCache.get(id);
        if (station == null || station.pos1().getWorld() == null) return false;
        World world = station.pos1().getWorld();

        for (Station.Slot slot : station.slots()) {
            Location location = new Location(world, slot.x(), slot.y(), slot.z());
            BukkitTask pending = blockRespawns.remove(location);
            if (pending != null) pending.cancel();
            org.bukkit.block.Block target = world.getBlockAt(slot.x(), slot.y(), slot.z());
            target.setType(slot.base(), false);
            Station.applyAxis(target, slot.axis());
        }
        return true;
    }

    /** Odnowienie wszystkich stanowisk. */
    public int resetAllStations() {
        int count = 0;
        for (String id : List.copyOf(stationCache.keySet())) {
            if (resetStation(id)) count++;
        }
        return count;
    }

    /** Ile bloków stanowiska aktualnie czeka na odrodzenie. */
    public int pendingRespawns(Station station) {
        if (station.pos1().getWorld() == null) return 0;
        World world = station.pos1().getWorld();
        int count = 0;
        for (Station.Slot slot : station.slots()) {
            if (blockRespawns.containsKey(new Location(world, slot.x(), slot.y(), slot.z()))) count++;
        }
        return count;
    }

    /** Czy pozycja leży w obrębie stanowiska. */
    private boolean contains(Station station, Location location) {
        int minX = Math.min(station.pos1().getBlockX(), station.pos2().getBlockX());
        int maxX = Math.max(station.pos1().getBlockX(), station.pos2().getBlockX());
        int minY = Math.min(station.pos1().getBlockY(), station.pos2().getBlockY());
        int maxY = Math.max(station.pos1().getBlockY(), station.pos2().getBlockY());
        int minZ = Math.min(station.pos1().getBlockZ(), station.pos2().getBlockZ());
        int maxZ = Math.max(station.pos1().getBlockZ(), station.pos2().getBlockZ());
        return location.getBlockX() >= minX && location.getBlockX() <= maxX
                && location.getBlockY() >= minY && location.getBlockY() <= maxY
                && location.getBlockZ() >= minZ && location.getBlockZ() <= maxZ;
    }

    /**
     * Ile bloków drewna zostało jeszcze na stanowisku.
     * Wynik jest buforowany na krótko, żeby bossbar nie obchodził całego stanowiska
     * blok po bloku przy każdym odświeżeniu.
     */
    public int remainingBlocks(Station station) {
        if (station.pos1().getWorld() == null) return 0;

        long now = System.currentTimeMillis();
        Remaining cached = remainingCache.get(station.id());
        if (cached != null && now - cached.timeMillis() < REMAINING_CACHE_MS) return cached.value();

        World world = station.pos1().getWorld();
        int remaining = 0;
        for (Station.Slot slot : station.slots()) {
            if (LumberjackConfig.isWood(world.getBlockAt(slot.x(), slot.y(), slot.z()).getType())) remaining++;
        }
        remainingCache.put(station.id(), new Remaining(remaining, now));
        return remaining;
    }

    /** Stanowisko, do którego należy pozycja (albo null). */
    public Station findStation(Location location) {
        for (Map.Entry<String, Bounds> entry : boundsCache.entrySet()) {
            Bounds bounds = entry.getValue();
            if (location.getWorld() == null || !location.getWorld().equals(bounds.world())) continue;
            if (location.getBlockX() >= bounds.minX() && location.getBlockX() <= bounds.maxX()
                    && location.getBlockY() >= bounds.minY() && location.getBlockY() <= bounds.maxY()
                    && location.getBlockZ() >= bounds.minZ() && location.getBlockZ() <= bounds.maxZ()) {
                return stationCache.get(entry.getKey());
            }
        }
        return null;
    }

    /**
     * Kolejny etap drewna: KŁODA -> OKOROWANE -> DESKI -> POWIETRZE.
     * Działa dla każdego rodzaju drewna osobno (dąb, świerk, brzoza...).
     */
    public Material nextStage(Material current) {
        Material resting = feature.configManager().restingBlock();
        String name = current.name();

        if (name.endsWith("_LOG") || name.endsWith("_WOOD")) {
            String suffix = name.endsWith("_LOG") ? "_LOG" : "_WOOD";
            String wood = name.substring(0, name.length() - suffix.length());
            Material stripped = Material.matchMaterial("STRIPPED_" + wood + suffix);
            if (stripped != null) return stripped;
        }
        if (name.startsWith("STRIPPED_")) {
            String rest = name.substring("STRIPPED_".length());
            String suffix = rest.endsWith("_LOG") ? "_LOG" : (rest.endsWith("_WOOD") ? "_WOOD" : "");
            if (!suffix.isEmpty()) {
                String wood = rest.substring(0, rest.length() - suffix.length());
                Material planks = Material.matchMaterial(wood + "_PLANKS");
                if (planks != null) return planks;
            }
            return resting;
        }
        if (name.endsWith("_PLANKS")) return resting;

        return null;
    }

    // ---------------- POMOCNICZE ----------------

    /** Zużywa siekierę o 1 punkt (niszczenie jest anulowane, więc robimy to ręcznie). */
    private void damageAxe(Player player) {
        ItemStack axe = player.getInventory().getItemInMainHand();
        if (feature.items().axeLevel(axe) <= 0) return;

        ItemMeta meta = axe.getItemMeta();
        if (!(meta instanceof Damageable damageable)) return;

        int maxDurability = axe.getType().getMaxDurability();
        if (maxDurability <= 0) return;

        // „Wytrzymała siekiera”: szansa, że to uderzenie nie zużyje narzędzia.
        if (Math.random() < feature.configManager().skillEffect(player, "sturdy_axe", "durability-save-chance-per-level", 0.20D)) return;

        int damage = damageable.getDamage() + 1;
        if (damage >= maxDurability) {
            player.getInventory().setItemInMainHand(null);
            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 1f, 1f);
            feature.texts().send(player, "axe-broken");
            return;
        }
        damageable.setDamage(damage);
        axe.setItemMeta(damageable);
    }

    private boolean hasAxeInInventory(Player player, int level) {
        for (org.bukkit.inventory.ItemStack item : player.getInventory().getContents()) {
            if (feature.items().axeLevel(item) == level) return true;
        }
        return false;
    }

    public boolean nearBoss(Player player) {
        Location npc = feature.configManager().npcLocation();
        if (npc == null || npc.getWorld() == null) return true;
        if (!player.getWorld().equals(npc.getWorld())) return false;
        return player.getLocation().distance(npc) <= BOSS_RADIUS;
    }

    private String money(double amount) {
        return String.format(java.util.Locale.US, "%.2f", amount);
    }
}
