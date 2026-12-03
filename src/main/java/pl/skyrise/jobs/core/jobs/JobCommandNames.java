package pl.skyrise.jobs.core.jobs;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Wspólne nazwy podkomend wszystkich prac.
 *
 * Zasada: pierwsza nazwa w grupie jest główna (polska, pokazywana w pomocy i podpowiadana w TAB),
 * reszta to aliasy - w tym stare nazwy angielskie, żeby nic się nie zepsuło.
 * Dzięki temu każda praca reaguje na te same komendy, np. /drwal koniec i /ogrodnik koniec.
 */
public final class JobCommandNames {

    private JobCommandNames() {}

    private static final List<String[]> GROUPS = List.<String[]>of(
            // ---------- GRACZ ----------
            new String[]{"menu"},
            new String[]{"pomoc", "jak", "helpdialog"},
            new String[]{"komendy", "help"},
            new String[]{"start", "rozpocznij"},
            new String[]{"koniec", "finish", "odbierz", "oddaj"},
            new String[]{"anuluj", "cancel", "przerwij"},
            new String[]{"sklep", "kup", "buyaxe", "buybrush", "kupsiekiere", "kuppedzel"},
            new String[]{"ulepszenia", "upgrades", "skills"},
            new String[]{"ulepsz", "upgrade"},
            new String[]{"info", "skillinfo"},
            // ---------- ADMINISTRACJA ----------
            new String[]{"ustawnpc", "setboss"},
            new String[]{"rozdzka", "wand"},
            new String[]{"ustawregion", "setregion"},
            new String[]{"ustawstanowisko", "setstation"},
            new String[]{"usunstanowisko", "removestation", "clearregion"},
            new String[]{"stanowiska", "stations"},
            new String[]{"odnowstanowisko", "resetstation"},
            new String[]{"odnowwszystko", "resetallstations", "resetstations"},
            new String[]{"ustawbloki", "setblocks"},
            new String[]{"odswiezbloki", "refreshblocks"},
            // ---------- GÓRNIK ----------
            new String[]{"sprzedaj", "sell"},
            new String[]{"oddajkilof", "zwrockilof", "zwroc"},
            new String[]{"ustawkopalnie", "setmine"},
            new String[]{"ustawstrefe", "setzone"},
            new String[]{"strefy", "zones"},
            new String[]{"usunstrefe", "removezone"},
            new String[]{"odnowstrefe", "resetzone"},
            new String[]{"odnowwszystko", "resetallzones"},
            new String[]{"edytujstrefe", "editzone"},
            new String[]{"ustawhologram", "sethologram", "hologram"},
            new String[]{"usunnpc", "removenpc"},
            new String[]{"npcs", "listanpc"},
            new String[]{"hologramy", "rebuildholograms"},
            new String[]{"diag", "diagnostyka"},
            new String[]{"generator", "generatory", "rudy"},
            new String[]{"ceny", "cennik", "prices"},
            // ---------- STREETVIEW (trasy, pojazd, punkty zleceń) ----------
            new String[]{"trasa", "route"},
            new String[]{"ustawspawn", "setvehiclespawn"},
            new String[]{"usunspawn", "clearvehiclespawn"},
            new String[]{"ustawzwrot", "setreturnregion"},
            new String[]{"usunzwrot", "clearreturnregion"},
            new String[]{"cele", "points"},
            new String[]{"dodajcel", "addpoint"},
            new String[]{"usuncel", "removepoint"},
            new String[]{"wyczysccele", "clearpoints"},
            // ---------- MYCIE OKIEN ----------
            new String[]{"przeladuj", "reload"},
            new String[]{"ustawwindagora", "setelevatorup"},
            new String[]{"ustawwindadol", "setelevatordown"},
            new String[]{"ustawplatforme", "setplatform"},
            new String[]{"ustawpowrot", "setplatform2"},
            new String[]{"xp", "setxp"},
            new String[]{"zakoncz", "forceend"},
            new String[]{"poziom", "setlevel"},
            new String[]{"punkty", "setpoints", "setskillpoints"},
            new String[]{"dodajpunkty", "addpoints", "addskillpoints"},
            new String[]{"ulepszenie", "setskill"},
            new String[]{"reset"},
            new String[]{"resetall"},
            new String[]{"wyczysc", "clear", "clearstat", "wyczyscstatystyke"}
    );

    private static final List<String[]> CONFIRM = List.<String[]>of(
            new String[]{"potwierdz", "confirm", "tak", "yes"}
    );

    /**
     * Statystyki gracza, które można czyścić osobno: /<praca> wyczysc <gracz> <statystyka> potwierdz
     * Pierwsza nazwa jest główna, reszta to aliasy.
     */
    private static final List<String[]> STATS = List.<String[]>of(
            new String[]{"poziom", "level", "lvl"},
            new String[]{"xp", "doswiadczenie", "exp"},
            new String[]{"punkty", "points"},
            new String[]{"ulepszenia", "skills", "upgrades"},
            new String[]{"zarobki", "earned", "pieniadze", "kasa"},
            new String[]{"zlecenia", "jobs", "wykonane"},
            new String[]{"wszystko", "all", "calosc"}
    );

    /** Zamienia alias na nazwę główną. Nieznane nazwy wracają bez zmian (małe litery). */
    public static String canonical(String argument) {
        String value = argument == null ? "" : argument.toLowerCase(Locale.ROOT);
        for (String[] group : GROUPS) {
            for (String name : group) {
                if (name.equals(value)) return group[0];
            }
        }
        return value;
    }

    /** Czy podany argument potwierdza operację (np. usunięcie danych gracza). */
    public static boolean isConfirm(String argument) {
        String value = argument == null ? "" : argument.toLowerCase(Locale.ROOT);
        for (String[] group : CONFIRM) {
            for (String name : group) {
                if (name.equals(value)) return true;
            }
        }
        return false;
    }

    /** Podkomendy gracza - wspólne dla wszystkich prac (pomoc i TAB). */
    public static List<String> playerCommands() {
        return List.of("menu", "pomoc", "komendy", "start", "koniec", "anuluj", "sklep", "ulepszenia", "ulepsz", "info");
    }

    /** Podkomendy administratora - wspólne dla wszystkich prac (pomoc i TAB). */
    public static List<String> adminCommands() {
        return List.of("ustawnpc", "rozdzka", "ustawregion", "ustawstanowisko", "usunstanowisko", "stanowiska",
                "poziom", "punkty", "dodajpunkty", "ulepszenie", "wyczysc", "reset", "resetall");
    }

    /** Słowa potwierdzające (TAB przy usuwaniu danych). */
    public static List<String> confirmWords() {
        return List.of("potwierdz", "tak");
    }

    /** Główne nazwy statystyk - do pomocy i podpowiadania w TAB. */
    public static List<String> stats() {
        List<String> names = new ArrayList<>();
        for (String[] group : STATS) names.add(group[0]);
        return List.copyOf(names);
    }

    /** Zamienia alias statystyki na nazwę główną. Nieznana nazwa = „wszystko”. */
    public static String canonicalStat(String argument) {
        String value = argument == null ? "" : argument.toLowerCase(Locale.ROOT);
        for (String[] group : STATS) {
            for (String name : group) {
                if (name.equals(value)) return group[0];
            }
        }
        return "";
    }

    /** Nazwa główna statystyki -> klucz używany w danych gracza. */
    public static String statKey(String canonicalStat) {
        return switch (canonicalStat) {
            case "poziom" -> "level";
            case "xp" -> "xp";
            case "punkty" -> "points";
            case "ulepszenia" -> "skills";
            case "zarobki" -> "earned";
            case "zlecenia" -> "jobs";
            default -> "all";
        };
    }

    /** Podpowiedzi poziomów pracy (1..max) - do komend administratora. */
    public static List<String> levels(int maxLevel) {
        List<String> levels = new ArrayList<>();
        for (int level = 1; level <= Math.max(1, maxLevel); level++) levels.add(String.valueOf(level));
        return List.copyOf(levels);
    }
}
