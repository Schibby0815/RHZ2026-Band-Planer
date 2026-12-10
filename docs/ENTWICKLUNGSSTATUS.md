# Entwicklungsstatus: RHZ Band Planer

Dieses Dokument dient als lebender Entwicklungsbericht und wird nach jeder abgeschlossenen Phase aktualisiert.

---

## 1. Aktueller Projektstand

- **Entwicklungsphase:** `Phase 05 – Bandprofile, Herkunftsflaggen, Bandbilder & Technischer Abschluss Phase 05E` (Vollständig abgeschlossen)
- **App-Version (`versionName`):** `1.4.0-alpha.6`
- **Build-Nummer (`versionCode`):** `20`
- **Git-Branch:** `feature/festival-years-dynamic-data`
- **Letzter stabiler Tag:** `v1.3.0-beta.2` (historisch unverändert)

---

## 2. Status der Entwicklungsaufgaben

### Abgeschlossene Aufgaben (Phase 01 bis Phase 05E)
- [x] **Phase 05 / 05E – Bandprofile, Herkunftsflaggen, Bandbilder & Technischer Abschluss:**
  - **Bandprofile & Herkunftsflaggen:** Vollständige Rich-Profiles für alle 50 2027er Bands sowie 2026/2025 mit Emoji-Herkunftsflagge, Land, Gründungsjahr, Genre, Subgenres, deutscher Kurzbeschreibung und Wissenswertem.
  - **Detail-Dialog & Bild-Zoom:** Vollbild-Detaildialog (`BandDetailDialog`) mit Zustandserhaltung bei Rückkehr. Interaktiver Vollbild-Zoom (`FullscreenImageZoomDialog`) mit Gestensteuerung (Pinch-to-Zoom & Pan).
  - **Stabile IDs & Týr-Erhaltung:** Wiederherstellung der ursprünglichen ID `band_tyr` und `evt_rhz_2025_band_tyr_live_1` durch Akzent-Handhabung (`ý` -> `y`) in `StableIdGenerator`.
  - **Spotify-Validierung:** Eindeutige Zuordnung verifizierter Spotify-IDs und Ablehnung falscher Kombinationen von Band & Spotify-ID mit Such-Fallback (`SpotifyHelper.isVerifiedArtistCombination`).
  - **Generierung & Datenqualität:** Exakte Quellen für Arch Enemy und Týr. Unveränderte System-Property-Weitergabe & Löschschutz für Triggerdateien. 100 % Übereinstimmung von In-Memory- und Disk-Daten.
  - **Soll-Prüfsummen & Verifikation:** Aktualisierung von `BundledPackageChecksums.kt` in Debug, Release und ArchiveTest.
  - **Testabdeckung & Verifikation:** 505 passed Unit-Tests (507 gesamt, 0 failed, 2 skipped, XML-evaluiert). 12 passed Android-Instrumentierungstests auf Emulator-5554. Alle 4 Builds (`assembleDebug`, `assembleRelease`, `assembleArchiveTest`, `assembleDebugAndroidTest`) erfolgreich. Beides Apps auf Emulator bereitgestellt und verifiziert.
- [x] **Phase 04 – Integration ROCKHARZ 2027:**
  - **Einbindung ROCKHARZ 2027:** 50 bestätigte Bands (07.07. – 10.07.2027) vollständig ohne erfundene Zeiten/Bühnen integriert (`EventStatus.ANNOUNCED`, Programmstatus `PARTIALLY_SCHEDULED`).
  - **Wiederkehrende Künstler & Stabile IDs:** Wiederverwendung bestehender `bandId`s für wiederkehrende Künstler und Generierung stabiler `eventId`s für 2027.
  - **Kaltstart-Standardjahr:** Automatische Vorauswahl von ROCKHARZ 2027 beim vollständigen App-Neustart.
  - **UI-Hinweis & Sortierung:** Banner „ℹ️ Hinweis für 2027: Running Order noch nicht veröffentlicht.“, alphabetische Tages-Sortierung für zeitlose Bands, korrekte Tageszuordnung in Favoriten.
  - **Alarmisolierung & Sicherheit:** Keine Alarme für unvollständig terminierte Events. Absicherung der Ladelogik gegen veraltete Request-IDs.
- [x] **Phase 03 – Jahresauswahl, Festivalarchiv & UI-Optimierung (Phase 03C):**
  - **Zweizeilige Titelleiste:** Zentrierter Titel `RHZ Band Planer` (erste Zeile) und übersichtliche Steuerungszeile (zweite Zeile: Dropdown, Wecker, Signings, Info, Theme).
  - **Dynamische Standardjahr-Auswahl:** Kalter App-Start öffnet automatisch das aktive/aktuelle Festivaljahr statt alter Archivjahre.
  - **Verbindliche Absicherung von Ladevorgängen:** ID-basierte Entwertung veralteter Ladevorgänge (`activeLoadRequestId`).
- [x] **Phase 02B – Produktive App-Umstellung auf JSON:**
  - Gemeinsame produktive Datenquelle `FestivalRepositoryManager`, Favoriten-Migration & UI-Hinweise, Alarmkompatibilität & Sicherheit.
- [x] **Phase 02A – Produktiver JSON-Datenbestand und lokales Datenrepository:**
  - Produktives JSON-Paket in Android-Assets (`app/src/main/assets/`), Reproduzierbare Datenerzeugung, Lokales Datenrepository `AssetFestivalRepository`.
- [x] **Phase 01b.1 bis Phase 01b.7:**
  - ID-Register, Alarm-ID-Registratur, Legacy-Seed, Schema-Validierung, WCAG-Contrast, Paritätsprüfungen.

### Nächster konkreter Entwicklungsschritt
- **Phase 06:** Theme-Editor & Jahresdesigns.

---

## 3. Dokumentierte offene Punkte & Sicherheitsprüfung
- **Datenschutzprüfung:** 100 % konform. Keine personenbezogenen Pfade, Gerätekennungen, Zugangsdaten oder privaten E-Mail-Adressen.
- **Offene Bildcache- & Medienprüfungen:**
  - `ImageCacheManager`: Speicher-Limits auf 10 MB RAM, max. 2 MB Einzeldatei und max. 10 MB Disk-Cache festgelegt.
  - `MediaValidator`: Unterscheidung von freigegebenen (`isApproved = true`), ungeklärten und ungültigen/unsicheren Medien-URLs. Isolierung unsicherer HTTP-Links.
- **Offene Prüfungen für spätere Phasen:**
  - Bibliotheks-Audit (networknt/json-schema-validator)
  - Laufzeitprüfung auf physischen Geräten vor Final Release
  - Theme-Editor & Jahresdesigns (Phase 06)
