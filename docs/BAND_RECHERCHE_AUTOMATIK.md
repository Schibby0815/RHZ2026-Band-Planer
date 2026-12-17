# Automatische Bandrecherche & Dynamische Spotify-Links (Phase 09C)

## Anbindung an die stündliche Festivalüberwachung

Jeder neue Band- oder Ersatzbandeintrag wird anhand seiner eigenen Änderungs-ID geprüft. Auch bei einem gesperrten Gesamtpaket läuft die Recherche für unabhängig offene Bands. Abgelehnte Vorschläge und redaktionell geschützte Bandprofile bleiben gesperrt. Unbearbeitete Vorschläge mit technischem Netzwerkfehler bei Identität oder Bildrecherche dürfen nach einem Tag und nach einem weiteren Abstand von zwei Tagen erneut geprüft werden. Nach drei Versuchen oder bei manueller Bearbeitung ist eine redaktionelle Entscheidung erforderlich. Geschützte Bandprofile und vorhandene Entscheidungen werden berücksichtigt. Jeder fertige Vorschlag wird einzeln gespeichert. Quellenfehler, nicht eindeutige Künstler und fehlende Rechte bleiben im Prüfbericht sichtbar. Im Workflow führt die Wiederherstellung des Vorschlagsspeichers die Recherche über frische Runner hinweg fort. [Betriebsanleitung](GITHUB_ACTIONS_EINRICHTUNG.md)

Diese Anleitung beschreibt den dauerhaften, reproduzierbaren Ablauf zur automatischen Recherche neu erkannter Bands, zur redaktionellen Prüfung und inhaltsgebundenen Freigabe sowie zur sicheren Auslieferung verifizierter Spotify-Links über signierte Datenpakete – ohne kostenpflichtige KI-APIs und ohne neuen App-Build ab Version `1.4.0-alpha.12` (`versionCode = 26`).

---

## 1. Vertrauenskette für dynamische Spotify-Links

Ab **Mindest-App-Version `1.4.0-alpha.12` (`versionCode = 26`)** gilt folgende geschlossene Vertrauenskette:

1. **Geprüfte Künstleridentität:** Automatische Recherche gegen MusicBrainz, Wikidata, offizielle Band-Website und Spotify-oEmbed (`scripts/rockharz_checker/band_research.py`). Namensgleichheit allein reicht niemals aus; Homonyme, fehlende Belege, Jahreskonflikte oder Solokünstler-Geburtsjahre werden als `MANUAL_REVIEW_REQUIRED` markiert und erhalten keinen automatischen Spotify-Link.
2. **Inhalts- und identitätsgebundene redaktionelle Freigabe:** `scripts/research_new_bands.py approve` bindet die Freigabe kryptografisch über `approvedContentSha256` und `approvedBandId` eindeutig an Store-Schlüssel, äußere `bandId`, `proposedProfile.bandId`, Bandnamen und Profilinhalt. Jede nachträgliche Bearbeitung (`edit` oder Manipulation von Inhalt bzw. Zielband-ID in `band_research_proposals.json`) entwertet die Freigabe automatisch (`APPROVAL_INVALIDATED` / `IDENTITY_MISMATCH`).
3. **Validiertes & Ed25519-signiertes Datenpaket:** `scripts/research_new_bands.py apply` prüft vorab auf identische/überlappende Ausgabepfade, Verknüpfungen (Symlinks/Junctions), fremde Verzeichnisse und geschützte Projektbestände, erhält bereits angewendete (`APPLIED`) Vorschläge bei wiederholten Läufen idempotent, übernimmt gültig freigegebene Vorschläge in `bands.json` (inkl. `spotifyVerification`-Objekt mit `status = "VERIFIED"`, `verifiedBandId`, `verifiedSpotifyId`, `verifiedAt`, `approvalSha256`, `sourceUrl`), synchronisiert `id_registry.json` und ersetzt das Ausgabeverzeichnis transaktional mit automatischem Rollback bei Fehlern. Anschließend signiert `scripts/publish_rockharz_package.py` das vollständige Paket mit Ed25519 (`package_index.json` + `package_index.json.sig`).
4. **Strenge Prüfung & Aktivierung in der App:** `FestivalDataPackageValidator.kt` und `OnlinePackageVerifier.kt` prüfen Ed25519-Signatur, Checksums, `bands.schema.json`, die Übereinstimmung von `spotifyVerification` mit `bandId`, `spotifyId`, `spotifyUrl` (`https://open.spotify.com/artist/<22-Zeichen-ID>`) sowie den identischen Eintrag in `id_registry.json`.
5. **Sichere Verlinkung in `SpotifyHelper.kt`:** Nur Bands aus einem aktivierten, vertrauenswürdigen Paket (`isFromTrustedPackage = true`) mit gültiger `spotifyVerification` und ohne Kollision mit bestehenden Künstlern erhalten den direkten Spotify-Künstlerlink – **ohne Eintrag in `VERIFIED_ARTIST_MAP`**. Bestehende 164 verifizierte Links und historische Pakete `#1`–`#7` bleiben zu 100 % abwärtskompatibel; unverifizierte oder widersprüchliche Angaben fallen jederzeit sicher auf die Spotify-Suche zurück.

---

## 2. Schritt-für-Schritt-Bedienung (Lokal & GitHub)

### A. Wie wird die Recherche gestartet?

**1. Gekoppelt mit dem ROCKHARZ-Datenchecker (empfohlen bei neuen Festivalankündigungen):**
```bash
python scripts/check_rockharz_data.py \
  --baseline-dir app/src/main/assets \
  --schema-dir app/src/main/resources/schema \
  --output-dir build/rockharz-checker \
  --dry-run \
  --research-new-bands
```
*Hinweis:* Der Datenchecker bleibt vollständig fehlerisoliert – Netzwerkfehler in der Bandrecherche beschädigen niemals das Festival-Kandidatenpaket.

**2. Eigenständig für ein bestehendes Kandidatenpaket oder einzelne Bandnamen:**
```bash
# Alle neuen/unvollständigen Bands aus einem Kandidatenpaket recherchieren
python scripts/research_new_bands.py \
  --research-dir build/rockharz-checker/band_research \
  research \
  --candidate-dir build/rockharz-checker/candidate_package \
  --baseline-dir app/src/main/assets \
  --curated-research-dir docs/band_research

# Oder gezielt für einzelne Bandnamen
python scripts/research_new_bands.py \
  --research-dir build/rockharz-checker/band_research \
  research \
  --band-name "Sabaton" \
  --baseline-dir app/src/main/assets \
  --curated-research-dir docs/band_research
```

**3. Manuell über GitHub Actions (ohne neuen Cron-Zeitplan, ohne Veröffentlichung):**
- Workflow: `.github/workflows/rockharz-band-research.yml` (`workflow_dispatch`)
- Optional `year` oder `band_names` angeben; der Prüfbericht erscheint in der GitHub Step Summary, `band_research_proposals.json` und `band_research_report.md` stehen als Workflow-Artefakt bereit.

### B. Wo liegen Vorschläge, Prüfbericht und Cache?
Standardmäßig unter `build/rockharz-checker/band_research/` (bzw. dem per `--research-dir` gewählten Verzeichnis):
- **`band_research_report.md`** – Menschenlesbarer Prüfbericht mit allen Feldern, Konflikten, offenen Fragen, Quellen und Abrufzeiten (`fetchedAt`).
- **`band_research_proposals.json`** – Maschinenlesbarer Vorschlags- und Freigabespeicher inkl. `proposalContentSha256`.
- **`research_cache.json`** – Persistenter HTTPS-Cache (TTL 14 Tage), der redundante Abrufe bei wiederholten Läufen verhindert.

Statusübersicht jederzeit abrufbar über:
```bash
python scripts/research_new_bands.py --research-dir build/rockharz-checker/band_research status
```

### C. Wie werden Vorschläge korrigiert, freigegeben oder abgelehnt?

**Redaktionell ergänzen oder Konflikte auflösen** *(entwertet eine frühere Freigabe automatisch!)*:
```bash
python scripts/research_new_bands.py \
  --research-dir build/rockharz-checker/band_research \
  edit \
  --band-id band_sabaton \
  --editor "RHZ-Redaktion" \
  --description "Schwedische Power-Metal-Band aus Falun, gegründet 1999." \
  --trivia "Bekannt für historisch geprägte Konzeptalben." \
  --note "Redaktionelle Texte ergänzt"
```
Bei gelösten Konflikten (z. B. nach Prüfung eines Gründungsjahr-Konflikts): `--founded-year 2021 --resolve-conflict YEAR_CONFLICT`.

**Inhaltsgebunden freigeben (bindet an aktuellen `proposalContentSha256`):**
```bash
python scripts/research_new_bands.py \
  --research-dir build/rockharz-checker/band_research \
  approve \
  --band-id band_sabaton \
  --reviewer "RHZ-Redaktion" \
  --note "Quellen, Identität und Spotify-oEmbed geprüft."
```

**Ablehnen (wird nicht übernommen und nicht erneut identisch vorgeschlagen):**
```bash
python scripts/research_new_bands.py \
  --research-dir build/rockharz-checker/band_research \
  reject \
  --band-id band_beispiel \
  --reviewer "RHZ-Redaktion" \
  --reason "Kein gültiger Band-Eintrag."
```

### D. Wie gelangt ein freigegebenes Profil in ein Datenpaket?

**1. Freigegebene Vorschläge in ein validiertes Kandidatenpaket übernehmen:**
```bash
python scripts/research_new_bands.py \
  --research-dir build/rockharz-checker/band_research \
  apply \
  --source-package-dir build/rockharz-checker/candidate_package \
  --output-package-dir build/rockharz-checker/candidate_enriched \
  --schema-dir app/src/main/resources/schema \
  --baseline-dir app/src/main/assets \
  --curated-research-dir docs/band_research
```
*(Wurden Inhalte nach der Freigabe bearbeitet, lehnt `apply` den Vorschlag mit `APPROVAL_INVALIDATED` strikt ab. Bestehende kuratierte Phase-09B-Bestandsprofile bleiben strikt geschützt.)*

**2. Den vollständigen angereicherten Bestand prüfen und freigeben.** Eine Profilfreigabe betrifft den einzelnen Vorschlag. Für die spätere Paketbereitstellung müssen Monitorbericht und Freigabe sämtliche tatsächlich enthaltenen Nutzdateien binden. Nachträgliche Anreicherungen erfordern einen neuen, belegten Kandidatenstand. Ein separat erzeugtes Verzeichnis reicht für den regulären Publisher nicht aus. [Lokale Veröffentlichungsfreigabe](PHASE_09G_LOKALE_UPDATEKETTE.md).

---

## 3. Was läuft automatisch – und was bleibt bewusst manuell?

| Bereich | Automatisch | Bewusst manuell / redaktionell |
|---|---|---|
| Erkennung neuer Bands | `check_rockharz_data.py` & `discover_unresearched_bands` | Klärung mehrdeutiger/ähnlicher Schreibweisen (`MANUAL_REVIEW`) |
| Künstleridentität (MusicBrainz / Wikidata) | Eindeutige Treffer mit stützenden Genre-/Gruppen-/Querverweis-Signalen | Homonyme & unklare Treffer (`AMBIGUOUS`) |
| Herkunftsland & ISO-Code | Übernahme bei Übereinstimmung (MusicBrainz/Wikidata) | Entscheidung bei `COUNTRY_CONFLICT` oder fehlenden Angaben |
| Gründungsjahr | Übernahme nur bei Gruppen & eindeutigen Quellen | Entscheidung bei `YEAR_CONFLICT` (Gründung vs. Vorgänger/Debüt) sowie Solokünstler (`SOLO_ARTIST_NO_BIRTH_YEAR`) |
| Genre & Subgenres | Normalisierte Übernahme aus MusicBrainz-Tags & Wikidata `P136` | Redaktionelle Feinauswahl / Ergänzung bei fehlenden Tags |
| Kurzbeschreibung & Trivia | Nur sachlicher Minimalsatz aus belegten Fakten; `trivia = null` | Redaktionelle Ausformulierung & Trivia (`edit`) |
| Spotify-Link | Vorprüfung über MusicBrainz/Wikidata/Website + `oEmbed`-Titelabgleich | Verbindliche Freigabe (`approve`) sowie Klärung bei Konflikten oder Such-Fallbacks |
| Bestandsschutz & Veröffentlichung | Automatisches Überspringen kuratierter Phase-09B-Profile, Cache, Schema-Prüfung | Freigabe, Signierung & Veröffentlichung (niemals automatisch) |

---

## 4. Bekannte Grenzen & Kompatibilität

- **Mindest-App-Version für dynamische Spotify-Links neuer Bands:** `1.4.0-alpha.12` (`versionCode = 26`). Ältere App-Versionen kennen das optionale Feld `spotifyVerification` nicht und verlangen die gewohnte strenge Schema-Prüfung; ältere Pakete `#1`–`#7` ohne `spotifyVerification` funktionieren in `1.4.0-alpha.12` weiterhin uneingeschränkt.
- **Spotify-Suchfallback (unverifizierte Bands):** Bei unverifizierten Bands (ohne geprüfte Künstler-ID) versucht die App auf Android zunächst den nativen Deep-Link `spotify:search:<query>` (für Geräte mit installierter Spotify-App) und fällt ohne installierte Spotify-App auf `https://open.spotify.com/search/results/<query>` im mobilen Browser zurück. Hintergrund: Spotify Mobile Web leitet das ältere Muster `https://open.spotify.com/search/<query>` im mobilen Browser clientseitig auf `https://open.spotify.com/search/recent` mit leerem Suchfeld um, während `/search/results/<query>` Suchfeld und Künstlertreffer direkt vorlädt. *Verbleibende Einschränkungen:* Die Web-Route `/search/results/<query>` wird von Spotify clientseitig betrieben und kann sich durch spätere Spotify-Web-Änderungen verändern; ohne Spotify-App bzw. ohne aktiven Spotify-Login ist im mobilen Browser zudem die direkte Wiedergabe durch Spotify eingeschränkt (Suchergebnisse und Künstlerseite sind jedoch unmittelbar sichtbar).
- **Externe API-Verfügbarkeit:** MusicBrainz kann kurzzeitig HTTP `503` liefern (Rate-Limit/Last). Der Ablauf fällt dann selbstständig auf Wikidata zurück, nutzt den lokalen Cache und schützt den Festival-Datenchecker vollständig vor Fehlern.
- **Kein automatisches Bild-Scraping & keine bezahlten KI-APIs:** Es werden ausschließlich freie, sachliche Metadatenquellen über die Python-3.12-Standardbibliothek genutzt.

---

## 5. Verifikation, Regressionstests & Manuelle Abnahme (Phase 09C abgeschlossen)

- **Automatisierte Regressionstests:**
  - **44/44 Python-Tests** (`scripts/tests/test_band_research.py` mit 12 Phase-09C-Tests inkl. idempotenter Mehrfachanwendung, Zielband-Bindung `IDENTITY_MISMATCH`, Ausgabepfad-/Verknüpfungs-/Rollback-Schutz sowie 32 bestehende Datenchecker-/Signiertests + Python-3.12-AST-Audit).
  - **585 passed Kotlin-Unit-Tests** (587 gesamt, 2 bekannte Windows-Symlink-Skips, 0 failed) inkl. `Phase09CAutoResearchAndDynamicSpotifyTest.kt` (5 Tests).
  - **25/25 Android-Instrumentierungstests** (aus dem letzten Korrekturlauf auf API 37) inkl. `Phase09CDynamicSpotifyAndroidTest.kt`.
  - **4/4 APK-Builds** (`debug`, `release`, `archiveTest`, `debugAndroidTest`) mit **0 Test-Leaks** in `debug`/`release` und 100 % unveränderten Datenpaketen `#1`–`#8` sowie gebündelten Assets.
- **Manuelle Abnahme (Pixel 10 Emulator / Android API 37):**
  - Erfolgreich abgeschlossen: Übernahme `#7 → #8`, automatisch recherchiertes & freigegebenes `Sabaton`-Profil, dynamischer verifizierter Spotify-Direktlink über Running Order, Bandprofil und Favoriten, bestehender `Rauhbein`-Direktlink, korrigierter Such-Fallback für `Blind Guardian` (alle 3 Einstiegspunkte) und `Third Class Party` (auch in der normalen App) mit vorbelegtem Suchfeld ohne `/search/recent`-Redirect, Persistenz nach App- und Emulator-Neustart, Ablehnung älterer Pakete, Erhalt von Archiv-Favoriten/Jahresdesign/15-Min.-Erinnerung sowie strikte Isolation der normalen App (`2026`/`2027`, kein `Sabaton`).
  - **Einschränkung:** Alle Spotify-Prüfungen erfolgten über **Chrome ohne installierte native Spotify-App**; das Verhalten mit installierter Spotify-App bleibt als ergänzende Geräteprüfung vor der Beta-Freigabe vorgemerkt.
- **Benutzerdatenschutz bei zukünftigen Tests:** Verbindlicher Vor-/Nachprüfablauf und strikte Trennung zwischen manuellem Abnahmegerät (`emulator-5554`) und separatem Testemulator für Instrumentierungstests siehe `docs/TESTPLAN.md` (Abschnitte 3 & 4).
