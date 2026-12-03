package pl.skyrise.jobs.core.gui;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import pl.skyrise.jobs.SkyRiseJobsPlugin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class GuiManager {

    private final SkyRiseJobsPlugin plugin;
    private final Map<UUID, Gui> opened = new ConcurrentHashMap<>();

    public GuiManager(SkyRiseJobsPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player, Gui gui) {
        opened.put(player.getUniqueId(), gui);
        gui.open(player);
    }

    public Gui getOpened(Player player) {
        return opened.get(player.getUniqueId());
    }

    public void forget(Player player) {
        opened.remove(player.getUniqueId());
    }

    public void closeAll() {
        Bukkit.getOnlinePlayers().forEach(player -> {
            if (opened.containsKey(player.getUniqueId())) player.closeInventory();
        });
        opened.clear();
    }

    public SkyRiseJobsPlugin plugin() {
        return plugin;
    }
}
