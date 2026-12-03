package pl.skyrise.jobs.features.volunteer.managers;

import org.bukkit.entity.Player;
import pl.skyrise.jobs.core.dialog.DialogAction;
import pl.skyrise.jobs.core.dialog.JobDialog;
import pl.skyrise.jobs.core.dialog.SkillDialog;
import pl.skyrise.jobs.core.gui.SkillGui;
import pl.skyrise.jobs.features.volunteer.VolunteerFeature;
import pl.skyrise.jobs.features.volunteer.model.AnimalDefinition;
import pl.skyrise.jobs.features.volunteer.model.VolunteerSession;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class VolunteerGuiManager {
    public static final String NPC_TITLE = "§7Praca: §x§F§F§B§3§4§7§lWolontariusz";
    public static final String GUI_TITLE = "#FFB347§lWolontariusz";
    private final VolunteerFeature feature;

    public VolunteerGuiManager(VolunteerFeature feature) { this.feature = feature; }

    public void openMainMenu(Player player) {
        int level = feature.data().level(player);
        int max = feature.configManager().maxLevel();

        List<String> body = JobDialog.lines(
                JobDialog.stat("Poziom pracy", "§f" + level + " §7/ §f" + max),
                JobDialog.stat("Doświadczenie", JobDialog.xpLine(feature.data().xp(player),
                        feature.configManager().xpForNextLevel(level), level >= max)),
                JobDialog.stat("Sloty zwierząt", "§f" + feature.configManager().maxAnimalsFor(player) + "§7/§f3"),
                JobDialog.stat("Punkty umiejętności", "§b" + feature.data().points(player)),
                JobDialog.stat("Łącznie zarobione", "§6$" + String.format(Locale.US, "%.2f", feature.data().totalEarned(player))),
                JobDialog.stat("Ukończone spacery", "§f" + feature.data().completedWalks(player))
        );

        List<DialogAction> actions = new ArrayList<>();
        if (feature.manager().session(player).isEmpty()) actions.add(JobDialog.startCustom("Rozpocznij spacer", "/wolontariusz categories"));
        else {
            VolunteerSession session = feature.manager().session(player).orElseThrow();
            actions.add(JobDialog.finish("/wolontariusz finish"));
        }
        actions.add(JobDialog.skills("/wolontariusz upgrades"));
        actions.add(JobDialog.help("/wolontariusz helpdialog"));
        JobDialog.openMain(feature.plugin(), player, GUI_TITLE, body, actions);
    }

    public void openAnimalCategoryMenu(Player player) {
        List<DialogAction> actions = new ArrayList<>();
        actions.add(new DialogAction("§a§lPodstawowe", "/wolontariusz category basic"));
        actions.add(new DialogAction("§e§lDomowe", "/wolontariusz category home"));
        actions.add(new DialogAction("§6§lFarmerskie", "/wolontariusz category farm"));
        actions.add(JobDialog.back("/wolontariusz menu"));
        JobDialog.openSub(feature.plugin(), player, GUI_TITLE + " §7- §fZwierzęta", JobDialog.lines("§7Wybierz kategorię zwierząt."), actions);
    }

    public void openAnimalListMenu(Player player, String category) {
        List<DialogAction> actions = new ArrayList<>();
        for (AnimalDefinition animal : feature.configManager().animals().values()) {
            if (!animal.category().equalsIgnoreCase(category)) continue;
            boolean levelMet = feature.data().level(player) >= animal.requiredLevel();
            boolean unlocked = feature.data().unlocked(player, animal.id(), animal.unlockCostPu());
            String label = (unlocked && levelMet ? "§a§l" : "§c§l") + animal.name();
            actions.add(new DialogAction(label, "/wolontariusz animal " + animal.id()));
        }
        actions.add(JobDialog.back("/wolontariusz categories"));
        JobDialog.openSub(feature.plugin(), player, GUI_TITLE + " §7- §f" + feature.configManager().categoryName(category), JobDialog.lines("§7Wybierz zwierzę."), actions);
    }

    public void openSkillsMenu(Player player) {
        SkillGui.openList(feature.plugin(), player, source());
    }

    public void openSkillInfo(Player player, String skillId) {
        SkillGui.openInfo(feature.plugin(), player, source(), skillId);
    }

    private SkillDialog.Source source() {
        return new SkillDialog.Source() {
            @Override public String command() { return "/wolontariusz"; }
            @Override public List<String> skillIds() {
                var section = feature.config().getConfigurationSection("skills");
                return section == null ? List.of() : new ArrayList<>(section.getKeys(false));
            }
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
                return fromConfig.isBlank() ? "§f" + fallbackDescription(id) : fromConfig;
            }
            @Override public void upgrade(Player player, String id) { feature.manager().upgradeSkill(player, id); }
            @Override public String iconMaterial(String skillId) { return feature.config().getString("skills." + skillId.toLowerCase() + ".icon.material", ""); }
            @Override public int iconModelData(String skillId) { return feature.config().getInt("skills." + skillId.toLowerCase() + ".icon.custom-model-data", 0); }
            @Override public String listTitle() { return GUI_TITLE + " §7- §fUlepszenia"; }
            @Override public void warn(Player player, String message) { feature.sendWarning(player, message); }
        };
    }

    private String fallbackDescription(String skillId) {
        return switch (skillId.toLowerCase()) {
            case "faster_walk" -> "Zwiększa szybkość chodzenia podczas spaceru.";
            case "better_pay" -> "Zwiększa wypłatę za ukończone spacery.";
            case "lower_penalty" -> "Zmniejsza kary za błędy podczas opieki.";
            default -> "Ulepszenie pracy Wolontariusz.";
        };
    }
}
