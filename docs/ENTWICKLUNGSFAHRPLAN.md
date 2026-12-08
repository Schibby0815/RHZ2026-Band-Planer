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
- [x] **Phase 01b.2 – Persistente Alarm-ID-Registratur (`AlarmIdRegistry.kt`):**
  - Persistenzschicht `AlarmIdStorage` mit `SharedPreferencesBackend`.
  - Speicher-Validierung (`validateRawStorageMap`) und Prozess-Sperre (`lockedStorageIds`).
- [x] **Phase 01b.3 – Gezielte Fehlerkorrektur & Favoriten-Migration:**
  - Fester Identitätsbestand (`Legacy2026IdentitySeed.kt`) mit 58 Bands und 96 Events.
  - Strikte Mapping-Validierung vor Migration.
  - Behandlung historischer Konflikte (Alt-IDs 21 und 24).
- [x] **Phase 01b.4 – Datenvalidator, strikter Importmodus & kontextbezogene Alarmberechtigung:**
  - Härtung von `FestivalDataValidator.validate`: Unterstützung für Kompatibilitätsmodus (`strictMode = false`) und Strikten Importmodus (`strictMode = true`).
  - Strikte Ersatzband-Referenzrichtung (Ausschließlich `CANCELLED`-Events besitzen `replacedEventId`).
  - Exakte Festivaltagesgrenze `06:00 Uhr` Ortszeit; Zeitbereichsprüfung für Start- und Endzeiten.
  - Anforderung geladener `CentralIdRegistry`-Bestände im `strictMode`.
  - Kontextbezogene Alarmprüfung `isEventAlarmSchedulableContextually` unter Nutzung der tatsächlichen Zeitzone (`timeZone`), DST-Umstellungstests und Zukunftsprüfung.
  - 57 Regressionstests in `FestivalDataValidatorRegressionTest.kt` und 10 Tests in `FestivalDataValidatorImportSafetyTest.kt` (**220 Unit-Tests passed**, 13 Alt-Testdateien mit identischen SHA-256-Prüfsummen).
- [ ] **Phase 01b.5 – JSON-Schemas:** Bestandsanalyse aller 6 Schemas, Anforderungsmatrix und Bibliotheks-Empfehlung.
- [ ] **Phase 01b.6 – TDD-RED Schema-Validierung:** Erstellung fehlschlagender Schema-Tests für unvollständige, fehlerhafte und inkonsistente Feeds.
- [ ] **Phase 01b.7 – JSON-Schema-Integration & Verifikation:** Einbindung der Schema-Bibliothek, produktiver Validator und fehlerfreie Testsuite.

---

### Phase 02 – Lokale JSON-Datenquelle & Favoriten-Migration
- Umstellung der bisherigen festen Liste `rockharz2026Bands` auf lokale JSON-Assets (`festival_data_2026.json`).
- Implementierung eines Kotlin JSON-Parsers.
- Verlustfreie Migration bestehender SharedPreferences-Favoriten (`favorite_bands`) auf das neue Event-ID-Schema nach Freigabe der historischen Prüfung.
- Unit-Tests für JSON-Parsing, Validierung und Migration.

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
