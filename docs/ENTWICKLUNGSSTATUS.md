# Entwicklungsstatus: RHZ Band Planer

Dieses Dokument dient als lebender Entwicklungsbericht und wird nach jeder abgeschlossenen Phase aktualisiert.

---

## 1. Aktueller Projektstand

- **Entwicklungsphase:** `Phase 01b.5 – JSON-Schemas und Integration (Teil C3 Datenpaketprüfung und GitHub-Sicherung)` (Abgeschlossen)
- **App-Version (`versionName`):** `1.4.0-alpha.2`
- **Build-Nummer (`versionCode`):** `16`
- **Git-Branch:** `feature/festival-years-dynamic-data`
- **HEAD-Commit-SHA:** `6f1ce9bec327f9fe1a3f84fd27372941200683a9`
- **Letzter stabiler Tag:** `v1.3.0-beta.2` (historisch unverändert)

---

## 2. Status der Entwicklungsaufgaben

### Abgeschlossene Aufgaben (Phase 01 bis Phase 01b.5)
- [x] Versionserhöhung in `app/build.gradle.kts` auf `1.4.0-alpha.2` (`versionCode = 16`).
- [x] Implementierung der neuen Kotlin-Datenklassen in `DynamicFestivalModels.kt` (`Band`, `FestivalEvent`, `FestivalYearData`, `ThemePreset`, etc.).
- [x] **Phase 01b.1 – Zentrales ID-Register (`CentralIdRegistry.kt`):** Eindeutige Zuweisung von Künstler- und Event-Identitäten.
- [x] **Phase 01b.2 – Persistente Alarm-ID-Registratur (`AlarmIdRegistry.kt`):** Entkoppelte Persistenz mit `SharedPreferencesBackend`.
- [x] **Phase 01b.3 – Gezielte Fehlerkorrektur & Favoriten-Migration (`Legacy2026IdentitySeed.kt`, `FavoritesMigrationHelper`):** Unveränderlicher Identitätsbestand mit 58 Bands und 96 Events.
- [x] **Phase 01b.4 – Datenvalidator & kontextbezogene Alarmberechtigung (`FestivalDataValidator.kt`):** Härtung von `validate()` und `isEventAlarmSchedulableContextually`.
- [x] **Phase 01b.5 – JSON-Schemas und Integration (Teil A, B, C1, C2, C3):**
  - **Teil C1 Strikte Parser-Integration:** `JsonSchemaValidator.validateAndGetNode` stellt den ungeprüften/geprüften Jackson `JsonNode` direkt an `JsonDataParserValidator` bereit.
  - **Teil C2 Restkorrekturen:**
    - Mehrinstanzen-Schutz in `CentralIdRegistry`: PFAD-basierte Thread-Sperre (`PATH_LOCKS`), Schutz vor Überschreiben zwischenzeitlich erweiterter Registerbestände, Verbot des Überschreibens beschädigter bestehender Registry-Dateien.
    - Kontrollierter Migrationsabbruch: `migrateFavoritesWithMapping` bricht bei ungültiger Grundlage mit `IllegalStateException` ab.
    - `validateMappingJson` ersetzt keine fehlenden Pflichtfelder mehr durch Standardwerte.
    - Persistierte Künstleridentitäten erfordern mindestens einen nicht leeren Identitätsschlüssel.
    - Schema-Sicherheit: Strikte Beschränkung von `$ref` auf interne JSON-Pointer (`#`), Verbot externer/relativer Schema-IDs und unbekannter Metaschemas.
    - Erstellung der Safety-Testklasse `ImportFoundationSafetyTest.kt` (12 Tests).
  - **Teil C3 Datenpaket-Validator:**
    - Erstellung der produktiven Komponente `FestivalDataPackageValidator.kt` für die All-or-Nothing-Prüfung vollständiger Festival-Datenpakete.
    - Tatsächlicher SHA-256-Prüfsummenvergleich der Originalbytes mit case-insensitiver Hex-Behandlung.
    - Dateiübergreifende Referenzprüfungen für Manifest, Bands, Events, Themes, Changelog und CentralIdRegistry.
    - Erstellung der Datenpaket-Testklasse `FestivalDataPackageValidatorTest.kt` (21 Tests).
  - **Testergebnis:** **363 Unit-Tests in 19 Testklassen passed, 100 % GREEN**.
  - Verifikation aller 17 geschützten bisherigen Testdateien mit identischen SHA-256-Prüfsummen.
  - Verifikation aller Build-Varianten (`assembleDebug`, `assembleRelease`, `assembleDebugAndroidTest`).
  - Verifikation des Einschlusses aller 6 JSON-Schemas in Debug- und Release-APK.

### Nächster konkreter Entwicklungsschritt
- **Phase 01b.6:** Theme- und Medienmodelle.

---

## 3. Bekannte Probleme & Offene Punkte
- Keine bekannten Fehler. Alle 363 Unit-Tests und alle Build-Varianten laufen fehlerfrei.
- **Offener historischer Versionsvergleich:** Der vollständige Vergleich aller historischen Releases vor 2026 ist noch nicht abgeschlossen. Die produktive SharedPreferences-Migration der Nutzerdaten in Phase 02 erfordert den Abschluss dieser historischen Prüfung.
- **Mehrdeutige Alt-IDs:** Die historischen Alt-IDs 21 und 24 verbleiben in der Migrationslogik als Konflikt-Kandidaten.
- **Offene DST-Regressionsprüfungen:** Verbleiben für Phase 01b.7.
- **Android-Laufzeitprüfung:** `JsonSchemaValidatorAndroidTest` wurde im Test-APK kompiliert und verifiziert, aber noch nicht auf einem physischen Android-Gerät ausgeführt.
- **Sicherheitsprüfung der eingebundenen Bibliotheken:** Laufende Nachverfolgung von Drittanbieter-Bibliotheken (Jackson, networknt).
- **Noch nicht erfolgte produktive JSON-Umstellung:** Folgt in Phase 02.
- **Noch nicht erfolgte dynamische Alarm-Integration:** Anbindung an `AlarmScheduler` folgt in Phase 09.

---

## 4. Test- & Buildnachweis (Phase 01b.5 C3)

| Prüfgegenstand | Ausgeführter Befehl | Ergebnis | Nachweis |
| :--- | :--- | :--- | :--- |
| **Safety-Tests separat** | `./gradlew testDebugUnitTest --tests "com.rhz2026bandplaner.ImportFoundationSafetyTest"` | **12 passed, 0 failed** | Gradle Test-Runner |
| **Datenpaket-Tests separat** | `./gradlew testDebugUnitTest --tests "com.rhz2026bandplaner.FestivalDataPackageValidatorTest"` | **21 passed, 0 failed** | Gradle Test-Runner |
| **Unit-Tests (Gesamt)** | `./gradlew testDebugUnitTest --rerun-tasks` | **363 passed, 0 failed** | Gradle Test-Runner (19 XML-Berichte) |
| **Debug-Build** | `./gradlew app:assembleDebug` | **BUILD SUCCESSFUL** | Debug APK in `app/build/outputs/apk/debug/` |
| **Release-Build** | `./gradlew app:assembleRelease` | **BUILD SUCCESSFUL** | Release APK in `app/build/outputs/apk/release/` |
| **AndroidTest-Build** | `./gradlew app:assembleDebugAndroidTest` | **BUILD SUCCESSFUL** | AndroidTest APK in `app/build/outputs/apk/androidTest/debug/` |
