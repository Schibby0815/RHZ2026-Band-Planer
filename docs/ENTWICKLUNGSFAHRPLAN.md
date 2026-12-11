# Entwicklungsfahrplan: RHZ Band Planer (Multi-Year & Dynamic Data)

Dieses Dokument beschreibt die phasenweise Umsetzung des Projekts. Jede Phase wird als eigenständiger Entwicklungsabschnitt umgesetzt, getestet, dokumentiert und committet.

---

## Übersicht der Entwicklungsphasen

### Phase 00 – Projektvorbereitung & Architekturgrundlagen (1.4.0-alpha.1)
- [x] Ausgangsstand sichern & Feature-Branch `feature/festival-years-dynamic-data` erstellen.
- [x] Versionserhöhung auf `1.4.0-alpha.1` (`versionCode = 15`).
- [x] Erstellung der verbindlichen Vorgaben: `ANFORDERUNGEN.md`, `ENTWICKLUNGSFAHRPLAN.md`, `DATENARCHITEKTUR.md`, `ENTWICKLUNGSSTATUS.md`, `TESTPLAN.md`.
- [x] Ausführen der bestehenden Unit-Tests & Debug-Build.

---

### Phase 01 – Datenmodell und ID-Struktur (1.4.0-alpha.2)
- [x] Entwurf der neuen Kotlin-Datenklassen (`Band`, `FestivalEvent`, `FestivalYearData`, `ChangeLogEntry`).
- [x] Trennung von zeitloser Band-Entität und zeitgebundenem Festival-Event.
- [x] Definition der stabilen ID-Konventionen (`band_heavysaurus`, `evt_rhz_2026_band_heavysaurus_live_1`).
- [x] **Phase 01b.1 – Zentrales ID-Register (`CentralIdRegistry.kt`):**
  - Eindeutigkeit und Zuordnung von Künstler- und Event-Identitäten.
- [x] **Phase 01b.2 – Persistente Alarm-ID-Registratur (`AlarmIdRegistry.kt`):**
  - Persistenzschicht `AlarmIdStorage` mit `SharedPreferencesBackend`.
  - Speicher-Validierung (`validateRawStorageMap`) und Prozess-Sperre (`lockedStorageIds`).
- [x] **Phase 01b.3 – Gezielte Fehlerkorrektur & Favoriten-Migration:**
  - Fester Identitätsbestand (`Legacy2026IdentitySeed.kt`) mit 58 Bands und 96 Events.
  - Strikte Mapping-Validierung vor Migration.
  - Behandlung historischer Konflikte (Alt-IDs 21 und 24).
- [x] **Phase 01b.4 – Datenvalidator, strikter Importmodus & kontextbezogene Alarmberechtigung:**
  - Härtung von `FestivalDataValidator.validate`: Kompatibilitätsmodus (`strictMode = false`) und Strikter Importmodus (`strictMode = true`).
  - Strikte Ersatzband-Referenzrichtung (`CANCELLED` -> Ersatz-Event).
  - Exakte Festivaltagesgrenze `06:00 Uhr` Ortszeit.
- [x] **Phase 01b.5 – JSON-Schemas und Integration:**
  - Strikte Schema-Validierung, Mehrinstanzen-Garantie, All-or-Nothing Paketimport.
- [x] **Phase 01b.6 – Theme- und Medienmodelle:**
  - WCAG-Kontrastberechnung (`ThemeValidator.kt`), Theme-Auswahlmodell (`UserThemeSettings`), Medien- & Quellenvalidierung (`MediaValidator.kt`), Offline-Cache-Schlüssel (`ImageCacheKeyGenerator`).
- [x] **Phase 01b.7 – Teil C2: Tatsächlichen Originaldatenvergleich abschließen:**
  - Originaldatenabgleich (`Original2026DataParityTest.kt`), maschinelles Git-Tag-Skript (`scripts/analyze_historical_tags.py`), Favoriten-Migrationstest (`HistoricalFavoritesSafetyTest.kt`), Zeitzonentest (`FestivalTimeZoneSafetyTest.kt`).
  - **451 Unit-Tests passed, 100 % GREEN**.
- [ ] **Phase 01b.7 – Teil D: Finale Verifikation & GitHub-Sicherung:**
  - Bibliotheks- & Laufzeitprüfungen, Datenschutz & GitHub-Sicherung.

---

### Phase 02 – Lokale JSON-Datenquelle & Favoriten-Migration
- Umstellung der bisherigen festen Liste `rockharz2026Bands` auf lokale JSON-Assets (`festival_data_2026.json`).
- Strikte Parsing-Anbindung über `JsonSchemaValidator` und `JsonDataParserValidator`.
- Verlustfreie Migration bestehender SharedPreferences-Favoriten (`favorite_bands`) auf das neue Event-ID-Schema nach Freigabe der historischen App-Versionsprüfung.

---

### Phase 03 – Jahresauswahl & Archivansicht
- [x] Einbau des zweizeiligen Layouts mit zentriertem App-Titel und Steuerungszeile in die App-TopBar.
- [x] Dynamisches Jahres-Dropdown-Menü mit aktuellem Jahr, Archivkennzeichnung und Unterstützung von 2025, 2026, 2027.
- [x] Dynamische Startjahr-Auswahl (`determineDefaultYear`) für kalten App-Start.
- [x] Jahresspezifische Favoritenspeicherung (`favorite_bands_$year`).
- [x] Isolierung der Alarmplanung auf das aktive Festivaljahr; Vermeidung unbefugter Alarmänderungen durch UI-Jahreswechsel.
- [x] **493 Unit-Tests passed, 100 % GREEN**.

---

### Phase 04 – Integration ROCKHARZ 2027 (1.4.0-alpha.5)
- [x] Absicherung Ausgangsstand & Reproduzierbarkeit (LF-Zeilenumbrüche, Generator-Löschschutz, Request-ID-Härtung).
- [x] Import aller 50 offiziell am 19.11.2026 bestätigten Bands für ROCKHARZ 2027 (07.07. – 10.07.2027).
- [x] Wiederverwendung bestehender `bandId`s für wiederkehrende Künstler und Erzeugung neuer stabiler `eventId`s.
- [x] Kaltstart-Standardjahr ROCKHARZ 2027 und UI-Hinweis („Running Order noch nicht veröffentlicht“).
- [x] Alphabetische Tages-Sortierung für unvollständig terminierte Bands; keine unberechtigten Alarme.
- [x] Erstellung aller 4 Build-Ziele (`assembleDebug`, `assembleRelease`, `assembleArchiveTest`, `assembleDebugAndroidTest`).
- [x] **495 Unit-Tests passed, 12 Android-Instrumentierungstests passed, 100 % GREEN**.

---

### Phase 04 – Import der bestätigten 2027er Bands
- Erstellung der initialen JSON-Datei für das Festivaljahr 2027 (`festival_data_2027.json`).
- Einpflegen aller bereits vom Festival verifizierten Bands für 2027.
- Behandlung von Bands ohne bekannte Tages- oder Uhrzeitzuweisung ("Bands ohne Tageszuordnung").

---

### Phase 05 – Erweiterte Bandprofile, Offline-Bild-Cache & Technischer Abschluss (Phase 05E)
- [x] Erweiterung des `BandDetailDialog` um Herkunft, Gründungsjahr, Genre, Subgenres, ausführliche Beschreibungen, Trivia und verifizierte Spotify-Links.
- [x] Einbindung von Bandfoto/Logo, Herkunftsflagge und interaktivem Vollbild-Bildbetrachter (`FullscreenImageZoomDialog`) mit Pinch-to-Zoom.
- [x] Robuster Offline-Bild-Cache (`ImageCacheManager`) mit Fallback-Platzhaltern und isolierter Medienvalidierung (`MediaValidator`).
- [x] Technischer Abschluss (Phase 05E): Erhaltung stabiler Identitäten (Týr `band_tyr`), strikte Spotify-Kombinationsprüfung (`isVerifiedArtistCombination`), doppelter Generierungs-Schutz, Validierungs-Garantie, Soll-Prüfsummen-Harmonisierung und 100 % Testabdeckung.

---

### Phase 06 – Theme-Editor & Jahresdesigns (1.4.0-alpha.7)
- [x] Erweiterung von `RockharzPlanerTheme` um dynamische Farbschemata (`ExtendedFestivalColors`, Status-/Navigationsleiste, vollständige Ersetzung fest hinterlegter Oberflächenfarben).
- [x] Erstellung verifizierter Jahres-Presets für 2025, 2026 und 2027 (Wayback Machine & Live-Webseite) sowie 4 alternativer Presets (*ROCKHARZ Standard – Grün*, *Inferno – Rot/Orange*, *Steel – Blau/Stahlgrau*, *Purple Metal – Violett*) mit jeweils eigenen Hell- und Dunkelpaletten.
- [x] Implementierung des Theme-Editors (`ThemeEditorDialog`, geöffnet per langem Druck auf das Sonne/Mond-Icon sowie über den Info-Dialog) mit mehrzeiliger, unmittelbar sichtbarer Modusauswahl (`FlowRow`, kein horizontales Scrollen).
- [x] Automatik-Modus (Jahreswechsel aktualisiert Design), globale manuelle Presets, Custom-Color-Picker (HSV + HEX) für alle 7 `ColorSet`-Rollen getrennt für Hell/Dunkel, Live-Vorschau, Echtzeit-WCAG-Prüfung und sichere Persistenz (`ThemeSettingsManager`).
- [x] Gezielte Qualitätsvorarbeiten & abgesicherte serialisierte Favoritenspeicherung (`FavoriteSaveCoordinator` + `FestivalRepositoryManager.saveFavorites` mit Erhalt unbekannter Favoriten, `bandId`-gebundener Spotify-Prüfung, einheitlicher 06:00-Uhr-Tagesgrenze und IO-Auslagerung).
- [x] **Phase 06B – Ergonomie, Farbwähler-Korrektur, übersteuerbare Kontrastwarnung, Hochformat & Lebenszyklus-Härtung:** Fixierte Live-Vorschau inkl. Hell-/Dunkel-Umschalter (kompakt bei kleinem Display/Tastatur), direkt interaktiver Regenbogen-Farbwähler mit `rememberUpdatedState` & zentraler Zustandsverwaltung (`CustomColorEditorState`) für alle 7 Farbrollen in Hell/Dunkel, antippbare und automatisch ausblendende Scroll-Pfeile, übersteuerbare Kontrastwarnung mit kontrastisoliertem Bestätigungsdialog (*„Geringer Farbkontrast“* mit *„Weiter bearbeiten“* / *„Trotzdem speichern“*) und kontrastgeschützter Editor-Bedienoberfläche inkl. Neustart-Persistenz und jederzeitiger Rückkehr zum automatischen Jahresdesign bei weiterhin strikter Ablehnung ungültiger HEX-Codes, Hochformat-Sperre (`android:screenOrientation="portrait"` in Debug/Release/ArchiveTest inkl. Doku zu OS-Großdisplay-Grenzen ab Android 16+) sowie prozessgebundener, ausnahmesicherer `FavoriteSaveRuntime`/`FavoriteSaveCoordinator` mit Activity-Neuerstellungs-Fehlerpufferung, Verwerfung veralteter Fehlerergebnisse, getrennter Speicher-/Alarmfehlerbehandlung und Lesefehler-Schutz. **Alle 29 manuellen Abnahmetests** erfolgreich bestanden (Phase 06: 9/9, Phase 06B Bedienkomfort: 8/8, Farbkorrektur & Hochformatsperre: 5/5, übersteuerbare Kontrastwarnung: 7/7).
- [x] **540 Unit-Tests passed (2 skipped wegen OS-Symlink-Rechten unter Windows, 0 failed), 16 Android-Instrumentierungstests passed, alle 4 Builds erfolgreich. Phase 06 endgültig abgeschlossen.**

---

### Phase 07 / 07A – Automatischer ROCKHARZ-Datenchecker, Absicherung & GitHub Actions Vorbereitung (1.4.0-alpha.8)
- [x] Untersuchung der tatsächlichen offiziellen ROCKHARZ-Datenquellen (`robots.txt`, WP REST API v2, Bandübersicht, Tagesaufteilung, Running Order, Autogrammstunden, Absagen/Ersatzbands) und Dokumentation in `docs/DATENQUELLEN_ROCKHARZ.md`.
- [x] Plattformübergreifendes Python-Prüfscript (`scripts/check_rockharz_data.py` & `scripts/rockharz_checker/`, pure stdlib, Python-3.12-AST-geprüft) für Dry-Run, Änderungsbericht, 4 Zeitstempel, Schema-/Fachregel-Validierung und Kandidatenerzeugung (`candidate_package/` mit `publishedAt: null`) bei striktem ID-, Profil-, Korrektur-, Baseline-, Pfad-, Symlink-, Stale-Candidate- und Archivschutz.
- [x] Phase-07A-Härtung: Unscharfe Namensvergleiche nur als `MANUAL_REVIEW`-Vorschläge, expliziter Alias `IGELS VS. SHARK` → `band_igel_vs_shark`, Blockierung mehrdeutiger/historischer/undatierter/widersprüchlicher Absagen, stabiler `detectedAt` bei wiederholter Erkennung sowie Erkennung isolierter Festivaldaten- und Programmstatus-Änderungen.
- [x] Minimaler, kostensparender GitHub-Actions-Workflow (`.github/workflows/rockharz-data-check.yml`: `cron: "17 * * * *"`, `workflow_dispatch`, `contents: read`, Commit-SHA-Pinning, `persist-credentials: false`, ohne Android-Builds) sowie Einrichtungs-, Kontingent-, Hosting- und korrigiertes Phase-08-Sicherheitskonzept mit vollständig signiertem Paketindex (`docs/GITHUB_ACTIONS_EINRICHTUNG.md`).
- [x] **26 Python-Script-Tests + 542 Kotlin-Unit-Tests (2 bekannte Windows-Symlink-Skips, 0 failed) + 16 Android-Instrumentierungstests + alle 4 APK-Builds + Live-Dry-Run gegen `rockharz-festival.com` bestanden.** *(Hinweis: Produktive Veröffentlichung auf GitHub Pages mit vollständig signiertem Paketindex und persistenter Zustandsfortschreibung folgt erst in Phase 08.)*

---

### Phase 08 / 08A – Dynamische Online-Datenupdates, Änderungshistorie & Technischer Abschluss (1.4.0-alpha.9)
- [x] Gezielte Absicherung des Datencheckers vor Online-Nutzung (keine ungeprüfte Slot-Vererbung bei Ersatzbands, kein Wiederanlegen bereits abgesagter Events, kein Positionsraten bei mehrfachen Bandauftritten, persistente veröffentlichte Baseline).
- [x] Kryptografisch signierter Paketindex (Ed25519 über alle Paketdateien, BouncyCastle `bcprov-jdk18on` konfiguriert für `minSdk = 26`, Schlüsselwechsel-Konzept, keine privaten Produktionsschlüssel im Repo/APK).
- [x] Nicht-blockierende Online-Update-Prüfung beim App-Start & manuelle Prüfung, Dialog *„Festival-Update verfügbar“* im aktiven App-Design (inkl. Favoriten-Betroffenheitshinweis & *Später*-Rückstellung), sichere atomare lokale Übernahme mit Staging, Rückfallpaket und Offline-Garantie (produktive Aktivierung bis Phase 09 gesperrt).
- [x] Jahresbezogene Ansicht *„Änderungen“* (neueste zuerst, filterbar, Bisher/Neu, Quellenangaben, Favoriten-Kennzeichnung, Bandprofil-Navigation, Duplikatschutz, 4 Zeit-/Versionsangaben, Offline- & Rückfall-Status).
- [x] Vorbereitete Signier- & Veröffentlichungspipeline (`.github/workflows/rockharz-data-publish.yml`, `scripts/publish_rockharz_package.py`) ohne GitHub-Pages-Aktivierung oder Veröffentlichung.
- [x] **Phase 08A – Technischer Abschluss & Restkorrekturen:** Korrekte Aktualisierung von `lastSuccessfulCheckAt` erst nach vollständiger Signatur-/Integritäts-/Paketprüfung; dauerhafter ausfallsicherer Rollback- & Equivocation-Schutz (`PackageSecurityFloor` in `security_floor.json` + Backup-SharedPreferences, kein Zurücksetzen bei lokalem Rückfall); Verwerfen veralteter Update-Angebote & paralleler/verspäteter Prüfergebnisse (`OnlineUpdateSessionTracker`); SHA-256-Prüfung des exakt bestätigten Pakets (`confirmedPackageIndexSha256`) sowie serialisierte Paketaktivierung und Favoritenspeicherung (`FavoriteSaveCoordinator.runExclusiveWithFavorites` + `activationMutex`).
- [x] **Abnahme & Verifikation:** Alle **10/10 manuellen Abnahmetests** durch den Nutzer bestanden; **32 Python-Tests** (lokales Python 3.15.2 + Python-3.12-AST-Audit) + **554 passed Kotlin-Unit-Tests** (556 gesamt, 2 bekannte Windows-Symlink-Skips, 0 failed in 42 XML-Suites) + **18/18 Android-Instrumentierungstests** (API 37 Emulator) + alle **4 APK-Builds** bestanden; **0 Testartefakte** in Debug-/Release-APK; **0 Asset-Änderungen**. *(Offene Beta-Freigabeprüfungen: reale Ausführung unter Python 3.12 sowie Ed25519-/Aktivierungsprüfung auf Android API 26.)*

---

### Phase 09 – Dynamische Alarmplanung bei Datenänderungen
- Automatische Anpassung von Alarmen bei Zeitverschiebungen (Stornierung alt, Einplanung neu).
- Automatische Stornierung von Alarmen bei abgesagten Bands.
- Schutz der Favoriten bei Bandaustausch (keine automatische Übertragung).

---

### Phase 10 – Gesamttests & Beta-Release
- Vollständige Regressionstests aller Features auf physischen Geräten.
- Veröffentlichung einer öffentlichen Beta-Version (`1.4.0-beta.1`).

---

### Phase 11 – Finale Veröffentlichung
- Abschließende Code-Audits, Performance-Optimierungen und Erstellung des Release-Builds (`1.4.0`).
