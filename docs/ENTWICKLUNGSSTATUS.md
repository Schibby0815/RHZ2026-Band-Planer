# Entwicklungsstatus: RHZ Band Planer

Dieses Dokument dient als lebender Entwicklungsbericht und wird nach jeder abgeschlossenen Phase aktualisiert.

---

## 1. Aktueller Projektstand

- **Entwicklungsphase:** `Phase 01b.7 – Teil C2: Tatsächlichen Originaldatenvergleich abschließen` (Abgeschlossen)
- **App-Version (`versionName`):** `1.4.0-alpha.2`
- **Build-Nummer (`versionCode`):** `16`
- **Git-Branch:** `feature/festival-years-dynamic-data`
- **HEAD-Commit-SHA:** `a43d401f0d42c676e0ddc6fcd86af14c0ef4607f`
- **Letzter stabiler Tag:** `v1.3.0-beta.2` (historisch unverändert)

---

## 2. Status der Entwicklungsaufgaben

### Abgeschlossene Aufgaben (Phase 01 bis Phase 01b.7 Teil C2)
- [x] Versionserhöhung in `app/build.gradle.kts` auf `1.4.0-alpha.2` (`versionCode = 16`).
- [x] Implementierung der neuen Kotlin-Datenklassen in `DynamicFestivalModels.kt` (`Band`, `FestivalEvent`, `FestivalYearData`, `ThemePreset`, etc.).
- [x] **Phase 01b.1 – Zentrales ID-Register (`CentralIdRegistry.kt`):** Eindeutige Zuweisung von Künstler- und Event-Identitäten.
- [x] **Phase 01b.2 – Persistente Alarm-ID-Registratur (`AlarmIdRegistry.kt`):** Entkoppelte Persistenz mit `SharedPreferencesBackend`.
- [x] **Phase 01b.3 – Gezielte Fehlerkorrektur & Favoriten-Migration (`Legacy2026IdentitySeed.kt`, `FavoritesMigrationHelper`):** Unveränderlicher Identitätsbestand mit 58 Bands und 96 Events.
- [x] **Phase 01b.4 – Datenvalidator & kontextbezogene Alarmberechtigung (`FestivalDataValidator.kt`):** Härtung von `validate()` und `isEventAlarmSchedulableContextually`.
- [x] **Phase 01b.5 – JSON-Schemas, Integration & Paketabsicherung:**
  - Strikter Importpfad, Schema-Validierung aller 6 JSON-Schemas, Mehrinstanzen-Garantie in `CentralIdRegistry`, All-or-Nothing Datenpaketvalidierung (`FestivalDataPackageValidator`).
- [x] **Phase 01b.6 – Theme- und Medienmodelle:**
  - WCAG-Kontrastberechnung (`ThemeValidator.kt`), Theme-Auswahlmodell (`UserThemeSettings`), Medien- & Quellenvalidierung (`MediaValidator.kt`), Offline-Cache-Schlüssel (`ImageCacheKeyGenerator`).
- [x] **Phase 01b.7 – Teil C2: Tatsächlichen Originaldatenvergleich abschließen:**
  - **Präziser Originaldatenabgleich (`Original2026DataParityTest.kt`):** 100 % Parität aller 96 Einzelveranstaltungen (56 Konzerte, 40 Autogrammstunden) und 58 Künstlerstammdaten direkt gegen `rockharz2026Bands` unter Nutzung von `LEGACY_TO_NEW_EVENT_ID_MAP`; inklusive Negativtest für Einzel-Event-Mutation.
  - **Maschinelle Git-Tag-Analyse (`scripts/analyze_historical_tags.py`):** Automatisiertes Python-Skript erzeugt `docs/historical_tags_report.json` über alle 10 historischen Git-Tags (`v1.0` bis `v1.3.0-beta.2`); Beleg für Omission von Quellcode in `v1.0.2` & `v1.0.3`.
  - **Migrationstest (`HistoricalFavoritesSafetyTest.kt`):** Aufruf der produktiven `FavoritesMigrationHelper.migrateLegacyUserFavorites`-Funktion; Nachweis der Isolierung mehrdeutiger Konflikte (IDs 21 & 24) bei unbekannter Herkunft.
  - **Zeitumstellung & DST-Grenzfälle (`FestivalTimeZoneSafetyTest.kt`):** Gaps (Frühling), Overlaps (Herbst), exakte Tagesgrenze `05:59:59` vs `06:00:00`, identische Start/Endzeit und Mitternachts-Sets.
  - **Testergebnis:** **451 Unit-Tests in 28 Testklassen passed, 100 % GREEN**.
  - Verifikation aller 25 geschützten Baseline-Testdateien aus Teil B2 mit identischen SHA-256-Prüfsummen.
  - Verifikation aller Build-Varianten (`assembleDebug`, `assembleRelease`, `assembleDebugAndroidTest`).

### Nächster konkreter Entwicklungsschritt
- **Phase 01b.7 Teil D:** Bibliotheks-Sicherheitsprüfung, Android-Laufzeitprüfung, Datenschutz & GitHub-Sicherung.

---

## 3. Verbindliche offene Punkte für Teil D (Abschlussprüfung)
- **Begrenztes Einlesen von Dateien statt `readBytes()`:** (Teil D).
- **Sofortiger Abbruch des Verzeichnisdurchlaufs bei Limitüberschreitung:** (Teil D).
- **Symlink-Sicherheit inklusive Verzeichnislinks:** (Teil D).
- **Strikte Trennung formaler Medienvalidität und tatsächlicher Nutzungsfreigabe:** (Teil D).
- **Unsichere URLs aus nutzbaren Daten entfernen bzw. sperren:** (Teil D).
- **Bibliotheks-Sicherheitsprüfung:** Audit der eingebundenen Bibliotheken (Jackson, networknt) (Teil D).
- **Tatsächliche Android-Laufzeitprüfung:** Ausführung des Test-APKs auf einem physischen Android-Gerät (Teil D).
- **Datenschutzprüfung & GitHub-Sicherung:** (Teil D).

> [!CAUTION]
> Keine produktive JSON-Umstellung oder SharedPreferences-Migration, solange diese Freigabepunkte offen sind.
