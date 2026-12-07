# Changelog - RHZ Band Planer

Alle wesentlichen Änderungen an diesem Projekt werden in dieser Datei dokumentiert.

---

## [1.4.0-alpha.2] - 07.12.2026 (Phase 01: Datenmodell und stabile IDs)

### 🚀 Parallele Datenmodelle, ID-Strategie & Validator

1. **Versionserhöhung:**
   - Versionsanhebung auf `1.4.0-alpha.2` (`versionCode = 16`).
2. **Implementierung der neuen Datenmodelle (`DynamicFestivalModels.kt`):**
   - `Band`: Zeitlose Entität mit Stammdaten, Herkunft (ISO-2 Code), Gründungsjahr, Subgenres, Beschreibungen, Trivia, Spotify-Links, Bildmedien und Quellenangaben.
   - `FestivalEvent`: Zeit- und jahresgebundene Veranstaltung (Konzert/Autogramm, nullable Start/Endzeiten bei unvollständiger Running Order, Status und Ersatzband-Referenz).
   - `FestivalYearData`: Festivaljahr mit Programmschema (2026 Archiv, 2027 Aktuell, 2028+ Dynamisch).
   - `BandImage`, `LicenseInfo`, `DataSourceRef`: Medien- & Quellzuordnungen für Lizenzen und Urheberrechte.
   - `ThemePreset`, `ColorSet`, `UserThemeSettings`: Entkoppelter Farbset-Speicher für das Theme-System.
   - `ChangeLogEntry`: Änderungsverfolgung für Feeds.
3. **Stabile ID-Strategie & Registratur (`AlarmIdRegistry.kt`, `StableIdGenerator.kt`):**
   - Slugifizierte Band-IDs (`band_heavysaurus`) und jahresbezogene Event-IDs (`evt_rhz_2026_band_heavysaurus_live_1`).
   - Disambiguierung bei gleichnamigen Bands (z. B. `band_custom_uk`).
   - Kollisionssichere ID-Registratur (`AlarmIdRegistry`) mit automatischer Kollisionserkennung und Persistenz.
   - Data-URIs (`app://rhz/event/$eventId`) und Notification-Tags zur eindeutigen PendingIntent-Identität.
4. **Datenvalidator (`FestivalDataValidator.kt`):**
   - UI-unabhängige Prüfung auf doppelte IDs, fehlende Bandreferenzen, ungültige Zeitfenster, Ersatzband-Verweise und Zyklen.
5. **Favoriten-Migration (`FavoritesMigrationHelper.kt`):**
   - Zuordnungsmatrix zur verlustfreien Abbildung aller 96 realen 2026er Alt-IDs (`"1".."56"`, `"sig_1".."sig_40"`) auf die neuen Event-IDs.
6. **Automatisierte Unit-Tests (`FestivalDataModelTest.kt`):**
   - 18 Unit-Tests für ID-Kollisionsprüfung, Migration, Validierung und JSON-Parsing hinzugefügt (**insgesamt 32 Unit-Tests passed**).
   - Verifikation von Debug-Build (`assembleDebug`) und Release-Build (`assembleRelease`).

---

## [1.4.0-alpha.1] - 07.12.2026 (Phase 00: Projektvorbereitung)

### 🚀 Entwicklungsauftakt: Multi-Year & Dynamische Datenversorgung

Projektvorbereitung und Architekturgrundlagen für die Transformation der App zu einem jahresübergreifenden Festivalplaner:

1. **Versionserhöhung & Branching:**
   - Neuer Entwicklungs-Branch `feature/festival-years-dynamic-data`.
   - Versionsanhebung auf `1.4.0-alpha.1` (`versionCode = 15`).
2. **Architektur- & Vorgabendokumentation (`docs/`):**
   - `ANFORDERUNGEN.md`, `ENTWICKLUNGSFAHRPLAN.md`, `DATENARCHITEKTUR.md`, `ENTWICKLUNGSSTATUS.md`, `TESTPLAN.md`.

---

## [1.3.0-beta.2] - 02.12.2026 (Gerätetests A–H bestanden)

### 🚀 Vollständige Verifizierung auf physischer Hardware (Pixel 10 Pro, Android 17, API 37)

Alle Gerätetests **A bis H** wurden erfolgreich auf dem physischen Testgerät durchgeführt und nachgewiesen (inkl. echtem Geräteneustart und automatischer `BootReceiver`-Wiederherstellung des exakten Alarms).

---

## [1.3.0-beta.1] - 02.12.2026

### 🚀 Testversion zur externen Codeprüfung (Git-Tag: `v1.3.0-beta.1`, `versionCode: 13`)

Entkoppelte Alarmplanung, BootReceiver, feste Festivalzeitzone `Europe/Berlin` und Korrektur der Favoritenanzeige bei Filtern (11 Unit-Tests gesamt).
