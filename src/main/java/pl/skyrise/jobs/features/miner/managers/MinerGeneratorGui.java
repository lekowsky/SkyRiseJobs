package pl.skyrise.jobs.features.miner.managers;

import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import pl.skyrise.jobs.core.gui.Gui;
import pl.skyrise.jobs.core.gui.GuiButton;
import pl.skyrise.jobs.core.util.ColorUtil;
import pl.skyrise.jobs.core.util.ItemBuilder;
import pl.skyrise.jobs.features.miner.MinerFeature;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Skrzynkowy generator rud - konfiguracja "klikiem", bez komend.
 *
 * 1) Wybór strefy (ikony stref).
 * 2) Edytor: każdy surowiec to ikona z wagą.
 *    LPM +1 | PPM -1 | Shift+LPM +10 | Shift+PPM -10 | Środkowy (lub Q) usuwa.
 */
public final class MinerGeneratorGui {

    private static final String GUI_ID_LIST = "srj_miner_gen_list";
    private static final String GUI_ID_EDIT = "srj_miner_gen_edit";

    private MinerGeneratorGui() {
    }

    public static void openList(MinerFeature feature, Player player) {
        var zones = feature.configManager().zones();
        if (zones.isEmpty()) { feature.texts().send(player, "no-zones"); return; }

        int slots = zones.size();
        int rows = Math.max(3, Math.min(6, (int) Math.ceil((slots + 9) / 9.0D)));
        Gui gui = new Gui(GUI_ID_LIST, ColorUtil.color(feature.configManager().color() + "§lGenerator rud"), rows);

        ItemStack border = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        for (int slot = 0; slot < rows * 9; slot++) gui.setButton(slot, new GuiButton(border, null));

        List<String> ids = new ArrayList<>(zones.keySet());
        List<Integer> positions = centeredSlots(ids.size());
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            var zone = zones.get(id);
            boolean on = feature.configManager().generatorEnabled(id);
            int total = feature.configManager().generatorTotalWeight(id);

            gui.setButton(positions.get(i) + 9, new GuiButton(new ItemBuilder(Material.DIAMOND_ORE)
                    .name("§e§l" + id)
                    .lore("§7Generator: " + (on ? "§awłączony" : "§cwyłączony"),
                            "§7Surowców w tabeli: §f" + feature.configManager().generatorWeights(id).size(),
                            "§7Suma wag: §f" + total,
                            "§7Tryb: §f" + feature.configManager().generatorMode(id),
                            "",
                            "§7Bloków w strefie: §f" + zone.size(),
                            "",
                            "§8Kliknij, aby edytować.")
                    .build(), (clicker, event) -> open(feature, clicker, id)));
        }

        gui.setButton(rows * 9 - 1, backButton(feature));
        feature.plugin().guis().open(player, gui);
    }

    public static void open(MinerFeature feature, Player player, String zoneId) {
        MinerConfig config = feature.configManager();
        if (!feature.config().contains("zones." + zoneId.toLowerCase())) {
            feature.texts().send(player, "no-zones");
            return;
        }
        String id = zoneId.toLowerCase();

        Gui gui = new Gui(GUI_ID_EDIT, ColorUtil.color(feature.configManager().color() + "§lGenerator: §f" + id), 6);
        ItemStack border = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        for (int slot = 0; slot < 54; slot++) gui.setButton(slot, new GuiButton(border, null));

        int total = Math.max(1, config.generatorTotalWeight(id));
        int slot = 0;
        for (Map.Entry<Material, Integer> entry : config.generatorWeights(id).entrySet()) {
            if (slot >= 36) break;
            Material material = entry.getKey();
            int weight = entry.getValue();

            gui.setButton(slot, new GuiButton(new ItemBuilder(material)
                    .name("§e§l" + material.name())
                    .lore("§7Waga: §f" + weight,
                            "§7Szansa: §a" + percent(weight, total) + "%",
                            "§7Cena za sztukę: §6$" + price(config, material),
                            "",
                            "§7LPM: §f+1   §7PPM: §f-1",
                            "§7Shift+LPM: §f+10   §7Shift+PPM: §f-10",
                            "§7Środkowy przycisk: §cusuń")
                    .build(), (clicker, event) -> {
                int change = 0;
                boolean remove = false;

                ClickType type = event.getClick();
                if (type == ClickType.MIDDLE) {
                    remove = true;
                } else if (type == ClickType.LEFT) {
                    change = event.isShiftClick() ? 10 : 1;
                } else if (type == ClickType.RIGHT) {
                    change = event.isShiftClick() ? -10 : -1;
                }

                if (remove) {
                    config.setGeneratorWeight(id, material, 0);
                    clicker.playSound(clicker.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 1.0f);
                } else if (change != 0) {
                    int next = Math.max(0, weight + change);
                    config.setGeneratorWeight(id, material, next);
                    clicker.playSound(clicker.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
                }

                reopen(feature, clicker, id);
            }));
            slot++;
        }

        // Dodawanie: blok trzymany w ręce
        gui.setButton(37, new GuiButton(new ItemBuilder(Material.CHEST)
                .name("§a§lDodaj trzymany blok")
                .lore("§7Weź do ręki blok (np. DIAMOND_ORE)",
                        "§7i kliknij - dostanie wagę 10.",
                        "",
                        "§7W ręce: §f" + heldName(player))
                .build(), (clicker, event) -> {
            ItemStack held = clicker.getInventory().getItemInMainHand();
            if (held.getType() == Material.AIR || !MinerConfig.isGeneratorMaterial(held.getType())) {
                feature.sendWarning(clicker, "Weź do ręki pełny blok (nie powietrze i nie bedrock).");
                return;
            }
            config.setGeneratorWeight(id, held.getType(), 10);
            clicker.playSound(clicker.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.4f);
            reopen(feature, clicker, id);
        }));

        // Włącznik
        boolean enabled = config.generatorEnabled(id);
        gui.setButton(40, new GuiButton(new ItemBuilder(enabled ? Material.LIME_DYE : Material.GRAY_DYE)
                .name((enabled ? "§a§lGenerator: WŁĄCZONY" : "§c§lGenerator: WYŁĄCZONY"))
                .lore("§7Gdy wyłączony, blok wraca do",
                        "§7materiału z migawki (stare zachowanie).",
                        "",
                        "§8Kliknij, aby przełączyć.")
                .build(), (clicker, event) -> {
            config.setGeneratorEnabled(id, !enabled);
            clicker.playSound(clicker.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
            reopen(feature, clicker, id);
        }));

        // Tryb losowania
        String mode = config.generatorMode(id);
        gui.setButton(43, new GuiButton(new ItemBuilder(Material.REPEATER)
                .name("§b§lTryb: §f" + mode)
                .lore("§7blok   = losuj przy odrodzeniu bloku",
                        "§7strefa = losuj przy resecie strefy",
                        "§7oboje  = i tu, i tu",
                        "",
                        "§8Kliknij, aby zmienić.")
                .build(), (clicker, event) -> {
            String next = switch (mode) {
                case "blok" -> "strefa";
                case "strefa" -> "oboje";
                default -> "blok";
            };
            config.setGeneratorMode(id, next);
            clicker.playSound(clicker.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
            reopen(feature, clicker, id);
        }));

        // Podsumowanie
        gui.setButton(36, new GuiButton(new ItemBuilder(Material.BOOK)
                .name("§e§lPodsumowanie")
                .lore("§7Surowców: §f" + config.generatorWeights(id).size(),
                        "§7Suma wag: §f" + config.generatorTotalWeight(id),
                        "§7Bloków w strefie: §f" + zoneBlockCount(feature, id),
                        "",
                        "§7Zmiany zapisują się od razu.")
                .build(), null));

        // Szybkie dodawanie: gotowe rudy jednym kliknięciem
        List<Material> quick = config.generatorQuickAdd();
        int defaultWeight = config.generatorDefaultWeight();

        gui.setButton(44, new GuiButton(new ItemBuilder(Material.HOPPER)
                .name("§a§lDodaj wszystkie rudy")
                .lore("§7Dodaje od razu wszystkie rudy z presetu",
                        "§7po §f" + defaultWeight + " §7wagi każda.",
                        "",
                        "§8Kliknij, aby uzupełnić tabelę.")
                .build(), (clicker, event) -> {
            for (Material material : quick) {
                if (!config.generatorWeights(id).containsKey(material)) {
                    config.setGeneratorWeight(id, material, defaultWeight);
                }
            }
            clicker.playSound(clicker.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.4f);
            reopen(feature, clicker, id);
        }));

        int quickSlot = 45;
        for (Material material : quick) {
            if (quickSlot > 52) break;
            Integer weight = config.generatorWeights(id).get(material);
            boolean inTable = weight != null;
            int finalWeight = inTable ? weight : 0;

            gui.setButton(quickSlot++, new GuiButton(new ItemBuilder(material)
                    .name((inTable ? "§a§l" : "§7§l") + material.name())
                    .lore(inTable ? "§7Waga: §f" + finalWeight : "§7Brak w tabeli",
                            "",
                            "§7LPM: §f+" + defaultWeight,
                            "§7PPM: §f-" + defaultWeight,
                            "§7Shift+LPM: §f+" + (defaultWeight * 5))
                    .build(), (clicker, event) -> {
                int current = config.generatorWeights(id).getOrDefault(material, 0);
                int change = 0;

                if (event.getClick() == ClickType.LEFT) change = event.isShiftClick() ? defaultWeight * 5 : defaultWeight;
                else if (event.getClick() == ClickType.RIGHT) change = -defaultWeight;

                if (change != 0) config.setGeneratorWeight(id, material, Math.max(0, current + change));
                clicker.playSound(clicker.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
                reopen(feature, clicker, id);
            }));
        }

        gui.setButton(53, new GuiButton(new ItemBuilder(Material.ARROW)
                .name("§c§lPowrót")
                .lore("§7Wróć do listy stref.")
                .build(), (clicker, event) -> openList(feature, clicker)));

        feature.plugin().guis().open(player, gui);
    }

    private static GuiButton backButton(MinerFeature feature) {
        return new GuiButton(new ItemBuilder(Material.ARROW)
                .name("§c§lPowrót")
                .lore("§7Wróć do menu górnika.")
                .build(), (clicker, event) -> {
            clicker.closeInventory();
            feature.plugin().getServer().getScheduler().runTask(feature.plugin(), () -> feature.gui().openMain(clicker));
        });
    }

    /** Ponowne otwarcie GUI po zmianie (w następnym ticku, żeby zdążyło się zamknąć). */
    private static void reopen(MinerFeature feature, Player player, String zoneId) {
        feature.plugin().getServer().getScheduler().runTask(feature.plugin(), () -> open(feature, player, zoneId));
    }

    /** Liczba bloków strefy z configu (bez polegania na cache w pamięci). */
    private static int zoneBlockCount(MinerFeature feature, String zoneId) {
        var zone = feature.configManager().zones().get(zoneId);
        return zone == null ? 0 : zone.size();
    }

    private static String heldName(Player player) {
        ItemStack held = player.getInventory().getItemInMainHand();
        return held.getType() == Material.AIR ? "pusta ręka" : held.getType().name();
    }

    private static String price(MinerConfig config, Material material) {
        return String.format(Locale.US, "%.2f", config.price(material));
    }

    private static String percent(int weight, int total) {
        return String.format(Locale.US, "%.1f", weight * 100.0D / total);
    }

    /** Sloty dla ikon w jednym rzędzie: wyśrodkowane, z jedną kratką przerwy. */
    private static List<Integer> centeredSlots(int count) {
        List<Integer> slots = new ArrayList<>();
        int width = count * 2 - 1;
        boolean gaps = width <= 9;
        if (!gaps) width = count;

        int start = (9 - width) / 2;
        for (int i = 0; i < count; i++) slots.add(start + (gaps ? i * 2 : i));
        return slots;
    }
}
