package pl.skyrise.jobs.features.gardener.managers;

import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import pl.skyrise.jobs.core.gui.Gui;
import pl.skyrise.jobs.core.gui.GuiButton;
import pl.skyrise.jobs.core.util.ItemBuilder;
import pl.skyrise.jobs.features.gardener.GardenerFeature;
import pl.skyrise.jobs.features.gardener.model.GardenerMinigameSession;

import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class GardenerMinigameManager {
    public static final String GUI_ID = "gardener:minigame";

    private final GardenerFeature feature;
    private final Map<UUID, GardenerMinigameSession> sessions = new ConcurrentHashMap<>();
    private final Random random = new Random();

    public GardenerMinigameManager(GardenerFeature feature) {
        this.feature = feature;
    }

    public boolean hasSession(Player player) {
        return sessions.containsKey(player.getUniqueId());
    }

    public GardenerMinigameSession session(Player player) {
        return sessions.get(player.getUniqueId());
    }

    public void start(Player player, org.bukkit.Location plantLocation) {
        if (hasSession(player)) return;

        int spots = 5 + random.nextInt(4); // 5-8 czerwonych pól
        sessions.put(player.getUniqueId(), new GardenerMinigameSession(plantLocation, spots));

        Gui gui = new Gui(GUI_ID, "§a§lLeczenie rośliny", 3);
        var gray = new GuiButton(new ItemBuilder(Material.GRAY_STAINED_GLASS_PANE)
                .name("§7Chore tkanki")
                .lore("§cNie klikaj szarych pól.")
                .build(), (clicker, event) -> fail(clicker));

        for (int i = 0; i < 27; i++) gui.setButton(i, gray);

        Set<Integer> redSlots = new HashSet<>();
        while (redSlots.size() < spots) redSlots.add(random.nextInt(27));

        for (int slot : redSlots) {
            gui.setButton(slot, new GuiButton(new ItemBuilder(Material.RED_STAINED_GLASS_PANE)
                    .name("§c§lZainfekowane miejsce")
                    .lore("§7Kliknij wszystkie czerwone pola.", "§cBłędne kliknięcie zabije roślinę.")
                    .glow()
                    .build(), (clicker, event) -> clickCorrect(clicker, event.getRawSlot())));
        }

        feature.configManager().playSound(player, "minigame-open", Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.2f);
        feature.plugin().guis().open(player, gui);
    }

    public void clickCorrect(Player player, int slot) {
        GardenerMinigameSession session = sessions.get(player.getUniqueId());
        if (session == null) return;

        var opened = feature.plugin().guis().getOpened(player);
        if (opened != null) {
            opened.setButton(slot, new GuiButton(new ItemBuilder(Material.LIME_STAINED_GLASS_PANE)
                    .name("§aUleczone miejsce")
                    .build(), null));
        }

        session.decrement();
        feature.configManager().playSound(player, "minigame-click", Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.6f);
        if (session.remaining() <= 0) complete(player);
    }

    public void complete(Player player) {
        GardenerMinigameSession session = sessions.remove(player.getUniqueId());
        if (session == null) return;
        player.closeInventory();
        feature.configManager().playSound(player, "minigame-complete", Sound.ENTITY_PLAYER_LEVELUP, 0.9f, 1.3f);
        feature.manager().completeHealFromMinigame(player, session.plantLocation());
    }

    public void fail(Player player) {
        GardenerMinigameSession session = sessions.remove(player.getUniqueId());
        if (session == null) return;
        player.closeInventory();
        feature.configManager().playSound(player, "minigame-fail", Sound.ENTITY_VILLAGER_NO, 0.9f, 0.7f);
        feature.manager().failHealFromMinigame(player, session.plantLocation());
    }

    public void abort(Player player) {
        sessions.remove(player.getUniqueId());
    }

    public void clear() {
        sessions.clear();
    }
}
