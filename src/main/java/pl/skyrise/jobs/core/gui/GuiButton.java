package pl.skyrise.jobs.core.gui;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.function.BiConsumer;

public record GuiButton(ItemStack icon, BiConsumer<Player, InventoryClickEvent> clickHandler) {

    public void click(Player player, InventoryClickEvent event) {
        if (clickHandler != null) clickHandler.accept(player, event);
    }
}
