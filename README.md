# Packet Loss für Android

Android-App (Kotlin, Jetpack Compose) der Lern-App Packet Loss. Gegenstück zur iOS-App in [MaxKna/packetloss-app](https://github.com/MaxKna/packetloss-app), dieselben Inhalte und dieselben Regeln.

## Stand

Im Aufbau. Erste Version: **nur lokal**, ohne Sync und ohne Download.

## Plan für 0.1

- **Inhalte** wie in der iOS-App: Quellen unter `app/src/main/assets/content/<quelle>/` (Manifest plus ein Paket pro Abschnitt), zusammengesetzt nach denselben Regeln wie `Content.swift`. Format: `docs/inhaltsformat.md` im App-Repo. Eingecheckt ist nur das Beispielpaket `sample`; private Inhalte kommen per `tools/sync-content.sh` aus `content-sources/`.
- **Lernstand** als Event-Log, an das nur angehängt wird (lokal, SQLite). Engine und Scheduler 1:1 aus `Engine.swift`: R = 0.9^(t/S), fällig ab t ≥ round(S), richtig S × 2,5, falsch S × 0,3 (mind. 1), neu S = 2 / 5 / 1, „bekannt“ S = 7.
- **Session** aus `SessionModel.swift`: check, name, topology, predict, quiz; explore.cardSearch und explore.doubling. Unbekannte Schritttypen werden übersprungen.
- **UI**: Tabs Heute, Kurse, Gedächtnis, Einstellungen, Session-Bildschirm, Theme mit IBM Plex.
- **Tests**: Engine, Scheduler und Laden der Inhalte als JVM-Unit-Tests.

Später: Download mit sha256 und Ed25519-Signatur (wie `ContentUpdater.swift`), Sync über einen eigenen Dienst.
