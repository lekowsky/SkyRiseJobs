package pl.skyrise.jobs.core.messages;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import pl.skyrise.jobs.SkyRiseJobsPlugin;
import pl.skyrise.jobs.core.util.ColorUtil;

public final class MessageService {

    private final SkyRiseJobsPlugin plugin;
    private String prefix;
    private String successColor;
    private String warningColor;
    private String accentColor;

    public MessageService(SkyRiseJobsPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        this.prefix = plugin.getConfig().getString("messages.prefix", "#fcba03&lPraca &7» &f");
        if (this.prefix.equals("#fcba03Praca &7» &f")) {
            this.prefix = "#fcba03&lPraca &7» &f";
        }
        this.successColor = plugin.getConfig().getString("messages.success-color", "&a");
        this.warningColor = plugin.getConfig().getString("messages.warning-color", "&c");
        this.accentColor = plugin.getConfig().getString("messages.accent-color", "#03dffc");
    }

    public String format(String message) {
        return ColorUtil.color(prefix + message);
    }

    public String success(String message) {
        return ColorUtil.color(prefix + successColor + message);
    }

    public String warning(String message) {
        return ColorUtil.color(prefix + warningColor + message);
    }

    public String accent(String message) {
        return ColorUtil.color(prefix + accentColor + message);
    }

    public void send(CommandSender receiver, String message) {
        receiver.sendMessage(format(message));
    }

    public void sendSuccess(CommandSender receiver, String message) {
        receiver.sendMessage(success(message));
    }

    public void sendWarning(CommandSender receiver, String message) {
        receiver.sendMessage(warning(message));
    }

    public void sendAccent(CommandSender receiver, String message) {
        receiver.sendMessage(accent(message));
    }

    public void sendActionBar(Player player, String message) {
        player.sendActionBar(format(message));
    }

    public void consoleSuccess(String message) {
        plugin.getServer().getConsoleSender().sendMessage(success(message));
    }

    public void consoleWarning(String message) {
        plugin.getServer().getConsoleSender().sendMessage(warning(message));
    }
}
