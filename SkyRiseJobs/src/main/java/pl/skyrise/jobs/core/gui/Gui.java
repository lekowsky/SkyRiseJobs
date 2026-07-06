package pl.skyrise.jobs.core.gui;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import pl.skyrise.jobs.core.util.ColorUtil;

import java.util.HashMap;
import java.util.Map;

public class Gui implements InventoryHolder {

    private final String id;
    private final Inventory inventory;
    private final Map<Integer, GuiButton> buttons = new HashMap<>();

    public Gui(String id, String title, int rows) {
        this.id = id;
        this.inventory = Bukkit.createInventory(this, Math.max(1, Math.min(rows, 6)) * 9, ColorUtil.color(title));
    }

    public String id() {
        return id;
    }

    public Gui setButton(int slot, GuiButton button) {
        buttons.put(slot, button);
        inventory.setItem(slot, button.icon());
        return this;
    }

    public GuiButton button(int slot) {
        return buttons.get(slot);
    }

    public void open(Player player) {
        player.openInventory(inventory);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
