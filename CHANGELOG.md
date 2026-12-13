# Changelog - RHZ Band Planer

Alle wesentlichen Änderungen an diesem Projekt werden in dieser Datei dokumentiert.

---

## [1.4.0-alpha.14] – 13.12.2026 (Phase 09E, Code 28)

- 34 freigegebene Bandfotos ergänzen die acht aktiven Pilotfotos. Zwölf Ablehnungen sind an die geprüfte Datei gebunden. Bei 33 weiteren positiv gesichteten Motiven bleibt die redaktionelle Rechteklärung offen.
- Signierte Folgepakete verwenden lokal verifizierte Bilddateien erneut. Paket #12 ergänzt 32 Fotos, #13 zwei weitere. #14 korrigiert unter anderem die Maße bei Jinjer auf 700 × 467 Pixel und verwendet alle 46 Archivbilder erneut.
- Beide App-Updates von Alpha 13 auf Alpha 14, die Archivfolge #10 bis #14 und der Offline-Neustart wurden auf dem Pixel 10 unabhängig abgenommen. Favoriten, Design und Einstellungen blieben erhalten. [Abnahme und Prüfgrenzen](docs/TESTPLAN.md)

## [1.4.0-alpha.13] - 12.12.2026 (Phase 09D: Technische Integration echter Bandbilder, Medienfreigabe & Offline-Verfügbarkeit – Abgeschlossen)

### 🖼️ Phase 09D – Geprüfte Bandfotos, Medienfreigabe & persistente Offline-Verfügbarkeit (`versionCode = 27`)

1. **Einzeln geprüfte Pilot-Bandfotos & strikte Rechteprüfung (`docs/band_research/pilot_band_images.json`, `docs/BILDINTEGRATION_ARCHITEKTUR.md`):**
   - **13 einzeln rechte- und sichtgeprüfte Wikimedia-Commons-Bandfotos** (`960px`-JPEGs unter `CC BY` / `CC BY-SA 2.0–4.0` mit vollständiger SPDX-ID, Urheber, Lizenz-URL, Quell-URL und Bearbeitungshinweis; `0` generische `Attribution`-Dateien, `0` Bandlogos).
   - **8 gebündelte Pilotfotos** in `app/src/main/assets/band_images/` (*Heavysaurus*, *Feuerschwanz*, *Kreator*, *Doro*, *Arch Enemy*, *Accept v1*, *Gutalax*, *Coppelius*), **11 gebündelte Pilotfotos** in `app/src/archiveTest/assets/band_images/` (zusätzlich 2025: *Apocalyptica*, *Aephanemer*, *Powerwolf*) sowie **2 Update-Pilotfotos** im signierten Archiv-Test-Paket `#9` (*Sabaton* neu & *Accept v2* aktualisiert).
   - `band_rauhbein` bewusst zurückgestellt und ohne Bild belassen, da sämtliche Commons-Dateien dort nur das generische `{{Attribution}}`-Template ohne standardisierte CC-Lizenz tragen.

2. **Kryptografisch inhaltsgebundene Medienfreigabe, Widerruf & Paketvalidierung (`bands.schema.json`, `DynamicFestivalModels.kt`, `JsonDataParserValidator.kt`, `MediaValidator.kt`, `FestivalDataPackageValidator.kt`, `validator.py`, `signing.py`, `diff_engine.py`, `band_research.py`):**
   - Neues optionales `mediaVerification`-Objekt (`status: VERIFIED | REVOKED`, `verifiedBandId`, `verifiedImageId`, `verifiedSha256`, `verifiedAt`, `approvalSha256` nach `RHZ-MEDIA-APPROVAL-V1`, `sourceUrl`, `revokedAt`, `revocationReason`); rohes `isApproved` bleibt im JSON-Schema strikt verboten (`additionalProperties: false`) und wird ausschließlich zur Laufzeit nach erfolgreicher Prüfung auf `true` gesetzt.
   - Binäre `band_images/*`-Dateien vollständig in `package_index.json`, `BundledPackageChecksums.kt`, `AssetFestivalRepository.kt`, `OnlineUpdateManager.kt` und `diff_engine.py` integriert (Größenlimit `<= 2 MB`, JPEG/PNG/WebP Magic Bytes, SHA-256-Bindung, keine verwaisten Dateien).
   - Sichere Isolierung unfreigegebener, manipulierter und widerrufener Bilder (`unapprovedImagesMap`, `invalidImagesMap`, `revokedImagesMap`) sowie sofortiges Entfernen widerrufener Bilder bei Paketaktivierung (`FestivalRepositoryManager.kt`).
   - Vorbereitete Recherche- & Freigabe-Schnittstellen in `band_research.py` (`ImageResearchCandidate` mit fester Sperre `is_auto_publishable = False`, `evaluate_image_candidate_for_review`, `build_verified_media_entry`, `build_revoked_media_entry`).

3. **Persistenter Offline-Speicher, abgesicherter HTTPS-Downloader & UI-Integration (`ImageCacheModels.kt`, `LocalPackageStore.kt`, `SafeOnlineHttpClient.kt`, `FestivalComponents.kt`):**
   - Klare Trennung von RAM-Cache (`10 MB`), temporärem OS-Cache (`cacheDir/band_image_cache`, `10 MB`) und dediziertem persistentem Offline-Speicher (`filesDir/band_images_offline`, `BandImageOfflineStore`, `40 MB`, atomares Schreiben mit `fd.sync()`, SHA-256-/Magic-Byte-Prüfung, automatische Löschung korrupter Dateien, LRU-Verdrängung).
   - `SafeImageDownloader` (HTTPS-Only, Host-Allowlist `upload.wikimedia.org`, `thumb.wikimedia.org`, `schibby0815.github.io`, DNS-Public-IP-/SSRF-Schutz, max. 3 validierte Redirects, `<= 2 MB`-Limit) sowie sicheres Bitmap-Downsampling (`<= 2048 px`).
   - `BandDetailDialog`, `FullscreenImageZoomContent` / `FullscreenImageZoomDialog` und neuer offline-lesbarer `BandImageLicenseDialog` (6 Ladezustände, Hochformat-Schutz ohne abgeschnittene Köpfe, kompakte Quellen-/Lizenzzeile, `Bildinfo & Lizenz`-Badge, externe Links nur nach Nutzertipp).

4. **Signierte Archiv-Test-Pakete `#9` & `#10` (`v9_band_images`, `v10_band_images_verified_timestamps`, `OnlineUpdateEnvironment.kt`) & technische Korrekturläufe:**
   - **Paket `#9` (`v9_band_images`):** Monoton über `#8` (`packageSequence = 9`, `rhz-2027 dataVersion = 9`, Testschlüssel `rhz-archivetest-ed25519-v8`, `20` signierte Paketdateien): 12 geprüfte Bandfotos (*Sabaton* neu + Phase-09C Spotify-Direktlink erhalten, *Accept* auf v2 mit neuem SHA-256 aktualisiert, *Dust Bolt* als unfreigegebener Kandidat sicher isoliert, *Rauhbein* bildfrei).
   - **Korrekturläufe (Vollbild-Zoom, Activity-Fenster-Overlay, Lizenz-Deduplizierung, UTC-Zeitstempel & API-37-Instrumentierungstests):**
     - `FullscreenZoomMath.kt`, `FestivalComponents.kt`, `MainActivity.kt`, `FestivalScreens.kt`, `ChangeHistoryScreen.kt`: striktes achsenunabhängiges Begrenzen des Verschiebebereichs (`0f` bei `1x`, kein Herausschieben aus dem Viewport), Nachklemmen beim Herauszoomen (`-`/Pinch-out) und Viewport-Wechsel, zuverlässiges `Reset` und konfliktfreier Doppeltipp (`1x ↔ 2.5x`). Ablösung des Compose-1.7-`Dialog`-Fensters durch ein direktes Activity-Fenster-Overlay (`BandDetailDialog(useActivityWindowOverlay = true)` + `FullscreenImageZoomContent` mit `WindowInsets.safeDrawing` & getrennt scrollbarer Bildunterschrift; Portrait-Sperre bleibt erhalten).
     - **Lizenz-Deduplizierung & `#10`-Metadatenabgleich (`FullscreenZoomMath.formatAttributionLine`, `FestivalComponents.kt`, `Phase09DFullscreenImageUiAndroidTest.kt`):** Gleichwertige SPDX- und Anzeigenamen-Schreibweisen (`CC-BY-SA-4.0` ≡ `CC BY-SA 4.0`, `CC-BY-3.0` ≡ `CC BY 3.0`, `CC0-1.0` ≡ `CC0 1.0`, Groß-/Kleinschreibung & Trennzeichen) werden zuverlässig erkannt, sodass `Sven Mandel / CC-BY-SA-4.0, via Wikimedia Commons` auf *Accept v1*, *Accept v2* und *Feuerschwanz* ohne doppeltes `· CC BY-SA 4.0` erscheint; unterschiedliche Versionen, Lizenzbedingungen oder Portierungen bleiben strikt getrennt. Previews, Tests und Doku auf reale `#10`-Metadaten abgeglichen (`Sabaton`: `CC BY 3.0`, `Sven Mandel`: `Sven Mandel / CC-BY-SA-4.0, via Wikimedia Commons`).
     - **API-37-Espresso-Fix & gehärtete UI-Tests (`gradle/libs.versions.toml`, `app/build.gradle.kts`, `Phase09DFullscreenImageUiAndroidTest.kt`):** Ausschließliche Aktualisierung der AndroidX-Testabhängigkeiten (`espresso-core:3.6.1 → 3.7.0`, `ext:junit:1.2.1 → 1.3.0`, neu explizit `androidx.test:core:1.7.0` & `androidx.test:runner:1.7.0`) behebt den API-37-Fehler `NoSuchMethodException: android.hardware.input.InputManager.getInstance []`. UI-Tests auf `useUnmergedTree = true`, dynamische `ROOT`-Messung, Host-Displaydichte bei `fontScale = 1.8f`, wiederhergestellte Mindesthöhe `viewport.height >= 100.dp` und einen 7. Test für echte Zweifinger-Pinch-Zoom- & Pan-Gesten erweitert.
     - Reale physische Nachverifikation aller 13 Pilotfotos mit echten Live-UTC-Prüfzeitstempeln (`2026-12-12T12:11:20Z`), dokumentierte 5-Minuten-Clock-Skew-Toleranz (`300 s`) sowie monoton signiertes Archiv-Test-Paket **`#10` (`v10_band_images_verified_timestamps`, `packageSequence = 10`, `rhz-2027 dataVersion = 10`, Testschlüssel `rhz-archivetest-ed25519-v9`)** bei 100 % unveränderten Paketen `#1`–`#10`.

5. **Abschließende Verifikation & unabhängige Abnahme (Phase 09D abgeschlossen):**
   - **Eigene Prüfungen:** **52/52 Python-Tests** (inkl. 8 Phase-09D-Tests in `scripts/tests/test_band_media.py`), **599 passed Kotlin-Unit-Tests** (601 gesamt, 2 bekannte Windows-Symlink-Skips, 0 failed in 46 XML-Suites, inkl. 14 Phase-09D-Tests in `Phase09DBandImagesAndOfflineTest.kt`), lokal gerenderte Compose-Previews mit korrigierten `#10`-Metadaten, alle **4 APK-Builds** (`debug`, `release`, `archiveTest`, `debugAndroidTest`) erfolgreich mit **0 Leaks** (in `app-release-unsigned.apk` und 0 Archiv-/Testdateien in `app-debug.apk`), `git diff --check` sauber, Pakete `#1`–`#10` unverändert.
   - **Unabhängige Prüfung & Abnahme durch Codex (12.12.2026):**
     - Manuelle Abnahme auf Pixel 10 (`emulator-5554`, API 37): Update beider App-Varianten unter Erhalt aller 17 ursprünglichen Favoriten + 2 Testfavoriten (*Dust Bolt 2027* & *Dropkick Murphys 2027*), Einstellungen, Designs, Jahresauswahl und Erinnerungsoptionen; Vollbildprüfung von *Accept v1*, *Accept v2*, *Sabaton*, *Heavysaurus* und *Feuerschwanz* mit vollständigen, einmaligen Urheber-/Lizenzangaben oberhalb der Gestenleiste; Zoom, Pan, Doppeltipp, Reset und Lizenzdialog; Offline-Neustart beider Varianten; SHA-256-Integrität aller 12 Bilder des aktiven Pakets `#10`. *(Beobachtung: Beim ersten Öffnen des Dialogs für Accept v1 fror einmal die Emulatoranzeige ohne App-Absturz oder ANR-Meldung ein; nach vollständigem Emulator-Neustart nicht reproduzierbar, Ursache offen.)*
     - Automatisierte Android-Instrumentierungstests auf separatem API-37-Testemulator (`840×1024 px`, `160 dpi`): **7/7 Tests** in `Phase09DFullscreenImageUiAndroidTest` inkl. Zweifingerzoom bestanden (`19,402 s`); Gegenprobe mit wiederhergestellter `viewport.height >= 100.dp`-Grenze ebenfalls **7/7 Tests** bestanden (`19,962 s`, kleinste gemessene Bildhöhe `187 dp`, SHA-256 der geprüften Testdatei identisch).
   - **Offene Prüfpunkte für Phase 10:** Reale Ausführung der Python-Testsuite unter Python `3.12` und Geräte-/Emulatorprüfung unter Android API `26`.

---

## [1.4.0-alpha.12] - 12.12.2026 (Phase 09C: Automatische Recherche neuer Bands & Dynamische Spotify-Links per Datenupdate – Abgeschlossen)

### 🤖 Phase 09C – Automatische Bandrecherche und dynamische Spotify-Verlinkung (`versionCode = 26`)

1. **Dauerhafter Recherche- & Freigabeablauf im Repository (`scripts/rockharz_checker/band_research.py`, `scripts/research_new_bands.py`, `scripts/check_rockharz_data.py`, `.github/workflows/rockharz-band-research.yml`, `docs/BAND_RECHERCHE_AUTOMATIK.md`):**
   - Reine Python-3.12-Standardbibliothek ohne kostenpflichtige KI-APIs; ermittelt Bandmetadaten aus MusicBrainz, Wikidata, offiziellen Band-Webseiten und Spotify-oEmbed inkl. HTTPS-/Host-/Größen-/Retry-/Rate-Limit-Schutz sowie persistentem Cache (`research_cache.json`).
   - Sichere Identitäts- und Qualitätsregeln: Homonym-Disambiguierung (`AMBIGUOUS` → `MANUAL_REVIEW_REQUIRED` ohne Spotify-Link), Solokünstler-Geburtsjahrschutz (`SOLO_ARTIST_NO_BIRTH_YEAR`), Gründungsjahr-Konflikterkennung (`YEAR_CONFLICT`), strikter Bestandsschutz für kuratierte Phase-09B-Profile (`CuratedProfileGuard`) und stabile `bandId`s, keine erfundenen Fakten/Trivia.
   - Menschenlesbarer Prüfbericht (`band_research_report.md`) und maschinenlesbare Vorschlagsdatei (`band_research_proposals.json`) mit inhalts- und identitätsgebundener Freigabe (`approvedContentSha256` + `approvedBandId`), automatischer Entwertung (`APPROVAL_INVALIDATED` / `IDENTITY_MISMATCH`), idempotenter Mehrfachanwendung (`APPLIED`-Erhalt), Ausgabepfad-/Verknüpfungs-/Bestandsschutz und transaktionalem Rollback bei Ersetzungsfehlern.
   - Fehlerisolierter optionaler `--research-new-bands`-Flag im Datenchecker sowie rein manueller GitHub-Workflow (`workflow_dispatch`, ohne neuen Cron-Zeitplan, ohne automatische Veröffentlichung).

2. **Dynamische verifizierte Spotify-Links & robuster Suchfallback (`bands.schema.json`, `DynamicFestivalModels.kt`, `JsonDataParserValidator.kt`, `FestivalDataPackageValidator.kt`, `validator.py`, `FestivalModels.kt`, `FestivalRepositoryManager.kt`, `SpotifyHelper.kt`, `FestivalComponents.kt`):**
   - Optionales `spotifyVerification`-Objekt mit strenger Validierung in Python & Android gegen `bandId`, `spotifyId`, `spotifyUrl`, `approvalSha256`, `verifiedAt` und `id_registry.json`.
   - Ab Mindest-App-Version `1.4.0-alpha.12` (`versionCode = 26`) öffnen neue Bands aus aktivierten, signierten Datenpaketen direkt ihr verifiziertes Spotify-Profil ohne Eintrag in `SpotifyHelper.VERIFIED_ARTIST_MAP`.
   - 100 % Abwärtskompatibilität für bestehende 164 verifizierte Links, 3 Such-Fallbacks und historische Pakete `#1`–`#7`; unverifizierte Bands nutzen auf Android bevorzugt den nativen Spotify-App-Deep-Link (`spotify:search:<query>`) und fallen im mobilen Browser auf `https://open.spotify.com/search/results/<query>` zurück (verhindert Spotifys clientseitige Weiterleitung von `/search/<query>` auf `/search/recent` mit leerem Suchfeld).

3. **Neues signiertes Archiv-Test-Paket `#8` (`v8_new_band_spotify`, `OnlineUpdateEnvironment.kt`):**
   - Monoton über `#7` (`packageSequence = 8`, `rhz-2027 dataVersion = 8`, Testschlüssel `rhz-archivetest-ed25519-v7`) mit über den realen Phase-09C-Ablauf recherchierter & freigegebener Band `Sabaton` (`band_sabaton`, nicht in `SpotifyHelper.VERIFIED_ARTIST_MAP`) und verifiziertem Direktlink (`https://open.spotify.com/artist/3o2dn2O0FCVsWDFSh8qxgG`).
   - Pakete `#1`–`#7` und alle 15 gebündelten Assets unverändert; 0 Test-Leaks in `debug`/`release`.

4. **Abnahme, Verifikation & Benutzerdatenschutz (`docs/TESTPLAN.md`):**
   - **Manuelle Abnahme (Pixel 10 / Android API 37):** Vollständig bestanden (`#7 → #8`, `Sabaton`-Profil & dynamischer Spotify-Direktlink über Running Order/Bandprofil/Favoriten, `Rauhbein`-Direktlink, korrigierter Spotify-Such-Fallback für `Blind Guardian` über alle 3 Einstiegspunkte & `Third Class Party` auch in der normalen App ohne `/search/recent`-Redirect, Neustart-Persistenz nach App- und Emulator-Neustart, Downgrade-Ablehnung, Erhalt von Archiv-Favoriten/Jahresdesign/15-Min.-Erinnerung, strikte Isolation der normalen App, 12 unabhängige Python-Tests; *Einschränkung:* Spotify-Prüfungen erfolgten über Chrome ohne installierte Spotify-App).
   - **Automatisierte Tests & Builds:** **44/44 Python-Tests** (inkl. 12 Phase-09C-Tests + Korrekturlauf-Regressionen & Python-3.12-AST-Audit), **585 passed Kotlin-Unit-Tests** (2 bekannte Windows-Symlink-Skips, 0 failed), **25/25 Android-Instrumentierungstests** (aus letztem Korrekturlauf auf API 37), alle **4 APK-Builds** mit **0 Leaks**.
   - **Favoritenerhalt & Testumgebungstrennung:** Forensische Ursachenklärung (Android Test Engine `1.0.8` / AGP `9.5.3` deinstalliert `com.rhz2026bandplaner` standardmäßig nach `:app:connectedDebugAndroidTest`) sowie verbindlicher zukünftiger Benutzerdaten-Testablauf und strikte Trennung zwischen manuellem Abnahmegerät (`emulator-5554`) und separatem Testemulator dauerhaft in `docs/TESTPLAN.md` verankert.

---

## [1.4.0-alpha.11] - 11.12.2026 (Phase 09B: Vollständige Bandrecherche, Spotify-Verifizierung & Bildrecherche-Vorbereitung)

### 🎸 Phase 09B – Vollständige Bandrecherche und Spotify-Verifizierung (`versionCode = 25`)

1. **Entwicklungsfahrplan ergänzt (`docs/ENTWICKLUNGSFAHRPLAN.md`, `docs/ENTWICKLUNGSSTATUS.md`):**
   - Wunsch nach einem kurzen, überspringbaren und jederzeit über das Menü erneut aufrufbaren interaktiven App-Tutorial (Start nach Abschluss der späteren UI-Überarbeitung, nach gemeinsamer Abstimmung) dauerhaft dokumentiert.

2. **Vollständige Bestandsaufnahme & kuratierter Bandprofil-Kandidatenbestand (`docs/BAND_RECHERCHE_UEBERSICHT.md`, `docs/band_research/band_profiles_{2025,2026,2027}.json`):**
   - Alle **167 Bands** aus den drei Festivaljahren **2025 (59)**, **2026 (58)** und **2027 (50)** vollständig recherchiert, eigenständig auf Deutsch formuliert (keine kopierten Pressetexte) und mit HTTPS-Quellen inkl. tatsächlichem Abrufdatum (`fetchedAt`) hinterlegt.
   - **Abdeckung (167 Bands gesamt):** Herkunftsland **167/167 (100 %)**, ISO-Ländercode **166/167 (99,4 %; `band_dogma` bewusst „International“ / `null`)**, Gründungsjahr **164/167 (98,2 %; 3 transparent offen: `band_grabenschlampen`, `band_ernie_fleetenkieker`, `band_frog_leap`)**, Hauptgenre **167/167**, Subgenres **167/167**, Kurzbeschreibung **167/167**, Wissenswertes **167/167**, Quellen inkl. `fetchedAt` **167/167** (davon **162/167** mit offizieller Band-Webseite, 5 über verifizierte Festival-/Label-/Datenbankquellen).
   - Dokumentierte Korrekturen an Legacy-2026-Angaben ohne Änderung von Band-IDs, Namen oder Terminen: `band_dogma` (`Italien`/`IT`/`2021` → `International`/`null`/`2019`), `band_grabenschlampen` und `band_ernie_fleetenkieker` (fehlende Herkunft/Genre ergänzt).

3. **Live-Spotify-Verifizierung (`SpotifyHelper.kt` & gebündelte Assets):**
   - **164 / 167 (98,2 %)** Bands direkt über verifizierte Spotify-Artist-IDs und -URLs (`https://open.spotify.com/artist/<id>`) verknüpft; gleichnamige Künstler eindeutig unterschieden (u. a. `band_dogma`, `band_defects`, `band_arctis`, `band_hagane`, `band_jayler`, `band_vulvarine`, `band_abbath_performs_immortal`).
   - **3 / 167 (1,8 %)** Künstler ohne eindeutiges Spotify-Künstlerprofil nutzen weiterhin den sicheren Suchlink-Fallback (`band_grabenschlampen`, `band_ernie_fleetenkieker`, `band_third_class_party`). Button-Beschriftung *„Auf Spotify reinhören“* unverändert.

4. **Vorbereitung der späteren Bildrecherche (`docs/BILDRECHERCHE_VORBEREITUNG.md`):**
   - Geeignete Bild- und Logoquellen inkl. Lizenzen, Urhebern und Namensnennungsanforderungen erfasst (**134 Bands / 178 Wikimedia-Commons-Kandidaten** sowie **33 Presskit-/Anfrage-Bands**).
   - Strikte Trennung zur späteren Bildintegration: **0 ungeklärte Bilder** heruntergeladen, eingebunden oder veröffentlicht (`images: []`, `logoUrl: null` über alle 167 Profile).

5. **Redaktioneller Korrekturlauf & Quellenkonflikt-Audit (`docs/band_research/source_conflict_resolutions.json`, `docs/BAND_RECHERCHE_UEBERSICHT.md`, `FestivalDataPackageGenerator.kt`):**
   - Systematischer Abgleich aller **167 Banddatensätze** gegen Wikidata, MusicBrainz und offizielle Primärquellen (**42 dokumentierte Prüffälle** inkl. konkreter URLs, Abrufdaten und Begründungen):
     - **6 Gründungsjahre korrigiert:** `band_coppelius` (`2000 → 1997`, auch im Generator-Seed bereinigt), `band_nachtblut` (`2005 → 2007`), `band_sodom` (`1981 → 1982`), `band_saxon` (`1976 → 1977`), `band_solstafir` (`1994 → 1995`), `band_die_habenichtse` (`2013 → 2012`).
     - **1 offener Solokünstler-Fall ohne Geburtsjahr:** `band_frog_leap` bleibt `null` (MusicBrainz-Geburtsdatum `1978-10-10` verworfen).
     - **32 bestätigte Gründungsjahr-Konfliktfälle** (davon 22 mit Doppeldatums-/Vorgänger-/Umbenennungshinweisen im Profiltext, u. a. `Rauhbein` 2021 bestätigt vs. Projektideen 2019 laut Band-Interview, Rauhbein Foundation & Perception/RPM, `Lord of the Lost` 2009, `Subway to Sally` 1992, `Turbobier` 2014, `Avatarium` 2013, `Majestica` 2019, `Motorjesus` 1992, `Korpiklaani` 2003), **1 Länderzuordnung erläutert** (`band_all_for_metal` `DE`/deutsch-italienisch) sowie **2 aktuelle Besetzungs-Updates** (`band_eisbrecher` Ausstieg Noel Pix 02/2024, `band_all_for_metal` Amerigo Vitiello seit 01/2026).

6. **Sichere Datenintegration, Prüfsummen & signierte Online-Testpakete `#5`–`#7` (`FestivalDataPackageGenerator.kt`, `ArchiveTestAssetGenerator.kt`, `BundledPackageChecksums.kt`, `OnlineUpdateEnvironment.kt`, `v5_band_profiles`, `v6_band_profiles_editorial`, `v7_band_profiles_rauhbein`):**
   - Übernahme der validierten Bandprofile über die vorhandenen Generatoren in `app/src/main/assets/bands.json` (`a40b799d...`, 108 Bands) und `app/src/archiveTest/assets/bands.json` (`1952bffb...`, 167 Bands); alle 108 gemeinsamen Bands sind zu 100 % identisch, alle übrigen Asset-Dateien (`manifest.json`, `id_registry.json`, `themes.json`, `changelog.json`, `festival_2025/2026/2027.json`) bleiben byte-identisch, **2025** bleibt in der normalen App gesperrt.
   - Neues separat Ed25519-signiertes Online-Testpaket **`#7` (`v7_band_profiles_rauhbein`)** für `RHZ Archiv-Test` (`packageSequence = 7`, `rhz-2027 dataVersion = 7`, Testschlüssel `rhz-archivetest-ed25519-v6`) ergänzt, sodass bestehende Installationen mit aktivem `#3`, `#4`, `#5` oder `#6` den aktualisierten Rauhbein-Profilstand ohne Zurücksetzen des Sicherheitsbodens übernehmen können; bestehende Pakete `#1` bis `#6` und ihre Signaturen bleiben unverändert.

7. **Tests, Builds, Emulator-Update & Manuelle Abnahme (Phase 09B abgeschlossen):**
   - **Manuelle Abnahme:** Gemeinsam erfolgreich abgeschlossen (`Rauhbein` 2021 inkl. Erklärung zu Projektideen 2019, Bandstart Ende 2021 & Live-Start Frühjahr 2022 sowie verifiziertem Spotify-Profil; `Coppelius` 1997; Jahr 2025 in normaler App ausgeblendet; Paket `#7` in `RHZ Archiv-Test` erfolgreich übernommen; Favoriten und Einstellungen erhalten).
   - **580 passed Kotlin-Unit-Tests** (582 gesamt, 2 bekannte Windows-Symlink-Skips, 0 failed) inkl. erweiterter `Phase09BBandResearchAndSpotifyTest.kt` (7 Tests).
   - **32/32 Python-Tests** + Python-3.12-AST-Prüfung + vollständige Schema-/Domainvalidierung von `main/assets` und `archiveTest/assets` (0 Fehler) sowie `--verify-only` für `v7_band_profiles_rauhbein`.
   - **24/24 Android-Instrumentierungstests** auf `emulator-5554` (API 37) bestanden.
   - Alle **4 APK-Builds** erfolgreich; **0 Test-Leaks** in `app-debug.apk` und `app-release-unsigned.apk`; beide Apps (`1.4.0-alpha.11` / `versionCode = 25`) per `install -r` auf `emulator-5554` aktualisiert (Datenbestand erhalten).

---

## [1.4.0-alpha.10] - 11.12.2026 (Phase 09 / 09A: Dynamische Alarmplanung, sichere Datenaktualisierung & Technischer Abschluss)

### ⏱️ Phase 09 / 09A – Dynamische Alarmplanung und sichere Datenaktualisierung (`versionCode = 24`)

1. **Zentraler, idempotenter dynamischer Alarmabgleich (`AlarmSyncStateStore.kt`, `DynamicAlarmReconciler.kt`, `FestivalLogic.kt`):**
   - Berechnet Soll-Alarme strikt aus dem aktuell gültigen, nicht-archivierten Datenpaket, den gespeicherten Favoriten und der gewählten Vorlaufzeit in der verbindlichen Festival-Zeitzone `Europe/Berlin` (inkl. einheitlicher `06:00`-Uhr-Festivaltagesgrenze und Auftritten nach Mitternacht).
   - Unterstützt verbindlich alle Änderungsfälle: geänderte Auftrittszeit (alt stornieren, neu planen), geänderter Auftrittstag, geänderte Bühne (aktualisiert auch Benachrichtigungstext/PendingIntent), bestätigte Absage (`EventStatus.CANCELLED`: Alarm stornieren, Favoritenmarkierung erhalten), Ersatzband (streng getrennt, keine automatische Favoriten- oder Erinnerungsübernahme), erstmals terminierte favorisierte Auftritte, neue/geänderte/abgesagte Autogrammstunden, entfernte Favoriten, Änderung der Vorlaufzeit sowie ausgeschaltete Erinnerungen (`-1`: gezielte Stornierung aller App-Alarme).
   - Stabile Event-IDs und `AlarmIdRegistry` unverändert weiterverwendet; wiederholte Abgleiche mit identischem Zustand sind idempotent (keine doppelten Alarme); historische Konflikt-IDs werden niemals berührt; keine Alarme für archivierte, abgesagte, vergangene oder unvollständig terminierte Events und keine verspätete Erinnerungsflut bei bereits verstrichener Vorlaufzeit.
   - Wechsel des angezeigten Festivaljahres, Themes oder Filters löst keine unberechtigten Alarmänderungen aus; Anpassungen der Vorlaufzeit und Berechtigungswechsel wirken stets auf das tatsächliche aktive Festivaljahr.

2. **Sichere Kopplung von Online-Datenupdate, Favoritenspeicherung und Alarmabgleich (`LocalPackageStore.kt`, `OnlineUpdateManager.kt`, `FestivalRepositoryManager.kt`, `MainActivity.kt`):**
   - Gemeinsame Datenquelle (`FestivalRepositoryManager.loadActiveAlarmPackageSync`: aktives lokales Online-Paket → Rückfallpaket → gebündelte App-Assets) für App, `DynamicAlarmReconciler`, `BootReceiver` und `NotificationReceiver`.
   - Alarmabgleich erfolgt ausschließlich nach erfolgreicher Aktivierung eines vollständig validierten Pakets innerhalb der gemeinsamen seriellen Sperre (`OnlineUpdateManager.activationMutex` → `FavoriteSaveCoordinator.runExclusiveWithFavorites`); fehlgeschlagene Paketprüfungen verändern weder Daten noch Alarme.
   - Dauerhafte Markierung ausstehender Alarmabgleiche (`alarmSyncPending` / `alarmSyncTargetKey` in `active_state.json` und `AlarmSyncStateStore`) ermöglicht sichere Fortsetzung nach Prozessabbruch, Neustart oder Teilfehler, ohne bereits gespeicherte Favoriten oder aktivierte Pakete zurückzusetzen.
   - **Phase-08A-Nachbesserung im `LocalPackageStore`:** Fehler oder Abbrüche zwischen dem atomaren Schreiben von `active_state.json` und `security_floor.json` werden konsistent behandelt – bereits aktivierte Pakete werden nicht gelöscht oder irrtümlich als fehlgeschlagen gemeldet, und `security_floor.json` wird beim nächsten Start automatisch rekonstruiert.

3. **Neustart, Systemereignisse, Berechtigungen & Phase-09A-Schutz gegen veraltete Alarmzustellungen (`BootReceiver.kt`, `NotificationReceiver.kt`, `AlarmSyncStateStore.kt`, `DynamicAlarmReconciler.kt`, `AndroidManifest.xml`):**
   - `BootReceiver` reagiert auf `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED` und `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`, lädt das aktuell gültige Datenpaket und stellt Alarme serialisiert über `FavoriteSaveRuntime` wieder her.
   - `NotificationReceiver` validiert zum tatsächlichen Auslösezeitpunkt live gegen das gültige Datenpaket (`NotificationDeliveryValidator`) **einschließlich streng monotoner `alarmGeneration` und `TRIGGER_TIME_EPOCH`** innerhalb der gemeinsamen seriellen Sperre (`FavoriteSaveRuntime.runExclusiveWithFavorites`): Verspätete Broadcasts früherer Alarme werden zuverlässig unterdrückt und stornieren niemals einen inzwischen neu eingeplanten gültigen Alarm desselben Events (`shouldCancelStaleIntent = false`).

4. **Verständliche Alarm-Hinweise, isoliertes Alarm-Testlabor & signiertes Testpaket `#4` (`OnlineUpdateDialog.kt`, `ChangeHistoryHelper.kt`, `ChangeHistoryScreen.kt`, `MainActivity.kt`, `ArchiveTestAlarmLab.kt`, `v4_alarm_update`):**
   - Update-Dialog, Änderungshistorie und Wecker-Menü zeigen knappe, verständliche Hinweise (z. B. *„Erinnerung wurde an die neue Auftrittszeit angepasst.“*, *„Erinnerung wegen Bandabsage deaktiviert.“*, *„Erinnerungen konnten noch nicht vollständig aktualisiert werden.“* mit direkter Nachgleich-Aktion).
   - **Exklusiv in `RHZ Archiv-Test` (`app/src/archiveTest/`):** Isoliertes Alarm-Testlabor (6 Szenarien in `rhz_archivetest_alarm_lab`) sowie neues signiertes Testpaket `#4` (`v4_alarm_update`, `packageSequence = 4`, monoton `rhz-2027 = 4`, Testschlüssel `rhz-archivetest-ed25519-v3`) zum realen Nachweis gekoppelter Online-Updates – bestehende Testpakete, produktive Festivaldaten und echte Nutzerfavoriten bleiben 100 % unberührt.
   - **Produktive Online-Aktivierung bleibt gesperrt:** `isOnlineActivationAllowed = false` und `trustedKeys = emptyList()` in `debug`/`release`; verbleibende Voraussetzungen sowie vorgemerkte Folgeaufgaben (UI-Überarbeitung, Datenschutzerklärung) sind in `ENTWICKLUNGSFAHRPLAN.md` und `ENTWICKLUNGSSTATUS.md` dokumentiert.

5. **Abnahme, realer Emulator-Neustart, Tests & APK-Audit (Phase 09 / 09A abgeschlossen):**
   - **Manuelle Abnahme:** Alle **9/9 manuellen Abnahmetests** der Phase 09 durch den Nutzer erfolgreich bestanden.
   - **Realer Emulator-Neustart (`emulator-5554`):** Testalarm vor Neustart per `dumpsys alarm` nachgewiesen; nach `adb reboot` automatische Wiederherstellung via `BOOT_COMPLETED` **ohne Öffnen der App** (`NO_ACTIVITY_OPENED`), reale Benachrichtigungszustellung (`id=234783031`), **0 doppelte Alarme**, vollständiger Erhalt von Favoriten, Einstellungen und übernommenen Paketen.
   - **573 passed Kotlin-Unit-Tests** (575 gesamt, 2 bekannte Windows-Symlink-Skips, 0 failed in 43 JUnit-XML-Suites mit `--rerun-tasks`) inkl. `Phase09DynamicAlarmPlanningTest.kt` (19 Tests).
   - **32/32 Python-Tests** (`scripts/tests/test_rockharz_checker.py`, lokales Python 3.15.2 + Python-3.12-AST-Audit; reale Python-3.12-Prüfung als offener Beta-Prüfpunkt dokumentiert).
   - **24/24 Android-Instrumentierungstests** auf `emulator-5554` (API 37; API-26-Nachweis als offener Beta-Prüfpunkt dokumentiert) inkl. `Phase09DynamicAlarmAndroidTest.kt` (6 Tests: realer `AlarmManager`, gekoppeltes Update `#3 → #4`, veralteter Broadcast ohne Fehl-Stornierung, manipuliertes `#5`, Nebenläufigkeit & Crash-Recovery).
   - Alle **4 APK-Builds** erfolgreich; **0 Abweichungen** an allen 15 gebündelten Assets und **100 % unveränderte Band-/Event-IDs**; **0 Test-Leaks** (Byte-Audit) in `app-debug.apk` und `app-release-unsigned.apk`; beide Apps per `install -r` auf `emulator-5554` aktualisiert (Datenbestand erhalten).

---

## [1.4.0-alpha.9] - 11.12.2026 (Phase 08 / 08A: Dynamische Online-Datenupdates, Änderungshistorie & Technischer Abschluss)

### 🔐 Phase 08 / 08A – Dynamische Online-Datenupdates und Änderungshistorie (`versionCode = 23`)

1. **Gezielte Absicherung des Datencheckers vor Online-Nutzung (`scripts/rockharz_checker/`):**
   - Ersatzbands erben Auftrittstag, Uhrzeit und Bühne abgesagter Bands nicht automatisch ohne ausdrückliche Bestätigung (`REPLACEMENT_SLOT_UNCONFIRMED`).
   - Bereits abgesagte Bands und Autogrammstunden (`EventStatus.CANCELLED`) werden bei späteren Prüfläufen nicht anhand veralteter Webseiten-Einträge neu angelegt (`CANCELLED_BAND_STILL_LISTED`, `CANCELLED_SIGNING_STILL_LISTED`).
   - Mehrfache Auftritte derselben Band werden nicht mehr nach Listenposition zugeordnet; exakte Slot-Übereinstimmungen werden stabil gematcht, unklare Mehr-Event-Fälle verlangen manuelle Prüfung (`AMBIGUOUS_MULTI_EVENT_IDENTITY`).
   - Festivaldaten- und Programmstatus-Änderungen werden zusätzlich als `FESTIVAL_DATE_CHANGE` und `PROGRAM_STATUS_CHANGE` im `changelog.json` dokumentiert.
   - Persistente Baseline-Fortschreibung (`--published-baseline-dir`), sodass neue Kandidaten stets gegen den zuletzt veröffentlichten Stand statt dauerhaft gegen gebündelte App-Assets verglichen werden; strikte Ablehnung doppelter JSON-Schlüssel (`strict_json_loads`).

2. **Kryptografisch signierte Online-Datenpakete (`package_index.schema.json`, `signing.py`, `publish_rockharz_package.py`, `Ed25519SignatureVerifier.kt`, `OnlinePackageVerifier.kt`):**
   - Vollständiger Ed25519-signierter Paketindex (`package_index.json` + `package_index.json.sig`) mit kryptografischer Bindung (Pfad, Bytegröße, SHA-256) aller Paketdateien (`manifest.json`, `bands.json`, `id_registry.json`, `themes.json`, `changelog.json`, alle `json/festival_YYYY.json`).
   - Ausschließliche Nutzung etablierter Standardkryptografie (BouncyCastle `bcprov-jdk18on` unter Android ab `minSdk = 26`, OpenSSL 3 / `cryptography` in Python) ohne Eigenkryptografie.
   - Schlüsselwechsel-Konzept über `keyId` und `KeyStatus` (`ACTIVE`, `VERIFY_ONLY`, `REVOKED`); strikte Ablehnung ungültiger Signaturen, manipulierter Dateien, unbekannter/gesperrter Schlüssel und Versionsrückschritte; keinerlei private Produktionsschlüssel im Repository oder in der App.

3. **Online-Update-Prüfung, sichere lokale Übernahme & Änderungshistorie (`SafeOnlineHttpClient.kt`, `LocalPackageStore.kt`, `OnlineUpdateManager.kt`, `ChangeHistoryHelper.kt`, `OnlineUpdateDialog.kt`, `ChangeHistoryScreen.kt`, `MainActivity.kt`):**
   - Nicht-blockierende Hintergrundprüfung beim App-Start sowie manuelle Prüfung im Menü (`⋮ → Nach Festival-Updates suchen`).
   - Dialog *„Festival-Update verfügbar“* im aktiven App-Design mit allen Zählern (neue Bands, abgesagte Bands, bestätigte Ersatzbands, Änderungen an Tag/Zeit/Bühne, neue/geänderte Autogrammstunden, Festivaldaten/Programmstatus), Hinweis bei betroffenen eigenen Favoriten sowie den Schaltflächen *Jetzt aktualisieren*, *Änderungen ansehen* und *Später* (mit einmaliger Rückstellung pro `packageSequence`).
   - Sicherer HTTPS-Client mit Endpoint-Allowlist, Redirect-Prüfung, Timeouts und Größenlimits; temporäres Staging mit `fsync`, Re-Verifikation von Disk, atomarer Aktivierung, Rückfall auf das zuletzt gültige Paket, jederzeitiger Offline-Nutzung sowie vollständigem Erhalt von Favoriten, Einstellungen, Theme, Filtern und Festivaljahr.
   - Abgesagte Bands werden sichtbar als `ABGESAGT` gekennzeichnet (nicht gelöscht, keine automatische Favoritenübertragung auf Ersatzbands).
   - Produktive Online-Aktivierung bleibt bis zur sicheren Alarm-Nachführung in Phase 09 gesperrt (`isOnlineActivationAllowed = false` in `debug`/`release`); Alarmarchitektur unverändert.
   - Neuer jahresbezogener Tab *„Änderungen“*: neueste Änderungen zuerst, Kategorie-Filter, Gegenüberstellung Bisher/Neu, Quellenangaben, Favoriten-Kennzeichnung, Antippen öffnet das passende Bandprofil, Duplikatschutz, klare Trennung aller 4 Zeit-/Versionsangaben sowie verständlicher Offline- und Rückfall-Status.

4. **Phase 08A – Gezielte technische Restkorrekturen (`OnlinePackageVerifier.kt`, `LocalPackageStore.kt`, `OnlineUpdateManager.kt`, `FavoriteSaveCoordinator.kt`, `ChangeHistoryScreen.kt`, `MainActivity.kt`):**
   - **Erfolgreiche Online-Prüfung:** `lastSuccessfulCheckAt` und `lastPublishedChangeAt` werden erst aktualisiert, wenn Signatur-, Integritäts- und vollständige Paketprüfung (inkl. Inhaltsprüfung bei gleicher Sequenz) erfolgreich abgeschlossen wurden; saubere Trennung von `lastCheckAt`, `lastSuccessfulCheckAt`, `lastPublishedChangeAt` und `lastLocalAdoptionAt`.
   - **Dauerhafter Schutz vor Versionsrückschritten (`PackageSecurityFloor`):** Höchste akzeptierte `packageSequence`, Index-/Datei-SHA-256-Bindungen und pro-Jahr-`dataVersion` werden atomar in `security_floor.json` + Backup-SharedPreferences gesichert und durch einen lokalen Rückfall niemals zurückgesetzt; Online-Angebote unterhalb des Security-Floors oder mit abweichendem Inhalt bei identischer Sequenz werden abgelehnt; ein lokaler Offline-Rückfall bleibt weiterhin nutzbar und transparent angezeigt.
   - **Veraltete Update-Angebote & Nebenläufigkeit:** Fehlgeschlagene, offline oder aktuelle Folgeprüfungen verwerfen ein zuvor angebotenes Update; `OnlineUpdateSessionTracker` verwirft parallele/verspätete Prüfergebnisse; `applyPendingUpdate` erzwingt die exakte SHA-256-Identität des vom Nutzer bestätigten Pakets (`confirmedPackageIndexSha256`) und serialisiert Paketaktivierung sowie Favoritenspeicherung über `activationMutex` und `FavoriteSaveCoordinator.runExclusiveWithFavorites`.

5. **Vorbereitete Veröffentlichungspipeline & realistischer Testmodus (`RHZ Archiv-Test`):**
   - Vorbereiteter, freigabegeschützter Veröffentlichungs-Workflow (`.github/workflows/rockharz-data-publish.yml`, `environment: data-publish`, `workflow_dispatch`, SHA-gepinnt) ohne GitHub-Pages-Aktivierung, ohne Produktionsschlüssel und ohne Veröffentlichung.
   - Vollständiger, strikt isolierter Simulationsmodus in `RHZ Archiv-Test` (`app/src/archiveTest/`) mit signierten Testpaketen (`online_test_feed/`, 6 wählbare Szenarien). Nachgewiesene Isolation: **0** Testdateien, **0** Testschlüssel und **0** Testendpunkte in `app-release-unsigned.apk` und `app-debug.apk`.

6. **Abnahme, Tests & Verifikation (Phase 08 / 08A abgeschlossen):**
   - **Manuelle Abnahme:** Alle **10/10 manuellen Abnahmetests** der Phase 08 durch den Nutzer erfolgreich bestanden.
   - **32/32 Python-Tests** (`scripts/tests/test_rockharz_checker.py`, ausgeführt auf lokalem Python 3.15.2 + Python-3.12-AST-Audit; reale Python-3.12-Ausführung als offene Beta-Prüfung dokumentiert).
   - **554 passed Kotlin-Unit-Tests** (556 gesamt, 2 bekannte Windows-Symlink-Skips, 0 failed in 42 JUnit-XML-Suites mit `--rerun-tasks`) inkl. `Phase08OnlineUpdateAndHistoryTest.kt` (`test01`–`test12`).
   - **18/18 Android-Instrumentierungstests** auf `emulator-5554` (API 37) inkl. `Phase08OnlineUpdateAndroidTest.kt` (`testPhase08ARegressionFixesOnAndroidRuntime`; dedizierter API-26-Emulator-Nachweis als offene Beta-Prüfung dokumentiert).
   - Alle **4 APK-Builds** (`assembleDebug`, `assembleRelease`, `assembleArchiveTest`, `assembleDebugAndroidTest`) erfolgreich; **0 Abweichungen** an allen 15 gebündelten Assets und 100 % unveränderte Band-/Event-IDs; beide Apps per `install -r` auf `emulator-5554` aktualisiert (übernommene Testpakete & Favoriten erhalten).

---

## [1.4.0-alpha.8] - 10.12.2026 (Phase 07 / 07A: Automatischer ROCKHARZ-Datenchecker & Absicherung)

### 🔍 Phase 07 / 07A – Automatischer ROCKHARZ-Datenchecker (`versionCode = 22`)

1. **Analyse offizieller ROCKHARZ-Datenquellen (`docs/DATENQUELLEN_ROCKHARZ.md`):**
   - Tatsächliche Struktur von `https://www.rockharz-festival.com/` (Stand 10.12.2026), `robots.txt` und Impressum untersucht und dokumentiert.
   - Bevorzugte Nutzung der öffentlichen WordPress REST API v2 (`/wp-json/wp/v2/pages`, `/wp-json/wp/v2/posts`) für Bandübersicht (`/bands`, 50 Bands 2027), Tagesaufteilung (Post `#85254`), Festival-ABC (`/infos/festival-abc`), Running-Order-Seitensuche und Autogrammstunden (`/infos/autogrammstunden`, noch Stand 2026) sowie offizielle News zu Absagen/Ersatzbands.
   - Reale Schreibabweichungen auf der Webseite (`HANDGEMENG`, `IGELS VS. SHARK`, `SETYOURSAILS`, `SKALD`, `STORMSEEKER`, `DARTAGNAN`) sowie technische Grenzen (HTML-Inhalte in `content.rendered`, Freitext-Prosa bei Absagen, fehlende 2027er Running Order) transparent dokumentiert.

2. **Plattformübergreifendes Python-Prüfscript & Phase-07A-Härtung (`scripts/check_rockharz_data.py` & `scripts/rockharz_checker/`):**
   - Reine Python-Standardbibliothek (Python-3.12-kompatibel via AST-Audit, keine externen `pip`-Abhängigkeiten), unabhängig von Android Studio und direkt auf GitHub Actions lauffähig.
   - **Sichere Bandidentität:** Deterministische Auflösung ohne unscharfe Automatik; `IGELS VS. SHARK` → `band_igel_vs_shark` als explizit belegtes Alias-Mapping (`VERIFIED_OFFICIAL_ALIASES`, Hinweis `VERIFIED_ALIAS_MATCHED`); `SequenceMatcher`-Ähnlichkeiten (`FUZZY_MATCH_SUGGESTION`) und mehrdeutige Aliase (`AMBIGUOUS_BAND_ALIAS`) erzeugen ausschließlich `MANUAL_REVIEW`-Vorschläge und verändern niemals eigenständig Identitäten, Absagen oder Spielzeiten.
   - **Strikte Absage- & Änderungslogik:** Erkennung aller geforderten Änderungskategorien (inkl. isolierter Festivaldaten-/Programmstatus-Änderungen via `MetadataChange` sowie `06:00`-Uhr-Festivaltagesgrenze bei Auftritten über Mitternacht). Undatierte, historische/mehrjährige, mehrdeutige und widersprüchliche Absagemeldungen sowie fehlende Bands ohne Absagenachweis (`MISSING_WITHOUT_CANCELLATION_PROOF`) werden niemals automatisch angewendet.
   - **Saubere Zeitstempel- & Versionslogik:** Unveröffentlichte Kandidaten belassen `publishedAt = null` (niemals auf `fetchedAt` gesetzt); saubere Trennung von *Letzte Prüfung*, *Letzte erfolgreiche Prüfung*, *Letzte tatsächliche Datenänderung* und *Letzte Veröffentlichung*; wiederholte Erkennung derselben noch unveröffentlichten Änderung überschreibt den ursprünglichen `detectedAt`-Zeitstempel nicht; `dataVersion` steigt nur bei inhaltlichen Änderungen.
   - **Baseline-, Pfad-, Symlink- & Artefaktschutz:** Vollständige Baseline-Validierung vor Verarbeitung; Schutz vor Pfadüberschneidungen mit Baseline, Schema, Kandidat und geschützten App-Assets; Symlink-Prüfung vor Schreib-/Löschoperationen; automatisches Entfernen alter `candidate_package`-Ordner bei fehlgeschlagenen Folgeprüfungen; früher Archivschutz auch bei manueller `--year`-Auswahl; keine Übernahme ungeprüfter Medien, Links oder Freigabekennzeichen.

3. **Netzwerk- & Fehlerabsicherung (`http_client.py`, `validator.py`, `runner.py`):**
   - Strikt HTTPS-only gegen `www.rockharz-festival.com`, Weiterleitungs-Allowlist (max. 3 Redirects), `robots.txt`-Prüfung, 5-MB-Größenlimit, Timeouts, begrenzte Retries und schonende Abrufintervalle.
   - Erkennung leerer, unvollständiger oder strukturell veränderter Antworten; letzter gültiger Datenbestand bleibt bei jedem Fehler unverändert erhalten; ausschließlich Dry-Run und Kandidatenerzeugung ohne automatische Veröffentlichung.

4. **GitHub Actions Workflow & korrigiertes Phase-08-Sicherheitskonzept (`.github/workflows/rockharz-data-check.yml`, `docs/GITHUB_ACTIONS_EINRICHTUNG.md`):**
   - Kostensparender, minimaler Workflow (`cron: "17 * * * *"`, `workflow_dispatch`, `ubuntu-latest`, Python 3.12 ohne Android-/Gradle-Builds, `permissions: contents: read`, keine Secrets, `concurrency`-Sperre, `timeout-minutes: 5`, `retention-days: 7`).
   - Alle GitHub Actions auf verifizierte 40-stellige Commit-SHAs gepinnt (`actions/checkout`, `actions/setup-python`, `actions/upload-artifact`) und `persist-credentials: false` gesetzt.
   - Korrigierte Einrichtungshinweise (auch `workflow_dispatch` erfordert die Workflow-Datei zunächst auf `master`), Dokumentation zustandsloser GitHub-Actions-Läufe sowie korrigiertes Phase-08-Signaturkonzept: Da `manifest.json` nur Jahresdateien bindet, ist für Phase 08 ein vollständig kryptografisch signierter Paketindex (Ed25519 über `manifest.json`, `bands.json`, `id_registry.json`, `themes.json`, `changelog.json` und alle `json/festival_YYYY.json`) verbindlich dokumentiert. Keine Schlüsselgenerierung, keine Änderungen an `master`, Sichtbarkeit oder GitHub Pages.

5. **Tests, Live-Dry-Run & Abschlussprüfung:**
   - **26/26 Python-Script-Tests** (`scripts/tests/test_rockharz_checker.py`) inkl. Phase-07A-Regressionstests (Fuzzy-Schutz, mehrdeutige Aliase, historische/undatierte/widersprüchliche Absagen, `publishedAt=null` & stabiler `detectedAt`, isolierte Metadatenänderungen, Baseline-/Stale-Candidate-/Pfad-/Symlink-Schutz, Python-3.12-AST-Audit) sowie eingechecktem Beispiel-Änderungsszenario (`scripts/tests/fixtures/sample_change_scenario/`).
   - **Kotlin-Kreuzvalidierung (`Phase07DataCheckerCompatibilityTest.kt`):** Validiert den vom Python-Checker erzeugten Datenpaket-Kandidaten (inkl. `publishedAt == null`) direkt durch den produktiven Android-`FestivalDataPackageValidator` und prüft ID-Parität.
   - **Echter, schonender Live-Dry-Run** gegen `https://www.rockharz-festival.com/` erfolgreich durchgeführt (`NO_CHANGES`, Zieljahr `2027`, 50/50 Bands deckungsgleich, `VERIFIED_ALIAS_MATCHED` für `IGELS VS. SHARK`).
   - **Verifikation:** **542 passed Unit-Tests** (544 gesamt, 2 bekannte Windows-Symlink-Skips, 0 failed in 41 XML-Suites mit `--rerun-tasks`), **16/16 Android-Instrumentierungstests** auf `emulator-5554`, alle **4 APK-Builds** (`assembleDebug`, `assembleRelease`, `assembleArchiveTest`, `assembleDebugAndroidTest`) erfolgreich, **0 Abweichungen** an allen 15 gebündelten Asset-Dateien.

---

## [1.4.0-alpha.7] - 10.12.2026 (Phase 06: Jahresdesigns und Theme-Editor)

### 🚀 Phase 06 – Jahresdesigns und Theme-Editor (`versionCode = 21`)

1. **Gezielte Vorarbeiten aus der Qualitätsprüfung:**
   - **Interim-Favoritenmigration abgesichert:** `FestivalRepositoryManager.migrateOrGetYearFavorites` und `migrateOrGetFavorites` migrieren Interim-IDs (2025, 2026, 2027) synchronisiert mit geprüftem `.commit()`, Schutz bereits migrierter 2026er Favoriten, Erhalt bestehender/unbekannter Favoriten und Speichersperre bei Fehlern. Mehrdeutige Alt-IDs werden nicht automatisch zugeordnet; bewusst entfernte Favoriten werden nicht wiederhergestellt.
   - **Spotify-Zuordnung gehärtet:** `SpotifyHelper` bindet verifizierte Künstler-IDs strikt an stabile `bandId`-Werte ohne falsche Künstlerzuordnungen über Namens-Fallbacks; alle UI-Aufrufe übergeben `band.bandId`.
   - **Clock & Festivaltagesgrenze vereinheitlicht:** Injizierte `Clock` durchgängig in `isYearArchived` berücksichtigt; Festivaltagesgrenze einheitlich auf `06:00 Uhr` Ortszeit umgestellt (`FestivalLogic.kt`, `FestivalScreens.kt`, `ArchiveTestAssetGenerator.kt`).
   - **Performance & UI-Thread-Entlastung:** Redundante synchrone Asset-Neuladungen in `reconcileAlarms` vermieden (`isArchived`-Parameter); Speicher-, Alarm- und Bildoperationen (`ImageCacheManager.getOrLoadBandImageBitmap` via `produceState` + `Dispatchers.IO`) vom UI-Thread ausgelagert.
   - **Flaggen-Vorgabe:** Länderflaggen ausschließlich in der Band-Detailansicht (`BandDetailDialog`), nicht in Running Order oder Favoriten.

2. **Dynamisches Theme-System & Jahresdesigns (2025, 2026, 2027):**
   - Weiterverwendung der bestehenden Architektur (`ColorSet`, `ThemePreset`, `UserThemeSettings`, `UserThemeSettingsSerializer`, `ThemeValidator`) mit zentraler Verwaltung in `ThemeSettingsManager` und `FestivalThemeCatalog`.
   - Alle UI-Flächen leiten ihre Farben dynamisch aus dem aktiven Theme ab (App-Hintergrund, Titelleiste, Dropdowns, Tabs, Tagesüberschriften, Bandkarten, Favoritenherzen, Autogrammstunden, Pausen, Überschneidungen, Band-Detailansicht, Dialoge, Warnmeldungen, Status- und Navigationsleiste). Spotify-Markenfarbe bleibt kontrastgeprüft erhalten.
   - **Verifizierte historische ROCKHARZ-Jahresdesigns** (jeweils eigenständige, deutlich unterscheidbare Hell- und Dunkelpaletten mit WCAG-AA-Kontrast $\ge 4{,}87:1$):
     - **ROCKHARZ 2025 (`theme_rockharz_2025`):** Tiefes Karmesinrot, Pergament & Glut-Gold (Quelle: Wayback Machine Snapshot `20250617102559` von `rockharz-festival.com`).
     - **ROCKHARZ 2026 (`theme_rockharz_2026`):** Moos-/Kiefernwaldgrün, warmes Elfenbein & Salbei-Gold (Quelle: Wayback Machine Snapshot `20260604103146` von `rockharz-festival.com`).
     - **ROCKHARZ 2027 (`theme_rockharz_2027`):** Tiefes Mitternachts-Petrol, warmes Pergament & Bernstein-Gold (Quelle: Live-Webseite `rockharz-festival.com`, Header `header2027-1200x276.jpg`, abgerufen 10.12.2026).
   - **Vier alternative globale Presets** mit eigenständigen Hell- und Dunkelpaletten:
     - `ROCKHARZ Standard – Grün` (`theme_rockharz_default`)
     - `Inferno – Rot/Orange` (`theme_inferno`)
     - `Steel – Blau/Stahlgrau` (`theme_steel`)
     - `Purple Metal – Violett` (`theme_purple_metal`)

3. **Interaktiver Theme-Editor & Automatik:**
   - **Bedienung:** Kurzes Antippen des Sonne/Mond-Icons schaltet Hell-/Dunkelmodus um; langes Drücken öffnet den Vollbild-Theme-Editor (`ThemeEditorDialog`); zusätzlicher Einstieg direkt im Info-Dialog (`InfoDialog`).
   - **Funktionen:** Modi *Jahresdesign automatisch*, *Vorgefertigte Designs* (mit Hell-/Dunkel-Farbvorschau) und *Eigene Farben* (alle 7 `ColorSet`-Rollen getrennt für Hell- und Dunkelmodus bearbeitbar). Alle drei Design-Modi werden mehrzeilig (`FlowRow`) ohne horizontales Scrollen unmittelbar sichtbar dargestellt. Visueller HSV-Farbwähler, Schnellauswahl-Farbfelder, optionale `#RRGGBB`-HEX-Eingabe, Echtzeit-WCAG-Kontrastprüfung (blockiert Speichern bei ungültigen/unlesbaren Kombinationen) sowie Live-Vorschau (Tagesüberschrift, Bandkarte, Favoritenherz, Warnmeldung).
   - **Aktionen & Persistenz:** *Speichern*, *Abbrechen* (verwirft ungespeicherte Vorschauänderungen vollständig), *Jahresdesign wiederherstellen*. Verlustfreie Übernahme von `is_dark_mode`, geprüfte Persistenz in SharedPreferences, automatischer Fallback auf `DEFAULT_ROCKHARZ` bei beschädigten Einstellungen. Theme-Wechsel verändern weder Alarme noch Favoriten, Scrollpositionen, Filter, Festivaljahr oder aufgeklappte Tage.

4. **Serialisierte Favoritenspeicherung, Ergonomie-Feinschliff (Phase 06B) & Abschlussprüfung:**
   - **Theme-Editor Ergonomie & Farbwähler-Korrektur (Phase 06B):**
     - **Auswahlleisten mit Pfeilnavigation:** Mehrzeilige Darstellung der 3 Design-Modi (`FlowRow`) unverändert beibehalten; alle übrigen horizontal scrollbaren Leisten (Vorlagen-Auswahl und Schnellauswahl-Farbfelder) zeigen über `HorizontalScrollableStripWithArrows` antippbare Pfeile links/rechts an, sobald weitere Inhalte in der jeweiligen Richtung vorliegen, und blenden diese am jeweiligen Ende automatisch aus.
     - **Fixierte Live-Vorschau:** `Live-Vorschau` inklusive `☀️ Hell`/`🌙 Dunkel`-Auswahl außerhalb des scrollbaren Bearbeitungsbereichs oberhalb einer Trennlinie platziert, sodass Farbänderungen auch bei weiter unten liegenden Feldern unmittelbar sichtbar bleiben. Automatische Kompaktansicht auf kleinen Displays (`screenHeightDp < 700`) und bei eingeblendeter Bildschirmtastatur (`WindowInsets.ime`).
     - **Interaktiver Regenbogen-Farbwähler & zentrale Zustandsverwaltung (`CustomColorEditorState`):** Separaten Farbton-Slider entfernt; `InteractiveRainbowHueBar` dient direkt als stufenloser Farbton-Slider per Antippen und Ziehen mit verschiebbarem, kontrastreichem Doppelring-Marker und Gradanzeige. Ein veralteter Callback-Capture in `pointerInput(Unit)` (der bei anderen Farbrollen weiterhin die Akzentfarbe änderte) wurde durch `rememberUpdatedState` und die zentrale Zustandsverwaltung `CustomColorEditorState` vollständig behoben. Alle 7 Farbrollen im Hell- und Dunkelmodus bleiben über Regenbogen, Sättigung, Helligkeit, Schnellauswahl, Vorlagen, HEX-Eingabe und Live-Vorschau strikt isoliert und synchronisiert.
     - **Übersteuerbare Kontrastwarnung (`ContrastWarningConfirmationDialog`) & kontrastgeschützte Editor-Bedienoberfläche:** Die bestehende Live-Kontrastprüfung und Warnhinweise bleiben erhalten; gültige Farben mit ausreichendem Kontrast speichern direkt. Bei zu geringem Farbkontrast erscheint beim Tippen auf *Speichern* der kontrastisolierte Bestätigungsdialog *„Geringer Farbkontrast“* mit den Schaltflächen **„Weiter bearbeiten“** und **„Trotzdem speichern“**. Ausdrücklich bestätigte Niedrigkontrast-Designs werden dauerhaft gespeichert und nach einem App-Neustart unverändert geladen (kein automatischer Fallback auf Standardfarben). Die gesamte Bedienoberfläche des Theme-Editors (sowie bei kontrastarmen eigenen Farben der Einstiegs-Info-Dialog) wird im sicheren, kontrastgeprüften Standard-Theme (`ThemePreset.DEFAULT_ROCKHARZ`) dargestellt, während die Live-Vorschau weiterhin die individuell gewählten Farben zeigt – so bleiben Theme-Editor und Rückkehr zum automatischen Jahresdesign selbst bei extrem kontrastarmen Designs jederzeit lesbar und erreichbar. Ungültige `#RRGGBB`-HEX-Farbcodes werden weiterhin strikt abgelehnt; bestehende automatische Jahresdesigns und Presets behalten ihre strengen WCAG-Qualitätsanforderungen (0 Warnungen).
   - **Hochformat-Sperre (`AndroidManifest.xml`):** `MainActivity` ist für Debug, Release und ArchiveTest einheitlich auf `android:screenOrientation="portrait"` festgelegt (inkl. Band-Detailansicht, Vollbild-Bildzoom und Theme-Editor). *Betriebssystembedingter Hinweis:* Auf großen Displays (`smallestScreenWidthDp >= 600dp`, z. B. Tablets, aufgeklappte Foldables, Desktop-/Multi-Window-Modi) ignoriert Android ab Android 16 (API 36+) bzw. herstellerseitig ab Android 12L feste Ausrichtungssperren zugunsten adaptiver Darstellung; auf Smartphones bleibt die App strikt im Hochformat.
   - **Race-Condition-, Fehler- & Lebenszyklus-Absicherung (`FavoriteSaveCoordinator`, `FavoriteSaveRuntime`, `FestivalRepositoryManager`):** Schnelle aufeinanderfolgende Favoritenänderungen werden über eine prozessgebundene, strikt sequenzielle FIFO-IO-Warteschlange (`FavoriteSaveRuntime`) mit jahresbezogenen Sequenznummern verarbeitet, sodass ausstehende Commits Activity-Wechsel, Bildschirmrotationen und das Beenden des UI-`CoroutineScope` überstehen. Während einer Activity-Neuerstellung ohne gebundenen UI-Listener auftretende Speicher- oder Alarmfehler werden gepuffert und bei erneuter Listener-Registrierung sichtbar nachgereicht; veraltete Fehlerergebnisse werden per `FavoriteSaveCoordinator.shouldApplyResult` verworfen, sodass sie neuere erfolgreiche Favoritenänderungen niemals überschreiben. Speicher- und Alarmfehler werden strikt getrennt behandelt (`storageErrorMessage` vs. `alarmErrorMessage` inkl. getrenntem UI-Erinnerungshinweis ohne Rollback bei bereits gespeichertem Favoriten). Bei Lesefehlern aus `SharedPreferences` wird niemals geschrieben und niemals mit `emptySet()` zurückgesetzt, sodass keine bestehenden oder unbekannten Favoriten verloren gehen. Fehlgeschlagene Queue-Einreihungen melden unmittelbar einen sichtbaren Fehler; Worker-Ausnahmen blockieren `awaitIdle()` niemals dauerhaft; bewusst entfernte bekannte Favoriten werden nicht wiederhergestellt; Alarmplanung erfolgt erst nach nachweislich erfolgreichem Commit.
   - **Datenintegrität:** Validierte Regenerierung über doppelte Generatorfreigabe (zuerst `main/assets`, danach `archiveTest/assets`); identische gemeinsame Jahresdateien (`festival_2026.json`, `festival_2027.json`) und 100 % unveränderte Band-/Event-IDs gegenüber `1.4.0-alpha.6`. Aktualisierung von `BundledPackageChecksums.kt` (Debug, Release, ArchiveTest).
   - **Tests & vollständige Abnahme (Phase 06 endgültig abgeschlossen):** **540 passed Unit-Tests (542 gesamt, 2 skipped, 0 failed)** in 40 XML-Suites mit `--rerun-tasks` (die 2 übersprungenen Tests betreffen Symlink-Erstellung unter Windows ohne entsprechende OS-Berechtigung: `FestivalDataPackageValidatorTest#testDirectoryValidation_rejectsSymbolicDirectoryLinks` und `FinalReleaseGateTest#testReleaseGate_symbolicLinksRejection`); 0 Asset-Prüfsummenabweichungen vor/nach dem Testlauf über alle 15 Assets; 0 Band-/Event-ID-Abweichungen gegenüber `1.4.0-alpha.6`. Alle 4 Build-Ziele (`assembleDebug`, `assembleRelease`, `assembleArchiveTest`, `assembleDebugAndroidTest`) erfolgreich; **16/16 Android-Instrumentierungstests** auf `emulator-5554` bestanden. **Alle 29 manuellen Abnahmetests** durch den Nutzer erfolgreich bestanden (Phase 06: 9/9, Phase 06B Bedienkomfort: 8/8, Farbkorrektur & Hochformatsperre: 5/5, übersteuerbare Kontrastwarnung: 7/7).

---

## [1.4.0-alpha.6] - 10.12.2026 (Phase 05: Bandprofile, Herkunftsflaggen und Bandbilder)

### 🚀 Phase 05 – Bandprofile, Herkunftsflaggen und Bandbilder

1. **Absicherung & Fehlerkorrektur:**
   - Korrektur der Commit-Erfolgsprüfung beim Jahreswechsel in `MainActivity.kt`: Bei fehlgeschlagenem SharedPreferences-Commit wird die Speichersperre aktiviert, um RAM/Disk-Inkonsistenz zu verhindern.
   - Kontrolle der doppelten Generatorfreigabe (`rhz.enable.asset.generation=true` + Triggerdatei) für `ExplicitAssetGenerationTask` und `ArchiveTestAssetGenerator`.
   - Korrekte Differenzierung von Veröffentlichungsdatum (`publishedAt`) und Abrufdatum (`fetchedAt` = 2026-12-10).
   - Datenschutzprüfung durchgeführt: Kein Tracking, keine Telemetrie, keine PII-Übertragung.

2. **Herkunftsflaggen in Listen- & Detailansichten:**
   - Sichtbare Darstellung der Länderflaggen (Emoji) direkt neben dem Bandnamen in der Running Order und den Favoriten (`BandRow` & `CompactBandCard`).
   - Länderflagge und Ländername ebenso in der neuen Band-Detailansicht verankert.

3. **Vollständige Banddaten & Profile (2027, 2026, 2025):**
   - Vervollständigung der Bandprofile für alle 50 bestätigten ROCKHARZ 2027 Bands mit Herkunftsland, ISO-Code, Gründungsjahr, Genre, Subgenres, deutschsprachiger Kurzbeschreibung, Wissenswertem (Trivia) und verifizierter Spotify-Künstler-ID.
   - Erhaltung aller bestehenden Bandprofile aus 2026 und 2025.
   - Nutzung stabiler Band-IDs für wiederkehrende Künstler und Autogrammstunden.

4. **Band-Detailansicht & Interaktionen:**
   - Eigene Vollbild-Detailansicht (`BandDetailDialog`) mit Zurück-Button, Bandname, Flagge, Land, Gründungsjahr, Genre, Subgenres, Beschreibung, Wissenswertem, Auftrittsdetails (Tag, Zeit, Bühne) und Favoriten-Umschalter.
   - Beim Schließen/Zurückkehren bleiben ausgewähltes Festivaljahr, Tab, aufgeklappte Tage und Scrollposition vollständig erhalten.
   - Verifizierte Spotify-Verlinkung: Öffnet verifiziertes Künstlerprofil bei vorhandener ID (`https://open.spotify.com/artist/<id>`) oder die Spotify-Suche (`https://open.spotify.com/search/<query>`) mit automatischem Browser-/App-Fallback.

5. **Bandbilder & Vollbild-Zoom:**
   - Platzhaltergrafiken bei fehlenden/nicht-freigegebenen Bildern.
   - Tippbare Bildansicht öffnet interaktiven Vollbild-Zoom (`FullscreenImageZoomDialog`) mit Gesten-Steuerung (Pinch-to-Zoom & Verschieben) und Zoom-Reset.

6. **Technischer Abschluss der Bandprofile (Phase 05E):**
   - **Stabile ID-Erhaltung:** Wiederherstellung der ursprünglichen Band-ID `band_tyr` und Event-ID `evt_rhz_2025_band_tyr_live_1` für Týr. Erweiterung von `StableIdGenerator` um Akzent-Ersetzung (`ý` -> `y`), um unbeabsichtigte ID-Veränderungen bei Namenskorrekturen zu verhindern.
   - **Spotify-Zuordnung & Validierung:** Eindeutige Zuordnung verifizierter Spotify-IDs zu Künstleridentitäten (`SpotifyHelper.isVerifiedArtistCombination`). Ablehnung falscher Kombinationen von Bandname und Spotify-ID mit automatischem Fallback auf die korrekt kodierte Spotify-Suche.
   - **Generierung & Datenqualität:** Erhaltung der doppelten Generatorfreigabe (`rhz.enable.asset.generation=true` + Triggerdatei). Hinterlegung tatsächlicher, belegter Quellen mit realen Abrufzeitpunkten für Arch Enemy und Týr. 100 %ige Übereinstimmung zwischen in-memory validierten und auf Festplatte geschriebenen Paketdaten.
   - **Prüfsummen-Harmonisierung:** Aktualisierung der fest hinterlegten Soll-Prüfsummen in `BundledPackageChecksums.kt` für Debug, Release und ArchiveTest.
   - **Sicherheits- & Abschlussprüfung:** 505 bestandene Unit-Tests in XML-Evaluierung bestätigt (507 gesamt, 2 skipped, 0 failed). Asset-Prüfsummen vor und nach dem Testlauf 100 % identisch. Erfolgreicher Build aller 4 Ziele (`assembleDebug`, `assembleRelease`, `assembleArchiveTest`, `assembleDebugAndroidTest`) sowie 12 bestandene Android-Instrumentierungstests. Bereitstellung und Verifikation beider Apps auf dem Emulator.

---

## [1.4.0-alpha.5] - 10.12.2026 (Phase 04: Integration ROCKHARZ 2027)

### 🚀 Phase 04 – Integration ROCKHARZ 2027

1. **Absicherung Ausgangsstand & Reproduzierbarkeit:**
   - Verbindliche Festlegung von LF-Zeilenumbrüchen (`eol=lf`) für sämtliche JSON-Paketdateien in `.gitattributes`.
   - Absicherung der Generierungstasks (`ExplicitAssetGenerationTask`, `ArchiveTestAssetGenerator`): Ein fehlgeschlagenes Löschen der Triggerdatei unterbricht die Generierung sofort und verhindert ungültige Zwischenstände.
   - Absicherung von Jahreswechsel-Ladevorgängen: `loadFestivalData` speichert das gewählte Jahr erst nach erfolgreicher Request-ID-Prüfung (`requestId == activeLoadRequestId`) in den SharedPreferences.
   - Der Request-ID-Test prüft nun die tatsächliche Produktions- und Speicherlogik statt bloßer lokaler Zahlenvergleiche.
   - Datenschutzprüfung des Ausgangsstands ohne Git-Historien-Modifikation durchgeführt.

2. **Offizielle Festivaldaten 2027:**
   - Einbindung des ROCKHARZ 2027 (07.07.2027 bis 10.07.2027, Europe/Berlin, Programmstatus `PARTIALLY_SCHEDULED`).
   - Integration aller 50 offiziell am 19.11.2026 bestätigten Bands (9 am Mittwoch, 12 am Donnerstag, 14 am Freitag, 15 am Samstag).
   - Saubere Repräsentation ohne erfundene Start-/Endzeiten oder Bühnenzuordnungen (`EventStatus.ANNOUNCED`).
   - Wiederkehrende Künstler (z. B. Accept, Alestorm, All For Metal, Emil Bulls, Korpiklaani, Lord Of The Lost, Orden Ogan) behalten ihre bestehende stabile `bandId`. Neuzugänge erhalten stabile neue IDs über `StableIdGenerator`.

3. **Datenpaket & Archiv-Erweiterung:**
   - Erweiterung des produktiven Assets-Pakets um `json/festival_2027.json` (50 Veranstaltungen) und Markierung von 2026 als Archivjahr (`ARCHIVED`).
   - Archiv-Testvariante enthält nun 2027 (aktuell: 50 Veranstaltungen), 2026 (Archiv: 96 Veranstaltungen) und 2025 (Archiv: 99 Veranstaltungen).
   - Aktualisierung aller Soll-Prüfsummen in `BundledPackageChecksums.kt` (Debug, Release und ArchiveTest).

4. **Benutzeroberfläche & Alarm-Isolierung:**
   - ROCKHARZ 2027 wird beim Kaltstart der App automatisch als aktives Festivaljahr gewählt.
   - Alphabetische Sortierung von Bands innerhalb ihres Festivaltages, solange keine Auftrittszeiten vorliegen.
   - Darstellung eines Hinweises bei Ansicht von 2027: „ℹ️ Hinweis für 2027: Running Order noch nicht veröffentlicht.“.
   - Favoriten für 2027 bereits auswählbar und jahresbezogen isoliert gespeichert.
   - Keine Alarme für unvollständig terminierte Veranstaltungen (2027). Keine Beeinträchtigung von Alarmen anderer Jahre durch den Jahreswechsel.

5. **Testabdeckung & Verifikation:**
   - **495 passed Unit-Tests in 35 Testklassen (0 failed, 2 skipped) mit --rerun-tasks verified**.
   - **12 passed Android-Instrumentierungstests auf dem Emulator-5554**.
   - Erfolgreiche Erstellung aller 4 Build-Ziele: `assembleDebug`, `assembleRelease`, `assembleArchiveTest`, `assembleDebugAndroidTest`.
   - Bereitstellung der regulären Debug-App und Archiv-Test-App auf dem Emulator (geöffnetes Festivaljahr 2027).

---

## [1.4.0-alpha.4] - 10.12.2026 (Phase 03C: UI-Optimierung und Abschluss der Jahresauswahl)

### 🚀 Phase 03C – UI-Optimierung und Abschluss der Jahresauswahl

1. **Titelleisten-Neugestaltung:**
   - Umbau der bisherigen TopAppBar in ein klares, zweizeiliges Layout zur Vermeidung von Enge und Textkürzungen auf schmalen Bildschirmen.
   - Erste Zeile: Zentrierte Darstellung des App-Titels `RHZ Band Planer` (ohne fest integrierte Jahreszahl).
   - Zweite Zeile (von links nach rechts): Festivaljahresauswahl-Dropdown, Erinnerungs-/Wecker-Einstellungen, Autogrammstundenfilter, Informationsbutton und Hell-/Dunkel-Umschaltung.
   - Großzügige Touchflächen, vollständige WCAG-Farbschemaerhaltung und dynamische Zeilenanpassung.

2. **Dynamische Standardjahr-Auswahl:**
   - Beim vollständigen App-Kaltstart wird immer das aktive/aktuelle Festivaljahr gewählt, anstatt ein altes Archivjahr wiederzuöffnen.
   - Bevorzugung laufender Festivals; andernfalls Auswahl der nächsten angekündigten Ausgabe (sobald ROCKHARZ 2027 verfügbar ist, startet die App bereits vor dem Jahreswechsel damit).
   - Bei reinen Archivdatenbeständen automatische Öffnung des jüngsten Archivjahres.
   - Vollständiger Erhalt manueller Archivauswahlen während der laufenden App-Sitzung, auch bei Theme-Wechsel und Bildschirmrotation via `rememberSaveable`.

3. **Technische Härtungen & Korrekturen:**
   - Entfernung des erfundenen 30-Minuten-Fallbacks in der Zeitleiste; bei unbekannten Endzeiten (`endTime == null`) werden keine gefälschten Zeiträume, Pausen oder Überschneidungen erzeugt.
   - Absicherung schneller, aufeinanderfolgender Jahreswechsel durch Entwertung veralteter asynchroner Ladevorgänge (`targetSelectedYear`).
   - Beibehaltung der letzten gültigen Ansicht und Favoriten bei Lade- oder Speicherausfällen.
   - Verhinderung unbeabsichtigter Alarmänderungen durch bloße UI-Jahreswechsel oder fehlgeschlagene Ladevorgänge.
   - Härtung aller Generator-Klassen (`ArchiveTestAssetGenerator`, `ExplicitAssetGenerationTask`): Generierte Datenpakete werden in-memory validiert, bevor Dateien geschrieben werden, und normale Testläufe verändern keine Assets.

4. **Verifikation & Testabdeckung:**
   - **491 bestandene Unit-Tests in 34 Testklassen passed (0 failed, 2 skipped)**.
   - Erfolgreiche Builds aller Build-Varianten: `assembleDebug`, `assembleRelease`, `assembleArchiveTest`, `assembleDebugAndroidTest`.
   - Nachweis aller 99 Veranstaltungen aus 2025 (59 Konzerte, 40 Autogrammstunden) und 96 Veranstaltungen aus 2026 (56 Konzerte, 40 Autogrammstunden).

---

## [1.4.0-alpha.4-prev] - 09.12.2026 (Phase 03: Jahresauswahl und Festivalarchiv)

### 🚀 Phase 03 – Jahresauswahl und Festivalarchiv

1. **Jahresauswahl im App-Titel:**
   - Einbindung eines interaktiven Dropdowns direkt im App-Titel (`RHZ [2026 (Archiv) ▼] - Band Planer`).
   - Dynamische Ermittlung der verfügbaren Festivaljahre aus dem validierten Manifest (`manifest.json`), sortiert in absteigender Reihenfolge.
   - Kennzeichnung abgeschlossener Festivaljahre als Archiv.
   - Automatische Auswahl des aktuellsten verfügbaren Festivals beim ersten Start und Wiederherstellung des zuletzt gewählten Jahres beim Neustart.
   - Kontrollierter Fallback auf das aktuellste verfügbare Jahr, falls ein gespeichertes Jahr nicht mehr im Manifest vorhanden ist.
   - Optimiertes UI-Layout für Smartphones mit Textkürzung (`TextOverflow.Ellipsis`) zum Schutz der Bedienungselemente und Action-Icons.

2. **Dynamische Datenquelle & Archivverwaltung:**
   - Erweiterung von `FestivalRepositoryManager` zur jahresspezifischen Bereitstellung von Festivaldaten anhand des ausgewählten Festivaljahres.
   - Zuordnung von Künstlern und Events über stabile IDs (`bandId`, `eventId`).
   - Vollständiger Erhalt des validierten 2026er Archiv-Datenbestands (58 Künstler, 56 Konzerte, 40 Autogrammstunden, 96 Gesamt-Events, Running Order und Tagesansichten).

3. **Jahresbezogene Favoriten & Alarmarchitektur:**
   - Strikte Trennung der Favoriten pro Festivaljahr in SharedPreferences (`favorite_bands_$year`), wodurch Favoriten beim Jahreswechsel weder verloren gehen noch überschrieben oder umgeordnet werden.
   - Erhalt und Schutz der bestehenden 2026er Migration (`favorites_migrated_2026`).
   - Abgeschlossene Festivaljahre erhalten keine neuen Alarme.
   - Der Wechsel des angezeigten Jahres storniert oder verändert keine Alarme anderer Festivaljahre.

4. **Qualitätssicherung & Tests:**
   - Hinzufügen einer umfassenden Regressionstest-Suite (`FestivalYearSelectionRegressionTest.kt`) für dynamische Jahresauswahl, Fallback-Verhalten, jahresspezifische Favoriten und Alarmisolierung.
   - 488 bestandene Unit-Tests in 33 Testklassen.
   - 12 bestandene Android-Instrumentierungstests auf dem verifizierten Emulator (`emulator-5554`).

---

## [1.4.0-alpha.3] - 07.12.2026 (Phase 02B: Produktive App-Umstellung auf JSON)

### 🚀 Phase 02B – Produktive App-Umstellung auf JSON

1. **Restarbeiten aus Phase 02A abgeschlossen:**
   - Explizite Datenerzeugung (`ExplicitAssetGenerationTask`) neu ausgeführt; alle 6 produktiven JSON-Dateien neu erzeugt und verifiziert.
   - Fest hinterlegte Soll-Prüfsummen in `BundledPackageChecksums.kt` auf den neuen Stand aktualisiert.
   - Nachgewiesene unterschiedliche Hell-/Dunkelfarben in `themes.json` (`#F4F6F4` vs `#121812`).
   - Leeres initiales Daten-Changelog (`[]`) und Abwesenheit von erfundenem `publishedAt` Zeitstempel nachgewiesen.
   - Vollständiger Paritätsbericht (`original_parity_report.txt` und `repository_parity_report.txt`) mit 96 Events (56 Konzerte, 40 Autogrammstunden) und 58 Künstlern ausgegeben.
   - Schutz vor Überschreiben von Assets in normalen Unit-Tests durch triggergeführte Generierung.
   - `testRepository_invalidFilePath_rejected` gehärtet: Unzulässiger Pfad (`../secret.json`) führt strikt zu `RepositoryResult.Error` und wird durch `assetStreamProvider` niemals geöffnet.
   - Strikte UTF-8-Dekodierungsprüfung unabhängig von Prüfsummenfehlern implementiert.
   - Alle 6 Paketdateien als verpflichtend definiert (`manifest.json`, `bands.json`, `themes.json`, `id_registry.json`, `changelog.json`, `json/festival_2026.json`).

2. **Gemeinsame produktive Datenquelle (`FestivalRepositoryManager.kt`):**
   - Einbindung von `AssetFestivalRepository` über den zentralen `FestivalRepositoryManager`.
   - `MainActivity`, `FestivalLogic`, `BootReceiver` und `NotificationReceiver` nutzen konsistent dieselben validierten Festivaldaten.
   - Vollständige Ablösung der produktiven Nutzung der hartcodierten `rockharz2026Bands`-Liste unter Beibehaltung als unabhängige Testreferenz.
   - Asynchrones Laden aus den Assets außerhalb des UI-Hauptthreads (`Dispatchers.IO`).
   - Verständliche Fehleranzeige in der UI bei ungültigem Datenbestand; keine Änderung an Favoriten, Einstellungen oder Alarmen bei Ladefehlern.

3. **Favoriten-Migration & UI-Hinweise:**
   - Verlustfreie, einmalige und wiederholsichere Favoriten-Migration in `favorite_bands_2026`.
   - Strikte Isolierung der historischen Konflikte 21 & 24 (Hämatom / Dominum) als `conflict_favorite_ids` sowie Erfassung unbekannter Alt-IDs in `unknown_favorite_ids`.
   - Anzeige eines informativen Hinweises in der UI bei Vorhandensein mehrdeutiger Favoriten ohne erzwingende Falschzuordnung.
   - Ursprüngliche `favorite_bands`-Menge als unveränderte Sicherung erhalten.

4. **Alarmkompatibilität & Sicherheit:**
   - Keine Erzeugung neuer Alarme für vergangene Veranstaltungen aus 2026.
   - Erhalt aller Erinnerungsoptionen und volle Unterstützung von Debug-Testalarmen über `DebugTestHelper`.
   - Neutralisierung des lokalen Benutzerpfads im Kommentar der `proguard-rules.pro`.
   - OSV-Sicherheitsbericht als Teilprüfung gekennzeichnet; Abdeckung der Schwachstelle GHSA-ghc9-756g-vrcv und Jackson-Transitivitäten durch Offline-Isolierung, 10 MB Payload-Limit und 64 Nesting-Limit dokumentiert.

---

## [1.4.0-alpha.2] - 07.12.2026 (Phase 01 & Phase 02A: Lokales Datenrepository & Produktives JSON-Paket)

### 🚀 Phase 02A – Produktiver JSON-Datenbestand und lokales Datenrepository

1. **Produktiver JSON-Datenbestand in Android-Assets (`app/src/main/assets/`):**
   - `manifest.json`: Paketmanifest (schemaVersion 1, latestYear 2026, SHA-256 Prüfsummen).
   - `bands.json`: Stammkatalog aller 58 Künstleridentitäten (Namen, Herkunft, ISO-Codes, Genres, Gründungsjahre, Aliases).
   - `id_registry.json`: Zentrales versioniertes ID-Register (`CentralIdRegistry`).
   - `themes.json`: Standard-Farbdesign `theme_rockharz_2026`.
   - `changelog.json`: Initiale Änderungsverfolgung `chg_001`.
   - `json/festival_2026.json`: Vollständige Running Order mit allen 96 Veranstaltungen (56 Konzerte, 40 Autogrammstunden).
   - Verlustfreie Datenübernahme, Auswertung der 06:00-Uhr-Festivaltagesgrenze, strikte Trennung von Debug-Events.
2. **Reproduzierbare Datenerzeugung (`FestivalDataPackageGenerator.kt`):**
   - Wiederverwendbare Generierungsroutine zur konsistenten Paketerzeugung, SHA-256-Berechnung und Schema-Validierung.
3. **Lokales Datenrepository (`AssetFestivalRepository.kt`):**
   - Sicheres Laden und strikte All-or-Nothing Validierung über `FestivalDataPackageValidator`.
   - Explizite Fehlerbehandlung bei fehlenden oder beschädigten Asset-Dateien / Prüfsummenfehlern.
   - Kein Netzwerkzugriff, keine Bilddownloads, keine UI- und Favoriten/Alarm-Seiteneffekte.
4. **Ergänzte Unit-Tests & Originaldatenparität (`AssetFestivalRepositoryTest.kt`):**
   - 8 gezielte Unit-Tests für gebündelte Assets, 100% Originaldatenparität, 96 stabile Event-IDs, 58 Künstler, beschädigte Assets, fehlerhafte Prüfsummen und Abwesenheit von Debug-Events.
   - **Unit-Tests:** **467 Tests in 30 Testklassen passed, 100 % GREEN**.
   - Builds: `assembleDebug`, `assembleRelease`, `assembleDebugAndroidTest` erfolgreich.

1. **Versionserhöhung:**
   - Versionsanhebung auf `1.4.0-alpha.2` (`versionCode = 16`).
2. **Implementierung der neuen Datenmodelle (`DynamicFestivalModels.kt`):**
   - `Band`: Zeitlose Entität mit Stammdaten, Herkunft (ISO-2 Code), Gründungsjahr, Subgenres, Beschreibungen, Trivia, Spotify-Links, Bildmedien und Quellenangaben.
   - `FestivalEvent`: Zeit- und jahresgebundene Veranstaltung (Konzert/Autogramm, nullable Start/Endzeiten bei unvollständiger Running Order, Status und Ersatzband-Referenz).
   - `FestivalYearData`: Festivaljahr mit Programmschema (2026 Archiv, 2027 Aktuell, 2028+ Dynamisch).
   - `BandImage`, `LicenseInfo`, `DataSourceRef`: Medien- & Quellzuordnungen für Lizenzen und Urheberrechte.
   - `ThemePreset`, `ColorSet`, `UserThemeSettings`: Entkoppelter Farbset-Speicher für das Theme-System.
   - `ChangeLogEntry`: Änderungsverfolgung für Feeds.
3. **Stabile ID-Strategie & Registratur (`AlarmIdRegistry.kt`, `StableIdGenerator.kt`):**
   - Slugifizierte Band-IDs (`band_heavysaurus`) und jahresbezogene Event-IDs (`evt_rhz_2026_band_heavysaurus_live_1`).
   - Disambiguierung bei gleichnamigen Bands (z. B. `band_custom_uk`).
   - Kollisionssichere ID-Registratur (`AlarmIdRegistry`) mit automatischer Kollisionserkennung und Persistenz.
   - Data-URIs (`app://rhz/event/$eventId`) und Notification-Tags zur eindeutigen PendingIntent-Identität.
4. **Datenvalidator (`FestivalDataValidator.kt`):**
   - UI-unabhängige Prüfung auf doppelte IDs, fehlende Bandreferenzen, ungültige Zeitfenster, Ersatzband-Verweise und Zyklen.
5. **Favoriten-Migration (`FavoritesMigrationHelper.kt`):**
   - Zuordnungsmatrix zur verlustfreien Abbildung aller 96 realen 2026er Alt-IDs (`"1".."56"`, `"sig_1".."sig_40"`) auf die neuen Event-IDs.
6. **Automatisierte Unit-Tests (`FestivalDataModelTest.kt`):**
   - 18 Unit-Tests für ID-Kollisionsprüfung, Migration, Validierung und JSON-Parsing hinzugefügt (**insgesamt 32 Unit-Tests passed**).
   - Verifikation von Debug-Build (`assembleDebug`) und Release-Build (`assembleRelease`).

---

## [1.4.0-alpha.1] - 07.12.2026 (Phase 00: Projektvorbereitung)

### 🚀 Entwicklungsauftakt: Multi-Year & Dynamische Datenversorgung

Projektvorbereitung und Architekturgrundlagen für die Transformation der App zu einem jahresübergreifenden Festivalplaner:

1. **Versionserhöhung & Branching:**
   - Neuer Entwicklungs-Branch `feature/festival-years-dynamic-data`.
   - Versionsanhebung auf `1.4.0-alpha.1` (`versionCode = 15`).
2. **Architektur- & Vorgabendokumentation (`docs/`):**
   - `ANFORDERUNGEN.md`, `ENTWICKLUNGSFAHRPLAN.md`, `DATENARCHITEKTUR.md`, `ENTWICKLUNGSSTATUS.md`, `TESTPLAN.md`.

---

## [1.3.0-beta.2] - 02.12.2026 (Gerätetests A–H bestanden)

### 🚀 Vollständige Verifizierung auf physischer Hardware (Pixel 10 Pro, Android 17, API 37)

Alle Gerätetests **A bis H** wurden erfolgreich auf dem physischen Testgerät durchgeführt und nachgewiesen (inkl. echtem Geräteneustart und automatischer `BootReceiver`-Wiederherstellung des exakten Alarms).

---

## [1.3.0-beta.1] - 02.12.2026

### 🚀 Testversion zur externen Codeprüfung (Git-Tag: `v1.3.0-beta.1`, `versionCode: 13`)

Entkoppelte Alarmplanung, BootReceiver, feste Festivalzeitzone `Europe/Berlin` und Korrektur der Favoritenanzeige bei Filtern (11 Unit-Tests gesamt).
