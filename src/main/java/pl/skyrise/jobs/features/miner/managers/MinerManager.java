package pl.skyrise.jobs.features.miner.managers;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.entity.Display;
import org.bukkit.entity.Display.Billboard;
import pl.skyrise.jobs.core.bossbar.BossBarUtil;
import pl.skyrise.jobs.core.bossbar.JobBossBarProvider;
import pl.skyrise.jobs.core.util.ColorUtil;
import pl.skyrise.jobs.features.miner.MinerFeature;
import pl.skyrise.jobs.features.miner.model.MineZone;
import pl.skyrise.jobs.features.miner.model.MinerSession;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Serce pracy górnika: wypożyczanie kilofów, kopanie w strefach, kary za wyniesienie
 * kilofa z kopalni, hologramy stref oraz odradzanie surowców.
 */
public final class MinerManager {

    private static final NamespacedKey HOLOGRAM_KEY = new NamespacedKey("skyrisejobs", "miner_hologram");
    /** Maksymalny czas blokady jednego bloku (ms) - bez tego można by blokować rudę innym. */
    private static final long BLOCK_LOCK_MAX_MS = 15_000L;
    private final MinerFeature feature;

    private final Map<UUID, MinerSession> sessions = new ConcurrentHashMap<>();
    /** Bloki, które czekają na odrodzenie (klucz = pozycja, wartość = zaplanowane zadanie). */
    private final Map<Location, BukkitTask> blockRespawns = new HashMap<>();
    /** Zbuforowane strefy i ich obrysy - odświeżane przy starcie, reloadzie i zmianach admina. */
    private final Map<String, MineZone> zoneCache = new LinkedHashMap<>();
    private final Map<String, Bounds> boundsCache = new LinkedHashMap<>();
    /** Ostatni komunikat gracza (żeby klikanie nie spamowało czatu). */
    private final Map<UUID, Long> messageCooldowns = new HashMap<>();
    /** Kto w tej chwili kopie dany blok (blok nie może mieć dwóch górników naraz). */
    private final Map<Location, UUID> blockOwners = new HashMap<>();
    /** Blok, który dany gracz zaczął kopać (naraz wolno kopać tylko jeden). */
    private final Map<UUID, Location> playerBlocks = new HashMap<>();
    /** Kiedy gracz zaczął kopać blok - żeby nikt nie mógł zablokować bloku „na wieki”. */
    private final Map<UUID, Long> blockLockStarts = new HashMap<>();

    /** Hologramy (TextDisplay) z informacją o strefie i odliczaniem do resetu. */
    private final Map<String, TextDisplay> holograms = new HashMap<>();
    /** Pozostały czas do resetu strefy (sekundy). */
    private final Map<String, Integer> zoneTimers = new HashMap<>();

    /** Czy choć jedna strefa ma wymagany poziom > 0 (bez tego nie ma co sprawdzać graczy). */
    private boolean anyZoneRestricted;

    private BukkitTask checkTask;
    private BukkitTask zoneTask;

    public MinerManager(MinerFeature feature) { this.feature = feature; }

    public boolean isWorking(Player player) { return sessions.containsKey(player.getUniqueId()); }
    public MinerSession session(Player player) { return sessions.get(player.getUniqueId()); }

    /** Wczytuje strefy z configu do pamięci (żeby nie parsować YAML-a przy każdym zniszczeniu bloku). */
    public void refreshZones() {
        zoneCache.clear();
        boundsCache.clear();
        zoneCache.putAll(feature.configManager().zones());
        anyZoneRestricted = false;
        for (Map.Entry<String, MineZone> entry : zoneCache.entrySet()) {
            MineZone zone = entry.getValue();
            Bounds bounds = Bounds.of(zone);
            if (bounds != null) boundsCache.put(entry.getKey(), bounds);
            zoneTimers.putIfAbsent(entry.getKey(), zone.resetSeconds());
            if (zone.requiredLevel() > 0) anyZoneRestricted = true;
        }
        zoneTimers.keySet().removeIf(id -> !zoneCache.containsKey(id));
        spawnHolograms();
    }

    /** Włącza zadanie sprawdzające, czy gracz nie wyszedł z kopalni z kilofem. */
    public void startTask() {
        stopTask();
        long interval = feature.configManager().checkIntervalTicks();
        checkTask = feature.plugin().getServer().getScheduler()
                .runTaskTimer(feature.plugin(), this::tickCheck, interval, interval);
    }

    public void stopTask() {
        if (checkTask != null) checkTask.cancel();
        checkTask = null;
        stopZoneTask();
    }

    /** Odliczanie do resetu stref i odświeżanie hologramów (1 raz na sekundę). */
    public void startZoneTask() {
        stopZoneTask();
        zoneTask = feature.plugin().getServer().getScheduler()
                .runTaskTimer(feature.plugin(), this::tickZones, 20L, 20L);
    }

    private void stopZoneTask() {
        if (zoneTask != null) zoneTask.cancel();
        zoneTask = null;
    }

    private void tickZones() {
        checkZoneAccess();
        for (MineZone zone : List.copyOf(zoneCache.values())) {
            if (zone.resetSeconds() > 0) {
                int left = zoneTimers.getOrDefault(zone.id(), zone.resetSeconds()) - 1;
                if (left <= 0) {
                    resetZone(zone.id());
                    left = zone.resetSeconds();
                }
                zoneTimers.put(zone.id(), Math.max(0, left));
            }
            updateHologram(zone);
        }
    }

    // ---------------- BLOKADY KOPANIA ----------------

    /** Czy blok jest już kopany przez kogoś innego. */
    public boolean isBlockTaken(Block block, Player player) {
        UUID owner = blockOwners.get(block.getLocation());
        return owner != null && !owner.equals(player.getUniqueId());
    }

    /** Czy gracz kopał już inny blok (naraz wolno tylko jeden). */
    public boolean isMiningOther(Player player, Block block) {
        Location current = playerBlocks.get(player.getUniqueId());
        return current != null && !current.equals(block.getLocation());
    }

    /** Zakłada blokadę: gracz zaczyna kopać ten blok. */
    public void lockBlock(Player player, Block block) {
        releasePlayerBlock(player);
        Location location = block.getLocation();
        blockOwners.put(location, player.getUniqueId());
        playerBlocks.put(player.getUniqueId(), location);
        blockLockStarts.put(player.getUniqueId(), System.currentTimeMillis());
    }

    /** Zdejmuje blokadę gracza (przerwanie kopania, wykopanie, wyjście z serwera). */
    public void releasePlayerBlock(Player player) {
        blockLockStarts.remove(player.getUniqueId());
        Location location = playerBlocks.remove(player.getUniqueId());
        if (location == null) return;
        UUID owner = blockOwners.get(location);
        if (owner != null && owner.equals(player.getUniqueId())) blockOwners.remove(location);
    }

    /** Blok, który gracz aktualnie kopie (albo null). */
    public Location playerBlock(Player player) { return playerBlocks.get(player.getUniqueId()); }

    // ---------------- HOLOGRAMY ----------------

    /** Tworzy hologramy wszystkich stref (po wczytaniu configu). */
    public void spawnHolograms() {
        removeHolograms();

        // Najpierw sprzątamy stare hologramy (np. po restarcie serwera) - dla każdego świata osobno,
        // żeby nie usunąć tych, które przed chwilą postawiliśmy.
        for (MineZone zone : zoneCache.values()) {
            Location location = hologramLocation(zone);
            if (location == null || location.getWorld() == null) continue;
            for (TextDisplay old : location.getWorld().getEntitiesByClass(TextDisplay.class)) {
                if (old.getPersistentDataContainer().has(HOLOGRAM_KEY)) old.remove();
            }
        }

        for (MineZone zone : zoneCache.values()) {
            Location location = hologramLocation(zone);
            if (location == null || location.getWorld() == null) continue;
            World world = location.getWorld();

            TextDisplay display = world.spawn(location, TextDisplay.class);
            display.getPersistentDataContainer().set(HOLOGRAM_KEY, org.bukkit.persistence.PersistentDataType.STRING, zone.id());
            display.setPersistent(false); // nie zapisujemy do świata
            display.setInvulnerable(true);
            display.setBillboard(Display.Billboard.CENTER);
            display.setAlignment(TextDisplay.TextAlignment.CENTER);
            display.setDefaultBackground(false);
            display.setSeeThrough(false);
            display.setShadowed(true);
            display.setViewRange(60.0F);
            display.text(BossBarUtil.text("§7§lStrefa: §f" + zone.id()));
            holograms.put(zone.id(), display);
        }

        for (MineZone zone : zoneCache.values()) updateHologram(zone);
    }

    /** Pozycja hologramu: ustawiona przez admina albo automatycznie - środek strefy, 2 bloki nad nią. */
    private Location hologramLocation(MineZone zone) {
        Location configured = zone.hologram();
        if (configured != null && configured.getWorld() != null) return configured;
        if (!feature.configManager().hologramAuto()) return null;

        Location a = zone.pos1(), b = zone.pos2();
        if (a == null || a.getWorld() == null) return null;

        double x = (Math.min(a.getBlockX(), b.getBlockX()) + Math.max(a.getBlockX(), b.getBlockX())) / 2.0D + 0.5D;
        double z = (Math.min(a.getBlockZ(), b.getBlockZ()) + Math.max(a.getBlockZ(), b.getBlockZ())) / 2.0D + 0.5D;
        double y = Math.max(a.getBlockY(), b.getBlockY()) + 2.0D;
        return new Location(a.getWorld(), x, y, z);
    }

    public void removeHolograms() {
        for (TextDisplay display : holograms.values()) {
            if (display != null && !display.isDead()) display.remove();
        }
        holograms.clear();
    }

    /**
     * Co sekundę sprawdzamy, czy ktoś bez wymaganego poziomu nie stoi w strefie
     * (blokada ruchu mogła nie zadziałać, np. po teleportacji albo wejściu przed startem serwera).
     */
    private void checkZoneAccess() {
        if (!anyZoneRestricted) return; // żadna strefa nie ma wymaganego poziomu - nie ma co sprawdzać

        for (Player player : feature.plugin().getServer().getOnlinePlayers()) {
            if (player.hasPermission("miner.admin") && feature.configManager().adminBypassZoneLock()) continue;

            MineZone zone = findZone(player.getLocation());
            if (zone == null) continue;
            if (feature.data().level(player) >= zone.requiredLevel()) continue;

            Location exit = feature.configManager().zoneExit(zone.id());
            if (exit == null || exit.getWorld() == null) exit = player.getWorld().getSpawnLocation();
            player.teleport(exit);
            notify(player, "zone-locked", "level", String.valueOf(zone.requiredLevel()));
            feature.plugin().getLogger().info("[miner] " + player.getName() + " wyrzucony ze strefy "
                    + zone.id() + " (wymagany poziom " + zone.requiredLevel() + ").");
        }
    }

    private void updateHologram(MineZone zone) {
        TextDisplay display = holograms.get(zone.id());
        if (display == null || display.isDead()) return;

        StringBuilder text = new StringBuilder();
        text.append("§7§lStrefa: §f").append(zone.id()).append("\n");
        text.append("§7Wymagany poziom: §e").append(zone.requiredLevel()).append("\n");
        text.append("§7Mnożnik zarobku: §6x").append(String.format(Locale.US, "%.2f", zone.payoutMultiplier()));

        if (zone.resetSeconds() > 0) {
            int left = zoneTimers.getOrDefault(zone.id(), zone.resetSeconds());
            text.append("\n§7Reset strefy za: §e").append(BossBarUtil.time(Duration.ofSeconds(left)));
        } else {
            text.append("\n§7Odrodzenie bloku: §e").append(zone.respawnSeconds()).append("s");
        }
        text.append("\n§7Zostało bloków: §f").append(remainingBlocks(zone)).append("§7/§f").append(zone.size());
        if (feature.configManager().generatorReady(zone.id())) {
            text.append("\n§7Generator: §f").append(feature.configManager().generatorSummary(zone.id()));
        } else {
            text.append("\n§cGenerator wyłączony - nie da się tu kopać");
        }

        display.text(BossBarUtil.text(text.toString()));
    }

    /**
     * Ile bloków strefy stoi w tej chwili i jest surowcem z generatora
     * (czyli tym, co faktycznie da się tu wykopać). Gdy generator jest pusty -
     * liczymy wszystkie nie-powietrzne bloki, żeby hologram nie pokazywał zera.
     */
    public int remainingBlocks(MineZone zone) {
        World world = zone.pos1().getWorld();
        if (world == null) return 0;

        boolean useGenerator = feature.configManager().generatorReady(zone.id());
        var materials = feature.configManager().generatorMaterials(zone.id());

        int count = 0;
        for (MineZone.Slot slot : zone.slots()) {
            Material material = world.getBlockAt(slot.x(), slot.y(), slot.z()).getType();
            if (material.isAir()) continue;
            if (useGenerator && !materials.contains(material)) continue;
            count++;
        }
        return count;
    }

    private record Bounds(World world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {

        static Bounds of(MineZone zone) {
            Location a = zone.pos1();
            Location b = zone.pos2();
            if (a == null || a.getWorld() == null) return null;
            return new Bounds(a.getWorld(),
                    Math.min(a.getBlockX(), b.getBlockX()), Math.min(a.getBlockY(), b.getBlockY()), Math.min(a.getBlockZ(), b.getBlockZ()),
                    Math.max(a.getBlockX(), b.getBlockX()), Math.max(a.getBlockY(), b.getBlockY()), Math.max(a.getBlockZ(), b.getBlockZ()));
        }

        boolean contains(Location location) {
            return location.getWorld() != null && location.getWorld().equals(world)
                    && location.getBlockX() >= minX && location.getBlockX() <= maxX
                    && location.getBlockY() >= minY && location.getBlockY() <= maxY
                    && location.getBlockZ() >= minZ && location.getBlockZ() <= maxZ;
        }
    }

    // ---------------- START / KONIEC ----------------

    public void start(Player player) {
        if (isWorking(player)) { notify(player, "already-active", "job", feature.displayName()); return; }
        if (zoneCache.isEmpty()) { notify(player, "no-zones"); return; }

        // Generator rud jest głównym źródłem pracy - bez choć jednej działającej strefy nie ma pracy.
        if (!hasReadyGenerator()) { notify(player, "no-generator"); return; }

        if (!feature.plugin().activeJobs().tryStart(player, feature.id(), feature.displayName(), false)) return;

        // Kilof wypożycza się dopiero po rozpoczęciu pracy (pole "toolId" może być puste).
        sessions.put(player.getUniqueId(), new MinerSession(player.getUniqueId(), ownedPickaxe(player)));
        startBossBar(player);
        applyHaste(player);
        notify(player, "started", "job", feature.displayName());
    }

    /** Zakończenie u NPC: sprzedaż urobku, zwrot kaucji, wypłata. */
    public void finish(Player player) {
        MinerSession session = sessions.get(player.getUniqueId());
        if (session == null) { notify(player, "no-active"); return; }
        if (!nearBoss(player)) { notify(player, "not-near-boss"); return; }

        double payout = session.pendingEarnings();
        int blocks = session.blocksMined();
        if (session.toolId() != null) returnDeposit(player, session.toolId());
        endSession(player, true);

        if (payout <= 0.0D) { notify(player, "nothing-to-pay"); return; }

        feature.plugin().economy().deposit(player, payout);
        feature.data().addCompleted(player, payout);
        int levelUps = feature.data().addXp(player, feature.configManager().xpPerBlock() * blocks);
        if (levelUps > 0) {
            feature.data().addPoints(player, levelUps);
            notify(player, "level-up", "level", String.valueOf(feature.data().level(player)));
        }
        notify(player, "finished", "pay", money(payout));
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.4f);
    }

    /** Przerwanie pracy: przy szefie bez kary, poza nim = kilof przepada i jest kara. */
    public void cancel(Player player) {
        MinerSession session = sessions.get(player.getUniqueId());
        if (session == null) { notify(player, "no-active"); return; }

        if (nearBoss(player) || session.toolId() == null) {
            if (session.toolId() != null) returnDeposit(player, session.toolId());
            endSession(player, true);
            notify(player, "cancelled", "job", feature.displayName());
            return;
        }
        penalise(player, session.toolId(), true);
    }

    /** Anulowanie bez kary i bez warunku bycia przy szefie (np. wyjście z serwera). */
    public void cancelWithoutPenalty(Player player) {
        MinerSession session = sessions.get(player.getUniqueId());
        if (session == null) { returnPickaxeAnywhere(player); return; }
        returnDeposit(player, session.toolId());
        endSession(player, false);
    }

    /** Zwrot kilofa i kaucji z dowolnego miejsca (np. przy wyjściu z serwera). */
    public boolean returnPickaxeAnywhere(Player player) {
        String owned = ownedPickaxe(player);
        if (owned == null) return false;
        returnDeposit(player, owned);
        return true;
    }

    /** Koniec sesji: sprzątanie kilofa, efektu, bossbara i slotu aktywnej pracy. */
    private void endSession(Player player, boolean message) {
        sessions.remove(player.getUniqueId());
        messageCooldowns.remove(player.getUniqueId());
        releasePlayerBlock(player);
        removeHaste(player);
        feature.items().removePickaxes(player);
        feature.plugin().bossBars().hide(player);
        feature.plugin().activeJobs().finish(player, feature.id());
        if (message) player.playSound(player.getLocation(), Sound.BLOCK_CHEST_CLOSE, 0.6f, 1.2f);
    }

    public void stopAll() {
        for (UUID id : List.copyOf(sessions.keySet())) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) endSession(player, false);
        }
        sessions.clear();
        messageCooldowns.clear();
        blockOwners.clear();
        playerBlocks.clear();
        blockLockStarts.clear();
        blockRespawns.values().forEach(BukkitTask::cancel);
        blockRespawns.clear();
    }

    // ---------------- WYPOŻYCZANIE KILOFÓW ----------------

    /** Wypożyczenie kilofa u szefa (kaucja). Zwraca true, gdy się udało. */
    public boolean rentPickaxe(Player player, String toolId) {
        MinerConfig config = feature.configManager();
        String id = toolId == null ? "" : toolId.toLowerCase();
        if (!config.hasTool(id)) return false;
        // Kilof wypożyczamy dopiero po rozpoczęciu pracy u szefa.
        if (!isWorking(player)) { notify(player, "rent-need-job"); return false; }
        if (!nearBoss(player)) { notify(player, "not-near-boss"); return false; }

        String owned = ownedPickaxe(player);
        if (owned != null) { notify(player, "pickaxe-owned", "tool", config.toolName(owned)); return false; }
        if (feature.data().level(player) < config.toolRequiredLevel(id)) {
            notify(player, "pickaxe-locked", "tool", config.toolName(id), "level", String.valueOf(config.toolRequiredLevel(id)));
            return false;
        }

        double deposit = config.toolDeposit(id);
        if (deposit > 0.0D && !feature.plugin().economy().canAfford(player, deposit)) {
            notify(player, "pickaxe-no-money", "deposit", money(deposit));
            return false;
        }
        if (deposit > 0.0D) feature.plugin().economy().withdraw(player, deposit);

        player.getInventory().addItem(feature.items().createPickaxe(id));

        MinerSession session = sessions.get(player.getUniqueId());
        if (session != null) session.setToolId(id);

        notify(player, "pickaxe-rented", "tool", config.toolName(id), "deposit", money(deposit));
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.4f);
        return true;
    }

    /** Oddanie kilofa u szefa - zwrot kaucji. */
    public boolean returnPickaxe(Player player) {
        String owned = ownedPickaxe(player);
        if (owned == null) { notify(player, "no-pickaxe"); return false; }
        if (!nearBoss(player)) { notify(player, "not-near-boss"); return false; }
        returnDeposit(player, owned);

        if (isWorking(player)) endSession(player, true);
        notify(player, "pickaxe-returned", "tool", feature.configManager().toolName(owned),
                "deposit", money(feature.configManager().toolDeposit(owned)));
        return true;
    }

    private void returnDeposit(Player player, String toolId) {
        double deposit = feature.configManager().toolDeposit(toolId);
        if (deposit > 0.0D) feature.plugin().economy().deposit(player, deposit);
        feature.items().removePickaxes(player);
    }

    /** Kara za zgubienie/próbę kradzieży kilofa. */
    public void penalise(Player player, String toolId, boolean endSession) {
        MinerConfig config = feature.configManager();
        double penalty = config.toolPenalty(toolId);
        if (penalty > 0.0D) feature.plugin().economy().withdraw(player, penalty);

        if (endSession) {
            if (isWorking(player)) endSession(player, true);
            else feature.items().removePickaxes(player);
        }
        notify(player, "pickaxe-penalty", "tool", config.toolName(toolId), "penalty", money(penalty));
        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 0.8f);
    }

    /** Id kilofa, który gracz ma przy sobie (albo null). */
    public String ownedPickaxe(Player player) {
        String held = feature.items().heldPickaxe(player);
        if (held != null) return held;
        for (ItemStack item : player.getInventory().getContents()) {
            String id = feature.items().pickaxeId(item);
            if (id != null) return id;
        }
        return null;
    }

    // ---------------- PRACA: KOPANIE ----------------

    /**
     * Wykopanie bloku w strefie: blok znika, zarobek dopisuje się do wypłaty,
     * a po cooldownie strefy blok odradza się jako ten sam surowiec.
     */
    public void work(Player player, Block block) {
        MinerSession session = sessions.get(player.getUniqueId());
        if (session == null) return;

        MineZone zone = findZone(block.getLocation());
        if (zone == null) { notify(player, "zone-other"); return; }

        MinerConfig config = feature.configManager();
        if (feature.data().level(player) < zone.requiredLevel()) {
            notify(player, "zone-locked", "level", String.valueOf(zone.requiredLevel()));
            return;
        }

        // Generator jest głównym źródłem pracy: bez niego w strefie nie da się kopać.
        if (!config.generatorReady(zone.id())) { notify(player, "generator-off"); return; }

        Material material = block.getType();
        if (!MinerConfig.isMinable(material)) return;

        // Zarobek liczymy z kilofa, który gracz trzyma w ręce.
        String toolId = feature.items().heldPickaxe(player);
        if (toolId != null) session.setToolId(toolId);
        double toolMultiplier = toolId == null ? 1.0D : config.toolPayoutMultiplier(toolId);

        // „Szczęście górnika”: szansa na podwójny zarobek z bloku.
        double luck = 1.0D;
        if (Math.random() < config.skillEffect(player, "szczescie_gornika", "double-drop-chance-per-level", 0.10D)) luck = 2.0D;

        double value = config.price(material) * zone.payoutMultiplier() * toolMultiplier
                * (1.0D + config.skillEffect(player, "bogata_zyła", "payout-bonus-per-level", 0.10D)) * luck;

        session.addEarnings(value);

        // Bonus: szansa (z configu), że przy okazji wypadnie dodatkowa ruda.
        Material bonusOre = config.rollOreDrop();
        if (bonusOre != null) giveOreDrop(player, bonusOre);

        Location location = block.getLocation();
        block.setType(Material.AIR, false);
        blockOwners.remove(location);
        playerBlocks.remove(player.getUniqueId());
        session.addBlock();
        // Cichy, przyjemny dźwięk za każdy wykopany blok (konfigurowalny w sounds.block-mined).
        feature.playSound(player, "block-mined", Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 0.35f, 1.25f);
        scheduleBlockRespawn(zone, location, material);
    }

    /** Odrodzenie pojedynczego bloku po cooldownie strefy (z ewentualnym losowaniem z generatora). */
    private void scheduleBlockRespawn(MineZone zone, Location location, Material material) {
        if (blockRespawns.containsKey(location)) return;
        World world = location.getWorld();
        if (world == null) return;

        // Generator (tryb "blok" albo "oboje"): losujemy surowiec zamiast wracać do bazowego.
        Material respawn = material;
        if (!"strefa".equals(feature.configManager().generatorMode(zone.id()))) {
            Material rolled = feature.configManager().rollMaterial(zone.id());
            if (rolled != null) respawn = rolled;
        }

        long delay = zone.respawnSeconds() * 20L;
        Material target = respawn;
        BukkitTask task = feature.plugin().getServer().getScheduler().runTaskLater(feature.plugin(), () -> {
            blockRespawns.remove(location);
            world.getBlockAt(location).setType(target, false);
        }, delay);
        blockRespawns.put(location, task);
    }

    /** Ręczne odnowienie strefy (stawia wszystkie bloki i anuluje odliczania). */
    public boolean resetZone(String id) {
        MineZone zone = zoneCache.get(id.toLowerCase());
        if (zone == null) return false;

        World world = zone.pos1().getWorld();
        if (world == null) return false;

        // Generator (tryb "strefa" albo "oboje"): każdy blok dostaje wylosowany surowiec.
        boolean generate = !"blok".equals(feature.configManager().generatorMode(zone.id()));

        for (MineZone.Slot slot : zone.slots()) {
            Location location = new Location(world, slot.x(), slot.y(), slot.z());
            BukkitTask pending = blockRespawns.remove(location);
            if (pending != null) pending.cancel();

            Material target = slot.base();
            if (generate) {
                Material rolled = feature.configManager().rollMaterial(zone.id());
                if (rolled != null) target = rolled;
            }
            world.getBlockAt(location).setType(target, false);
        }
        return true;
    }

    /** Odnowienie wszystkich stref. */
    public int resetAllZones() {
        int count = 0;
        for (String id : List.copyOf(zoneCache.keySet())) {
            if (resetZone(id)) count++;
        }
        return count;
    }

    /** Ile bloków strefy czeka na odrodzenie. */
    public int pendingRespawns(MineZone zone) {
        World world = zone.pos1().getWorld();
        if (world == null) return 0;
        int count = 0;
        for (MineZone.Slot slot : zone.slots()) {
            if (blockRespawns.containsKey(new Location(world, slot.x(), slot.y(), slot.z()))) count++;
        }
        return count;
    }

    /**
     * Dodatkowa ruda trafia do ekwipunku, a gdy jest pełny - na ziemię obok gracza
     * (żeby bonus nigdy nie przepadał).
     */
    private void giveOreDrop(Player player, Material ore) {
        ItemStack item = new ItemStack(ore, 1);
        var leftovers = player.getInventory().addItem(item);

        for (ItemStack leftover : leftovers.values()) {
            if (leftover == null || leftover.getType().isAir()) continue;
            player.getWorld().dropItemNaturally(player.getLocation(), leftover);
        }

        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.5f, 1.6f);
        if (feature.configManager().oreDropCommunicate()) {
            notify(player, "ore-drop", "ore", MinerConfig.shortOreName(ore));
        }
    }

    // ---------------- ULEPSZENIA ----------------

    public void upgradeSkill(Player player, String skillId) {
        MinerConfig config = feature.configManager();
        if (!config.hasSkill(skillId)) { notify(player, "skill-unknown"); return; }

        String id = skillId.toLowerCase();
        int required = config.skillRequiredPlayerLevel(id);
        if (feature.data().level(player) < required) { notify(player, "skill-locked", "level", String.valueOf(required)); return; }

        int current = feature.data().skillLevel(player, id);
        int max = config.skillMaxLevel(id);
        if (current >= max) { notify(player, "skill-max"); return; }

        int cost = config.skillCost(id, current + 1);
        if (feature.data().points(player) < cost) { notify(player, "skill-no-points", "cost", String.valueOf(cost)); return; }

        feature.data().setPoints(player, feature.data().points(player) - cost);
        feature.data().setSkillLevel(player, id, current + 1);
        notify(player, "skill-upgraded", "skill", config.skillName(id), "level", String.valueOf(current + 1));
        if (isWorking(player)) applyHaste(player); // poziom pośpiechu mógł się zmienić
    }

    // ---------------- POŚPIECH ----------------

    public void applyHaste(Player player) {
        int amplifier = feature.configManager().hasteAmplifier(player);
        if (amplifier < 0) { removeHaste(player); return; }
        // Bez cząsteczek i bez ikony - tylko efekt szybszego kopania.
        player.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 5 * 20, amplifier, false, false, false));
    }

    private void removeHaste(Player player) {
        if (player.hasPotionEffect(PotionEffectType.HASTE)) player.removePotionEffect(PotionEffectType.HASTE);
    }

    // ---------------- KONTROLA: WYJŚCIE Z KOPALNI Z KILOFEM ----------------

    private void tickCheck() {
        for (UUID id : List.copyOf(sessions.keySet())) {
            Player player = Bukkit.getPlayer(id);
            if (player == null || !player.isOnline()) continue;

            MinerSession session = sessions.get(id);
            if (session == null) continue;

            applyHaste(player); // odświeżamy efekt pośpiechu
            cleanBlockLocks(player);

            // Luka: gracz mógł pozbyć się kilofa (ramka na przedmiot, stojak, lejek itd.),
            // żeby wypożyczyć kolejny bez oddawania poprzedniego. Sprawdzamy to cyklicznie.
            if (session.toolId() != null && ownedPickaxe(player) == null) {
                penalise(player, session.toolId(), true);
                continue;
            }

            if (nearBoss(player)) continue;
            if (!feature.configManager().mineSet()) continue;
            if (inMine(player.getLocation())) continue;

            // Wyszedł z kopalni z kilofem - kara.
            if (feature.configManager().confiscateOnLeave()) penalise(player, session.toolId(), true);
            else notify(player, "not-near-boss");
        }
    }

    /**
     * Zdejmuje nieaktualne blokady gracza: blok zniknął, przestał być surowcem
     * albo gracz odszedł dalej niż 8 bloków (np. kliknął i uciekł).
     */
    private void cleanBlockLocks(Player player) {
        Location location = playerBlocks.get(player.getUniqueId());
        if (location == null) return;

        boolean gone = location.getWorld() == null
                || !MinerConfig.isMinable(location.getBlock().getType())
                || !location.getWorld().equals(player.getWorld())
                || location.distance(player.getLocation()) > 8.0D
                || feature.items().heldPickaxe(player) == null;  // odłożył kilof = nie kopie

        long started = blockLockStarts.getOrDefault(player.getUniqueId(), System.currentTimeMillis());
        boolean tooLong = System.currentTimeMillis() - started > BLOCK_LOCK_MAX_MS;

        if (gone || tooLong) releasePlayerBlock(player);
    }

    public boolean inMine(Location location) {
        if (location == null) return false;
        Location a = feature.configManager().minePos1(), b = feature.configManager().minePos2();
        if (a == null || b == null || a.getWorld() == null || !a.getWorld().equals(location.getWorld())) return false;

        int minX = Math.min(a.getBlockX(), b.getBlockX()), maxX = Math.max(a.getBlockX(), b.getBlockX());
        int minY = Math.min(a.getBlockY(), b.getBlockY()), maxY = Math.max(a.getBlockY(), b.getBlockY());
        int minZ = Math.min(a.getBlockZ(), b.getBlockZ()), maxZ = Math.max(a.getBlockZ(), b.getBlockZ());

        return location.getBlockX() >= minX && location.getBlockX() <= maxX
                && location.getBlockY() >= minY && location.getBlockY() <= maxY
                && location.getBlockZ() >= minZ && location.getBlockZ() <= maxZ;
    }

    /** Czy gracz stoi przy którymkolwiek NPC tej pracy. */
    public boolean nearBoss(Player player) {
        double radius = feature.configManager().bossRadius();
        for (Location npc : feature.configManager().npcLocations()) {
            if (npc.getWorld() == null) continue;
            if (npc.getWorld().equals(player.getWorld()) && npc.distance(player.getLocation()) <= radius) return true;
        }
        return false;
    }

    /** Czy choć jedna strefa ma włączony generator z surowcami (bez tego praca nie działa). */
    public boolean hasReadyGenerator() {
        for (String id : zoneCache.keySet()) {
            if (feature.configManager().generatorReady(id)) return true;
        }
        return false;
    }

    /** Czy gracz spełnia wymagania strefy (poziom pracy albo uprawnienia z omijaniem). */
    public boolean canEnter(Player player, MineZone zone) {
        if (zone == null) return true;
        if (feature.data().level(player) >= zone.requiredLevel()) return true;
        return player.hasPermission("miner.admin") && feature.configManager().adminBypassZoneLock();
    }

    /** Strefa, do której należy pozycja (albo null). */
    public MineZone findZone(Location location) {
        for (Map.Entry<String, Bounds> entry : boundsCache.entrySet()) {
            if (entry.getValue().contains(location)) return zoneCache.get(entry.getKey());
        }
        return null;
    }

    public MineZone zone(String id) { return zoneCache.get(id.toLowerCase()); }

    /** Ile stref jest wczytanych w pamięci (do diagnostyki). */
    public int zoneCount() { return zoneCache.size(); }

    // ---------------- KOMUNIKATY Z COOLDOWNEM ----------------

    /**
     * Komunikat z cooldownem - szybkie klikanie kilofem nie spamuje czatu.
     * @param placeholderPairs pary: klucz, wartość (np. "level", "3" dla {level})
     */
    public void notify(Player player, String key, String... placeholderPairs) {
        long cooldown = feature.configManager().messageCooldownMillis();
        if (cooldown <= 0L) { feature.texts().send(player, key, placeholderPairs); return; }

        long now = System.currentTimeMillis();
        Long last = messageCooldowns.get(player.getUniqueId());
        if (last != null && now - last < cooldown) return;
        messageCooldowns.put(player.getUniqueId(), now);
        feature.texts().send(player, key, placeholderPairs);
    }

    // ---------------- BOSSBAR ----------------

    private void startBossBar(Player player) {
        feature.plugin().bossBars().show(player, feature.id(), new JobBossBarProvider() {
            @Override public Component title(Player p, Duration elapsed) {
                MinerSession session = sessions.get(p.getUniqueId());
                double earned = session == null ? 0.0D : session.pendingEarnings();
                int blocks = session == null ? 0 : session.blocksMined();
                return BossBarUtil.text("§7§lGórnik §8| §fCzas: §7" + BossBarUtil.time(elapsed)
                        + " §8| §fZarobek: §6$" + money(earned)
                        + " §8| §fBloków: §e" + blocks);
            }

            /** Pasek = postęp do następnego poziomu pracy. */
            @Override public float progress(Player p, Duration elapsed) {
                int level = feature.data().level(p);
                if (level >= feature.configManager().maxLevel()) return 1.0F;
                int required = feature.configManager().xpForLevel(level);
                if (required <= 0) return 0.0F;
                return Math.max(0.0F, Math.min(1.0F, (float) feature.data().xp(p) / (float) required));
            }

            @Override public BossBar.Color color() { return BossBar.Color.WHITE; }
        });
    }

    private static String money(double amount) {
        return String.format(Locale.US, "%.2f", amount);
    }
}
