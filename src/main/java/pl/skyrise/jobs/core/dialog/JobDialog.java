package pl.skyrise.jobs.core.dialog;

import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;

public final class JobDialog {
    private JobDialog() {}

    public static void openMain(JavaPlugin plugin, Player player, String title, List<String> statLines, List<DialogAction> actions) {
        DialogUtil.show(plugin, player, title, body(statLines), actions);
    }

    public static void openSub(JavaPlugin plugin, Player player, String title, List<String> lines, List<DialogAction> actions) {
        DialogUtil.show(plugin, player, title, body(lines), actions);
    }

    public static DialogAction start(String command) { return new DialogAction("§a§lRozpocznij pracę", command); }
    public static DialogAction startCustom(String label, String command) { return new DialogAction("§a§l" + label, command); }
    public static DialogAction finish(String command) { return new DialogAction("§6§lZakończ pracę", command); }
    public static DialogAction finishCustom(String label, String command) { return new DialogAction("§6§l" + label, command); }
    public static DialogAction cancel(String label, String command) { return new DialogAction("§c§l" + label, command); }
    public static DialogAction skills(String command) { return new DialogAction("§b§lUlepszenia", command); }
    public static DialogAction help(String command) { return new DialogAction("§e§lJak pracować?", command); }
    public static DialogAction back(String command) { return new DialogAction("§c§lPowrót", command); }

    /**
     * Linia doświadczenia w menu: "12/20 (60%)" - tak samo we wszystkich pracach (wzorzec: mycie okien).
     * Na maksymalnym poziomie zamiast "x/0" pokazujemy czytelną informację.
     */
    public static String xpLine(int xp, int required, boolean maxLevel) {
        if (maxLevel || required <= 0) return "§aMaksymalny poziom";
        int percent = Math.max(0, Math.min(100, (int) Math.round(xp * 100.0D / required)));
        return "§f" + xp + "§7/§f" + required + " §7(" + percent + "%)";
    }

    public static String stat(String label, String valueColorAndValue) { return "§7" + label + ": " + valueColorAndValue; }
    public static List<String> lines(String... lines) { return new ArrayList<>(List.of(lines)); }
    private static String body(List<String> lines) { return lines == null || lines.isEmpty() ? "" : String.join("\n", lines); }
}
