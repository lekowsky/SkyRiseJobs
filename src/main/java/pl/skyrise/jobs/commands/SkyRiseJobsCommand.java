package pl.skyrise.jobs.commands;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.World;
import org.bukkit.entity.Player;
import pl.skyrise.jobs.SkyRiseJobsPlugin;
import pl.skyrise.jobs.core.util.ColorUtil;

import java.util.ArrayList;
import java.util.List;

public final class SkyRiseJobsCommand implements CommandExecutor, TabCompleter {

    private final SkyRiseJobsPlugin plugin;

    public SkyRiseJobsCommand(SkyRiseJobsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("skyrisejobs.admin")) {
            plugin.messages().sendWarning(sender, "Nie masz uprawnień.");
            return true;
        }

        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            sendHelp(sender, label);
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "reload" -> reload(sender, args);
            case "list" -> sendJobs(sender);
            case "enable" -> setModuleState(sender, args, true);
            case "disable" -> setModuleState(sender, args, false);
            case "cleanupvehicles" -> cleanupVehicles(sender, args);
            default -> plugin.messages().sendWarning(sender, "Nieznana komenda. Użyj /" + label + " help.");
        }
        return true;
    }

    private void sendHelp(CommandSender sender, String label) {
        raw(sender, "#fcba03&lSkyRiseJobs &8» &7Komendy administracyjne");
        raw(sender, "#03dffc/" + label + " reload &8- &fPrzeładowuje core i wszystkie prace.");
        raw(sender, "#03dffc/" + label + " reload <moduł> &8- &fPrzeładowuje tylko konkretną pracę.");
        raw(sender, "#03dffc/" + label + " list &8- &fPokazuje listę modułów prac.");
        raw(sender, "#03dffc/" + label + " enable <moduł> &8- &aWłącza moduł pracy.");
        raw(sender, "#03dffc/" + label + " disable <moduł> &8- &cWyłącza moduł pracy.");
        raw(sender, "#03dffc/" + label + " cleanupvehicles &8- &fSprząta auta niezwrócone przez crash/restart (rentals.yml).");
        raw(sender, "#03dffc/" + label + " cleanupvehicles all [here] &8- &cUwaga: &fzdejmuje wszystkie postawione auta o UUID z rentals.");
    }

    private void reload(CommandSender sender, String[] args) {
        if (args.length < 2) {
            plugin.reloadPlugin();
            plugin.messages().sendSuccess(sender, "Core i wszystkie prace zostały przeładowane.");
            return;
        }

        String jobId = args[1].toLowerCase();
        if (!plugin.jobs().reload(jobId)) {
            plugin.messages().sendWarning(sender, "Nie znaleziono modułu: " + jobId + ".");
            return;
        }
        plugin.messages().sendSuccess(sender, "Przeładowano moduł: " + jobId + ".");
    }

    private void sendJobs(CommandSender sender) {
        raw(sender, "#fcba03&lSkyRiseJobs &8» &7Lista modułów prac");
        plugin.jobs().getJobs().forEach(job -> raw(sender,
                (job.enabled() ? "&a✔" : "&c✖")
                        + " #03dffc" + job.feature().id()
                        + " &8- &f" + job.feature().displayName()));
    }

    private void cleanupVehicles(CommandSender sender, String[] args) {
        boolean all = false;
        boolean here = false;
        for (int i = 1; i < args.length; i++) {
            if (args[i].equalsIgnoreCase("all")) all = true;
            else if (args[i].equalsIgnoreCase("here")) here = true;
        }

        if (!all) {
            int removed = plugin.vehicles().cleanupCrashedRentals();
            if (removed <= 0) {
                plugin.messages().send(sender, "Brak aut niezwróconych przez crash/restart. Nic do sprzątania.");
                return;
            }
            plugin.messages().sendSuccess(sender, "Usunięto auta niezwrócone przez crash/restart: §e" + removed + "§a.");
            return;
        }

        World world = null;
        if (here) {
            if (!(sender instanceof Player player)) {
                plugin.messages().sendWarning(sender, "Opcja here działa tylko dla gracza.");
                return;
            }
            world = player.getWorld();
        }
        int removed = plugin.vehicles().cleanupLeftovers(world);
        if (removed <= 0) {
            plugin.messages().send(sender, "Nie znaleziono postawionych aut wypożyczalnych" + (here ? " w tym świecie." : "."));
            return;
        }
        plugin.messages().sendSuccess(sender, "Usunięto postawione auta wypożyczalne: §e" + removed + "§a" + (here ? " w tym świecie." : "."));
    }

    private void setModuleState(CommandSender sender, String[] args, boolean enabled) {
        if (args.length < 2) {
            plugin.messages().sendWarning(sender, "Użycie: /srjobs " + (enabled ? "enable" : "disable") + " <nazwa modułu>");
            return;
        }

        String jobId = args[1].toLowerCase();
        boolean changed = enabled
                ? plugin.jobs().enable(jobId, true)
                : plugin.jobs().disable(jobId, true);

        if (!changed) {
            plugin.messages().sendWarning(sender, "Nie znaleziono modułu: " + jobId + ".");
            return;
        }

        if (enabled) plugin.messages().sendSuccess(sender, "Włączono moduł: " + jobId + ".");
        else plugin.messages().sendWarning(sender, "Wyłączono moduł: " + jobId + ".");
    }

    private void raw(CommandSender sender, String message) {
        sender.sendMessage(ColorUtil.color(message));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> result = new ArrayList<>();
            for (String option : List.of("help", "reload", "list", "enable", "disable", "cleanupvehicles")) {
                if (option.startsWith(args[0].toLowerCase())) result.add(option);
            }
            return result;
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("cleanupvehicles")) {
            List<String> result = new ArrayList<>();
            for (String option : List.of("all", "here")) {
                if (option.startsWith(args[args.length - 1].toLowerCase())) result.add(option);
            }
            return result;
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("enable") || args[0].equalsIgnoreCase("disable") || args[0].equalsIgnoreCase("reload"))) {
            List<String> result = new ArrayList<>();
            plugin.jobs().getJobs().forEach(job -> {
                if (job.feature().id().startsWith(args[1].toLowerCase())) result.add(job.feature().id());
            });
            return result;
        }
        return List.of();
    }
}
