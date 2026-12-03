package pl.skyrise.jobs.core.gui;

import net.md_5.bungee.api.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import pl.skyrise.jobs.SkyRiseJobsPlugin;
import pl.skyrise.jobs.core.dialog.SkillDialog;
import pl.skyrise.jobs.core.util.ColorUtil;
import pl.skyrise.jobs.core.util.ItemBuilder;

import java.util.ArrayList;
import java.util.List;

/**
 * Skrzynkowy ekran ulepszeń (drzewka) - wspólny dla wszystkich prac.
 *
 * Korzysta z tego samego {@link SkillDialog.Source} co wersja dialogowa,
 * więc każda praca podmienia tylko jedno wywołanie, a dane zostają te same.
 *
 * Układ: ikony od lewej do prawej, wyśrodkowane, z jedną kratką przerwy między nimi.
 * Wolne miejsca wypełnia obramowanie (domyślnie szara szyba), na dole przycisk powrotu.
 */
public final class SkillGui {

    private static final String LIST_ID = "srj_skills_list";
    private static final String INFO_ID = "srj_skills_info";
    private static final String CONFIRM_ID = "srj_skills_confirm";

    private SkillGui() {
    }

    // ---------------- LISTA ULEPSZEŃ ----------------

    public static void openList(SkyRiseJobsPlugin plugin, Player player, SkillDialog.Source source) {
        List<String> ids = new ArrayList<>(source.skillIds());
        if (ids.isEmpty()) return;

        // Jedna linia: od lewej do prawej, wyśrodkowana, z jedną kratką przerwy (maks. 5 ikon).
        // Dopiero przy większej liczbie ulepszeń ikony idą w dwa rzędy.
        int rows = ids.size() <= 5 ? 3 : 5;
        Gui gui = new Gui(LIST_ID, source.listTitle(), rows);
        fillBorder(gui, rows, source);

        if (ids.size() <= 5) {
            place(plugin, player, gui, source, ids, rowStart(rows, 0));
        } else {
            // Dwa rzędy ikon: górny i dolny, oba wyśrodkowane z przerwami.
            int first = (int) Math.ceil(ids.size() / 2.0D);
            place(plugin, player, gui, source, ids.subList(0, first), rowStart(rows, 0));
            place(plugin, player, gui, source, ids.subList(first, ids.size()), rowStart(rows, 1));
        }

        int backSlot = centerSlot(rows - 1) + 4;
        gui.setButton(backSlot, backButton(source, plugin, player));

        plugin.guis().open(player, gui);
    }

    private static void place(SkyRiseJobsPlugin plugin, Player player, Gui gui, SkillDialog.Source source,
                              List<String> ids, int rowStart) {
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            gui.setButton(centeredSlots(ids.size()).get(i) + rowStart, new GuiButton(icon(source, player, id), (clicker, event) -> {
                clicker.playSound(clicker.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
                openInfo(plugin, clicker, source, id);
            }));
        }
    }

    // ---------------- SZCZEGÓŁY ULEPSZENIA ----------------

    public static void openInfo(SkyRiseJobsPlugin plugin, Player player, SkillDialog.Source source, String skillId) {
        if (!source.hasSkill(skillId)) { source.warn(player, "Nieznane ulepszenie."); return; }

        String id = skillId.toLowerCase();
        int level = source.level(player, id);
        int max = source.maxLevel(id);
        int cost = source.cost(id, level + 1);
        int required = source.requiredJobLevel(id);
        String description = source.description(id);

        Gui gui = new Gui(INFO_ID, "§b§l" + plainName(source, id), 3);
        fillBorder(gui, 3, source);

        List<String> lore = new ArrayList<>();
        lore.add("§7Poziom: §f" + level + "§7/" + max);
        lore.add("§7Wymagany poziom pracy: §f" + required);
        lore.add(level >= max ? "§a§lMaksymalny poziom" : "§7Koszt: §e" + cost + " punktów");
        if (!description.isBlank()) {
            lore.add("");
            lore.add(description);
        }
        if (level < max) {
            lore.add("");
            if (source.jobLevel(player) < required) lore.add("§cBrakuje wymaganego poziomu pracy.");
            else if (source.points(player) < cost) lore.add("§cBrakuje punktów umiejętności.");
            else lore.add("§aKliknij „Kup ulepszenie”, aby ulepszyć.");
        }

        gui.setButton(13, new GuiButton(glowed(new ItemBuilder(iconMaterial(source, id))
                .name(displayName(source, id))
                .lore(lore)
                .modelData(source.iconModelData(id)), level >= max), null));

        // Powrót ze szczegółów ulepszenia wraca do listy ulepszeń danej pracy.
        gui.setButton(11, backToListButton(plugin, source));

        if (level < max) {
            gui.setButton(15, new GuiButton(new ItemBuilder(Material.LIME_WOOL)
                    .name("§a§lKup ulepszenie")
                    .lore("§7Koszt: §e" + cost + " punktów", "", "§8Kliknij, aby potwierdzić.")
                    .glow()
                    .build(), (clicker, event) -> {
                clicker.playSound(clicker.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
                openConfirm(plugin, clicker, source, id);
            }));
        }
        plugin.guis().open(player, gui);
    }

    // ---------------- POTWIERDZENIE ZAKUPU ----------------

    public static void openConfirm(SkyRiseJobsPlugin plugin, Player player, SkillDialog.Source source, String skillId) {
        String id = skillId.toLowerCase();
        int level = source.level(player, id);
        int max = source.maxLevel(id);
        int cost = source.cost(id, level + 1);
        if (level >= max) { openInfo(plugin, player, source, id); return; }

        Gui gui = new Gui(CONFIRM_ID, "§6§lPotwierdź zakup", 3);
        fillBorder(gui, 3, source);

        gui.setButton(13, new GuiButton(new ItemBuilder(iconMaterial(source, id))
                .name(displayName(source, id))
                .lore("§7Kupujesz poziom: §f" + (level + 1) + "§7/" + max, "§7Cena: §e" + cost + " punktów",
                        "", "§8masz: §7" + source.points(player) + " punktów")
                .modelData(source.iconModelData(id))
                .glow()
                .build(), null));

        gui.setButton(11, new GuiButton(new ItemBuilder(Material.RED_WOOL)
                .name("§c§lAnuluj")
                .lore("§7Wróć do szczegółów ulepszenia.")
                .build(), (clicker, event) -> {
            clicker.playSound(clicker.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
            openInfo(plugin, clicker, source, id);
        }));

        gui.setButton(15, new GuiButton(new ItemBuilder(Material.EMERALD)
                .name("§a§lTak, kup")
                .lore("§7Potwierdzasz zakup za §e" + cost + " §7punktów.")
                .glow()
                .build(), (clicker, event) -> {
            source.upgrade(clicker, id);
            clicker.closeInventory();
            // Po zakupie wracamy do listy z odświeżonymi poziomami.
            plugin.getServer().getScheduler().runTask(plugin, () -> openList(plugin, clicker, source));
        }));

        plugin.guis().open(player, gui);
    }

    // ---------------- POMOCNICZE ----------------

    /** Powrót do listy ulepszeń (używany na ekranie szczegółów ulepszenia). */
    private static GuiButton backToListButton(SkyRiseJobsPlugin plugin, SkillDialog.Source source) {
        return new GuiButton(new ItemBuilder(Material.ARROW)
                .name("§c§lPowrót")
                .lore("§7Wróć do listy ulepszeń.")
                .build(), (clicker, event) -> {
            clicker.playSound(clicker.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
            openList(plugin, clicker, source);
        });
    }

    /** Powrót do menu pracy (używany na liście ulepszeń). */
    private static GuiButton backButton(SkillDialog.Source source, SkyRiseJobsPlugin plugin, Player player) {
        return new GuiButton(new ItemBuilder(Material.ARROW)
                .name("§c§lPowrót")
                .lore("§7Wróć do menu pracy.")
                .build(), (clicker, event) -> {
            clicker.playSound(clicker.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
            clicker.closeInventory();
            plugin.getServer().getScheduler().runTask(plugin, () -> clicker.performCommand(source.command().replace("/", "") + " menu"));
        });
    }

    private static void fillBorder(Gui gui, int rows, SkillDialog.Source source) {
        // Czysta szyba - bez nazwy, żeby po najechaniu nie pokazywał się pusty podpis.
        ItemStack border = new ItemStack(borderMaterial(source));
        for (int slot = 0; slot < rows * 9; slot++) gui.setButton(slot, new GuiButton(border, null));
    }

    /**
     * Sloty dla „count” ikon w jednym rzędzie: wyśrodkowane, z jedną kratką przerwy.
     * Gdy ikon jest za dużo na przerwy - układamy je obok siebie bez przerw.
     */
    private static List<Integer> centeredSlots(int count) {
        List<Integer> slots = new ArrayList<>();
        int width = count * 2 - 1;
        boolean gaps = width <= 9;
        if (!gaps) width = count;

        int start = (9 - width) / 2;
        for (int i = 0; i < count; i++) slots.add(start + (gaps ? i * 2 : i));
        return slots;
    }

    /** Pierwszy slot rzędów z ikonami (0 = pierwszy rząd ikon, 1 = drugi). */
    private static int rowStart(int rows, int index) {
        if (rows <= 3) return 9;              // środkowy rząd w skrzynce 3-rzędowej
        return index == 0 ? 9 : 27;           // dwa rzędy ikon w skrzynce 5-rzędowej
    }

    private static int centerSlot(int row) {
        return row * 9;
    }

    /**
     * Nazwa ulepszenia: zawsze §b§l (jasny błękit + pogrubienie) - tak samo we wszystkich pracach.
     * Kolor wpisany w configu jest usuwany, żeby stary wpis (np. "&ePewna ręka") nie psuł spójności.
     */
    private static String displayName(SkillDialog.Source source, String skillId) {
        return "§b§l" + plainName(source, skillId);
    }

    /** Nazwa ulepszenia bez kodów koloru (do tytułów okien). */
    private static String plainName(SkillDialog.Source source, String skillId) {
        String raw = source.name(skillId);
        if (raw == null) return skillId;
        return ChatColor.stripColor(ColorUtil.color(raw));
    }

    /** Ikona ulepszenia na liście: z aktualnym poziomem i kosztem następnego. */
    private static ItemStack icon(SkillDialog.Source source, Player player, String skillId) {
        String id = skillId.toLowerCase();
        int level = source.level(player, id);
        int max = source.maxLevel(id);

        return glowed(new ItemBuilder(iconMaterial(source, id))
                .name(displayName(source, id))
                .lore("§7Poziom: §f" + level + "§7/" + max,
                        level >= max ? "§a§lMaksymalny poziom" : "§7Koszt: §e" + source.cost(id, level + 1) + " punktów",
                        "", "§8Kliknij, aby zobaczyć szczegóły.")
                .modelData(source.iconModelData(id)), level >= max);
    }

    /** Dodaje świecenie (glow) tylko gdy ulepszenie ma maksymalny poziom. */
    private static ItemStack glowed(ItemBuilder builder, boolean glow) {
        return (glow ? builder.glow() : builder).build();
    }

    private static Material iconMaterial(SkillDialog.Source source, String skillId) {
        String configured = source.iconMaterial(skillId);
        if (configured != null && !configured.isBlank()) {
            Material material = Material.matchMaterial(configured.trim());
            if (material != null) return material;
        }
        return defaultIcon(skillId);
    }

    /** Domyślna ikona dobrana do nazwy/ID ulepszenia. */
    private static Material defaultIcon(String skillId) {
        String id = skillId.toLowerCase();
        if (contains(id, "brush", "pedzel", "steady", "narzed")) return Material.BRUSH;
        if (contains(id, "eye", "oko", "wprawne", "kalibr", "ostrosc")) return Material.SPYGLASS;
        if (contains(id, "payout", "rate", "stawki", "antyk", "opieka", "zarob", "wypl")) return Material.GOLD_INGOT;
        if (contains(id, "speed", "szyb", "chodz", "tempomat", "bieg")) return Material.FEATHER;
        if (contains(id, "penalty", "wytrzym", "ostroz", "blad", "kary")) return Material.SHIELD;
        if (contains(id, "zone", "strefa", "zasieg")) return Material.LIME_STAINED_GLASS_PANE;
        if (contains(id, "clean", "czyst", "szorow")) return Material.WATER_BUCKET;
        if (contains(id, "free", "darmow")) return Material.BUCKET;
        if (contains(id, "bonus", "komplet", "nagrod")) return Material.EMERALD;
        return Material.EXPERIENCE_BOTTLE;
    }

    private static boolean contains(String value, String... words) {
        for (String word : words) if (value.contains(word)) return true;
        return false;
    }

    private static Material borderMaterial(SkillDialog.Source source) {
        String configured = source.borderMaterial();
        if (configured != null && !configured.isBlank()) {
            Material material = Material.matchMaterial(configured.trim());
            if (material != null) return material;
        }
        return Material.GRAY_STAINED_GLASS_PANE;
    }
}
