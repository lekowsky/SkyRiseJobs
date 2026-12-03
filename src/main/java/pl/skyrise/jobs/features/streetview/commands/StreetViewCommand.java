package pl.skyrise.jobs.features.streetview.commands;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import pl.skyrise.jobs.core.dialog.DialogAction;
import pl.skyrise.jobs.core.dialog.DialogUtil;
import pl.skyrise.jobs.core.jobs.JobCommandNames;
import pl.skyrise.jobs.core.util.ColorUtil;
import pl.skyrise.jobs.core.util.ItemBuilder;
import pl.skyrise.jobs.features.streetview.StreetViewFeature;
import pl.skyrise.jobs.features.streetview.listeners.StreetViewVehicleListener;
import pl.skyrise.jobs.features.streetview.model.Route;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class StreetViewCommand implements CommandExecutor, TabCompleter {

    /** Podkomendy administratora, które w drugim argumencie biorą nick gracza. */
    private static final List<String> PLAYER_COMMANDS = List.of("wyczysc", "reset", "resetall",
            "poziom", "punkty", "dodajpunkty", "ulepszenie", "setlevel", "setpoints", "addpoints", "setskill");


    private static final List<String> SKILLS = List.of("stabilizacja", "tempomat", "ostrosc");

    private final StreetViewFeature feature;

    public StreetViewCommand(StreetViewFeature feature) {
        this.feature = feature;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("zwrocpojazd")) {
            if (sender instanceof Player player) returnVehicle(player);
            else sender.sendMessage("§cTylko gracz może zwrócić pojazd.");
            return true;
        }
        // Komenda z czatu: wymagamy gracza, potem ten sam kod co dla przycisków dialogów.
        if (!(sender instanceof Player player)) { sender.sendMessage("§cTylko gracz może użyć tej komendy."); return true; }
        return execute(player, label, args);
    }

    /**
     * Wykonanie akcji pracy - wspólne dla komendy w czacie i przycisków w dialogach
     * (dialogi wołają to bezpośrednio: bez komendy i bez sprawdzania uprawnień).
     */
    public boolean execute(Player player, String label, String[] args) {
        if (args.length == 0) { feature.gui().openMain(player); return true; }

        switch (JobCommandNames.canonical(args[0])) {
            case "menu" -> feature.gui().openMain(player);
            case "pomoc" -> helpDialog(player);
            case "komendy" -> usage(player, label);
            case "start" -> start(player);
            case "koniec" -> returnVehicle(player);
            case "zwrocpojazd" -> returnVehicle(player);
            case "anuluj" -> cancel(player);
            case "ulepszenia" -> feature.gui().openSkills(player);
            case "ulepsz" -> { if (args.length > 1) feature.work().upgradeSkill(player, args[1]); else usage(player, label); }
            case "info" -> { if (args.length > 1) feature.gui().openSkillInfo(player, args[1]); else usage(player, label); }
            case "ustawnpc" -> setBoss(player);
            case "ustawspawn" -> setVehicleSpawn(player);
            case "usunspawn" -> clearVehicleSpawn(player);
            case "dodajcel" -> addPoint(player);
            case "usuncel" -> removePoint(player, args);
            case "wyczysccele" -> clearPoints(player);
            case "cele" -> listPoints(player);
            case "rozdzka" -> giveWand(player);
            case "ustawzwrot" -> setReturnRegion(player);
            case "usunzwrot" -> clearReturnRegion(player);
            case "trasa" -> route(player, args);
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

    // ---------------- POMOC ----------------

    private void usage(CommandSender player, String label) {
        raw(player, "#fcba03&lStreetView &8» &7Komendy pracy");
        raw(player, "#03dffc/" + label + " &8- &fotwiera menu pracy");
        raw(player, "#03dffc/" + label + " menu &8- &fotwiera menu pracy");
        raw(player, "#03dffc/" + label + " pomoc &8- &fjak pracować");
        raw(player, "#03dffc/" + label + " start &8- &frozpoczyna zlecenie i wypożycza pojazd");
        raw(player, "#03dffc/" + label + " koniec &8- &fzwraca pojazd w punkcie zwrotu (wypłata)");
        raw(player, "#03dffc/zwrocpojazd &8- &fzwraca pojazd w punkcie zwrotu");
        raw(player, "#03dffc/" + label + " anuluj &8- &fprzerywa zlecenie bez wypłaty");
        raw(player, "#03dffc/" + label + " ulepszenia &8- &fulepszenia za punkty umiejętności");
        raw(player, "#03dffc/" + label + " ulepsz <id> &8- &fkupuje poziom ulepszenia");
        raw(player, "#03dffc/" + label + " info <id> &8- &fopis ulepszenia");
        raw(player, "#03dffc/zakonczprace &8- &fprzerywa aktualną pracę bez wypłaty");
        if (player.hasPermission("streetview.admin")) {
            raw(player, "&eUlepszenia gracza: &fstabilizacja, tempomat, ostrosc");
            raw(player, "&eKomendy administratora:");
            raw(player, "#03dffc/" + label + " ustawnpc &8- &fustawia NPC pracy");
            raw(player, "#03dffc/" + label + " ustawspawn &8- &fustawia miejsce spawnu pojazdu");
            raw(player, "#03dffc/" + label + " usunspawn &8- &fusuwa miejsce spawnu pojazdu");
            raw(player, "#03dffc/" + label + " dodajcel &8- &fdodaje punkt zlecenia (GPS prowadzi od razu)");
            raw(player, "#03dffc/" + label + " usuncel <id> &8- &fusuwa punkt zlecenia");
            raw(player, "#03dffc/" + label + " wyczysccele &8- &fczyści listę punktów zleceń");
            raw(player, "#03dffc/" + label + " cele &8- &flista punktów zleceń");
            raw(player, "#03dffc/" + label + " rozdzka &8- &fróżdżka do regionu zwrotu pojazdu");
            raw(player, "#03dffc/" + label + " ustawzwrot &8- &fzapisuje region zwrotu pojazdu");
            raw(player, "#03dffc/" + label + " usunzwrot &8- &fusuwa region zwrotu pojazdu");
            raw(player, "&eTrasy pomiarowe:");
            raw(player, "#03dffc/" + label + " trasa record start <id> <nazwa> &8- &fnagrywa trasę podczas jazdy");
            raw(player, "#03dffc/" + label + " trasa record stop &8- &fzapisuje nagraną trasę");
            raw(player, "#03dffc/" + label + " trasa record cancel &8- &fanuluje nagrywanie");
            raw(player, "#03dffc/" + label + " trasa waypoint add <id> &8- &fdodaje punkt trasy w miejscu stania");
            raw(player, "#03dffc/" + label + " trasa waypoint save <id> &8- &fzapisuje trasę tworzoną pieszo");
            raw(player, "#03dffc/" + label + " trasa list &8- &flista tras");
            raw(player, "#03dffc/" + label + " trasa info <id> &8- &fszczegóły trasy");
            raw(player, "#03dffc/" + label + " trasa preview <id> &8- &fpodgląd trasy cząsteczkami (15s)");
            raw(player, "#03dffc/" + label + " trasa remove <id> &8- &fusuwa trasę");
            raw(player, "#03dffc/" + label + " trasa tp <id> <nr> &8- &fteleport do checkpointu trasy");
            raw(player, "&ePostać gracza:");
            raw(player, "#03dffc/" + label + " poziom <gracz> <poziom> &8- &fustawia poziom pracy");
            raw(player, "#03dffc/" + label + " punkty <gracz> <ile> &8- &fustawia punkty umiejętności");
            raw(player, "#03dffc/" + label + " dodajpunkty <gracz> <ile> &8- &fdodaje punkty umiejętności");
            raw(player, "#03dffc/" + label + " ulepszenie <gracz> <id> <poziom> &8- &fustawia poziom ulepszenia");
            raw(player, "#03dffc/" + label + " wyczysc <gracz> <statystyka> potwierdz &8- &fusuwa jedną statystykę");
            raw(player, "&7Statystyki: &f" + String.join(", ", JobCommandNames.stats()));
            raw(player, "#03dffc/" + label + " reset <gracz> potwierdz &8- &fusuwa postęp gracza w tej pracy");
        }
    }

    private void raw(CommandSender player, String message) { player.sendMessage(ColorUtil.color(message)); }

    /**
     * Po utworzeniu punktu GPS od razu wskazuje jego lokalizację.
     * silent = true: bez komunikatów "Nawigacja GPS ustawiona" i "Dotarłeś do celu"
     * (administrator stoi na punkcie, więc nawigacja i tak kończy się w miejscu).
     */
    private void startGpsTo(Player player, Location location, String label) {
        if (player == null || location == null || location.getWorld() == null) return;
        if (!feature.plugin().gps().start(player, location, label, true) && player.isOnline()) {
            feature.sendWarning(player, "Nie udało się ustawić GPS do tego punktu.");
        }
    }

    private void helpDialog(Player player) {
        DialogUtil.show(feature.plugin(), player, "§d§lStreetView §7- §fJak pracować?",
                String.join("\n", feature.config().getStringList("help")),
                List.of(new DialogAction("§c§lPowrót", "/streetview menu")));
    }

    // ---------------- GRACZ ----------------

    private void start(Player player) {
        feature.work().start(player);
    }

    private void cancel(Player player) {
        feature.work().cancel(player);
    }

    private void returnVehicle(Player player) {
        feature.work().returnVehicle(player);
    }

    // ---------------- TRASY ----------------

    private void route(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 2) {
            raw(player, "#fcba03&lStreetView &8» &7Komendy tras");
            raw(player, "#03dffc/streetview trasa nagrywaj start <id> <nazwa> &8- &fnagrywanie trasy podczas jazdy");
            raw(player, "#03dffc/streetview trasa nagrywaj stop &8- &fzapisanie nagranej trasy");
            raw(player, "#03dffc/streetview trasa nagrywaj anuluj &8- &fanulowanie nagrywania");
            raw(player, "#03dffc/streetview trasa punkt dodaj <id> &8- &fdodanie punktu w miejscu stania");
            raw(player, "#03dffc/streetview trasa punkt zapisz <id> &8- &fzapisanie trasy tworzonej pieszo");
            raw(player, "#03dffc/streetview trasa lista|info|podglad|usun|tp &8- &fzarządzanie trasami");
            return;
        }

        // Nazwy polskie są główne, angielskie zostają jako aliasy.
        switch (switch (args[1].toLowerCase()) {
            case "nagrywaj", "record" -> "nagrywaj";
            case "punkt", "waypoint" -> "punkt";
            case "lista", "list" -> "lista";
            case "info" -> "info";
            case "podglad", "preview" -> "podglad";
            case "usun", "remove" -> "usun";
            case "tp" -> "tp";
            default -> args[1].toLowerCase();
        }) {
            case "nagrywaj" -> routeRecord(player, args);
            case "punkt" -> routeWaypoint(player, args);
            case "lista" -> routeList(player);
            case "info" -> routeInfo(player, args);
            case "podglad" -> routePreview(player, args);
            case "usun" -> routeRemove(player, args);
            case "tp" -> routeTeleport(player, args);
            default -> raw(player, "&cNieznana komenda tras. Użyj: /streetview trasa");
        }
    }

    private void routeRecord(Player player, String[] args) {
        if (args.length < 3) { feature.sendWarning(player, "Użycie: /streetview trasa nagrywaj <start|stop|anuluj> <id> <nazwa>"); return; }

        switch (args[2].toLowerCase()) {
            case "start" -> {
                if (args.length < 4) { feature.sendWarning(player, "Użycie: /streetview route record start <id> <nazwa>"); return; }
                if (feature.routes().isRecording(player)) { feature.sendWarning(player, "Nagrywasz już trasę. Zakończ ją: /streetview trasa nagrywaj stop"); return; }
                String id = args[3].toLowerCase();
                String name = args.length > 4 ? String.join(" ", java.util.Arrays.copyOfRange(args, 4, args.length)) : id;
                feature.routes().startRecording(player, id, name, false);
                feature.sendSuccess(player, "Nagrywanie trasy §e" + name + " §arozpoczęte. Jedź trasą, potem wpisz §e/streetview trasa nagrywaj stop§a.");
            }
            case "stop" -> {
                Route route = feature.routes().stopRecording(player);
                if (route == null) { feature.sendWarning(player, "Nie masz aktywnego nagrania albo trasa ma za mało punktów (min. 2)."); return; }
                feature.sendSuccess(player, "Zapisano trasę §e" + route.name() + " §a(" + route.id() + "): §e" + route.checkpointCount()
                        + " §apunktów, długość §e" + Math.round(route.length()) + "m§a.");
            }
            case "anuluj", "cancel" -> {
                feature.routes().cancelRecording(player);
                feature.sendWarning(player, "Anulowano nagrywanie trasy.");
            }
            default -> feature.sendWarning(player, "Użycie: /streetview trasa nagrywaj <start|stop|anuluj>");
        }
    }

    private void routeWaypoint(Player player, String[] args) {
        if (args.length < 4) { feature.sendWarning(player, "Użycie: /streetview trasa punkt <dodaj|zapisz> <id>"); return; }

        String id = args[3].toLowerCase();
        switch (args[2].toLowerCase()) {
            case "dodaj", "add" -> {
                feature.routes().addWaypoint(player, id, id);
                var recording = feature.routes().recording(player);
                int size = recording == null ? 0 : recording.size();
                feature.sendSuccess(player, "Dodano punkt trasy §e" + id + "§a. Liczba punktów: §e" + size + "§a.");
            }
            case "zapisz", "save" -> {
                Route route = feature.routes().stopRecording(player);
                if (route == null) { feature.sendWarning(player, "Brak punktów do zapisania (min. 2). Dodaj je: /streetview trasa punkt dodaj " + id); return; }
                feature.sendSuccess(player, "Zapisano trasę §e" + route.name() + " §a(" + route.id() + "): §e" + route.checkpointCount()
                        + " §apunktów, długość §e" + Math.round(route.length()) + "m§a.");
            }
            default -> feature.sendWarning(player, "Użycie: /streetview trasa punkt <dodaj|zapisz> <id>");
        }
    }

    private void routeList(Player player) {
        List<Route> routes = feature.configManager().routeList();
        raw(player, "#fcba03&lStreetView &8» &7Trasy pomiarowe: &f" + routes.size());
        for (Route route : routes) {
            raw(player, "&d" + route.id() + " &8- &f" + route.name() + " &8| &f" + route.segmentCount()
                    + " odc. &8| &f" + Math.round(route.length()) + "m &8| &fx" + route.payMultiplier());
        }
    }

    private void routeInfo(Player player, String[] args) {
        if (args.length < 3) { feature.sendWarning(player, "Użycie: /streetview route info <id>"); return; }
        Route route = feature.configManager().route(args[2]);
        if (route == null) { feature.sendWarning(player, "Nie znaleziono trasy: " + args[2]); return; }

        raw(player, "#fcba03&lStreetView &8» &7Trasa: &d" + route.name());
        raw(player, "&7Id: &f" + route.id());
        raw(player, "&7Odcinki: &f" + route.segmentCount() + " &8| &7Checkpointy: &f" + route.checkpointCount());
        raw(player, "&7Długość: &f" + Math.round(route.length()) + "m");
        raw(player, "&7Korytarz: &f±" + route.corridorWidth() + " bloków &8| &7Promień punktu: &f" + route.checkpointRadius());
        raw(player, "&7Mnożnik wypłaty: &fx" + route.payMultiplier() + " &8| &7Prędkość: &f"
                + (route.hasCustomSpeed() ? route.speedMin() + "-" + route.speedMax() + " km/h" : "globalna (" + feature.configManager().scanMinSpeed() + "-" + feature.configManager().scanMaxSpeed() + ")"));
        Location start = route.start();
        if (start != null && start.getWorld() != null) {
            raw(player, "&7Start: &f" + start.getWorld().getName() + " " + start.getBlockX() + ", " + start.getBlockY() + ", " + start.getBlockZ());
        }
    }

    private void routePreview(Player player, String[] args) {
        if (args.length < 3) { feature.sendWarning(player, "Użycie: /streetview route preview <id>"); return; }
        Route route = feature.configManager().route(args[2]);
        if (route == null) { feature.sendWarning(player, "Nie znaleziono trasy: " + args[2]); return; }
        feature.routes().preview(player, route);
        feature.sendSuccess(player, "Podgląd trasy §e" + route.name() + " §aprzez 15 sekund.");
    }

    private void routeRemove(Player player, String[] args) {
        if (args.length < 3) { feature.sendWarning(player, "Użycie: /streetview route remove <id>"); return; }
        if (feature.configManager().removeRoute(args[2])) feature.sendSuccess(player, "Usunięto trasę " + args[2].toLowerCase() + ".");
        else feature.sendWarning(player, "Nie znaleziono trasy: " + args[2]);
    }

    private void routeTeleport(Player player, String[] args) {
        if (args.length < 4) { feature.sendWarning(player, "Użycie: /streetview route tp <id> <nr>"); return; }
        Route route = feature.configManager().route(args[2]);
        if (route == null) { feature.sendWarning(player, "Nie znaleziono trasy: " + args[2]); return; }
        Integer index = number(player, args[3]);
        if (index == null) return;
        if (index < 1 || index > route.checkpointCount()) {
            feature.sendWarning(player, "Trasa ma checkpointy 1-" + route.checkpointCount() + ".");
            return;
        }
        player.teleport(route.checkpoint(index - 1));
        feature.sendSuccess(player, "Teleportowano do checkpointu " + index + " trasy " + route.name() + ".");
    }

    // ---------------- USTAWIENIA ----------------

    private void setVehicleSpawn(Player player) {
        if (!admin(player)) return;
        feature.configManager().setVehicleSpawnLocation(player.getLocation());
        feature.sendSuccess(player, "Ustawiono miejsce spawnu pojazdu StreetView.");
    }

    private void clearVehicleSpawn(Player player) {
        if (!admin(player)) return;
        feature.configManager().clearVehicleSpawnLocation();
        feature.sendWarning(player, "Usunięto miejsce spawnu pojazdu StreetView.");
    }

    private void addPoint(Player player) {
        if (!admin(player)) return;
        Location location = player.getLocation();
        feature.configManager().addJobPoint(location);
        int count = feature.configManager().jobPoints().size();
        feature.sendSuccess(player, "Dodano punkt zlecenia StreetView. Liczba punktów: " + count + ".");
        startGpsTo(player, location, "Punkt zlecenia StreetView #" + count);
    }

    private void removePoint(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 2) { feature.sendWarning(player, "Użycie: /streetview removepoint <id>"); return; }
        Integer id = number(player, args[1]);
        if (id == null) return;
        if (feature.configManager().removeJobPoint(id)) feature.sendSuccess(player, "Usunięto punkt zlecenia numer " + id + ".");
        else feature.sendWarning(player, "Nie znaleziono punktu o numerze " + id + ".");
    }

    private void clearPoints(Player player) {
        if (!admin(player)) return;
        feature.configManager().clearJobPoints();
        feature.sendWarning(player, "Wyczyszczono listę punktów zleceń StreetView.");
    }

    private void listPoints(Player player) {
        var points = feature.configManager().jobPoints();
        raw(player, "#fcba03&lStreetView &8» &7Punkty zleceń: &f" + points.size());
        for (int i = 0; i < points.size(); i++) {
            var loc = points.get(i);
            raw(player, "&e" + (i + 1) + ". &f" + loc.getWorld().getName() + " &7- &f" + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ());
        }
    }

    private void giveWand(Player player) {
        if (!admin(player)) return;
        player.getInventory().addItem(new ItemBuilder(Material.STICK)
                .name("§dRóżdżka zwrotu pojazdu")
                .modelData(StreetViewVehicleListener.RETURN_WAND_MODEL_DATA)
                .lore("§7LPM - punkt 1 regionu", "§7PPM - punkt 2 regionu", "§7Potem użyj /streetview setreturnregion")
                .glow()
                .build());
        feature.sendSuccess(player, "Otrzymałeś różdżkę regionu zwrotu pojazdu.");
    }

    private void setReturnRegion(Player player) {
        if (!admin(player)) return;
        var selection = StreetViewVehicleListener.selection(player.getUniqueId());
        if (selection[0] == null || selection[1] == null) { feature.sendWarning(player, "Najpierw zaznacz dwa punkty różdżką."); return; }
        feature.configManager().setReturnPos1(selection[0]);
        feature.configManager().setReturnPos2(selection[1]);
        feature.sendSuccess(player, "Zapisano region zwrotu pojazdu.");
    }

    private void clearReturnRegion(Player player) {
        if (!admin(player)) return;
        feature.configManager().clearReturnRegion();
        feature.sendWarning(player, "Usunięto region zwrotu pojazdu StreetView.");
    }

    private void setBoss(Player player) {
        if (!admin(player)) return;
        feature.configManager().setNpcLocation(player.getLocation());
        if (feature.npcManager() != null) feature.npcManager().createNpc();
        feature.sendSuccess(player, "Ustawiono NPC pracy StreetView.");
    }

    private void setPoints(Player player, String[] args) {
        if (!admin(player)) return;
        Player target = target(player, args); if (target == null || args.length < 3) return;
        Integer value = number(player, args[2]); if (value == null) return;
        feature.data().setPoints(target, value);
        feature.sendSuccess(player, "Ustawiono punkty graczowi " + target.getName() + ".");
    }

    private void addPoints(Player player, String[] args) {
        if (!admin(player)) return;
        Player target = target(player, args); if (target == null || args.length < 3) return;
        Integer value = number(player, args[2]); if (value == null) return;
        feature.data().addPoints(target, value);
        feature.sendSuccess(player, "Dodano punkty graczowi " + target.getName() + ".");
    }

    private void setSkill(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 4) { feature.sendWarning(player, "Użycie: /streetview setskill <gracz> <id> <poziom>"); return; }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { feature.sendWarning(player, "Gracz nie jest online."); return; }
        Integer value = number(player, args[3]); if (value == null) return;
        feature.data().setSkillLevel(target, args[2], value);
        feature.sendSuccess(player, "Ustawiono ulepszenie " + args[2].toLowerCase() + " graczowi " + target.getName() + " na poziom " + value + ".");
    }

    private void setLevel(Player player, String[] args) {
        if (!admin(player)) return;
        Player target = target(player, args); if (target == null || args.length < 3) return;
        Integer value = number(player, args[2]); if (value == null) return;
        feature.data().setLevel(target, value);
        feature.sendSuccess(player, "Ustawiono poziom pracy graczowi " + target.getName() + ".");
    }

    /**
     * Usunięcie jednej statystyki gracza w tej pracy („wszystko” = cały postęp).
     * Wymaga potwierdzenia i podania statystyki.
     */
    private void clearStat(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 3) {
            feature.sendWarning(player, "Użycie: /streetview wyczysc <gracz> <statystyka> potwierdz");
            feature.sendWarning(player, "Statystyki: " + String.join(", ", JobCommandNames.stats()));
            return;
        }

        String stat = JobCommandNames.canonicalStat(args[2]);
        if (stat.isEmpty()) {
            feature.sendWarning(player, "Nieznana statystyka: " + args[2] + ". Dostępne: " + String.join(", ", JobCommandNames.stats()));
            return;
        }
        if (args.length < 4 || !JobCommandNames.isConfirm(args[3])) {
            feature.sendWarning(player, "UWAGA! To usunie „" + stat + "” gracza " + args[1] + " w pracy StreetView.");
            feature.sendWarning(player, "Aby potwierdzić: /streetview wyczysc " + args[1] + " " + stat + " potwierdz");
            return;
        }

        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { feature.sendWarning(player, "Gracz nie jest online."); return; }
        if (JobCommandNames.statKey(stat).equals("all")) feature.work().cancel(target);
        feature.data().clear(target, JobCommandNames.statKey(stat));
        feature.sendSuccess(player, "Wyczyszczono „" + stat + "” gracza " + target.getName() + " w pracy StreetView.");
    }

    /**
     * Usunięcie postępu gracza w tej pracy. Wymaga potwierdzenia („potwierdz”),
     * a wcześniej kończy aktywne zlecenie, żeby nie zostawić wiszącej sesji.
     */
    private void reset(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 2) { feature.sendWarning(player, "Użycie: /streetview reset <gracz> potwierdz"); return; }
        if (args.length < 3 || !JobCommandNames.isConfirm(args[2])) {
            feature.sendWarning(player, "UWAGA! To usunie cały postęp gracza " + args[1] + " w pracy StreetView (poziom, XP, punkty, ulepszenia).");
            feature.sendWarning(player, "Aby potwierdzić: /streetview reset " + args[1] + " potwierdz");
            return;
        }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { feature.sendWarning(player, "Gracz nie jest online."); return; }
        feature.work().cancel(target);
        feature.data().reset(target);
        feature.sendSuccess(player, "Usunięto postęp gracza " + target.getName() + " w pracy StreetView.");
    }

    // ---------------- POMOCNICZE ----------------

    private boolean admin(Player player) {
        if (!player.hasPermission("streetview.admin")) {
            feature.sendWarning(player, "Nie masz uprawnień.");
            return false;
        }
        return true;
    }

    private Player target(Player player, String[] args) {
        if (args.length < 2) { feature.sendWarning(player, "Podaj gracza."); return null; }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) feature.sendWarning(player, "Gracz nie jest online.");
        return target;
    }

    private Integer number(CommandSender player, String raw) {
        try { return Integer.parseInt(raw); }
        catch (NumberFormatException exception) { feature.sendWarning(player, "Podaj poprawną liczbę."); return null; }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String current = args[args.length - 1].toLowerCase(Locale.ROOT);
        String sub = JobCommandNames.canonical(args[0]);
        boolean admin = sender.hasPermission("streetview.admin");

        if (args.length == 1) {
            List<String> options = new ArrayList<>(JobCommandNames.playerCommands());
            options.remove("sklep"); // streetview nie ma sklepu z narzędziami
            options.add("zwrocpojazd");
            if (admin) {
                options.addAll(JobCommandNames.adminCommands());
                options.addAll(List.of("ustawspawn", "usunspawn", "ustawzwrot", "usunzwrot",
                        "cele", "dodajcel", "usuncel", "wyczysccele", "trasa", "wyczysc"));
            }
            return filter(options, current);
        }

        // Podkomendy tras mają własne podpowiedzi.
        if (sub.equals("trasa") && admin) return routeTab(sender, args, current);

        if (!admin) return List.of();

        if (args.length == 2) {
            if (List.of("ulepsz", "info", "ulepszenie", "upgrade", "skillinfo", "setskill").contains(args[0].toLowerCase(Locale.ROOT))) {
                return filter(SKILLS, current);
            }
            if (PLAYER_COMMANDS.contains(sub)) return filter(playerNames(), current);
            if (List.of("usuncel", "removepoint").contains(sub)) return filter(jobPointIds(), current);
            return List.of();
        }

        if (args.length == 3) {
            if (sub.equals("wyczysc")) return filter(JobCommandNames.stats(), current);
            if (sub.equals("ulepszenie")) return filter(SKILLS, current);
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

    /** Podpowiedzi dla podkomend tras (nagrywanie, waypointy, lista, podgląd...). */
    private List<String> routeTab(CommandSender sender, String[] args, String current) {
        if (args.length == 2) {
            return filter(List.of("nagrywaj", "record", "punkt", "waypoint", "lista", "list",
                    "info", "podglad", "preview", "usun", "remove", "tp"), current);
        }
        String second = JobCommandNames.canonical(args[1]);
        if (args.length == 3) {
            if (second.equals("nagrywaj") || second.equals("record")) return filter(List.of("start", "stop", "anuluj", "cancel"), current);
            if (second.equals("punkt") || second.equals("waypoint")) return filter(List.of("dodaj", "add", "zapisz", "save"), current);
            return filter(routeIds(current), current);
        }
        if (args.length == 4 && List.of("info", "podglad", "usun", "remove", "tp", "preview").contains(args[1].toLowerCase(Locale.ROOT))) {
            return filter(routeIds(current), current);
        }
        return List.of();
    }

    private List<String> jobPointIds() {
        var points = feature.configManager().jobPoints();
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < points.size(); i++) ids.add(String.valueOf(i + 1));
        return List.copyOf(ids);
    }

    private static List<String> playerNames() {
        return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
    }

    private static List<String> filter(List<String> options, String prefix) {
        return options.stream().filter(option -> option.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
    }

    private List<String> routeIds(String prefix) {
        return feature.configManager().routes().keySet().stream()
                .filter(id -> id.toLowerCase().startsWith(prefix.toLowerCase())).toList();
    }

}
