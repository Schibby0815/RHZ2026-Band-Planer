# Entwicklungsstatus: RHZ Band Planer

Dieses Dokument dient als lebender Entwicklungsbericht und wird nach jeder abgeschlossenen Phase aktualisiert.

---

## 1. Aktueller Projektstand

- **Entwicklungsphase:** `Phase 03 – Jahresauswahl und Festivalarchiv` (Vollständig abgeschlossen & abgenommen)
- **App-Version (`versionName`):** `1.4.0-alpha.4`
- **Build-Nummer (`versionCode`):** `18`
- **Git-Branch:** `feature/festival-years-dynamic-data`
- **Letzter stabiler Tag:** `v1.3.0-beta.2` (historisch unverändert)

---

## 2. Status der Entwicklungsaufgaben

### Abgeschlossene Aufgaben (Phase 01 bis Phase 03)
- [x] **Phase 03 – Jahresauswahl, Festivalarchiv & UI-Optimierung (Phase 03C):**
  - **Zweizeilige Titelleiste:** Zentrierter Titel `RHZ Band Planer` (erste Zeile) und übersichtliche Steuerungszeile (zweite Zeile: Dropdown, Wecker, Signings, Info, Theme). Keine Statusleistenüberlagerung durch `.statusBarsPadding()`.
  - **Dynamische Standardjahr-Auswahl:** Kalter App-Start öffnet automatisch das aktive/aktuelle Festivaljahr (z. B. ROCKHARZ 2026 bzw. 2027 vor dem Jahreswechsel) statt alter Archivjahre.
  - **Erhalt manueller Archivauswahl:** Manuelle Archivauswahlen bleiben während laufender App-Sitzung (Bildschirmrotation / Theme-Wechsel) via `rememberSaveable` erhalten.
  - **Verbindliche Absicherung von Ladevorgängen:** ID-basierte Entwertung veralter Ladevorgänge (`activeLoadRequestId`). Keine Überschreibung von UI oder SharedPreferences durch veraltete Ladevorgänge.
  - **Echtzeit-Zeitleistenkorrektur:** Entfernung künstlicher 30-Minuten-Fallbacks in der Favoriten-Zeitleiste bei Veranstaltungen ohne bekannte Endzeit (`endTime == null`).
  - **Gerätename für Testvariante:** Archiv-Testvariante heißt auf dem Android-Startbildschirm eigenständig „RHZ Archiv-Test“.
  - **Alle 12 manuellen Funktionstests vom Nutzer erfolgreich durchgeführt und abgenommen.**
  - **493 passed Unit-Tests (0 failed, 2 skipped) & 12 passed Android-Instrumentierungstests auf Emulator.**
- [x] **Phase 02B – Produktive App-Umstellung auf JSON:**
  - Gemeinsame produktive Datenquelle `FestivalRepositoryManager`, Favoriten-Migration & UI-Hinweise, Alarmkompatibilität & Sicherheit.
- [x] **Phase 02A – Produktiver JSON-Datenbestand und lokales Datenrepository:**
  - Produktives JSON-Paket in Android-Assets (`app/src/main/assets/`), Reproduzierbare Datenerzeugung, Lokales Datenrepository `AssetFestivalRepository`.
- [x] **Phase 01b.1 bis Phase 01b.7:**
  - ID-Register, Alarm-ID-Registratur, Legacy-Seed, Schema-Validierung, WCAG-Contrast, Paritätsprüfungen.

### Nächster konkreter Entwicklungsschritt
- **Phase 04:** Import der bestätigten 2027er Bands und Behandlung unvollständiger Zeiten.

---

## 3. Dokumentierte offene Punkte & Sicherheitsprüfung
- **Datenschutzprüfung:** 100 % konform. Keine personenbezogenen Pfade, Gerätekennungen, Zugangsdaten oder privaten E-Mail-Adressen.
- **Offene Prüfungen für spätere Phasen:**
  - Bibliotheks-Audit (networknt/json-schema-validator)
  - Laufzeitprüfung auf physischen Geräten vor Final Release
  - Anbindung entkoppelter Bildmedien- & Theme-Editoren (Phase 05 & Phase 06)
