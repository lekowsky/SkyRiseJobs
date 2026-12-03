package pl.skyrise.jobs.features.lumberjack.managers;

import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import pl.skyrise.jobs.core.gui.Gui;
import pl.skyrise.jobs.core.gui.GuiButton;
import pl.skyrise.jobs.core.util.ColorUtil;
import pl.skyrise.jobs.core.util.ItemBuilder;
import pl.skyrise.jobs.features.lumberjack.LumberjackFeature;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Skrzynkowy sklep z siekierami u NPC drwala.
 *
 * Układ: siekiery od lewej do prawej, wyśrodkowane, z jedną kratką przerwy.
 * Zablokowane (za niski poziom pracy) są pokazane jako szara szyba z wymaganiem.
 */
public final class LumberjackAxeShopGui {

    private static final String GUI_ID = "srj_lumberjack_axes";
    /** Kolor pracy - taki sam jak nagłówek komend (#6b8e23). */
    private static final String GUI_TITLE = "#6b8e23§lSklep drwala";

    private LumberjackAxeShopGui() {
    }

    public static void open(LumberjackFeature feature, Player player) {
        LumberjackConfig config = feature.configManager();
        List<Integer> levels = config.toolLevels();
        if (levels.isEmpty()) { feature.texts().send(player, "no-axe-level"); return; }

        Gui gui = new Gui(GUI_ID, ColorUtil.color(GUI_TITLE), 3);
        // Obramowanie bez nazwy - czysta szyba (bez podpisu po najechaniu).
        ItemStack border = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        for (int slot = 0; slot < 27; slot++) gui.setButton(slot, new GuiButton(border, null));

        List<Integer> slots = centeredSlots(levels.size());
        for (int i = 0; i < levels.size(); i++) {
            int level = levels.get(i);
            gui.setButton(slots.get(i) + 9, offer(feature, player, level));
        }

        gui.setButton(22, new GuiButton(new ItemBuilder(Material.ARROW)
                .name("§c§lPowrót")
                .lore("§7Wróć do menu drwala.")
                .build(), (clicker, event) -> {
            clicker.closeInventory();
            feature.plugin().getServer().getScheduler().runTask(feature.plugin(), () -> feature.gui().openMain(clicker));
        }));

        feature.plugin().guis().open(player, gui);
    }

    private static GuiButton offer(LumberjackFeature feature, Player player, int level) {
        LumberjackConfig config = feature.configManager();
        boolean unlocked = config.canUseTool(player, level);
        boolean owned = hasAxe(feature, player, level);
        int jobLevel = feature.data().level(player);

        if (!unlocked) {
            // Zablokowane narzędzie jest widoczne jako siekiera (szara), z informacją o wymaganiu.
            return new GuiButton(new ItemBuilder(config.toolMaterial(level))
                    .name("§7§l" + strip(config.toolName(level)))
                    .lore("§cZablokowane",
                            "§7Wymagany poziom pracy: §f" + level,
                            "§7Twój poziom: §f" + jobLevel)
                    .modelData(config.toolModelData(level))
                    .build(), null);
        }

        ItemStack axe = feature.items().createAxe(level);
        List<String> lore = new ArrayList<>();
        lore.add("§7Cena: §e$" + money(config.toolPrice(level)));
        lore.add("");
        if (owned) {
            lore.add("§aPosiadasz to narzędzie.");
        } else {
            lore.add("§8Kliknij, aby kupić.");
        }

        ItemStack icon = new ItemBuilder(axe.getType()).name(ColorUtil.color(config.toolName(level))).lore(lore).build();
        return new GuiButton(icon, (clicker, event) -> {
            clicker.playSound(clicker.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
            clicker.closeInventory();
            feature.plugin().getServer().getScheduler().runTask(feature.plugin(), () -> feature.manager().buyAxe(clicker, level));
        });
    }

    private static boolean hasAxe(LumberjackFeature feature, Player player, int level) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (feature.items().axeLevel(item) == level) return true;
        }
        return false;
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

    private static String money(double amount) {
        return String.format(Locale.US, "%.2f", amount);
    }

    private static String strip(String text) {
        return text == null ? "" : net.md_5.bungee.api.ChatColor.stripColor(ColorUtil.color(text));
    }
}
