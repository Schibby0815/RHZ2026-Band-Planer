# Testplan: RHZ Band Planer (Multi-Year & Dynamic Data)

Dieses Dokument beschreibt die Teststrategie und Testfälle für die phasenweise Entwicklung des jahresübergreifenden Festivalplaners.

---

## 1. Testbereiche & Abdeckung

### A. Datenmodell, IDs & Persistenz (Phase 01 bis Phase 01b.5)
- [x] **Eindeutige Band- & Event-IDs:** `StableIdGenerator` erzeugt stabile Slugs und `AlarmIdRegistry` garantiert kollisionsfreie 31-Bit Notification-IDs.
- [x] **Fester Identitätsbestand:** `Legacy2026IdentitySeed` definiert unmodifiable Sammlungen für genau 58 Künstleridentitäten und 96 Event-Identitäten.
- [x] **Schema-Validierung & Strikter Parser-Integration (`JsonSchemaValidator` & `JsonDataParserValidator`):**
  - **Bibliothek:** `com.networknt:json-schema-validator:1.0.87` (Draft-07).
  - **Einzige Schema-Quelle:** `src/main/resources/schema/` (im Debug- & Release-APK nachgewiesen).
  - **Einheitlicher Strikter Importpfad:** `parseStrictManifest`, `parseStrictBands`, `parseStrictFestivalYearData`, `parseStrictThemes`, `parseStrictChangeLog`.
- [x] **Datenpaket-Validator & Restkorrekturen:** `FestivalDataPackageValidator` führt All-or-Nothing Paketvalidierungen mit verpflichtenden SHA-256-Prüfsummen durch.

### B. Theme-, Medien- & Importabsicherung (Phase 01b.6 / 01b.7 Teil C2)
- [x] **WCAG-Kontrastberechnung (`ThemeValidator.kt`):** Relative Luminanzberechnung, ungerundeter Vergleich, Fallback auf `DEFAULT_ROCKHARZ` (alle Farbpaare $\ge 4.5:1$).
- [x] **Theme-Auswahlmodell & Serialisierung:** `UserThemeSettingsSerializer` speichert und lädt Einstellungen, Farbschemata und Snapshots vollumfänglich und verlustfrei.
- [x] **Medien- & Quellenvalidierung (`MediaValidator.kt`):** Exakte URI-Prüfung (`isSecureUrl`) ohne vorzeitiges Trimming; Ausschluss eingebetteter Zugangsdaten; Differenzierung zwischen formal gültigen, ungeklärten, isolierten ungültigen und freigegebenen Medien (`MediaValidator.validateBandImagesDetailed`).
- [x] **Dateisicherheit & Verzeichnisschutz (`FestivalDataPackageValidator.kt`):** Symlink-Sperre ohne Verfolgung (`NOFOLLOW_LINKS`), Pfadgrenzen mit `Path.startsWith`, Sofortabbruch bei Limitüberschreitung.
- [x] **Offline-Cache-Schlüssel (`ImageCacheKeyGenerator`):** Kollisionsfreie 64-stellige SHA-256-Hashes mit NUL-Bytes und Längencodierung.
- [x] **451 Unit-Tests passed (100 % GREEN)**; 25 geschützte bisherige Testdateien aus Phase 01b.7 Teil B2 mit identischen SHA-256-Prüfsummen.

### C. Jahresdesigns, Theme-Editor & Produktions-Härtung (Phase 06 / 1.4.0-alpha.7)
- [x] **Automatische Jahresdesign-Auswahl & globale manuelle Überschreibung (`Phase06ThemeAndMigrationTest.kt`):** Automatisches Umschalten beim Jahreswechsel (2025/2026/2027) sowie unveränderter Erhalt globaler manueller Presets und eigener Farben über Jahreswechsel hinweg.
- [x] **Unterschiedliche Hell-/Dunkelpaletten & WCAG-Prüfung:** Nachweis distincter Hell- und Dunkelpaletten aller 7 Presets (einschließlich aller Jahres- und Alternativ-Presets) mit 0 WCAG-Fehlern und 0 Warnungen ($\ge 4{,}5:1$).
- [x] **Eigene Farben, Speicherung, Neustart, Abbrechen & Rückkehr zur Automatik:** Blockierung ungültiger HEX-Werte und unlesbarer Kontraste beim Speichern; verlustfreie Übernahme von `is_dark_mode`; Persistenz über Neustart; unveränderter Zustand bei Abbrechen; saubere Rückkehr zur Automatik; sicherer Fallback auf `DEFAULT_ROCKHARZ` bei beschädigten SharedPreferences.
- [x] **Favoritenmigration, serialisierte Speicherung, Speicherfehler & Alarm-Stabilität (`Phase06ThemeAndMigrationTest.kt` & `FavoriteSaveCoordinatorRegressionTest.kt`):** Abgesicherte Interim-ID-Migration für 2025/2026/2027 inkl. bereits migrierter 2026er Bestände; strikte FIFO-Persistierung schneller aufeinanderfolgender Favoritenänderungen; Ablehnung veralteter Schreibvorgänge pro Jahr; korrekte Jahreszuordnung bei Jahreswechseln; dauerhafter Erhalt unbekannter/nicht mehr zuordenbarer Favoriten ohne Wiederherstellung bewusst entfernter bekannter Favoriten; Alarmabgleich erst nach erfolgreichem Commit; Speichersperre bei Commit-Fehler; strikte `bandId`-Bindung bei Spotify-Links; einheitliche 06:00-Uhr-Tagesgrenze und Nachweis unveränderter Alarme bei Theme-Wechseln.

---

## 2. Test-Durchführung & Test-Suites
- **Automatisierte Unit-Tests:** `./gradlew :app:testDebugUnitTest --rerun-tasks` (mit anschließender Auswertung der JUnit-XML-Dateien und SHA-256-Asset-Prüfsummenvergleich vor/nach dem Testlauf).
- **Aktueller Teststand (Phase 06 / `1.4.0-alpha.7` / `versionCode = 21`):**
  - **Unit-Tests (`testDebugUnitTest`):** **522 passed, 2 skipped, 0 failed** (524 gesamt in 39 XML-Test-Suites, XML-verifiziert).
  - **Gründe für die 2 übersprungenen Tests (tatsächliche JUnit-XML-Auswertung):**
    1. `FestivalDataPackageValidatorTest#testDirectoryValidation_rejectsSymbolicDirectoryLinks` — `AssumptionViolatedException` (*OS verweigert die Erstellung symbolischer Links* unter Windows ohne Entwicklermodus/Admin-Recht).
    2. `FinalReleaseGateTest#testReleaseGate_symbolicLinksRejection` — `AssumptionViolatedException` (*OS verweigert symbolische Links* unter Windows ohne entsprechende Berechtigung).
  - **Neu in Phase 06:** `Phase06ThemeAndMigrationTest.kt` (11 Tests) und `FavoriteSaveCoordinatorRegressionTest.kt` (5 Tests).
  - **Asset-Prüfsummenvergleich vor/nach Testlauf:** 15 Asset-Dateien (Main + ArchiveTest), 0 Abweichungen, 0 Triggerdateien; 100 % Band-/Event-ID-Parität gegenüber `1.4.0-alpha.6`.
  - **Android-Instrumentierungstests (`connectedDebugAndroidTest` auf `emulator-5554`):** **12 passed, 0 failed**.
  - **Build-Varianten-Tests:** `./gradlew :app:assembleDebug :app:assembleRelease :app:assembleArchiveTest :app:assembleDebugAndroidTest` — alle 4 Builds erfolgreich.
  - **Manuelle Abnahmetests:** Alle **9/9 manuellen Abnahmetests** durch den Nutzer erfolgreich bestanden (inkl. anschließender Verifikation der mehrzeiligen Modusauswahl im Theme-Editor).
- **Historischer Zwischenstand (Phase 01b.7 Teil C2):** 451 Unit-Tests passed, 0 failed (inkl. 25 geschützter Kerntestdateien).
- **Gerätetests:** Manuelle und skriptgestützte Prüfungen auf echten physischen Testgeräten in Phase 10.
