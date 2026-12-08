# Entwicklungsstatus: RHZ Band Planer

Dieses Dokument dient als lebender Entwicklungsbericht und wird nach jeder abgeschlossenen Phase aktualisiert.

---

## 1. Aktueller Projektstand

- **Entwicklungsphase:** `Phase 01b.6 – Theme- und Medienmodelle` (Abgeschlossen)
- **App-Version (`versionName`):** `1.4.0-alpha.2`
- **Build-Nummer (`versionCode`):** `16`
- **Git-Branch:** `feature/festival-years-dynamic-data`
- **HEAD-Commit-SHA:** `3eedfb7ae29009060fe72303ea7101de37c7e7e5`
- **Letzter stabiler Tag:** `v1.3.0-beta.2` (historisch unverändert)

---

## 2. Status der Entwicklungsaufgaben

### Abgeschlossene Aufgaben (Phase 01 bis Phase 01b.6)
- [x] Versionserhöhung in `app/build.gradle.kts` auf `1.4.0-alpha.2` (`versionCode = 16`).
- [x] Implementierung der neuen Kotlin-Datenklassen in `DynamicFestivalModels.kt` (`Band`, `FestivalEvent`, `FestivalYearData`, `ThemePreset`, etc.).
- [x] **Phase 01b.1 – Zentrales ID-Register (`CentralIdRegistry.kt`):** Eindeutige Zuweisung von Künstler- und Event-Identitäten.
- [x] **Phase 01b.2 – Persistente Alarm-ID-Registratur (`AlarmIdRegistry.kt`):** Entkoppelte Persistenz mit `SharedPreferencesBackend`.
- [x] **Phase 01b.3 – Gezielte Fehlerkorrektur & Favoriten-Migration (`Legacy2026IdentitySeed.kt`, `FavoritesMigrationHelper`):** Unveränderlicher Identitätsbestand mit 58 Bands und 96 Events.
- [x] **Phase 01b.4 – Datenvalidator & kontextbezogene Alarmberechtigung (`FestivalDataValidator.kt`):** Härtung von `validate()` und `isEventAlarmSchedulableContextually`.
- [x] **Phase 01b.5 – JSON-Schemas, Integration & Paketabsicherung:**
  - Strikter Importpfad, Schema-Validierung aller 6 JSON-Schemas, Mehrinstanzen-Schutz in `CentralIdRegistry`, All-or-Nothing Datenpaketvalidierung (`FestivalDataPackageValidator`).
- [x] **Phase 01b.6 – Theme- und Medienmodelle:**
  - **Theme-Validierung (`ThemeValidator.kt`):** WCAG-Kontrastberechnung auf Basis relativer Luminanz (Schwarz/Weiß = 21:1, Identische Farben = 1:1, Zielkontrast >= 4.5:1).
  - **Theme-Auswahlmodell (`UserThemeSettings` & `resolveActiveTheme`):** Automatisches Jahresdesign, manuelle Presets und Custom-Farben über Jahreswechsel hinweg, Fallback auf `ThemePreset.DEFAULT_ROCKHARZ`.
  - **Medien- & Quellenvalidierung (`MediaValidator.kt`):** Striktes Verbot unsicherer URLs (`file://`, `content://`, `javascript:`, `data:`, `http://`), Erfassungen ungeklärter Lizenzen als unapproved ohne Abbruch der Banddaten.
  - **Offline-Cache-Modell (`ImageCacheModels.kt`):** `ImageCacheEntry`, `CacheStatus` und kollisionsfreie Cache-Schlüssel-Generierung (`ImageCacheKeyGenerator`).
  - **Neue Unit-Tests:** `ThemeValidationTest.kt` (10 Tests) und `MediaValidationTest.kt` (8 Tests).
  - **Testergebnis:** **393 Unit-Tests in 22 Testklassen passed, 100 % GREEN**.
  - Verifikation aller 20 geschützten bisherigen Testdateien mit identischen SHA-256-Prüfsummen.
  - Verifikation aller Build-Varianten (`assembleDebug`, `assembleRelease`, `assembleDebugAndroidTest`).

### Nächster konkreter Entwicklungsschritt
- **Phase 01b.7:** Abschlussprüfung und Verifikation der voreingesteuerten Freigabepunkte.

---

## 3. Verbindliche offene Punkte für Phase 01b.7
- Leere oder ausschließlich aus Leerzeichen bestehende JSON-Dokumente im Paketimport ablehnen.
- Vollständige Übereinstimmung zwischen geladenen und im Manifest angegebenen Festivaljahren erzwingen.
- Paketgrößen und Dateianzahl bereits während des Verzeichnisimports begrenzen.
- Symbolische Verzeichnislinks und nicht deklarierte Paketdateien ablehnen.
- Widersprüchliche Prüfsummenangaben erkennen.
- Konsistente Normalisierung der Registry-Identitäten.
- Verlustfreier Merge auch bei leeren statt nullwertigen Identitätsfeldern.
- Vollständige Einzelprüfung der tatsächlich importierten 96 Originalevents und Künstlerstammdaten einschließlich Länderinformationen, Genre und Gründungsjahr.
- Historische App-Versionsprüfung vor Version 1.4.0-alpha.1 (gemeint sind historische App-Releases wie v1.3.0) einschließlich Alt-IDs 21 und 24.
- Offene DST-Regressionsprüfungen.
- Sicherheitsprüfung der eingebundenen Bibliotheken (Jackson, networknt).
- Tatsächliche Android-Laufzeitprüfung auf einem Testgerät.

---

## 4. Test- & Buildnachweis (Phase 01b.6)

| Prüfgegenstand | Ausgeführter Befehl | Ergebnis | Nachweis |
| :--- | :--- | :--- | :--- |
| **Theme-Tests separat** | `./gradlew testDebugUnitTest --tests "com.rhz2026bandplaner.ThemeValidationTest"` | **10 passed, 0 failed** | Gradle Test-Runner |
| **Medien-Tests separat** | `./gradlew testDebugUnitTest --tests "com.rhz2026bandplaner.MediaValidationTest"` | **8 passed, 0 failed** | Gradle Test-Runner |
| **Unit-Tests (Gesamt)** | `./gradlew testDebugUnitTest --rerun-tasks` | **393 passed, 0 failed** | Gradle Test-Runner (22 XML-Berichte) |
| **Debug-Build** | `./gradlew app:assembleDebug` | **BUILD SUCCESSFUL** | Debug APK in `app/build/outputs/apk/debug/` |
| **Release-Build** | `./gradlew app:assembleRelease` | **BUILD SUCCESSFUL** | Release APK in `app/build/outputs/apk/release/` |
| **AndroidTest-Build** | `./gradlew app:assembleDebugAndroidTest` | **BUILD SUCCESSFUL** | AndroidTest APK in `app/build/outputs/apk/androidTest/debug/` |
