package pl.skyrise.jobs.features.volunteer.commands;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import pl.skyrise.jobs.core.jobs.JobCommandNames;
import pl.skyrise.jobs.features.volunteer.VolunteerFeature;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class VolunteerCommand implements CommandExecutor, TabCompleter {

    /** Podkomendy administratora, które w drugim argumencie biorą nick gracza. */
    private static final List<String> PLAYER_COMMANDS = List.of("wyczysc", "reset", "resetall",
            "poziom", "punkty", "dodajpunkty", "ulepszenie", "setlevel", "setpoints", "addpoints", "setskill");

    private final VolunteerFeature feature;

    public VolunteerCommand(VolunteerFeature feature) {
        this.feature = feature;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        // Komenda z czatu: wymagamy gracza, potem ten sam kod co dla przycisków dialogów.
        if (!(sender instanceof Player player)) { sender.sendMessage("§cTylko gracz może użyć tej komendy."); return true; }
        return execute(player, label, args);
    }

    /**
     * Wykonanie akcji pracy - wspólne dla komendy w czacie i przycisków w dialogach
     * (dialogi wołają to bezpośrednio: bez komendy i bez sprawdzania uprawnień).
     */
    public boolean execute(Player player, String label, String[] args) {
        if (args.length == 0) { feature.gui().openMainMenu(player); return true; }

        switch (JobCommandNames.canonical(args[0])) {
            case "menu" -> feature.gui().openMainMenu(player);
            case "pomoc" -> helpDialog(player);
            case "komendy" -> sendUsage(player, label);
            case "start" -> feature.gui().openAnimalCategoryMenu(player);
            case "koniec" -> feature.manager().finishWalk(player);
            case "anuluj" -> cancel(player);
            case "ulepszenia" -> feature.gui().openSkillsMenu(player);
            case "ulepsz" -> { if (args.length > 1) feature.manager().upgradeSkill(player, args[1]); else sendUsage(player, label); }
            case "info" -> { if (args.length > 1) feature.gui().openSkillInfo(player, args[1]); else sendUsage(player, label); }
            case "categories" -> feature.gui().openAnimalCategoryMenu(player);
            case "category" -> { if (args.length > 1) feature.gui().openAnimalListMenu(player, args[1]); }
            case "animal" -> handleAnimal(player, args);
            case "ustawnpc" -> setBoss(player);
            case "poziom" -> setLevel(player, args);
            case "punkty" -> setPoints(player, args);
            case "dodajpunkty" -> addPoints(player, args);
            case "ulepszenie" -> setSkill(player, args);
            case "wyczysc" -> clearStat(player, args);
            case "reset" -> reset(player, args);
            case "resetall" -> reset(player, args);
            default -> sendUsage(player, label);
        }
        return true;
    }

    private void handleAnimal(Player player, String[] args) {
        if (args.length < 2) return;
        feature.configManager().animals().values().stream()
                .filter(animal -> animal.id().equalsIgnoreCase(args[1]))
                .findFirst()
                .ifPresent(animal -> {
                    if (feature.data().level(player) < animal.requiredLevel()) {
                        feature.manager().tryUnlockAnimal(player, animal);
                        return;
                    }
                    if (!feature.data().unlocked(player, animal.id(), animal.unlockCostPu())) {
                        int beforePoints = feature.data().points(player);
                        feature.manager().tryUnlockAnimal(player, animal);
                        if (feature.data().unlocked(player, animal.id(), animal.unlockCostPu()) && feature.data().points(player) < beforePoints) {
                            feature.gui().openAnimalListMenu(player, animal.category());
                        }
                        return;
                    }

                    int beforeCount = feature.manager().session(player).map(session -> session.animals().size()).orElse(0);
                    feature.manager().addAnimal(player, animal);
                    int afterCount = feature.manager().session(player).map(session -> session.animals().size()).orElse(0);
                    if (afterCount > beforeCount && afterCount < feature.configManager().maxAnimalsFor(player)) {
                        feature.gui().openAnimalListMenu(player, animal.category());
                    }
                });
    }

    private void cancel(Player player) {
        feature.manager().abandon(player, true);
        feature.sendWarning(player, "Anulowano spacer.");
    }

    private void sendUsage(CommandSender player, String label) {
        raw(player, "#fcba03&lWolontariusz &8» &7Komendy pracy");
        raw(player, "#03dffc/" + label + " &8- &fotwiera menu pracy");
        raw(player, "#03dffc/" + label + " menu &8- &fotwiera menu pracy");
        raw(player, "#03dffc/" + label + " pomoc &8- &fjak pracować");
        raw(player, "#03dffc/" + label + " start &8- &fwybiera zwierzę i rozpoczyna spacer");
        raw(player, "#03dffc/" + label + " koniec &8- &fkończy spacer u szefa i wypłaca zarobek");
        raw(player, "#03dffc/" + label + " anuluj &8- &fprzerywa spacer bez wypłaty");
        raw(player, "#03dffc/" + label + " ulepszenia &8- &fulepszenia za punkty umiejętności");
        raw(player, "#03dffc/" + label + " ulepsz <id> &8- &fkupuje poziom ulepszenia");
        raw(player, "#03dffc/" + label + " info <id> &8- &fopis ulepszenia");
        raw(player, "#03dffc/zakonczprace &8- &fprzerywa aktualną pracę bez wypłaty");
        if (player.hasPermission("volunteer.admin")) {
            raw(player, "&eKomendy administratora:");
            raw(player, "#03dffc/" + label + " ustawnpc &8- &fustawia szefa pracy");
            raw(player, "#03dffc/" + label + " poziom <gracz> <poziom> &8- &fustawia poziom pracy");
            raw(player, "#03dffc/" + label + " punkty <gracz> <ile> &8- &fustawia punkty umiejętności");
            raw(player, "#03dffc/" + label + " dodajpunkty <gracz> <ile> &8- &fdodaje punkty umiejętności");
            raw(player, "#03dffc/" + label + " ulepszenie <gracz> <id> <poziom> &8- &fustawia poziom ulepszenia");
            raw(player, "#03dffc/" + label + " wyczysc <gracz> <statystyka> potwierdz &8- &fusuwa jedną statystykę");
            raw(player, "&7Statystyki: &f" + String.join(", ", JobCommandNames.stats()));
            raw(player, "#03dffc/" + label + " reset <gracz> potwierdz &8- &fusuwa postęp gracza w tej pracy");
        }
    }

    private void raw(CommandSender player, String message) {
        player.sendMessage(pl.skyrise.jobs.core.util.ColorUtil.color(message));
    }

    /** Dialog „Jak pracować?” - treść z listy help w configu pracy. */
    private void helpDialog(Player player) {
        pl.skyrise.jobs.core.dialog.DialogUtil.show(feature.plugin(), player, "#FFB347§lWolontariusz §7- §fJak pracować?",
                String.join("\n", feature.config().getStringList("help")),
                java.util.List.of(new pl.skyrise.jobs.core.dialog.DialogAction("§c§lPowrót", "/wolontariusz menu")));
    }

    private void setBoss(Player player) {
        if (!checkAdmin(player)) return;
        feature.configManager().setNpcLocation(player.getLocation());
        if (feature.npcManager() != null) feature.npcManager().createNpc();
        feature.sendSuccess(player, "Ustawiono szefa pracy Wolontariusz.");
    }

    private void setPoints(Player player, String[] args) {
        if (!checkAdmin(player)) return;
        if (args.length < 3) { feature.sendWarning(player, "Użycie: /wolontariusz punkty <gracz> <ile>"); return; }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { feature.sendWarning(player, "Gracz nie jest online."); return; }
        Integer points = parseInt(player, args[2]);
        if (points == null) return;
        feature.data().setPoints(target, points);
        feature.sendSuccess(player, "Ustawiono " + points + " punktów graczowi " + target.getName() + ".");
    }

    private void addPoints(Player player, String[] args) {
        if (!checkAdmin(player)) return;
        if (args.length < 3) { feature.sendWarning(player, "Użycie: /wolontariusz dodajpunkty <gracz> <ile>"); return; }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { feature.sendWarning(player, "Gracz nie jest online."); return; }
        Integer points = parseInt(player, args[2]);
        if (points == null) return;
        feature.data().addPoints(target, points);
        feature.sendSuccess(player, "Dodano " + points + " punktów graczowi " + target.getName() + ". Aktualnie: " + feature.data().points(target) + ".");
    }

    private void setSkill(Player player, String[] args) {
        if (!checkAdmin(player)) return;
        if (args.length < 4) { feature.sendWarning(player, "Użycie: /wolontariusz ulepszenie <gracz> <id> <poziom>"); return; }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { feature.sendWarning(player, "Gracz nie jest online."); return; }
        String skillId = args[2].toLowerCase();
        if (!feature.config().contains("skills." + skillId)) { feature.sendWarning(player, "Nieznana umiejętność: " + skillId + "."); return; }
        Integer level = parseInt(player, args[3]);
        if (level == null) return;
        int max = feature.config().getInt("skills." + skillId + ".max-level", 1);
        int finalLevel = Math.max(0, Math.min(max, level));
        feature.data().setSkillLevel(target, skillId, finalLevel);
        feature.sendSuccess(player, "Ustawiono umiejętność " + skillId + " na poziom " + finalLevel + " graczowi " + target.getName() + ".");
    }

    private void setLevel(Player player, String[] args) {
        if (!checkAdmin(player)) return;
        if (args.length < 3) { feature.sendWarning(player, "Użycie: /wolontariusz poziom <gracz> <poziom>"); return; }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { feature.sendWarning(player, "Gracz nie jest online."); return; }
        Integer level = parseInt(player, args[2]);
        if (level == null) return;
        feature.data().setLevel(target, level);
        feature.sendSuccess(player, "Ustawiono poziom " + feature.data().level(target) + " graczowi " + target.getName() + ".");
    }

    /**
     * Usunięcie jednej statystyki gracza w tej pracy („wszystko” = cały postęp).
     * Wymaga potwierdzenia i podania statystyki.
     */
    private void clearStat(Player player, String[] args) {
        if (!checkAdmin(player)) return;
        if (args.length < 3) {
            feature.sendWarning(player, "Użycie: /wolontariusz wyczysc <gracz> <statystyka> potwierdz");
            feature.sendWarning(player, "Statystyki: " + String.join(", ", JobCommandNames.stats()));
            return;
        }

        String stat = JobCommandNames.canonicalStat(args[2]);
        if (stat.isEmpty()) {
            feature.sendWarning(player, "Nieznana statystyka: " + args[2] + ". Dostępne: " + String.join(", ", JobCommandNames.stats()));
            return;
        }
        if (args.length < 4 || !JobCommandNames.isConfirm(args[3])) {
            feature.sendWarning(player, "UWAGA! To usunie „" + stat + "” gracza " + args[1] + " w pracy Wolontariusz.");
            feature.sendWarning(player, "Aby potwierdzić: /wolontariusz wyczysc " + args[1] + " " + stat + " potwierdz");
            return;
        }

        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { feature.sendWarning(player, "Gracz nie jest online."); return; }
        if (JobCommandNames.statKey(stat).equals("all")) feature.manager().resetAllProgress(target);
        else feature.data().clear(target, JobCommandNames.statKey(stat));
        feature.sendSuccess(player, "Wyczyszczono „" + stat + "” gracza " + target.getName() + " w pracy Wolontariusz.");
    }

    /**
     * Usunięcie postępu gracza w tej pracy. Wymaga potwierdzenia („potwierdz”),
     * a wcześniej kończy aktywny spacer, żeby nie zostawić wiszącej sesji.
     */
    private void reset(Player player, String[] args) {
        if (!checkAdmin(player)) return;
        if (args.length < 2) { feature.sendWarning(player, "Użycie: /wolontariusz reset <gracz> potwierdz"); return; }
        if (args.length < 3 || !JobCommandNames.isConfirm(args[2])) {
            feature.sendWarning(player, "UWAGA! To usunie cały postęp gracza " + args[1] + " w pracy Wolontariusz (poziom, XP, punkty, ulepszenia).");
            feature.sendWarning(player, "Aby potwierdzić: /wolontariusz reset " + args[1] + " potwierdz");
            return;
        }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { feature.sendWarning(player, "Gracz nie jest online."); return; }
        feature.manager().resetAllProgress(target);
        feature.sendSuccess(player, "Usunięto postęp gracza " + target.getName() + " w pracy Wolontariusz.");
    }

    private boolean checkAdmin(Player player) {
        if (!player.hasPermission("volunteer.admin")) {
            feature.sendWarning(player, "Nie masz uprawnień.");
            return false;
        }
        return true;
    }

    private Integer parseInt(CommandSender player, String raw) {
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException exception) {
            feature.sendWarning(player, "Podaj poprawną liczbę.");
            return null;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String current = args[args.length - 1].toLowerCase(Locale.ROOT);
        String sub = JobCommandNames.canonical(args[0]);
        boolean admin = sender.hasPermission("volunteer.admin");

        if (args.length == 1) {
            List<String> options = new ArrayList<>(JobCommandNames.playerCommands());
            options.remove("sklep"); // wolontariusz nie ma sklepu z narzędziami
            if (admin) options.addAll(JobCommandNames.adminCommands());
            return filter(options, current);
        }

        if (!admin) return List.of();

        if (args.length == 2) {
            if (List.of("ulepsz", "info", "ulepszenie", "upgrade", "skillinfo", "setskill").contains(args[0].toLowerCase(Locale.ROOT))) {
                return filter(skillIds(), current);
            }
            if (PLAYER_COMMANDS.contains(sub)) return filter(playerNames(), current);
            return List.of();
        }

        if (args.length == 3) {
            if (sub.equals("wyczysc")) return filter(JobCommandNames.stats(), current);
            if (sub.equals("ulepszenie")) return filter(skillIds(), current);
            if (sub.equals("poziom")) return filter(JobCommandNames.levels(feature.configManager().maxLevel()), current);
            if (sub.equals("reset") || sub.equals("resetall")) return filter(JobCommandNames.confirmWords(), current);
            return List.of();
        }

        if (args.length == 4) {
            if (sub.equals("wyczysc")) return filter(JobCommandNames.confirmWords(), current);
            if (sub.equals("ulepszenie")) {
                int max = feature.config().getInt("skills." + args[2].toLowerCase(Locale.ROOT) + ".max-level", 1);
                return filter(JobCommandNames.levels(max), current);
            }
            return List.of();
        }

        return List.of();
    }

    private List<String> skillIds() {
        ConfigurationSection section = feature.config().getConfigurationSection("skills");
        return section == null ? List.of() : List.copyOf(section.getKeys(false));
    }

    private static List<String> playerNames() {
        return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
    }

    private static List<String> filter(List<String> options, String prefix) {
        return options.stream().filter(option -> option.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
    }
}
