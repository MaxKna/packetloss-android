# Changelog

Alle nennenswerten Änderungen an der Android-App. Format nach [Keep a Changelog](https://keepachangelog.com/de/1.1.0/), Versionen nach [SemVer](https://semver.org/lang/de/).

Der `versionName` folgt dem Funktionsstand von iOS und Web, weil `minApp` in den Inhalten für alle gilt: Android 0.4.0 stellt dasselbe dar wie iOS und Web 0.4.0. Reine Android-Korrekturen erhöhen die Patch-Version. Inhalte haben eigene Versionen und stehen nicht hier.

## [Unveröffentlicht]

### Hinzugefügt
- Demo-Modus: Einstellungen → „Schritttypen ansehen“ startet einen Rundgang mit je einem echten Beispiel pro Schritttyp, einzeln oder alle nacheinander. Jeder Schritt lässt sich überspringen; Antworten ändern den Lernstand nicht.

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
