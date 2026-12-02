# Changelog

Alle nennenswerten Änderungen an der Android-App. Format nach [Keep a Changelog](https://keepachangelog.com/de/1.1.0/), Versionen nach [SemVer](https://semver.org/lang/de/).

Der `versionName` folgt dem Funktionsstand von iOS und Web, weil `minApp` in den Inhalten für alle gilt: Android 0.4.0 stellt dasselbe dar wie iOS und Web 0.4.0. Reine Android-Korrekturen erhöhen die Patch-Version. Inhalte haben eigene Versionen und stehen nicht hier.

## [0.8.2] – 2026-11-30

### Geändert
- Lesbarkeit wie in iOS (packetloss-app #14): größere Schrift, ruhigere Seiten, gleiche Optik auf allen Plattformen.
  - Schriftskala in `Theme.kt` (`TS`, `ui(…)`, `code(…)`): 30/22/17/17/15/13 sp, Mono je Stufe etwas kleiner. Alles in sp, wächst also mit der System-Schriftgröße; nichts Lesbares unter 13 sp. Zeichnungen mit fester Geometrie (Netzplan, Git-Graph, Achsen) nutzen `diagram(…)` mit fester Größe.
  - `faint` nur noch für Dekoration, Text mindestens `muted`.
  - Überschriften in Normalschreibung und Sans statt Mono-Kleinschrift, keine Linien mehr unter Überschriften, mehr Abstand. Tippflächen mindestens 48 dp (Knöpfe, Links, Chips, Pfeile, Schließen).
  - Heute: Titel mit einer Überblickszeile, Karte „Als Nächstes“ mit einem Hauptknopf, darunter „Dein Tag“ als Git-Graph mit höheren Zeilen (wachsen mit der Schrift). Ab der vierten offenen Wiederholung eines Branches fasst eine Zeile den Rest zusammen. Debug-Zeile und Käfer-Menü nur im Demo-Modus.
  - Gedächtnis: drei Kennzahlen (fällig, in Wiederholung, sicher gelernt), kleineres Aktivitätsraster, Konzepte je Abschnitt eingeklappt mit Anzahl und fälligen. Jede Zeile zeigt Titel, Fälligkeit und Balken; Stufe und Übungen nach Antippen. Kurve und Erklärung hinter „Wie funktioniert das?“.
  - Kurse, Abschnitt, Einstellungen, Lektionen und alle Schritttypen (auch 0.7/0.8) auf derselben Skala in Normalschreibung. Die Rückmeldung nach dem Prüfen zeigt den richtigen Antworttext in Sans und wiederholt die gewählte Option nicht.
  - Große Schrift: Kopfzeile bricht in zwei Zeilen um, Kennzahlen stehen untereinander, die Tabbar zeigt nur Symbole, wenn eine Beschriftung nicht mehr passt.
  - Einstellungen: „Debug“ nur im Demo-Modus.
- Tests an die neuen Texte angepasst. Neu: `ScreenshotTest` (Robolectric) fotografiert Heute, Kurse, Abschnitt, Gedächtnis, Einstellungen und eine Lektion hell, dunkel und mit 200 % Schrift, nur mit `PACKETLOSS_SHOTS=<Ordner>`.
- versionName 0.8.2, versionCode 7.

## [0.8.1] – 2026-11-30

### Hinzugefügt
- Ziehen und Ablegen in den interaktiven Schritten, zusätzlich zum Tippen (Tippen, Pfeile und Bildschirmleser bleiben wie bisher):
  - `sort`: Eintrag an eine andere Position ziehen, die anderen rücken.
  - `match`: rechtes Element auf ein linkes ziehen bildet das Paar; bestehende Paare beider Seiten werden gelöst.
  - `fill`: Kachel auf eine Lücke ziehen (überschreibt, Kacheln bleiben mehrfach nutzbar).
  - `sequence`: Nachricht aus dem Vorrat oder dem Diagramm auf einen Platz ziehen, gelegte zurück in den Vorrat. Auf einem belegten Platz tauschen die beiden die Plätze; kommt die gezogene aus dem Vorrat, geht die verdrängte in den Vorrat. Ein freier Platz nimmt die Nachricht wie beim Tippen am Ende der gelegten auf.
  - `buckets`: Kachel aus dem Vorrat oder einer Kategorie in eine Kategorie oder zurück in den Vorrat ziehen.
- Ziehen beginnt mit dem Finger nach kurzem Halten (200 ms), damit Wischen über den Elementen weiter scrollt; mit der Maus sofort ab der Berührungsschwelle. Das Element folgt angehoben mit Schatten, mögliche Ziele sind hervorgehoben, das Ziel unter dem Finger deutlich. Loslassen daneben legt es zurück (ohne Flug bei „Animationen entfernen“). Haptik beim Aufnehmen und Ablegen.
- Gesperrte Elemente (richtig geprüft, feste Nachrichten, gelöster Schritt) lassen sich nicht ziehen. Fehlerzähler, Prüfen und „Lösung zeigen“ bleiben unverändert.
- Tests: Ablage für alle fünf Typen über dieselben Funktionen wie das Tippen; `buckets` und `sort` werden unter Robolectric per Ziehgeste gelöst.

### Geändert
- Lesbarkeit in diesen Schritten: Positionsnummern, Zeilennummern, Sprach-Etikett, Paar-Nummern und Nachrichtentexte mindestens 13 sp und nicht mehr in der blassesten Farbe.
- versionName 0.8.1, versionCode 6.

## [0.8.0] – 2026-11-30

### Hinzugefügt
- Vier neue interaktive Lektionsschritte (Erkunden, nicht bewertet, fallen ab Fortgeschritten beim Überspringen weg):
  - `buckets` (Kategorien): Kacheln antippen und in die passende Kategorie legen; „Prüfen“ lässt richtige mit ✓ fest liegen, falsche gehen mit ✗ und ihrem `why` in den Vorrat zurück. Drei oder vier Kategorien stehen auf schmalen Bildschirmen untereinander.
  - `terminal` (Terminal): dunkles Mini-Terminal (auch im hellen Modus) mit Verlauf; je Aufgabe einen Befehl wählen. Ein falscher Befehl zeigt seine Ausgabe mit ✗ und Begründung und wird gesperrt.
  - `packet` (Paket zerlegen): Kopf eines Pakets als Raster mit Bit-Lineal; Fragen durch Antippen des Felds beantworten. Schmale Felder zeigen ein Kürzel, Bildschirmleser den vollen Namen; mit `hide` erscheinen Beschriftungen erst nach der richtigen Antwort.
  - `sim` (Simulation): Regler mit Rasten und −/+, Messgrößen mit Balken (deutsche Zahlen); Frage per Auswahl oder „Regler auf die richtige Stelle stellen“. Balken animieren kurz, ohne Animation bei „Animationen entfernen“.
- „Lösung zeigen“ nach 2 Fehlversuchen auch bei den vier neuen Typen (bei `terminal` und `packet` je Aufgabe bzw. Frage).
- Ungültige Schritte dieser Typen werden übersprungen wie unbekannte Typen.
- `lang` kennt zusätzlich `ps` (PowerShell) und `cmd` (Windows-Eingabeaufforderung).
- Rundgang: „Kategorien“, „Terminal“, „Paket zerlegen“ und „Simulation“ nach den 0.7-Typen, vor der Abfrage.
- Beispielpaket: vierte Lektion „Netz zum Anfassen“ mit je einem Schritt pro neuem Typ und dem Atom `demo-ttl` (`minApp` 0.8.0).
- Tests: Einsortieren und Prüfen, Terminal-Turns, Paket-Raster und Fragen, Regler und beide Frageformen, Gültigkeit, „Lösung zeigen“, Bedienung unter Robolectric (hell und dunkel).

### Geändert
- versionName 0.8.0, versionCode 5. Inhalte mit den neuen Schritten verlangen `minApp: "0.8.0"`.

## [0.7.0] – 2026-11-30

### Hinzugefügt
- Sechs neue interaktive Lektionsschritte (Erkunden, nicht bewertet, fallen ab Fortgeschritten beim Überspringen weg):
  - `fill` (Code-Lücke): Kacheln in Lücken im Code setzen; „Prüfen“ markiert richtige mit ✓, leert falsche und zeigt ihren Hinweis.
  - `bugline` (Fehler finden): die fehlerhafte Codezeile antippen; danach die korrigierte Zeile („So stimmt es:“).
  - `stepper` (Schritt für Schritt): Code Zeile für Zeile mit Variablentabelle, geänderte Werte hervorgehoben, optional Aufrufstapel; an Fragen den neuen Wert wählen. „Zurück“ blättert.
  - `gitgraph` (Git-Graph): Commit-Graph auf Canvas mit Spuren, Branch-Etiketten und HEAD; Vorhersage per gemischten Optionskarten oder „Ausführen“ (vorher → nachher).
  - `sequence` (Ablaufdiagramm): Nachrichten zwischen Akteuren in die richtige Reihenfolge legen; „Prüfen“ nimmt ab der ersten falschen Position alles zurück.
  - `estimate` (Schätzen): Regler mit −/+ auf linearer oder logarithmischer Skala, Rasten auf `step` bzw. 2 gültige Ziffern, Toleranz absolut oder als Faktor; „Zu hoch“/„Zu niedrig“. Erneutes Prüfen ohne Verschieben zählt nicht als Fehlversuch; liegt die gerastete Antwort nicht im Toleranzfenster, wird der Schritt übersprungen.
- Bei diesen sechs erscheint nach 2 falschen Prüfungen „Lösung zeigen“ neben „Prüfen“ (bei `stepper` je Frame im Fragefeld).
- Ungültige Schritte dieser Typen werden übersprungen wie unbekannte Typen.
- Rundgang: die sechs Typen mit eigenen Etiketten vor der Abfrage.
- Beispielpaket: dritte Lektion „Code, Git und Abläufe“ mit je einem Schritt pro neuem Typ (`minApp` 0.7.0).
- Tests: Lückenprüfung, Fehlerzeile, Frames, Git-Spuren, Rückgabe beim Ablaufdiagramm, Rasten und Toleranz, Gültigkeit, „Lösung zeigen“, Bedienung unter Robolectric (hell und dunkel).
- Demo-Modus: Einstellungen → „Schritttypen ansehen“ startet einen Rundgang mit je einem echten Beispiel pro Schritttyp, einzeln oder alle nacheinander. Jeder Schritt lässt sich überspringen; Antworten ändern den Lernstand nicht.

### Geändert
- versionName 0.7.0, versionCode 4. Inhalte mit den neuen Schritten verlangen `minApp: "0.7.0"`.
- `min`, `max` und `start` in Schritten sind Zahlen mit Nachkommastellen (für `estimate`); `subnet` und `explore.doubling` verhalten sich wie bisher.

## [0.6.0] – 2026-11-30

### Geändert
- Einstufungsfragen am Anfang einer Lektion mischen ihre Antworten wie jede andere Frage. Vorher stand die richtige Antwort meist oben, und wer immer die erste tippte, konnte ab Fortgeschritten das Entdecken überspringen.

### Hinzugefügt
- Bild `node` (neutraler Knoten) für Graphen und Aufrufbäume in Netzplänen (`topology`, `trace`); Kantengewichte stehen in `links[].label`. Ältere Apps zeigen dort „?“.

## [0.5.0] – 2026-11-29

### Hinzugefügt
- Vier neue interaktive Lektionsschritte (Erkunden, nicht bewertet, fallen ab Fortgeschritten beim Überspringen weg):
  - `sort`: Einträge antippen und mit Pfeilen in die richtige Reihenfolge bringen, „Prüfen“ markiert falsche Positionen.
  - `match`: links und rechts antippen, um Paare zu bilden; „Prüfen“ löst falsche Paare.
  - `subnet`: Subnetz-Rechner mit Regler und +/−, Maske, 32-Bit-Balken, Netz- und Broadcast-Adresse, erste und letzte Adresse, nutzbare Adressen; optional eine Frage nach dem richtigen Präfix.
  - `trace`: einem Paket im Netzplan Station für Station folgen (Darstellung wie `topology`), mit Fragen „wohin als Nächstes?“ an einzelnen Stationen.
- Unvollständige Schritte dieser Typen werden übersprungen wie unbekannte Typen.
- Tests: Subnetz-Rechnung für /8 bis /30, Session-Verhalten der neuen Schritte, Rauchtest der Oberfläche.
- Demo-Modus (Einstellungen → Lernen): unbegrenzt neue Lektionen, zum Ausprobieren und Vorführen.
- Tagesbudget und Demo-Modus werden pro Gerät gespeichert (`state.json`, Feld `device`), nicht in der Sicherungsdatei; deren Format bleibt unverändert.

### Geändert
- versionName 0.5.0, versionCode 2. Inhalte, die die neuen Schritte nutzen, verlangen `minApp: "0.5.0"`.
- `items` und `ask` in Schritten sind allgemeiner gefasst (für `sort` bzw. `subnet`); bei `name` und `topology` gelten die bisherigen Pflichtfelder weiter.
- Tagesbudget für neue Atome statt „eine Lektion pro Abschnitt und Tag“: keine Sperre „ab morgen frei“ mehr. Überschreitet eine neue Lektion das Budget (Standard 12, einstellbar 6/12/20/30 unter Einstellungen → Lernen), kommt vorher der Hinweis „Für heute hast du genug Neues“ mit „Trotzdem weiter“, „Wiederholen“ und „Später“. Auf Heute steht „Neu heute n/Budget“, betroffene Einträge tragen die Notiz „Tagesbudget erreicht“. Als neu zählt ein Atom nur, wenn sein allererstes Ereignis ein `grade` von heute ist; per Einstufung eingetragene Atome zählen nie. Lektionen bleiben in der Kursansicht der Reihe nach.

## [0.4.0] – 2026-11-29

Erste Android-Version (App-Version 0.1, nur lokal), Port der Webversion bzw. iOS-App 0.4.0.

### Hinzugefügt
- Tabs Heute (Git-Graph), Kurse (Lernpfade als Kacheln, Abschnitte, Lektions-Schiene), Gedächtnis (Aktivität, Vergessenskurve, Stufen) und Einstellungen.
- Sessions mit allen Schritttypen: Einstufungsfrage, Angebot aus der Kurs-Einstufung, Karten suchen (gemischt und sortiert), Verdoppeln, Benennen, Netzplan mit Antippen und Frage, Vorhersage, Abfrage (Auswahl und Lückensatz), Kurs-Einstufung.
- Scheduler und Regeln wie in iOS und Web: R = 0,9^(t/S), nur der erste Versuch zählt, Wiederholung in anderer Variante, eine Lektion pro Tag, Streak und Tagesziel.
- Inhalte im Format 2 aus mehreren Quellen in den Assets, mit Add-ons (pro Gerät einschaltbar), Problemprüfung, Bereinigung der Voraussetzungen und `minApp`.
- Lernstand als Event-Log (nur anhängen) plus AppState in Dateien, atomar geschrieben, versioniertes Ablageformat.
- Export und Import als JSON-Datei über das Storage Access Framework, im selben Format wie die Webversion.
- Debug: Tag vorspulen, Zurücksetzen.
- Hell und dunkel nach System, IBM Plex, Geräte-Piktogramme und Illustrationen als Compose-Canvas, Adaptive Icon.
- Zurück-Taste navigiert innerhalb der App.
- `tools/sync-content.sh` für private Quellen aus `content-sources/`.
- JVM-Tests für Inhalte, Scheduler, Engine, Session und Ablage, dazu ein Rauchtest der Oberfläche mit Robolectric; mit privaten Inhalten wird jede Lektion durchgespielt.
- CI: Tests und Debug-APK mit dem Beispielpaket, APK als Artefakt.

### Geändert
- „Entdecken überspringen“ gibt es nur noch außerhalb von Basic: In Abschnitten mit `level` „Basic“ bieten weder die richtige Einstufungsfrage noch die Kurs-Einstufung das Überspringen an, alle Schritte laufen. Ab Fortgeschritten wie in iOS und Web.

### Anders als in iOS
- Start ohne Beispieldaten: 0 XP, kein Streak, keine fertigen Abschnitte.
- Kein Inhalts-Download und kein iCloud-Sync.
