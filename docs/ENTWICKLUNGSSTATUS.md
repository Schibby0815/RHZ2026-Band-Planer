# Entwicklungsstatus: RHZ Band Planer

Dieses Dokument dient als lebender Entwicklungsbericht und wird nach jeder abgeschlossenen Phase aktualisiert.

---

## 1. Aktueller Projektstand

- **Entwicklungsphase:** `Phase 01b.2 – Testbare Persistenz & Alarm-ID-Register` (abgeschlossen)
- **App-Version (`versionName`):** `1.4.0-alpha.2`
- **Build-Nummer (`versionCode`):** `16`
- **Git-Branch:** `feature/festival-years-dynamic-data`
- **Vorgänger-Commit-SHA:** `f456c1c48531bebb276ac65dda0863c6ffb2e243`
- **Letzter stabiler Tag:** `v1.3.0-beta.2` (historisch unverändert)

---

## 2. Status der Entwicklungsaufgaben

### Abgeschlossene Aufgaben (Phase 01 & Phase 01b.2)
- [x] Versionserhöhung in `app/build.gradle.kts` auf `1.4.0-alpha.2` (`versionCode = 16`).
- [x] Implementierung der neuen Kotlin-Datenmodelle in `DynamicFestivalModels.kt`:
  - `Band` (jahresübergreifende Entität mit Herkunft, Genre, Beschreibungen, Links und Medien)
  - `FestivalEvent` (Veranstaltungs-Slot mit Typ, Datum, Start-/Endzeit, Bühne, Status und Ersatzband-Referenz)
  - `FestivalYearData` (Festivaljahr mit Programmschema)
  - `BandImage`, `LicenseInfo`, `DataSourceRef` (Medien & Quellen)
  - `ThemePreset`, `ColorSet`, `UserThemeSettings` (Theme-System)
  - `ChangeLogEntry` (Änderungsverfolgung)
- [x] Implementierung von `StableIdGenerator` mit kollisionsfreier Registratur-Verwaltung.
- [x] Implementierung von `FestivalDataValidator` zur UI-unabhängigen Schema- & ID-Prüfung.
- [x] Implementierung von `FavoritesMigrationHelper` zur Abbildung der 2026er Alt-IDs (`"1".."56"`, `"sig_1".."sig_40"`).
- [x] **Phase 01b.2 – Persistente Alarm-ID-Registratur (`AlarmIdRegistry.kt`):**
  - Entkopplung der Persistenzlogik über die Speicherschnittstelle `AlarmIdStorage` und das SharedPreferences-Backend `SharedPreferencesBackend`.
  - Vollständige Validierung des Speichers vor Lese- und Schreibzugriffen (`validateRawStorageMap`).
  - Ablehnung beschädigter Speicherstände (doppelte IDs, IDs <= 0, ungültige Datentypen, leere/blanke Event-IDs) ohne automatische Reparatur oder Überschreiben.
  - Sichere Handhabung unklarer Android-Schreibfehler (`commit() == false` oder Exception): Prozessweite dauerhafte Sperrung des betroffenen Speichers (`lockedStorageIds`).
  - Vollständige Speicherisolation zwischen flüchtigem In-Memory-Register (`inMemoryRegistry`) und persistentem Speicher (`activeStorage`).
  - Prozessweite Thread-Sicherheit und Atomarität über das zentrale `globalLock`.
- [x] Erstellung umfangreicher automatisierter Test-Suites für die Persistenz- und Adapterlogik (**insgesamt 106 Unit-Tests passed**):
  - `AlarmIdRegistryRegressionTest.kt` (7 Tests)
  - `AlarmIdRegistryPersistenceTest.kt` (9 Tests)
  - `AlarmIdRegistrySafetyTest.kt` (10 Tests)
  - `AlarmIdRegistryAdapterRegressionTest.kt` (7 Tests)
  - `AlarmIdRegistryFinalRegressionTest.kt` (6 Tests)
- [x] Erfolgreiche Verifikation von Debug-Build (`assembleDebug`) und Release-Build (`assembleRelease`).

### Nächster konkreter Entwicklungsschritt
- **Phase 01b.3 – Favoriten-Migration:** Produktive Integration des `FavoritesMigrationHelper` und Anbindung der migrierten Event-IDs an die Benachrichtigungs- und Alarmplanung.

---

## 3. Bekannte Probleme & Offene Punkte
- Keine bekannten Fehler. Alle 106 Unit-Tests und beide Build-Varianten (`assembleDebug` & `assembleRelease`) laufen fehlerfrei.
- **Grenzen der Prozesssperre:** Der durch Schreibfehler ausgelöste Prozesslock schützt Lese- und Schreibzugriffe innerhalb der laufenden Prozessinstanz. Bei einem Kaltstart der Anwendung wird der physikalische Speicher auf dem Datenträger neu geladen und erneut durch `validateRawStorageMap` geprüft.
- Produktive Android-Alarm-Integration und Gerätetests folgen in späteren Phasen (Phase 09 & 10).

---

## 4. Test- & Buildnachweis (Phase 01b.2)

| Prüfgegenstand | Ausgeführter Befehl | Ergebnis | Nachweis |
| :--- | :--- | :--- | :--- |
| **Unit-Tests (Gesamt)** | `./gradlew testDebugUnitTest --rerun-tasks` | **106 passed, 0 failed** | Gradle Test-Runner (74 Alt + 32 Neu) |
| **Debug-Build** | `./gradlew app:assembleDebug` | **BUILD SUCCESSFUL** | Debug APK in `app/build/outputs/apk/debug/` |
| **Release-Build** | `./gradlew app:assembleRelease` | **BUILD SUCCESSFUL** | Release APK in `app/build/outputs/apk/release/` |
