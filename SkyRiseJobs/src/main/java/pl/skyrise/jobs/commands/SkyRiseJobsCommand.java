package pl.skyrise.jobs.commands;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import pl.skyrise.jobs.SkyRiseJobsPlugin;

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

        if (args.length == 0) {
            sendHelp(sender, label);
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "reload" -> reload(sender, args);
            case "jobs" -> sendJobs(sender);
            case "enable" -> setModuleState(sender, args, true);
            case "disable" -> setModuleState(sender, args, false);
            default -> plugin.messages().sendWarning(sender, "Nieznana komenda. Użyj /" + label + ".");
        }
        return true;
    }

    private void sendHelp(CommandSender sender, String label) {
        plugin.messages().sendAccent(sender, "Dostępne komendy:");
        plugin.messages().send(sender, "#03dffc/" + label + " reload &7- &fPrzeładowuje core i wszystkie prace.");
        plugin.messages().send(sender, "#03dffc/" + label + " reload <moduł> &7- &fPrzeładowuje tylko konkretną pracę.");
        plugin.messages().send(sender, "#03dffc/" + label + " jobs &7- &fPokazuje zarejestrowane moduły prac.");
        plugin.messages().send(sender, "#03dffc/" + label + " enable <moduł> &7- &aWłącza moduł pracy.");
        plugin.messages().send(sender, "#03dffc/" + label + " disable <moduł> &7- &cWyłącza moduł pracy.");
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
        plugin.messages().sendAccent(sender, "Zarejestrowane moduły prac:");
        plugin.jobs().getJobs().forEach(job -> plugin.messages().send(sender,
                "#03dffc" + job.feature().id()
                        + " &7- &f" + job.feature().displayName()
                        + " &7[" + (job.enabled() ? "&aON" : "&cOFF") + "&7]"));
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

        if (enabled) {
            plugin.messages().sendSuccess(sender, "Włączono moduł: " + jobId + ".");
        } else {
            plugin.messages().sendWarning(sender, "Wyłączono moduł: " + jobId + ".");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> result = new ArrayList<>();
            for (String option : List.of("reload", "jobs", "enable", "disable")) {
                if (option.startsWith(args[0].toLowerCase())) result.add(option);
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
