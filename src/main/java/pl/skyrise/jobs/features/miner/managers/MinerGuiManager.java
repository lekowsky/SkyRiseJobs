package pl.skyrise.jobs.features.miner.managers;

import org.bukkit.entity.Player;
import pl.skyrise.jobs.core.dialog.DialogAction;
import pl.skyrise.jobs.core.dialog.DialogUtil;
import pl.skyrise.jobs.core.dialog.JobDialog;
import pl.skyrise.jobs.core.dialog.SkillDialog;
import pl.skyrise.jobs.core.gui.SkillGui;
import pl.skyrise.jobs.features.miner.MinerFeature;
import pl.skyrise.jobs.features.miner.model.MinerSession;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Menu górnika (dialogi - spójne z resztą prac). */
public final class MinerGuiManager {

    /** Nagłówek menu - kolor pracy z configu. */
    public String title() { return feature.configManager().color() + "§lGórnik"; }

    private final MinerFeature feature;

    public MinerGuiManager(MinerFeature feature) { this.feature = feature; }

    public void openMain(Player player) {
        int level = feature.data().level(player);
        int max = feature.configManager().maxLevel();
        String tool = feature.manager().ownedPickaxe(player);
        MinerSession session = feature.manager().session(player);
        double pending = session == null ? 0.0D : session.pendingEarnings();

        List<String> body = JobDialog.lines(
                JobDialog.stat("Poziom pracy", "§f" + level + " §7/ §f" + max),
                JobDialog.stat("Doświadczenie", JobDialog.xpLine(feature.data().xp(player),
                        feature.configManager().xpForLevel(level), level >= max)),
                JobDialog.stat("Do wypłaty", "§6$" + String.format(Locale.US, "%.2f", pending)),
                JobDialog.stat("Kilof", tool == null ? "§cbrak" : "§f" + feature.configManager().toolName(tool)
                        + " §7(kaucja §e$" + String.format(Locale.US, "%.2f", feature.configManager().toolDeposit(tool)) + "§7)"),
                JobDialog.stat("Łącznie zarobione", "§6$" + String.format(Locale.US, "%.2f", feature.data().totalEarned(player))),
                JobDialog.stat("Punkty umiejętności", "§b" + feature.data().points(player))
        );

        List<DialogAction> actions = new ArrayList<>();
        if (feature.manager().isWorking(player)) {
            actions.add(JobDialog.finish("/gornik koniec"));
        } else {
            actions.add(JobDialog.start("/gornik start"));
        }
        actions.add(new DialogAction("#2e7d32§lWypożycz kilof", "/gornik sklep"));
        actions.add(JobDialog.skills("/gornik ulepszenia"));
        actions.add(JobDialog.help("/gornik pomoc"));

        JobDialog.openMain(feature.plugin(), player, title(), body, actions);
    }

    /** Skrzynkowy wybór kilofa (wypożyczenie za kaucję). */
    public void openTools(Player player) {
        MinerToolGui.open(feature, player);
    }

    /** Skrzynkowy generator rud (konfiguracja klikiem). */
    public void openGenerator(Player player) {
        if (!player.hasPermission("miner.admin")) { feature.sendWarning(player, "Nie masz uprawnień."); return; }
        MinerGeneratorGui.openList(feature, player);
    }

    /** Skrzynkowy cennik surowców (zmiana cen klikiem). */
    public void openPrices(Player player) {
        if (!player.hasPermission("miner.admin")) { feature.sendWarning(player, "Nie masz uprawnień."); return; }
        MinerPriceGui.open(feature, player);
    }

    public void openSkills(Player player) {
        SkillGui.openList(feature.plugin(), player, source());
    }

    public void openSkillInfo(Player player, String skillId) {
        SkillGui.openInfo(feature.plugin(), player, source(), skillId);
    }

    private SkillDialog.Source source() {
        return new SkillDialog.Source() {
            @Override public String command() { return "/gornik"; }
            @Override public List<String> skillIds() { return feature.configManager().skillIds(); }
            @Override public int points(Player player) { return feature.data().points(player); }
            @Override public int jobLevel(Player player) { return feature.data().level(player); }
            @Override public int maxJobLevel() { return feature.configManager().maxLevel(); }
            @Override public boolean hasSkill(String id) { return feature.configManager().hasSkill(id); }
            @Override public String name(String id) { return feature.configManager().skillName(id); }
            @Override public int level(Player player, String id) { return feature.data().skillLevel(player, id); }
            @Override public int maxLevel(String id) { return feature.configManager().skillMaxLevel(id); }
            @Override public int requiredJobLevel(String id) { return feature.configManager().skillRequiredPlayerLevel(id); }
            @Override public int cost(String id, int nextLevel) { return feature.configManager().skillCost(id, nextLevel); }
            @Override public String description(String id) { return feature.configManager().skillDescription(id); }
            @Override public void upgrade(Player player, String id) { feature.manager().upgradeSkill(player, id); }
            @Override public String listTitle() { return title() + " §7- §fUlepszenia"; }
            @Override public void warn(Player player, String message) { feature.sendWarning(player, message); }
        };
    }

    public void openHelp(Player player) {
        DialogUtil.show(feature.plugin(), player, "§7§lGórnik §7- §fJak pracować?",
                String.join("\n", feature.config().getStringList("help")),
                List.of(new DialogAction("§c§lPowrót", "/gornik menu")));
    }
}
