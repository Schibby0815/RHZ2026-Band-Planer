# Entwicklungsstatus: RHZ Band Planer

Dieses Dokument dient als lebender Entwicklungsbericht und wird nach jeder abgeschlossenen Phase aktualisiert.

---

## 1. Aktueller Projektstand

- **Entwicklungsphase:** `Phase 01b.5 – JSON-Schemas: Vorbereitung und Bestandsanalyse` (in Arbeit)
- **App-Version (`versionName`):** `1.4.0-alpha.2`
- **Build-Nummer (`versionCode`):** `16`
- **Git-Branch:** `feature/festival-years-dynamic-data`
- **HEAD-Commit-SHA:** `27492e6bc9b446a170f51add0fd81bf58277e227`
- **Letzter stabiler Tag:** `v1.3.0-beta.2` (historisch unverändert)

---

## 2. Status der Entwicklungsaufgaben

### Abgeschlossene Aufgaben (Phase 01 bis Phase 01b.4 & Nachkorrekturen)
- [x] Versionserhöhung in `app/build.gradle.kts` auf `1.4.0-alpha.2` (`versionCode = 16`).
- [x] Implementierung der neuen Kotlin-Datenmodelle in `DynamicFestivalModels.kt` (`Band`, `FestivalEvent`, `FestivalYearData`, `ThemePreset`, etc.).
- [x] Implementierung von `StableIdGenerator` mit kollisionsfreier Registratur-Verwaltung.
- [x] **Phase 01b.2 – Persistente Alarm-ID-Registratur (`AlarmIdRegistry.kt`):**
  - Entkopplung der Persistenzlogik über `AlarmIdStorage` und `SharedPreferencesBackend`.
  - Speicher-Validierung (`validateRawStorageMap`) und sichere Fehlerbehandlung (`lockedStorageIds`).
  - Thread-Sicherheit und Atomarität über das zentrale `globalLock`.
- [x] **Phase 01b.3 – Gezielte Fehlerkorrektur & Favoriten-Migration (`Legacy2026IdentitySeed.kt`, `FavoritesMigrationHelper`):**
  - Erstellung des festen, unveränderlichen Identitätsbestands (`Legacy2026IdentitySeed.kt`) mit genau 58 Künstleridentitäten und 96 Event-Identitäten.
  - Strikte Vorab-Validierung (`validateActiveMapping` & `validateMappingJson`) mit Abbruch bei Fehlern (`IllegalStateException`).
  - Sichere Handhabung historischer ID-Konflikte (Alt-IDs `21` und `24`) bei unbekannter Herkunft (`migrateLegacyUserFavorites`).
- [x] **Phase 01b.4 – Datenvalidator, strikter Importmodus & kontextbezogene Alarmberechtigung (`FestivalDataValidator.kt`, `FestivalDataValidatorRegressionTest.kt`, `FestivalDataValidatorImportSafetyTest.kt`):**
  - Härtung von `FestivalDataValidator.validate`: Unterstützung von `strictMode` für strikte Feed-Imports sowie Kompatibilitätsmodus (`strictMode = false`) für Alt-Daten (`festival_2027.json`).
  - Im `strictMode` dürfen ausschließlich `CANCELLED`-Events ein `replacedEventId` aufweisen (Referenzrichtung: Abgesagtes Event -> Ersatz-Event).
  - Exakte Festivaltagesgrenze `06:00 Uhr` Ortszeit: Auftritte vor 06:00 Uhr am frühen Morgen gehören zum Vortag; Auftritte ab 06:00 Uhr am Tag nach `endDate` sind ungültig.
  - Unabhängige Validierung von `startTime` und `endTime` gegen Festivalgrenzen sowie Kalenderjahrprüfung gegen `yearData.year`.
  - Korrigierte Running Order Logik: Incomplete `ANNOUNCED`-Events sind auch im `strictMode` erlaubt, solange `programStatus` nicht `FULL_RUNNING_ORDER` verlangt.
  - Pflichtprüfungen im `strictMode`: Strikte Formatprüfung von `festivalId` (`rhz-YYYY`), Anforderung eines geladenen `CentralIdRegistry`, Ablehnung nicht gelisteter Events oder leerer `bandIds`-Listen.
  - Implementierung der kontextbezogenen Alarmberechtigung (`isEventAlarmSchedulableContextually`) unter Nutzung von `yearData.timeZone`, Zeitbereichs- und Zukunftsprüfung sowie DST-Zeitumstellungstests (Gaps & Ambiguities für Start- und Endzeit).
  - Erstellung von 57 Regressionstests in `FestivalDataValidatorRegressionTest.kt` und 10 neuen Tests in `FestivalDataValidatorImportSafetyTest.kt` (**insgesamt 220 Unit-Tests passed** mit `--rerun-tasks`).
  - Nachweis identischer SHA-256-Prüfsummen für alle 13 unberührten Testdateien.
  - Erfolgreiche Verifikation beider Build-Varianten (`assembleDebug` & `assembleRelease`).

### Nächster konkreter Entwicklungsschritt
- **Phase 01b.5 – JSON-Schemas:** Bestandsanalyse aller 6 vorbereiteten Schemas, Anforderungsmatrix und Auswahl einer geeigneten JSON-Schema-Bibliothek.

---

## 3. Bekannte Probleme & Offene Punkte
- Keine bekannten Fehler. Alle 220 Unit-Tests und beide Build-Varianten (`assembleDebug` & `assembleRelease`) laufen fehlerfrei.
- **Offener historischer Versionsvergleich:** Der vollständige Vergleich aller historischen Releases vor 2026 ist noch nicht abgeschlossen. Die produktive SharedPreferences-Migration der Nutzerdaten in Phase 02 erfordert den Abschluss dieser historischen Prüfung.
- **Ausstehende tatsächliche Alarm-Integration:** Die kontextbezogene Alarmberechtigung ist im Validator isoliert und getestet; die tatsächliche Anbindung an den `AlarmScheduler` und `NotificationReceiver` erfolgt in Phase 09.
- Produktive SharedPreferences-Migration und UI-Anpassungen folgen in Phase 02 & Phase 03.

---

## 4. Test- & Buildnachweis (Phase 01b.5 Vorbereitung)

| Prüfgegenstand | Ausgeführter Befehl | Ergebnis | Nachweis |
| :--- | :--- | :--- | :--- |
| **Safety-Tests separat** | `./gradlew testDebugUnitTest --tests "com.rhz2026bandplaner.FestivalDataValidatorImportSafetyTest"` | **10 passed, 0 failed** | Gradle Test-Runner |
| **Unit-Tests (Gesamt)** | `./gradlew testDebugUnitTest --rerun-tasks` | **220 passed, 0 failed** | Gradle Test-Runner (14 XML-Berichte) |
| **Debug-Build** | `./gradlew app:assembleDebug` | **BUILD SUCCESSFUL** | Debug APK in `app/build/outputs/apk/debug/` |
| **Release-Build** | `./gradlew app:assembleRelease` | **BUILD SUCCESSFUL** | Release APK in `app/build/outputs/apk/release/` |
