# Testplan: RHZ Band Planer (Multi-Year & Dynamic Data)

Dieses Dokument beschreibt die Teststrategie und Testfälle für die phasenweise Entwicklung des jahresübergreifenden Festivalplaners.

---

## 1. Testbereiche & Abdeckung

### A. Datenmodell, IDs & Persistenz (Phase 01 bis Phase 01b.5)
- [x] **Eindeutige Band- & Event-IDs:** `StableIdGenerator` erzeugt stabile Slugs und `AlarmIdRegistry` garantiert kollisionsfreie 31-Bit Notification-IDs.
- [x] **Fester Identitätsbestand:** `Legacy2026IdentitySeed` definiert unmodifiable Sammlungen für genau 58 Künstleridentitäten und 96 Event-Identitäten.
- [x] **Schema-Validierung & Strikte Parser-Integration (`JsonSchemaValidator` & `JsonDataParserValidator`):**
  - **Bibliothek:** `com.networknt:json-schema-validator:1.0.87` (Draft-07).
  - **Einzige Schema-Quelle:** `src/main/resources/schema/` (im Debug- & Release-APK nachgewiesen).
  - **Einheitlicher Strikter Importpfad:** `parseStrictManifest`, `parseStrictBands`, `parseStrictFestivalYearData`, `parseStrictThemes`, `parseStrictChangeLog`.
  - **Schutzmechanismen:** Jackson `STRICT_DUPLICATE_DETECTION`, Jackson `StreamReadConstraints` (Max Nesting 64), Payload-Limit 10MB, Verbot nachfolgender Dokumente/Texte, Verbot externer Schema-Referenzen (`http`, `https`, `file`, `ftp`), `java.time` Kalender- & ISO-Offset-Prüfungen.
- [x] **Restkorrekturen & Datenpaket-Validator (`ImportFoundationSafetyTest`, `FestivalDataPackageValidatorTest` & `FestivalDataPackageFinalSafetyTest`):**
  - **PFAD-basierte Mehrinstanzen-Dateisperre:** In `CentralIdRegistry` mit verlustfreiem Property-Merge und Verbot leerer Ausgangsdateien im normalen Speichermodus.
  - **Kontrollierter Migrationsabbruch:** `FavoritesMigrationHelper` bricht bei ungültiger Grundlageneingabe mit `IllegalStateException` ab.
  - **All-or-Nothing Datenpaketvalidierung:** `FestivalDataPackageValidator` prüft Manifest, Bands, Events, Themes, Changelog und CentralIdRegistry inklusive verpflichtender SHA-256-Prüfsummen für alle Dateien.
  - **Echter Running-Order-Test:** Verifizierung aller 96 Einzeltermine (56 Konzerte + 40 Autogrammstunden) und 58 Künstler.
  - **375 Unit-Tests passed (100 % GREEN)**; 15 geschützte bisherige Testdateien mit identischen SHA-256-Prüfsummen.

### B. Multi-Year & Archiv (Phase 03 & 04)
- **Jahres-Wechsel:** Umschalten zwischen 2026 und 2027 passt UI und Liste sofort an.
- **Favoriten-Isolierung:** Markieren von Favoriten in 2027 beeinflusst die Favoriten von 2026 nicht.
- **Archiv-Schutz:** Für vergangene Veranstaltungen werden keine Alarme eingeplant.

### C. Bandprofile & Medien (Phase 05)
- **Detail-Anzeige:** Antippen zeigt Herkunft, Genre, Beschreibung, Gründungsjahr und Bilder.
- **Vollbild & Zoom:** Wisch- und Pinch-to-Zoom Gesten im Bildbetrachter.
- **Offline-Cache:** Nach einmaligem Laden sind Bilder offline aus dem Cache verfügbar. Bei Netzwerkfehler wird ein Platzhalter angezeigt.

### D. Themes & Live-Editor (Phase 06)
- **Hell/Dunkel:** Kurzes Tippen schaltet zuverlässig um.
- **Jahres-Presets:** Automatischer Theme-Wechsel beim Wechsel des Festivaljahres.
- **Manuelles Theme:** Manuelle Farbwahl bleibt jahresübergreifend bestehen, bis Automatik gewählt wird.

### E. Datenchecker & Änderungshistorie (Phase 07 & 08)
- **Schema-Prüfung:** Fehlerhafte Feeds werden von der App abgelehnt; der letzte valide Datenstand bleibt erhalten.
- **Änderungserkennung:** Neue Bands, Absagen und Zeitverschiebungen erzeugen optische Hinweise und Changelog-Einträge.
- **Resilienz:** Ein einzelner fehlgeschlagener HTTP-Request führt nicht fälschlicherweise zum Markieren von Absagen.

### F. Alarmplanung & BootReceiver (Phase 09 & 10)
- **Rescheduling:** Zeitverschiebungen aktualisieren geplante Alarme im `AlarmManager` (alt stornieren, neu planen).
- **Absagen:** Absagen stornieren Alarme.
- **Geräteneustart:** `BootReceiver` stellt alle Alarme nach `BOOT_COMPLETED` exakt wieder her.
- **Isolierung:** Das Betrachten von Archivjahren storniert keine zukünftige Alarme.

---

## 2. Test-Durchführung & Test-Suites
- **Automatisierte Unit-Tests:** Begleiten jede Phase (`./gradlew testDebugUnitTest`).
- **Aktueller Teststand (Phase 01b.5 C3.1): 375 Unit-Tests passed, 0 failed:**
  - `FestivalDataValidatorRegressionTest.kt` (57 Tests)
  - `JsonSchemaValidationRegressionTest.kt` (49 Tests)
  - `FestivalDataModelTest.kt` (33 Tests)
  - `JsonParserIntegrationTest.kt` (31 Tests)
  - `FestivalDataValidatorImportSafetyTest.kt` (29 Tests)
  - `FestivalDataPackageValidatorTest.kt` (21 Tests)
  - `FavoritesMigrationFinalRegressionTest.kt` (19 Tests)
  - `CentralIdRegistryRegressionTest.kt` (18 Tests)
  - `AlarmSchedulerTest.kt` (15 Tests)
  - `FavoritesMigrationRegressionTest.kt` (14 Tests)
  - `FavoritesMigrationSafetyTest.kt` (14 Tests)
  - `FestivalDataPackageFinalSafetyTest.kt` (12 Tests)
  - `ImportFoundationSafetyTest.kt` (12 Tests)
  - `CentralIdRegistryImportSafetyTest.kt` (11 Tests)
  - `AlarmIdRegistrySafetyTest.kt` (10 Tests)
  - `AlarmIdRegistryPersistenceTest.kt` (9 Tests)
  - `AlarmIdRegistryAdapterRegressionTest.kt` (7 Tests)
  - `AlarmIdRegistryRegressionTest.kt` (7 Tests)
  - `AlarmIdRegistryFinalRegressionTest.kt` (6 Tests)
  - `ExampleUnitTest.kt` (1 Test)
- **Build-Varianten-Tests:** `./gradlew app:assembleDebug app:assembleRelease app:assembleDebugAndroidTest`.
- **Gerätetests:** Manuelle und skriptgestützte Prüfungen auf echten Testgeräten in Phase 10.
