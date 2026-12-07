# Changelog - RHZ2026-Band-Planer

Alle wesentlichen Änderungen an diesem Projekt werden in dieser Datei dokumentiert.

---

## [1.3.0-beta.2] - 02.12.2026 (Aktualisiert / Gerätetests A–H bestanden)

### 🚀 Vollständige Verifizierung auf physischer Hardware (Pixel 10 Pro, Android 17, API 37)

Alle Gerätetests **A bis H** wurden erfolgreich auf dem physischen Testgerät durchgeführt und nachgewiesen:
1. **Echte Zustellung (Test A):** Von Nutzer visuell bestätigt (Push-Benachrichtigung zur Testband).
2. **Vorlaufzeit & Wecker aus (Test B & C):** Dynamische Vorlaufzeit-Anpassungen (5/10 min) und Stornierung bei `-1` im AlarmManager verifiziert.
3. **Kanal & Sperrursachen (Test D & E):** Kanalsperre (`rockharz_alerts`), UI-Warnbanner, Direktlink „Freigeben“ und Ursachenwechsel geprüft.
4. **Exakte Alarme & showIntent (Test F & G):** Inexakter Ersatzalarm bei entzogenen Rechten (`exact_alarm_permission_revoked`), automatische Neugenehmigung sowie Kachel-Öffnung per `showIntent` verifiziert.
5. **Geräteneustart (Test H):** Nach echtem Geräteneustart am 07.12.2026 stellte `BootReceiver` den exakten Alarm (`window=0`, `AlarmClock`, `showIntent`) vollautomatisch **vor jedem App-Start** im System-`AlarmManager` wieder her.

### 🛠️ Technische Verbesserungen & Zuverlässigkeit
- **Beobachtbare Trennung der Berechtigungszustände (`MainActivity.kt`):** Getrennte Compose-States für App-Berechtigung, Kanalsperre und exakte Alarme.
- **Build-Varianten-Isolierung (`TestEventProvider`):** Striktes Trennen von Debug- und Release-Quellsets.
- **Unit-Tests:** 16 von 16 Unit-Tests (`AlarmSchedulerTest`, `ExampleUnitTest`) bestanden.

---

## [1.3.0-beta.1] - 02.12.2026

### 🚀 Testversion zur externen Codeprüfung (Git-Tag: `v1.3.0-beta.1`, `versionCode: 13`)

Entkoppelte Alarmplanung, BootReceiver, feste Festivalzeitzone `Europe/Berlin` und Korrektur der Favoritenanzeige bei Filtern (11 Unit-Tests gesamt: 10 in `AlarmSchedulerTest.kt`, 1 in `ExampleUnitTest.kt`).
