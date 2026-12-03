package pl.skyrise.jobs.features.windowcleaning.commands;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import pl.skyrise.jobs.core.jobs.JobCommandNames;
import pl.skyrise.jobs.features.windowcleaning.WindowCleaningFeature;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class WindowCleaningTabCompleter implements TabCompleter {

    private final WindowCleaningFeature plugin;

    /** Komendy administratora specyficzne dla mycia okien. */
    private static final List<String> JOB_ADMIN_COMMANDS = List.of(
            "przeladuj", "ustawwindagora", "ustawwindadol", "ustawplatforme", "ustawpowrot", "xp", "zakoncz"
    );

    /** Podkomendy administratora, które w drugim argumencie biorą nick gracza. */
    private static final List<String> PLAYER_COMMANDS = List.of("wyczysc", "reset", "resetall",
            "poziom", "xp", "punkty", "dodajpunkty", "ulepszenie", "zakoncz",
            "setlevel", "setxp", "setskillpoints", "addskillpoints", "setskill", "forceend");

    public WindowCleaningTabCompleter(WindowCleaningFeature plugin) {
        this.plugin = plugin;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        String current = args[args.length - 1].toLowerCase(Locale.ROOT);
        String sub = JobCommandNames.canonical(args[0]);
        boolean admin = sender.hasPermission("windowcleaning.admin");

        if (args.length == 1) {
            List<String> options = new ArrayList<>(JobCommandNames.playerCommands());
            options.remove("sklep"); // mycie okien nie ma sklepu z narzędziami
            if (admin) {
                options.addAll(JobCommandNames.adminCommands());
                options.addAll(JOB_ADMIN_COMMANDS);
            }
            return filter(options, current);
        }

        if (!admin) return List.of();

        if (args.length == 2) {
            if (List.of("ulepsz", "info", "ulepszenie", "upgradeskill", "skillinfo", "setskill").contains(args[0].toLowerCase(Locale.ROOT))) {
                return filter(skillIds(), current);
            }
            if (PLAYER_COMMANDS.contains(sub)) return filter(playerNames(), current);
            return List.of();
        }

        if (args.length == 3) {
            if (sub.equals("wyczysc")) return filter(JobCommandNames.stats(), current);
            if (sub.equals("ulepszenie")) return filter(skillIds(), current);
            if (sub.equals("poziom")) return filter(JobCommandNames.levels(plugin.getConfigManager().getMaxLevel()), current);
            if (sub.equals("reset") || sub.equals("resetall")) return filter(JobCommandNames.confirmWords(), current);
            return List.of();
        }

        if (args.length == 4) {
            if (sub.equals("wyczysc")) return filter(JobCommandNames.confirmWords(), current);
            if (sub.equals("ulepszenie")) {
                int max = plugin.getConfig().getInt("skills." + args[2].toLowerCase(Locale.ROOT) + ".max-level", 1);
                return filter(JobCommandNames.levels(max), current);
            }
            return List.of();
        }

        return List.of();
    }

    private List<String> skillIds() {
        var section = plugin.getConfig().getConfigurationSection("skills");
        return section == null ? List.of() : List.copyOf(section.getKeys(false));
    }

    private static List<String> playerNames() {
        return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
    }

    private static List<String> filter(List<String> options, String prefix) {
        return options.stream().filter(option -> option.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
    }
}
