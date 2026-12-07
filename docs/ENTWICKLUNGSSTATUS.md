# Entwicklungsstatus: RHZ Band Planer

Dieses Dokument dient als lebender Entwicklungsbericht und wird nach jeder abgeschlossenen Phase aktualisiert.

---

## 1. Aktueller Projektstand

- **Entwicklungsphase:** `Phase 01 – Datenmodell und stabile IDs`
- **App-Version (`versionName`):** `1.4.0-alpha.2`
- **Build-Nummer (`versionCode`):** `16`
- **Git-Branch:** `feature/festival-years-dynamic-data`
- **Vorgänger-Commit-SHA:** `9dba7e6e9edda8da511759e5d974386dd4d29a14`
- **Letzter stabiler Tag:** `v1.3.0-beta.2` (historisch unverändert)

---

## 2. Status der Entwicklungsaufgaben

### Abgeschlossene Aufgaben (Phase 01)
- [x] Versionserhöhung in `app/build.gradle.kts` auf `1.4.0-alpha.2` (`versionCode = 16`).
- [x] Implementierung der neuen Kotlin-Datenmodelle in `DynamicFestivalModels.kt`:
  - `Band` (jahresübergreifende Entität mit Herkunft, Genre, Beschreibungen, Links und Medien)
  - `FestivalEvent` (Veranstaltungs-Slot mit Typ, Datum, Start-/Endzeit, Bühne, Status und Ersatzband-Referenz)
  - `FestivalYearData` (Festivaljahr mit Programmschema)
  - `BandImage`, `LicenseInfo`, `DataSourceRef` (Medien & Quellen)
  - `ThemePreset`, `ColorSet`, `UserThemeSettings` (Theme-System)
  - `ChangeLogEntry` (Änderungsverfolgung)
- [x] Implementierung von `StableIdGenerator` mit kollisionssicherem CRC32 Notification-ID Hash.
- [x] Implementierung von `FestivalDataValidator` zur UI-unabhängigen Schema- & ID-Prüfung.
- [x] Implementierung von `FavoritesMigrationHelper` zur Abbildung der 2026er Alt-IDs (`"1".."56"`, `"sig_1".."sig_40"`).
- [x] Erstellung einer neuen Test-Suite (`FestivalDataModelTest.kt`) mit 14 neuen Unit-Tests (**insgesamt 30 Unit-Tests passed**).
- [x] Erfolgreiche Verifikation von Debug-Build (`assembleDebug`) und Release-Build (`assembleRelease`).

### Nächster konkreter Entwicklungsschritt
- **Phase 02 – Lokale JSON-Datenquelle und Migration:** Umstellung der Festivaldaten auf `festival_data_2026.json`, Einbau eines JSON-Parsers und produktive Favoriten-Migration.

---

## 3. Bekannte Probleme & Offene Punkte
- Keine bekannten Fehler. Alle 30 Unit-Tests und beide Build-Varianten (Debug & Release) laufen fehlerfrei.

---

## 4. Test- & Buildnachweis (Phase 01)

| Prüfgegenstand | Ausgeführter Befehl | Ergebnis | Nachweis |
| :--- | :--- | :--- | :--- |
| **Unit-Tests** | `./gradlew testDebugUnitTest` | **30 passed, 0 failed** | Gradle Test-Runner (16 Alt + 14 Neu) |
| **Debug-Build** | `./gradlew clean app:assembleDebug` | **BUILD SUCCESSFUL** | Debug APK in `app/build/outputs/apk/debug/` |
| **Release-Build** | `./gradlew app:assembleRelease` | **BUILD SUCCESSFUL** | Release APK in `app/build/outputs/apk/release/` |
