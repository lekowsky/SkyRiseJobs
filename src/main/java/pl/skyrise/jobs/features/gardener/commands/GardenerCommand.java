package pl.skyrise.jobs.features.gardener.commands;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import pl.skyrise.jobs.core.jobs.JobCommandNames;
import pl.skyrise.jobs.features.gardener.GardenerFeature;
import pl.skyrise.jobs.core.util.ItemBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class GardenerCommand implements CommandExecutor, TabCompleter {

    /** Podkomendy administratora, które w drugim argumencie biorą nick gracza. */
    private static final List<String> PLAYER_COMMANDS = List.of("wyczysc", "reset", "resetall",
            "poziom", "punkty", "dodajpunkty", "ulepszenie", "setlevel", "setpoints", "addpoints", "setskill");

    private final GardenerFeature feature;
    public GardenerCommand(GardenerFeature feature){this.feature=feature;}
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args){
        if (!(sender instanceof Player player)) { sender.sendMessage("§cTylko gracz może użyć tej komendy."); return true; }
        return execute(player, label, args);
    }

    /**
     * Wykonanie akcji pracy - wspólne dla komendy w czacie i przycisków w dialogach
     * (dialogi wołają to bezpośrednio: bez komendy i bez sprawdzania uprawnień).
     */
    public boolean execute(Player player, String label, String[] args){
        if(args.length==0){ feature.gui().openMain(player); return true; }

        switch(JobCommandNames.canonical(args[0])){
            case "menu" -> feature.gui().openMain(player);
            case "pomoc" -> helpDialog(player);
            case "komendy" -> usage(player,label);
            case "start" -> feature.manager().startJob(player);
            case "koniec" -> feature.manager().endJob(player);
            case "anuluj" -> feature.manager().cancel(player);
            case "ulepszenia" -> feature.gui().openSkills(player);
            case "ulepsz" -> { if(args.length > 1) feature.manager().upgradeSkill(player, args[1]); else usage(player,label); }
            case "info" -> { if(args.length > 1) feature.gui().openSkillInfo(player, args[1]); else usage(player,label); }
            case "ustawnpc" -> setBoss(player);
            case "rozdzka" -> wand(player);
            case "ustawregion" -> setRegion(player);
            case "poziom" -> setLevel(player,args);
            case "punkty" -> setPoints(player,args);
            case "dodajpunkty" -> addPoints(player,args);
            case "ulepszenie" -> setSkill(player,args);
            case "wyczysc" -> clearStat(player,args);
            case "reset" -> reset(player,args);
            case "resetall" -> reset(player,args);
            default -> usage(player,label);
        }
        return true;
    }

    private boolean admin(CommandSender s){ if(!s.hasPermission("gardener.admin")){feature.sendWarning(s,"Nie masz uprawnień."); return false;} return true; }

    private void usage(CommandSender s,String l){
        raw(s,"#fcba03&lOgrodnik &8» &7Komendy pracy");
        raw(s,"#03dffc/"+l+" &8- &fotwiera menu pracy");
        raw(s,"#03dffc/"+l+" menu &8- &fotwiera menu pracy");
        raw(s,"#03dffc/"+l+" pomoc &8- &fjak pracować");
        raw(s,"#03dffc/"+l+" start &8- &frozpoczyna pracę w szklarni");
        raw(s,"#03dffc/"+l+" koniec &8- &fkończy pracę i wypłaca zarobek");
        raw(s,"#03dffc/"+l+" anuluj &8- &fprzerywa pracę bez wypłaty");
        raw(s,"#03dffc/"+l+" ulepszenia &8- &fulepszenia za punkty umiejętności");
        raw(s,"#03dffc/"+l+" ulepsz <id> &8- &fkupuje poziom ulepszenia");
        raw(s,"#03dffc/"+l+" info <id> &8- &fopis ulepszenia");
        raw(s,"#03dffc/zakonczprace &8- &fprzerywa aktualną pracę bez wypłaty");
        if(s.hasPermission("gardener.admin")){
            raw(s,"&eKomendy administratora:");
            raw(s,"#03dffc/"+l+" ustawnpc &8- &fustawia NPC pracy");
            raw(s,"#03dffc/"+l+" rozdzka &8- &fróżdżka do zaznaczania szklarni");
            raw(s,"#03dffc/"+l+" ustawregion &8- &fzapisuje region szklarni");
            raw(s,"#03dffc/"+l+" poziom <gracz> <poziom> &8- &fustawia poziom pracy");
            raw(s,"#03dffc/"+l+" punkty <gracz> <ile> &8- &fustawia punkty umiejętności");
            raw(s,"#03dffc/"+l+" dodajpunkty <gracz> <ile> &8- &fdodaje punkty umiejętności");
            raw(s,"#03dffc/"+l+" ulepszenie <gracz> <id> <poziom> &8- &fustawia poziom ulepszenia");
            raw(s,"#03dffc/"+l+" wyczysc <gracz> <statystyka> potwierdz &8- &fusuwa jedną statystykę");
            raw(s,"&7Statystyki: &f"+String.join(", ", JobCommandNames.stats()));
            raw(s,"#03dffc/"+l+" reset <gracz> potwierdz &8- &fusuwa postęp gracza w tej pracy");
        }
    }

    private void raw(CommandSender sender, String message) { sender.sendMessage(pl.skyrise.jobs.core.util.ColorUtil.color(message)); }

    /** Dialog „Jak pracować?” - treść z listy help w configu pracy. */
    private void helpDialog(Player player) {
        pl.skyrise.jobs.core.dialog.DialogUtil.show(feature.plugin(), player, "§a§lOgrodnik §7- §fJak pracować?",
                String.join("\n", feature.config().getStringList("help")),
                java.util.List.of(new pl.skyrise.jobs.core.dialog.DialogAction("§c§lPowrót", "/ogrodnik menu")));
    }

    private void setBoss(CommandSender s){ if(!admin(s))return; if(!(s instanceof Player p)){feature.sendWarning(s,"Tylko gracz.");return;} feature.configManager().setNpcLocation(p.getLocation()); if(feature.npcManager()!=null)feature.npcManager().createNpc(); feature.sendSuccess(p,"Ustawiono szefa pracy Ogrodnik."); }

    private void wand(CommandSender s){ if(!admin(s))return; if(!(s instanceof Player p)){feature.sendWarning(s,"Tylko gracz.");return;} p.getInventory().addItem(new ItemBuilder(Material.STICK).name("&aRóżdżka ogrodnika").modelData(9301).lore("&7LPM - punkt 1", "&7PPM - punkt 2", "&7Potem /ogrodnik ustawregion").glow().build()); feature.sendSuccess(p,"Otrzymałeś różdżkę regionu."); }

    private void setRegion(CommandSender s){ if(!admin(s))return; if(!(s instanceof Player p)){feature.sendWarning(s,"Tylko gracz.");return;} var l=pl.skyrise.jobs.features.gardener.listeners.GardenerListener.selection(p.getUniqueId()); if(l[0]==null||l[1]==null){feature.sendWarning(p,"Najpierw zaznacz dwa punkty różdżką.");return;} feature.configManager().setPos1(l[0]); feature.configManager().setPos2(l[1]); feature.sendSuccess(p,"Zapisano region szklarni."); }

    private Player target(CommandSender s,String[] a){ if(a.length<2){feature.sendWarning(s,"Podaj gracza.");return null;} Player p=Bukkit.getPlayer(a[1]); if(p==null)feature.sendWarning(s,"Gracz nie jest online."); return p; }

    private Integer num(CommandSender s,String raw){ try{return Integer.parseInt(raw);}catch(Exception e){feature.sendWarning(s,"Podaj poprawną liczbę.");return null;} }

    private void setPoints(CommandSender s,String[] a){ if(!admin(s))return; Player p=target(s,a); if(p==null||a.length<3)return; Integer n=num(s,a[2]); if(n==null)return; feature.data().setPoints(p,n); feature.sendSuccess(s,"Ustawiono punkty graczowi " + p.getName()+"."); }

    private void addPoints(CommandSender s,String[] a){ if(!admin(s))return; Player p=target(s,a); if(p==null||a.length<3)return; Integer n=num(s,a[2]); if(n==null)return; feature.data().addPoints(p,n); feature.sendSuccess(s,"Dodano punkty graczowi " + p.getName()+"."); }

    private void setSkill(CommandSender s,String[] a){ if(!admin(s))return; Player p=target(s,a); if(p==null||a.length<4)return; Integer n=num(s,a[3]); if(n==null)return; int max=feature.config().getInt("skills."+a[2].toLowerCase()+".max-level",1); feature.data().setSkillLevel(p,a[2].toLowerCase(),Math.max(0,Math.min(max,n))); feature.sendSuccess(s,"Ustawiono ulepszenie " + a[2].toLowerCase() + " graczowi " + p.getName()+"."); }

    private void setLevel(CommandSender s,String[] a){ if(!admin(s))return; Player p=target(s,a); if(p==null||a.length<3)return; Integer n=num(s,a[2]); if(n==null)return; feature.data().setLevel(p,n); feature.sendSuccess(s,"Ustawiono poziom pracy graczowi " + p.getName()+"."); }

    /**
     * Usunięcie jednej statystyki gracza w tej pracy („wszystko” = cały postęp).
     * Wymaga potwierdzenia i podania statystyki.
     */
    private void clearStat(CommandSender s,String[] a){
        if(!admin(s))return;
        if(a.length<3){
            feature.sendWarning(s,"Użycie: /ogrodnik wyczysc <gracz> <statystyka> potwierdz");
            feature.sendWarning(s,"Statystyki: "+String.join(", ", JobCommandNames.stats()));
            return;
        }

        String stat=JobCommandNames.canonicalStat(a[2]);
        if(stat.isEmpty()){ feature.sendWarning(s,"Nieznana statystyka: "+a[2]+". Dostępne: "+String.join(", ", JobCommandNames.stats())); return; }
        if(a.length<4 || !JobCommandNames.isConfirm(a[3])){
            feature.sendWarning(s,"UWAGA! To usunie „"+stat+"” gracza "+a[1]+" w pracy Ogrodnik.");
            feature.sendWarning(s,"Aby potwierdzić: /ogrodnik wyczysc "+a[1]+" "+stat+" potwierdz");
            return;
        }

        Player p=target(s,a); if(p==null)return;
        if(JobCommandNames.statKey(stat).equals("all")) feature.manager().cancel(p);
        feature.data().clear(p, JobCommandNames.statKey(stat));
        feature.sendSuccess(s,"Wyczyszczono „"+stat+"” gracza "+p.getName()+" w pracy Ogrodnik.");
    }

    /**
     * Usunięcie postępu gracza w tej pracy. Wymaga potwierdzenia („potwierdz”),
     * a wcześniej kończy aktywną pracę, żeby nie zostawić wiszącej sesji.
     */
    private void reset(CommandSender s,String[] a){
        if(!admin(s))return;
        if(a.length<2){ feature.sendWarning(s,"Użycie: /ogrodnik reset <gracz> potwierdz"); return; }
        if(a.length<3 || !JobCommandNames.isConfirm(a[2])){
            feature.sendWarning(s,"UWAGA! To usunie cały postęp gracza " + a[1] + " w pracy Ogrodnik (poziom, XP, punkty, ulepszenia).");
            feature.sendWarning(s,"Aby potwierdzić: /ogrodnik reset " + a[1] + " potwierdz");
            return;
        }
        Player p=target(s,a); if(p==null)return;
        feature.manager().cancel(p);
        feature.data().reset(p);
        feature.sendSuccess(s,"Usunięto postęp gracza " + p.getName()+" w pracy Ogrodnik.");
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String a, String[] args){
        String current = args[args.length-1].toLowerCase(Locale.ROOT);
        String sub = JobCommandNames.canonical(args[0]);
        boolean admin = s.hasPermission("gardener.admin");

        if(args.length==1){
            List<String> o=new ArrayList<>(JobCommandNames.playerCommands());
            o.remove("sklep"); // ogrodnik nie ma sklepu z narzędziami
            if(admin) o.addAll(JobCommandNames.adminCommands());
            return filter(o,current);
        }

        if(!admin) return List.of();

        if(args.length==2){
            if(List.of("ulepsz","info","ulepszenie","upgrade","skillinfo","setskill").contains(args[0].toLowerCase(Locale.ROOT))) return filter(skillIds(),current);
            if(PLAYER_COMMANDS.contains(sub)) return filter(playerNames(),current);
            return List.of();
        }

        if(args.length==3){
            if(sub.equals("wyczysc")) return filter(JobCommandNames.stats(),current);
            if(sub.equals("ulepszenie")) return filter(skillIds(),current);
            if(sub.equals("poziom")) return filter(JobCommandNames.levels(feature.configManager().maxLevel()),current);
            if(sub.equals("reset")||sub.equals("resetall")) return filter(JobCommandNames.confirmWords(),current);
            return List.of();
        }

        if(args.length==4){
            if(sub.equals("wyczysc")) return filter(JobCommandNames.confirmWords(),current);
            if(sub.equals("ulepszenie")){
                int max=feature.config().getInt("skills."+args[2].toLowerCase(Locale.ROOT)+".max-level",1);
                return filter(JobCommandNames.levels(max),current);
            }
            return List.of();
        }

        return List.of();
    }

    private List<String> skillIds(){
        var section = feature.config().getConfigurationSection("skills");
        return section == null ? List.of() : List.copyOf(section.getKeys(false));
    }

    private static List<String> playerNames(){
        return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
    }

    private static List<String> filter(List<String> options,String prefix){
        return options.stream().filter(option->option.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
    }
}
