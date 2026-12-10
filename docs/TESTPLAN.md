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
- [x] **Eigene Farben, übersteuerbare Kontrastwarnung, Speicherung, Neustart, Abbrechen & Rückkehr zur Automatik:** Gültige Farben mit ausreichendem Kontrast speichern direkt ohne Rückfrage; strikte Blockierung ungültiger `#RRGGBB`-HEX-Werte beim Speichern (auch bei Übersteuerung) und Laden (Fallback auf `DEFAULT_ROCKHARZ`); übersteuerbare Kontrastwarnung über separaten, kontrastisolierten Bestätigungsdialog (*„Geringer Farbkontrast“* mit *„Weiter bearbeiten“* und *„Trotzdem speichern“*); bestätigte Niedrigkontrast-Designs bleiben nach App-Neustart und Hell-/Dunkel-Umschaltung unverändert erhalten; Bedienoberfläche des Theme-Editors (sowie Info-Dialog bei kontrastarmen eigenen Farben) im sicheren Standarddesign bei individueller Live-Vorschau; verlustfreie Übernahme von `is_dark_mode`; unveränderter Zustand bei Abbrechen; jederzeitige Rückkehr zum Standard-/Jahresdesign; automatische Jahresdesigns und Presets erfüllen weiterhin strikt WCAG AA ohne Warnungen.
- [x] **Theme-Editor Ergonomie, produktive Zustandsverwaltung & Hochformat (`Phase06BThemeEditorControlsTest.kt` & `ThemeEditorAndOrientationAndroidTest.kt`):** Prüfung der Pfeil-Sichtbarkeit und Scroll-Offset-Begrenzung (`HorizontalScrollableStripWithArrows`), direkte Offset-zu-Farbton-Abbildung (Tippen & Ziehen auf dem Regenbogen inkl. Randbegrenzung), verlustfreie HSV/HEX-Synchronisation, produktive `CustomColorEditorState`-Regressionstests über **alle 7 Farbrollen getrennt im Hell- und Dunkelmodus** (inkl. Nachweis, dass Farbtonänderungen über einen persistenten Callback ausschließlich die gewählte Rolle der aktiven Palette ändern und niemals die Akzentfarbe oder Gegenpalette überschreiben), Speichern & erneutes Öffnen aller 14 Farben, beide Dialogentscheidungen (`ThemeSaveConfirmationState`) & Neustart-Persistenz bei geringem Kontrast sowie Manifest-Prüfung der Hochformat-Sperre (`ActivityInfo.SCREEN_ORIENTATION_PORTRAIT`).
- [x] **Favoritenmigration, serialisierte Speicherung, Lebenszyklus, Fehlerfälle & Alarm-Stabilität (`Phase06ThemeAndMigrationTest.kt` & `FavoriteSaveCoordinatorRegressionTest.kt`):** Abgesicherte Interim-ID-Migration für 2025/2026/2027 inkl. bereits migrierter 2026er Bestände; strikte FIFO-Persistierung schneller aufeinanderfolgender Favoritenänderungen; Überleben ausstehender Commits nach Trennen des UI-Listeners (Activity-Wechsel/Rotation); Pufferung und Nachlieferung von Speicher-/Alarmfehlern nach Activity-Neuerstellung; Verwerfung veralteter Fehlerergebnisse (`FavoriteSaveCoordinator.shouldApplyResult`), damit neuere erfolgreiche Änderungen nicht überschrieben werden; strikte Trennung von Speicher- und Alarmfehlern (`storageErrorMessage` vs. `alarmErrorMessage` ohne Rollback bei reinem Alarmfehler); Lesefehler-Schutz ohne Überschreiben oder `emptySet()`-Verlust bestehender/unbekannter Favoriten; sofortige Fehlermeldung bei abgelehnter Queue-Einreihung; Ausnahmefestigkeit des Workers ohne dauerhaftes Blockieren von `awaitIdle()`; Ablehnung veralteter Schreibvorgänge pro Jahr; korrekte Jahreszuordnung bei Jahreswechseln; dauerhafter Erhalt unbekannter/nicht mehr zuordenbarer Favoriten ohne Wiederherstellung bewusst entfernter bekannter Favoriten; Alarmabgleich erst nach erfolgreichem Commit; Speichersperre bei Commit-Fehler; strikte `bandId`-Bindung bei Spotify-Links; einheitliche 06:00-Uhr-Tagesgrenze und Nachweis unveränderter Alarme bei Theme-Wechseln.

---

## 2. Test-Durchführung & Test-Suites
- **Automatisierte Unit-Tests:** `./gradlew :app:testDebugUnitTest --rerun-tasks` (mit anschließender Auswertung der JUnit-XML-Dateien und SHA-256-Asset-Prüfsummenvergleich vor/nach dem Testlauf).
- **Aktueller Teststand (Phase 06 endgültiger Abschluss / `1.4.0-alpha.7` / `versionCode = 21`):**
  - **Unit-Tests (`testDebugUnitTest`):** **540 passed, 2 skipped, 0 failed** (542 gesamt in 40 XML-Test-Suites, XML-verifiziert).
  - **Gründe für die 2 übersprungenen Tests (tatsächliche JUnit-XML-Auswertung):**
    1. `FestivalDataPackageValidatorTest#testDirectoryValidation_rejectsSymbolicDirectoryLinks` — `AssumptionViolatedException` (*OS verweigert die Erstellung symbolischer Links* unter Windows ohne Entwicklermodus/Admin-Recht).
    2. `FinalReleaseGateTest#testReleaseGate_symbolicLinksRejection` — `AssumptionViolatedException` (*OS verweigert symbolische Links* unter Windows ohne entsprechende Berechtigung).
  - **Neu in Phase 06 / 06B:** `Phase06ThemeAndMigrationTest.kt` (11 Tests), `FavoriteSaveCoordinatorRegressionTest.kt` (13 Tests), `Phase06BThemeEditorControlsTest.kt` (10 Tests) sowie `ThemeEditorAndOrientationAndroidTest.kt` (4 Instrumentierungstests).
  - **Asset-Prüfsummenvergleich vor/nach Testlauf:** 15 Asset-Dateien (Main + ArchiveTest), 0 Abweichungen, 0 Triggerdateien; 100 % Band-/Event-ID-Parität gegenüber `1.4.0-alpha.6`.
  - **Android-Instrumentierungstests (`connectedDebugAndroidTest` auf `emulator-5554`):** **16 passed, 0 failed**.
  - **Build-Varianten-Tests:** `./gradlew :app:assembleDebug :app:assembleRelease :app:assembleArchiveTest :app:assembleDebugAndroidTest` — alle 4 Builds erfolgreich; `android:screenOrientation="portrait"` in allen drei Merged-Manifests (`debug`, `release`, `archiveTest`) bestätigt.
  - **Vollständige Manuelle Abnahme (29/29 erfolgreich bestanden):**
    - Phase 06: **9/9**
    - Phase 06B Bedienkomfort: **8/8**
    - Farbkorrektur und Hochformatsperre: **5/5**
    - Übersteuerbare Kontrastwarnung: **7/7**
- **Historischer Zwischenstand (Phase 01b.7 Teil C2):** 451 Unit-Tests passed, 0 failed (inkl. 25 geschützter Kerntestdateien).
- **Gerätetests:** Manuelle und skriptgestützte Prüfungen auf echten physischen Testgeräten in Phase 10.
