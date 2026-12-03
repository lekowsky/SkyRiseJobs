package pl.skyrise.jobs.core.messages;

import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import pl.skyrise.jobs.SkyRiseJobsPlugin;
import pl.skyrise.jobs.core.util.ColorUtil;

import java.util.Map;
import java.util.function.Supplier;

/**
 * Komunikaty pracy trzymane w sekcji messages configu danej pracy.
 *
 * Zasady:
 * - jeden klucz = jedna wiadomość = jedna akcja (żadnych podwójnych komunikatów),
 * - tekst z configu ma pierwszeństwo, domyślny jest fallbackiem,
 * - wyróżniamy KOLOREM, a nie "ozdobnikami" (bez linii, ramek, przekreśleń).
 */
public final class JobMessages {

    private final SkyRiseJobsPlugin plugin;
    private final Supplier<FileConfiguration> config;
    private final Map<String, String> defaults;

    public JobMessages(SkyRiseJobsPlugin plugin, Supplier<FileConfiguration> config, Map<String, String> defaults) {
        this.plugin = plugin;
        this.config = config;
        this.defaults = defaults;
    }

    /**
     * Tekst komunikatu z podstawionymi placeholderami.
     * @param placeholderPairs pary: klucz, wartość (np. "level", "3" dla {level})
     */
    public String text(String key, String... placeholderPairs) {
        FileConfiguration jobConfig = config.get();
        String template = jobConfig != null ? jobConfig.getString("messages." + key, null) : null;
        if (template == null || template.isBlank()) template = defaults.getOrDefault(key, key);

        if (placeholderPairs.length >= 2) {
            for (int i = 0; i + 1 < placeholderPairs.length; i += 2) {
                String placeholder = placeholderPairs[i];
                String value = placeholderPairs[i + 1];
                if (placeholder == null || value == null) continue;
                template = template.replace("{" + placeholder + "}", value);
            }
        }
        return template.replace("{form}", formSuffix(jobConfig));
    }

    /**
     * Końcówka formy osobowej: "eś" (znalazłEŚ) albo "aś" (znalazłAŚ).
     * Ustawiana w messages.form danego joba, dzięki czemu serwer sam wybiera formę.
     */
    private String formSuffix(FileConfiguration jobConfig) {
        if (jobConfig == null) return "eś";
        String form = jobConfig.getString("messages.form", "eś");
        return form == null || form.isBlank() ? "eś" : form;
    }

    /** Wysyła dokładnie jedną wiadomość (z prefixem pluginu). */
    public void send(CommandSender target, String key, String... placeholderPairs) {
        if (target == null) return;
        target.sendMessage(ColorUtil.color(plugin.messages().format(text(key, placeholderPairs))));
    }

    /** Wysyła dokładnie jedną wiadomość bez prefixu (np. bloki tekstu). */
    public void sendRaw(CommandSender target, String key, String... placeholderPairs) {
        if (target == null) return;
        target.sendMessage(ColorUtil.color(text(key, placeholderPairs)));
    }
}
