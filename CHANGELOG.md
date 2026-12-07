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
3. **Stabile ID-Strategie & CRC32-Hashes (`StableIdGenerator.kt`):**
   - Slugifizierte Band-IDs (`band_heavysaurus`) und jahresbezogene Event-IDs (`evt_rhz_2026_band_heavysaurus_live_1`).
   - Disambiguierung bei gleichnamigen Bands (z. B. `band_custom_uk`).
   - Kollisionssichere 31-Bit CRC32 Notification-IDs für PendingIntents.
4. **Datenvalidator (`FestivalDataValidator.kt`):**
   - UI-unabhängige Prüfung auf doppelte IDs, fehlende Bandreferenzen, ungültige Zeitfenster und Ersatzband-Verweise.
5. **Favoriten-Migration (`FavoritesMigrationHelper.kt`):**
   - Zuordnungsmatrix zur verlustfreien Abbildung der 2026er Alt-IDs (`"1".."56"`, `"sig_1".."sig_40"`) auf die neuen Event-IDs.
6. **Automatisierte Unit-Tests (`FestivalDataModelTest.kt`):**
   - 14 neue Unit-Tests hinzugefügt (**insgesamt 30 Unit-Tests passed**).
   - Verifikation von Debug-Build (`assembleDebug`) und Release-Build (`assembleRelease`).

---

## [1.4.0-alpha.1] - 07.12.2026 (Phase 00: Projektvorbereitung)

### 🚀 Entwicklungsauftakt: Multi-Year & Dynamische Datenversorgung

Projektvorbereitung und Architekturgrundlagen für die Transformation der App zu einem jahresübergreifenden Festivalplaner:

1. **Versionserhöhung & Branching:**
   - Neuer Entwicklungs-Branch `feature/festival-years-dynamic-data`.
   - Versionsanhebung auf `1.4.0-alpha.1` (`versionCode = 15`).
2. **Architektur- & Vorgabendokumentation (`docs/`):**
   - `ANFORDERUNGEN.md`: Verbindliche Vorgaben für Festivaljahre (2026 Archiv / 2027 Aktuell / 2028+ Dynamisch), erweiterte Bandprofile, Offline-Medien-Cache, automatischen GitHub-Datenchecker, Änderungshistorie, Theme-System mit Live-Editor und Alarm-Integrität.
   - `ENTWICKLUNGSFAHRPLAN.md`: Phasenplan von Phase 00 (Vorbereitung) bis Phase 11 (Veröffentlichung).
   - `DATENARCHITEKTUR.md`: Ist-Zustand und offene Architekturentscheidungen für Phase 01.
   - `ENTWICKLUNGSSTATUS.md`: Lebendes Statusdokument für den Projektverlauf.
   - `TESTPLAN.md`: Umfassender Testplan für Migration, Multi-Year, Medientests, Themes, Online-Checker und Alarmplanung.

---

## [1.3.0-beta.2] - 02.12.2026 (Gerätetests A–H bestanden)
