package pl.skyrise.jobs.features.lumberjack.managers;

import org.bukkit.entity.Player;
import pl.skyrise.jobs.core.dialog.DialogAction;
import pl.skyrise.jobs.core.dialog.DialogUtil;
import pl.skyrise.jobs.core.dialog.JobDialog;
import pl.skyrise.jobs.core.dialog.SkillDialog;
import pl.skyrise.jobs.core.gui.SkillGui;
import pl.skyrise.jobs.features.lumberjack.LumberjackFeature;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Menu drwala (dialogi - spójne z resztą prac). */
public final class LumberjackGuiManager {

    public static final String GUI_TITLE = "#6b8e23§lDrwal";

    private final LumberjackFeature feature;

    public LumberjackGuiManager(LumberjackFeature feature) { this.feature = feature; }

    public void openMain(Player player) {
        int level = feature.data().level(player);
        int max = feature.configManager().maxLevel();
        double pending = 0.0D;
        var session = feature.manager().session(player);
        if (session != null) pending = session.pendingEarnings();

        List<String> body = JobDialog.lines(
                JobDialog.stat("Poziom pracy", "§f" + level + " §7/ §f" + max),
                JobDialog.stat("Doświadczenie", JobDialog.xpLine(feature.data().xp(player),
                        feature.configManager().xpForLevel(level), level >= max)),
                JobDialog.stat("Do wypłaty", "§a$" + String.format(Locale.US, "%.2f", pending)),
                JobDialog.stat("Łącznie zarobione", "§6$" + String.format(Locale.US, "%.2f", feature.data().totalEarned(player))),
                JobDialog.stat("Punkty umiejętności", "§b" + feature.data().points(player))
        );

        List<DialogAction> actions = new ArrayList<>();
        if (feature.manager().isWorking(player)) {
            actions.add(JobDialog.finish("/drwal koniec"));
        } else {
            actions.add(JobDialog.start("/drwal start"));
        }
        actions.add(new DialogAction("#2e7d32§lKup siekierę", "/drwal sklep"));
        actions.add(JobDialog.skills("/drwal ulepszenia"));
        actions.add(JobDialog.help("/drwal pomoc"));

        JobDialog.openMain(feature.plugin(), player, GUI_TITLE, body, actions);
    }

    public void openSkills(Player player) {
        SkillGui.openList(feature.plugin(), player, source());
    }

    public void openSkillInfo(Player player, String skillId) {
        SkillGui.openInfo(feature.plugin(), player, source(), skillId);
    }

    private SkillDialog.Source source() {
        return new SkillDialog.Source() {
            @Override public String command() { return "/drwal"; }
            @Override public java.util.List<String> skillIds() {
                var section = feature.config().getConfigurationSection("skills");
                return section == null ? java.util.List.of() : new java.util.ArrayList<>(section.getKeys(false));
            }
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
            @Override public String listTitle() { return GUI_TITLE + " §7- §fUlepszenia"; }
            @Override public void warn(Player player, String message) { feature.sendWarning(player, message); }
        };
    }

    public void openHelp(Player player) {
        DialogUtil.show(feature.plugin(), player, "§a§lDrwal §7- §fJak pracować?",
                String.join("\n", feature.config().getStringList("help")),
                List.of(new DialogAction("§c§lPowrót", "/drwal menu")));
    }
}
