# Entwicklungsstatus: RHZ Band Planer

Dieses Dokument dient als lebender Entwicklungsbericht und wird nach jeder abgeschlossenen Phase aktualisiert.

---

## 1. Aktueller Projektstand

- **Entwicklungsphase:** `Phase 01b.3 – Gezielte Fehlerkorrektur, Festlegung des Identitätsbestands & Favoriten-Migration` (abgeschlossen)
- **App-Version (`versionName`):** `1.4.0-alpha.2`
- **Build-Nummer (`versionCode`):** `16`
- **Git-Branch:** `feature/festival-years-dynamic-data`
- **HEAD-Commit-SHA:** `f0fa67c0a1de90d9756cb234966d901c7e52f43d`
- **Letzter stabiler Tag:** `v1.3.0-beta.2` (historisch unverändert)

---

## 2. Status der Entwicklungsaufgaben

### Abgeschlossene Aufgaben (Phase 01, Phase 01b.2 & Phase 01b.3)
- [x] Versionserhöhung in `app/build.gradle.kts` auf `1.4.0-alpha.2` (`versionCode = 16`).
- [x] Implementierung der neuen Kotlin-Datenmodelle in `DynamicFestivalModels.kt` (`Band`, `FestivalEvent`, `FestivalYearData`, `ThemePreset`, etc.).
- [x] Implementierung von `StableIdGenerator` mit kollisionsfreier Registratur-Verwaltung.
- [x] Implementierung von `FestivalDataValidator` zur UI-unabhängigen Schema- & ID-Prüfung.
- [x] **Phase 01b.2 – Persistente Alarm-ID-Registratur (`AlarmIdRegistry.kt`):**
  - Entkopplung der Persistenzlogik über `AlarmIdStorage` und `SharedPreferencesBackend`.
  - Speicher-Validierung (`validateRawStorageMap`) und sichere Fehlerbehandlung (`lockedStorageIds`).
  - Thread-Sicherheit und Atomarität über das zentrale `globalLock`.
- [x] **Phase 01b.3 – Gezielte Fehlerkorrektur & Favoriten-Migration (`Legacy2026IdentitySeed.kt`, `FavoritesMigrationHelper`):**
  - Erstellung des festen, unveränderlichen Identitätsbestands (`Legacy2026IdentitySeed.kt`) mit genau 58 Künstleridentitäten und 96 Event-Identitäten.
  - Schutz aller Seed-Sammlungen gegen nachträgliche Mutation (`Collections.unmodifiableList` / `Collections.unmodifiableMap`).
  - Entfernung dynamischer Schlüsselgenerierungen, `bandTypeCounts` und Listenreihenfolge-Abhängigkeiten aus der Migrationslogik.
  - Implementierung einer strikten Vorab-Validierung (`validateActiveMapping` & `validateMappingJson`), die unvollständige Mappings (< 96), zusätzliche Einträge (> 96), vertauschte Ziel-IDs und doppelte Schlüssel vor Map-Konvertierung strikt ablehnt und bei Fehlern die Migration abbricht (`IllegalStateException`).
  - Sichere Handhabung historischer ID-Konflikte (Alt-IDs `21` und `24`) bei unbekannter Herkunft (`migrateLegacyUserFavorites`): Keine automatische Zuordnung, Rückgabe in `conflictingIds`, Bereitstellung beider Kandidaten in `conflictCandidates`.
  - Vollständige Idempotenz bei wiederholten Migrationen mit gemischten/ungeklärten Alt-IDs.
- [x] Erstellung umfangreicher automatisierter Test-Suites (**insgesamt 153 Unit-Tests passed** mit `--rerun-tasks`):
  - `FavoritesMigrationFinalRegressionTest.kt` (19 Tests)
  - `FavoritesMigrationRegressionTest.kt` (14 Tests)
  - `FavoritesMigrationSafetyTest.kt` (10 Tests)
  - `CentralIdRegistryRegressionTest.kt` (18 Tests)
  - `FestivalDataModelTest.kt` (33 Tests)
  - `AlarmSchedulerTest.kt` (15 Tests)
  - `AlarmIdRegistryPersistenceTest.kt` (9 Tests)
  - `AlarmIdRegistrySafetyTest.kt` (10 Tests)
  - `AlarmIdRegistryAdapterRegressionTest.kt` (7 Tests)
  - `AlarmIdRegistryFinalRegressionTest.kt` (6 Tests)
  - `AlarmIdRegistryRegressionTest.kt` (7 Tests)
  - `ExampleUnitTest.kt` (1 Test)
- [x] Identische SHA-256-Prüfsummen für alle 11 unberührten Testdateien nachgewiesen.
- [x] Erfolgreiche Verifikation von Debug-Build (`assembleDebug`) und Release-Build (`assembleRelease`).

### Nächster konkreter Entwicklungsschritt
- **Phase 01b.4 – Datenvalidator & erweiterte Integritätsprüfungen:** Weiterer Ausbau des Datenvalidators für dynamische JSON-Feeds.

---

## 3. Bekannte Probleme & Offene Punkte
- Keine bekannten Fehler. Alle 153 Unit-Tests und beide Build-Varianten (`assembleDebug` & `assembleRelease`) laufen fehlerfrei.
- **Offener historischer Versionsvergleich:** Der vollständige Vergleich aller historischen Releases vor 2026 ist noch nicht abgeschlossen. Die produktive SharedPreferences-Migration der Nutzerdaten in Phase 02 erfordert den Abschluss dieser historischen Prüfung oder die Vormerkung unklarer Zuordnungen zur manuellen Nutzerklärung.
- Produktive SharedPreferences-Migration und UI-Anpassungen folgen in Phase 02.

---

## 4. Test- & Buildnachweis (Phase 01b.3)

| Prüfgegenstand | Ausgeführter Befehl | Ergebnis | Nachweis |
| :--- | :--- | :--- | :--- |
| **Unit-Tests (Gesamt)** | `./gradlew testDebugUnitTest --rerun-tasks` | **153 passed, 0 failed** | Gradle Test-Runner |
| **Debug-Build** | `./gradlew app:assembleDebug` | **BUILD SUCCESSFUL** | Debug APK in `app/build/outputs/apk/debug/` |
| **Release-Build** | `./gradlew app:assembleRelease` | **BUILD SUCCESSFUL** | Release APK in `app/build/outputs/apk/release/` |
