# Entwicklungsfahrplan: RHZ Band Planer (Multi-Year & Dynamic Data)

Dieses Dokument beschreibt die phasenweise Umsetzung des Projekts. Jede Phase wird als eigenständiger Entwicklungsabschnitt umgesetzt, getestet, dokumentiert und committet.

---

## Übersicht der Entwicklungsphasen

### Phase 00 – Projektvorbereitung & Architekturgrundlagen (1.4.0-alpha.1)
- [x] Ausgangsstand sichern & Feature-Branch `feature/festival-years-dynamic-data` erstellen.
- [x] Versionserhöhung auf `1.4.0-alpha.1` (`versionCode = 15`).
- [x] Analyse der bestehenden Architektur.
- [x] Erstellung der verbindlichen Vorgaben: `ANFORDERUNGEN.md`, `ENTWICKLUNGSFAHRPLAN.md`, `DATENARCHITEKTUR.md`, `ENTWICKLUNGSSTATUS.md`, `TESTPLAN.md`.
- [x] Ausführen der bestehenden Unit-Tests & Debug-Build.

---

### Phase 01 – Datenmodell und ID-Struktur
- Entwurf der neuen Kotlin-Datenklassen (`Band`, `FestivalEvent`, `FestivalYearData`, `ChangeLogEntry`).
- Trennung von zeitloser Band-Entität (Name, Genre, Beschreibung, Bilder) und zeitgebundenem Festival-Event (Tages-Slot, Bühne, Start-/Endzeit, Typ).
- Definition der stabilen ID-Konventionen (z. B. `band_heavysaurus`, `evt_2026_heavysaurus_live`).
- Bereitstellung von Schemadateien und Daten-Validatoren.

---

### Phase 02 – Lokale JSON-Datenquelle & Favoriten-Migration
- Umstellung der bisherigen festen Liste `rockharz2026Bands` auf lokale JSON-Assets (`festival_data_2026.json`).
- Implementierung eines Kotlin JSON-Parsers (`kotlinx.serialization` oder `Moshi`).
- Verlustefreie Migration bestehender SharedPreferences-Favoriten (`favorite_bands`) auf das neue Event-ID-Schema.
- Unit-Tests für JSON-Parsing, Validierung und Migration.

---

### Phase 03 – Jahresauswahl & Archivansicht
- Einbau des Jahres-Dropdown-Menüs in die App-TopBar.
- Unterstützung der Festivaljahre 2026 (Archiv) und 2027 (Aktuell).
- Jahresspezifische Favoritenspeicherung (`favorite_bands_2026`, `favorite_bands_2027`).
- Abhaltung der Alarmplanung auf zukünftige Festivaljahre.

---

### Phase 04 – Import der bestätigten 2027er Bands
- Erstellung der initialen JSON-Datei für das Festivaljahr 2027 (`festival_data_2027.json`).
- Einpflegen aller bereits vom Festival verifizierten Bands für 2027.
- Behandlung von Bands ohne bekannte Tages- oder Uhrzeitzuweisung ("Bands ohne Tageszuordnung").

---

### Phase 05 – Erweiterte Bandprofile & Offline-Bild-Cache
- Erweiterung des `BandDetailDialog` um Herkunft, Gründungsjahr, Genre, ausführliche Beschreibungen und Trivia.
- Einbindung von Bandlogo und Bandfoto.
- Implementierung des Vollbild-Bildbetrachters mit Pinch-to-Zoom.
- Robuster Offline-Bild-Cache (z. B. via Coil oder OkHttp Cache) mit Fallback-Platzhaltern.

---

### Phase 06 – Theme-Editor & Jahresdesigns
- Erweiterung von `RockharzPlanerTheme` um dynamische Farbschemata.
- Erstellung von Jahres-Presets passend zum Webseitendesign von 2026 und 2027.
- Implementierung des Theme-Editors (geöffnet per langem Druck auf das Sonne/Mond-Icon).
- Farb-Presets, Custom-Color-Picker mit Live-Vorschau und Automatik-Modus.

---

### Phase 07 – Automatischer Datenchecker & GitHub Pipeline
- Erstellung des stündlichen Datencheckers (GitHub Actions Workflow & Python/Kotlin Scraper-Script).
- Veröffentlichung des Daten-Feeds auf GitHub Pages.
- Schema-Validierung und ID-Prüfung vor dem automatischen Commit des Feeds.

---

### Phase 08 – App-Updates, Änerungshistorie & Banners
- Einbau der Online-Versionsprüfung beim App-Start und per Einstellungen-Button.
- Benachrichtigungs-Banner bei erkannten Datenänderungen (neue Bands, Absagen, Zeitverschiebungen).
- Interaktiver Change-History Screen zur Anzeige aller Änderungen pro Jahr.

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
