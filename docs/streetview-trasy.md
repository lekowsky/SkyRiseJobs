# StreetView — Trasy pomiarowe A→B

> **Status: wdrożone** (config-version 13). Razem z trasami weszło drzewko 3 umiejętności: `stabilizacja`, `tempomat`, `ostrosc`.

## 1. Po co

Dziś: system losuje **punkt**, gracz dojeżdża i przez 35 s „kręci się gdziekolwiek” z prędkością 20–30 km/h.
Kierunek nie ma znaczenia → można robić kółka na parkingu i dostać pełną stawkę.

Po zmianie: admin ustawia **trasy** (odcinek drogi: start → checkpointy → meta). Gracz jedzie po wyznaczonej
linii, w zadanym kierunku. Jakość zdjęcia zależy od **prędkości + trzymania się osi trasy + kierunku jazdy**,
a wypłata dodatkowo od **pokrycia trasy** (ile z niej przejechał).

**Zero breaking changes:** jeśli `routes:` jest puste, działa tryb punktów (`points`).

---

## 2. Jak to wygląda z perspektywy gracza

1. **Start** (`/streetview menu` → Rozpocznij): pobranie kaucji, auto, GPS prowadzi do **początku trasy**
   (nie do losowego punktu). Title: `§d§lStreetView` / `§fTrasa: §eRynek → Dworzec §7| §e7 §fodcinków`.
2. **Dojazd do startu** — zwykły GPS (strzałka z cząsteczek). Po wjechaniu w promień startu:
   title `§aSTART POMIARU` + 5 s gracji na rozpędzenie (bez kar).
3. **Przejazd pomiarowy** — przed autem rysuje się **linia trasy** (cyan particle, ~40 bloków w przód),
   kolejny checkpoint to **pionowy słup światła**. Actionbar:
   ```
   §aSkanowanie §7| §fTemp: §a26 km/h §7| §fPunkt: §e3/7 §7| §fOś: §a1.2m §7| §fJakość: §e94%
   ```
   Bossbar pokazuje % przejechanej trasy.
4. **Zjechanie z trasy / pod prąd**:
   ```
   §c⚠ Zjechałeś z trasy §7| §fWróć na oś: §c12m §7| §fJakość: §e88%
   §c⚠ Jedziesz pod prąd! §7| §fZawróć §7| §fJakość: §e86%
   ```
   Cząsteczki linii zmieniają kolor na czerwony (opcjonalnie).
5. **Meta** — po ostatnim checkpoincie: `§aKoniec trasy. Zatrzymaj pojazd i skalibruj ostrość.`
   → **kalibracja bez zmian** (3 trafienia PPM).
6. **Kolejna trasa** — system losuje inną trasę niż ostatnia i daje nowy GPS (jak dziś z punktami).
   Brak kolejnej → `RETURNING` → `/zwrocpojazd` albo `F`.
7. **Wypłata**:
   ```
   Zakończono pracę StreetView. Trasy: §e2§a. Jakość: §e91%§a. Pokrycie: §e100%§a.
   Wypłata: §e$63.70§a. Kaucja zwrócona.
   ```

---

## 3. Model danych

Trasa = **uporządkowana lista checkpointów** (min. 2). Między nimi tworzy się łamana (polyline),
wokół której jest **korytarz** o szerokości `corridor-width`.

### Config (`jobs/streetview/config.yml`)

```yaml
# Tryb tras. Pusta lista = stary tryb punktów (points/navigation.target) - bez zmian w zachowaniu.
routes:
  rynek_dworzec:
    name: "Rynek → Dworzec"
    # Opcjonalne nadpisanie prędkości dla tej trasy (domyślnie z sekcji scan).
    speed:
      min: 20.0
      max: 30.0
    corridor-width: 6.0      # ± bloków od osi łamanej, poza tym = kara
    waypoint-radius: 8.0     # wjechanie w ten promień = checkpoint zaliczony
    pay-multiplier: 1.15     # mnożnik stawki za tę trasę (dłuższa/trudniejsza = więcej)
    points:                  # checkpointy po kolei - ten sam format co points (LocationSerializer)
      - "world;-120;64;340;90;0"
      - "world;-60;64;352;90;0"
      - "world;12;65;360;0;0"

route-scan:
  off-route-penalty: 0.01    # -1% jakości za każdy odczyt poza korytarzem
  wrong-way-penalty: 0.02    # -2% za każdy odczyt jazdy pod prąd
  timeout-penalty: 0.10      # -10% jeśli przekroczono scan.duration-seconds
  coverage-weight: 1.0       # 1.0 = pokrycie trasy w pełni tnie wypłatę, 0.0 = nie liczy się
  off-route-abort-seconds: 0 # 0 = wyłączone; np. 20 = anuluj przejazd po 20s poza trasą
  show-path-particles: true
  path-particle-distance: 40 # jak daleko przed graczem rysujemy linię trasy (bloki)
  show-checkpoint-beacon: true
```

`scan.duration-seconds` zmienia znaczenie: to **maksymalny czas** przejazdu (a nie stały czas skanu).

### Nowe klasy

| Plik | Zawartość |
|---|---|
| `features/streetview/model/Route.java` | rekord: `id, name, List<Location> checkpoints, corridorWidth, waypointRadius, payMultiplier, speedMin, speedMax` + `segments()`, `distanceToAxis(Location)`, `progressAlong(Location)` |
| `StreetViewConfig` | `routes()`, `route(String id)`, `randomRouteExcluding(String id)`, `saveRoute(Route)`, `removeRoute(String id)` |
| `StreetViewSession` | `route`, `nextCheckpointIndex`, `missedCheckpoints`, `offRouteTicks`, `wrongWayTicks` |
| `StreetViewSession.Stage` | `DRIVING_TO_START` (nowy) + dotychczasowe `SCANNING`, `CALIBRATION`, `RETURNING` |

Sesja **kopiuje** listę checkpointów przy starcie — usunięcie trasy z configu w trakcie jazdy nie psuje przejazdu.

---

## 4. Matematyka (prosta i tania)

Dla każdego odczytu (co 10 ticków = 0,5 s) liczymy tylko dla 2–3 segmentów wokół aktualnego indeksu:

```java
// najbliższy punkt na odcinku A->B do pozycji P
double len2 = B.distanceSquared(A);
double t    = len2 == 0 ? 0 : clamp(dot(P-A, B-A) / len2, 0.0, 1.0);
Location closest = A.clone().add(B.clone().subtract(A).multiply(t));
double distToAxis = P.distance(closest);      // jedno sqrt na odczyt - pomijalne

// kierunek: czy jedziemy w stronę trasy
boolean wrongWay = velocity.dot(segmentDirection) < 0;
```

**Zaliczanie checkpointu** (odporne na „zgubienie” punktu):
- jeśli gracz jest na segmencie `i` i `i >= nextIndex` → `nextIndex = i + 1`,
  a pominięte checkpointy liczą się jako `missedCheckpoints` (obniżają pokrycie).
- Dzięki temu nie da się zablokować przejazdu, a skróty przez podwórka nie przechodzą.

---

## 5. Jakość i wypłata

```
quality  = 1.0
         - (złe odczyty prędkości × scan.quality-penalty)
         - (odczyty poza osią      × route-scan.off-route-penalty)
         - (odczyty pod prąd       × route-scan.wrong-way-penalty)
         - (timeout ? route-scan.timeout-penalty : 0)
floor    = 0.25   (bez zmian — jakość nigdy nie spada poniżej 25%)

coverage = zaliczone checkpointy / (liczba checkpointów - 1)      // 0..1
pay      = basePay × ukończoneTrasy × quality × coverage^coverageWeight × route.pay-multiplier
xp       = 1 XP za ukończoną trasę (+1 bonus za coverage == 1.0)
```

Dwa osobne wskaźniki (jakość i pokrycie) są czytelniejsze niż jedno: gracz wie, czy stracił na
„krzywej jeździe” czy na „niedokończeniu trasy”.

---

## 6. Komendy administratora

Istniejące zostają (`addpoint`, `removepoint`, `clearpoints`, `points`, `wand`, `setreturnregion`,
`setvehiclespawn`, `settarget`) — dalej obsługują tryb punktów.

Nowe (subkomenda `route`):

| Komenda | Działanie |
|---|---|
| `/streetview route record start <id> <nazwa>` | **Nagrywanie z jazdy** — admin jedzie autem, plugin próbkuje co 1 s (lub co X bloków) i dopisuje checkpoint |
| `/streetview route record stop` | zapisuje trasę do configu |
| `/streetview route add <id> <nazwa>` | tworzy pustą trasę (potem `waypoint add`) |
| `/streetview route waypoint add <id>` | dodaje checkpoint w miejscu stania (dla tras robionych pieszo) |
| `/streetview route list` | lista tras: id, nazwa, liczba punktów, długość |
| `/streetview route info <id>` | szczegóły + długość + czasy |
| `/streetview route preview <id>` | podgląd trasy cząsteczkami przez 15 s |
| `/streetview route remove <id>` | usuwa trasę |
| `/streetview route tp <id> <nr>` | teleport do checkpointu |

**Nagrywanie z jazdy** jest rekomendowane: admin jedzie realną drogą → trasa idealnie leży na jezdni,
checkpointy nie „przecinają” budynków, a całość robi się w 2 minuty.

---

## 7. Zmiany w kodzie (kolejność wdrożenia)

1. `model/Route.java` + metody w `StreetViewConfig` (wczytywanie/zapis/listy).
2. `StreetViewSession`: `route`, `nextCheckpointIndex`, liczniki; nowy etap `DRIVING_TO_START`.
3. `StreetViewWorkManager`:
   - `start()` — losowanie trasy (fallback na punkty gdy brak tras),
   - `tickDrivingToStart()` — GPS na pierwszy checkpoint, wykrycie wjazdu w promień startu,
   - `tickScanning()` — prędkość (jak dziś) + dystans od osi + kierunek + zaliczanie checkpointów,
   - retarget GPS na kolejny checkpoint po każdym zaliczeniu,
   - koniec trasy / timeout → `CALIBRATION`.
4. Cząsteczki: linia trasy przed autem + latarnia checkpointu (`route-scan.show-*`, kolor do configu).
5. `returnVehicle()` — wypłata z `coverage` i `pay-multiplier`, podsumowanie z dwoma wskaźnikami.
6. Komendy `route ...` + tab-completer.
7. `ConfigMigrationService`: **v13** — dopisuje nowe klucze z domyślnymi wartościami, nie rusza `points`.
8. Aktualizacja `help:` w configu i opisu w dialogu.

---

## 8. Zachowanie w nietypowych sytuacjach

| Sytuacja | Zachowanie |
|---|---|
| Brak tras w configu | stary tryb punktów, zero zmian |
| Trasa ma 2 punkty | działa — jeden odcinek |
| Gracz zgubi checkpoint / pojedzie skrótem | checkpoint policzony jako pominięty, pokrycie spada, przejazd trwa dalej |
| Gracz zawróci i jedzie pod prąd | kary za kierunek, jakość spada do floor 0.25 |
| Gracz wysiądzie z auta | jak dziś — zlecenie anulowane |
| Trasa w innym świecie | pomijana przy losowaniu |
| Admin usunie trasę w trakcie jazdy | sesja ma kopię punktów — przejazd kończy się normalnie |
| Przekroczenie czasu | koniec skanu, `timeout-penalty`, liczy się dotychczasowe pokrycie |

---

## 9. Koszt wydajnościowy

- Na gracza na odczyt (0,5 s): 2–3 segmenty × kilka operacji wektorowych + 1 `sqrt` → pomijalne.
- Cząsteczki: linia ograniczona do `path-particle-distance` bloków (domyślnie 40, krok 0.6 bloku ≈ 66 cząsteczek
  na odczyt) — do wyłączenia w configu jednym kluczem.
- Konfiguracja tras jest czytana przy starcie zlecenia, nie w ticku.
