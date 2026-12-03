package pl.skyrise.jobs.features.gardener.managers;

import org.bukkit.entity.Player;
import pl.skyrise.jobs.core.dialog.DialogAction;
import pl.skyrise.jobs.core.dialog.JobDialog;
import pl.skyrise.jobs.core.dialog.SkillDialog;
import pl.skyrise.jobs.core.gui.SkillGui;
import pl.skyrise.jobs.features.gardener.GardenerFeature;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class GardenerGuiManager {
    public static final String NPC_TITLE = "§7Praca: §a§lOgrodnik";
    public static final String GUI_TITLE = "§a§lOgrodnik";
    private final GardenerFeature feature;

    public GardenerGuiManager(GardenerFeature feature) { this.feature = feature; }

    public void openMain(Player player) {
        int level = feature.data().level(player);
        int max = feature.configManager().maxLevel();
        int xp = feature.data().xp(player);
        int next = level >= max ? 0 : feature.configManager().xpForLevel(level);
        List<String> body = JobDialog.lines(
                JobDialog.stat("Poziom pracy", "§f" + level + " §7/ §f" + max),
                JobDialog.stat("Doświadczenie", JobDialog.xpLine(xp, next, level >= max)),
                JobDialog.stat("Łącznie zarobione", "§6$" + String.format(Locale.US,"%.2f", feature.data().totalEarned(player))),
                JobDialog.stat("Punkty umiejętności", "§b" + feature.data().points(player)),
                JobDialog.stat("Wyleczone rośliny", "§a" + feature.data().healed(player))
        );
        List<DialogAction> actions = new ArrayList<>();
        if (feature.manager().isWorking(player)) actions.add(JobDialog.finish("/ogrodnik finish"));
        else actions.add(JobDialog.start("/ogrodnik start"));
        actions.add(JobDialog.skills("/ogrodnik upgrades"));
        actions.add(JobDialog.help("/ogrodnik helpdialog"));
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
            @Override public String command() { return "/ogrodnik"; }
            @Override public List<String> skillIds() { return skillIdsFromConfig(); }
            @Override public int points(Player player) { return feature.data().points(player); }
            @Override public int jobLevel(Player player) { return feature.data().level(player); }
            @Override public int maxJobLevel() { return feature.configManager().maxLevel(); }
            @Override public boolean hasSkill(String id) { return feature.config().contains("skills." + id.toLowerCase()); }
            @Override public String name(String id) { return feature.config().getString("skills." + id.toLowerCase() + ".name", id); }
            @Override public int level(Player player, String id) { return feature.data().skillLevel(player, id); }
            @Override public int maxLevel(String id) { return feature.config().getInt("skills." + id.toLowerCase() + ".max-level", 1); }
            @Override public int requiredJobLevel(String id) { return feature.config().getInt("skills." + id.toLowerCase() + ".required-player-level", 0); }
            @Override public int cost(String id, int nextLevel) { return feature.config().getInt("skills." + id.toLowerCase() + ".cost-per-level." + nextLevel, 1); }
            @Override public String description(String id) {
                String fromConfig = feature.config().getString("skills." + id.toLowerCase() + ".description", "");
                return fromConfig.isBlank() ? "§fZwiększa wypłatę za każdą wyleczoną roślinę." : fromConfig;
            }
            @Override public void upgrade(Player player, String id) { feature.manager().upgradeSkill(player, id); }
            @Override public String iconMaterial(String skillId) { return feature.config().getString("skills." + skillId.toLowerCase() + ".icon.material", ""); }
            @Override public int iconModelData(String skillId) { return feature.config().getInt("skills." + skillId.toLowerCase() + ".icon.custom-model-data", 0); }
            @Override public String listTitle() { return GUI_TITLE + " §7- §fUlepszenia"; }
            @Override public void warn(Player player, String message) { feature.sendWarning(player, message); }
        };
    }

    private List<String> skillIdsFromConfig() {
        var section = feature.config().getConfigurationSection("skills");
        return section == null ? List.of("higher_rates") : new ArrayList<>(section.getKeys(false));
    }
}
