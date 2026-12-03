package pl.skyrise.jobs.features.archeology.managers;

import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.BrushableBlock;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import pl.skyrise.jobs.core.bossbar.BossBarUtil;
import pl.skyrise.jobs.core.bossbar.JobBossBarProvider;
import pl.skyrise.jobs.features.archeology.ArcheologyFeature;
import pl.skyrise.jobs.features.archeology.model.ArcheologySession;
import pl.skyrise.jobs.features.archeology.model.LootEntry;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Serce pracy Archeolog: start/zakończenie, czyszczenie podejrzanych bloków
 * (vanilla mechanika pędzla), odradzanie bloków i własność wyrzuconych znalezisk.
 */
public final class ArcheologyManager {

    /** Co ile ticków działa zadanie pracy (10 = 0.5 s). */
    private static final int TICK_INTERVAL = 10;
    /** Po ilu tickach porzucamy przerwane czyszczenie bloku (zwalnia blokadę). */
    private static final int PENDING_TIMEOUT_TICKS = 20 * 60;
    /** Jak długo czekamy na entity wyrzuconego znaleziska. */
    private static final int DROP_CLAIM_TICKS = 40;
    /** W jakiej odległości od szefa można oddać znaleziska. */
    private static final double BOSS_RADIUS = 8.0D;
    /** Co ile milisekund można zagrać dźwięk odmowy (żeby nie spamować). */
    private static final long DENY_SOUND_COOLDOWN_MS = 6000L;

    private final ArcheologyFeature feature;

    private final Map<UUID, ArcheologySession> sessions = new ConcurrentHashMap<>();
    /** Bloki stanowiska: typ podejrzanego bloku i łup, który w nim siedzi. */
    private final Map<Location, BlockInfo> blocks = new ConcurrentHashMap<>();
    /** Bloki aktualnie czyszczone (blokada dla innych graczy). */
    private final Map<Location, Pending> pending = new HashMap<>();
    /** Wyrzucone znalezisko (entity UUID) -> gracz, który je wykopał. */
    private final Map<UUID, UUID> findOwners = new ConcurrentHashMap<>();
    /** Miejsca, przy których przed chwilą wypadło znalezisko (czekamy na entity). */
    private final Map<Location, PendingDrop> pendingDrops = new HashMap<>();
    /** Ostatni dźwięk odmowy per gracz (cooldown). */
    private final Map<UUID, Long> denySoundCooldown = new HashMap<>();

    private BukkitTask task;
    private long currentTick;
    /** Zbuforowany obrys stanowiska - tick nie czyta configu przy każdym graczu. */
    private RegionCache regionCache;

    private record BlockInfo(Material type, LootEntry loot) {
    }

    private record Pending(UUID playerId, long startTick) {
    }

    private record PendingDrop(UUID playerId, Material material, long expireTick) {
    }

    public ArcheologyManager(ArcheologyFeature feature) { this.feature = feature; }

    public boolean isWorking(Player player) { return sessions.containsKey(player.getUniqueId()); }
    public ArcheologySession session(Player player) { return sessions.get(player.getUniqueId()); }

    /**
     * Odświeża zbuforowany obrys stanowiska (przy starcie i po reloadzie configu).
     */
    public void refreshRegionCache() {
        this.regionCache = RegionCache.load(feature.configManager());
    }

    public void startTask() {
        stopTask();
        refreshRegionCache();
        task = new BukkitRunnable() { @Override public void run() { tick(); } }.runTaskTimer(feature.plugin(), 0L, TICK_INTERVAL);
    }

    public void stopTask() { if (task != null) task.cancel(); task = null; }

    // ---------------- START / KONIEC ----------------

    public void start(Player player) {
        if (isWorking(player)) { feature.texts().send(player, "already-active", "job", feature.displayName()); return; }
        if (!feature.configManager().regionSet()) { feature.texts().send(player, "no-region"); return; }
        if (feature.configManager().loot().isEmpty()) { feature.texts().send(player, "no-loot"); return; }

        if (!hasFreeSlot(player)) { feature.texts().send(player, "no-space", "slots", "1"); return; }
        if (!feature.plugin().activeJobs().tryStart(player, feature.id(), feature.displayName(), false)) return;

        sessions.put(player.getUniqueId(), new ArcheologySession());
        player.getInventory().addItem(feature.items().createBrush());
        startBossBar(player);
        feature.texts().send(player, "started", "job", feature.displayName());
    }

    /** Oddanie znalezisk szefowi: przedmioty znikają z ekwipunku, gracz dostaje wypłatę. */
    public void finish(Player player) {
        ArcheologySession session = sessions.remove(player.getUniqueId());
        if (session == null) { feature.texts().send(player, "no-active"); return; }
        if (!nearBoss(player)) {
            sessions.put(player.getUniqueId(), session);
            feature.texts().send(player, "not-near-boss");
            return;
        }

        int handedOver = 0;
        double pay = 0.0D;
        int xp = 0;
        for (ArcheologySession.Find find : session.finds()) {
            ItemStack item = find.item().clone();
            int left = player.getInventory().removeItem(item).values().stream().mapToInt(ItemStack::getAmount).sum();
            int removed = item.getAmount() - left;
            if (removed <= 0) continue;

            handedOver += removed;
            pay += find.payout() * removed;
            xp += find.xp() * removed;
        }

        endSession(player);

        if (handedOver <= 0) { feature.texts().send(player, "nothing-to-hand-over"); return; }

        pay *= 1.0D + skillBonus(player, "antiquarian", "payout-bonus-per-level", 0.10D);

        feature.plugin().economy().deposit(player, pay);
        feature.data().addCompleted(player, pay);
        int levelUps = feature.data().addXp(player, xp + feature.configManager().xpPerFind() * handedOver);
        if (levelUps > 0) feature.data().addPoints(player, levelUps);

        feature.texts().send(player, "finished", "count", String.valueOf(handedOver), "pay", money(pay));
        if (levelUps > 0) feature.texts().send(player, "level-up", "level", String.valueOf(feature.data().level(player)));
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.4f);
    }

    public void cancel(Player player) {
        if (!isWorking(player)) return;
        endSession(player);
        feature.texts().send(player, "cancelled", "job", feature.displayName());
    }

    public void stopAll() {
        for (UUID id : List.copyOf(sessions.keySet())) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) endSession(player);
        }
        sessions.clear();
    }

    /** Wspólne sprzątanie po zakończeniu pracy: pędzel, bossbar, slot aktywnej pracy. */
    private void endSession(Player player) {
        sessions.remove(player.getUniqueId());
        feature.items().removeBrush(player);
        feature.plugin().bossBars().hide(player);
        feature.plugin().activeJobs().finish(player, feature.id());
    }

    private boolean hasFreeSlot(Player player) {
        for (ItemStack item : player.getInventory().getStorageContents()) if (item == null || item.getType().isAir()) return true;
        return false;
    }

    public boolean nearBoss(Player player) {
        Location npc = feature.configManager().npcLocation();
        if (npc == null || npc.getWorld() == null) return true; // brak NPC - nie blokujemy oddania
        if (!player.getWorld().equals(npc.getWorld())) return false;
        return player.getLocation().distance(npc) <= BOSS_RADIUS;
    }

    // ---------------- PĘDZEL ----------------

    /** Informuje gracza, że pędzel się zużył i gdzie kupić nowy. */
    public void notifyBrushBroken(Player player) {
        if (!isWorking(player)) return;
        ArcheologySession session = sessions.get(player.getUniqueId());
        if (session != null) session.brushHeld(false);
        feature.texts().send(player, "brush-broken", "price", money(feature.configManager().brushPrice()));
    }

    /** Kupuje nowy pędzel u szefa (gdy stary się zużył). */
    public void buyBrush(Player player) {
        if (!isWorking(player)) { feature.texts().send(player, "no-active"); return; }
        if (!nearBoss(player)) { feature.texts().send(player, "brush-buy-far"); return; }

        double price = feature.configManager().brushPrice();
        String priceText = money(price);

        if (price > 0 && !feature.plugin().economy().canAfford(player, price)) {
            feature.texts().send(player, "brush-buy-no-money", "price", priceText);
            return;
        }
        boolean freeSlot = false;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item == null || item.getType().isAir()) { freeSlot = true; break; }
        }
        if (!freeSlot) { feature.texts().send(player, "brush-buy-no-space"); return; }

        if (price > 0 && !feature.plugin().economy().withdraw(player, price)) {
            feature.texts().send(player, "brush-buy-no-money", "price", priceText);
            return;
        }

        player.getInventory().addItem(feature.items().createBrush());
        ArcheologySession session = sessions.get(player.getUniqueId());
        if (session != null) session.brushHeld(true);
        feature.texts().send(player, "brush-bought", "price", priceText);
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.4f);
    }

    // ---------------- CZYSZCZENIE BLOKÓW ----------------

    /**
     * Gracz zaczął czyścić blok pędzlem (animację i wyrzucenie łupu robi vanilla).
     *
     * @return false, gdy blok czyści już ktoś inny - wtedy użycie jest blokowane
     */
    public boolean registerBrushing(Player player, Block block) {
        if (!isWorking(player)) return true;
        if (!feature.configManager().isExcavatable(block.getType())) return true;

        Location location = block.getLocation();
        ArcheologySession session = sessions.get(player.getUniqueId());

        // Gracz ma przypisany jeden blok - dopóki go nie skończy, nie może czyścić innego
        // (inaczej zostawiałby po sobie zablokowane bloki dla innych).
        if (session != null) {
            Location locked = session.lockedBlock();
            if (locked == null) session.lockedBlock(location);
            else if (!locked.equals(location)) {
                playDenySound(player);
                return false;
            }
        }

        Pending existing = pending.get(location);
        if (existing != null && !existing.playerId().equals(player.getUniqueId())) return false;

        BlockInfo info = blocks.get(location);
        if (info == null) {
            info = new BlockInfo(block.getType(), feature.configManager().rollLoot());
            blocks.put(location, info);
        }
        // Pewność, że w bloku fizycznie jest łup (starsze bloki mogły być puste).
        applyLoot(block, info.loot());
        if (existing == null) pending.put(location, new Pending(player.getUniqueId(), currentTick));
        return true;
    }

    /** Zamienia zwykły piasek/żwir na stanowisku w podejrzane bloki. */
    public int createSuspiciousBlocks(int amount) {
        List<Block> candidates = new ArrayList<>();
        for (Block block : regionBlocks()) {
            Material type = block.getType();
            if (type == Material.SAND && feature.configManager().allowSuspiciousSand()) candidates.add(block);
            else if (type == Material.GRAVEL && feature.configManager().allowSuspiciousGravel()) candidates.add(block);
        }
        if (candidates.isEmpty()) return 0;

        int created = 0;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int target = Math.min(amount, candidates.size());
        int guard = 0;
        while (created < target && guard++ < target * 20) {
            Block block = candidates.get(random.nextInt(candidates.size()));
            if (feature.configManager().isExcavatable(block.getType())) continue;
            makeSuspicious(block);
            created++;
        }
        return created;
    }

    /** Wkłada świeży łup do każdego podejrzanego bloku na stanowisku (komenda naprawcza). */
    public int refreshBlockLoot() {
        int updated = 0;
        for (Block block : regionBlocks()) {
            if (!feature.configManager().isExcavatable(block.getType())) continue;
            LootEntry loot = feature.configManager().rollLoot();
            applyLoot(block, loot);
            blocks.put(block.getLocation(), new BlockInfo(block.getType(), loot));
            updated++;
        }
        return updated;
    }

    private void makeSuspicious(Block block) {
        Material suspicious = block.getType() == Material.GRAVEL ? Material.SUSPICIOUS_GRAVEL : Material.SUSPICIOUS_SAND;
        LootEntry loot = feature.configManager().rollLoot();
        block.setType(suspicious, false);
        applyLoot(block, loot);
        blocks.put(block.getLocation(), new BlockInfo(suspicious, loot));
    }

    /**
     * Chowamy łup w bloku (block entity BrushableBlock) - po wyczyszczeniu
     * vanilla mechanika pędzla wyrzuca go na ziemię.
     */
    private void applyLoot(Block block, LootEntry loot) {
        try {
            BlockState state = block.getState();
            if (state instanceof BrushableBlock brushable) {
                brushable.setItem(loot == null ? new ItemStack(Material.AIR) : loot.createItem());
                brushable.update();
            }
        } catch (Throwable throwable) {
            feature.plugin().getLogger().warning("[archeology] Nie udało się włożyć łupu do bloku: " + throwable.getMessage());
        }
    }

    // ---------------- UMIEJĘTNOŚCI ----------------

    /** Kupuje kolejny poziom ulepszenia (punkty + wymagany poziom pracy). */
    public void upgradeSkill(Player player, String skillId) {
        ArcheologyConfig config = feature.configManager();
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
        if (feature.data().points(player) < cost) {
            feature.texts().send(player, "skill-no-points", "cost", String.valueOf(cost));
            return;
        }

        feature.data().setPoints(player, feature.data().points(player) - cost);
        feature.data().setSkillLevel(player, id, current + 1);
        feature.texts().send(player, "skill-upgraded", "skill", config.skillName(id), "level", String.valueOf(current + 1));
    }

    /** Wartość efektu ulepszenia: poziom × wartość z configu. */
    public double skillBonus(Player player, String skillId, String key, double perLevelDefault) {
        if (!isWorking(player)) return 0.0D;
        int level = feature.data().skillLevel(player, skillId);
        if (level <= 0) return 0.0D;
        return level * feature.configManager().skillValue(skillId, key, perLevelDefault);
    }

    /** "Wprawne oko": szansa na dodatkowe znalezisko z tego samego bloku. */
    private void tryExtraFind(Player player, ArcheologySession session, LootEntry loot) {
        double chance = skillBonus(player, "keen_eye", "extra-loot-chance-per-level", 0.10D);
        if (chance <= 0.0D || Math.random() >= chance) return;

        ItemStack extra = loot.createItem();
        session.addFind(new ArcheologySession.Find(extra, loot.payout(), loot.xp()));
        var leftovers = player.getInventory().addItem(extra);
        for (ItemStack leftover : leftovers.values()) player.getWorld().dropItemNaturally(player.getLocation(), leftover);
        feature.texts().send(player, "found", "item", loot.name().isBlank() ? loot.material().name() : loot.name(),
                "pay", money(loot.payout()));
    }

    // ---------------- WŁASNOŚĆ ZNALEZISK ----------------

    /** Zapamiętuje, że przy tym bloku zaraz wypadnie znalezisko gracza. */
    private void registerDrop(Location location, UUID playerId, Material material) {
        if (!feature.configManager().claimFinds()) return;
        pendingDrops.put(location, new PendingDrop(playerId, material, currentTick + DROP_CLAIM_TICKS));
    }

    /** Czy gracz może podnieść to znalezisko. */
    public boolean canPickUp(Player player, UUID itemUuid) {
        if (!feature.configManager().claimFinds()) return true;
        UUID owner = findOwners.get(itemUuid);
        return owner == null || owner.equals(player.getUniqueId());
    }

    public boolean isClaimed(UUID itemUuid) { return findOwners.containsKey(itemUuid); }

    /**
     * Dźwięk odmowy ("zły wieśniak") z cooldownem 6 s - bez tego spamuje,
     * bo gracz próbuje podnieść cudze znalezisko nawet kilka razy na sekundę.
     */
    public void playDenySound(Player player) {
        long now = System.currentTimeMillis();
        Long last = denySoundCooldown.get(player.getUniqueId());
        if (last != null && now - last < DENY_SOUND_COOLDOWN_MS) return;

        denySoundCooldown.put(player.getUniqueId(), now);
        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 0.8f);
    }
    public void clearFind(UUID itemUuid) { findOwners.remove(itemUuid); }

    /** Zwalnia blok przypisany do gracza (np. gdy zgubi pędzel po oddaleniu się). */
    public void releaseBrushLock(Player player) {
        pending.values().removeIf(brush -> brush.playerId().equals(player.getUniqueId()));
        ArcheologySession session = sessions.get(player.getUniqueId());
        if (session != null) session.clearLockedBlock();
    }

    /** Po wyjściu gracza jego znaleziska i blokady bloków stają się wolne. */
    public void releasePlayer(UUID playerId) {
        denySoundCooldown.remove(playerId);
        findOwners.values().removeIf(owner -> owner.equals(playerId));
        pending.values().removeIf(brush -> brush.playerId().equals(playerId));
    }

    // ---------------- TICK ----------------

    private void tick() {
        currentTick += TICK_INTERVAL;
        claimDroppedFinds();
        checkWorkDistance();
        if (pending.isEmpty()) return;

        Iterator<Map.Entry<Location, Pending>> iterator = pending.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Location, Pending> entry = iterator.next();
            if (currentTick - entry.getValue().startTick() > PENDING_TIMEOUT_TICKS) { iterator.remove(); continue; }

            Location location = entry.getKey();
            Block block = location.getBlock();
            if (feature.configManager().isExcavatable(block.getType())) continue; // wciąż podejrzany = czyszczenie trwa

            // Blok przestał być podejrzany -> czyszczenie zakończone.
            iterator.remove();
            handleExcavated(playerOf(entry.getValue()), location, blocks.get(location));
        }
    }

    private Player playerOf(Pending pendingBrush) {
        return Bukkit.getPlayer(pendingBrush.playerId());
    }

    private void handleExcavated(Player player, Location location, BlockInfo info) {
        if (player != null) {
            ArcheologySession session = sessions.get(player.getUniqueId());
            if (session != null && location.equals(session.lockedBlock())) session.clearLockedBlock();
        }
        if (info != null && player != null) {
            ArcheologySession session = sessions.get(player.getUniqueId());
            if (session != null) {
                if (info.loot() == null) {
                    feature.texts().send(player, "nothing-found");
                } else {
                    session.addFind(new ArcheologySession.Find(info.loot().createItem(), info.loot().payout(), info.loot().xp()));
                    registerDrop(location, player.getUniqueId(), info.loot().material());
                    tryExtraFind(player, session, info.loot());
                    feature.texts().send(player, "found",
                            "item", info.loot().name().isBlank() ? info.loot().material().name() : info.loot().name(),
                            "pay", money(info.loot().payout()));
                }
                player.playSound(player.getLocation(), Sound.ITEM_BRUSH_BRUSHING_GENERIC, 1f, 1.2f);
            }
        }
        scheduleRespawn(location, info == null ? Material.SUSPICIOUS_SAND : info.type());
    }

    /**
     * Po oddaleniu się od stanowiska pędzel znika (z komunikatem), a po powrocie wraca.
     * Znaleziska zostają u gracza - może je oddać szefowi.
     */
    private void checkWorkDistance() {
        if (regionCache == null || sessions.isEmpty()) return; // stanowisko nie ustawione
        int radius = regionCache.radius();
        if (radius < 0) return; // wartość ujemna = funkcja wyłączona

        for (Map.Entry<UUID, ArcheologySession> entry : sessions.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null || !player.isOnline()) continue;

            ArcheologySession session = entry.getValue();
            // Dystans liczony od obrysu stanowiska (z bufora, bez czytania configu).
            boolean far = regionCache.distanceFrom(player.getLocation()) > radius;

            if (far && session.brushHeld()) {
                feature.items().removeBrush(player);
                releaseBrushLock(player);
                session.brushHeld(false);
                feature.texts().send(player, "brush-forgotten");
            } else if (!far && !session.brushHeld()) {
                // Powrót na stanowisko - oddajemy pędzel, żeby praca nie utknęła.
                player.getInventory().addItem(feature.items().createBrush());
                session.brushHeld(true);
            }
        }
    }

    /**
     * Przypisuje wyrzucone przez vanilla przedmioty do gracza, który wykopał blok,
     * żeby nikt inny nie mógł ich podnieść.
     */
    private void claimDroppedFinds() {
        if (pendingDrops.isEmpty()) return;

        Iterator<Map.Entry<Location, PendingDrop>> iterator = pendingDrops.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Location, PendingDrop> entry = iterator.next();
            PendingDrop drop = entry.getValue();
            if (currentTick > drop.expireTick()) { iterator.remove(); continue; }

            Location location = entry.getKey();
            for (org.bukkit.entity.Entity entity : location.getWorld().getNearbyEntities(location, 2.0D, 2.0D, 2.0D)) {
                if (!(entity instanceof Item item)) continue;
                if (item.getItemStack().getType() != drop.material()) continue;
                if (findOwners.containsKey(item.getUniqueId())) continue;

                findOwners.put(item.getUniqueId(), drop.playerId());
                iterator.remove();
                break;
            }
        }
    }

    /** Po wykopaniu blok wraca jako podejrzany z nowym łupem. */
    private void scheduleRespawn(Location location, Material type) {
        feature.plugin().getServer().getScheduler().runTaskLater(feature.plugin(), () -> {
            Block block = location.getBlock();
            boolean freeSpace = block.getType().isAir()
                    || block.getType() == Material.SAND
                    || block.getType() == Material.GRAVEL
                    || feature.configManager().isExcavatable(block.getType());
            if (!freeSpace) return;

            LootEntry loot = feature.configManager().rollLoot();
            block.setType(type, false);
            applyLoot(block, loot);
            blocks.put(block.getLocation(), new BlockInfo(type, loot));
        }, feature.configManager().respawnSeconds() * 20L);
    }

    // ---------------- POMOCNICZE ----------------

    /** Wszystkie bloki stanowiska. Pusta lista, gdy region nie jest ustawiony. */
    private List<Block> regionBlocks() {
        if (!feature.configManager().regionSet()) return List.of();

        Location a = feature.configManager().pos1(), b = feature.configManager().pos2();
        int minX = Math.min(a.getBlockX(), b.getBlockX()), maxX = Math.max(a.getBlockX(), b.getBlockX());
        int minY = Math.min(a.getBlockY(), b.getBlockY()), maxY = Math.max(a.getBlockY(), b.getBlockY());
        int minZ = Math.min(a.getBlockZ(), b.getBlockZ()), maxZ = Math.max(a.getBlockZ(), b.getBlockZ());

        List<Block> result = new ArrayList<>();
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) result.add(a.getWorld().getBlockAt(x, y, z));
            }
        }
        return result;
    }

    private void startBossBar(Player player) {
        feature.plugin().bossBars().show(player, feature.id(), new JobBossBarProvider() {
            @Override public net.kyori.adventure.text.Component title(Player p, Duration elapsed) {
                ArcheologySession session = sessions.get(p.getUniqueId());
                int finds = session == null ? 0 : session.findCount();
                double value = session == null ? 0.0D : session.totalValue();
                return BossBarUtil.text("#e8e005§lArcheolog §7| §fCzas: #e8e005" + BossBarUtil.time(elapsed)
                        + " §7| §fZnaleziska: §e" + finds + " §7| §fWartość: §a$" + money(value));
            }
            @Override public float progress(Player p, Duration elapsed) {
                ArcheologySession session = sessions.get(p.getUniqueId());
                return session == null ? 0f : (float) Math.min(1.0D, session.findCount() / 10.0D);
            }
            @Override public BossBar.Color color() { return BossBar.Color.YELLOW; }
        });
    }

    private String money(double amount) {
        return String.format(java.util.Locale.US, "%.2f", amount);
    }

    /**
     * Zbuforowany obrys stanowiska + promień pracy. Odświeżany przy starcie i reloadzie,
     * żeby tick nie parsował configu i współrzędnych za każdym razem.
     */
    private record RegionCache(org.bukkit.World world,
                               double minX, double minY, double minZ,
                               double maxX, double maxY, double maxZ,
                               int radius) {

        static RegionCache load(ArcheologyConfig config) {
            if (!config.regionSet()) return null;
            Location a = config.pos1(), b = config.pos2();
            if (a.getWorld() == null) return null;

            return new RegionCache(a.getWorld(),
                    Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()),
                    Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ()),
                    config.workRadius());
        }

        /** 0 gdy gracz jest w środku, w przeciwnym razie odległość od najbliższej ścianki. */
        double distanceFrom(Location location) {
            if (location == null || location.getWorld() == null || !location.getWorld().equals(world)) return Double.MAX_VALUE;

            double dx = Math.max(Math.max(minX - location.getX(), location.getX() - maxX), 0.0D);
            double dy = Math.max(Math.max(minY - location.getY(), location.getY() - maxY), 0.0D);
            double dz = Math.max(Math.max(minZ - location.getZ(), location.getZ() - maxZ), 0.0D);
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
    }
}
