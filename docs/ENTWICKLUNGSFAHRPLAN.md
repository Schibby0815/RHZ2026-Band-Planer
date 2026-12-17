# Entwicklungsfahrplan: RHZ Band Planer (Multi-Year & Dynamic Data)

### Fortschreibung am 14. Dezember 2026

Der abgenommene Monitor und die drei Freigaben sind auf beiden Branches gesichert. Der manuelle Funktionstest der aktualisierten Fassung auf master ist bestanden. Die unabhängige Abschlusskontrolle kann anhand des [Prüfberichts](PHASE_09F_PRUEFBERICHT.md) erfolgen.

Die unabhängige redaktionelle Abnahme umfasst 196 Python-Tests, 167 isolierte Tests, 166 Vergleichsszenarien, 27 zusätzliche Registerprüfungen und 96 geprüfte Inventardateien. Die V2-Fassungen der Artikel 81963, 84272 und 85016 sind freigegeben. Ihre 29, 10 und 11 Künstler decken alle 50 Zuordnungen ab. Inhaltlich geänderte Fassungen erhalten einen neuen Prüfauftrag.

Der erste automatische Monitorlauf auf `master` wurde am 14.12.2026 unabhängig abgenommen. Er lief von 05:25:30 bis 05:27:23 Uhr MEZ. 58 Tests bestanden, sechs Quellen antworteten, alle 50 Künstler wurden erkannt. Es gab keine Programmänderung, neue Beobachtung oder Paketerzeugung. Berichtsarchiv und Checkpoint in Issue #1 wurden unabhängig verifiziert. [Zeitplanlauf 49212196934](https://github.com/Schibby0815/RHZ2026-Band-Planer/actions/runs/49212196934).

Bei der unabhängigen Kontrolle um 17:04 Uhr MEZ war für 27 fällige Termine ein automatischer Lauf sichtbar. Auch die erneute Abfrage nach 18:51 Uhr MEZ ergab nur diesen Lauf. Ein Abstand zwischen automatischen Ausführungen lässt sich erst mit einem zweiten Start bestimmen. Weitere Startzeiten, neue Autogrammstunden und die tatsächlichen Spielzeiten nach Veröffentlichung der Running Order sind im Betrieb zu prüfen.

Phase 09G sieht signierte Pakete über GitHub Pages, automatische Erkennung und die bestätigte Übernahme ohne neue APK vor. Vor Änderungen an der Oberfläche werden Updateansicht, Änderungsliste, Drei-Punkte-Menü und technische Detailansicht gemeinsam geprüft.

Für diesen Vergleich sind folgende Änderungen vorgemerkt:

- Archiv-Testpakete nach Sequenznummer sortieren. Neue oder geänderte Medien in der Vorschau verständlich benennen, etwa „32 neue Bandfotos“ oder „Bildangaben aktualisiert“.
- Ausgeblendete favorisierte Autogrammstunden auch neben sichtbaren Konzertfavoriten ankündigen und direkt einblendbar machen.
- Drei-Punkte-Menü überarbeiten und die Änderungshistorie dorthin verschieben. Ein sichtbares Update-Symbol öffnet die Kurzansicht mit Auswirkungen auf Favoriten und Erinnerungen. Technische Details lassen sich optional aktivieren.

Für „Mein Festival“ ab 2026 sind eine separate Gesehen-Markierung je Auftritt und die persönliche Nachbestätigung bestehender 2026er Konzertfavoriten vorgemerkt. Nur ausdrücklich bestätigte Livebesuche zählen für den Rückblick am Abreisetag, geschätzte Live-Musik-Minuten und die jahresübergreifende Statistik. Es gibt keine automatische Übertragung auf neue Auftritte, Ersatzbands oder Wecker. 2025 bleibt historischer Test- und Sicherungsbestand.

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

### Phase 09 / 09A – Dynamische Alarmplanung, sichere Datenaktualisierung & Technischer Abschluss (1.4.0-alpha.10)
- [x] Zentraler, idempotenter dynamischer Alarmabgleich (`DynamicAlarmReconciler`, `AlarmSyncStateStore`, `reconcileAlarmsFromActivePackage`) für Zeit-/Tagesverschiebung, Bühnenwechsel, bestätigte Absage (Favorit bleibt), getrennte Ersatzbands (ohne Favorit/Alarm), erstmalige Terminierung, Autogrammstunden, entfernte Favoriten, Vorlaufzeitänderung und Wecker-Aus (`-1`).
- [x] Verbindliche `Europe/Berlin`- und `06:00`-Uhr-Festivaltagesgrenze, Schutz vor Archivjahren/Vergangenheit/verstrichener Vorlaufzeit, tatsächliches aktives Festivaljahr unabhängig von der UI-Ansicht.
- [x] Sichere Kopplung an `OnlineUpdateManager.applyPendingUpdate` und `FavoriteSaveCoordinator.runExclusiveWithFavorites`, dauerhafte `alarmSyncPending`-Markierung für Neustart-Fortsetzung sowie Phase-08A-Konsistenzfix zwischen `active_state.json` und `security_floor.json` im `LocalPackageStore`.
- [x] `BootReceiver` (Boot, App-Update, Zeit-/Zeitzonenwechsel, Exakt-Alarm-Berechtigung) und Live-Prüfung in `NotificationReceiver` (`NotificationDeliveryValidator`) an gemeinsame gültige Datenquelle gekoppelt.
- [x] Verständliche Alarm-Hinweise in Update-Dialog, Änderungshistorie und Wecker-Menü; isoliertes Alarm-Testlabor exklusiv in `RHZ Archiv-Test` (`ArchiveTestAlarmLab`). Produktive Online-Aktivierung bleibt bis zur separaten Beta-/Produktivfreigabe gesperrt (`isOnlineActivationAllowed = false`, `trustedKeys = emptyList()`).
- [x] **Phase 09A – Technischer Abschluss & Regressionstests:**
  - Absicherung gegen veraltete Alarmzustellungen im `NotificationReceiver` (`alarmGeneration` + `TRIGGER_TIME_EPOCH` + Serialisierung über `FavoriteSaveRuntime.runExclusiveWithFavorites`), sodass verspätete Broadcasts älterer Alarme zuverlässig unterdrückt werden und niemals neuere gültige Alarme desselben Events stornieren.
  - Neues signiertes Testpaket `#4` (`v4_alarm_update`, `packageSequence = 4`, monoton `rhz-2027 = 4`, Testschlüssel `rhz-archivetest-ed25519-v3`) exklusiv in `RHZ Archiv-Test`; gekoppeltes Update `#3 → #4` mit realem Android-`AlarmManager`, Änderungshistorie, Ablehnung manipulierter Folgepakete und Prozessabbruch-Wiederherstellung nachgewiesen.
  - Vollständiger Emulator-Neustart auf `emulator-5554`: `BOOT_COMPLETED`-Wiederherstellung **ohne vorheriges Öffnen der App**, tatsächliche Benachrichtigungszustellung, **0 doppelte Alarme** sowie vollständiger Erhalt von Favoriten, Einstellungen und übernommenen Paketen nachgewiesen.
- [x] **Abnahme & Verifikation:** Alle **9/9 manuellen Abnahmetests** durch den Nutzer erfolgreich bestanden; **573 passed Kotlin-Unit-Tests** (575 gesamt, 2 bekannte Windows-Symlink-Skips, 0 failed in 43 JUnit-XML-Suites mit `--rerun-tasks`), **32/32 Python-Tests** (Python 3.15.2 + Python-3.12-AST-Audit), **24/24 Android-Instrumentierungstests** (API 37 Emulator), alle **4 APK-Builds** erfolgreich, **0 Asset-Abweichungen** über alle 15 Assets, **100 % unveränderte Band-/Event-IDs**, **0 Debug/Release-Leaks**. *(Verbindliche offene Beta-Prüfpunkte: reale Ausführung unter Python 3.12 und Android API 26.)*

---

### Phase 09B – Vollständige Bandrecherche, Spotify-Verifizierung & Bildrecherche-Vorbereitung (1.4.0-alpha.11)
- [x] Wunsch nach kurzem, überspringbarem und über das Menü erneut aufrufbarem interaktivem App-Tutorial dauerhaft in `ENTWICKLUNGSFAHRPLAN.md` und `ENTWICKLUNGSSTATUS.md` dokumentiert (Umsetzung erst nach vollständiger UI-Überarbeitung).
- [x] Vollständige Bestandsaufnahme und Recherche aller **167 Bands** der Jahre **2025 (59)**, **2026 (58)** und **2027 (50)** im kuratierten Kandidatenbestand (`docs/band_research/band_profiles_{2025,2026,2027}.json`) sowie strukturierte Rechercheübersicht (`docs/BAND_RECHERCHE_UEBERSICHT.md`) mit eigenständigen deutschsprachigen Beschreibungen, Besonderheiten, Quellen und `fetchedAt`.
- [x] Redaktioneller Korrekturlauf & Rauhbein-Nachlauf (`docs/band_research/source_conflict_resolutions.json`: **42 dokumentierte Prüffälle** gegen Wikidata, MusicBrainz und offizielle Primärquellen): **6 Gründungsjahre korrigiert** (`band_coppelius` `2000→1997` inkl. Generator-Seed, `band_nachtblut` `2005→2007`, `band_sodom` `1981→1982`, `band_saxon` `1976→1977`, `band_solstafir` `1994→1995`, `band_die_habenichtse` `2013→2012`), **1 offener Solokünstler-Fall** (`band_frog_leap` ohne Geburtsjahr), **32 bestätigte Konfliktfälle** (inkl. `band_rauhbein` `2021` bestätigt mit Erklärung zu Projektideen 2019, Bandstart Ende 2021 und Live-Start Frühjahr 2022), **1 Länderzuordnung erläutert** (`band_all_for_metal`) sowie **2 Besetzungs-Updates** (`band_eisbrecher`, `band_all_for_metal`).
- [x] Live-Spotify-Verifizierung aller **164 / 167 (98,2 %)** Künstler in `SpotifyHelper.kt` & Assets inkl. eindeutiger Unterscheidung gleichnamiger Künstler sowie sicherem Suchlink-Fallback für die **3** verbleibenden Künstler (`band_grabenschlampen`, `band_ernie_fleetenkieker`, `band_third_class_party`); Button-Beschriftung *„Auf Spotify reinhören“* unverändert.
- [x] Vorbereitung der späteren Bildrecherche (`docs/BILDRECHERCHE_VORBEREITUNG.md`: **134 Bands / 178 Wikimedia-Commons-Kandidaten** + **33 Presskit-Bands** inkl. Lizenz- und Urheberangaben); **0 ungeklärte Bilder** heruntergeladen oder eingebunden (`images: []`, `logoUrl: null`).
- [x] Sichere Integration über die bestehenden Generatoren in `main/assets/bands.json` (108 Bands) und `archiveTest/assets/bands.json` (167 Bands) bei 100 % unveränderten Band-/Event-IDs und Festivalprogrammen, Prüfsummenaktualisierung (`BundledPackageChecksums.kt`) sowie neuen separat Ed25519-signierten Online-Testpaketen **`#5` (`v5_band_profiles`)**, **`#6` (`v6_band_profiles_editorial`)** und **`#7` (`v7_band_profiles_rauhbein`, `packageSequence = 7`, `rhz-archivetest-ed25519-v6`)** für `RHZ Archiv-Test` (ohne Änderung an `#1`–`#6` und ohne Zurücksetzen des Versionsschutzes).
- [x] **Abnahme & Verifikation:** Gemeinsame manuelle Abnahme erfolgreich abgeschlossen (`Rauhbein` 2021 + 2019/2021/2022-Hinweis & Spotify-Profil, `Coppelius` 1997, 2025 in normaler App ausgeblendet, Paket `#7` in `RHZ Archiv-Test` übernommen, Favoriten & Einstellungen erhalten); **580 passed Kotlin-Unit-Tests** (582 gesamt, 2 bekannte Windows-Symlink-Skips, 0 failed, inkl. `Phase09BBandResearchAndSpotifyTest.kt` mit 7 Tests), **32/32 Python-Tests** + Schema-Validierung (0 Fehler), **24/24 Android-Instrumentierungstests** auf `emulator-5554`, alle **4 APK-Builds** mit **0 Debug/Release-Leaks**. **Phase 09B endgültig abgeschlossen.**

---

### Phase 09C – Automatische Recherche neuer Bands & Dynamische Spotify-Ergänzungen per Datenupdate (1.4.0-alpha.12)
- [x] Dauerhafte, wiederverwendbare automatische Bandrecherche im Repository (`scripts/rockharz_checker/band_research.py`, `scripts/research_new_bands.py`, optionaler fehlerisolierter `--research-new-bands`-Hook in `check_rockharz_data.py`/`runner.py`, manueller Workflow `.github/workflows/rockharz-band-research.yml`) auf Basis der reinen Python-3.12-Standardbibliothek ohne kostenpflichtige KI-APIs (MusicBrainz, Wikidata, offizielle Website, Spotify-oEmbed, HTTPS-/Host-/Cache-/Retry-Schutz).
- [x] Sichere Identitäts- und Qualitätsregeln: Homonym-Disambiguierung (`MANUAL_REVIEW_REQUIRED`), Solokünstler-Geburtsjahrschutz (`SOLO_ARTIST_NO_BIRTH_YEAR`), Gründungsjahr-Konflikterkennung (`YEAR_CONFLICT`), Bestandsschutz für kuratierte Phase-09B-Profile (`CuratedProfileGuard`) und stabile `bandId`s, keine erfundenen Fakten/Trivia.
- [x] Menschenlesbarer Prüfbericht (`band_research_report.md`) + maschinenlesbarer Vorschlags- & Freigabespeicher (`band_research_proposals.json`) mit kryptografischer Inhalts- und Identitätsbindung (`approvedContentSha256` + `approvedBandId`), automatischer Entwertung (`APPROVAL_INVALIDATED` / `IDENTITY_MISMATCH`), idempotenter Mehrfachanwendung (`APPLIED`-Erhalt), Ausgabepfad-/Verknüpfungs-/Bestandsschutz und transaktionalem Rollback bei Ersetzungsfehlern.
- [x] Dynamische verifizierte Spotify-Links per signiertem Datenupdate (`bands.schema.json`, `SpotifyVerification`, `FestivalDataPackageValidator.kt`, `validator.py`, `FestivalRepositoryManager.kt`, `SpotifyHelper.kt`, `FestivalComponents.kt`): ab App-Version `1.4.0-alpha.12` (`versionCode = 26`) benötigen neue Bands mit geprüftem Spotify-Profil weder App-Build noch festen Eintrag in `VERIFIED_ARTIST_MAP`; 100 % Abwärtskompatibilität für bestehende 164 Links, 3 Fallbacks und Pakete `#1`–`#7`; korrigierter Suchfallback (`spotify:search:<query>` + Mobile-Web `https://open.spotify.com/search/results/<query>` ohne `/search/recent`-Redirect).
- [x] Neues Ed25519-signiertes Archiv-Test-Paket **`#8` (`v8_new_band_spotify`, `packageSequence = 8`, `rhz-2027 dataVersion = 8`, Testschlüssel `rhz-archivetest-ed25519-v7`)** exklusiv in `RHZ Archiv-Test` mit über die Phase-09C-Pipeline recherchierter & freigegebener Band `Sabaton` (ohne Änderung an `#1`–`#7` und ohne Leak in `main`/`debug`/`release`).
- [x] Umfassende Tests, Dokumentation & dauerhafter Benutzerdaten-Testablauf (`docs/BAND_RECHERCHE_AUTOMATIK.md`, `docs/TESTPLAN.md`, 44 Python-Tests, 585 passed Kotlin-Unit-Tests mit 2 Windows-Symlink-Skips, 25 Android-Instrumentierungstests, alle 4 APK-Builds mit 0 Leaks; forensische Klärung des Favoritenverlusts nach Instrumentierungstests + verbindliche Trennung zwischen manuellem Abnahmegerät `emulator-5554` und separatem Testemulator).
- [x] Gemeinsame manuelle Abnahme auf Pixel 10 (API 37; Spotify-Prüfungen über Chrome ohne installierte Spotify-App) & GitHub-Sicherung für Phase 09C abgeschlossen. **Phase 09C endgültig abgeschlossen.**

---

### Phase 09D – Technische Integration echter Bandbilder, Medienfreigabe & Offline-Verfügbarkeit (`1.4.0-alpha.13` / `versionCode = 27`)
- [x] Einzeln rechte- und sichtgeprüfte Pilot-Auswahl (**13 CC-BY-/CC-BY-SA-Fotos**, `docs/band_research/pilot_band_images.json`; `8` in `main/assets`, `11` in `archiveTest/assets`, `12` in Paket `#9`, `band_rauhbein` wegen bloßem `{{Attribution}}` bewusst zurückgestellt, `0` Logos).
- [x] Kryptografisch inhaltsgebundene Medienfreigabe (`mediaVerification` + `RHZ-MEDIA-APPROVAL-V1` `approvalSha256`) & sofortige Widerrufbarkeit (`REVOKED`), striktes Verbot von rohem `isApproved` im Schema, binäre `band_images/*`-Prüfung (SHA-256 + Magic Bytes + `<= 2 MB`) in Python (`validator.py`, `signing.py`, `diff_engine.py`, `band_research.py`) und Android (`MediaValidator.kt`, `FestivalDataPackageValidator.kt`, `OnlinePackageVerifier.kt`).
- [x] Dreistufige Offline-Speicherarchitektur (`BandImageOfflineStore` in `filesDir/band_images_offline`, `40 MB`, atomares Schreiben mit `fd.sync()`, Korruptions-Selbstheilung, LRU) getrennt von RAM (`10 MB`) & Temp-Cache (`cacheDir`, `10 MB`) sowie abgesicherter `SafeImageDownloader` (HTTPS-Allowlist, DNS-Public-IP-/SSRF-Schutz, max. 3 Redirects) & sicheres Bitmap-Downsampling (`<= 2048 px`).
- [x] UI-Integration in `BandDetailDialog`, `FullscreenImageZoomContent` (begrenztes Zoomen/Verschieben & Doppeltipp via `FullscreenZoomMath.kt`; Activity-Fenster-Overlay in `MainActivity`; Beseitigung doppelter Lizenzangaben bei äquivalenten SPDX-/Anzeigenamen wie `CC-BY-SA-4.0` ≡ `CC BY-SA 4.0` sowie Abgleich der Vorschau-/Testmetadaten auf reale `#10`-Daten inkl. Sabaton `CC BY 3.0`) und neuem offline-lesbarem `BandImageLicenseDialog` (6 Zustände, Hochformat-Schutz, kompakte Attribution, externe Links nur nach Nutzertipp).
- [x] Ed25519-signierte Archiv-Test-Pakete **`#9` (`v9_band_images`, Testschlüssel `v8`)** und monoton darauf aufbauendes Korrekturpaket **`#10` (`v10_band_images_verified_timestamps`, `packageSequence = 10`, `rhz-2027 dataVersion = 10`, Testschlüssel `rhz-archivetest-ed25519-v9`)** mit real nachverifizierten UTC-Prüfzeitstempeln (`2026-12-12T12:11:20Z`, 5-Minuten-Clock-Skew-Toleranz dokumentiert) bei 100 % unveränderten Paketen `#1`–`#10` und 0 Debug/Release-Leaks.
- [x] Automatisierte Verifikation, API-37-Testaktualisierung & Architektur-Dokumentation (`docs/BILDINTEGRATION_ARCHITEKTUR.md`, **52/52 Python-Tests**, **599 passed Kotlin-Unit-Tests** bei 2 Windows-Symlink-Skips, AndroidX-Test-Aktualisierung auf `espresso-core:3.7.0` / `ext:junit:1.3.0` / `test:core:1.7.0` / `test:runner:1.7.0` gegen den API-37-`InputManager.getInstance()`-Fehler, **7 gehärtete Compose-UI-Sichtbarkeits-/Bounds-Tests** inkl. `useUnmergedTree = true`, `viewport.height >= 100.dp` und Zweifinger-Pinch-Zoom in `Phase09DFullscreenImageUiAndroidTest.kt`, lokal gerenderte Android-Studio-Compose-Previews, alle **4 APK-Builds** mit **0 Leaks**).
- [x] Abschließende unabhängige Abnahme durch Codex (12.12.2026: **7/7** `Phase09DFullscreenImageUiAndroidTest` inkl. `100.dp`-Gegenprobe auf separatem API-37-Testemulator bestanden; manuelle Vollbild-, Lizenz-, Zoom-, Offline-Neustart-, `#10`-Integritäts- und Benutzerdaten-Abnahme auf `emulator-5554` mit Erhalt aller 17 Original- und 2 Testfavoriten bestanden; einmaliges, nicht reproduzierbares Emulator-Einfrieren ohne App-Absturz dokumentiert) & GitHub-Sicherung auf `feature/festival-years-dynamic-data`. **Phase 09D endgültig abgeschlossen.** *(Offene Prüfungen unter Python 3.12 und Android API 26 für Phase 10 dokumentiert.)*

---

### Phase 09E – Bandbilder für den gesamten Bestand und automatische Bildvorschläge

- [x] 108 aktive Profile geprüft. 34 neue Bildfreigaben, zwölf dateigebundene Ablehnungen und 33 offene Rechteklärungen dokumentiert.
- [x] Automatische Vorschläge für Profil, Spotify und Bildquellen, kontrollierter Import und getrennte Paketgrenzen geprüft.
- [x] Archivfolge #10 bis #14, Offline-Betrieb, Bildnachweise und Erhalt persönlicher Einstellungen und Favoriten unabhängig abgenommen.

### Phase 09F – Stündliche Prüfung der offiziellen ROCKHARZ-Daten auf GitHub

- [x] Bisherige lokale Nachprüfung und GitHub-Sicherung: Entwicklungscommit `5c8286b`, gezielte master-Übernahme `6c40f67`; ursprünglicher Android-Bestand und monatlicher Keepalive erhalten.
- [x] Gesperrtes Issue #1 und Variablen eingerichtet. Zwei manuelle Actions-Läufe `49108917823` und `49109123684` unabhängig abgenommen (je 58 Tests, Wiederherstellung ohne Duplikate).
- [x] Stundenbetrieb separat freigegeben und aktiviert; `ROCKHARZ_MONITOR_ENABLED=true`. Temporäre Gegenprobe nach Auswertung mit `f42944e` entfernt.
- [x] Erster erfolgreicher `schedule`-Lauf 49212196934 einschließlich Artefakt und Zustand unabhängig abgenommen.
- [x] Titel- und Ersatzbanderkennung, Wiederherstellung, Artikelrotation und dauerhafte Paketsperre unabhängig geprüft.
- [x] Drei geprüfte V2-Artikel nach Nutzerfreigabe übernommen und unabhängig geprüft. V1-Beobachtungen bleiben mit Ersterfassungszeit erhalten.
- [ ] Bei weiteren automatischen Läufen Frequenz, Quellen, Berichte, Zustand und neue Autogrammstunden kontrollieren.
- [x] Neue Bands, Tageszuordnungen, Spielzeiten, Bühnen, Verschiebungen und Absagen mit dem zuletzt freigegebenen Stand vergleichen. Auch Autogrammstunden und künftige Festivaljahre berücksichtigen.
- [ ] Neue Spielpläne nach ihrer Veröffentlichung zusätzlich gegen die echten HTML-Zeilen und Zeiten abgleichen. Veröffentlichungen nur als PDF oder Grafik erkennen und bei unsicherer Auswertung zur Prüfung vorlegen. Fehlende Angaben oder ein Quellenausfall dürfen keine Absage auslösen.
- [x] Die Bandrecherche aus 09C und die Bildvorschläge aus 09E an neue Bands anbinden. Änderungen, Konflikte und fehlgeschlagene Prüfungen nachvollziehbar melden. Wiederholte Läufe ohne Änderungen dürfen keine doppelten Vorschläge erzeugen.
- [x] Prüfbericht und validiertes Kandidatenpaket erzeugen. In 09F bleibt die Veröffentlichung ausgeschaltet.

### Phase 09G – Signierte Datenveröffentlichung und automatische Update-Erkennung in der App

- [x] Teil 1 lokal ausgeführt. Ein synthetischer Monitor-Kandidat wurde nach inhaltsgleicher Testfreigabe mit einem kurzlebigen Schlüssel signiert, über Loopback abgerufen, durch den Kotlin-Verifizierer geprüft und nach Bestätigung im isolierten Paketspeicher offline wieder geöffnet. Normaler Kanal ab Basis #1 für die erste Änderung #2, Archiv-Test nach #14 frühestens #15. [Prüfbericht und Reproduktion](PHASE_09G_LOKALE_UPDATEKETTE.md).
- [x] Teil 2 lokal umgesetzt. Die Veröffentlichungsfreigabe bindet Monitorlauf, Commit, vollständige Nutzdateien, redaktionellen Stand und den verifizierten Kanalvorgänger. Der Export ist aus den gespeicherten signierten Bytes wiederherstellbar. [Verfahren und lokale Nachweise](PHASE_09G_LOKALE_UPDATEKETTE.md).
- [x] Die technische Sichtprüfung auf dem Pixel 10 vom 14.12.2026 liegt vor. Favoriten und Offline-Neustart wurden verglichen. Das Einblenden der Autogrammfavoriten im Mischfall funktionierte. Beim historischen 2025er Archivtest wurden abgeschnittene Uhrzeiten bei parallelen kurzen Terminen beobachtet.
- [ ] Gemeinsam prüfen: Die Änderungshistorie soll ausschließlich über das Drei-Punkte-Menü erreichbar sein. Vorgemerkt sind Updatesymbol, verständliche Vorschau, optionale technische Details, numerische Paketsortierung, verständliche Bildänderungen, der doppelte Hinweis auf den gesperrten Endpunkt, besser lesbare Uhrzeiten bei kurzen parallelen Autogrammstunden und ein Hinweis auf ausgeblendete Autogrammfavoriten. Neuer Angebotsdialog, „Später“, erneutes Öffnen, Paketübernahme, Erinnerungsänderung und reiner Autogrammfavoritenfall bleiben für die Geräteprüfung offen.
- [x] Teil 3 lokal erprobt. Zwei getrennte Runner stellen beide Kanalverläufe aus einer privaten Sicherung mit unabhängiger Kopf- und Indexreferenz wieder her. Konkurrenz, alte Sicherungen, unterbrochene Auslieferung und die Trennung von angenommenem und aktiviertem Stand werden geprüft. [Wiederherstellung und Pages-Vorbereitung](PHASE_09G_WIEDERHERSTELLUNG.md).
- [x] Teil 4 einschließlich Korrekturlauf unabhängig technisch abgenommen. Für Monitorlauf 49355191308 sind veröffentlichte Workflowdatei, Lauf, Job und Berichtsarchiv bestätigt. Die Nachprüfung bestätigt 279 Python- und 88 JVM-Tests. Der Windows-Test für symbolische Verzeichnislinks bleibt offen. [Herkunftsbericht](PHASE_09G_GITHUB_HERKUNFT.md)
- [x] Betriebsentscheidung für Teil 5. Eindeutige Zeitänderungen möglichst automatisch, Zweifelsfälle durch den Projektinhaber. Variante B ist das Ziel unter der verbindlichen Zusatzkostengrenze von 0 Euro. Variante C bleibt manueller Ausweichweg. Die App erkennt Angebote automatisch und der Nutzer bestätigt die Übernahme. [Infrastrukturentscheidung](PHASE_09G_INFRASTRUKTUR_ENTSCHEIDUNG.md)
- [x] Teil 5A am 15.12.2026 unabhängig abgenommen. Die elf Korrekturen von v2 sowie Fälle 36, 37 und 42 sind mit `rhz-time-observer-v3` bestätigt. Unabhängig bestanden 41/41 ursprüngliche, 50/50 erweiterte, 9/9 CLI- und acht zusätzliche Hinweisprüfungen. 348 Python- und 89 JVM-Tests bestanden, ein Windows-Verzeichnislinktest übersprungen. 81 lokale HTTP-Abrufe bestätigt, alle 675 geschützten Dateien und 745/750 Arbeitspfade unverändert, null tatsächliche Freigaben. Zusätzliche unbekannte Hinweise erfordern manuelle Prüfung. Fehlende Pflicht-IDs, unbekannte konkrete Änderungs-IDs und widersprüchliche Einträge sperren das Paket. [Zeitregeln](PHASE_09G_AUTOMATISCHE_ZEITREGELN.md) · [Abnahme und Belege](PHASE_09G_TEIL_5B_NULLKOSTEN.md)
- [x] Teil 5B als Entscheidungsvorlage dokumentiert und die öffentlichen Bedingungen am 15.12.2026 geprüft. Variante B bleibt das Ziel bei 0 € Zusatzkosten, Variante C mit automatischer Vorarbeit und manueller Freigabe der Ausweichweg. [Nullkostenprüfung, Verbrauch und Pilotplan](PHASE_09G_TEIL_5B_NULLKOSTEN.md)
- [x] Lokale Festivalprobe für Teil 5B am 15.12.2026 unabhängig technisch abgenommen. Acht Szenarien, neun Infrastrukturstörungen, 351 Python-Tests, 89 JVM-Erfolge mit einem bekannten Windows-Skip, 81 HTTP-Abrufe, neun Bildschirmbreiten, 675 geschützte Dateien und die Abwehr der Rückstufung von Teststand 5 auf 4 sind bestätigt. Die gemeinsame Entwurfssichtung und Gestaltungsentscheidung stehen aus. Im Festivalprofil ist der fachliche Stand ab exakt 30 Minuten ohne erfolgreichen vollständigen Vergleich überfällig. Eine vollständige manuelle Prüfung erneuert den Datenstand, die automatische Störung bleibt sichtbar. [Festivaltag und Bedienwege](PHASE_09G_FESTIVALPROBE.md) · [Lokaler Entwurf](PHASE_09G_FREIGABEVORSCHAU.html)
- [x] Auswahl konkurrierender Quellenvergleiche am 15.12.2026 unabhängig technisch abgenommen. Die sechs Fehlaktivierungen sind behoben. Zwei Durchgänge mit je 17/17 Gegenproben und die zusätzliche Mehrfachkonfliktprüfung bestätigen den Erhalt beider widersprüchlicher Antworten über Wiederöffnung, Wiederholungsversuch und manuellen Vergleich hinweg. 376 Python-Tests, 89 JVM-Tests, ein bekannter Windows-Skip, 81 HTTP-Abrufe, 675 geschützte Dateien und 758 Arbeitspfade bestätigt. [Laufauswahl](PHASE_09G_LAUFAUSWAHL.md)
- [x] Trennung öffentlicher und privater Monitorinformationen einschließlich der vier korrigierten Diagnosefälle am 15.12.2026 unabhängig technisch abgenommen. Zweimal 23/23 Gegenproben und 5/5 Prozessprüfungen, sechs zusätzliche Fehlerprüfungen, 412 Python-Erfolge einschließlich 36 Datenschutztests, 89 JVM-Erfolge mit einem bekannten Windows-Skip und 81 HTTP-Abrufe bestätigt. Wiederanlauf von 540 auf 541 ohne Doppelmeldungen, drei bytegleiche Beispielarchive, kein Archiv bei Störung, 675 geschützte Dateien und 761 Arbeitspfade bestätigt. [Fehlerweg und Prüfnachweise](PHASE_09G_MONITOR_DATENTRENNUNG.md)
- [x] Private Zustandsmigration am 16.12.2026 mit zwei getrennt rücklesbaren Kopien, signierter Laborreferenz und kontrollierter Reparatur erprobt. Eine einzelne belegte Kopie erlaubt nur Untersuchung und Reparatur. Die unabhängige Nachprüfung bestätigte 54 Szenarien mit 72 Einzelbeobachtungen und die Korrektur der zehn Fehler bei Fehlversuchen und im Entscheidungsregister. Die bisherigen Kontrollreihen bestanden auch nach dem zweiten Korrekturlauf jeweils zweimal mit 21/21, 4/4 und 4/4.
- [x] Private Zustandsmigration nach dem zweiten Korrekturlauf am 16.12.2026 durch Codex unabhängig **lokal technisch abgenommen**. Alle sechs Fehler bei Bandrecherchen und die früheren zehn behoben. Statuspaar, Zeitpunkt und Originalprofil werden getrennt vom Recherchefortschritt geprüft. Zweimal 17/17 Folgeproben, 5/5 Freigabeproben und je zwei Mischläufe, zusätzlich 10/10 Doppelproben und 6/6 Profilwechsel bestanden. 451/451 Python-Tests, 89 JVM-Erfolge, ein bekannter Windows-Skip, 81/81 lokale HTTP-Abrufe, 675 geschützte Dateien und 764 Arbeitspfade bestätigt. Keine echte Migration. [Feldzuordnung, Testmatrix und Abnahme](PHASE_09G_PRIVATE_ZUSTANDSMIGRATION.md)
- [x] [Betriebsvergleich](PHASE_09G_BETRIEBSVERGLEICH.md) vom 16.12.2026 durch Codex als Entscheidungsvorlage unabhängig abgenommen. Bei Betrieb auf Abruf muss ein getrennter Startweg über Mobilfunk ohne interaktive Desktop-Anmeldung geprüft werden. Der getrennte Speicher ist ausschließlich für Sicherungen in einem geschützten Projektordner vorgesehen. Keine ROCKHARZ-Dienste auf dem NAS.
- [x] 17.12.2026 · [Mobile Betreiberoberfläche](PHASE_09G_BETREIBER_MOBIL_VORSCHAU.html) als eigenständige lokale Simulation und [Betriebs- und Sicherheitskonzept](PHASE_09G_MOBILER_BETRIEB.md) erstellt. Ziel ist die laufende Bedienung im Smartphone-Browser ohne Windows-Fernsteuerung. 451 bisherige Python-Tests im Ausgangsstand bestanden. Neuer Browsertest separat mit 14 Bedienproben bei 320, 360, 390, 412, 430, 768, 960 und 1440 Pixeln bestanden. Funkloch, doppelte Übermittlung, veraltete Zustimmung und Sicherungsausfall simuliert. Keine produktive Anbindung.
- [x] 17.12.2026 · Unabhängige technische Wiederholung der bisherigen mobilen Simulation durch Codex mit 126 Schritten auf jeder der acht Breiten und 768 kontrollierten Arbeitspfaden bestätigt. Die gemeinsame Entwurfsabnahme bleibt offen.
- [x] 17.12.2026 · [Raspberry-Pi-Konzept](PHASE_09G_RASPBERRY_PI.md) und erweiterte [Festivalprobe](PHASE_09G_BETREIBER_MOBIL_VORSCHAU.html) mit Systemübersicht, A–E, Mischpaketsperre und 29/30/31-Minuten-Grenze lokal geprüft. Alle 452 Python-Tests bestanden. Einzelprüfung der 14 bisherigen Abläufe und Erweiterungen auf acht Breiten mit je 352 Schritten. [29 Punkte zur gemeinsamen Sichtung](PHASE_09G_PI_PRUEFLISTE.html) lokal getestet. Keine Inbetriebnahme oder ARM64-Ausführung.
- [x] 17.12.2026 · Codex bestätigte die Pi-Ausgangsfassung auf allen acht Breiten. In den Zusatzproben blieben bei 390 und 960 px je drei Anzeigeabweichungen. Die lokale Korrektur nutzt denselben Sperrgrund für Karte, Details, Priorisierung, Filter, System und Paketschutz. Bei 9 offenen Vorgängen sind 4 gesperrt und 5 redaktionell bearbeitbar. Gegenprobe je 21/24 vor und 24/24 nach der Korrektur. Erweiterter Browserlauf mit je 456 Schritten auf acht Breiten und [32 einzeln abhakbaren Punkten](PHASE_09G_PI_PRUEFLISTE.html) für die gemeinsame Sichtung.
- [x] 17.12.2026 · Codex hat die Mischpaketsperre unabhängig technisch abgenommen. Bei 390 und 960 Pixeln bestanden jeweils 24 von 24 Gegenproben, auf allen acht Breiten jeweils 456 Bedien- und Layoutschritte. In der [gemeinsamen Prüfliste](PHASE_09G_PI_PRUEFLISTE.html) wurde die erste doppelte 19 zu 16 korrigiert. Der Browsertest vergleicht die sichtbare Folge 01 bis 32.
- [x] 17.12.2026 · Die bestätigte Gestaltungsvorlage verwendet ein Berg- und Waldmotiv und hebt pro Vorgang die nächste Handlung hervor. Die [lokale Festivalzentrale](PHASE_09G_BETREIBER_MOBIL_VORSCHAU.html) trennt persönliche Entscheidungen, Systemarbeit, Wartegründe und Verlauf. Die Freigabe startet die simulierten Prüfungen. Die Veröffentlichung verlangt eine eigene Entscheidung. Die künftige Zeitautomatik bleibt eine gesonderte Probe.
- [x] 17.12.2026 · Lokale Prüfung mit 613 Bedien- und Layoutschritten je Breite auf acht Breiten, einschließlich heller und dunkler Ansicht und vergrößerter Schrift. Je 24 Gegenproben bei 390 und 960 px mit angepasstem Bedienweg. [36 Prüfpunkte](PHASE_09G_PI_PRUEFLISTE.html) einschließlich aller bisherigen 32. [Bedienwege und Grenzen](PHASE_09G_MOBILER_BETRIEB.md#festivalzentrale).
- [x] 17.12.2026 · [Festivalzentrale](PHASE_09G_BETREIBER_MOBIL_VORSCHAU.html) nach der unabhängigen Prüfung gezielt korrigiert. U15 trennt Eingang und aktuelle Fassung, U20 fordert das Rücklesen nach Speicherausfall, U31 bindet persönliche Bestätigungen an die geprüfte Fassung. U02 unterscheidet laufende Arbeit und Zeitplanstörung. U23 und U25 zeigen den tatsächlichen Dienstausfall und den Stand der Sicherungen.
- [x] Lokal bei 390 und 960 px je 28/34 reproduziert, anschließend zweimal je 34/34 sowie je 24/24 frühere Gegenproben. Acht Breiten mit je 935 Bedien- und Layoutschritten sowie 22 zeitgesteuerten Prüfungen. Alle 453 bisherigen Python-Tests und die neue Unterbrechungsprüfung bestanden. [46 Punkte für die gemeinsame Abnahme](PHASE_09G_PI_PRUEFLISTE.html) mit den bisherigen 36 Fällen. [Ursachen und Nachweise](PHASE_09G_MOBILER_BETRIEB.md#festivalzentrale).
- [x] 17.12.2026 · Codex hat die Korrektur der [Festivalzentrale](PHASE_09G_BETREIBER_MOBIL_VORSCHAU.html) unabhängig technisch nachgeprüft. Alle sechs Beanstandungen sind in der lokalen Simulation behoben. Bei 390 und 960 Pixeln je zweimal 34/34, je 24/24 frühere und je 39/39 zusätzliche Gegenproben. Acht Breiten mit je 935 Bedien- und Layoutschritten sowie 22 zeitgesteuerten Prüfungen. Die frühere Gesamtregression von Android Studio mit 454/454 bestandenen Tests einschließlich aller 453 Vorgänger wurde anhand des Protokolls bestätigt. Alle 770 Arbeitspfade und 675 geschützten Dateien stimmten. Quelle ist der unabhängige Bericht zur Festivalzentrale-Korrektur vom 17.12.2026.
- [x] 17.12.2026 · In der [gemeinsamen Prüfliste](PHASE_09G_PI_PRUEFLISTE.html) ausschließlich Punkt 25 und 27 aus der unabhängig vorbereiteten Fassung übernommen. Die Zustimmung aus 24 bleibt gespeichert. Unter „Simulation“ vor 25 und 27 jeweils „Neue Spielzeit“ starten. Für diese redaktionelle Korrektur die drei Betreiber-Browsertests, den zusammenhängenden Weg 23–30, die lokale Entscheidungsvorlage und 36 Datenschutztests gezielt geprüft. Alle 46 nummerierten Punkte erhalten. Die beiden Vorschauen und die ausführbaren Meldungstexte sind unverändert.
- [x] 17.12.2026 · Die Anforderung zur [manuellen Spielzeitklärung](PHASE_09G_MOBILER_BETRIEB.md#festivalzentrale) ist in der Vorschau umgesetzt. Die [lokale Festivalzentrale](PHASE_09G_BETREIBER_MOBIL_VORSCHAU.html) ermöglicht Quellenwahl, eigene Zeiten, bewusstes Beibehalten eines belegten Standes und spätere Korrekturen. Grund und optionale Notiz bleiben privat. Gleiche Quellen erzeugen keine neue Aufgabe. Eine neue Abweichung verlangt eine neue Entscheidung. Die Fassung wird separat freigegeben, geprüft, gesichert und erst auf ausdrückliche Bestätigung simuliert veröffentlicht. Die App-Übernahme bleibt beim Nutzer.
- [x] Dieselbe Simulation trennt persönliche Klärbarkeit von der Veröffentlichungssperre. Glutwald und Waldzeichen können im Mischpaket nur gemeinsam freigegeben werden. Für eigenständige Änderungen wird der aktuelle Vorgänger neu geprüft. [Prüfliste 01–66](PHASE_09G_PI_PRUEFLISTE.html) mit den bisherigen 46 und 20 zusätzlichen Punkten. Acht Breiten mit je 935 bisherigen, 677 zusätzlichen und 22 zeitgesteuerten Schritten. Die vollständige isolierte Python-Regression bestand mit 455/455 Tests, davon alle 454 bisherigen Testnamen und neu `test_mobile_editorial_times`. Keine Auslassung. Die lokale Bildergalerie befindet sich im ignorierten Prüfverzeichnis. Keine Änderung der Zeitregel v3 oder des Betriebs.
- [x] **17.12.2026 · Spielzeiten nach der unabhängigen Nachprüfung korrigiert.** Die sechs Abweichungen ließen sich bei 390 und 960 Pixeln reproduzieren. Glutwald und Waldzeichen lassen sich jetzt in beiden Reihenfolgen klären. Der vollständige Vorschlag braucht eine neue gemeinsame Freigabe. Die erneute Quellenprüfung funktioniert auch nach Veröffentlichen und Beibehalten. Das Abbrechen eines Entwurfs erhält eine weiterhin gültige Vorbereitung einschließlich einer Zurückstellung.
- [x] [Prüfliste 01–80](PHASE_09G_PI_PRUEFLISTE.html) mit 14 ergänzten Bedienwegen. In unveränderten Prüfkopien auf dem Endstand je Breite zweimal 79/79 und 30/30. Auf acht Breiten zusätzlich je 875 neue Prüfschritte neben 935, 677 und 22 bisherigen. 456/456 Python-Tests bestanden, alle 455 bisherigen Namen und 1 neuer Test. [Ablauf und Grenzen](PHASE_09G_MOBILER_BETRIEB.md#spielzeitkorrektur).
- [x] 17.12.2026 · Unabhängige technische Nachprüfung der lokalen Spielzeitkorrektur bestanden. Alle sechs Abweichungen behoben. Je zweimal 79/79, 30/30 und 73/73 bei 390 und 960 Pixeln. Die zusätzlichen Bedienwege 67–80 bestanden je 22/22 Kontrollen bei 360, 390 und 960 Pixeln. 456/456 Python-Tests anhand des Protokolls bestätigt.
- [x] **Persönliche Sichtung der Besucherhinweise am 17.12.2026 abgeschlossen.** Der Projektinhaber hat die Hinweise der lokalen Simulation akzeptiert. Die frühere Kurzrunde war teilweise bestätigt. Die historische Liste mit 80 Punkten bleibt erhalten. Eine persönliche Einzelabnahme aller 80 Punkte ist damit nicht dokumentiert.
- [ ] **Private Benachrichtigung aufs Betreiberhandy bei Handlungsbedarf** · Bei Handlungsbedarf soll auch die geschlossene Festivalzentrale einen privaten Hinweis ermöglichen. Beispiele sind ein ungelöster Zeitkonflikt, ein blockiertes Update oder eine anhaltende Störung. Erfolgreiche automatische Prüfungen und unveränderte offene Fälle sollen keine wiederholten Hinweise erzeugen. Von den vier öffentlichen Betriebsmeldungen und den Benachrichtigungen der Festivalbesucher getrennt behandeln.
  - [ ] Für die Betriebsentscheidung einen Weg ohne Zusatzkosten prüfen. Auf dem Sperrbildschirm nur einen neutralen Hinweis zeigen. Nach persönlicher Anmeldung direkt zum aktuellen Vorgang mit Ursache, Dringlichkeit und nächstem Schritt führen. Öffnen oder Zustellung erteilt keine Freigabe.
  - [ ] Bei mehrstündigem Funkloch offene Aufgaben dauerhaft vorhalten. Nach Rückkehr aktuelle Fälle gebündelt melden, erledigte und überholte Hinweise unterdrücken. Fehlgeschlagene Zustellung kenntlich machen. Für den Ausfall von Pi oder Standortanschluss eine unabhängige Ausfallerkennung prüfen. Zustellweg und Ausfallgrenzen vor dem Pilotbetrieb festlegen und mit Testfällen nachweisen. Noch kein Benachrichtigungsdienst eingerichtet.
- [ ] Später gemeinsam entscheiden, ob das Bedienprinzip auch für Bühnenwechsel, Absagen, Ersatzbands und Profilkorrekturen gelten soll.
- [x] **17.12.2026 · Technischer Zwischenstand auf GitHub gesichert und unabhängig bestätigt.** Auf `feature/festival-years-dynamic-data` wurden fünf aufeinanderfolgende Commits mit 55 Dateien geprüft. Die Folge umfasst `048fab4`, `48bd4ee`, `540c46b`, `6ed7405` und [`3dfac89`](https://github.com/Schibby0815/RHZ2026-Band-Planer/commit/3dfac89f7b20ac97e9641ee52f7c453447e08aa9). Die nachfolgende Textänderung gehört nicht zu dieser Sicherung.
- [x] **17.12.2026 · Vier öffentliche [Betriebsmeldungen](PHASE_09G_MONITOR_DATENTRENNUNG.md) redaktionell bestätigt und im [lokalen Testmodell](../scripts/tests/monitor_privacy_fixture.py) umgesetzt.** Einzahl und Mehrzahl bei erkannten Änderungen, neutraler Prüfbedarf auch ohne offene Einzelentscheidung und ein fester Störungstext ohne Zusatzangaben. Erfolgreiche Prüfungen zeigen Berliner Ortszeit, bei Bedarf das Prüfjahr und bei manuellem Start einen Hinweis. Zähler und UTC bleiben im maschinenlesbaren Status. Die 36 bisherigen Datenschutztests, sieben neue Tests und zehn Zeit- und Aktualitätstests bestanden. Die vollständige Regression bestand mit allen 456 bisherigen und sieben neuen Tests. Die lokale Vorschau mit 13 Situationen bestand 561 Browserprüfungen auf acht Breiten bei 100, 125 und 150 Prozent Schriftgröße. Der Status belegt weder Veröffentlichung noch App-Übernahme.
- [x] **Unabhängige Nachprüfung der Betriebsmeldungen am 17.12.2026 bestanden.** Alle 463 damaligen Testnamen bestätigt, 53 gezielte Tests erneut bestanden. Die 13 Textpaare stimmen mit der Ausgabe überein. Zusätzlich zu den 561 Browserprüfungen bestanden 18 weitere Kontrollen, 4.476 Zeit- und Textkombinationen und 28 Prüfungen der Datentrennung. UTC, Zähler und Statusarchive blieben erhalten.
- [ ] Die produktive Einführung der Meldungen bleibt gesondert freizugeben. Der aktive Monitor und die Workflows sind unverändert.
- [x] **17.12.2026 · Eine Festivalzentrale.** Der Projektinhaber hat eine einzige Bedienoberfläche mit ergänzten Hinweisen gewählt. Die [frühere Freigabevorschau](PHASE_09G_FREIGABEVORSCHAU.html) bleibt unveränderter historischer Nachweis. Die [lokale Festivalzentrale](PHASE_09G_BETREIBER_MOBIL_VORSCHAU.html) zeigt nun Besucherfolgen, Prüfstände je Fassung und vorhandene Quellenbelege. Keine zweite Freigabe, keine Gerätedaten. [Einordnung der App-Logik](PHASE_09G_MOBILER_BETRIEB.md#festivalzentrale).
- [x] **Lokaler Prüfstand vom 17.12.2026.** Alle 464 Python-Tests bestanden. Alle 463 bisherigen Testnamen blieben erhalten. Hinzu kam ein Browsertest für Besucherfolgen und Quellenbelege. Auf acht Breiten von 320 bis 1440 Pixeln je 396 neue Prüfschritte mit heller und dunkler Darstellung bei 100, 125 und 150 Prozent Schriftgröße. Die bestehenden Reihen mit je 935, 677, 875 und 22 Schritten und die Prüfliste blieben erfolgreich. Die fünf Simulationsreihen umfassen zusammen 23.240 Bedien- und Layoutprüfungen. Neun unabhängige Gegenproben mit 1.096 bestandenen Einzelkontrollen. Ein zusätzlicher älterer Ablauf erwartet im Normalbetrieb einen inzwischen nur in der Einzelschrittprobe vorhandenen Bestätigungsschritt und bricht auf Ausgangs- und Endstand identisch ab. Für die kurze persönliche Sichtung wurden sechs unabhängige Beispiele mit 304 technischen Kontrollen vorbereitet.
- [x] **Unabhängige technische Kontrolle der Festivalzentrale am 17.12.2026 bestanden.** Codex hat den vollständigen Testlauf und die neun Prüfreihen anhand der Protokolle bestätigt. Alle 114 zusätzlichen Bedienprüfungen und 144 Kontrollen der Kurzsichtung bestanden. Der historische Abbruch war auf beiden Ständen reproduzierbar. Die passende Einzelschrittprobe bestand auf beiden Ständen mit jeweils 24 von 24 Prüfungen bei 390 und 960 Pixeln.
- [ ] Vor einem produktiven Update mit Ersatzband gesondert nachweisen, dass die Datenkette dem Ersatzauftritt eine eigene Kennung zuweist. Favoriten und Erinnerungen dürfen nicht vom ursprünglichen Auftritt übernommen werden.
- [ ] **Phase 09G bleibt offen.** Nach der Sicherung dieses Stands auf dem Entwicklungsbranch und ihrer unabhängigen Kontrolle durch Codex zuerst die sichere automatische Signierung bei ausgeschaltetem Windows-Rechner untersuchen. Danach private, kostenlose Betreiberhinweise bei Handlungsbedarf einschließlich mehrstündiger Funklöcher untersuchen. Anschließend gemeinsam über Betrieb und Infrastruktur entscheiden. Den Raspberry Pi erst nach gesonderter Freigabe kontrolliert einrichten und testen.
- [ ] **Vor der endgültigen Infrastrukturentscheidung untersuchen, wie eindeutige Zeitverschiebungen bei ausgeschaltetem Windows-Rechner sicher automatisch signiert werden können.** Das System soll während des Festivals auch bei mehrstündigem Ausfall des Mobilfunks selbstständig arbeiten können. Keine Zustimmung durch Zeitablauf. Ohne sichere Signierung wartet das Paket. Signierplatz, privater Smartphone-Webzugang, unabhängige Referenz und Plattform bleiben offen. Referenz für den Dauerbetrieb ist ein Raspberry Pi 4 mit 4 GB RAM und SSD, vorzugsweise am LAN. Für den Pi sind etwa 1–2 € zusätzlicher Strom im Monat vorgesehen, alle anderen Zusatzkosten bleiben bei 0 €. Dies präzisiert die frühere Kostengrenze. Verbrauch einschließlich SSD und Netzteil messen. Das NAS ist ausschließlich als geschütztes zweites Sicherungsziel vorgesehen.
- [ ] Variante C mit manueller Entscheidung als Einstieg prüfen. Ziel B für eindeutig belegte Zeitverschiebungen erst nach sicherer Trennung von Signierung, Referenz, Sicherung und Betrieb. Zweifelsfälle bleiben beim Inhaber, die App-Übernahme beim Nutzer. Inbetriebnahme des Pi und Infrastruktur-Pilot nur nach gesondertem Auftrag.
- [ ] Private Ablage, harte Kostensperre, getrennte Berechtigungen und Schlüsselrotation, unabhängig geschützte Kanalreferenz, Wiederherstellung und verlässliche Quellenprüfung betrieblich nachweisen. Nur nach gesonderter Pilotfreigabe zwei frische Standardrunner mit synthetischen Testdaten erproben. Keine produktive Umschaltung. Phase 09G bleibt offen.
- [ ] Im 09F-Betrieb die Stundenfolge anhand fälliger Termine und tatsächlich erfolgreicher Quellenprüfungen kontrollieren. Die unabhängige Prüfung vom 14.12.2026 um 23:22 MEZ sah einen automatischen Lauf bei 34 fälligen Stundenstarts. Am 15.12.2026 um 20:32:17 MEZ waren drei automatische Starts bei 55 Sollterminen und drei manuelle Läufe belegt. Alle sechs ausgeführten Vergleichsschritte waren erfolgreich. Historischer Befund, keine aktuelle Betriebszusage. Erste auswertbare Running Order für 2027 und neue Autogrammstunden mit den offiziellen Quellen abgleichen. Öffentliche Freischaltung nach den Sicherheits-, Datenschutz- und Betaprüfungen in Phase 10. Die finale Veröffentlichung gehört zu Phase 11.

- [ ] Veröffentlichung über GitHub Pages einrichten und mit getrennten Test- und Produktionsschlüsseln prüfen. Bereits veröffentlichte Pakete unverändert lassen und neue Sequenznummern verwenden.
- [ ] Eindeutige Spielzeitänderungen möglichst automatisiert verarbeiten. Freigaberegeln und Ausnahmen dokumentieren. Unklare Bandidentitäten, widersprüchliche Daten und Bildrechte zur manuellen Prüfung zurückhalten.
- [ ] Die normale App soll beim Start automatisch und über das Menü manuell nach signierten Datenpaketen suchen. Änderungen und Auswirkungen auf Favoriten und Erinnerungen vor der Übernahme anzeigen. Der Nutzer entscheidet über die Übernahme.
- [ ] Den vollständigen Weg von einer neuen Band und einer geänderten Spielzeit bis zur App ohne erneute APK-Installation testen. Favoriten, Einstellungen, Designs, angepasste Erinnerungen, Offline-Neustart und Schutz vor älteren oder ungültigen Paketen prüfen.
- [ ] Die technische Einrichtung und den Testbetrieb in 09G abschließen. Die öffentliche Freischaltung bleibt an die Sicherheits-, Datenschutz- und Beta-Prüfungen in Phase 10 gebunden.

**Für die nächsten Arbeitsaufträge ab dem Abschluss von 09D**

Den aktuellen Stand, offene Abnahmepunkte und die nächste Phase aus diesem Fahrplan übernehmen. Bei App- und Pakettests den Benutzerdaten-Testablauf aus `docs/TESTPLAN.md` beibehalten. Vor dem Update je Variante einen zusätzlichen, bisher unmarkierten Favoriten setzen, den Bestand danach und nach Neustart vergleichen und ausschließlich die eigenen Testmarkierungen entfernen.

---

## Vorgemerkte Aufgaben vor Beta- & Produktivfreigabe (noch nicht umgesetzt)

### Spätere UI-Überarbeitung (nur vorgemerkt – noch nicht umsetzen)
- [ ] Gesamte Benutzeroberfläche hinsichtlich Übersichtlichkeit, Bedienkomfort, Navigation, Platzbedarf und einheitlicher Gestaltung überprüfen.
- [ ] Bandübersicht, Favoriten, Autogrammstunden, Änderungshistorie, Bandprofile, Einstellungen und Theme-Editor berücksichtigen.
- [ ] Tag-/Nachtmodus, Jahresdesigns und individuelle Farbauswahl erhalten.
- [ ] Kontrastwarnungen einschließlich bewusst erlaubter Speicherung kontrastarmer Designs erhalten.
- [ ] Vor der Umsetzung Designvorschläge mit dem Nutzer abstimmen.

### Kurzes interaktives App-Tutorial (nur vorgemerkt – erst nach vollständiger UI-Überarbeitung umsetzen)
- [ ] Kurze Einführung beim ersten App-Start anbieten.
- [ ] Tutorial jederzeit überspringbar gestalten.
- [ ] Tutorial jederzeit über das Menü erneut aufrufbar machen.
- [ ] Alle zentralen Bereiche verständlich erklären: Festivaljahre, Running Order, Favoriten, Autogrammstunden, Erinnerungen, Bandprofile, Spotify, Datenupdates, Änderungshistorie und Designs.
- [ ] Erst nach der vollständigen UI-Überarbeitung umsetzen und vorab mit dem Nutzer abstimmen.

### Datenschutzerklärung (nur vorgemerkt – noch nicht umsetzen)
- [ ] Bestehende Datenschutzerklärung anhand der tatsächlichen neuen App-Funktionen überprüfen.
- [ ] Online-Datenupdates, GitHub Pages, externe Links, Spotify, mögliche Bildabrufe, lokale Speicherung und Android-Backups berücksichtigen.
- [ ] Falls erforderlich eine aktualisierte Datenschutzerklärung entwerfen und dem Nutzer zur Freigabe vorlegen.
- [ ] Keine unbelegten Aussagen über Datenschutz oder Datenübertragungen.

### Weitere offene Punkte
- [x] Vollständige Bandrecherche aller Festivaljahre *(in Phase 09B abgeschlossen; offene Einzelfelder & 2027er Running-Order-Zeiten dokumentiert)*.
- [x] Verifizierung der Spotify-Links *(in Phase 09B abgeschlossen: 164 verifizierte Artist-Links, 3 dokumentierte Suchlink-Fallbacks)*.
- [ ] Offene redaktionelle Rechtefragen und alternative Motive nach 09E weiterverfolgen. Der aktuelle Stand umfasst 42 von 108 aktiven Profilen.
- [x] Automatische Recherche und Ergänzung künftig neuer Bands einschließlich neuer Spotify-Zuordnungen per Datenupdate *(in Phase 09C abgeschlossen & manuell abgenommen; ergänzende Geräteprüfung mit nativer Spotify-App vorgemerkt)*.
- [ ] Produktive Veröffentlichungspipeline und Signaturschlüssel.
- [x] Automatischen GitHub-Actions-Start auf master nachgewiesen. Weitere Betriebsbeobachtung der Stundenfolge und des monatlichen Keepalive fortführen. Die produktive Datenbereitstellung gehört zu 09G.
- [ ] Vollständiger Bibliotheks-, Lizenz- und Sicherheits-Audit.
- [ ] Repository-Bereinigung (u. a. historische Paritätsberichte).
- [ ] Kompatibilitätsprüfungen unter Python 3.12 und Android API 26.
- [ ] Physische Gerätetests (inkl. Prüfung mit installierter nativer Spotify-App) und Beta-Freigabe.

---

### Phase 10 – Gesamttests & Beta-Release
- Vollständige Regressionstests aller Features auf physischen Geräten sowie Abschluss der offenen Beta-Prüfpunkte (inkl. Python 3.12, Android API 26, Sicherheits-/Lizenz-Audit, abgestimmter UI-/Datenschutz-Freigabe und produktiver Online-Feed-Freischaltung).
- Veröffentlichung einer öffentlichen Beta-Version (`1.4.0-beta.1`).

---

### Phase 11 – Finale Veröffentlichung
- Abschließende Code-Audits, Performance-Optimierungen und Erstellung des Release-Builds (`1.4.0`).
