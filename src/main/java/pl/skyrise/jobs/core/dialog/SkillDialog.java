package pl.skyrise.jobs.core.dialog;

import org.bukkit.entity.Player;
import pl.skyrise.jobs.core.util.ColorUtil;

import java.util.List;

/**
 * Wspólne źródło danych dla ekranu ulepszeń (skrzynka - zobacz SkillGui).
 * Każda praca dostarcza tylko źródło danych ({@link Source}) - wygląd i treść są identyczne.
 */
public final class SkillDialog {

    private SkillDialog() {}

    public interface Source {
        String command();

        List<String> skillIds();

        int points(Player player);
        int jobLevel(Player player);
        int maxJobLevel();

        boolean hasSkill(String id);
        String name(String id);
        int level(Player player, String id);
        int maxLevel(String id);
        int requiredJobLevel(String id);
        int cost(String id, int nextLevel);
        String description(String id);

        void upgrade(Player player, String id);

        /** Komendy - nadpisywane tylko gdy praca ma inną nazwę (np. /mycie skills). */
        default String infoCommand(String id) { return command() + " skillinfo " + id; }
        default String upgradeCommand(String id) { return command() + " upgrade " + id; }
        default String listCommand() { return command() + " upgrades"; }
        default String menuCommand() { return command() + " menu"; }
        default String listTitle() { return command() + " §7- §fUlepszenia"; }

        default void warn(Player player, String message) { player.sendMessage(ColorUtil.color("&c" + message)); }

        /** Materiał ikony ulepszenia w skrzynce (np. "BRUSH"). Puste = ikona dobrana do nazwy. */
        default String iconMaterial(String skillId) { return ""; }

        /** CustomModelData ikony ulepszenia (0 = bez modelu). */
        default int iconModelData(String skillId) { return 0; }

        /** Materiał obramowania skrzynki z ulepszeniami. */
        default String borderMaterial() { return "GRAY_STAINED_GLASS_PANE"; }
    }
}
