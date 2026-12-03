package pl.skyrise.jobs.features.miner.managers;

import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import pl.skyrise.jobs.core.gui.Gui;
import pl.skyrise.jobs.core.gui.GuiButton;
import pl.skyrise.jobs.core.util.ColorUtil;
import pl.skyrise.jobs.core.util.ItemBuilder;
import pl.skyrise.jobs.features.miner.MinerFeature;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Skrzynkowe wypożyczanie kilofów u szefa kopalni.
 * Układ: kilofy od lewej do prawej, wyśrodkowane, z jedną kratką przerwy.
 */
public final class MinerToolGui {

    private static final String GUI_ID = "srj_miner_tools";


    private MinerToolGui() {
    }

    public static void open(MinerFeature feature, Player player) {
        MinerConfig config = feature.configManager();
        List<String> tools = config.toolIds();
        if (tools.isEmpty()) { feature.texts().send(player, "no-pickaxe"); return; }

        Gui gui = new Gui(GUI_ID, ColorUtil.color(feature.configManager().color() + "§lWypożyczalnia kilofów"), 3);
        ItemStack border = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        for (int slot = 0; slot < 27; slot++) gui.setButton(slot, new GuiButton(border, null));

        List<Integer> slots = centeredSlots(tools.size());
        for (int i = 0; i < tools.size(); i++) {
            gui.setButton(slots.get(i) + 9, offer(feature, player, tools.get(i)));
        }

        gui.setButton(22, new GuiButton(new ItemBuilder(Material.ARROW)
                .name("§c§lPowrót")
                .lore("§7Wróć do menu górnika.")
                .build(), (clicker, event) -> {
            clicker.closeInventory();
            feature.plugin().getServer().getScheduler().runTask(feature.plugin(), () -> feature.gui().openMain(clicker));
        }));

        feature.plugin().guis().open(player, gui);
    }

    private static GuiButton offer(MinerFeature feature, Player player, String toolId) {
        MinerConfig config = feature.configManager();
        String id = toolId.toLowerCase();
        boolean unlocked = config.canUseTool(player, id);
        String owned = feature.manager().ownedPickaxe(player);
        int jobLevel = feature.data().level(player);

        if (!unlocked) {
            return new GuiButton(new ItemBuilder(Material.BARRIER)
                    .name("§7§l" + strip(config.toolName(id)))
                    .lore("§cZablokowane",
                            "§7Wymagany poziom pracy: §f" + config.toolRequiredLevel(id),
                            "§7Twój poziom: §f" + jobLevel)
                    .build(), null);
        }

        boolean isOwned = id.equalsIgnoreCase(owned);
        boolean working = feature.manager().isWorking(player);

        if (!working) {
            return new GuiButton(new ItemBuilder(Material.IRON_BARS)
                    .name("§7§l" + strip(config.toolName(id)))
                    .lore("§cNajpierw rozpocznij pracę",
                            "§7Kilof wypożyczysz dopiero po",
                            "§7rozpoczęciu pracy u szefa.",
                            "",
                            "§7Kaucja: §e$" + money(config.toolDeposit(id)),
                            "§7Kara za zgubienie: §c$" + money(config.toolPenalty(id)),
                            "§7Mnożnik zarobku: §6x" + String.format(Locale.US, "%.2f", config.toolPayoutMultiplier(id)))
                    .build(), null);
        }

        List<String> lore = new ArrayList<>();
        lore.add("§7Kaucja: §e$" + money(config.toolDeposit(id)));
        lore.add("§7Kara za zgubienie: §c$" + money(config.toolPenalty(id)));
        lore.add("§7Mnożnik zarobku: §6x" + String.format(Locale.US, "%.2f", config.toolPayoutMultiplier(id)));
        lore.add("");
        lore.add(isOwned ? "§aMasz już ten kilof." : "§8Kliknij, aby wypożyczyć.");

        ItemStack icon = new ItemBuilder(config.toolMaterial(id))
                .name(ColorUtil.color(config.toolName(id)))
                .modelData(config.toolModelData(id))
                .lore(lore)
                .build();

        return new GuiButton(icon, (clicker, event) -> {
            clicker.playSound(clicker.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
            clicker.closeInventory();
            if (isOwned) {
                feature.plugin().getServer().getScheduler().runTask(feature.plugin(),
                        () -> feature.texts().send(clicker, "pickaxe-owned", "tool", config.toolName(id)));
                return;
            }
            feature.plugin().getServer().getScheduler().runTask(feature.plugin(),
                    () -> feature.manager().rentPickaxe(clicker, id));
        });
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
