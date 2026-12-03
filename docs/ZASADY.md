# Zasady pracy nad pluginem SkyRiseJobs

Obowiązują dla KAŻDEJ zmiany w tym projekcie.

1. **Zmieniam tylko pliki niezbędne** do danej funkcji lub naprawy błędu.
   Żadnych przy okazji refactoringów, porządków ani „ulepszeń” w kodzie, którego zmiana nie dotyczy.

2. **Nie ingeruję w działające systemy.**
   Jeśli coś działa — nie ruszam. Zmiany tylko tam, gdzie jest realny problem albo nowa funkcja.

3. **Podnoszę wersję pluginu** (`pom.xml` → `version`, stąd trafia do `plugin.yml`).
   Każda zmiana = nowa wersja patch (1.0.1 → 1.0.2 → …).
   `config-version` w plikach konfiguracyjnych podnoszę **osobno i tylko wtedy**,
   gdy zmienia się struktura/domyślne wartości kluczy i potrzebna jest migracja.

4. **Buduję jeden aktualny `SkyRiseJobs.jar`.**
   Wynik zawsze ląduje w `release/SkyRiseJobs.jar` (tylko ten plik idzie na serwer).
   Katalog `target/` po budowie jest usuwany.

## Polecenia

Budowa (JDK 21 + Maven 3.9.9 w /tmp/skyrise-tools):

```bash
cd /home/user/SkyRiseJobs
export JAVA_HOME=$(ls -d /tmp/skyrise-tools/jdk-*)
export PATH=$JAVA_HOME/bin:/tmp/skyrise-tools/apache-maven-3.9.9/bin:$PATH
mvn -q -DskipTests package
mkdir -p release && cp target/SkyRiseJobs.jar release/SkyRiseJobs.jar && rm -rf target
```

## Uwagi
- `/home/user/WERSJA_STARA` — kopia zapasowa, **nie ruszamy**.
- Przeładowywanie na serwerze: pełny restart albo `/srjobs reload` (nie PlugManX).
