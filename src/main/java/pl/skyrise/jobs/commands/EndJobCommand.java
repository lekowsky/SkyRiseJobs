package pl.skyrise.jobs.commands;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import pl.skyrise.jobs.SkyRiseJobsPlugin;
import pl.skyrise.jobs.core.jobs.JobFeature;
import pl.skyrise.jobs.core.jobs.JobStopHandler;
import pl.skyrise.jobs.core.jobs.RegisteredJob;

import java.util.List;
import java.util.Optional;

/**
 * Komenda gracza: /zakonczprace
 *
 * Przerywa aktualnie wykonywaną pracę BEZ WYPŁATY (niezależnie od tego, która to praca).
 * Wymaga potwierdzenia: /zakonczprace tak (inne słowa nie działają).
 *
 * Komendy samych prac są na serwerze blokowane dla graczy, dlatego żaden komunikat
 * tej komendy nie odsyła do nich.
 */
public final class EndJobCommand implements CommandExecutor, TabCompleter {

    private final SkyRiseJobsPlugin plugin;

    public EndJobCommand(SkyRiseJobsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cTylko gracz może użyć tej komendy.");
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("tak")) end(player);
        else ask(player);
        return true;
    }

    /** Krok 1: prośba o potwierdzenie. */
    private void ask(Player player) {
        if (plugin.activeJobs().activeJob(player).isEmpty()) {
            plugin.messages().send(player, "&7Nie wykonujesz teraz żadnej pracy.");
            return;
        }
        plugin.messages().send(player, "&7Jeżeli chcesz zakończyć pracę wpisz &e/zakonczprace tak");
    }

    /** Krok 2: przerwanie pracy (każda praca sprząta po sobie na swoich zasadach). */
    private void end(Player player) {
        Optional<String> jobId = plugin.activeJobs().activeJob(player);
        if (jobId.isEmpty()) {
            plugin.messages().send(player, "&7Nie wykonujesz teraz żadnej pracy.");
            return;
        }

        RegisteredJob registered = plugin.jobs().get(jobId.get()).orElse(null);
        JobFeature feature = registered == null ? null : registered.feature();
        if (feature instanceof JobStopHandler handler && handler.cancelFromCommand(player)) return; // praca wypisuje własny komunikat

        plugin.messages().send(player, "&7Nie udało się zakończyć pracy.");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) return List.of();
        return "tak".startsWith(args[0].toLowerCase()) ? List.of("tak") : List.of();
    }
}
