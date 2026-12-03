package pl.skyrise.jobs.features.windowcleaning.managers;

import org.bukkit.entity.Player;
import pl.skyrise.jobs.core.dialog.DialogAction;
import pl.skyrise.jobs.core.dialog.JobDialog;
import pl.skyrise.jobs.core.dialog.SkillDialog;
import pl.skyrise.jobs.core.gui.SkillGui;
import pl.skyrise.jobs.features.windowcleaning.WindowCleaningFeature;
import pl.skyrise.jobs.features.windowcleaning.session.JobSession;

import java.util.ArrayList;
import java.util.List;

public class GUIManager {

    private static final String TITLE = "§9§lMycie Okien";
    private final WindowCleaningFeature plugin;

    public GUIManager(WindowCleaningFeature plugin) { this.plugin = plugin; }

    public void openMainJobGUI(Player player) {
        int level = plugin.getDataManager().getPlayerLevel(player);
        int xp = plugin.getDataManager().getPlayerXP(player);
        int nextLevelXp = level < plugin.getConfigManager().getMaxLevel() ? plugin.getConfigManager().getXpForLevel(level + 1) : 0;
        double totalEarned = plugin.getDataManager().getTotalEarned(player);
        int points = plugin.getDataManager().getSkillPoints(player);
        double bonus = plugin.getConfigManager().getEarningsPerLevel() * level * 100.0;

        List<String> stats = JobDialog.lines(
                JobDialog.stat("Poziom pracy", "§f" + level + " §7/ §f" + plugin.getConfigManager().getMaxLevel()),
                JobDialog.stat("Doświadczenie", JobDialog.xpLine(xp, nextLevelXp, level >= plugin.getConfigManager().getMaxLevel())),
                JobDialog.stat("Łącznie zarobione", "§6" + String.format("%.2f", totalEarned) + " $"),
                JobDialog.stat("Punkty umiejętności", "§b" + points),
                JobDialog.stat("Premia do zarobku", "§a+" + String.format("%.0f", bonus) + "%")
        );

        List<DialogAction> actions = new ArrayList<>();
        if (!plugin.getJobManager().hasActiveSession(player)) actions.add(JobDialog.start("/mycie start"));
        else {
            JobSession session = plugin.getJobManager().getSession(player);
            if (session != null && session.isJobCompleted()) actions.add(JobDialog.finish("/mycie finish"));
            else actions.add(JobDialog.cancel("Anuluj pracę", "/mycie cancel"));
        }
        actions.add(JobDialog.skills("/mycie skills"));
        actions.add(JobDialog.help("/mycie helpdialog"));
        JobDialog.openMain(plugin.getPlugin(), player, TITLE, stats, actions);
    }

    public void openSkillTreeGUI(Player player) {
        SkillGui.openList(plugin.getPlugin(), player, source());
    }

    public void openSkillInfo(Player player, String skillId) {
        SkillGui.openInfo(plugin.getPlugin(), player, source(), skillId);
    }

    private SkillDialog.Source source() {
        return new SkillDialog.Source() {
            @Override public String command() { return "/mycie"; }
            @Override public List<String> skillIds() {
                var section = plugin.getConfig().getConfigurationSection("skills");
                return section == null ? List.of() : new ArrayList<>(section.getKeys(false));
            }
            @Override public int points(Player player) { return plugin.getDataManager().getSkillPoints(player); }
            @Override public int jobLevel(Player player) { return plugin.getDataManager().getPlayerLevel(player); }
            @Override public int maxJobLevel() { return plugin.getConfigManager().getMaxLevel(); }
            @Override public boolean hasSkill(String id) { return plugin.getConfig().contains("skills." + id.toLowerCase()); }
            @Override public String name(String id) { return plugin.getSkillManager().getSkillName(id); }
            @Override public int level(Player player, String id) { return plugin.getSkillManager().getSkillLevel(player, id); }
            @Override public int maxLevel(String id) { return plugin.getSkillManager().getMaxSkillLevel(id); }
            @Override public int requiredJobLevel(String id) { return plugin.getConfigManager().getRequiredPlayerLevel(id); }
            @Override public int cost(String id, int nextLevel) { return plugin.getSkillManager().getUpgradeCost(id, nextLevel); }
            @Override public String description(String id) {
                String fromConfig = plugin.getConfig().getString("skills." + id.toLowerCase() + ".description", "");
                return fromConfig.isBlank() ? "§f" + fallbackDescription(id) : fromConfig;
            }
            @Override public void upgrade(Player player, String id) { plugin.getSkillManager().upgradeSkill(player, id); }
            @Override public String listCommand() { return "/mycie skills"; }
            @Override public String upgradeCommand(String id) { return "/mycie upgradeskill " + id; }
            @Override public String menuCommand() { return "/mycie menu"; }
            @Override public String iconMaterial(String skillId) { return plugin.getConfig().getString("skills." + skillId.toLowerCase() + ".icon.material", ""); }
            @Override public int iconModelData(String skillId) { return plugin.getConfig().getInt("skills." + skillId.toLowerCase() + ".icon.custom-model-data", 0); }
            @Override public String listTitle() { return TITLE + " §7- §fUlepszenia"; }
            @Override public void warn(Player player, String message) { plugin.sendMessage(player, "§c" + message); }
        };
    }

    private String fallbackDescription(String skillId) {
        return switch (skillId.toLowerCase()) {
            case "szybsze_szorowanie" -> "Zwiększa siłę szorowania, więc szybciej czyścisz okna.";
            case "wytrzymalosc" -> "Zmniejsza karę za pomyłkę w minigrze.";
            case "wieksza_strefa" -> "Powiększa zieloną strefę trafienia w minigrze.";
            case "czysta_robota" -> "Dodaje premię pieniędzy za perfekcyjnie umyte okna.";
            case "darmowe_namaczanie" -> "Daje szansę, że szczotka zostanie dalej namoczona po umyciu okna.";
            case "bonus_za_komplet" -> "Zwiększa wypłatę, jeśli całe zlecenie wykonasz perfekcyjnie.";
            default -> "Ulepszenie pracy Mycie Okien.";
        };
    }
}
