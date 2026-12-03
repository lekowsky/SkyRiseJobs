package pl.skyrise.jobs.features.archeology.managers;

import org.bukkit.entity.Player;
import pl.skyrise.jobs.core.dialog.DialogAction;
import pl.skyrise.jobs.core.dialog.DialogUtil;
import pl.skyrise.jobs.core.dialog.JobDialog;
import pl.skyrise.jobs.core.dialog.SkillDialog;
import pl.skyrise.jobs.core.gui.SkillGui;
import pl.skyrise.jobs.features.archeology.ArcheologyFeature;
import pl.skyrise.jobs.features.archeology.model.ArcheologySession;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ArcheologyGuiManager {

    public static final String GUI_TITLE = "#e8e005§lArcheolog";

    private final ArcheologyFeature feature;

    public ArcheologyGuiManager(ArcheologyFeature feature) { this.feature = feature; }

    public void openMain(Player player) {
        ArcheologySession session = feature.manager().session(player);
        int finds = session == null ? 0 : session.findCount();
        double value = session == null ? 0.0D : session.totalValue();

        int level = feature.data().level(player);
        int max = feature.configManager().maxLevel();

        List<String> body = JobDialog.lines(
                JobDialog.stat("Poziom pracy", "§f" + level + " §7/ §f" + max),
                JobDialog.stat("Doświadczenie", JobDialog.xpLine(feature.data().xp(player),
                        feature.configManager().xpForLevel(level), level >= max)),
                JobDialog.stat("Łącznie zarobione", "§6$" + String.format(Locale.US, "%.2f", feature.data().totalEarned(player))),
                JobDialog.stat("Punkty umiejętności", "§b" + feature.data().points(player)),
                JobDialog.stat("Znaleziska", "§e" + finds + " §7(§a$" + String.format(Locale.US, "%.2f", value) + "§7)")
        );

        List<DialogAction> actions = new ArrayList<>();
        if (feature.manager().isWorking(player)) {
            actions.add(JobDialog.finishCustom("Oddaj znaleziska szefowi", "/archeolog finish"));
        } else {
            actions.add(JobDialog.start("/archeolog start"));
        }
        actions.add(JobDialog.skills("/archeolog upgrades"));
        // Nowy pędzel można kupić tylko u szefa - przycisk pokazujemy, gdy gracz przy nim stoi.
        if (feature.manager().nearBoss(player)) {
            actions.add(new DialogAction("§a§lKup nowy pędzel (§e" + priceText() + "§a§l)", "/archeolog buybrush"));
        }
        actions.add(JobDialog.help("/archeolog helpdialog"));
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
            @Override public String command() { return "/archeolog"; }
            @Override public List<String> skillIds() {
                var section = feature.config().getConfigurationSection("skills");
                return section == null ? List.of() : new ArrayList<>(section.getKeys(false));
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
            @Override public String iconMaterial(String skillId) { return feature.config().getString("skills." + skillId.toLowerCase() + ".icon.material", ""); }
            @Override public int iconModelData(String skillId) { return feature.config().getInt("skills." + skillId.toLowerCase() + ".icon.custom-model-data", 0); }
            @Override public String listTitle() { return GUI_TITLE + " §7- §fUlepszenia"; }
            @Override public void warn(Player player, String message) { feature.sendWarning(player, message); }
        };
    }

    private String priceText() {
        double price = feature.configManager().brushPrice();
        return price == Math.rint(price) ? String.format("%.0f", price) : String.format("%.2f", price);
    }

    public void openHelp(Player player) {
        DialogUtil.show(feature.plugin(), player, "#e8e005§lArcheolog §7- §fJak pracować?",
                String.join("\n", feature.config().getStringList("help")),
                List.of(new DialogAction("§c§lPowrót", "/archeolog menu")));
    }
}
