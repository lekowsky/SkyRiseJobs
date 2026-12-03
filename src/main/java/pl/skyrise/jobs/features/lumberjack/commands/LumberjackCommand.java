package pl.skyrise.jobs.features.lumberjack.commands;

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
import pl.skyrise.jobs.features.lumberjack.LumberjackFeature;
import pl.skyrise.jobs.features.lumberjack.listeners.LumberjackListener;
import pl.skyrise.jobs.features.lumberjack.managers.LumberjackAxeShopGui;
import pl.skyrise.jobs.features.lumberjack.model.Station;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class LumberjackCommand implements CommandExecutor, TabCompleter {

    /** Podkomendy administratora, które w drugim argumencie biorą nick gracza. */
    private static final List<String> PLAYER_COMMANDS = List.of("wyczysc", "reset", "resetall",
            "poziom", "punkty", "dodajpunkty", "ulepszenie", "setlevel", "setpoints", "addpoints", "setskill");

    private final LumberjackFeature feature;

    public LumberjackCommand(LumberjackFeature feature) { this.feature = feature; }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("§cTylko gracz może użyć tej komendy."); return true; }
        return execute(player, label, args);
    }

    /** Wykonanie akcji - wspólne dla komendy w czacie i przycisków w dialogach. */
    public boolean execute(Player player, String label, String[] args) {
        // Brak argumentów = menu pracy (tak samo jak w pozostałych pracach).
        if (args.length == 0) { feature.gui().openMain(player); return true; }

        switch (JobCommandNames.canonical(args[0])) {
            case "menu" -> feature.gui().openMain(player);
            case "pomoc" -> feature.gui().openHelp(player);
            case "komendy" -> usage(player, label);
            case "start" -> feature.manager().start(player);
            case "koniec" -> feature.manager().finish(player);
            case "anuluj" -> feature.manager().cancel(player);
            case "sklep" -> LumberjackAxeShopGui.open(feature, player);
            case "ulepszenia" -> feature.gui().openSkills(player);
            case "ulepsz" -> { if (args.length > 1) feature.manager().upgradeSkill(player, args[1]); else usage(player, label); }
            case "info" -> { if (args.length > 1) feature.gui().openSkillInfo(player, args[1]); else usage(player, label); }
            case "ustawnpc" -> setBoss(player);
            case "rozdzka" -> wand(player);
            case "ustawstanowisko" -> setStation(player, args);
            case "stanowiska" -> listStations(player, args);
            case "usunstanowisko" -> removeStation(player, args);
            case "odnowstanowisko" -> resetStation(player, args);
            case "odnowwszystko" -> resetAllStations(player);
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
        raw(sender, "#6b8e23&lDrwal &8» &7Komendy pracy");
        raw(sender, "#03dffc/" + label + " &8- &fotwiera menu pracy");
        raw(sender, "#03dffc/" + label + " menu &8- &fotwiera menu pracy");
        raw(sender, "#03dffc/" + label + " pomoc &8- &fjak pracować");
        raw(sender, "#03dffc/" + label + " start &8- &frozpoczyna pracę (wymaga siekiery w ręce)");
        raw(sender, "#03dffc/" + label + " koniec &8- &fkończy pracę i wypłaca zarobek (u NPC)");
        raw(sender, "#03dffc/" + label + " anuluj &8- &fprzerywa pracę bez wypłaty");
        raw(sender, "#03dffc/" + label + " sklep &8- &fkupuje siekierę");
        raw(sender, "#03dffc/" + label + " ulepszenia &8- &fulepszenia za punkty umiejętności");
        raw(sender, "#03dffc/" + label + " ulepsz <id> &8- &fkupuje poziom ulepszenia");
        raw(sender, "#03dffc/" + label + " info <id> &8- &fopis ulepszenia");
        raw(sender, "#03dffc/zakonczprace &8- &fprzerywa aktualną pracę bez wypłaty");
        if (sender.hasPermission("lumberjack.admin")) {
            raw(sender, "&eKomendy administratora:");
            raw(sender, "#03dffc/" + label + " ustawnpc &8- &fustawia NPC pracy");
            raw(sender, "#03dffc/" + label + " rozdzka &8- &fróżdżka do zaznaczania stanowisk (LPM/PPM)");
            raw(sender, "#03dffc/" + label + " ustawstanowisko <id> [cooldown] &8- &fzapisuje stanowisko z zaznaczenia");
            raw(sender, "#03dffc/" + label + " stanowiska [id] &8- &flista stanowisk albo szczegóły jednego");
            raw(sender, "#03dffc/" + label + " usunstanowisko <id> &8- &fusuwa stanowisko");
            raw(sender, "#03dffc/" + label + " odnowstanowisko <id> &8- &fodnawia jedno stanowisko");
            raw(sender, "#03dffc/" + label + " odnowwszystko &8- &fodnawia wszystkie stanowiska");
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

    // ---------------- ADMIN ----------------

    private void setBoss(Player player) {
        if (!admin(player)) return;
        feature.configManager().setNpcLocation(player.getLocation());
        if (feature.npcManager() != null) feature.npcManager().createNpc();
        feature.sendSuccess(player, "Ustawiono NPC drwala.");
    }

    private void wand(Player player) {
        if (!admin(player)) return;
        player.getInventory().addItem(new ItemBuilder(Material.GOLDEN_AXE)
                .name("§6Różdżka stanowisk drwala")
                .lore("§7LPM - róg 1", "§7PPM - róg 2", "§7Potem /drwal ustawstanowisko <id>")
                .glow()
                .build());
        feature.sendSuccess(player, "Otrzymałeś różdżkę stanowisk.");
    }

    private void setStation(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 2) { feature.sendWarning(player, "Użycie: /drwal ustawstanowisko <id> [cooldown-sekundy]"); return; }
        if (!LumberjackListener.hasSelection(player)) { feature.sendWarning(player, "Najpierw zaznacz dwa rogi różdżką."); return; }

        var selection = LumberjackListener.selection(player.getUniqueId());
        var slots = feature.configManager().collectWoodSlots(selection[0], selection[1]);
        if (slots.isEmpty()) { feature.sendWarning(player, "W zaznaczeniu nie ma żadnego drewna."); return; }

        int cooldown = 120;
        if (args.length > 2) {
            try { cooldown = Integer.parseInt(args[2]); } catch (NumberFormatException ignored) {}
        }

        Station station = feature.configManager().createStation(args[1].toLowerCase(), selection[0], selection[1],
                Math.max(1, cooldown), LumberjackListener.slotData(player.getWorld(), slots));
        feature.manager().refreshStations();
        feature.sendSuccess(player, "Zapisano stanowisko " + station.id() + " (" + station.size()
                + " bloków, cooldown " + station.cooldownSeconds() + "s).");
    }

    /** Lista stanowisk albo szczegóły jednego (gdy podano id). */
    private void listStations(Player player, String[] args) {
        if (!admin(player)) return;
        var stations = feature.configManager().stations();

        if (args.length > 1) {
            Station station = stations.get(args[1].toLowerCase());
            if (station == null) { feature.sendWarning(player, "Nie znaleziono stanowiska: " + args[1]); return; }
            raw(player, "#6b8e23&lDrwal &8» &7Stanowisko: &f" + station.id());
            raw(player, "&7Bloków łącznie: &f" + station.size());
            raw(player, "&7Zostało drewna: &e" + feature.manager().remainingBlocks(station));
            raw(player, "&7Cooldown: &f" + station.cooldownSeconds() + "s");
            raw(player, "&7Bloków w odnawianiu: &e" + feature.manager().pendingRespawns(station));
            return;
        }

        raw(player, "#6b8e23&lDrwal &8» &7Stanowiska: &f" + stations.size());
        for (Station station : stations.values()) {
            raw(player, "&e" + station.id() + " &8- &f" + station.size() + " bloków &7| cooldown: &f" + station.cooldownSeconds() + "s");
        }
    }

    private void removeStation(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 2) { feature.sendWarning(player, "Użycie: /drwal usunstanowisko <id>"); return; }
        if (feature.configManager().removeStation(args[1].toLowerCase())) {
            feature.manager().refreshStations();
            feature.sendSuccess(player, "Usunięto stanowisko " + args[1] + ".");
        } else {
            feature.sendWarning(player, "Nie znaleziono stanowiska: " + args[1]);
        }
    }

    /** Ręczne odnowienie jednego stanowiska (stawia drewno i anuluje odliczania). */
    private void resetStation(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 2) { feature.sendWarning(player, "Użycie: /drwal odnowstanowisko <id>"); return; }
        if (feature.manager().resetStation(args[1].toLowerCase())) {
            feature.sendSuccess(player, "Odnowiono stanowisko " + args[1] + ".");
        } else {
            feature.sendWarning(player, "Nie znaleziono stanowiska: " + args[1]);
        }
    }

    /** Ręczne odnowienie wszystkich stanowisk. */
    private void resetAllStations(Player player) {
        if (!admin(player)) return;
        int count = feature.manager().resetAllStations();
        feature.sendSuccess(player, "Odnowiono stanowisk: " + count + ".");
    }

    private void setLevel(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 3) { feature.sendWarning(player, "Użycie: /drwal poziom <gracz> <poziom>"); return; }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { feature.sendWarning(player, "Gracz nie jest online."); return; }
        try { feature.data().setLevel(target, Integer.parseInt(args[2])); }
        catch (NumberFormatException exception) { feature.sendWarning(player, "Podaj poprawny poziom."); return; }
        feature.sendSuccess(player, "Ustawiono poziom pracy graczowi " + target.getName() + ".");
    }

    private void setPoints(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 3) { feature.sendWarning(player, "Użycie: /drwal punkty <gracz> <ile>"); return; }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { feature.sendWarning(player, "Gracz nie jest online."); return; }
        try { feature.data().setPoints(target, Integer.parseInt(args[2])); }
        catch (NumberFormatException exception) { feature.sendWarning(player, "Podaj poprawną liczbę."); return; }
        feature.sendSuccess(player, "Ustawiono punkty umiejętności graczowi " + target.getName() + ".");
    }

    private void addPoints(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 3) { feature.sendWarning(player, "Użycie: /drwal dodajpunkty <gracz> <ile>"); return; }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { feature.sendWarning(player, "Gracz nie jest online."); return; }
        try { feature.data().addPoints(target, Integer.parseInt(args[2])); }
        catch (NumberFormatException exception) { feature.sendWarning(player, "Podaj poprawną liczbę."); return; }
        feature.sendSuccess(player, "Dodano punkty umiejętności graczowi " + target.getName() + ".");
    }

    private void setSkill(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 4) { feature.sendWarning(player, "Użycie: /drwal ulepszenie <gracz> <id> <poziom>"); return; }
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
            feature.sendWarning(player, "Użycie: /drwal wyczysc <gracz> <statystyka> potwierdz");
            feature.sendWarning(player, "Statystyki: " + String.join(", ", JobCommandNames.stats()));
            return;
        }

        String stat = JobCommandNames.canonicalStat(args[2]);
        if (stat.isEmpty()) {
            feature.sendWarning(player, "Nieznana statystyka: " + args[2] + ". Dostępne: " + String.join(", ", JobCommandNames.stats()));
            return;
        }
        if (args.length < 4 || !JobCommandNames.isConfirm(args[3])) {
            feature.sendWarning(player, "UWAGA! To usunie „" + stat + "” gracza " + args[1] + " w pracy Drwal.");
            feature.sendWarning(player, "Aby potwierdzić: /drwal wyczysc " + args[1] + " " + stat + " potwierdz");
            return;
        }

        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { feature.sendWarning(player, "Gracz nie jest online."); return; }
        if (JobCommandNames.statKey(stat).equals("all")) feature.manager().cancel(target);
        feature.data().clear(target, JobCommandNames.statKey(stat));
        feature.sendSuccess(player, "Wyczyszczono „" + stat + "” gracza " + target.getName() + " w pracy Drwal.");
    }

    /**
     * Usunięcie postępu gracza w tej pracy. Wymaga potwierdzenia („potwierdz”),
     * a wcześniej kończy aktywną pracę, żeby nie zostawić wiszącej sesji.
     */
    private void reset(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 2) { feature.sendWarning(player, "Użycie: /drwal reset <gracz> potwierdz"); return; }
        if (args.length < 3 || !JobCommandNames.isConfirm(args[2])) {
            feature.sendWarning(player, "UWAGA! To usunie cały postęp gracza " + args[1] + " w pracy Drwal (poziom, XP, punkty, ulepszenia).");
            feature.sendWarning(player, "Aby potwierdzić: /drwal reset " + args[1] + " potwierdz");
            return;
        }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { feature.sendWarning(player, "Gracz nie jest online."); return; }
        feature.manager().cancel(target);
        feature.data().reset(target);
        feature.sendSuccess(player, "Usunięto postęp gracza " + target.getName() + " w pracy Drwal.");
    }

    private boolean admin(Player player) {
        if (!player.hasPermission("lumberjack.admin")) { feature.sendWarning(player, "Nie masz uprawnień."); return false; }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String current = args[args.length - 1].toLowerCase(Locale.ROOT);
        String sub = JobCommandNames.canonical(args[0]);
        boolean admin = sender.hasPermission("lumberjack.admin");

        if (args.length == 1) {
            List<String> options = new ArrayList<>(JobCommandNames.playerCommands());
            if (admin) {
                options.addAll(JobCommandNames.adminCommands());
                options.addAll(List.of("odnowstanowisko", "odnowwszystko"));
            }
            return filter(options, current);
        }

        if (!admin) return List.of();

        // Drugi argument: nick gracza (albo id ulepszenia / stanowiska).
        if (args.length == 2) {
            if (List.of("ulepsz", "info", "ulepszenie", "upgrade", "skillinfo", "setskill").contains(args[0].toLowerCase(Locale.ROOT))) {
                return filter(skillIds(), current);
            }
            if (List.of("stanowiska", "usunstanowisko", "odnowstanowisko", "stations", "removestation", "resetstation").contains(args[0].toLowerCase(Locale.ROOT))) {
                return filter(List.copyOf(feature.configManager().stations().keySet()), current);
            }
            if (PLAYER_COMMANDS.contains(sub)) return filter(playerNames(), current);
            return List.of();
        }

        // Trzeci argument: statystyka / poziom / ulepszenie / potwierdzenie.
        if (args.length == 3) {
            if (sub.equals("wyczysc")) return filter(JobCommandNames.stats(), current);
            if (sub.equals("ulepszenie")) return filter(skillIds(), current);
            if (sub.equals("poziom")) return filter(JobCommandNames.levels(feature.configManager().maxLevel()), current);
            if (sub.equals("reset") || sub.equals("resetall")) return filter(JobCommandNames.confirmWords(), current);
            return List.of();
        }

        // Czwarty argument: potwierdzenie albo poziom ulepszenia.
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
