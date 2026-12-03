package pl.skyrise.jobs.core.jobs;

import org.bukkit.entity.Player;

/**
 * Praca, którą można przerwać wspólną komendą /zakonczprace.
 *
 * /zakonczprace = przerwanie pracy BEZ WYPŁATY (to samo, co /<praca> anuluj).
 * Żeby odebrać zarobek, gracz kończy pracę normalnie: /<praca> koniec.
 *
 * Zwraca true, gdy praca została przerwana - false, gdy gracz nie miał aktywnej sesji.
 */
public interface JobStopHandler {

    boolean cancelFromCommand(Player player);
}
