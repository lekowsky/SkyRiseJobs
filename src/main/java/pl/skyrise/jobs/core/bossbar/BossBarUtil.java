package pl.skyrise.jobs.core.bossbar;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import pl.skyrise.jobs.core.util.ColorUtil;

import java.time.Duration;

public final class BossBarUtil {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    private BossBarUtil() {}

    /**
     * Zamienia tekst na komponent bossbara. Najpierw przepuszczamy go przez ColorUtil,
     * żeby kolory HEX (#RRGGBB) zamieniły się na kod zrozumiały dla starego serializatora
     * (inaczej na bossbarze widać dosłownie "#RRGGBB" zamiast koloru).
     */
    public static Component text(String legacy) {
        String input = legacy == null ? "" : legacy;
        // Kolor HEX trzeba zamienić na kod zrozumiały dla starego serializatora.
        // Gdy w tekście nie ma "#" (większość tytułów) - pomijamy przetwarzanie (oszczędność przy częstym odświeżaniu).
        String processed = input.indexOf('#') >= 0 ? ColorUtil.color(input) : input;
        return LEGACY.deserialize(processed);
    }

    public static String time(Duration duration) {
        long seconds = Math.max(0L, duration.toSeconds());
        long minutes = seconds / 60L;
        long remainingSeconds = seconds % 60L;
        return String.format("%02d:%02d", minutes, remainingSeconds);
    }
}
