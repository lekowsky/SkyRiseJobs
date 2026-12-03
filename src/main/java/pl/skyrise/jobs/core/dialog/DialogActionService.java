package pl.skyrise.jobs.core.dialog;

import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;

/**
 * Rejestr akcji wywoływanych z przycisków dialogów.
 *
 * Przyciski w dialogach NIE wykonują komend - Paper odsyła kliknięcie bezpośrednio tutaj
 * (DialogAction.customClick). Dzięki temu:
 * - nie ma parsowania komend (Brigadier) ani sprawdzania uprawnień,
 * - nie przechodzimy przez dispatcher (logi, cooldowny, inne pluginy),
 * - nie dotykamy drzewa komend (mniej problemów z async budowaniem w Paper).
 *
 * Komendy w czacie dalej działają normalnie i korzystają z tego samego kodu.
 */
public final class DialogActionService {

    /** Obsługa akcji: (gracz, etykieta komendy, argumenty). */
    @FunctionalInterface
    public interface ActionHandler {
        void handle(Player player, String label, String[] args);
    }

    private final Map<String, ActionHandler> handlers = new HashMap<>();

    /** Rejestruje obsługę akcji dla pracy (jobId, np. "streetview"). */
    public void register(String jobId, ActionHandler handler) {
        handlers.put(jobId.toLowerCase(), handler);
    }

    /**
     * Wywołuje akcję dialogu.
     *
     * @param args argumenty akcji (np. ["start"] albo ["skillinfo", "stabilizacja"])
     * @return true, gdy znaleziono i wykonano akcję
     */
    public boolean handle(Player player, String jobId, String... args) {
        if (player == null || jobId == null) return false;
        ActionHandler handler = handlers.get(jobId.toLowerCase());
        if (handler == null) return false;

        String[] safeArgs = args == null ? new String[0] : args;
        handler.handle(player, jobId, safeArgs);
        return true;
    }
}
