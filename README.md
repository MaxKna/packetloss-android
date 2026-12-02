# Packet Loss für Android

Android-App (Kotlin, Jetpack Compose) der Lern-App **Packet Loss**. Gegenstück zur iOS-App in [MaxKna/packetloss-app](https://github.com/MaxKna/packetloss-app) und zur Webversion in [MaxKna/packetloss-web](https://github.com/MaxKna/packetloss-web): dieselben Inhalte, derselbe Scheduler, dieselben Regeln.

Aktueller Stand: versionName **0.8.2** (siehe [Versionen](#versionen)), **nur lokal**, ohne Sync und ohne Download.

- Kotlin, Jetpack Compose (Material 3 nur als Unterbau, Optik nach `Theme.swift`: eigene Farben hell/dunkel, IBM Plex Sans und Mono).
- minSdk 26, target/compileSdk 35, AGP 9.5, Kotlin 2.4, Gradle 9.9 (Wrapper im Repo), JDK 17 oder neuer zum Bauen (getestet mit 21).
- Lernstand als Event-Log in Dateien im App-Speicher, Export und Import als JSON-Datei.

## Bauen

```bash
./gradlew testDebugUnitTest      # JVM-Tests: Scheduler, Engine, Inhalte, Session, Rauchtest der Oberfläche (Robolectric)
./gradlew assembleDebug          # → app/build/outputs/apk/debug/app-debug.apk
./gradlew lintDebug              # optional
PACKETLOSS_SHOTS=/tmp/shots ./gradlew testDebugUnitTest --tests '*ScreenshotTest*'   # Screenshots (hell, dunkel, 200 % Schrift)
```

`ANDROID_HOME` muss auf ein SDK mit `platforms;android-35` und `build-tools;35.0.0` zeigen (oder `local.properties` mit `sdk.dir`).

Speicher: `gradle.properties` begrenzt Gradle auf 2 GB Heap, den Kotlin-Daemon auf 1 GB, zwei Worker und schaltet den Gradle-Daemon ab. Die Tests laufen mit höchstens 1,5 GB. Ein kompletter Build mit Tests braucht so rund 2 GB zusätzlich.

AndroidX ist bewusst auf Stände festgelegt, die mit compileSdk 35 auskommen (Compose BOM 2025.06.01, core 1.16, activity 1.10). Neuere verlangen compileSdk 36.

## Aufbau

| Ordner | Inhalt |
|---|---|
| `kernel/Content.kt` | Inhaltsformat 2 lesen (kotlinx.serialization), Quellen zusammensetzen, Add-ons einfügen, Problemprüfung, `minApp` (Port von `Content.swift`) |
| `kernel/Engine.kt` | Event-Replay, Scheduler, Stufen, Streak, XP, Heute-Plan, Lektionsfreigabe, Navigation (Port von `Engine.swift`) |
| `kernel/Session.kt` | Lektion, Wiederholung, Kurs-Einstufung (Port von `SessionModel.swift`) |
| `kernel/Store.kt` | Ereignisse und AppState, Dateiablage, Sicherung |
| `kernel/Palette.kt` | Farben hell/dunkel aus `Theme.swift` |
| `ui/` | Tabs Heute (Git-Graph), Kurse, Gedächtnis, Einstellungen, Session, Netzplan, Geräte-Piktogramme und Illustrationen (Compose-Canvas, dieselben Pfade wie im Web-Port) |
| `app/src/main/assets/content/` | Inhalte, die ins APK kommen. Eingecheckt ist nur `sample/`. |
| `tools/sync-content.sh` | private Quellen aus `content-sources/` in die Assets kopieren |

Der Kernel (`kernel/`) hängt nicht von Android ab und wird als reiner JVM-Code getestet. Die Testfälle folgen denen des Web-Ports.

### Schritttypen

`check`, `predict`, `quiz` (Abfrage), `explore.cardSearch`, `explore.doubling`, `name`, `topology` und seit 0.5.0 die interaktiven Erkunden-Schritte `sort` (Reihenfolge), `match` (Zuordnen), `subnet` (Subnetz-Rechner) und `trace` (Paketweg im Netzplan), siehe `spec-schritttypen-0.5.md` bzw. `docs/inhaltsformat.md` im App-Repo. Sie werden nicht bewertet, sind erst nach dem Lösen „bereit“ und fallen ab Fortgeschritten beim Überspringen weg. Unbekannte oder unvollständige Schritte überspringt die App.

### Scheduler und Regeln

Wie in iOS und Web:

- R = 0,9^(t/S). Ein Atom ist fällig ab t ≥ round(S).
- Richtig: S × 2,5. Falsch: S × 0,3, mindestens 1.
- Neue Atome: richtig S = 2, nach „Entdecken überspringen“ S = 5, falsch S = 1. Einstufung „bekannt“: S = 7 (Stufe 3).
- Bewertet wird nur der erste Versuch. Falsche Antworten kommen in derselben Session in einer anderen Variante wieder.
- Der Streak zählt, sobald keine Wiederholung mehr fällig ist.
- **Tagesbudget für neue Atome** (statt „eine Lektion pro Abschnitt und Tag“, gleich in iOS und Web): Lektionen sind nie gesperrt, nur Lektionen ohne Inhalt bleiben zu. „Neu heute“ zählt ein Atom nur, wenn sein allererstes Ereignis (grade, known oder seed; nach Tag, dann Zeit) ein `grade` von heute ist; per Einstufung eingetragene Atome zählen also nie als neu. In der Kursansicht bleiben Lektionen der Reihe nach (nur die nächste offene ist startbar, gelernte zum Üben). Würde eine noch nicht gelernte Lektion das Budget überschreiten (und heute ist schon etwas Neues dazugekommen), erscheint vor dem Start der Hinweis „Für heute hast du genug Neues“ mit „Trotzdem weiter“, „Wiederholen“ (wenn fällige da sind) und „Später“. Auf Heute steht dann am Eintrag „Tagesbudget erreicht“; er bleibt antippbar. Üben gelernter Lektionen zeigt nie einen Hinweis. Budget unter Einstellungen → Lernen: 6, 12 (Standard), 20, 30. Anzeige auf Heute: „Neu heute n/Budget“.
- **Demo-Modus** (Einstellungen → Lernen, Standard aus): kein Budget, nie ein Hinweis. Sonst ändert sich nichts.
- **Neu gegenüber iOS/Web:** „Entdecken überspringen“ gibt es nur außerhalb von Basic. In Abschnitten mit `level` „Basic“ bietet weder die richtige Einstufungsfrage (`check`) noch das Angebot aus der Kurs-Einstufung (`offer`) das Überspringen an; dort laufen immer alle Schritte (der `offer`-Schritt entfällt ganz).

### Lernstand

Im App-Speicher unter `files/learning/`:

- `events.jsonl`: Event-Log (`grade`, `known`, `lesson`; `seed` wird gelesen, aber nie angelegt), ein Ereignis pro Zeile, wird nur angehängt und mit `fsync` geschrieben. Eine beim Absturz abgebrochene letzte Zeile wird beim Lesen übersprungen. Felder wie `ReviewEvent` (Schema 2).
- `state.json`: `{"schema": 1, "state": {…}, "addons": […], "device": {"budget": 12, "demo": false}}`, atomar über eine temporäre Datei und `rename`. `state` hat dieselben Felder wie in der Webversion; `addons` (eingeschaltete Add-ons) und `device` (Tagesbudget, Demo-Modus) gelten nur für dieses Gerät, gehen nicht in die Sicherungsdatei und bleiben beim Zurücksetzen erhalten.
- Start ohne Beispieldaten: 0 XP, kein Streak, keine Abschnitte. Der Lernstand pro Atom wird beim Start aus dem Log berechnet.
- Die Android-Sicherung (Auto Backup, Gerätewechsel) nimmt `files/learning/` mit.

**Sicherung als Datei** (Einstellungen → Sicherung, über das Storage Access Framework): Export als `packetloss-sicherung-<datum>.json`, Import ersetzt den Lernstand nach Rückfrage. Das Format ist dasselbe wie in der Webversion (`"format": "packetloss-backup", "version": 1`, `state`, `events`, `addons`). Sicherungen lassen sich also zwischen Web und Android in beide Richtungen übertragen.

**Debug:** Einstellungen → Debug und das Käfer-Menü oben rechts: „Tag vorspulen“ und „Zurücksetzen“ (Add-ons bleiben eingeschaltet).

## Inhalte

- Die App liest beim Start alle Ordner unter `assets/content/` als Quellen (je eine `manifest.json` plus ein Paket pro Abschnitt) und setzt sie nach denselben Regeln wie `Content.swift` zusammen: Quellen mit Lernpfaden zuerst, das Beispielpaket nur, wenn sonst keine Lernpfade da sind. Passt eine Quelle nicht (doppelte IDs, fehlende Abschnitte oder Atome, Abschnitt ohne Pfad, `minApp` zu neu, unbekanntes Format), fällt sie als Ganzes weg; die Einstellungen nennen den Grund.
- Unbekannte Felder werden ignoriert, unbekannte Schritttypen übersprungen. Voraussetzungen aus nicht geladenen Quellen entfallen.
- `minApp` wird gegen `versionName` geprüft.
- Add-ons werden pro Gerät in den Einstellungen eingeschaltet und erscheinen dann im ergänzten Lernpfad.
- Kein Download- oder Update-Mechanismus: neue Inhalte kommen mit der nächsten APK.

### Private Quellen

Eingecheckt ist nur `app/src/main/assets/content/sample`. Private Quellen liegen in `content-sources/` (von Git ausgenommen), etwa:

```bash
git clone git@github.com:MaxKna/packetloss-content.git content-sources/core
git clone git@github.com:MaxKna/packetloss-addon-radiologie.git content-sources/radiologie
# oder ohne Git-Verlauf:
#   mkdir -p content-sources/core && git -C ../packetloss-content archive main content | tar -x -C content-sources/core
tools/sync-content.sh          # kopiert content-sources/*/content nach app/src/main/assets/content/<id>
tools/sync-content.sh --clean  # nur noch das Beispielpaket
```

Das Skript (braucht `python3`) prüft Kennung, Version und Paketdateien wie die Gegenstücke in iOS und Web und tauscht erst, wenn alles passt. Die gesyncten Ordner unter `assets/content/` sind von Git ausgenommen; ein APK mit privaten Inhalten gehört nicht nach GitHub.

Liegen private Quellen in `content-sources/`, prüfen die Tests zusätzlich, dass alle ohne Ablehnung laden, und spielen jede Lektion über das Session-Modell und über die Oberfläche (Robolectric) durch. In der CI wird nur mit dem Beispielpaket gebaut.

## Aufs Handy

Die Debug-APK ist mit dem Debug-Schlüssel signiert und lässt sich direkt installieren.

- **Per USB:** Entwickleroptionen und USB-Debugging am Handy einschalten, dann
  ```bash
  adb install -r app/build/outputs/apk/debug/app-debug.apk
  ```
- **Als Datei:** die APK aufs Handy bringen (Nextcloud, Mail, USB), im Dateimanager antippen und „Installation aus unbekannten Quellen“ für diese App erlauben.
- Die CI legt bei jedem Lauf eine Debug-APK (nur mit Beispielinhalt) als Artefakt `packetloss-debug-apk` ab.

Ein Update mit neuer APK behält den Lernstand, solange dieselbe Signatur verwendet wird. APKs von verschiedenen Rechnern haben verschiedene Debug-Schlüssel: dann erst deinstallieren (Lernstand vorher exportieren).

## Bewusste Abweichungen von der iOS-App

- **Startzustand:** keine Beispieldaten (wie im Web). iOS startet mit 340 XP, Streak 4 und vorbelegten Erinnerungen.
- **Speicher:** Dateien im App-Speicher statt SwiftData/CloudKit, kein Sync zwischen Geräten. Dafür Export und Import als Datei, kompatibel zur Webversion, und die Android-Sicherung.
- **Inhalte:** kein Download, keine sha256-/Ed25519-Prüfung, keine Update-Anzeige; Inhalte kommen mit der APK. Logos aus dem Asset-Katalog gibt es nicht, Add-ons zeigen ihren Schriftzug.
- **Überspringen:** in Basic-Abschnitten nicht angeboten (siehe oben; iOS und Web bieten es überall an).
- **Kurs-Einstufung:** die Ergebnisseite nennt den eingestuften Abschnitt (iOS bezieht sie fest auf O-Klassen), wie im Web.
- **Bedienung:** Zurück-Taste bzw. -Geste navigiert in der App (Session schließen, im Tab Kurse eine Ebene hoch, sonst zu Heute). Keine Haptik. SF Symbols sind durch eigene Linien-Symbole ersetzt, die Vergessenskurve ist ein Canvas statt Swift Charts. Hell/dunkel folgt dem System.
- **Karten-Spiel:** verlangt ein Schritt mehr verschiedene Zahlen, als der Bereich hergibt, nimmt die App so viele wie möglich (iOS hinge in einer Endlosschleife), wie im Web.

## Versionen

`versionName` folgt der Versionsreihe von iOS und Web (derzeit 0.8.2), weil `minApp` in den Inhalten dagegen geprüft wird: 0.5.0 kann alles darstellen, was iOS und Web 0.5.0 darstellen. `versionCode` zählt pro veröffentlichter APK hoch. Änderungen stehen in [CHANGELOG.md](CHANGELOG.md).

Später: Download mit sha256 und Ed25519-Signatur (wie `ContentUpdater.swift`), Sync über einen eigenen Dienst, Release-Signatur.

## Schrift und Icon

IBM Plex Sans und IBM Plex Mono (`app/src/main/res/font/`), Lizenz SIL Open Font License 1.1, siehe `app/src/main/assets/OFL.txt`. Das App-Icon ist ein Adaptive Icon nach `Branding/icon-*.svg` aus dem App-Repo (mit Variante für dunkel und themenfarbigem Symbol).
