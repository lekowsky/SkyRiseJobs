package pl.skyrise.jobs.core.dialog;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import pl.skyrise.jobs.SkyRiseJobsPlugin;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class DialogUtil {
    private static final Map<UUID, Long> OPEN_COOLDOWNS = new ConcurrentHashMap<>();
    /** Jak długo żyje callback przypięty do przycisku (dialog otwiera się na nowo przy każdej akcji). */
    private static final ClickCallback.Options CALLBACK_OPTIONS = ClickCallback.Options.builder()
            .lifetime(Duration.ofMinutes(5))
            .build();
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('§')
            .hexColors()
            .useUnusualXRepeatedCharacterHexFormat()
            .build();

    private DialogUtil() {}

    public static void show(JavaPlugin plugin, Player player, String title, String body, List<pl.skyrise.jobs.core.dialog.DialogAction> actions) {
        if (actions == null || actions.isEmpty()) return;
        if (isOnCooldown(plugin, player)) return;

        // Powrót nie jest już przenoszony do stopki dialogu.
        // Jest normalnym przyciskiem na liście akcji, żeby nie utrudniał korzystania z Dialogs.
        List<ActionButton> buttons = actions.stream().map(action -> button(plugin, player, action)).toList();
        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(base(title, body))
                .type(DialogType.multiAction(buttons).columns(1).build())
        );

        player.showDialog(dialog);
    }

    private static DialogBase base(String title, String body) {
        DialogBase.Builder builder = DialogBase.builder(component(title))
                .canCloseWithEscape(true)
                .pause(false);
        if (body != null && !body.isBlank()) {
            builder.body(List.of(DialogBody.plainMessage(component(body), 260)));
        }
        return builder.build();
    }

    /**
     * Przycisk wywołuje akcję bezpośrednio w pluginie (callback), a nie komendę.
     * Dzięki temu kliknięcie omija dispatcher komend i sprawdzanie uprawnień.
     */
    private static ActionButton button(JavaPlugin plugin, Player player, pl.skyrise.jobs.core.dialog.DialogAction action) {
        String jobId = jobIdOf(action.command());
        String[] args = argsOf(action.command());

        return ActionButton.builder(component(action.label()))
                .width(220)
                .action(DialogAction.customClick((view, audience) -> {
                    if (!(plugin instanceof SkyRiseJobsPlugin skyRise)) return;
                    skyRise.dialogActions().handle(player, jobId, args);
                }, CALLBACK_OPTIONS))
                .build();
    }

    /** "/streetview start" -> "streetview". */
    private static String jobIdOf(String command) {
        String[] parts = splitCommand(command);
        return parts.length == 0 ? "" : parts[0];
    }

    /** "/streetview skillinfo stabilizacja" -> ["skillinfo", "stabilizacja"]. */
    private static String[] argsOf(String command) {
        String[] parts = splitCommand(command);
        if (parts.length <= 1) return new String[0];
        String[] args = new String[parts.length - 1];
        System.arraycopy(parts, 1, args, 0, args.length);
        return args;
    }

    private static String[] splitCommand(String command) {
        if (command == null || command.isBlank()) return new String[0];
        String cleaned = command.trim();
        if (cleaned.startsWith("/")) cleaned = cleaned.substring(1);
        return cleaned.split("\\s+");
    }

    public static Component component(String raw) {
        return LEGACY.deserialize(toSectionCodes(raw == null ? "" : raw));
    }

    private static String toSectionCodes(String raw) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '&' && i + 1 < raw.length()) {
                out.append('§').append(raw.charAt(++i));
                continue;
            }
            if (c == '#' && i + 6 < raw.length()) {
                String hex = raw.substring(i, i + 7);
                if (hex.matches("#[0-9a-fA-F]{6}")) {
                    out.append('§').append('x');
                    for (int j = 1; j < hex.length(); j++) out.append('§').append(hex.charAt(j));
                    i += 6;
                    continue;
                }
            }
            out.append(c);
        }
        return out.toString();
    }

    private static boolean isOnCooldown(JavaPlugin plugin, Player player) {
        long cooldown = Math.max(0L, plugin.getConfig().getLong("dialogs.cooldown-ms", 300L));
        if (cooldown <= 0L) return false;
        long now = System.currentTimeMillis();
        long last = OPEN_COOLDOWNS.getOrDefault(player.getUniqueId(), 0L);
        if (now - last < cooldown) return true;
        OPEN_COOLDOWNS.put(player.getUniqueId(), now);
        return false;
    }

    public static void clearCooldown(Player player) {
        if (player != null) OPEN_COOLDOWNS.remove(player.getUniqueId());
    }

    public static void clearCooldowns() {
        OPEN_COOLDOWNS.clear();
    }
}
