# GitHub Actions, Hosting-Analyse & Sicherheitskonzept (Phase 07 / 07A / Vorbereitung Phase 08)

Dieses Dokument beschreibt die vorbereitete GitHub-Actions-Automatisierung für den ROCKHARZ-Datenchecker, die tatsächlich geprüften Repository-Parameter und Kontingente, kostenfreie Bereitstellungsoptionen sowie das empfohlene Vertrauens- und Veröffentlichungsmodell für Phase 08.

---

## 1. Vorbereiteter Workflow (`.github/workflows/rockharz-data-check.yml`)

Der Workflow ist vollständig vorbereitet und lokal geprüft, greift aber noch **nicht** in Repository-Einstellungen, GitHub Pages oder den Standardbranch (`master`) ein:

- **Zeitplan:** `cron: "17 * * * *"` (stündlich zur Minute 17, um Spitzenlast zur vollen Stunde zu vermeiden).
- **Manueller Start:** `workflow_dispatch` mit optionalem Eingabeparameter `year` (z. B. `2027`).
  - **Wichtig (GitHub-Voraussetzung):** Sowohl zeitgesteuerte Läufe (`schedule`) **als auch** manuelle Starts (`workflow_dispatch`) setzen bei GitHub voraus, dass die Workflow-Datei zunächst auf dem **Standardbranch (`master`)** vorhanden ist. Erst nach einem Merge nach `master` erscheint der Workflow unter **Actions** und kann manuell (dann auch gegen wählbare Branches) oder stündlich (auf `master`) gestartet werden.
- **Ressourcen- & Kostenminimierung:**
  - Läuft auf leichtgewichtigem `ubuntu-latest` **ohne** Java/Android-SDK und **ohne** Gradle-Builds.
  - Verwendet ausschließlich **Python 3.12** mit reiner Standardbibliothek (keine `pip`-Downloads; Kompatibilität aller Skripte über Python-3.12-AST-Audit verifiziert).
  - `timeout-minutes: 5` (tatsächliche Laufzeit typischerweise unter 15 Sekunden).
  - `concurrency: { group: rockharz-data-checker, cancel-in-progress: false }` verhindert parallele Prüfläufe.
- **Sicherheit, Supply-Chain-Härtung & Prinzip der minimalen Rechte:**
  - `permissions: { contents: read }` (keinerlei Schreibrechte auf Repository oder Pages).
  - **Festes Commit-SHA-Pinning** für alle verwendeten offiziellen GitHub Actions:
    - `actions/checkout@11d5960a326750d5838078e36cf38b85af677262` (`v4`) mit `persist-credentials: false` und `fetch-depth: 1`
    - `actions/setup-python@a26af69be951a213d495a4c3e4e4022e16d87065` (`v5`)
    - `actions/upload-artifact@ea165f8d65b6e75b540449e92b4886f43607fa02` (`v4`)
  - Keine Zugangsdaten oder Secrets im Repository.
  - Führt zunächst die kompletten Python-Unit- und Regressionstests aus (`scripts/tests/test_*.py`), bevor der Dry-Run startet.
  - Modus in Phase 07/07A strikt `--dry-run`: erzeugt Änderungsbericht (`change_report.md`, `change_report.json`), Statusdatei (`checker_status.json`) sowie ggf. einen validierten, unveröffentlichten Datenpaket-Kandidaten (`candidate_package/` mit `publishedAt: null`) ausschließlich als zeitlich begrenztes Workflow-Artefakt (`rockharz-checker-report-<run_id>`, `retention-days: 7`) und zeigt den Bericht im `GITHUB_STEP_SUMMARY`. Bei einem Fehlerlauf werden eventuell vorhandene alte Kandidaten vorab entfernt. Keine automatische Veröffentlichung.

---

## 2. Geprüfte Repository-Parameter & GitHub-Kontingente

Abruf über die öffentliche GitHub-API (`https://api.github.com/repos/Schibby0815/RHZ2026-Band-Planer`, Stand 10.12.2026):

| Eigenschaft | Tatsächlicher Wert | Auswirkung |
| :--- | :--- | :--- |
| **Sichtbarkeit (`visibility`)** | `public` (`private: false`) | Standard-Linux-Runner (`ubuntu-latest`) sind in öffentlichen GitHub-Repositories bei GitHub Actions kostenfrei. |
| **Standardbranch (`default_branch`)** | `master` | **Wichtig:** GitHub erkennt sowohl `schedule`-Workflows (`cron`) als auch `workflow_dispatch`-Workflows erst, wenn die Workflow-Datei auf dem **Standardbranch** (`master`) liegt! Solange sie nur auf `feature/festival-years-dynamic-data` liegt, ist der Workflow noch nicht auf GitHub aktiv. |
| **GitHub Pages (`has_pages`)** | `false` | Noch nicht aktiviert (wird in Phase 07/07A bewusst nicht verändert). |

**Wichtige Kontingent- und Betriebsregeln von GitHub (Stand 2026):**
- **Öffentliche Repositories:** Standard-GitHub-hosted Runner (`ubuntu-latest`) sind kostenfrei nutzbar.
- **Private Repositories (falls Sichtbarkeit je geändert würde):** Kostenfreies Kontingent im GitHub Free Plan beträgt 2.000 Minuten/Monat. Ein stündlicher Lauf (~730 Läufe/Monat × ca. 1 Minute abgerechnete Laufzeit pro Job) würde bereits ~730 Minuten/Monat verbrauchen. Bei einem öffentlichen Repository entfällt dieses Minutenlimit für Standard-Runner.
- **60-Tage-Inaktivitätsgrenze:** GitHub deaktiviert `schedule`-Workflows automatisch nach 60 Tagen ohne Repository-Aktivität auf dem Standardbranch (manuelles Re-Aktivieren im Actions-Tab jederzeit möglich).
- **Cron-Genauigkeit:** GitHub Actions `schedule`-Trigger sind Best-Effort und können bei hoher Plattformlast um einige Minuten verzögert starten.

---

## 3. Vergleich kostenfreier Bereitstellungsoptionen für Phase 08

Alle drei Varianten verursachen bei einem öffentlichen Repository **keine Kosten**:

| Option | Vorteile | Nachteile / Grenzen | Bewertung für Phase 08 |
| :--- | :--- | :--- | :--- |
| **1. GitHub Pages (statisches HTTPS-Hosting aus `gh-pages`-Branch oder Actions-Artefakt)** | Sehr schnelles globales CDN, saubere feste HTTPS-URL (`https://schibby0815.github.io/RHZ2026-Band-Planer/data/...`), volle Kontrolle über Cache-Header/Struktur, kein Git-History-Wachstum auf `master`, 100 GB/Monat Soft-Limit, 1 GB Größenlimit. | Einmalige Aktivierung von GitHub Pages erforderlich; Soft-Bandwidth-Limit bei extremem Traffic. | **Empfohlen** als primärer Daten-Feed für Phase 08. |
| **2. GitHub Releases (immutable Release-Assets pro Datenversion, z. B. `data-v2`)** | Unveränderliche Versionierung, hohe Download-Limits, direkte Zuordnung von Prüfsummen und kryptografischer Signaturdatei pro Release. | Redirects auf `objects.githubusercontent.com` (Client-Allowlist muss Redirect-Domain erlauben); etwas aufwändigeres „latest“-Discovery. | Sehr gute Ergänzung / Alternative für unveränderliche signierte Pakete. |
| **3. Raw GitHub Content (`raw.githubusercontent.com`)** | Sofort ohne Pages-Setup verfügbar. | Strengeres Caching (~5 Minuten), Rate-Limits bei vielen Clients, bläht bei häufigen Datenupdates die Git-Historie auf. | Nur für Tests/Fallback geeignet, nicht als primärer Produktions-Feed. |

---

## 4. Sicherheits-, Vertrauens- & Veröffentlichungskonzept für Phase 08

> **Wichtige Klarstellung zu Prüfsummen und `manifest.json`:**
> 1. Ein SHA-256-Hash schützt ausschließlich gegen technische Übertragungs- oder Speicherfehler (**Integrität**). Er beweist **nicht**, dass das Paket tatsächlich vom rechtmäßigen Herausgeber stammt (**Authentizität**), denn ein Angreifer mit Schreibzugriff auf den Auslieferungsserver könnte JSON-Dateien und SHA-256-Hashes gemeinsam austauschen.
> 2. **Kritische Lücke bei bloßer Signierung von `manifest.json`:** Das bestehende `manifest.json` (`manifest.schema.json`) enthält aktuell **ausschließlich** `checksumSha256`-Einträge für die einzelnen Festivaljahresdateien (`years[].checksumSha256` → `json/festival_YYYY.json`). Es bindet **nicht** `bands.json`, `id_registry.json`, `themes.json` oder `changelog.json`! Würde man nur `manifest.json` signieren, wären Manipulationen an `bands.json` (z. B. Profiltexte/Bild-URLs), `id_registry.json`, `themes.json` oder `changelog.json` kryptografisch ungeschützt.

Für die sichere Online-Auslieferung in **Phase 08** ist daher ein **vollständig gebundener, signierter Paketindex** verbindlich vorzusehen:

1. **Kryptografische Signatur (Ed25519) über einen vollständigen Paketindex (`package_index.json` + `package_index.json.sig`):**
   - Ein privater Ed25519-Signierschlüssel wird erst in Phase 08 erzeugt und liegt ausschließlich geschützt in einem dedizierten GitHub Environment Secret (z. B. `Environment: data-publish` mit manueller Freigabe) – niemals im Repository. (In Phase 07/07A werden bewusst **keine** Schlüssel erzeugt.)
   - Der zugehörige **öffentliche Ed25519-Schlüssel** wird fest in die Android-App eingebettet (mit Vorbereitung für Schlüsselrotation über `keyId`).
   - Der signierte Paketindex (`package_index.json`, kanonisch serialisiert) muss **ausdrücklich alle Paketdateien** mit Dateipfad, Bytegröße und SHA-256-Prüfsumme sowie Metadaten (`packageSequence`, `publishedAt`, `keyId`) kryptografisch binden:
     - `manifest.json`
     - `bands.json`
     - `id_registry.json`
     - `themes.json`
     - `changelog.json`
     - sämtliche `json/festival_YYYY.json`-Jahresdateien (aktive und archivierte)
   - Die Android-App prüft vor jedem Import zwingend in dieser Reihenfolge:
     1. Ed25519-Signatur von `package_index.json` (`package_index.json.sig`) gegen den eingebetteten öffentlichen Schlüssel;
     2. Vollständige SHA-256- und Größenprüfung **aller** im Paketindex aufgeführten Dateien (inkl. Ablehnung fehlender oder unerwarteter Dateien);
     3. Strikte Schema- und Domänenvalidierung über `FestivalDataPackageValidator`;
     4. Versionsmonotonie (`newDataVersion > currentDataVersion` pro Jahr sowie streng steigende `packageSequence`) und strikter Archivschutz (`ARCHIVED`-Jahre unverändert).
2. **Zweistufiger Freigabeprozess (Dry-Run → Prüfung → Veröffentlichung):**
   - **Stufe 1 (in Phase 07/07A umgesetzt):** Stündlicher Read-Only-Checker erzeugt bei belegten Änderungen einen validierten, unveröffentlichten Kandidaten (`publishedAt: null`) + Änderungsbericht (ohne Schreibrechte).
   - **Stufe 2 (Phase 08):** Öffnen eines Review-Pull-Requests bzw. manuelles Freigabe-Gate (`workflow_dispatch` / GitHub Environment Reviewer). Erst bei tatsächlicher Veröffentlichung werden `publishedAt` gesetzt, `package_index.json` erzeugt und signiert sowie das Paket auf GitHub Pages bereitgestellt.
3. **Verhinderung von Downgrade- & Rollback-Angriffen:**
   - Die Android-App akzeptiert Online-Pakete nur bei strikt steigender `packageSequence` und `dataVersion` (pro Jahr) und behält das zuletzt gültige Paket als atomares Fallback bei jedem Fehler.

---

## 5. Genaue Schritt-für-Schritt-Anleitung für die spätere Einrichtung auf GitHub

*(Erst ausführen, wenn ein Release-Merge auf den Standardbranch `master` gewünscht ist – **in Phase 07/07A bewusst noch nicht ausgeführt**.)*

### Schritt 1: Lokaler Test vor dem Push
```bash
# 1. Alle Python-Unit- und Regressionstests ausführen (erwartet: 26/26 OK)
python -m unittest discover -s scripts/tests -p "test_*.py" -v

# 2. Lokalen Dry-Run gegen offizielle ROCKHARZ-Quellen testen
python scripts/check_rockharz_data.py --output-dir build/rockharz-checker-dryrun --dry-run

# 3. Reproduzierbares Änderungs-Beispiel testen
python scripts/check_rockharz_data.py \
  --fixture-dir scripts/tests/fixtures/sample_change_scenario \
  --output-dir build/rockharz-checker-sample \
  --now 2027-05-20T12:17:00Z \
  --dry-run
```

### Schritt 2: Voraussetzung für manuellen Start (`workflow_dispatch`) und Zeitplan (`schedule`)
1. **Wichtig:** Bei GitHub benötigen **sowohl** `workflow_dispatch` **als auch** `schedule` (`cron: "17 * * * *"`), dass `.github/workflows/rockharz-data-check.yml` (zusammen mit `scripts/`) auf dem **Standardbranch (`master`)** vorhanden ist.
2. Erst nach dem späteren Merge in `master` im Repository `Schibby0815/RHZ2026-Band-Planer` den Reiter **Actions** öffnen.
3. Links den Workflow **„ROCKHARZ Data Checker (Dry-Run)“** auswählen und prüfen, ob er aktiviert ist (*Enable workflow*, falls pausiert).
4. Für einen manuellen Testlauf auf **Run workflow** klicken, optional den Branch und das Zieljahr (z. B. `2027`, oder leer für automatische Erkennung) wählen und starten.
5. Ergebnis im **Job Summary** prüfen und bei Bedarf das Artefakt `rockharz-checker-report-<run_id>` (Aufbewahrung 7 Tage) herunterladen.
6. Es sind für Phase 07/07A **keine** Secrets, keine erweiterten Token-Rechte und keine kostenpflichtigen Dienste erforderlich.

### Schritt 3: Spätere Einrichtung von GitHub Pages & Signierung (erst in Phase 08)
1. Ed25519-Schlüsselpaar lokal erzeugen; öffentlichen Schlüssel in der App hinterlegen; privaten Schlüssel als geschütztes GitHub Environment Secret (`data-publish`) speichern.
2. In **Settings → Pages** als Quelle **GitHub Actions** aktivieren (kostenfrei im öffentlichen Repository).
3. Separaten, freigabegeschützten Veröffentlichungs-Workflow ergänzen, der `publishedAt` setzt, `package_index.json` über alle Paketdateien erstellt und Ed25519-signiert sowie persistente Lauf-Metadaten fortschreibt.

---

## 6. Verbleibende technische Einschränkungen (transparent dokumentiert)

- **Zustandslose GitHub-Actions-Läufe in Phase 07/07A:** Da der vorbereitete Dry-Run-Workflow bewusst nur `permissions: contents: read` besitzt und keinerlei persistente Zustandsdatei zurückschreibt, startet jeder einzelne GitHub-Actions-Lauf zustandslos gegen die im Repository eingecheckte Baseline. Die Trennung von `lastCheck`, `lastSuccessfulCheck`, `lastDataChange` (inkl. stabiler Beibehaltung des ursprünglichen `detectedAt` bei wiederholt erkannten unveröffentlichten Änderungen) und `lastPublication` greift daher lokal mit `--state-file` vollständig, auf GitHub Actions jedoch erst nach Einführung einer persistenten Zustandsfortschreibung in **Phase 08**.
- **Workflow erst nach Merge in `master` aktiv:** Solange `.github/workflows/rockharz-data-check.yml` nur auf `feature/festival-years-dynamic-data` liegt, stehen weder `schedule` noch `workflow_dispatch` auf GitHub zur Verfügung.
- **Kein automatischer Commit / keine automatische Veröffentlichung:** Phase 07/07A arbeitet strikt im Dry-Run- und Kandidaten-Modus (`publishedAt: null`).
- **Keine Online-Update-Funktion in der Android-App:** Die App liest weiterhin ausschließlich das gebündelte Offline-Datenpaket (`app/src/main/assets/`); Online-Abruf, Signaturprüfung und Änderungs-UI folgen in Phase 08.
- **Abhängigkeit von der HTML-Struktur in `content.rendered`:** Obwohl die offizielle WP REST API v2 genutzt wird, stecken Bandliste, Tagesaufteilung, Autogrammstunden und Absagen als HTML/Prosa im Feld `content.rendered`. Bei grundlegenden Redesigns der Webseite greifen die Sicherheitsprüfungen (Abbruch ohne Überschreiben der Baseline, Entfernen alter Kandidaten), und die Parser müssen nachgezogen werden.
- **GitHub-60-Tage-Inaktivität:** Ohne Commits auf `master` innerhalb von 60 Tagen pausiert GitHub geplante Cron-Workflows automatisch.
