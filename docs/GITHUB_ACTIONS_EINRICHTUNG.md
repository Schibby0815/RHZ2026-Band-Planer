# GitHub Actions, Hosting-Analyse & Sicherheitskonzept (Stand Phase 09 / 1.4.0-alpha.10)

Dieses Dokument beschreibt die vorbereitete GitHub-Actions-Automatisierung für den ROCKHARZ-Datenchecker und die vorbereitete Veröffentlichungs-/Signierpipeline, die tatsächlich geprüften Repository-Parameter und Kontingente, kostenfreie Bereitstellungsoptionen sowie das in Phase 08 implementierte Ed25519-Vertrauensmodell.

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
# 1. Alle Python-Unit- und Regressionstests ausführen (erwartet: 32/32 OK)
python -m unittest discover -s scripts/tests -p "test_*.py" -v

# 2. Lokalen Dry-Run gegen offizielle ROCKHARZ-Quellen testen
python scripts/check_rockharz_data.py --output-dir build/rockharz-checker-dryrun --dry-run

# 3. Reproduzierbares Änderungs-Beispiel testen (inkl. veröffentlichter Baseline)
python scripts/check_rockharz_data.py \
  --fixture-dir scripts/tests/fixtures/sample_change_scenario \
  --output-dir build/rockharz-checker-sample \
  --now 2027-05-20T12:17:00Z \
  --dry-run
```

### Schritt 2: Voraussetzung für manuellen Start (`workflow_dispatch`) und Zeitplan (`schedule`)
1. **Wichtig:** Bei GitHub benötigen **sowohl** `workflow_dispatch` **als auch** `schedule` (`cron: "17 * * * *"`), dass `.github/workflows/rockharz-data-check.yml` und `.github/workflows/rockharz-data-publish.yml` (zusammen mit `scripts/`) auf dem **Standardbranch (`master`)** vorhanden sind.
2. Erst nach dem späteren Merge in `master` im Repository `Schibby0815/RHZ2026-Band-Planer` den Reiter **Actions** öffnen.
3. Links den Workflow **„ROCKHARZ Data Checker (Dry-Run)“** auswählen und prüfen, ob er aktiviert ist (*Enable workflow*, falls pausiert).
4. Für einen manuellen Testlauf auf **Run workflow** klicken, optional den Branch und das Zieljahr (z. B. `2027`, oder leer für automatische Erkennung) wählen und starten.
5. Ergebnis im **Job Summary** prüfen und bei Bedarf das Artefakt `rockharz-checker-report-<run_id>` (Aufbewahrung 7 Tage) herunterladen.

### Schritt 3: Vorbereitete Veröffentlichungs- & Signierpipeline (`.github/workflows/rockharz-data-publish.yml` & `scripts/publish_rockharz_package.py`)
*(Technisch vorbereitet in Phase 08; **bewusst noch nicht aktiviert**, keine Produktionsschlüssel erzeugt, kein GitHub Pages eingeschaltet, keine Veröffentlichung erfolgt.)*

1. **Veröffentlichungsskript (`scripts/publish_rockharz_package.py`):**
   - Lädt ausschließlich einen vollständig validierten Kandidaten, prüft ihn gegen die zuletzt veröffentlichte Baseline (`published/` + `publish_state.json`), setzt erst bei Freigabe `publishedAt`, erstellt den kanonischen `package_index.json` über **alle** Paketdateien und signiert ihn per Standard-Ed25519 (`package_index.json.sig`).
   - Trennt strikt zwischen unveröffentlichten Kandidaten/Prüfberichten (`candidate_package/`, `change_report.*`) und veröffentlichten, signierten Datenpaketen (`published/`).
   - Unterstützt Schlüsselrotation über `keyId` (`ACTIVE` → `VERIFY_ONLY` → `REVOKED`).
2. **Vorbereiteter GitHub-Actions-Workflow (`.github/workflows/rockharz-data-publish.yml`):**
   - Ausschließlich manuell auslösbar (`workflow_dispatch`), abgesichert über `environment: data-publish` (manuelle Freigabe/Reviewer erforderlich) und SHA-gepinnte Actions (`persist-credentials: false`).
   - Liest den privaten Ed25519-Signierschlüssel ausschließlich zur Laufzeit aus dem geschützten Environment-Secret `RHZ_DATA_SIGNING_PRIVATE_KEY_PEM` (falls nicht gesetzt: sicherer Abbruch im Dry-Run-Vorbereitungsmodus).
   - Übergibt das signierte Paket erst nach späterer Aktivierung von **Settings → Pages (Source: GitHub Actions)** und Freischaltung nach Phase 09 (Alarm-Nachführung) produktiv an die App.

---

## 6. Verbleibende Voraussetzungen vor produktiver Feed-Freigabe & offene Beta-Freigabeprüfungen

- **Produktive Online-Aktivierung bleibt bis zur separaten Beta-/Produktivfreigabe gesperrt:** Mit Phase 09 sind sowohl der Verifikations-/Staging-/Security-Floor-Stack als auch die sichere dynamische Alarm-Nachführung vollständig implementiert und automatisiert geprüft. `OnlineUpdateEnvironment.isOnlineActivationAllowed` bleibt in `debug` und `release` dennoch bewusst auf `false` (`trustedKeys = emptyList()`), bis folgende verbleibende Voraussetzungen abgeschlossen sind:
  1. Manuelle Abnahme der Phase 09 durch den Nutzer in `RHZ Archiv-Test`.
  2. **Offene Beta-Freigabeprüfung – Python 3.12 (reale Laufzeit):** Lokal ist ausschließlich Python `3.15.2` installiert (32/32 Tests + Python-3.12-AST-Audit bestanden). Die reale Ausführung unter Python `3.12` (z. B. über GitHub Actions) bleibt für die Beta-Freigabe offen.
  3. **Offene Beta-Freigabeprüfung – Android API 26:** Lokal ist ausschließlich das AVD `Pixel_10` (API 37) installiert (21/21 Android-Instrumentierungstests inkl. BouncyCastle Ed25519, Paketaktivierung und realem `AlarmManager` bestanden). Ein dedizierter Lauf auf einem Android-API-26-Emulator/-Gerät bleibt für die Beta-Freigabe offen.
  4. **Produktive Ed25519-Schlüssel & Environment `data-publish`:** Erzeugung des privaten Produktionsschlüssels außerhalb des Repositories, Hinterlegung als geschütztes GitHub-Environment-Secret (`RHZ_DATA_SIGNING_PRIVATE_KEY_PEM`) und Einbindung des zugehörigen öffentlichen Schlüssels in `OnlineUpdateEnvironment.trustedKeys`.
  5. **Merge auf `master` & Aktivierung von GitHub Pages:** Bereitstellung von `.github/workflows/rockharz-data-check.yml` und `.github/workflows/rockharz-data-publish.yml` auf `master`, Aktivierung von GitHub Pages (`has_pages: true`) und erfolgreicher End-to-End-Abruf eines signierten Testpakets über den Ziel-Endpunkt.
  6. **Physische Gerätetests & Sicherheits-/Lizenz-Audit (Phase 10):** Verifikation auf echten physischen Geräten inkl. Boot/Doze/Alarmen sowie Audit der Drittbibliotheken.
- **Noch keine GitHub-Pages-Aktivierung & keine Produktionsschlüssel:** GitHub Pages bleibt deaktiviert (`has_pages: false`), es existieren keine privaten Produktionsschlüssel im Repository oder in der App, und `master` sowie historische Tags bleiben unberührt.
- **Workflows erst nach Merge in `master` aktiv:** Solange `.github/workflows/rockharz-data-check.yml` und `.github/workflows/rockharz-data-publish.yml` nur auf `feature/festival-years-dynamic-data` liegen, stehen `schedule` und `workflow_dispatch` auf GitHub noch nicht zur Verfügung.
- **Abhängigkeit von der HTML-Struktur in `content.rendered`:** Obwohl die offizielle WP REST API v2 genutzt wird, stecken Bandliste, Tagesaufteilung, Autogrammstunden und Absagen als HTML/Prosa im Feld `content.rendered`. Bei grundlegenden Redesigns der Webseite greifen die Sicherheitsprüfungen (Abbruch ohne Überschreiben der Baseline, Entfernen alter Kandidaten), und die Parser müssen nachgezogen werden.
- **GitHub-60-Tage-Inaktivität:** Ohne Commits auf `master` innerhalb von 60 Tagen pausiert GitHub geplante Cron-Workflows automatisch.
