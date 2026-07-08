package pl.skyrise.jobs.features.volunteer.commands;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import pl.skyrise.jobs.features.volunteer.VolunteerFeature;

import java.util.ArrayList;
import java.util.List;

public final class VolunteerCommand implements CommandExecutor, TabCompleter {

    private final VolunteerFeature feature;

    public VolunteerCommand(VolunteerFeature feature) {
        this.feature = feature;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("menu")) {
            if (!(sender instanceof Player player)) {
                feature.sendWarning(sender, "Tylko gracz może otworzyć menu pracy.");
                return true;
            }
            feature.gui().openMainMenu(player);
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "cancel", "anuluj" -> cancel(sender);
            case "setboss" -> setBoss(sender);
            case "setpoints", "setskillpoints" -> setPoints(sender, args);
            case "addpoints", "addskillpoints" -> addPoints(sender, args);
            case "setskill" -> setSkill(sender, args);
            case "setlevel" -> setLevel(sender, args);
            case "reset" -> resetPlayer(sender, args);
            case "resetall" -> resetAll(sender, args);
            default -> sendUsage(sender, label);
        }
        return true;
    }

    private void cancel(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            feature.sendWarning(sender, "Tylko gracz może anulować spacer.");
            return;
        }
        feature.manager().abandon(player, true);
        feature.sendWarning(player, "Anulowano spacer.");
    }

    private void sendUsage(CommandSender sender, String label) {
        feature.send(sender, "#03dffc/" + label + " menu &7- &fOtwiera menu pracy.");
        feature.send(sender, "#03dffc/" + label + " cancel &7- &fAnuluje spacer.");
        if (sender.hasPermission("volunteer.admin")) {
            feature.send(sender, "#03dffc/" + label + " setboss &7- &fUstawia szefa pracy.");
            feature.send(sender, "#03dffc/" + label + " setpoints <gracz> <punkty> &7- &fUstawia punkty.");
            feature.send(sender, "#03dffc/" + label + " addpoints <gracz> <punkty> &7- &fDodaje punkty.");
            feature.send(sender, "#03dffc/" + label + " setskill <gracz> <skill> <poziom> &7- &fUstawia umiejętność.");
            feature.send(sender, "#03dffc/" + label + " setlevel <gracz> <poziom> &7- &fUstawia poziom pracy.");
            feature.send(sender, "#03dffc/" + label + " reset <gracz> &7- &fResetuje postęp gracza.");
            feature.send(sender, "#03dffc/" + label + " resetall <gracz> confirm &7- &cCałkowicie kasuje postęp gracza.");
        }
    }

    private void setBoss(CommandSender sender) {
        if (!checkAdmin(sender)) return;
        if (!(sender instanceof Player player)) {
            feature.sendWarning(sender, "Tylko gracz może ustawić szefa pracy.");
            return;
        }
        feature.configManager().setNpcLocation(player.getLocation());
        if (feature.npcManager() != null) feature.npcManager().createNpc();
        feature.sendSuccess(player, "Ustawiono szefa pracy Wolontariusz.");
    }

    private void setPoints(CommandSender sender, String[] args) {
        if (!checkAdmin(sender)) return;
        if (args.length < 3) {
            feature.sendWarning(sender, "Użycie: /wolontariusz setpoints <gracz> <punkty>");
            return;
        }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) {
            feature.sendWarning(sender, "Gracz nie jest online.");
            return;
        }
        Integer points = parseInt(sender, args[2]);
        if (points == null) return;
        feature.data().setPoints(target, points);
        feature.sendSuccess(sender, "Ustawiono " + points + " punktów graczowi " + target.getName() + ".");
    }

    private void addPoints(CommandSender sender, String[] args) {
        if (!checkAdmin(sender)) return;
        if (args.length < 3) {
            feature.sendWarning(sender, "Użycie: /wolontariusz addpoints <gracz> <punkty>");
            return;
        }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) {
            feature.sendWarning(sender, "Gracz nie jest online.");
            return;
        }
        Integer points = parseInt(sender, args[2]);
        if (points == null) return;
        feature.data().addPoints(target, points);
        feature.sendSuccess(sender, "Dodano " + points + " punktów graczowi " + target.getName() + ". Aktualnie: " + feature.data().points(target) + ".");
    }

    private void setSkill(CommandSender sender, String[] args) {
        if (!checkAdmin(sender)) return;
        if (args.length < 4) {
            feature.sendWarning(sender, "Użycie: /wolontariusz setskill <gracz> <umiejętność> <poziom>");
            return;
        }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) {
            feature.sendWarning(sender, "Gracz nie jest online.");
            return;
        }
        String skillId = args[2].toLowerCase();
        if (!feature.config().contains("skills." + skillId)) {
            feature.sendWarning(sender, "Nieznana umiejętność: " + skillId + ".");
            return;
        }
        Integer level = parseInt(sender, args[3]);
        if (level == null) return;
        int max = feature.config().getInt("skills." + skillId + ".max-level", 1);
        int finalLevel = Math.max(0, Math.min(max, level));
        feature.data().setSkillLevel(target, skillId, finalLevel);
        feature.sendSuccess(sender, "Ustawiono umiejętność " + skillId + " na poziom " + finalLevel + " graczowi " + target.getName() + ".");
    }

    private void setLevel(CommandSender sender, String[] args) {
        if (!checkAdmin(sender)) return;
        if (args.length < 3) {
            feature.sendWarning(sender, "Użycie: /wolontariusz setlevel <gracz> <poziom>");
            return;
        }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) {
            feature.sendWarning(sender, "Gracz nie jest online.");
            return;
        }
        Integer level = parseInt(sender, args[2]);
        if (level == null) return;
        feature.data().setLevel(target, level);
        feature.sendSuccess(sender, "Ustawiono poziom " + feature.data().level(target) + " graczowi " + target.getName() + ".");
    }

    private void resetPlayer(CommandSender sender, String[] args) {
        if (!checkAdmin(sender)) return;
        if (args.length < 2) {
            feature.sendWarning(sender, "Użycie: /wolontariusz reset <gracz>");
            return;
        }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) {
            feature.sendWarning(sender, "Gracz nie jest online.");
            return;
        }
        feature.manager().resetAllProgress(target);
        feature.sendSuccess(sender, "Zresetowano postęp gracza " + target.getName() + ".");
    }

    private void resetAll(CommandSender sender, String[] args) {
        if (!checkAdmin(sender)) return;
        if (args.length < 3 || !args[2].equalsIgnoreCase("confirm")) {
            feature.sendWarning(sender, "UWAGA! Ta komenda usuwa wszystkie dane gracza w pracy Wolontariusz.");
            feature.sendWarning(sender, "Aby potwierdzić: /wolontariusz resetall " + (args.length > 1 ? args[1] : "<gracz>") + " confirm");
            return;
        }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) {
            feature.sendWarning(sender, "Gracz nie jest online.");
            return;
        }
        feature.manager().resetAllProgress(target);
        feature.sendSuccess(sender, "Całkowicie usunięto postęp gracza " + target.getName() + ".");
    }

    private boolean checkAdmin(CommandSender sender) {
        if (!sender.hasPermission("volunteer.admin")) {
            feature.sendWarning(sender, "Nie masz uprawnień.");
            return false;
        }
        return true;
    }

    private Integer parseInt(CommandSender sender, String raw) {
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException exception) {
            feature.sendWarning(sender, "Podaj poprawną liczbę.");
            return null;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> options = new ArrayList<>(List.of("menu", "cancel"));
            if (sender.hasPermission("volunteer.admin")) {
                options.addAll(List.of("setboss", "setpoints", "addpoints", "setskill", "setlevel", "reset", "resetall"));
            }
            return options.stream().filter(option -> option.startsWith(args[0].toLowerCase())).toList();
        }
        if (args.length == 2 && sender.hasPermission("volunteer.admin")
                && List.of("setpoints", "addpoints", "setskill", "setlevel", "setskillpoints", "addskillpoints", "reset", "resetall").contains(args[0].toLowerCase())) {
            return Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(name -> name.toLowerCase().startsWith(args[1].toLowerCase()))
                    .toList();
        }
        if (args.length == 3 && sender.hasPermission("volunteer.admin") && args[0].equalsIgnoreCase("resetall")) {
            return "confirm".startsWith(args[2].toLowerCase()) ? List.of("confirm") : List.of();
        }
        if (args.length == 3 && sender.hasPermission("volunteer.admin") && args[0].equalsIgnoreCase("setskill")) {
            ConfigurationSection section = feature.config().getConfigurationSection("skills");
            if (section == null) return List.of();
            return section.getKeys(false).stream()
                    .filter(skill -> skill.startsWith(args[2].toLowerCase()))
                    .toList();
        }
        return List.of();
    }
}
