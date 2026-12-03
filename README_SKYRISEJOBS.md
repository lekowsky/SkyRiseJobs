# SkyRiseJobs - szkielet modularnego pluginu prac

## Co zostało zauważone w repo `sunlight`

Repo zawiera plugin pracy `WindowCleaning` / `mycie okien` z klasami typowymi dla pojedynczej pracy:

- główna klasa pluginu inicjalizująca managerów,
- manager konfiguracji, danych, poziomów, umiejętności, GUI, NPC, particle i logiki pracy,
- listener GUI, NPC, ochrony itemów, regionów i samej pracy,
- system sesji pracy,
- item builder i proste kolorowanie wiadomości.

Największy problem przy rozbudowie o kolejne prace: kod core i kod konkretnej pracy są połączone w jednym module. Przy następnych pracach powtarzałyby się klasy typu GUI, storage, skill manager, prefix wiadomości, command helper itd. Dlatego nowy szkielet rozdziela:

- `core` - kod współdzielony przez wszystkie prace,
- `features` - kod konkretnych prac.

## Nowa struktura

```text
src/main/java/pl/skyrise/jobs
├── SkyRiseJobsPlugin.java
├── commands
│   └── SkyRiseJobsCommand.java
├── core
│   ├── config
│   ├── economy
│   ├── gui
│   ├── jobs
│   ├── messages
│   ├── skills
│   ├── storage
│   └── util
└── features
    └── windowcleaning
        └── WindowCleaningFeature.java
```

## Folder config per praca

Wymagana struktura została przygotowana tak, żeby dane każdej pracy były osobno:

```text
plugins/SkyRiseJobs/config/<job-id>/config.yml
plugins/SkyRiseJobs/config/<job-id>/data.yml
```

Przykład dla pracy `window_cleaning`:

```text
plugins/SkyRiseJobs/config/window_cleaning/config.yml
plugins/SkyRiseJobs/config/window_cleaning/data.yml
```

Domyślny config tej pracy jest w zasobach:

```text
src/main/resources/jobs/window_cleaning/config.yml
```

Przy pierwszym uruchomieniu zostanie skopiowany do folderu pluginu.

## Prefix wiadomości

Wszystkie wiadomości core przechodzą przez `MessageService`.

Domyślny prefix:

```yaml
messages:
  prefix: "#fcba03&lPraca &7» &f"
  success-color: "&a"
  warning-color: "&c"
  accent-color: "#03dffc"
```

Zasady:

- zwykły tekst: biały po prefixie,
- sukces / dodawanie: zielony,
- ostrzeżenia: czerwony,
- kolor wstawkowy / akcent: `#03dffc`.

Obsługiwane są kolory `&a`, `&c`, itd. oraz HEX w formacie `#RRGGBB`.

## Jak dodać nową pracę

1. Utwórz pakiet:

```text
src/main/java/pl/skyrise/jobs/features/<nazwa_pracy>
```

2. Dodaj klasę implementującą `JobFeature`:

```java
public final class MinerFeature implements JobFeature {
    public String id() { return "miner"; }
    public String displayName() { return "Górnik"; }
}
```

3. Dodaj domyślny config:

```text
src/main/resources/jobs/miner/config.yml
```

4. Zarejestruj feature w `SkyRiseJobsPlugin#registerFeatures()`:

```java
jobRegistry.register(new MinerFeature());
```

5. Korzystaj z core:

```java
context.plugin().messages().sendSuccess(player, "Rozpoczęto pracę.");
context.plugin().guis().open(player, gui);
context.plugin().skills().upgrade(player, id(), "speed", playerLevel);
context.plugin().storage().data(id());
```

## Komendy

```text
/skyrisejobs reload
/skyrisejobs list
/skyrisejobs enable <moduł>
/skyrisejobs disable <moduł>

/windowcleaning setboss
/windowcleaning setelevatorup
/windowcleaning setelevatordown
/windowcleaning setplatform
/windowcleaning setplatform2
/windowcleaning wand
/windowcleaning setregion
```

Aliasy pracy mycia okien:

```text
/mycieokien
/mycie
```

Aliasy:

```text
/srjobs
/jobsadmin
```

## Build

Projekt został skompilowany lokalnie przy użyciu JDK 21 i Maven. Gotowy plik znajduje się tutaj:

```text
release/SkyRiseJobs.jar
```

Projekt ma przygotowany `pom.xml` pod Paper API 1.21.4 i VaultAPI.
