package pl.skyrise.jobs.features.windowcleaning.commands;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import pl.skyrise.jobs.core.jobs.JobCommandNames;
import pl.skyrise.jobs.features.windowcleaning.WindowCleaningFeature;
import pl.skyrise.jobs.features.windowcleaning.utils.ItemBuilder;

public class WindowCleaningCommand implements CommandExecutor {

    private final WindowCleaningFeature plugin;

    public WindowCleaningCommand(WindowCleaningFeature plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args){
        if (!(sender instanceof Player player)) { sender.sendMessage("§cTylko gracz może użyć tej komendy!"); return true; }
        return execute(player, label, args);
    }

    /**
     * Wykonanie akcji pracy - wspólne dla komendy w czacie i przycisków w dialogach
     * (dialogi wołają to bezpośrednio: bez komendy i bez sprawdzania uprawnień).
     */
    public boolean execute(Player player, String label, String[] args){
        String sub = args.length == 0 ? "menu" : JobCommandNames.canonical(args[0]);

        // ---------- GRACZ ----------
        switch (sub) {
            case "menu" -> { plugin.getGUIManager().openMainJobGUI(player); return true; }
            case "pomoc" -> { pl.skyrise.jobs.core.dialog.DialogUtil.show(plugin.getPlugin(), player, "§9§lMycie Okien §7- §fJak pracować?", String.join("\n", plugin.getConfig().getStringList("help")), java.util.List.of(new pl.skyrise.jobs.core.dialog.DialogAction("§c§lPowrót", "/mycie menu"))); return true; }
            case "komendy" -> { sendHelp(player); return true; }
            case "start" -> { plugin.getJobManager().startJob(player); return true; }
            case "koniec" -> { if (plugin.getJobManager().hasActiveSession(player) && plugin.getJobManager().getSession(player).isJobCompleted()) plugin.getJobManager().completeJob(player); else plugin.sendMessage(player, "§cNie umyłeś jeszcze wszystkich okien!"); return true; }
            // forceEndJob wysyła jedną wiadomość (messages.cancelled) - tu nie dodajemy drugiej.
            case "anuluj" -> { plugin.getJobManager().forceEndJob(player); return true; }
            case "ulepszenia" -> { plugin.getGUIManager().openSkillTreeGUI(player); return true; }
            case "info" -> { if (args.length > 1) plugin.getGUIManager().openSkillInfo(player, args[1]); return true; }
            case "ulepsz" -> { if (args.length > 1) plugin.getSkillManager().upgradeSkill(player, args[1]); else sendHelp(player); return true; }
        }

        if (!player.hasPermission("windowcleaning.admin")) { sendHelp(player); return true; }

        // ---------- ADMINISTRACJA ----------
        switch (sub) {
            case "przeladuj" -> { plugin.reloadConfig(); plugin.getConfigManager().reload(); plugin.sendMessage(player, "§aKonfiguracja przeładowana!"); }
            case "ustawnpc" -> setLocation(player, "boss");
            case "ustawwindagora" -> setLocation(player, "elevatorup");
            case "ustawwindadol" -> setLocation(player, "elevatordown");
            case "ustawplatforme" -> setLocation(player, "platform");
            case "ustawpowrot" -> setLocation(player, "platform2");
            case "rozdzka" -> giveWand(player);
            case "ustawregion" -> setRegion(player);
            case "poziom" -> setLevel(player, args);
            case "xp" -> setXp(player, args);
            case "punkty" -> setSkillPoints(player, args);
            case "dodajpunkty" -> addSkillPoints(player, args);
            case "ulepszenie" -> setSkill(player, args);
            case "zakoncz" -> forceEnd(player, args);
            case "wyczysc" -> clearStat(player, args);
            case "reset" -> resetPlayer(player, args);
            case "resetall" -> resetPlayer(player, args);
            default -> sendHelp(player);
        }
        return true;
    }

    private void sendHelp(CommandSender sender) {
        raw(sender, "#fcba03&lMycie Okien &8» &7Komendy pracy");
        raw(sender, "#03dffc/mycie &8- &fotwiera menu pracy");
        raw(sender, "#03dffc/mycie menu &8- &fotwiera menu pracy");
        raw(sender, "#03dffc/mycie pomoc &8- &fjak pracować");
        raw(sender, "#03dffc/mycie start &8- &frozpoczyna pracę");
        raw(sender, "#03dffc/mycie koniec &8- &fkończy pracę i wypłaca zarobek (po umyciu okien)");
        raw(sender, "#03dffc/mycie anuluj &8- &fprzerywa pracę bez wypłaty");
        raw(sender, "#03dffc/mycie ulepszenia &8- &fulepszenia za punkty umiejętności");
        raw(sender, "#03dffc/mycie ulepsz <id> &8- &fkupuje poziom ulepszenia");
        raw(sender, "#03dffc/mycie info <id> &8- &fopis ulepszenia");
        raw(sender, "#03dffc/zakonczprace &8- &fprzerywa aktualną pracę bez wypłaty");
        if (sender.hasPermission("windowcleaning.admin")) {
            raw(sender, "&eKomendy administratora:");
            raw(sender, "#03dffc/mycie przeladuj &8- &fprzeładowuje konfigurację pracy");
            raw(sender, "#03dffc/mycie ustawnpc &8- &fustawia NPC szefa");
            raw(sender, "#03dffc/mycie ustawwindagora &8- &fustawia operatora windy na górze");
            raw(sender, "#03dffc/mycie ustawwindadol &8- &fustawia operatora windy na dole");
            raw(sender, "#03dffc/mycie ustawplatforme &8- &fustawia platformę startową");
            raw(sender, "#03dffc/mycie ustawpowrot &8- &fustawia miejsce powrotu");
            raw(sender, "#03dffc/mycie rozdzka &8- &fróżdżka do zaznaczania regionu");
            raw(sender, "#03dffc/mycie ustawregion &8- &fzapisuje region okien");
            raw(sender, "#03dffc/mycie poziom <gracz> <poziom> &8- &fustawia poziom pracy");
            raw(sender, "#03dffc/mycie xp <gracz> <xp> &8- &fustawia doświadczenie");
            raw(sender, "#03dffc/mycie punkty <gracz> <ile> &8- &fustawia punkty umiejętności");
            raw(sender, "#03dffc/mycie dodajpunkty <gracz> <ile> &8- &fdodaje punkty umiejętności");
            raw(sender, "#03dffc/mycie ulepszenie <gracz> <id> <poziom> &8- &fustawia poziom ulepszenia");
            raw(sender, "#03dffc/mycie zakoncz <gracz> &8- &fwymusza zakończenie pracy gracza");
            raw(sender, "#03dffc/mycie wyczysc <gracz> <statystyka> potwierdz &8- &fusuwa jedną statystykę");
            raw(sender, "&7Statystyki: &f" + String.join(", ", JobCommandNames.stats()));
            raw(sender, "#03dffc/mycie reset <gracz> potwierdz &8- &fusuwa postęp gracza w tej pracy");
        }
    }

    private void raw(CommandSender sender, String message) {
        sender.sendMessage(pl.skyrise.jobs.core.util.ColorUtil.color(message));
    }

    private void setLocation(CommandSender sender, String type) {
        if (!(sender instanceof Player player)) { plugin.sendMessage(sender, "§cTylko gracz!"); return; }
        Location loc = player.getLocation();
        switch (type) {
            case "boss" -> plugin.getConfigManager().setBossLocation(loc);
            case "elevatorup" -> plugin.getConfigManager().setElevatorUpLocation(loc);
            case "elevatordown" -> plugin.getConfigManager().setElevatorDownLocation(loc);
            case "platform" -> plugin.getConfigManager().setPlatformLocation(loc);
            case "platform2" -> plugin.getConfigManager().setPlatform2Location(loc);
        }
        plugin.getNPCManager().createNPCs();
        plugin.sendMessage(sender, "§aUstawiono lokalizację " + type + "!");
    }

    private void giveWand(CommandSender sender) {
        if (!(sender instanceof Player player)) { plugin.sendMessage(sender, "§cTylko gracz!"); return; }
        ItemStack wand = new ItemBuilder(Material.STICK)
                .setName("§6Różdżka regionu")
                .setCustomModelData(9999)
                .addLore("§7Kliknij §eLPM §7aby ustawić punkt 1", "§7Kliknij §ePPM §7aby ustawić punkt 2")
                .build();
        player.getInventory().addItem(wand);
        plugin.sendMessage(player, "§aOtrzymałeś różdżkę.");
    }

    private void setRegion(CommandSender sender) {
        if (!(sender instanceof Player)) { plugin.sendMessage(sender, "§cTylko gracz!"); return; }
        if (plugin.getConfigManager().getRegionPos1() == null || plugin.getConfigManager().getRegionPos2() == null) {
            plugin.sendMessage(sender, "§cNajpierw zaznacz oba punkty różdżką!"); return;
        }
        plugin.sendMessage(sender, "§aRegion zapisany!");
    }

    /**
     * Usunięcie jednej statystyki gracza w tej pracy („wszystko” = cały postęp).
     * Wymaga potwierdzenia i podania statystyki.
     */
    private void clearStat(CommandSender sender, String[] args) {
        if (args.length < 3) {
            plugin.sendMessage(sender, "§cUżycie: /mycie wyczysc <gracz> <statystyka> potwierdz");
            plugin.sendMessage(sender, "§cStatystyki: §e" + String.join(", ", JobCommandNames.stats()));
            return;
        }

        String stat = JobCommandNames.canonicalStat(args[2]);
        if (stat.isEmpty()) {
            plugin.sendMessage(sender, "§cNieznana statystyka: §e" + args[2] + "§c. Dostępne: §e" + String.join(", ", JobCommandNames.stats()));
            return;
        }
        if (args.length < 4 || !JobCommandNames.isConfirm(args[3])) {
            plugin.sendMessage(sender, "§c§lUWAGA! §cTo usunie „§e" + stat + "§c” gracza §e" + args[1] + " §cw pracy Mycie Okien.");
            plugin.sendMessage(sender, "§cAby potwierdzić: §e/mycie wyczysc " + args[1] + " " + stat + " potwierdz");
            return;
        }

        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { plugin.sendMessage(sender, "§cGracz nie online!"); return; }
        if (JobCommandNames.statKey(stat).equals("all")) plugin.getJobManager().forceEndJob(target);
        plugin.getDataManager().clear(target, JobCommandNames.statKey(stat));
        plugin.sendMessage(sender, "§aWyczyszczono „§e" + stat + "§a” gracza " + target.getName() + " w pracy Mycie Okien.");
    }

    /**
     * Usunięcie postępu gracza w tej pracy. Wymaga potwierdzenia („potwierdz”),
     * a wcześniej kończy aktywną pracę, żeby nie zostawić wiszącej sesji.
     */
    private void resetPlayer(CommandSender sender, String[] args) {
        if (args.length < 2) { plugin.sendMessage(sender, "§cUżycie: /mycie reset <gracz> potwierdz"); return; }
        if (args.length < 3 || !JobCommandNames.isConfirm(args[2])) {
            plugin.sendMessage(sender, "§c§lUWAGA! §cTo usunie cały postęp gracza " + args[1] + " w pracy Mycie Okien (poziom, XP, punkty, ulepszenia).");
            plugin.sendMessage(sender, "§cAby potwierdzić: §e/mycie reset " + args[1] + " potwierdz");
            return;
        }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { plugin.sendMessage(sender, "§cGracz nie online!"); return; }
        plugin.getJobManager().forceEndJob(target);
        plugin.getDataManager().resetPlayer(target);
        plugin.sendMessage(sender, "§aUsunięto postęp gracza " + target.getName() + " w pracy Mycie Okien.");
    }

    private void forceEnd(CommandSender sender, String[] args) {
        if (args.length < 2) { plugin.sendMessage(sender, "§cUżycie: /mycie zakoncz <gracz>"); return; }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { plugin.sendMessage(sender, "§cGracz nie online!"); return; }
        plugin.getJobManager().forceEndJob(target);
        plugin.sendMessage(sender, "§aZakończono pracę gracza " + target.getName());
    }

    private void setLevel(CommandSender sender, String[] args) {
        if (args.length < 3) { plugin.sendMessage(sender, "§cUżycie: /mycie poziom <gracz> <poziom>"); return; }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { plugin.sendMessage(sender, "§cGracz nie online!"); return; }
        int level = Integer.parseInt(args[2]);
        plugin.getDataManager().setPlayerLevel(target, level);
        plugin.sendMessage(sender, "§aUstawiono poziom " + level + " graczowi " + target.getName());
    }

    private void setXp(CommandSender sender, String[] args) {
        if (args.length < 3) { plugin.sendMessage(sender, "§cUżycie: /mycie xp <gracz> <xp>"); return; }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { plugin.sendMessage(sender, "§cGracz nie online!"); return; }
        int xp = Integer.parseInt(args[2]);
        plugin.getDataManager().setPlayerXP(target, xp);
        plugin.sendMessage(sender, "§aUstawiono " + xp + " XP graczowi " + target.getName());
    }

    private void setSkillPoints(CommandSender sender, String[] args) {
        if (args.length < 3) { plugin.sendMessage(sender, "§cUżycie: /mycie punkty <gracz> <ile>"); return; }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { plugin.sendMessage(sender, "§cGracz nie online!"); return; }
        int points = Integer.parseInt(args[2]);
        plugin.getDataManager().setSkillPoints(target, points);
        plugin.sendMessage(sender, "§aUstawiono " + points + " punktów umiejętności graczowi " + target.getName());
    }

    private void addSkillPoints(CommandSender sender, String[] args) {
        if (args.length < 3) { plugin.sendMessage(sender, "§cUżycie: /mycie dodajpunkty <gracz> <ile>"); return; }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { plugin.sendMessage(sender, "§cGracz nie online!"); return; }
        int toAdd = Integer.parseInt(args[2]);
        int current = plugin.getDataManager().getSkillPoints(target);
        plugin.getDataManager().setSkillPoints(target, current + toAdd);
        plugin.sendMessage(sender, "§aDodano " + toAdd + " punktów umiejętności graczowi " + target.getName());
    }

    private void setSkill(CommandSender sender, String[] args) {
        if (args.length < 4) {
            plugin.sendMessage(sender, "§cUżycie: /mycie ulepszenie <gracz> <id> <poziom>");
            plugin.sendMessage(sender, "§cDostępne umiejętności: szybsze_szorowanie, wytrzymalosc, wieksza_strefa, czysta_robota, darmowe_namaczanie, bonus_za_komplet");
            return;
        }
        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) { plugin.sendMessage(sender, "§cGracz nie online!"); return; }
        String skillId = args[2].toLowerCase();
        int skillLevel = Integer.parseInt(args[3]);
        plugin.getDataManager().setSkillLevel(target, skillId, skillLevel);
        plugin.sendMessage(sender, "§aUstawiono umiejętność " + skillId + " na poziom " + skillLevel + " graczowi " + target.getName());
    }
}