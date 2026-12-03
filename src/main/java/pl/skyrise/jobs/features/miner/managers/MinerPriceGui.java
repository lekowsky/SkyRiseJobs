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
 * Skrzynkowy cennik surowców - ceny zmieniasz klikiem, bez edycji pliku.
 *
 * LPM +0,10 | PPM -0,10 | Shift+LPM +1,00 | Shift+PPM -1,00 | Środkowy = usuń (wraca do ceny domyślnej)
 */
public final class MinerPriceGui {

    private static final String GUI_ID = "srj_miner_prices";
    private static final double STEP = 0.10D;
    private static final double BIG_STEP = 1.00D;

    private MinerPriceGui() {
    }

    public static void open(MinerFeature feature, Player player) {
        MinerConfig config = feature.configManager();
        Gui gui = new Gui(GUI_ID, ColorUtil.color(feature.configManager().color() + "§lCennik kopalni"), 6);

        ItemStack border = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        for (int slot = 0; slot < 54; slot++) gui.setButton(slot, new GuiButton(border, null));

        int slot = 0;
        for (Map.Entry<Material, Double> entry : config.configuredPrices().entrySet()) {
            if (slot >= 45) break;
            gui.setButton(slot++, priceButton(feature, entry.getKey(), entry.getValue()));
        }

        // Dodawanie nowego surowca: blok trzymany w ręce
        gui.setButton(46, new GuiButton(new ItemBuilder(Material.CHEST)
                .name("§a§lDodaj trzymany blok")
                .lore("§7Dodaje surowiec z ceną domyślną.",
                        "",
                        "§7W ręce: §f" + heldName(player))
                .build(), (clicker, event) -> {
            ItemStack held = clicker.getInventory().getItemInMainHand();
            if (held.getType() == Material.AIR || !held.getType().isBlock()) {
                feature.sendWarning(clicker, "Weź do ręki blok, którego cenę chcesz ustawić.");
                return;
            }
            config.setPrice(held.getType(), config.defaultPrice());
            clicker.playSound(clicker.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.4f);
            reopen(feature, clicker);
        }));

        // Cena domyślna (dla surowców spoza listy)
        gui.setButton(49, new GuiButton(new ItemBuilder(Material.BOOK)
                .name("§e§lCena domyślna: §6$" + money(config.defaultPrice()))
                .lore("§7Obowiązuje dla bloków spoza listy.",
                        "",
                        "§7LPM: §f+0,05   §7PPM: §f-0,05",
                        "§7Shift+LPM: §f+0,50   §7Shift+PPM: §f-0,50")
                .build(), (clicker, event) -> {
            double change = 0.0D;
            ClickType type = event.getClick();
            if (type == ClickType.LEFT) change = event.isShiftClick() ? 0.50D : 0.05D;
            else if (type == ClickType.RIGHT) change = event.isShiftClick() ? -0.50D : -0.05D;

            if (change != 0.0D) {
                config.setDefaultPrice(Math.max(0.0D, config.defaultPrice() + change));
                clicker.playSound(clicker.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
            }
            reopen(feature, clicker);
        }));

        gui.setButton(53, new GuiButton(new ItemBuilder(Material.ARROW)
                .name("§c§lPowrót")
                .lore("§7Wróć do menu górnika.")
                .build(), (clicker, event) -> {
            clicker.closeInventory();
            feature.plugin().getServer().getScheduler().runTask(feature.plugin(), () -> feature.gui().openMain(clicker));
        }));

        feature.plugin().guis().open(player, gui);
    }

    private static GuiButton priceButton(MinerFeature feature, Material material, double price) {
        MinerConfig config = feature.configManager();
        return new GuiButton(new ItemBuilder(material)
                .name("§e§l" + material.name())
                .lore("§7Cena: §6$" + money(price),
                        "",
                        "§7LPM: §f+0,10   §7PPM: §f-0,10",
                        "§7Shift+LPM: §f+1,00   §7Shift+PPM: §f-1,00",
                        "§7Środkowy przycisk: §cusuń (cena domyślna)")
                .build(), (clicker, event) -> {
            ClickType type = event.getClick();

            if (type == ClickType.MIDDLE) {
                config.setPrice(material, null);
            } else {
                double change = 0.0D;
                if (type == ClickType.LEFT) change = event.isShiftClick() ? BIG_STEP : STEP;
                else if (type == ClickType.RIGHT) change = event.isShiftClick() ? -BIG_STEP : -STEP;
                if (change != 0.0D) config.setPrice(material, Math.max(0.0D, price + change));
            }

            clicker.playSound(clicker.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
            reopen(feature, clicker);
        });
    }

    private static void reopen(MinerFeature feature, Player player) {
        feature.plugin().getServer().getScheduler().runTask(feature.plugin(), () -> open(feature, player));
    }

    private static String heldName(Player player) {
        ItemStack held = player.getInventory().getItemInMainHand();
        return held.getType() == Material.AIR ? "pusta ręka" : held.getType().name();
    }

    private static String money(double amount) {
        return String.format(Locale.US, "%.2f", amount);
    }
}
