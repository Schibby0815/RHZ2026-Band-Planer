# GitHub Actions, Festivalüberwachung und Datenbereitstellung

## Lesende Kontrolle des vorhandenen Monitors

Der lokale Prüfer unterstützt den ausdrücklich ausgewählten Berichtslauf. Er liest Repository, Git-Objekte, Actions-Daten und Zustand mit GET. Nach dem Download sind die zulässigen Antworten und Berichtsbytes lokal erneut prüfbar. Die für einen künftigen synthetischen Runner-Test benötigten Rechte und offenen Betreiberentscheidungen sind im [Bericht für Teil 4](PHASE_09G_GITHUB_HERKUNFT.md) beschrieben.

## Entwurf für 09G Teil 3

Der lokale Prototyp trennt dauerhafte private Sicherungen, die unabhängige Kanalreferenz und die öffentliche Dateiauswahl. Der bestehende Monitor bewahrt seine Actions-Artefakte sieben Tage auf. Für die spätere GitHub-Anbindung sind das Berechtigungskonzept, ein separater privater Langzeitspeicher und ein lesender Herkunftstest auszuarbeiten. [Wiederherstellung und Pages-Vorbereitung](PHASE_09G_WIEDERHERSTELLUNG.md).

Dieses Dokument beschreibt die vorbereitete GitHub-Actions-Automatisierung für den ROCKHARZ-Datenchecker, die automatische Bandrecherche (Phase 09C) und die vorbereitete Veröffentlichungs-/Signierpipeline, die tatsächlich geprüften Repository-Parameter und Kontingente, kostenfreie Bereitstellungsoptionen sowie das in Phase 08 implementierte Ed25519-Vertrauensmodell.

---

## Betriebsstand am 14. Dezember 2026

Die gezielte Übernahme auf master ist mit [ddbca29](https://github.com/Schibby0815/RHZ2026-Band-Planer/commit/ddbca294759faf64491fa4784b68ddbe5de037c5) abgeschlossen. Der manuelle Funktionstest lief am 14.12.2026 von 19:02:27 bis 19:03:23 Uhr MEZ. Das gesperrte Issue #1 wurde um 19:03:19 Uhr durch den Workflow fortgeschrieben. Es enthält drei historische und drei zugehörige freigegebene Beobachtungen, bei null Kommentaren. [Manueller Funktionstest 49355191308](https://github.com/Schibby0815/RHZ2026-Band-Planer/actions/runs/49355191308).

Der erste automatische Monitorlauf auf `master` wurde am 14.12.2026 unabhängig abgenommen. Er lief von 05:25:30 bis 05:27:23 Uhr MEZ. 58 Tests bestanden, sechs Quellen antworteten, alle 50 Künstler wurden erkannt. Es gab keine Programmänderung, neue Beobachtung oder Paketerzeugung. Berichtsarchiv und Checkpoint in Issue #1 wurden unabhängig verifiziert. [Zeitplanlauf 49212196934](https://github.com/Schibby0815/RHZ2026-Band-Planer/actions/runs/49212196934).

Bei der unabhängigen Kontrolle um 17:04 Uhr MEZ war für 27 fällige Termine ein automatischer Lauf sichtbar. Auch die erneute Abfrage nach 18:51 Uhr MEZ ergab nur diesen Lauf. Ein Abstand zwischen automatischen Ausführungen lässt sich erst mit einem zweiten Start bestimmen. Weitere Startzeiten, neue Autogrammstunden und die tatsächlichen Spielzeiten nach Veröffentlichung der Running Order sind im Betrieb zu prüfen.

Für den Stand mit drei freigegebenen Artikeln gilt das Inventar von 96 Dateien. Verifizierte manuelle Läufe der früheren Fassung waren `49108917823` und `49109123684`. Der reguläre `workflow_dispatch` nach Übernahme dient dem Nachweis der Zustandsmigration. Änderungen der Variablen oder am Zeitplan sind dafür nicht erforderlich.

Keine Neuinitialisierung von Issue #1. Vor dem Codewechsel gültigen Checkpoint sichern. Neue Implementierung erhält alte IDs/Entscheidungen, führt Artikelklassifikation und lokale Save-Vergleichshistorie ein. Bereits vor dem Wechsel erzeugte lokale Restore-Ordner erneut frisch wiederherstellen. Save lehnt fehlende frühere Beobachtungen/Historien ab. Der öffentliche Zustand enthält keine freien Artikeltexte.

Fakten-/Programmquellen werden vor jedem Kandidaten frisch abgerufen; reine redaktionelle Artikel rotieren. Höchstens 200 Artikel und zehn zusätzliche Include-Aufrufe mit je höchstens 20 IDs. Die bestehenden Netzwerk-, Job-, Speicher- und Rechtegrenzen bleiben erhalten. Rückwechsel auf alten Code nur mit ausdrücklich geprüfter Formatmigration.

## Festivalüberwachung auf dem Standardbranch – ursprüngliches Einrichtungsverfahren

Die folgenden Schritte dokumentieren die bereits erfolgte Ersteinrichtung. Sie sind kein Auftrag zur Wiederholung oder zum Zurücksetzen des bestehenden Zustandsspeichers.


1. Den lokalen Prüfstand unabhängig kontrollieren. `python scripts/prepare_monitor_distribution.py` erzeugt unter `build/phase09f/master-preview` den Übernahmebaum und vergleicht jede Kopie per SHA-256. Die [Dateiliste](phase09f-master-files.txt) nennt jeden Quellpfad. Der Workflow behält seinen Pfad, alle übrigen Dateien erhalten auf master das Präfix `automation/rockharz-09f/`. Dieser Unterordner enthält auch die eigene geprüfte Baseline. Laufzeitwerkzeuge sind Python 3.12, OpenSSL, Bash, jq und die GitHub CLI auf ubuntu-latest.
2. Nach Freigabe genau diesen Baum gezielt prüfen und auf master übernehmen. Das bestehende monatliche Keepalive bleibt separat. Den SHA des Keepalive vor und nach der Übernahme festhalten. Die Distributionsdateien ausschließlich aus dem geprüften Arbeitsstand übernehmen.
3. Ein normales Issue mit Titel `ROCKHARZ 09F – Maschinenzustand` und dem exakten Text `RHZ09F-INITIALIZE-v1` einmalig anlegen und die Unterhaltung sperren. Die Issue-Nummer in der Actions-Variable `ROCKHARZ_STATE_ISSUE` hinterlegen. Die Initialisierung ist nur für ein neues, leeres Register vorgesehen. Bei einem Defekt das letzte gültige Register wiederherstellen.
4. `ROCKHARZ_MONITOR_ENABLED` zunächst auf `manual` setzen. Den Workflow auf master per Dispatch ohne Jahresparameter starten. Lauf-ID, Jahr, Quellen, Paketstatus, Zustandsindex, Bericht und Artefakt prüfen. Einen zweiten manuellen Lauf mit demselben Zustands-Issue starten. Beide Lauf-IDs, die Wiedererkennung und die Anzahl neuer Kommentare festhalten. Fehler beim Speichern machen den Lauf rot.
5. Erst nach unabhängiger Kontrolle der manuellen Läufe und separater Freigabe die Variable auf `true` setzen. Den ersten Lauf mit Ereignis `schedule` abwarten, Bericht und Zustandsabgleich prüfen und die Lauf-URL dokumentieren. Geplant ist Minute 17 UTC jeder Stunde. GitHub kann zeitgesteuerte Läufe verzögern. Zur Unterbrechung die Variable deaktivieren. Den Registerinhalt behalten. [GitHub-Zeitpläne](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#schedule)

### Lauf und dauerhafte Daten

Der Workflow serialisiert manuelle und zeitgesteuerte Prüfungen. Die drei Actions sind auf Commit-SHAs festgelegt. Checkout speichert keine Git-Zugangsdaten. Das Token wird nur für die zwei Zustandsschritte als `GH_TOKEN` übergeben. Der Job verwendet `contents: read` und `issues: write`. Das Issue muss für die Actions-Identität beschreibbar sein. Vor der Freigabe müssen Issues und Actions im Repository verfügbar sein. Der zuständige Maintainer benötigt die Rechte zum gezielten Übernehmen auf master, Sperren des Issues, Setzen der beiden Repository-Variablen und Auslösen des Workflows. Organisationsrichtlinien müssen dem Job die genannten Rechte erlauben. Ein 403 oder 404 bei der Zustands-API stoppt den Lauf. Die Issue-Nummer und effektiven Rechte werden bei der Aktivierung geprüft. [Berechtigungen zum Bearbeiten des Issues](https://docs.github.com/en/rest/issues/issues#update-an-issue) · [Berechtigungen für Kommentare](https://docs.github.com/en/rest/issues/comments#create-an-issue-comment)

Das gesperrte Issue ist öffentlich lesbar. Vor jedem Schreibvorgang wird eine eigene Darstellung aus typgeprüften Feldern erzeugt. Sie umfasst maschinelle Beobachtungs-IDs, Erstsichtung, Jahresbezug, Entscheidung, Prüfsummen, Zähler und Laufzeiten. Für die Recherche bleiben Band-ID, Bearbeitungsstatus, Versuche, öffentliche Katalog-IDs, Länderkennung, Gründungsjahr sowie Quellenfingerprint, Commons-Seiten-ID und standardisierte Lizenzkennung verfügbar, soweit belegt. Aus der Seiten-ID lässt sich die Quelle über Wikimedia Commons Special:Redirect/page wiederfinden. Freitexte, Bearbeiternamen, Fehlermeldungen, rohe URLs, Zugangsdaten, persönliche Prüflisten und Bildbytes sind keine Felder des öffentlichen Speicherformats. Der ausführliche Vorschlag steht im lokalen Recherchebestand bzw. im zeitlich begrenzten Laufartefakt. Private Notizen und Zugangsdaten gehören außerhalb dieses Speichers. [GitHub Issues API](https://docs.github.com/en/rest/issues/issues#update-an-issue)

Der Issue-Text enthält den aktuellen Index. Kleine Zustände liegen direkt darin. Größere JSON-Inhalte liegen in SHA-256-geprüften, wiederverwendbaren Blöcken in Kommentaren des Actions-Bots. Erst nach vollständigem Schreiben wechselt der Index. Der vor dem Lauf gelesene Index muss noch aktuell sein. Der v2-Index und jeder Block werden per SHA-256 geprüft. Ein frischer Runner übernimmt den vollständig geprüften Zustand in einem Schritt. Bei einem abgebrochenen Indexwechsel bleibt der letzte gültige Index lesbar. Die letzten zwei Kommentarseiten werden bei Bedarf auf wiederverwendbare Blöcke geprüft. Die Grenze von 1.500 Kommentaren pro Issue umfasst auch verwaiste Blöcke. Der Lauf stoppt vor einer weiteren Anlage. Dann Zeitplan pausieren, den letzten gültigen Stand kontrolliert exportieren und in einen neuen, gesperrten Speicher migrieren. Niemals den laufenden Index mit dem Initialisierungstext überschreiben. Bei beschädigtem Register stoppt der Checker. Der Workflow erstellt keine Repository-Commits. Die redaktionellen Entscheidungen in `scripts/rockharz_checker/editorial.json` werden unabhängig vom Maschinenzustand versioniert. Die freigegebene Baseline und ihr Prüfsummenbestand bleiben ebenfalls versioniert. Berichte und neue Kandidaten werden sieben Tage aufbewahrt. Identische Kandidaten werden im Zeitplan anhand der Prüfsummen erkannt. Ein manueller Lauf stellt einen weiter gültigen Kandidaten bei Bedarf erneut als Artefakt bereit.

Der korrigierte öffentliche Checkpoint ergänzt ausschließlich numerische Artikel-IDs, Festivaljahr, SHA-256-Version/Quellenfingerprint, den begrenzten Wiederprüfungscursor, verknüpfte Hinweis-IDs und Entscheidungshistorie (Status und UTC-Zeitpunkt). Keine Titel, Artikeltexte oder privaten Notizen werden dafür gespeichert. Höchstens 200 Artikel und 32 Entscheidungswechsel je Beobachtung; bei Erreichen der Grenzen kontrollierter Abbruch statt stiller Löschung. Bis zu 20 ältere Artikel werden in einer zusätzlichen WordPress-Include-Abfrage je Lauf erneut geprüft. Bei 200 außerhalb des Feeds liegenden aktiven Artikeln benötigt eine vollständige Runde zehn erfolgreiche Läufe. Bereits offene Artikelhinweise außerhalb des jeweiligen Stapels bleiben mit ID, Erstsichtung und Entscheidung erhalten und werden im Bericht als weitergeführt ausgewiesen. Fehlerhafte oder unvollständige Antworten erhalten den letzten erfolgreichen Stand.

Die Entscheidungsdatei muss exakt `schemaVersion: 1` und `decisions` enthalten. Entwurfsmarkierungen wie `proposalOnly` sind unzulässig. Frühere APPROVED/REJECTED-Schlüssel müssen weiter enthalten bleiben; Verlust wird als Fehler gemeldet. Eine reine Hinweisablehnung schließt den Hinweis, eine konkrete Änderungsablehnung sperrt weiterhin den gesamten Kandidaten. Unabhängige Recherche wird fortgesetzt. Die drei bisherigen Bandwellen-Empfehlungen bleiben unverbindlich.

Bei manueller Prüfung die ID aus `changes`, `metadataChanges` oder `openReviewIds` übernehmen. Im Entscheidungsregister darf je ID ausschließlich `APPROVED` oder `REJECTED` stehen. Eine Ablehnung einer enthaltenen Programmänderung sperrt den gesamten betroffenen Kandidaten. Eine redaktionelle Zustimmung veröffentlicht kein Paket. Für 09G bleibt eine separate, ausdrücklich bestätigte Übergabe erforderlich.

## Historische Planungs- und Prüfnachweise aus Phase 07 bis 09C

Die folgenden Abschnitte halten die damaligen Entscheidungen und Testzahlen fest. Sie beschreiben nicht den heutigen Aktivierungsstand. Maßgeblich sind der aktuelle Stand und das gezielte Übernahmeverfahren oben: keine erneute Initialisierung, kein vollständiger Android-Merge und keine Veröffentlichung. Die produktive Datenbereitstellung gehört zur separat freizugebenden Phase 09G. Historische Kontingentangaben sind vor einer Änderung des Betriebsmodells erneut zu prüfen.

## 2. Damals geprüfte Repository-Parameter & GitHub-Kontingente

Abruf über die öffentliche GitHub-API (`https://api.github.com/repos/Schibby0815/RHZ2026-Band-Planer`, Stand 10.12.2026):

| Eigenschaft | Tatsächlicher Wert | Auswirkung |
| :--- | :--- | :--- |
| **Sichtbarkeit (`visibility`)** | `public` (`private: false`) | Standard-Linux-Runner (`ubuntu-latest`) sind in öffentlichen GitHub-Repositories bei GitHub Actions kostenfrei. |
| **Standardbranch (`default_branch`)** | `master` | **Wichtig:** GitHub erkennt sowohl `schedule`-Workflows (`cron`) als auch `workflow_dispatch`-Workflows erst, wenn die Workflow-Datei auf dem **Standardbranch** (`master`) liegt! Solange sie nur auf `feature/festival-years-dynamic-data` liegt, ist der Workflow noch nicht auf GitHub aktiv. |
| **GitHub Pages (`has_pages`)** | `false` | Noch nicht aktiviert (wird in Phase 07/07A bewusst nicht verändert). |

**Wichtige Kontingent- und Betriebsregeln von GitHub (Stand 2026):**
- **Öffentliche Repositories:** Standard-GitHub-hosted Runner (`ubuntu-latest`) sind kostenfrei nutzbar.
- **Private Repositories (falls Sichtbarkeit je geändert würde):** Kostenfreies Kontingent im GitHub Free Plan beträgt 2.000 Minuten/Monat. Ein stündlicher Lauf (~730 Läufe/Monat × ca. 1 Minute abgerechnete Laufzeit pro Job) würde bereits ~730 Minuten/Monat verbrauchen. Bei einem öffentlichen Repository entfällt dieses Minutenlimit für Standard-Runner.
- **60-Tage-Inaktivitätsgrenze & bereits aktiver Keepalive auf `master`:** GitHub deaktiviert `schedule`-Workflows automatisch nach 60 Tagen ohne Repository-Aktivität auf dem Standardbranch. Unabhängig von Phase 09C wurde auf `master` bereits ein aktiver Keepalive-Workflow eingerichtet und erfolgreich auf GitHub getestet:
  - Datei auf `master`: `.github/workflows/keepalive.yml`
  - Relevante Commits auf `master`: `76ae3bf` (*Einrichtung des Keepalive-Workflows*) und `db9f600` (*Erfolgreicher manueller Keepalive-Test*).
  - Beide Commits und der Workflow bleiben im Rahmen von Phase 09C vollständig unverändert (keine automatische Synchronisierung mit `master`, kein Merge).
  - **Wichtig für die übrigen Workflows:** Die auf `feature/festival-years-dynamic-data` vorbereiteten Workflows (`.github/workflows/rockharz-data-check.yml`, `.github/workflows/rockharz-data-publish.yml`, `.github/workflows/rockharz-band-research.yml`) werden erst nach Übernahme auf den Standardbranch `master` automatisch zeitgesteuert bzw. produktiv über GitHub Actions ausgeführt.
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

## 5. Historische Schritt-für-Schritt-Anleitung der ursprünglichen Einrichtung

*(Erst ausführen, wenn ein Release-Merge auf den Standardbranch `master` gewünscht ist – **in Phase 07/07A bewusst noch nicht ausgeführt**.)*

### Schritt 1: Lokaler Test vor dem Push
```bash
# 1. Alle Python-Unit- und Regressionstests ausführen (erwartet: 44/44 OK)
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

### Freischaltung von 09F

Für die kontrollierte Freischaltung gilt der Ablauf oben. Der erste manuelle Test findet auf dem Standardbranch im Modus `manual` statt. Der Zeitplan wird in einem eigenen Schritt freigegeben.

### Schritt 3: Vorbereitete Bandrecherche & Veröffentlichungs-/Signierpipeline
*(Technisch vorbereitet in Phase 08 & Phase 09C; **bewusst noch nicht aktiviert**, keine Produktionsschlüssel erzeugt, kein GitHub Pages eingeschaltet, keine Veröffentlichung erfolgt.)*

1. **Manueller Bandrecherche-Workflow (`.github/workflows/rockharz-band-research.yml`, Phase 09C):**
   - Ausschließlich manuell auslösbar (`workflow_dispatch`, kein zusätzlicher Cron-Zeitplan), `permissions: { contents: read }`, SHA-gepinnte Actions (`persist-credentials: false`), reine Python-3.12-Standardbibliothek.
   - Führt `scripts/tests/test_band_research.py` aus, recherchiert neue bzw. angegebene Bands über `scripts/research_new_bands.py`, gibt `band_research_report.md` im Job Summary aus und stellt `band_research_proposals.json` sowie `band_research_report.md` als zeitlich begrenztes Artefakt bereit (keine automatische Freigabe oder Veröffentlichung).
2. **Veröffentlichungsskript (`scripts/publish_rockharz_package.py`):**
   - Das lokale Verfahren verwendet `init`, `prepare`, `publish` und bei unterbrochenem Export `export`. Je Kanal sind die Prüfschlüssel und der Ausgangsbestand festgelegt. Die Paketsignatur und der UTC-Veröffentlichungszeitpunkt stehen im Paketindex. [Freigabe und Wiederanlauf](PHASE_09G_LOKALE_UPDATEKETTE.md).
3. **Vorbereiteter GitHub-Actions-Workflow (`.github/workflows/rockharz-data-publish.yml`):**
   - Ausschließlich manuell auslösbar (`workflow_dispatch`), abgesichert über `environment: data-publish` (manuelle Freigabe/Reviewer erforderlich) und SHA-gepinnte Actions (`persist-credentials: false`).
   - Liest den privaten Ed25519-Signierschlüssel ausschließlich zur Laufzeit aus dem geschützten Environment-Secret `RHZ_DATA_SIGNING_PRIVATE_KEY_PEM` (falls nicht gesetzt: sicherer Abbruch im Dry-Run-Vorbereitungsmodus).
   - Der aktuelle Workflow gibt einen historischen Beispielbefehl als Text aus. Er ruft den lokalen Publisher nicht auf. Vor einer späteren Anbindung müssen Herkunftsprüfung, persistenter Kanalstand, Schlüsselverwaltung und die getrennte Deployment-Freigabe eingerichtet und abgenommen werden.

---

## 6. Verbleibende Voraussetzungen vor produktiver Feed-Freigabe & offene Beta-Freigabeprüfungen

- **Produktive Online-Aktivierung bleibt bis zur separaten Beta-/Produktivfreigabe gesperrt:** Mit Abschluss der Phasen 08, 09, 09B und 09C sind Verifikations-/Staging-/Security-Floor-Stack, dynamische Alarm-Nachführung, kuratierte Bandprofile sowie automatische Bandrecherche & dynamische Spotify-Verlinkung vollständig implementiert und manuell abgenommen. `OnlineUpdateEnvironment.isOnlineActivationAllowed` bleibt in `debug` und `release` dennoch bewusst auf `false` (`trustedKeys = emptyList()`), bis folgende verbleibende Voraussetzungen abgeschlossen sind:
  1. **Offene Beta-Freigabeprüfung – Python 3.12 (reale Laufzeit):** Lokal ist ausschließlich Python `3.15.2` installiert (**44/44 Tests** + Python-3.12-AST-Audit bestanden). Die reale Ausführung unter Python `3.12` (z. B. über GitHub Actions) bleibt für die Beta-Freigabe offen.
  2. **Offene Beta-Freigabeprüfung – Android API 26:** Lokal ist ausschließlich das AVD `Pixel_10` (API 37) installiert (**25/25 Android-Instrumentierungstests** inkl. BouncyCastle Ed25519, Paketaktivierung, realem `AlarmManager` und dynamischer Spotify-Auflösung bestanden). Ein dedizierter Lauf auf einem separaten Android-API-26-Testemulator/-Gerät bleibt für die Beta-Freigabe offen.
  3. **Produktive Ed25519-Schlüssel & Environment `data-publish`:** Erzeugung des privaten Produktionsschlüssels außerhalb des Repositories, Hinterlegung als geschütztes GitHub-Environment-Secret (`RHZ_DATA_SIGNING_PRIVATE_KEY_PEM`) und Einbindung des zugehörigen öffentlichen Schlüssels in `OnlineUpdateEnvironment.trustedKeys`.
  4. **Merge auf `master` & Aktivierung von GitHub Pages:** Übernahme von `.github/workflows/rockharz-data-check.yml`, `.github/workflows/rockharz-data-publish.yml` und `.github/workflows/rockharz-band-research.yml` auf `master` (unter unverändertem Erhalt von `.github/workflows/keepalive.yml`), Aktivierung von GitHub Pages (`has_pages: true`) und erfolgreicher End-to-End-Abruf eines signierten Testpakets über den Ziel-Endpunkt.
  5. **Physische Gerätetests & Sicherheits-/Lizenz-Audit (Phase 10):** Verifikation auf echten physischen Geräten inkl. Boot/Doze/Alarmen und installierter nativer Spotify-App sowie Audit der Drittbibliotheken.
- **Noch keine GitHub-Pages-Aktivierung & keine Produktionsschlüssel:** GitHub Pages bleibt deaktiviert (`has_pages: false`), es existieren keine privaten Produktionsschlüssel im Repository oder in der App, und `master` (inkl. `.github/workflows/keepalive.yml`, Commits `76ae3bf` & `db9f600`) sowie historische Tags bleiben unberührt.
- **Übrige Workflows erst nach Merge in `master` aktiv:** Während `.github/workflows/keepalive.yml` auf `master` bereits aktiv ist, stehen die übrigen geplanten Workflows (`rockharz-data-check.yml`, `rockharz-data-publish.yml`, `rockharz-band-research.yml`) erst nach Übernahme auf den Standardbranch `master` zeitgesteuert bzw. auf GitHub Actions zur Verfügung.
- **Abhängigkeit von der HTML-Struktur in `content.rendered`:** Obwohl die offizielle WP REST API v2 genutzt wird, stecken Bandliste, Tagesaufteilung, Autogrammstunden und Absagen als HTML/Prosa im Feld `content.rendered`. Bei grundlegenden Redesigns der Webseite greifen die Sicherheitsprüfungen (Abbruch ohne Überschreiben der Baseline, Entfernen alter Kandidaten), und die Parser müssen nachgezogen werden.
- **GitHub-60-Tage-Inaktivität:** Durch den bereits aktiven `.github/workflows/keepalive.yml` auf `master` wird eine automatische Pausierung geplanter Cron-Workflows nach 60 Tagen Inaktivität adressiert.
