# Praca Górnik — konfiguracja krok po kroku

Plik konfiguracyjny: `plugins/SkyRiseJobs/config/miner/config.yml`
Komenda główna: `/gornik` (uprawnienia: `miner.use` dla graczy, `miner.admin` dla administracji)

---

## 1. Włączenie pracy i kolor

```yaml
enabled: true
color: "#40E0D0"     # turkusowy - nagłówki menu, komendy i nick nad NPC (domyślnie #40E0D0)
```

Inny kolor? Wpisz dowolny `#RRGGBB`, np. `#FF8C1A` (pomarańczowy jak pochodnia).

Po zmianie: restart serwera albo `/srjobs reload`.

---

## 2. NPC szefa (wypożyczalnia kilofów, odbiór wypłaty)

```
/gornik ustawnpc                 → stawia NPC o id "szef" w miejscu, w którym stoisz
/gornik ustawnpc dolny 3,4       → NPC "dolny" obsługujący strefy 3 i 4 (id po przecinku)
/gornik npcs                     → lista NPC i ich stref
/gornik usunnpc <id>             → usuwa NPC
```

Jeden NPC może obsługiwać wiele stref; strefa bez przypisania korzysta z `default-npc`.
Przy którymkolwiek NPC pracy działają: wypożyczenie/oddanie kilofa, sprzedaż/wypłata, `anuluj` bez kary.

---

## 3. Obrys całej kopalni (obowiązkowy do kar)

```
/gornik rozdzka                  → otrzymujesz złoty kilof (różdżkę)
LPM = róg 1, PPM = róg 2
/gornik ustawkopalnie            → zapisuje obrys
```

Poza tym obrysem (i poza zasięgiem NPC) kilof przepada i naliczana jest kara.

---

## 4. Strefy wydobycia

Najpierw **budujesz teren** (kamień, bruk, rudy itd.), potem go zaznaczasz:

```
/gornik rozdzka
LPM = róg 1, PPM = róg 2
/gornik ustawstrefe <id> <wymagany-poziom> [mnożnik] [cooldown-sekundy]
```

Przykłady:

```
/gornik ustawstrefe wejscie 0 1.0 60        → poziom 0, x1.0, blok wraca po 60 s
/gornik ustawstrefe gleboko 3 2.0 120       → poziom 3, x2.0, blok wraca po 120 s
```

- `wymagany-poziom` — od poziomu pracy gracza; bez niego nie wejdzie do strefy (wyrzut po 1 s).
- `mnożnik` — dowolna liczba (1.0, 1.25, 2.5, 10), mnoży zarobek z każdego bloku.
- `cooldown` — po ilu sekundach pojedynczy wykopany blok wraca.

Pozostałe komendy stref:

```
/gornik strefy [id]              → lista albo szczegóły jednej strefy
/gornik usunstrefe <id>
/gornik odnowstrefe <id>         → ręczne odnowienie
/gornik odnowwszystko
/gornik edytujstrefe <id> poziom <n>
/gornik edytujstrefe <id> mnoznik <x>
/gornik edytujstrefe <id> cooldown <sek>
/gornik edytujstrefe <id> reset <sek>       → cykl odnowienia całej strefy (0 = wyłączony)
/gornik edytujstrefe <id> npc <id-npc>
/gornik edytujstrefe <id> bloki             → ponowny skan terenu (po przebudowie!)
```

> **Ważne:** strefa to migawka terenu. Jeśli zmienisz bloki w strefie, musisz zrobić
> `edytujstrefe <id> bloki`, inaczej przy resecie wróci stary układ.

---

## 5. Hologramy stref

Domyślnie hologram staje **sam** nad środkiem strefy (`settings.hologram-auto: true`)
i pokazuje: nazwę, wymagany poziom, mnożnik, odliczanie do resetu i liczbę bloków.

Własne miejsce:

```
/gornik ustawhologram <id>       → hologram w miejscu, w którym stoisz
/gornik hologramy                → przebudowanie wszystkich
```

---

## 6. Generator rud — OBOWIĄZKOWY (główne źródło pracy)

Bez włączonego generatora z choć jednym surowcem **praca nie działa**:
- `/gornik start` nie zadziała, gdy żadna strefa nie ma gotowego generatora,
- w strefie bez generatora nie da się wykopać ani jednego bloku (komunikat na hologramie).

```
/gornik generator                 → GUI: wybierz strefę → ustaw wagi → włącz generator
```

```
/gornik generator
```

Skrzynkowe GUI — bez komend:

1. Wybierz strefę.
2. **Dodaj trzymany blok** — weź do ręki np. `DIAMOND_ORE` i kliknij (dostaje wagę 10).
3. Zmiana wag ikoną surowca: `LPM +1`, `PPM −1`, `Shift+LPM +10`, `Shift+PPM −10`, środkowy przycisk = usuń.
4. Przełącz **Generator: WŁĄCZONY/WYŁĄCZONY**.
5. Przełącz **Tryb**: `blok` (przy odrodzeniu bloku) / `strefa` (przy resecie) / `oboje`.

Wagi = szanse (np. 60/20/12/5/3 = 60% / 20% / 12% / 5% / 3%). Wszystko zapisuje się od razu.

W configu wygląda to tak:

```yaml
zones:
  gleboko:
    generator:
      enabled: true
      mode: "oboje"
      weights:
        STONE: 60
        COAL_ORE: 20
        IRON_ORE: 12
        GOLD_ORE: 5
        DIAMOND_ORE: 3
```

---

## 7. Ceny surowców — także z GUI

```
/gornik ceny            (aliasy: cennik, prices)
```

Skrzynkowy cennik: każdy surowiec to ikona z ceną.

| Akcja | Działanie |
|---|---|
| LPM / PPM na ikonie | +0,10 / −0,10 |
| Shift+LPM / Shift+PPM | +1,00 / −1,00 |
| Środkowy przycisk | usuwa wpis (wraca do `default-price`) |
| „Dodaj trzymany blok” | dodaje cenę dla bloku, który trzymasz (start od `default-price`) |
| „Cena domyślna” | zmiana `default-price` (+0,05 / −0,05, Shift ±0,50) |

Wszystko zapisuje się od razu — bez reloadu. W pliku wygląda to tak:

```yaml
prices:
  default-price: 0.20
  materials:
    STONE: 0.10
    COBBLESTONE: 0.10
    COAL_ORE: 0.90
    IRON_ORE: 2.40
    GOLD_ORE: 3.60
    DIAMOND_ORE: 8.00
    EMERALD_ORE: 6.00
```

---

## 7a. Ustawienia wspólne generatora

```yaml
generator:
  quick-add:            # „szybkie ikony” w GUI (jedno kliknięcie = dodaj rudę)
    - COAL_ORE
    - COPPER_ORE
    - IRON_ORE
    - GOLD_ORE
    - LAPIS_ORE
    - REDSTONE_ORE
    - DIAMOND_ORE
    - EMERALD_ORE
  default-weight: 10    # waga nowej rudy
  auto-fill-on-create: true   # nowa strefa od razu ma gotowy, włączony generator
```

## 8. Kilofy (wypożyczalnia)

```yaml
tools:
  podstawowy:
    name: "&7Kilof podstawowy"
    material: "WOODEN_PICKAXE"
    deposit: 0.0            # kaucja
    penalty: 0.0            # kara za zgubienie
    required-level: 0
    payout-multiplier: 1.0  # mnożnik zarobku
    mining-bonus: 0.0       # dodatkowa wydajność kopania (atrybut, bez świecenia)
  srebrny:
    name: "&fSrebrny kilof"
    material: "IRON_PICKAXE"
    deposit: 100.0
    penalty: 200.0
    required-level: 2
    payout-multiplier: 1.25
    mining-bonus: 2.0
  diax:
    name: "&bDiax"
    material: "DIAMOND_PICKAXE"
    deposit: 300.0
    penalty: 600.0
    required-level: 4
    payout-multiplier: 1.60
    mining-bonus: 4.0
```

Kilofy są niezniszczalne, nie można ich wyrzucić ani schować do skrzyni.

---

## 9. Dźwięk kopania

```yaml
sounds:
  block-mined:
    enabled: true
    name: "BLOCK_AMETHYST_CLUSTER_BREAK"   # albo np. minecraft:block.note_block.pling, nexo:pick
    volume: 0.60
    pitch: 1.30
```

Pusta nazwa = wbudowany, cichy dźwięk kucia.

---

## 10. Poziomy, XP i ulepszenia

```yaml
settings:
  max-level: 5
  xp-per-level: {0: 5, 1: 10, 2: 15, 3: 20, 4: 25}
  xp-per-block: 1          # XP za każdy wykopany blok (naliczane przy wypłacie)
  boss-radius: 8.0         # jak daleko od NPC działa wypłata/oddanie kilofa
  message-cooldown-seconds: 3.0
  check-interval-ticks: 40
  confiscate-on-leave: true     # wyjście z kopalni z kilofem = przepada + kara
  penalty-on-death: true        # śmierć z kilofem = kara
  hologram-auto: true
  zone-kick-target: "npc"       # dokąd wyrzucić intruza: "npc" albo "spawn"
  admin-bypass-zone-lock: true  # czy admin omija blokadę stref (ustaw false, by testować)
```

Ulepszenia (3): `szybkie_kopanie` (pośpiech), `bogata_zyła` (+10%/poz. zarobku),
`szczescie_gornika` (szansa na podwójny zarobek z bloku). Punkt: `+1` za awans poziomu.

---

## 11. Zasady pracy (dla graczy)

1. `/gornik start` — rozpoczęcie pracy u szefa (kilof nie jest jeszcze potrzebny).
2. `/gornik sklep` — **wypożyczenie kilofa dopiero po rozpoczęciu pracy** (kaucja).
3. Kop w strefach — każdy blok: znika, gra dźwięk i dopisuje zarobek.
4. `/gornik koniec` przy NPC — wypłata + zwrot kaucji.
5. `/gornik oddajkilof` — sam zwrot kilofa.
6. `/gornik anuluj` przy szefie = bez kary; poza szefem = kilof przepada i jest kara.
7. `/zakonczprace` — przerwanie bez wypłaty (działa w każdej pracy).

Hologram „Zostało bloków” liczy tylko bloki, które stoją w strefie
**i są surowcem z generatora** (czyli to, co faktycznie da się wykopać).

Blokady: jeden gracz = jeden blok naraz; bloku nie może kopać druga osoba.
Wyjście z serwera = anulowanie pracy **bez kary** i zwrot kaucji.

---

## 12. Diagnostyka

```
/gornik diag        → ile stref wczytanych, Twój poziom, w jakiej strefie stoisz, czy masz wstęp
/gornik strefy      → lista stref z parametrami
/gornik npcs        → NPC i ich strefy
```

Najczęstsze problemy:

| Objaw | Przyczyna |
|---|---|
| „Nie ma przygotowanych stref” | strefa ma 0 bloków (puste zaznaczenie) — zrób `edytujstrefe <id> bloki` |
| Nie mogę kopać | brak `/gornik start`, brak wypożyczonego kilofa, stoisz poza strefą, albo w strefie nie ma włączonego generatora |
| „Kilof wypożyczysz dopiero po rozpoczęciu pracy” | najpierw `/gornik start`, potem `/gornik sklep` |
| Mogę wejść do każdej strefy | masz `miner.admin` + `admin-bypass-zone-lock: true` |
| Brak hologramu | `/gornik hologramy`, sprawdź `hologram-auto` |
| Brak dźwięku | `sounds.block-mined.enabled` i poprawna nazwa dźwięku |
| Bloki nie odrastają | `cooldown`/`reset` w strefie, `odnowstrefe <id>` |
