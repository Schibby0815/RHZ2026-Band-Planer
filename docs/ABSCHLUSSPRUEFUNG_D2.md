# Technische Abschlussprüfung D2 & Entwicklungscheckpoint

**Status:** Entwicklungscheckpoint (KEINE produktive Freigabe)
**Version:** 1.4.0-alpha.2 (versionCode 16)
**Branch:** feature/festival-years-dynamic-data

---

## 1. Teststatistiken & Nachweise

- **Unit-Tests:** 459 Gesamt (457 bestanden, 2 übersprungen aufgrund von Betriebssystem-Symlink-Restriktionen, 0 fehlgeschlagen)
- **Android-Instrumentierungstests (Emulator):** 10 Gesamt (10 bestanden, 0 fehlgeschlagen, 0 übersprungen)
- **Paket-Validierung:** Schema-Validierung aller 6 JSON-Schemata (`MANIFEST`, `BANDS`, `FESTIVAL_YEAR`, `THEMES`, `CHANGELOG`, `ID_REGISTRY`) erfolgreich.

---

## 2. Technische Korrekturen & Sicherheitsfunktionen

1. **Historische Analyse (`scripts/analyze_historical_tags.py`):**
   Dynamische Einlesung der 96 Zuordnungen aus `Legacy2026IdentitySeed.kt`. Erkennung historischer Namenskonflikte sowie Signing-Events. `v1.0.2` und `v1.0.3` verbleiben als `UNVERIFIED`.
2. **Originaldatenvergleich (`app/src/test/java/com/rhz2026bandplaner/Original2026DataParityTest.kt`):**
   Prüfung des `dayDate` gemäß 06:00-Uhr-Festivaltagesgrenze. Zuordnung von Künstlern via Registry-Identitäten.
3. **Registry- und Identitätsschutz (`app/src/main/java/com/rhz2026bandplaner/data/IdRegistry.kt`):**
   Normalisierung von Namen, Ländercodes (DE) und Identitätsschlüsseln (`musicBrainzId`, `wikidataId`). Erhalt der Groß-/Kleinschreibung für Spotify-IDs (`spotifyId`). Stabile IDs (`bandId`, `eventId`) werden unverändert belassen und per Regex validiert.
4. **Medien-Quarantäne (`app/src/main/java/com/rhz2026bandplaner/data/MediaValidator.kt` & `FestivalDataPackageValidator.kt`):**
   Importierte `isApproved`-Flags in JSON-Dateien werden ignoriert (`isApproved = false`). Bilder ohne explizite Freigabe verbleiben in der Quarantäne (`unapprovedImagesMap`). Unsichere Logo- und Quell-URLs werden gefiltert.
5. **Dateisystem-Sicherheit (`FestivalDataPackageValidator.kt`):**
   Umstellung auf Iterator-basierten Durchlauf (`walkTopDown().iterator()`) zum garantierten Abbruch bei Grenzüberschreitungen. Ablehnung von symbolischen Datei- und Verzeichnislinks.

---

## 3. Dokumentierte offene Punkte & Einschränkungen

- **Bibliotheks-Sicherheitsprüfung:** Eine automatisierte Abfrage gegen aktuelle CVE-Datenbanken (z. B. OSV/NVD) erfordert externe Scan-Tools und ist für diesen Checkpoint als offen vormerkt.
- **Vollständige Absicherung verschachtelter Medien-URLs:** Tief verschachtelte URLs in optionalen Drittquellen erfordern bei künftigen API-Erweiterungen kontinuierliche Sanitisierung.
- **Historische Favoritenzuordnungen:** Altlasten aus unvollständigen Versionen (v1.0.2 / v1.0.3) verbleiben als nicht verifizierbar dokumentiert.
- **Manuelle Freigabepunkte:** Die finale inhaltliche Freigabe von importierten Datenpaketen erfolgt ausschließlich über einen vertrauenswürdigen lokalen Freigabemechanismus.
