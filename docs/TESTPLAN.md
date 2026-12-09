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

---

## 2. Test-Durchführung & Test-Suites
- **Automatisierte Unit-Tests:** Begleiten jede Phase (`./gradlew testDebugUnitTest`).
- **Aktueller Teststand (Phase 01b.7 Teil C2): 451 Unit-Tests passed, 0 failed:**
  - `FestivalDataValidatorRegressionTest.kt` (57 Tests)
  - `JsonSchemaValidationRegressionTest.kt` (49 Tests)
  - `FestivalDataModelTest.kt` (33 Tests)
  - `JsonParserIntegrationTest.kt` (31 Tests)
  - `FestivalDataValidatorImportSafetyTest.kt` (29 Tests)
  - `FestivalDataPackageValidatorTest.kt` (21 Tests)
  - `FavoritesMigrationFinalRegressionTest.kt` (19 Tests)
  - `ThemeMediaFinalSafetyTest.kt` (19 Tests)
  - `CentralIdRegistryRegressionTest.kt` (18 Tests)
  - `AlarmSchedulerTest.kt` (15 Tests)
  - `FavoritesMigrationRegressionTest.kt` (14 Tests)
  - `FavoritesMigrationSafetyTest.kt` (14 Tests)
  - `FestivalImportFinalSafetyTest.kt` (13 Tests)
  - `FestivalDataPackageFinalSafetyTest.kt` (12 Tests)
  - `ImportFoundationSafetyTest.kt` (12 Tests)
  - `ImportReleaseGateTest.kt` (12 Tests)
  - `CentralIdRegistryImportSafetyTest.kt` (11 Tests)
  - `AlarmIdRegistrySafetyTest.kt` (10 Tests)
  - `ThemeValidationTest.kt` (10 Tests)
  - `AlarmIdRegistryPersistenceTest.kt` (9 Tests)
  - `FestivalTimeZoneSafetyTest.kt` (8 Tests)
  - `MediaValidationTest.kt` (8 Tests)
  - `AlarmIdRegistryAdapterRegressionTest.kt` (7 Tests)
  - `AlarmIdRegistryRegressionTest.kt` (7 Tests)
  - `AlarmIdRegistryFinalRegressionTest.kt` (6 Tests)
  - `HistoricalFavoritesSafetyTest.kt` (3 Tests)
  - `Original2026DataParityTest.kt` (3 Tests)
  - `ExampleUnitTest.kt` (1 Test)
- **Build-Varianten-Tests:** `./gradlew app:assembleDebug app:assembleRelease app:assembleDebugAndroidTest`.
- **Gerätetests:** Manuelle und skriptgestützte Prüfungen auf echten Testgeräten in Phase 10.
