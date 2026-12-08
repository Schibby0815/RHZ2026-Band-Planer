# Entwicklungsfahrplan: RHZ Band Planer (Multi-Year & Dynamic Data)

Dieses Dokument beschreibt die phasenweise Umsetzung des Projekts. Jede Phase wird als eigenständiger Entwicklungsabschnitt umgesetzt, getestet, dokumentiert und committet.

---

## Übersicht der Entwicklungsphasen

### Phase 00 – Projektvorbereitung & Architekturgrundlagen (1.4.0-alpha.1)
- [x] Ausgangsstand sichern & Feature-Branch `feature/festival-years-dynamic-data` erstellen.
- [x] Versionserhöhung auf `1.4.0-alpha.1` (`versionCode = 15`).
- [x] Erstellung der verbindlichen Vorgaben: `ANFORDERUNGEN.md`, `ENTWICKLUNGSFAHRPLAN.md`, `DATENARCHITEKTUR.md`, `ENTWICKLUNGSSTATUS.md`, `TESTPLAN.md`.
- [x] Ausführen der bestehenden Unit-Tests & Debug-Build.

---

### Phase 01 – Datenmodell und ID-Struktur (1.4.0-alpha.2)
- [x] Entwurf der neuen Kotlin-Datenklassen (`Band`, `FestivalEvent`, `FestivalYearData`, `ChangeLogEntry`).
- [x] Trennung von zeitloser Band-Entität und zeitgebundenem Festival-Event.
- [x] Definition der stabilen ID-Konventionen (`band_heavysaurus`, `evt_rhz_2026_band_heavysaurus_live_1`).
- [x] **Phase 01b.1 – Zentrales ID-Register (`CentralIdRegistry.kt`):**
  - Eindeutigkeit und Zuordnung von Künstler- und Event-Identitäten.
- [x] **Phase 01b.2 – Persistente Alarm-ID-Registratur (`AlarmIdRegistry.kt`):**
  - Persistenzschicht `AlarmIdStorage` mit `SharedPreferencesBackend`.
  - Speicher-Validierung (`validateRawStorageMap`) und Prozess-Sperre (`lockedStorageIds`).
- [x] **Phase 01b.3 – Gezielte Fehlerkorrektur & Favoriten-Migration:**
  - Fester Identitätsbestand (`Legacy2026IdentitySeed.kt`) mit 58 Bands und 96 Events.
  - Strikte Mapping-Validierung vor Migration.
  - Behandlung historischer Konflikte (Alt-IDs 21 und 24).
- [x] **Phase 01b.4 – Datenvalidator, strikter Importmodus & kontextbezogene Alarmberechtigung:**
  - Härtung von `FestivalDataValidator.validate`: Kompatibilitätsmodus (`strictMode = false`) und Strikter Importmodus (`strictMode = true`).
  - Strikte Ersatzband-Referenzrichtung (`CANCELLED` -> Ersatz-Event).
  - Exakte Festivaltagesgrenze `06:00 Uhr` Ortszeit.
- [x] **Phase 01b.5 – JSON-Schemas und Integration:**
  - **Teil A (Bestandsanalyse & TDD-RED):** Einbindung von `com.networknt:json-schema-validator:1.0.87`, Erstellung von `JsonSchemaValidator.kt` und `JsonSchemaValidationRegressionTest.kt`.
  - **Teil B (GREEN & Schema-Härtung):**
    - Produktive Bereitstellung aller 6 Schemas unter `src/main/resources/schema/` (im APK verifiziert).
    - Härtung aller 6 Schemas und `JsonSchemaValidator.kt`.
  - **Teil C1 (Strikte Parser-Integration):**
    - Einheitlicher strikter Parsingpfad: `JsonSchemaValidator.validateAndGetNode` übergibt geprüften Jackson `JsonNode` direkt an strikte Importfunktionen.
    - Erstellung von `JsonParserIntegrationTest.kt` mit 19 Integrationstests.
  - **Teil C2 (Restkorrekturen & Safety):**
    - Mehrinstanzen-Dateisperre in `CentralIdRegistry`.
    - Kontrollierter Migrationsabbruch in `FavoritesMigrationHelper`.
    - `ImportFoundationSafetyTest.kt` (12 Tests).
  - **Teil C3 & C3.1 (Datenpaket-Validator & Finale Absicherung):**
    - Produktiver `FestivalDataPackageValidator.kt` für verpflichtende All-or-Nothing-Paketprüfungen mit Prüfsummenpflicht für alle Dateien.
    - Strikte UTF-8-Dekodierung (`CharacterCodingException`).
    - Tatsächlicher 2026er Running-Order-Test mit allen 96 Einzelterminen und 58 Künstlern.
    - `FestivalDataPackageFinalSafetyTest.kt` (12 Tests).
    - **375 Unit-Tests passed, 100 % GREEN**.
- [ ] **Phase 01b.6 – Theme- und Medienmodelle:** Erweiterte Fachprüfungen für Medien, Bildlizenzen und Theme-Kontraste.
- [ ] **Phase 01b.7 – Abschlussprüfung:** Gesamtdokumentation, historische App-Versionsprüfung vor Phase 02 (App-Releases vor Version 1.4.0-alpha.1) und finale Verifikation.

---

### Phase 02 – Lokale JSON-Datenquelle & Favoriten-Migration
- Umstellung der bisherigen festen Liste `rockharz2026Bands` auf lokale JSON-Assets (`festival_data_2026.json`).
- Strikte Parsing-Anbindung über `JsonSchemaValidator` und `JsonDataParserValidator`.
- Verlustfreie Migration bestehender SharedPreferences-Favoriten (`favorite_bands`) auf das neue Event-ID-Schema nach Freigabe der historischen App-Versionsprüfung.

---

### Phase 03 – Jahresauswahl & Archivansicht
- Einbau des Jahres-Dropdown-Menüs in die App-TopBar.
- Unterstützung der Festivaljahre 2026 (Archiv) und 2027 (Aktuell).
- Jahresspezifische Favoritenspeicherung (`favorite_bands_2026`, `favorite_bands_2027`).
- Abhaltung der Alarmplanung auf zukünftige Festivaljahre.

---

### Phase 04 – Import der bestätigten 2027er Bands
- Erstellung der initialen JSON-Datei für das Festivaljahr 2027 (`festival_data_2027.json`).
- Einpflegen aller bereits vom Festival verifizierten Bands für 2027.
- Behandlung von Bands ohne bekannte Tages- oder Uhrzeitzuweisung ("Bands ohne Tageszuordnung").

---

### Phase 05 – Erweiterte Bandprofile & Offline-Bild-Cache
- Erweiterung des `BandDetailDialog` um Herkunft, Gründungsjahr, Genre, ausführliche Beschreibungen und Trivia.
- Einbindung von Bandlogo und Bandfoto.
- Implementierung des Vollbild-Bildbetrachters mit Pinch-to-Zoom.
- Robuster Offline-Bild-Cache mit Fallback-Platzhaltern.

---

### Phase 06 – Theme-Editor & Jahresdesigns
- Erweiterung von `RockharzPlanerTheme` um dynamische Farbschemata.
- Erstellung von Jahres-Presets passend zum Webseitendesign von 2026 und 2027.
- Implementierung des Theme-Editors (geöffnet per langem Druck auf das Sonne/Mond-Icon).
- Farb-Presets, Custom-Color-Picker mit Live-Vorschau und Automatik-Modus.

---

### Phase 07 – Automatischer Datenchecker & GitHub Pipeline
- Erstellung des stündlichen Datencheckers (GitHub Actions Workflow & Python/Kotlin Scraper-Script).
- Veröffentlichung des Daten-Feeds auf GitHub Pages.
- Schema-Validierung und ID-Prüfung vor dem automatischen Commit des Feeds.

---

### Phase 08 – App-Updates, Änderungshistorie & Banners
- Einbau der Online-Versionsprüfung beim App-Start und per Einstellungen-Button.
- Benachrichtigungs-Banner bei erkannten Datenänderungen (neue Bands, Absagen, Zeitverschiebungen).
- Interaktiver Change-History Screen zur Anzeige aller Änderungen pro Jahr.

---

### Phase 09 – Dynamische Alarmplanung bei Datenänderungen
- Automatische Anpassung von Alarmen bei Zeitverschiebungen (Stornierung alt, Einplanung neu).
- Automatische Stornierung von Alarmen bei abgesagten Bands.
- Schutz der Favoriten bei Bandaustausch (keine automatische Übertragung).

---

### Phase 10 – Gesamttests & Beta-Release
- Vollständige Regressionstests aller Features auf physischen Geräten.
- Veröffentlichung einer öffentlichen Beta-Version (`1.4.0-beta.1`).

---

### Phase 11 – Finale Veröffentlichung
- Abschließende Code-Audits, Performance-Optimierungen und Erstellung des Release-Builds (`1.4.0`).
