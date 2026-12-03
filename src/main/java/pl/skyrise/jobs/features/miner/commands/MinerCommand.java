package pl.skyrise.jobs.features.miner.commands;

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
import pl.skyrise.jobs.features.miner.MinerFeature;
import pl.skyrise.jobs.features.miner.listeners.MinerListener;
import pl.skyrise.jobs.features.miner.managers.MinerConfig;
import pl.skyrise.jobs.features.miner.model.MineZone;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class MinerCommand implements CommandExecutor, TabCompleter {

    /** Podkomendy administratora, które w drugim argumencie biorą nick gracza. */
    private static final List<String> PLAYER_COMMANDS = List.of("wyczysc", "reset", "resetall",
            "poziom", "punkty", "dodajpunkty", "ulepszenie", "setlevel", "setpoints", "addpoints", "setskill");

    private final MinerFeature feature;

    public MinerCommand(MinerFeature feature) { this.feature = feature; }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("§cTylko gracz może użyć tej komendy."); return true; }
        return execute(player, label, args);
    }

    /** Wykonanie akcji - wspólne dla komendy w czacie i przycisków w dialogach. */
    public boolean execute(Player player, String label, String[] args) {
        if (args.length == 0) { feature.gui().openMain(player); return true; }

        switch (JobCommandNames.canonical(args[0])) {
            case "menu" -> feature.gui().openMain(player);
            case "pomoc" -> feature.gui().openHelp(player);
            case "komendy" -> usage(player, label);
            case "start" -> feature.manager().start(player);
            case "koniec" -> feature.manager().finish(player);
            case "anuluj" -> feature.manager().cancel(player);
            case "sklep" -> feature.gui().openTools(player);
            case "oddajkilof" -> feature.manager().returnPickaxe(player);
            case "ulepszenia" -> feature.gui().openSkills(player);
            case "ulepsz" -> { if (args.length > 1) feature.manager().upgradeSkill(player, args[1]); else usage(player, label); }
            case "info" -> { if (args.length > 1) feature.gui().openSkillInfo(player, args[1]); else usage(player, label); }
            case "ustawnpc" -> setBoss(player, args);
            case "hologramy" -> rebuildHolograms(player);
            case "generator" -> feature.gui().openGenerator(player);
            case "ceny" -> feature.gui().openPrices(player);
            case "diag" -> diagnose(player);
            case "usunnpc" -> removeBoss(player, args);
            case "npcs" -> listBosses(player);
            case "rozdzka" -> wand(player);
            case "ustawkopalnie" -> setMine(player);
            case "ustawstrefe" -> setZone(player, args);
            case "strefy" -> listZones(player, args);
            case "usunstrefe" -> removeZone(player, args);
            case "odnowstrefe" -> resetZone(player, args);
            case "edytujstrefe" -> editZone(player, args);
            case "ustawhologram" -> setHologram(player, args);
            case "odnowwszystko" -> resetAllZones(player);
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
        raw(sender, feature.configManager().color() + "&lGórnik &8» &7Komendy pracy");
        raw(sender, "#03dffc/" + label + " &8- &fotwiera menu pracy");
        raw(sender, "#03dffc/" + label + " menu &8- &fotwiera menu pracy");
        raw(sender, "#03dffc/" + label + " pomoc &8- &fjak pracować");
        raw(sender, "#03dffc/" + label + " start &8- &frozpoczyna pracę (wymaga kilofa w ręce)");
        raw(sender, "#03dffc/" + label + " koniec &8- &fsprzedaje urobek i oddaje kilof (wypłata)");
        raw(sender, "#03dffc/" + label + " anuluj &8- &f kończy pracę (przy szefie bez kary)");
        raw(sender, "#03dffc/" + label + " sklep &8- &fwypożycza kilof za kaucją");
        raw(sender, "#03dffc/" + label + " oddajkilof &8- &foddaje kilof i odzyskuje kaucję");
        raw(sender, "#03dffc/" + label + " ulepszenia &8- &fulepszenia za punkty umiejętności");
        raw(sender, "#03dffc/" + label + " ulepsz <id> &8- &fkupuje poziom ulepszenia");
        raw(sender, "#03dffc/" + label + " info <id> &8- &fopis ulepszenia");
        raw(sender, "#03dffc/zakonczprace &8- &fprzerywa aktualną pracę bez wypłaty");
        if (sender.hasPermission("miner.admin")) {
            raw(sender, "&eKomendy administratora:");
            raw(sender, "#03dffc/" + label + " ustawnpc [id] [strefy] &8- &fustawia NPC i przypisuje go do stref (np. 1,2,3)");
            raw(sender, "#03dffc/" + label + " hologramy &8- &fprzebudowuje hologramy stref");
            raw(sender, "#03dffc/" + label + " generator &8- &fskrzynkowy generator rud (konfiguracja klikiem)");
            raw(sender, "#03dffc/" + label + " ceny &8- &fskrzynkowy cennik surowców (zmiana cen klikiem)");
            raw(sender, "#03dffc/" + label + " diag &8- &fdiagnostyka stref (poziom, bloki, gdzie stoisz)");
            raw(sender, "#03dffc/" + label + " usunnpc <id> &8- &fusuwa NPC pracy");
            raw(sender, "#03dffc/" + label + " npcs &8- &flista NPC pracy");
            raw(sender, "#03dffc/" + label + " rozdzka &8- &fróżdżka do zaznaczania (LPM/PPM)");
            raw(sender, "#03dffc/" + label + " ustawkopalnie &8- &fzapisuje obrys całej kopalni");
            raw(sender, "#03dffc/" + label + " ustawstrefe <id> <poziom> [mnożnik] [cooldown] &8- &fzapisuje strefę");
            raw(sender, "#03dffc/" + label + " strefy [id] &8- &flista stref albo szczegóły jednej");
            raw(sender, "#03dffc/" + label + " usunstrefe <id> &8- &fusuwa strefę");
            raw(sender, "#03dffc/" + label + " odnowstrefe <id> &8- &fodnawia jedną strefę");
            raw(sender, "#03dffc/" + label + " edytujstrefe <id> <pole> <wartość> &8- &fedycja strefy (poziom, mnoznik, cooldown, reset, npc)");
            raw(sender, "#03dffc/" + label + " edytujstrefe <id> bloki &8- &fponowne skanowanie bloków z zaznaczenia");
            raw(sender, "#03dffc/" + label + " ustawhologram <id> &8- &fhologram z odliczaniem do resetu strefy");
            raw(sender, "#03dffc/" + label + " odnowwszystko &8- &fodnawia wszystkie strefy");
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

    /**
     * Ustawia NPC i (opcjonalnie) przypisuje go do stref: /gornik ustawnpc [id] [strefy]
     * Strefy podajemy po przecinku, np. /gornik ustawnpc szef 1,2,3
     */
    private void setBoss(Player player, String[] args) {
        if (!admin(player)) return;

        String id = args.length > 1 ? args[1].toLowerCase() : feature.configManager().defaultNpc();
        String skin = feature.configManager().hasNpc(id) ? feature.configManager().npcSkin(id) : feature.config().getString("npc.skin", "Steve");
        feature.configManager().setNpc(id, player.getLocation(), skin);

        int assigned = 0;
        List<String> unknown = new ArrayList<>();
        if (args.length > 2) {
            for (String raw : args[2].split(",")) {
                String zoneId = raw.trim().toLowerCase();
                if (zoneId.isEmpty()) continue;
                if (!feature.config().contains("zones." + zoneId)) { unknown.add(zoneId); continue; }
                feature.configManager().editZone(zoneId, "npc", id);
                assigned++;
            }
            feature.saveConfig();
            feature.manager().refreshZones();
        }

        if (feature.npcManager() != null) feature.npcManager().create(id);

        if (args.length > 2) {
            feature.sendSuccess(player, "Ustawiono NPC " + id + " i przypisano go do stref: " + assigned + ".");
            if (!unknown.isEmpty()) feature.sendWarning(player, "Nie ma takich stref: " + String.join(", ", unknown));
        } else {
            feature.sendSuccess(player, "Ustawiono NPC górnika: " + id + ".");
        }
    }

    /** Przebudowanie wszystkich hologramów (np. po ręcznym usunięciu entity). */
    /** Diagnostyka: dlaczego strefa nie działa / gdzie stoi gracz. */
    private void diagnose(Player player) {
        if (!admin(player)) return;
        raw(player, feature.configManager().color() + "&lGórnik &8» &7Diagnostyka");
        raw(player, "&7Stref w pamięci: &f" + feature.manager().zoneCount());
        raw(player, "&7Twój poziom pracy: &f" + feature.data().level(player));
        raw(player, "&7Kopalnia ustawiona: &f" + feature.configManager().mineSet());

        var zone = feature.manager().findZone(player.getLocation());
        if (zone == null) {
            raw(player, "&7Stoisz w strefie: &cnie");
        } else {
            raw(player, "&7Stoisz w strefie: &a" + zone.id());
            raw(player, "&7  wymagany poziom: &f" + zone.requiredLevel() + " &7| Twoje wejście dozwolone: &f"
                    + feature.manager().canEnter(player, zone));
            raw(player, "&7  bloków: &f" + zone.size() + " &7| reset: &f" + zone.resetSeconds() + "s");
        }
    }

    private void rebuildHolograms(Player player) {
        if (!admin(player)) return;
        feature.manager().refreshZones();
        feature.sendSuccess(player, "Odświeżono hologramy stref.");
    }

    private void removeBoss(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 2) { feature.sendWarning(player, "Użycie: /gornik usunnpc <id>"); return; }
        String id = args[1].toLowerCase();
        if (!feature.configManager().removeNpc(id)) { feature.sendWarning(player, "Nie ma NPC o id: " + id); return; }
        if (feature.npcManager() != null) feature.npcManager().remove(id);
        feature.sendSuccess(player, "Usunięto NPC górnika: " + id + ".");
    }

    private void listBosses(Player player) {
        if (!admin(player)) return;
        var ids = feature.configManager().npcIds();
        raw(player, feature.configManager().color() + "&lGórnik &8» &7NPC: &f" + ids.size());
        for (String id : ids) {
            var location = feature.configManager().npcLocation(id);
            raw(player, "&e" + id + " &8- &f" + (location == null ? "brak lokalizacji"
                    : location.getWorld().getName() + " " + location.getBlockX() + ", " + location.getBlockY() + ", " + location.getBlockZ()));

            // Strefy przypisane do tego NPC.
            List<String> zones = new ArrayList<>();
            for (String zoneId : feature.configManager().zones().keySet()) {
                if (id.equalsIgnoreCase(feature.configManager().npcFor(zoneId))) zones.add(zoneId);
            }
            raw(player, "  &7Strefy: &f" + (zones.isEmpty() ? "brak (domyślny NPC)" : String.join(", ", zones)));
        }
    }

    private void wand(Player player) {
        if (!admin(player)) return;
        player.getInventory().addItem(new ItemBuilder(Material.GOLDEN_PICKAXE)
                .name("§6Różdżka kopalni")
                .lore("§7LPM - róg 1", "§7PPM - róg 2",
                        "§7Potem /gornik ustawstrefe <id> <poziom>", "§7albo /gornik ustawkopalnie")
                .glow()
                .build());
        feature.sendSuccess(player, "Otrzymałeś różdżkę kopalni.");
    }

    private void setMine(Player player) {
        if (!admin(player)) return;
        if (!MinerListener.hasSelection(player)) { feature.sendWarning(player, "Najpierw zaznacz dwa rogi różdżką."); return; }
        var selection = MinerListener.selection(player.getUniqueId());
        feature.configManager().setMinePos1(selection[0]);
        feature.configManager().setMinePos2(selection[1]);
        feature.sendSuccess(player, "Zapisano obrys kopalni.");
    }

    private void setZone(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 3) { feature.sendWarning(player, "Użycie: /gornik ustawstrefe <id> <wymagany-poziom> [mnożnik] [cooldown-sekundy]"); return; }
        if (!MinerListener.hasSelection(player)) { feature.sendWarning(player, "Najpierw zaznacz dwa rogi różdżką."); return; }

        int requiredLevel;
        try { requiredLevel = Integer.parseInt(args[2]); }
        catch (NumberFormatException exception) { feature.sendWarning(player, "Podaj poprawny wymagany poziom."); return; }

        double multiplier = 1.0D;
        if (args.length > 3) {
            try {
                multiplier = Double.parseDouble(args[3].replace(',', '.'));
            } catch (NumberFormatException exception) {
                feature.sendWarning(player, "Podaj poprawny mnożnik (np. 1.0, 1.25, 2.5, 10).");
                return;
            }
            if (multiplier < 0.0D) { feature.sendWarning(player, "Mnożnik nie może być ujemny."); return; }
        }
        int cooldown = 60;
        if (args.length > 4) {
            try { cooldown = Integer.parseInt(args[4]); } catch (NumberFormatException ignored) {}
        }

        var selection = MinerListener.selection(player.getUniqueId());
        var slots = feature.configManager().collectOreSlots(selection[0], selection[1]);
        if (slots.isEmpty()) { feature.sendWarning(player, "W zaznaczeniu nie ma bloków do kopania."); return; }

        List<String> data = new ArrayList<>();
        for (MineZone.Slot slot : slots) data.add(slot.serialize());

        MineZone zone = feature.configManager().createZone(args[1].toLowerCase(), selection[0], selection[1],
                Math.max(0, requiredLevel), multiplier, Math.max(1, cooldown), data);
        feature.manager().refreshZones();
        feature.sendSuccess(player, "Zapisano strefę " + zone.id() + " (" + zone.size()
                + " bloków, poziom " + zone.requiredLevel() + ", mnożnik x"
                + String.format(Locale.US, "%.2f", zone.payoutMultiplier()) + ", cooldown " + zone.respawnSeconds() + "s).");
    }

    private void listZones(Player player, String[] args) {
        if (!admin(player)) return;
        var zones = feature.configManager().zones();

        if (args.length > 1) {
            MineZone zone = zones.get(args[1].toLowerCase());
            if (zone == null) { feature.sendWarning(player, "Nie znaleziono strefy: " + args[1]); return; }
            raw(player, feature.configManager().color() + "&lGórnik &8» &7Strefa: &f" + zone.id());
            raw(player, "&7Bloków: &f" + zone.size());
            raw(player, "&7Wymagany poziom: &f" + zone.requiredLevel());
            raw(player, "&7Mnożnik zarobku: &6x" + String.format(Locale.US, "%.2f", zone.payoutMultiplier()));
            raw(player, "&7Cooldown: &f" + zone.respawnSeconds() + "s");
            raw(player, "&7Bloków w odnawianiu: &e" + feature.manager().pendingRespawns(zone));
            return;
        }

        raw(player, feature.configManager().color() + "&lGórnik &8» &7Strefy: &f" + zones.size());
        for (MineZone zone : zones.values()) {
            raw(player, "&e" + zone.id() + " &8- &f" + zone.size() + " bloków &7| poziom: &f" + zone.requiredLevel()
                    + " &7| x" + String.format(Locale.US, "%.2f", zone.payoutMultiplier()) + " &7| cooldown: &f" + zone.respawnSeconds() + "s");
        }
    }

    private void removeZone(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 2) { feature.sendWarning(player, "Użycie: /gornik usunstrefe <id>"); return; }
        if (feature.configManager().removeZone(args[1].toLowerCase())) {
            feature.manager().refreshZones();
            feature.sendSuccess(player, "Usunięto strefę " + args[1] + ".");
        } else {
            feature.sendWarning(player, "Nie znaleziono strefy: " + args[1]);
        }
    }

    private void resetZone(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 2) { feature.sendWarning(player, "Użycie: /gornik odnowstrefe <id>"); return; }
        if (feature.manager().resetZone(args[1].toLowerCase())) {
            feature.sendSuccess(player, "Odnowiono strefę " + args[1] + ".");
        } else {
            feature.sendWarning(player, "Nie znaleziono strefy: " + args[1]);
        }
    }

    /**
     * Edycja istniejącej strefy: /gornik edytujstrefe <id> <pole> <wartość>
     * Pola: poziom, mnoznik, cooldown, reset, npc. Osobno: "bloki" (skanuje zaznaczenie).
     */
    private void editZone(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 3) {
            feature.sendWarning(player, "Użycie: /gornik edytujstrefe <id> <poziom|mnoznik|cooldown|reset|npc|bloki> <wartość>");
            return;
        }

        String id = args[1].toLowerCase();
        String field = args[2].toLowerCase();

        if (!feature.config().contains("zones." + id)) { feature.sendWarning(player, "Nie ma strefy: " + id); return; }

        if (field.equals("bloki")) {
            if (!MinerListener.hasSelection(player)) { feature.sendWarning(player, "Najpierw zaznacz dwa rogi różdżką."); return; }
            var selection = MinerListener.selection(player.getUniqueId());
            var slots = feature.configManager().collectOreSlots(selection[0], selection[1]);
            if (slots.isEmpty()) { feature.sendWarning(player, "W zaznaczeniu nie ma bloków do kopania."); return; }

            List<String> data = new ArrayList<>();
            for (MineZone.Slot slot : slots) data.add(slot.serialize());
            feature.configManager().refreshZoneBlocks(id, data);
            feature.manager().refreshZones();
            feature.sendSuccess(player, "Zapisano " + data.size() + " bloków strefy " + id + ".");
            return;
        }

        if (args.length < 4) { feature.sendWarning(player, "Użycie: /gornik edytujstrefe " + id + " " + field + " <wartość>"); return; }

        if (!feature.configManager().editZone(id, field, args[3])) {
            feature.sendWarning(player, "Nie udało się ustawić " + field + " na " + args[3] + " (sprawdź wartość i id NPC).");
            return;
        }
        feature.manager().refreshZones();
        feature.sendSuccess(player, "Zmieniono " + field + " strefy " + id + " na: " + args[3] + ".");
    }

    /** Hologram z informacją o strefie i odliczaniem do resetu (w miejscu stania). */
    private void setHologram(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 2) { feature.sendWarning(player, "Użycie: /gornik ustawhologram <id>"); return; }
        String id = args[1].toLowerCase();
        if (!feature.configManager().setHologram(id, player.getLocation())) {
            feature.sendWarning(player, "Nie ma strefy: " + id);
            return;
        }
        feature.manager().refreshZones();
        feature.sendSuccess(player, "Ustawiono hologram strefy " + id + ".");
    }

    private void resetAllZones(Player player) {
        if (!admin(player)) return;
        int count = feature.manager().resetAllZones();
        feature.sendSuccess(player, "Odnowiono stref: " + count + ".");
    }

    private void setLevel(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 3) { feature.sendWarning(player, "Użycie: /gornik poziom <gracz> <poziom>"); return; }
        Player target = target(player, args[1], args[0]);
        if (target == null) return;
        try { feature.data().setLevel(target, Integer.parseInt(args[2])); }
        catch (NumberFormatException exception) { feature.sendWarning(player, "Podaj poprawny poziom."); return; }
        feature.sendSuccess(player, "Ustawiono poziom pracy graczowi " + target.getName() + ".");
    }

    private void setPoints(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 3) { feature.sendWarning(player, "Użycie: /gornik punkty <gracz> <ile>"); return; }
        Player target = target(player, args[1], args[0]);
        if (target == null) return;
        try { feature.data().setPoints(target, Integer.parseInt(args[2])); }
        catch (NumberFormatException exception) { feature.sendWarning(player, "Podaj poprawną liczbę."); return; }
        feature.sendSuccess(player, "Ustawiono punkty umiejętności graczowi " + target.getName() + ".");
    }

    private void addPoints(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 3) { feature.sendWarning(player, "Użycie: /gornik dodajpunkty <gracz> <ile>"); return; }
        Player target = target(player, args[1], args[0]);
        if (target == null) return;
        try { feature.data().addPoints(target, Integer.parseInt(args[2])); }
        catch (NumberFormatException exception) { feature.sendWarning(player, "Podaj poprawną liczbę."); return; }
        feature.sendSuccess(player, "Dodano punkty umiejętności graczowi " + target.getName() + ".");
    }

    private void setSkill(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 4) { feature.sendWarning(player, "Użycie: /gornik ulepszenie <gracz> <id> <poziom>"); return; }
        Player target = target(player, args[1], args[0]);
        if (target == null) return;
        int level;
        try { level = Integer.parseInt(args[3]); }
        catch (NumberFormatException exception) { feature.sendWarning(player, "Podaj poprawny poziom."); return; }
        int max = feature.config().getInt("skills." + args[2].toLowerCase() + ".max-level", 1);
        feature.data().setSkillLevel(target, args[2].toLowerCase(), Math.max(0, Math.min(max, level)));
        feature.sendSuccess(player, "Ustawiono ulepszenie " + args[2].toLowerCase() + " graczowi " + target.getName() + ".");
    }

    /** Usunięcie jednej statystyki (albo wszystkiego: „wszystko”). Wymaga potwierdzenia. */
    private void clearStat(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 3) {
            feature.sendWarning(player, "Użycie: /gornik wyczysc <gracz> <statystyka> potwierdz");
            feature.sendWarning(player, "Statystyki: " + String.join(", ", JobCommandNames.stats()));
            return;
        }

        String stat = JobCommandNames.canonicalStat(args[2]);
        if (stat.isEmpty()) {
            feature.sendWarning(player, "Nieznana statystyka: " + args[2] + ". Dostępne: " + String.join(", ", JobCommandNames.stats()));
            return;
        }
        if (args.length < 4 || !JobCommandNames.isConfirm(args[3])) {
            feature.sendWarning(player, "UWAGA! To usunie „" + stat + "” gracza " + args[1] + " w pracy Górnik.");
            feature.sendWarning(player, "Aby potwierdzić: /gornik wyczysc " + args[1] + " " + stat + " potwierdz");
            return;
        }

        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { feature.sendWarning(player, "Gracz nie jest online."); return; }
        if (JobCommandNames.statKey(stat).equals("all")) feature.manager().cancel(target);
        feature.data().clear(target, JobCommandNames.statKey(stat));
        feature.sendSuccess(player, "Wyczyszczono „" + stat + "” gracza " + target.getName() + " w pracy Górnik.");
    }

    /** Usunięcie całego postępu gracza w tej pracy. Wymaga potwierdzenia. */
    private void reset(Player player, String[] args) {
        if (!admin(player)) return;
        if (args.length < 2) { feature.sendWarning(player, "Użycie: /gornik reset <gracz> potwierdz"); return; }
        if (args.length < 3 || !JobCommandNames.isConfirm(args[2])) {
            feature.sendWarning(player, "UWAGA! To usunie cały postęp gracza " + args[1] + " w pracy Górnik (poziom, XP, punkty, ulepszenia).");
            feature.sendWarning(player, "Aby potwierdzić: /gornik reset " + args[1] + " potwierdz");
            return;
        }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { feature.sendWarning(player, "Gracz nie jest online."); return; }
        if (feature.manager().isWorking(target)) feature.manager().cancel(target);
        feature.data().reset(target);
        feature.sendSuccess(player, "Usunięto postęp gracza " + target.getName() + " w pracy Górnik.");
    }

    private Player target(Player sender, String name, String subCommand) {
        Player target = Bukkit.getPlayer(name);
        if (target == null) feature.sendWarning(sender, "Gracz nie jest online.");
        return target;
    }

    private boolean admin(Player player) {
        if (!player.hasPermission("miner.admin")) { feature.sendWarning(player, "Nie masz uprawnień."); return false; }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String current = args[args.length - 1].toLowerCase(Locale.ROOT);
        String sub = JobCommandNames.canonical(args[0]);
        boolean admin = sender.hasPermission("miner.admin");

        if (args.length == 1) {
            List<String> options = new ArrayList<>(JobCommandNames.playerCommands());
            options.addAll(List.of("oddajkilof"));
            if (admin) {
                options.addAll(JobCommandNames.adminCommands());
                options.addAll(List.of("ustawkopalnie", "ustawstrefe", "strefy", "usunstrefe", "odnowstrefe", "odnowwszystko",
                        "edytujstrefe", "ustawhologram", "usunnpc", "npcs", "hologramy", "diag", "generator", "ceny"));
            }
            return filter(options, current);
        }

        if (!admin) return List.of();

        if (args.length == 2) {
            if (List.of("ulepsz", "info", "ulepszenie", "upgrade", "skillinfo", "setskill").contains(args[0].toLowerCase(Locale.ROOT))) {
                return filter(skillIds(), current);
            }
            if (List.of("strefy", "usunstrefe", "odnowstrefe", "edytujstrefe", "ustawhologram",
                    "zones", "removezone", "resetzone", "editzone", "sethologram").contains(args[0].toLowerCase(Locale.ROOT))) {
                return filter(List.copyOf(feature.configManager().zones().keySet()), current);
            }
            if (sub.equals("usunnpc")) return filter(List.copyOf(feature.configManager().npcIds()), current);
            if (PLAYER_COMMANDS.contains(sub)) return filter(playerNames(), current);
            return List.of();
        }

        if (args.length == 3) {
            if (sub.equals("wyczysc")) return filter(JobCommandNames.stats(), current);
            if (sub.equals("ulepszenie")) return filter(skillIds(), current);
            if (sub.equals("poziom")) return filter(JobCommandNames.levels(feature.configManager().maxLevel()), current);
            if (sub.equals("reset") || sub.equals("resetall")) return filter(JobCommandNames.confirmWords(), current);
            if (sub.equals("ustawstrefe")) return List.of("0", "1", "2", "3", "4", "5").stream().filter(o -> o.startsWith(current)).toList();
            if (sub.equals("edytujstrefe")) {
                return List.of("poziom", "mnoznik", "cooldown", "reset", "npc", "bloki").stream()
                        .filter(o -> o.startsWith(current)).toList();
            }
            return List.of();
        }

        if (args.length == 4) {
            if (sub.equals("wyczysc")) return filter(JobCommandNames.confirmWords(), current);
            if (sub.equals("ulepszenie")) {
                int max = feature.config().getInt("skills." + args[2].toLowerCase(Locale.ROOT) + ".max-level", 1);
                return filter(JobCommandNames.levels(max), current);
            }
            if (sub.equals("ustawstrefe")) return List.of("1.0", "1.25", "1.5", "2.0").stream().filter(o -> o.startsWith(current)).toList();
            if (sub.equals("edytujstrefe")) {
                String field = args[2].toLowerCase(Locale.ROOT);
                if (List.of("poziom", "level").contains(field)) {
                    return JobCommandNames.levels(feature.configManager().maxLevel()).stream().filter(o -> o.startsWith(current)).toList();
                }
                if (List.of("cooldown", "reset", "respawn", "cykl").contains(field)) {
                    return List.of("30", "60", "120", "300", "600").stream().filter(o -> o.startsWith(current)).toList();
                }
                if (field.equals("npc")) return filter(List.copyOf(feature.configManager().npcIds()), current);
                if (List.of("mnoznik", "mnożnik", "multiplier").contains(field)) {
                    return List.of("1.0", "1.25", "1.5", "2.0", "2.5", "3.0").stream().filter(o -> o.startsWith(current)).toList();
                }
            }
            return List.of();
        }

        if (args.length == 5 && sub.equals("ustawstrefe")) {
            return List.of("60", "120", "300").stream().filter(o -> o.startsWith(current)).toList();
        }

        return List.of();
    }

    private List<String> skillIds() { return feature.configManager().skillIds(); }

    private static List<String> playerNames() {
        return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
    }

    private static List<String> filter(List<String> options, String prefix) {
        return options.stream().filter(option -> option.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
    }
}
