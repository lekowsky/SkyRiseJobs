package pl.skyrise.jobs.features.archeology.commands;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import pl.skyrise.jobs.core.jobs.JobCommandNames;
import pl.skyrise.jobs.core.util.ColorUtil;
import pl.skyrise.jobs.core.util.ItemBuilder;
import pl.skyrise.jobs.features.archeology.ArcheologyFeature;
import pl.skyrise.jobs.features.archeology.listeners.ArcheologyListener;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ArcheologyCommand implements CommandExecutor, TabCompleter {

    /** Podkomendy administratora, które w drugim argumencie biorą nick gracza. */
    private static final List<String> PLAYER_COMMANDS = List.of("wyczysc", "reset", "resetall",
            "poziom", "punkty", "dodajpunkty", "ulepszenie", "setlevel", "setpoints", "addpoints", "setskill");

    private final ArcheologyFeature feature;

    public ArcheologyCommand(ArcheologyFeature feature) { this.feature = feature; }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args){
        if (!(sender instanceof Player player)) { sender.sendMessage("§cTylko gracz może użyć tej komendy."); return true; }
        return execute(player, label, args);
    }

    /**
     * Wykonanie akcji pracy - wspólne dla komendy w czacie i przycisków w dialogach
     * (dialogi wołają to bezpośrednio: bez komendy i bez sprawdzania uprawnień).
     */
    public boolean execute(Player player, String label, String[] args){
        if (args.length == 0) { feature.gui().openMain(player); return true; }

        switch (JobCommandNames.canonical(args[0])) {
            case "menu" -> feature.gui().openMain(player);
            case "pomoc" -> feature.gui().openHelp(player);
            case "komendy" -> usage(player, label);
            case "start" -> feature.manager().start(player);
            case "koniec" -> feature.manager().finish(player);
            case "anuluj" -> feature.manager().cancel(player);
            case "sklep" -> feature.manager().buyBrush(player);
            case "ulepszenia" -> feature.gui().openSkills(player);
            case "ulepsz" -> { if (args.length > 1) feature.manager().upgradeSkill(player, args[1]); else usage(player, label); }
            case "info" -> { if (args.length > 1) feature.gui().openSkillInfo(player, args[1]); else usage(player, label); }
            case "ustawnpc" -> setBoss(player);
            case "rozdzka" -> wand(player);
            case "ustawregion" -> setRegion(player);
            case "usunstanowisko" -> clearRegion(player);
            case "ustawbloki" -> setBlocks(player, args);
            case "odswiezbloki" -> refreshBlocks(player);
            case "poziom" -> setLevel(player, args);
            case "punkty" -> setPoints(player, args);
            case "dodajpunkty" -> addPoints(player, args);
            case "ulepszenie" -> setSkill(player, args);
            case "wyczysc" -> clearStat(player, args);
            case "reset" -> reset(player, args);
            case "resetall" -> reset(player, args);
            default -> usage(player, label);
        }
        return true;
    }

    private void usage(CommandSender sender, String label) {
        raw(sender, "#e8e005&lArcheolog &8» &7Komendy pracy");
        raw(sender, "#03dffc/" + label + " &8- &fotwiera menu pracy");
        raw(sender, "#03dffc/" + label + " menu &8- &fotwiera menu pracy");
        raw(sender, "#03dffc/" + label + " pomoc &8- &fjak pracować");
        raw(sender, "#03dffc/" + label + " start &8- &frozpoczyna pracę i daje pędzel");
        raw(sender, "#03dffc/" + label + " koniec &8- &foddaje znaleziska szefowi (wypłata)");
        raw(sender, "#03dffc/" + label + " anuluj &8- &fprzerywa pracę bez wypłaty");
        raw(sender, "#03dffc/" + label + " sklep &8- &fkupuje pędzel");
        raw(sender, "#03dffc/" + label + " ulepszenia &8- &fulepszenia za punkty umiejętności");
        raw(sender, "#03dffc/" + label + " ulepsz <id> &8- &fkupuje poziom ulepszenia");
        raw(sender, "#03dffc/" + label + " info <id> &8- &fopis ulepszenia");
        raw(sender, "#03dffc/zakonczprace &8- &fprzerywa aktualną pracę bez wypłaty");
        if (sender.hasPermission("archeology.admin")) {
            raw(sender, "&eKomendy administratora:");
            raw(sender, "#03dffc/" + label + " ustawnpc &8- &fustawia NPC pracy");
            raw(sender, "#03dffc/" + label + " rozdzka &8- &fróżdżka do zaznaczania stanowiska");
            raw(sender, "#03dffc/" + label + " ustawregion &8- &fzapisuje stanowisko (dwa punkty różdżką)");
            raw(sender, "#03dffc/" + label + " usunstanowisko &8- &fusuwa stanowisko");
            raw(sender, "#03dffc/" + label + " ustawbloki <ile> &8- &fzamienia piasek/żwir na podejrzane bloki");
            raw(sender, "#03dffc/" + label + " odswiezbloki &8- &fwkłada świeży łup do podejrzanych bloków");
            raw(sender, "#03dffc/" + label + " poziom <gracz> <poziom> &8- &fustawia poziom pracy");
            raw(sender, "#03dffc/" + label + " punkty <gracz> <ile> &8- &fustawia punkty umiejętności");
            raw(sender, "#03dffc/" + label + " dodajpunkty <gracz> <ile> &8- &fdodaje punkty umiejętności");
            raw(sender, "#03dffc/" + label + " ulepszenie <gracz> <id> <poziom> &8- &fustawia poziom ulepszenia");
            raw(sender, "#03dffc/" + label + " wyczysc <gracz> <statystyka> potwierdz &8- &fusuwa jedną statystykę");
            raw(sender, "&7Statystyki: &f" + String.join(", ", JobCommandNames.stats()));
            raw(sender, "#03dffc/" + label + " reset <gracz> potwierdz &8- &fusuwa postęp gracza w tej pracy");
        }
    }

    private void raw(CommandSender sender, String message) { sender.sendMessage(ColorUtil.color(message)); }

    private void setBoss(Player player) {
        if (!admin(player)) return;
        feature.configManager().setNpcLocation(player.getLocation());
        if (feature.npcManager() != null) feature.npcManager().createNpc();
        feature.sendSuccess(player, "Ustawiono NPC pracy Archeolog.");
    }

    private void wand(Player player) {
        if (!admin(player)) return;
        player.getInventory().addItem(new ItemBuilder(Material.BONE)
                .name("#e8e005Różdżka stanowiska archeologicznego")
                .lore("§7LPM - punkt 1", "§7PPM - punkt 2", "§7Potem użyj /archeolog ustawregion")
                .glow()
                .build());
        feature.sendSuccess(player, "Otrzymałeś różdżkę stanowiska.");
    }

    private void setRegion(Player player) {
        if (!admin(player)) return;
        var selection = ArcheologyListener.selection(player.getUniqueId());
        if (selection[0] == null || selection[1] == null) { feature.sendWarning(player, "Najpierw zaznacz dwa punkty różdżką."); return; }
        feature.configManager().setPos1(selection[0]);
        feature.configManager().setPos2(selection[1]);
        feature.sendSuccess(player, "Zapisano stanowisko archeologiczne.");
    }

    private void clearRegion(Player player) {
        if (!admin(player)) return;
        feature.config().set("region.pos1", "");
        feature.config().set("region.pos2", "");
        feature.saveConfig();
        feature.sendWarning(player, "Usunięto stanowisko archeologiczne.");
    }

    private void setBlocks(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 2) { feature.sendWarning(player, "Użycie: /archeolog ustawbloki <ile>"); return; }
        int amount;
        try { amount = Integer.parseInt(args[1]); }
        catch (NumberFormatException exception) { feature.sendWarning(player, "Podaj poprawną liczbę."); return; }
        if (amount <= 0) { feature.sendWarning(player, "Podaj liczbę większą od zera."); return; }

        int created = feature.manager().createSuspiciousBlocks(amount);
        if (created <= 0) feature.sendWarning(player, "Na stanowisku nie ma zwykłego piasku ani żwiru do zamiany.");
        else feature.sendSuccess(player, "Utworzono podejrzane bloki: " + created + ".");
    }

    private void refreshBlocks(Player player) {
        if (!admin(player)) return;
        int updated = feature.manager().refreshBlockLoot();
        if (updated <= 0) feature.sendWarning(player, "Na stanowisku nie ma podejrzanych bloków do odświeżenia.");
        else feature.sendSuccess(player, "Odświeżono łup w blokach: " + updated + ".");
    }

    private void setLevel(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 3) { feature.sendWarning(player, "Użycie: /archeolog poziom <gracz> <poziom>"); return; }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { feature.sendWarning(player, "Gracz nie jest online."); return; }
        try { feature.data().setLevel(target, Integer.parseInt(args[2])); }
        catch (NumberFormatException exception) { feature.sendWarning(player, "Podaj poprawny poziom."); return; }
        feature.sendSuccess(player, "Ustawiono poziom pracy graczowi " + target.getName() + ".");
    }

    private void setPoints(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 3) { feature.sendWarning(player, "Użycie: /archeolog punkty <gracz> <ile>"); return; }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { feature.sendWarning(player, "Gracz nie jest online."); return; }
        try { feature.data().setPoints(target, Integer.parseInt(args[2])); }
        catch (NumberFormatException exception) { feature.sendWarning(player, "Podaj poprawną liczbę."); return; }
        feature.sendSuccess(player, "Ustawiono punkty umiejętności graczowi " + target.getName() + ".");
    }

    private void addPoints(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 3) { feature.sendWarning(player, "Użycie: /archeolog dodajpunkty <gracz> <ile>"); return; }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { feature.sendWarning(player, "Gracz nie jest online."); return; }
        try { feature.data().addPoints(target, Integer.parseInt(args[2])); }
        catch (NumberFormatException exception) { feature.sendWarning(player, "Podaj poprawną liczbę."); return; }
        feature.sendSuccess(player, "Dodano punkty umiejętności graczowi " + target.getName() + ".");
    }

    private void setSkill(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 4) { feature.sendWarning(player, "Użycie: /archeolog ulepszenie <gracz> <id> <poziom>"); return; }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { feature.sendWarning(player, "Gracz nie jest online."); return; }
        int level;
        try { level = Integer.parseInt(args[3]); }
        catch (NumberFormatException exception) { feature.sendWarning(player, "Podaj poprawny poziom."); return; }
        int max = feature.config().getInt("skills." + args[2].toLowerCase() + ".max-level", 1);
        feature.data().setSkillLevel(target, args[2].toLowerCase(), Math.max(0, Math.min(max, level)));
        feature.sendSuccess(player, "Ustawiono ulepszenie " + args[2].toLowerCase() + " graczowi " + target.getName() + ".");
    }

    /**
     * Usunięcie jednej statystyki gracza w tej pracy („wszystko” = cały postęp).
     * Wymaga potwierdzenia i podania statystyki.
     */
    private void clearStat(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 3) {
            feature.sendWarning(player, "Użycie: /archeolog wyczysc <gracz> <statystyka> potwierdz");
            feature.sendWarning(player, "Statystyki: " + String.join(", ", JobCommandNames.stats()));
            return;
        }

        String stat = JobCommandNames.canonicalStat(args[2]);
        if (stat.isEmpty()) {
            feature.sendWarning(player, "Nieznana statystyka: " + args[2] + ". Dostępne: " + String.join(", ", JobCommandNames.stats()));
            return;
        }
        if (args.length < 4 || !JobCommandNames.isConfirm(args[3])) {
            feature.sendWarning(player, "UWAGA! To usunie „" + stat + "” gracza " + args[1] + " w pracy Archeolog.");
            feature.sendWarning(player, "Aby potwierdzić: /archeolog wyczysc " + args[1] + " " + stat + " potwierdz");
            return;
        }

        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { feature.sendWarning(player, "Gracz nie jest online."); return; }
        if (JobCommandNames.statKey(stat).equals("all")) feature.manager().cancel(target);
        feature.data().clear(target, JobCommandNames.statKey(stat));
        feature.sendSuccess(player, "Wyczyszczono „" + stat + "” gracza " + target.getName() + " w pracy Archeolog.");
    }

    /**
     * Usunięcie postępu gracza w tej pracy. Wymaga potwierdzenia („potwierdz”),
     * a wcześniej kończy aktywną pracę, żeby nie zostawić wiszącej sesji.
     */
    private void reset(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 2) { feature.sendWarning(player, "Użycie: /archeolog reset <gracz> potwierdz"); return; }
        if (args.length < 3 || !JobCommandNames.isConfirm(args[2])) {
            feature.sendWarning(player, "UWAGA! To usunie cały postęp gracza " + args[1] + " w pracy Archeolog (poziom, XP, punkty, ulepszenia).");
            feature.sendWarning(player, "Aby potwierdzić: /archeolog reset " + args[1] + " potwierdz");
            return;
        }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { feature.sendWarning(player, "Gracz nie jest online."); return; }
        feature.manager().cancel(target);
        feature.data().reset(target);
        feature.sendSuccess(player, "Usunięto postęp gracza " + target.getName() + " w pracy Archeolog.");
    }

    private boolean admin(CommandSender sender) {
        if (!sender.hasPermission("archeology.admin")) { feature.sendWarning(sender, "Nie masz uprawnień."); return false; }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String current = args[args.length - 1].toLowerCase(Locale.ROOT);
        String sub = JobCommandNames.canonical(args[0]);
        boolean admin = sender.hasPermission("archeology.admin");

        if (args.length == 1) {
            List<String> options = new ArrayList<>(JobCommandNames.playerCommands());
            if (admin) {
                options.addAll(JobCommandNames.adminCommands());
                options.addAll(List.of("ustawbloki", "odswiezbloki"));
            }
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
        var section = feature.config().getConfigurationSection("skills");
        return section == null ? List.of() : List.copyOf(section.getKeys(false));
    }

    private static List<String> playerNames() {
        return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
    }

    private static List<String> filter(List<String> options, String prefix) {
        return options.stream().filter(option -> option.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
    }
}
