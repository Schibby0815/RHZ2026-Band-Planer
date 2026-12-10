# Entwicklungsstatus: RHZ Band Planer

Dieses Dokument dient als lebender Entwicklungsbericht und wird nach jeder abgeschlossenen Phase aktualisiert.

---

## 1. Aktueller Projektstand

- **Entwicklungsphase:** `Phase 06 – Jahresdesigns und Theme-Editor` (Vollständig abgeschlossen)
- **App-Version (`versionName`):** `1.4.0-alpha.7`
- **Build-Nummer (`versionCode`):** `21`
- **Git-Branch:** `feature/festival-years-dynamic-data`
- **Letzter stabiler Tag:** `v1.3.0-beta.2` (historisch unverändert)

---

## 2. Status der Entwicklungsaufgaben

### Abgeschlossene Aufgaben (Phase 01 bis Phase 06)
- [x] **Phase 06 – Jahresdesigns und Theme-Editor (`1.4.0-alpha.7` / `versionCode = 21`):**
  - **Qualitätsvorarbeiten:** Abgesicherte Interim-Favoritenmigration für 2025/2026/2027 mit geprüftem `.commit()` und Speichersperre (`FestivalRepositoryManager`); strikte `bandId`-Bindung bei Spotify-Links (`SpotifyHelper`); durchgängige `Clock`-Injektion; einheitliche Festivaltagesgrenze `06:00 Uhr`; Auslagerung von Bild-/Speicher-/Alarmoperationen auf `Dispatchers.IO`; Herkunftsflaggen gemäß Nutzervorgabe ausschließlich in `BandDetailDialog`.
  - **Dynamisches Theme-System:** Weiterverwendung von `ColorSet`, `ThemePreset`, `UserThemeSettings`, `UserThemeSettingsSerializer`, `ThemeValidator` ergänzt um `ThemeSettingsManager` & `FestivalThemeCatalog`. Vollständige Ableitung aller UI-Oberflächenfarben inklusive Status- und Navigationsleiste aus dem aktiven Theme.
  - **Jahresdesigns & alternative Presets:** Verifizierte historische ROCKHARZ-Jahresdesigns für 2025 (Wayback Machine `20250617102559`), 2026 (Wayback Machine `20260604103146`) und 2027 (Live-Webseite `rockharz-festival.com`, abgerufen 10.12.2026) sowie 4 alternative Presets (*ROCKHARZ Standard – Grün*, *Inferno – Rot/Orange*, *Steel – Blau/Stahlgrau*, *Purple Metal – Violett*). Jedes Preset besitzt eigenständige, kontrastgeprüfte Hell- und Dunkelpaletten (WCAG AA $\ge 4{,}87:1$).
  - **Theme-Editor (`ThemeEditorDialog`):** Öffnen per langem Druck auf das Sonne/Mond-Icon oder über `InfoDialog`. Alle drei Design-Modi (*Jahresdesign automatisch*, *Vorgefertigte Designs*, *Eigene Farben*) unmittelbar mehrzeilig sichtbar (`FlowRow`, kein horizontales Scrollen). Alle 7 `ColorSet`-Felder getrennt für Hell/Dunkel, HSV-Farbwähler, HEX-Eingabe, Echtzeit-WCAG-Prüfung, Live-Vorschau, Speichern/Abbrechen/Wiederherstellen. Keine Alarmänderungen oder Zustandsverluste bei Theme-Wechseln.
  - **Abgesicherte Favoritenspeicherung (`FavoriteSaveCoordinator`):** Strikt sequenzielle FIFO-Persistierung schneller aufeinanderfolgender Favoritenänderungen, jahresbezogener Schutz gegen veraltete Speichervorgänge, `awaitIdle()`-Barriere vor Jahreswechseln, dauerhafter Erhalt unbekannter/nicht mehr zuordenbarer Favoriten ohne Wiederherstellung bewusst entfernter bekannter Favoriten, Alarmabgleich erst nach erfolgreichem Commit sowie sichtbare Fehlerbehandlung.
  - **Datenintegrität, Tests & Abnahme:** Validierte Paketgenerierung (Main zuerst, ArchiveTest danach) mit identischen gemeinsamen Jahresdateien (`festival_2026.json`, `festival_2027.json`) und 100 % unveränderten Band-/Event-IDs; aktualisierte `BundledPackageChecksums.kt`. **522 passed Unit-Tests (524 gesamt, 2 skipped wegen fehlender OS-Symlink-Berechtigung unter Windows, 0 failed)** in 39 XML-Suites mit `--rerun-tasks`, 0 Asset-Abweichungen, **12/12 Android-Instrumentierungstests** auf `emulator-5554`, alle 4 APK-Builds erfolgreich sowie **9/9 manuelle Abnahmetests** durch den Nutzer bestanden.
- [x] **Phase 05 / 05E – Bandprofile, Herkunftsflaggen, Bandbilder & Technischer Abschluss:**
  - **Bandprofile & Herkunftsflaggen:** Vollständige Rich-Profiles für alle 50 2027er Bands sowie 2026/2025 mit Emoji-Herkunftsflagge, Land, Gründungsjahr, Genre, Subgenres, deutscher Kurzbeschreibung und Wissenswertem. *(Hinweis: Flaggen gemäß Nutzerwunsch ab Phase 06 ausschließlich in `BandDetailDialog`.)*
  - **Detail-Dialog & Bild-Zoom:** Vollbild-Detaildialog (`BandDetailDialog`) mit Zustandserhaltung bei Rückkehr. Interaktiver Vollbild-Zoom (`FullscreenImageZoomDialog`) mit Gestensteuerung (Pinch-to-Zoom & Pan).
  - **Stabile IDs & Týr-Erhaltung:** Wiederherstellung der ursprünglichen ID `band_tyr` und `evt_rhz_2025_band_tyr_live_1` durch Akzent-Handhabung (`ý` -> `y`) in `StableIdGenerator`.
  - **Spotify-Validierung:** Eindeutige Zuordnung verifizierter Spotify-IDs und Ablehnung falscher Kombinationen von Band & Spotify-ID mit Such-Fallback (`SpotifyHelper.isVerifiedArtistCombination`).
  - **Generierung & Datenqualität:** Exakte Quellen für Arch Enemy und Týr. Unveränderte System-Property-Weitergabe & Löschschutz für Triggerdateien. 100 % Übereinstimmung von In-Memory- und Disk-Daten.
  - **Soll-Prüfsummen & Verifikation:** Aktualisierung von `BundledPackageChecksums.kt` in Debug, Release und ArchiveTest.
  - **Testabdeckung & Verifikation:** 505 passed Unit-Tests (507 gesamt, 0 failed, 2 skipped, XML-evaluiert). 12 passed Android-Instrumentierungstests auf Emulator-5554. Alle 4 Builds (`assembleDebug`, `assembleRelease`, `assembleArchiveTest`, `assembleDebugAndroidTest`) erfolgreich. Beide Apps auf Emulator bereitgestellt und verifiziert.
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
- **Phase 07:** Automatischer Datenchecker & GitHub Pipeline.

---

## 3. Dokumentierte offene Punkte & Sicherheitsprüfung
- **Datenschutzprüfung:** 100 % konform. Keine personenbezogenen Pfade, Gerätekennungen, Zugangsdaten oder privaten E-Mail-Adressen in Quellcode, Assets oder Dokumenten.
- **Offene Bandrecherche:** Einzelne Bandprofile und Metadaten (u. a. weitere Quellenverifikationen für 2025/2026/2027 sowie offene Running-Order-Zeiten für 2027 sobald veröffentlicht) stehen noch aus.
- **Offene Spotify-Verifizierung:** Verifizierung noch offener bzw. fehlender Spotify-Künstler-IDs für einzelne Bands aus 2025/2026/2027 (bis zur eindeutigen Verifikation greift sicher die Spotify-Suche über `SpotifyHelper`).
- **Echte Bandbilder & Medienprüfung:** Aktuell werden Platzhaltergrafiken angezeigt, solange keine rechtlich freigegebenen (`isApproved = true`) Bandfotos/-logos vorliegen. Die vollständige End-to-End-Prüfung realer Medien-URLs über `MediaValidator` und `ImageCacheManager` (Limits: 10 MB RAM, max. 2 MB Einzeldatei, max. 10 MB Disk-Cache) bleibt offen.
- **Bibliotheks-Audit:** Formales Sicherheits- und Lizenz-Audit der verwendeten Drittbibliotheken (`com.networknt:json-schema-validator`, Jackson) steht noch aus.
- **Repository-Altlasten:** Historische Prüf-/Paritätsberichte (z. B. `app/docs/*parity*report*.txt`) und ältere Übergangsartefakte verbleiben dokumentiert zur späteren Bereinigung außerhalb der Feature-Phasen.
- **Laufzeitprüfung auf physischen Geräten:** Finale Verifikation (inkl. Alarm-, Boot- und Medienverhalten) auf echter Hardware in Phase 10.
