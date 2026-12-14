# Phase 09F – lokale redaktionelle Freigabe der drei Bandwellen

## Freigabe, Ausgangsstand und Grenzen

Auftrag vom 13.12.2026: ausschließlich die drei ausdrücklich bestätigten Artikelversionen lokal als APPROVED übernehmen, Zustandserhalt und Regression prüfen. Der Nutzer hat auch alle Tageszuordnungen bestätigt. Die vorherige Überschriftenkorrektur ist unabhängig technisch abgenommen: 187 Python-/158 isolierte Tests, 166 übereinstimmende Szenarien, 453 zusätzliche Katalogprüfungen, 95 Hashpaare und zwei Live-Abrufe ohne Programmänderung.

Start: **13.12.2026 22:19:58 Europe/Berlin / 21:19:58 UTC**. Branch feature/festival-years-dynamic-data, HEAD 5c8286b1d064ed9ac088de7dec3b50a43409ec9e. Alle anfänglichen 26 geänderten/neuen Projektdateien bleiben erhalten.

Einmalige GitHub-Abfrage zu Beginn: **total_count=0 für event=schedule**, abgeschlossen vor **22:20:33 MEZ**. Issue #1 gesperrt, null Kommentare, updated_at 2026-12-13T12:24:23Z. Sein technischer Zustand wurde lesend kopiert und stimmt bytegleich mit der bereits vorhandenen öffentlichen Testfixture überein. Keine echte GitHub-Änderung, keine Workflow-Auslösung oder Warteschleife. Die Zeitplankontrolle blockiert die lokale redaktionelle Übernahme nicht.

App, Version 1.4.0-alpha.14 (28), aktive Festivaldaten, Medien, signierte Archivpakete, Workflows und Keepalive bleiben unverändert. Kein Commit/Push und keine weitere Freigabe. Die unabhängigen Originalunterlagen wurden nur gelesen.

## Vor der Übernahme erneut geprüfte Quellen

Erneuter offizieller WordPress-Abruf vor der Übernahme, abgeschlossen am **13.12.2026 um 22:22:15 MEZ**. Drei Bandwellen, Amon-Amarth-Ankündigung und Tagesaufteilung über den Beitragsendpunkt sowie die aktuelle Bandübersicht. Beide Endpunkte antworteten mit HTTP 200; sicherer Client mit robots.txt-Prüfung, Allowlist und Abrufgrenzen.

Für jeden Artikel wurden Nummer, URL, Überschrift, gerenderter Inhaltshash, Artikelversion 2, semantische Revision, Beobachtungs-ID, Anzahl und vollständige Liste der zugeordneten Künstler mit der geprüften Vorbereitung verglichen. Alle Vergleiche erfolgreich; keine Meldung musste wegen Abweichungen offenbleiben. Die Freigabe gilt ausschließlich für folgende Schlüssel:

### Artikel 81963 – 2026-07-05 – 29 Künstler

- Offizielle Quelle: [ERSTE BANDWELLE FÜR DAS ROCKHARZ 2027](https://www.rockharz-festival.com/erste-bandwelle-fuer-das-rockharz-2027)
- APPROVED: `hint_2027_1cc3fcb76b064d17cb67defe21446513a4b6291d4ffb7b6f046974cc34cd906b`
- Inhalts-SHA-256: `7f6fc160f0ac5d19c0a43a2ead8ae3e1ace6feb04842754e66f0aad8d52db2d8`
- Artikelversion: 2; Revision entspricht dem Hashteil der V2-ID.
- Historische V1-Zuordnung: `hint_2027_37a55b4f8af0d7c3640adf22e4ba45a387c50f2750f71e30cca26e61ae183ef0`

### Artikel 84272 – 2026-10-09 – 10 Künstler

- Offizielle Quelle: [10 NEUE BANDS FÜR DAS ROCKHARZ 2027](https://www.rockharz-festival.com/10-neue-bands-fuer-das-rockharz-2027)
- APPROVED: `hint_2027_9f722e7922a18a96cc5f5ac78b2eaa55908d1bea9a66d9d09c80a41686e9347e`
- Inhalts-SHA-256: `dddcc90498528a82c6706db64fc5ca549b3d63640c2fa1927556b878489c4e9c`
- Artikelversion: 2; Revision entspricht dem Hashteil der V2-ID.
- Historische V1-Zuordnung: `hint_2027_243f2bcc6c9ff9f4c7f45dc4fe094ce2cf2d5ba0e25d28921e18bb7f2154a3b0`

### Artikel 85016 – 2026-11-12 – 11 Künstler

- Offizielle Quelle: [LETZTE BANDWELLE FÜR DAS ROCKHARZ 2027!](https://www.rockharz-festival.com/letzte-bandwelle-fuer-das-rockharz-2027)
- APPROVED: `hint_2027_b951f84d829d02673f90ebe358c6b19522635a3dd74f07249464b4db254194f8`
- Inhalts-SHA-256: `ff2c69194ea6567d1dd99d5636e64497e7e78f453e8089739ad3a84ead46aef2`
- Artikelversion: 2; Revision entspricht dem Hashteil der V2-ID.
- Historische V1-Zuordnung: `hint_2027_bb398a2e32d54bd382d394e65ef0f6c4484b7b1e19a85d956d363b92b2067cf6`

Oktober: Amon Amarth wurde am 07.10. separat angekündigt, am 09.10. wiederholt und um neun weitere Bands ergänzt. Insgesamt zehn Künstler; keine elfte Identität. Die bestätigten Schreibvarianten ändern keine stabilen Band-IDs.

Übernommen in scripts/rockharz_checker/editorial.json: schemaVersion 1, exakt drei V2-Schlüssel mit APPROVED. Keine proposalOnly-Markierung, keine V1-Entscheidung und kein weiterer Eintrag. Der vorherige leere Registerstand ist lokal gesichert.

## Zustand, Historie und Wiederholung

Die echte Issue-Kopie wurde ausschließlich durch eine lokale simulierte GitHub-Schnittstelle verarbeitet. Die Simulation erlaubt nur GET/PATCH auf ihren lokalen Datensatz; keine echten Schreibzugriffe oder Kommentare. Der kleine Zustand benötigt keine Kommentarspeicherung.

| Schritt | Ergebnis |
|---|---|
| Restore des bisherigen Zustands | Drei vorhandene V1-Beobachtungen vollständig und mit Prüfsummen validiert |
| Erstes Prüfen mit drei V2-Freigaben | Null offene Bandwellen, keine Programmänderung, kein Kandidat |
| Migration | Drei V1-Einträge bleiben historisch; drei V2-Nachfolger mit supersedes/supersededBy und erhaltener Ersterfassungszeit |
| Save und Restore in frischem Ordner | Öffentliche Zustandsprojektion objektgleich, Transportblöcke prüfsummengeprüft; drei APPROVED-Entscheidungen erhalten |
| Zweiter unabhängiger CLI-Prozess | Keine neuen IDs, keine doppelten Hinweise, keine verlorene Historie |
| Identischer Save ohne neue Prüfung | Nur lesende simulierte Aufrufe, keine PATCH/POST |
| Titel-/Textänderung | Jeweils nur der betroffene Artikel erhält eine neue offene V2-Beobachtung |
| Reine HTML-Formatierung | Keine neue Beobachtung, Freigaben bleiben gültig |
| Fehlendes Entscheidungsregister | Verständlicher Fehler, bisherige Entscheidungen/Historie erhalten |
| Konkrete abgelehnte Änderung | Gesamtpaket bleibt auch mit befülltem Register in drei Folgeläufen gesperrt |

Die erstmalig gemeldeten drei neuen V2-IDs sind erwartete Nachfolger der vorhandenen V1-Historie, keine wiederkehrenden doppelten Prüfaufträge. Die sechs gespeicherten Beobachtungen bestehen aus drei historischen und drei aktuellen Einträgen. Im zweiten Live-Lauf bleibt newObservationIds leer.

Im Rohbericht bleiben die drei geprüften BAND_NEWS_REVIEW-Einträge zur Nachvollziehbarkeit sichtbar, jeweils mit reviewStatus APPROVED. openReviewIds ist leer. Die drei zusätzlichen INFO-Hinweise betreffen unveröffentlichte Spielzeiten, noch historische Autogrammdaten und einen bekannten Alias; sie sind keine offenen redaktionellen Bandwellen.

## Zwei echte lokale Live-Prüfungen

Beide Aufrufe verwenden den tatsächlichen check_rockharz_data.py-Einstieg in getrennten Python-Prozessen, --dry-run und einen jeweils frisch aus dem simulierten Checkpoint wiederhergestellten Ordner. Das lokale produktive Register wird über den unveränderten Standardpfad geladen. Es wurde kein Festivaljahr vorgegeben; die Bandübersicht belegt 2027.

| Merkmal | Live 1 | Live 2 |
|---|---|---|
| Start UTC | 2026-12-13T21:25:54.819739+00:00 | 2026-12-13T21:25:59.119768+00:00 |
| Ende UTC | 2026-12-13T21:25:59.089429+00:00 | 2026-12-13T21:26:03.542713+00:00 |
| Prozesslaufzeit | 4.270 s | 4.422 s |
| Bekannte / beobachtete Künstler | 50 / 50 | 50 / 50 |
| Programm-/Metadatenänderungen | 0 / 0 | 0 / 0 |
| Offene Bandwellen | 0 | 0 |
| Neue Beobachtungen | 3 V2-Migrationen | 0 |
| Paketkandidat | keiner | keiner |
| Vorheriger Zustand wiederhergestellt | ja | ja |

Jeweils fünf protokollierte WordPress-Quellen mit HTTP 200: Bandübersicht, aktuelle Nachrichten, Festival-ABC, Running-Order-Seitensuche und Autogrammstunden. Hinzu kommt die vorgeschaltete robots.txt-Zugriffsprüfung des Clients. Für 2027 noch keine auswertbaren Spielzeiten; Autogrammstundenseite weiterhin 2026. Keine daraus abgeleiteten erfundenen Termine.

Berichts-SHA-256:

- Live 1: `b3ce52cbe2c9a2ccb8ef9d35fbc6b5879f10843399384af8b21d2760cb31c6e2`
- Live 2: `3dbb4ebdce7fd91527e9178e45b714cbd8cff1160dfd4c9096aed221842c99e2`

Die gesamten beiden Live-/Restore-/Save-Abläufe dauerten 8.780 s. Alle Speicheroperationen betreffen ausschließlich die lokale Kopie. autoPublishEnabled=false, mode=DRY_RUN. Der echte produktive Monitor besitzt diese lokalen Freigaben noch nicht.

## Testinfrastruktur und neue Regression

Keine Checker-Produktionslogik geändert. Neben dem Entscheidungsregister wurden nur Testinfrastruktur, Tests, Inventar und Dokumentation angepasst.

execute_fixture_check in scripts/tests/fixture_builder.py erstellt bei fehlendem Register eine gültige temporäre leere Entscheidungsdatei. Explizit übergebene Register werden unverändert durchgereicht, einschließlich absichtlich beschädigter oder proposalOnly-Dateien. Der Helfer ruft den echten execute_check auf und ersetzt keine Ergebnisse. Vier bestehende Testmodule verwenden ihn statt des impliziten produktiven Registers. Sämtliche Sollwerte bleiben erhalten.

Neun neue Testmethoden in test_rockharz_checker_approved_editorial.py prüfen:

1. Exakt die drei autorisierten V2-Versionen im produktiven Schema.
2. Alter Checkpoint, Übernahme, Save, frischer Runner, Wiederholung und vollständige Historie.
3. Identischer Save ohne Schreibzugriff.
4. Titel- und Textänderungen für jeden der drei Artikel (sechs Unterfälle).
5. Reine Formatierung ohne neue Prüfung.
6. Fehlende zuvor übernommene Entscheidungen ohne Verlust des Zustands.
7. Unabhängigkeit synthetischer Fixtures vom Produktivregister; explizite Register und Entwurfssperre.
8. Dauerhafte Paketsperre einer konkreten Ablehnung über drei Folgeläufe.
9. Beschädigter kopierter Zustand ohne Neuinitialisierung.

Die bestehenden 122 Gegenfälle, Ersatzband-/Rotationsprüfungen und direkten Workflow-Skriptaufrufe bleiben Bestandteil der vollständigen Suite. Keine bestehende Prüfung entfernt, abgeschwächt oder auskommentiert. Reale Daten bleiben lesende Baseline; synthetische Änderungen nur temporär.

## Unabhängige Nachprüfung und offene Aufgaben

1. Lokalen Diff prüfen: exakt drei freigegebene Schlüssel, kein weiterer produktiver Eintrag. Titelkorrekturcode unverändert. Alle anfänglichen 26 Dateien erhalten.
2. Frische Quellmerkmale und ausdrücklich freigegebene IDs mit uebernahme-vergleich.json vergleichen. Bei späterer Änderung keine alte Entscheidung auf neue Version übertragen.
3. Kopierten Issue-Zustand gegen ursprüngliche Prüfsumme kontrollieren. Restore, V1/V2-Verknüpfungen, firstSeen, Entscheidungshistorie und Wiederholung unabhängig simulieren. Kein Schreiben auf GitHub erforderlich.
4. Volle Suite und isolierten Bestand wiederholen; SHA-256 aller 96 Inventardateien abgleichen. Synthetische Tests müssen unabhängig vom realen Entscheidungsregister bleiben.
5. Zwei Live-Berichte prüfen: 50/50 Künstler, keine Änderungen/Kandidaten, keine offenen Bandwellen, zweite Prüfung ohne neue IDs. INFO-Meldungen und bereits APPROVED markierte Rohhinweise nicht als offene Arbeit zählen.
6. Echter schedule-Nachweis bleibt ein gesonderter Abnahmepunkt. Eine erfolgreiche lokale Prüfung belegt keinen automatischen Stundenbetrieb.
7. Tatsächliche Spielzeiten nach Veröffentlichung der Running Order erneut kontrollieren. Abschluss und GitHub-Sicherung von 09F ausschließlich auf gesonderten Auftrag.

09G bleibt geplant: signierte Pakete über GitHub Pages, automatische Update-Erkennung, Nutzerbestätigung und vollständiger Updateweg ohne neue APK. Vor Oberflächenänderungen Updateansicht, Änderungsliste, Drei-Punkte-Menü und optionale technische Detailansicht gemeinsam prüfen. Gesehen-Markierungen, Festivalrückblicke, geschätzte Live-Minuten und jahresübergreifende Statistik ab 2026 bleiben vorgemerkt. Nichts davon wurde umgesetzt.

## Abschließende Ergebnisse, Zeiten und Integrität

Vorhandenes **CPython 3.12.10**, keine Installation. **196/196 vollständige Python-Tests und 167/167 isolierte Tests bestanden**, jeweils null Fehler, null Fehlschläge und null übersprungene Tests. Alle bisherigen 187/158 Methoden erhalten, neun neue ergänzt. Bereits der separate erste Lauf der neuen Tests war vollständig erfolgreich; kein fehlgeschlagener Testlauf in diesem Auftrag.

| Prüfung | Umfang / Ergebnis | Gemessene Dauer |
|---|---|---:|
| Quellenvergleich vor Übernahme | drei unveränderte Artikel, nichts zurückgestellt | 1.764 s |
| Neue Freigabetests separat | 9 bestanden | 5.226 s |
| Vollständige Regression | 196 bestanden | 150.917 s |
| Davon neue Freigabetestmethoden | 9 bestanden | 6.609 s |
| Frische isolierte Regression | 167 bestanden | 119.251 s |
| Erster echter Live-Dry-Run | 50/50 Künstler, null offene Bandwellen | 4.270 s |
| Zweiter echter Live-Dry-Run | 50/50, keine neuen IDs | 4.422 s |
| Beide Live-/Restore-/Save-Abläufe gesamt | Zustand vollständig erhalten | 8.780 s |
| Distributionsgenerator | 96 Dateien | 1.456 s Prozess |
| SHA-256-/Git-Abgleich | 96/96 bytegleich | 3.322 s |

Gesamtsuite UTC: 2026-12-13T21:26:34.199109+00:00 bis 2026-12-13T21:29:05.116130+00:00. Isolierte Suite UTC: 2026-12-13T21:29:45.668611+00:00 bis 2026-12-13T21:31:44.919973+00:00. Die einzelnen Methoden und Simulationen sowie Restore-/Save-Zeiten stehen in testuebersicht.json und den vollständigen Regressionsergebnissen. Keine JVM-/APK-/Gerätetests, da App unverändert. Kein GitHub-Workflow ausgelöst oder als schedule nachgewiesen; keine Workflowlaufzeit verfügbar.

Frischer isolierter Baum: build/phase09f/redaktion-freigabe-master-20261213. Tests mit -I -B aus automation/rockharz-09f. **96/96 Dateien SHA-256-identisch** zum Arbeitsbestand. Gegenüber dem vorherigen 95-Dateien-Inventar bleiben 90 Dateien unverändert; verändert sind editorial.json, fixture_builder.py und die drei darin enthaltenen Testmodule für Checker, Monitor und Redaktion. Ein neues Freigabetestmodul ergänzt das Inventar. test_band_research.py wurde ebenfalls für unabhängige Fixtures angepasst; es gehört nur zur vollständigen Entwicklungssuite, nicht zum Workflow-Inventar.

HEAD und Branch unverändert. Arbeitsbaum jetzt **32 Projektdateien: 19 geändert und 13 unversioniert**; alle anfänglichen 26 erhalten. Die sechs zusätzlich sichtbaren Dateien sind editorial.json, fixture_builder.py, test_band_research.py, test_rockharz_checker_monitor.py, das neue Freigabetestmodul und dieser Bericht. Die einzige Änderung produktiver Checker-Eingaben ist das autorisierte Drei-Einträge-Register. Keine Checker-Produktionslogik verändert; news.py bleibt bytegleich zum unabhängig abgenommenen Stand.

Geschützte Pfade app, .github und docs/band_research: leerer Diff zu HEAD. Alle signierten Archivpakete und aktiven Daten bleiben damit unverändert. Git-Diff des Registers enthält exakt drei APPROVED-Einträge. git diff --check erfolgreich. Keine Dateien oder Zustände zurückgesetzt, keine Commits oder Pushes.

## Bearbeitete Dateien dieses Auftrags

- [scripts/rockharz_checker/editorial.json](../scripts/rockharz_checker/editorial.json)
- [scripts/tests/fixture_builder.py](../scripts/tests/fixture_builder.py)
- [scripts/tests/test_rockharz_checker.py](../scripts/tests/test_rockharz_checker.py)
- [scripts/tests/test_rockharz_checker_monitor.py](../scripts/tests/test_rockharz_checker_monitor.py)
- [scripts/tests/test_rockharz_checker_editorial.py](../scripts/tests/test_rockharz_checker_editorial.py)
- [scripts/tests/test_band_research.py](../scripts/tests/test_band_research.py)
- [scripts/tests/test_rockharz_checker_approved_editorial.py](../scripts/tests/test_rockharz_checker_approved_editorial.py)
- [docs/ENTWICKLUNGSSTATUS.md](ENTWICKLUNGSSTATUS.md)
- [docs/UEBERGABE_STATUS.md](UEBERGABE_STATUS.md)
- [docs/PHASE_09F_PRUEFBERICHT.md](PHASE_09F_PRUEFBERICHT.md)
- [docs/ENTWICKLUNGSFAHRPLAN.md](ENTWICKLUNGSFAHRPLAN.md)
- [docs/TESTPLAN.md](TESTPLAN.md)
- [docs/PHASE_09F_TITELKORREKTUR.md](PHASE_09F_TITELKORREKTUR.md)
- [docs/GITHUB_ACTIONS_EINRICHTUNG.md](GITHUB_ACTIONS_EINRICHTUNG.md)
- [docs/phase09f-master-files.txt](phase09f-master-files.txt)
- [docs/PHASE_09F_REDAKTION_FREIGABE.md](PHASE_09F_REDAKTION_FREIGABE.md)

Die bisherigen übrigen Projektänderungen bleiben erhalten. Vollständiger Status aller 32 Pfade und sämtliche Hashpaare stehen im Integritätsbericht.

## Lokale Nachweise

- [Ausgangszustand einschließlich einmaliger schedule-Abfrage](../build/phase09f/redaktion-freigabe-20261213/ausgangszustand.json)
- [Merkmalsvergleich vor Übernahme](../build/phase09f/redaktion-freigabe-20261213/uebernahme-vergleich.json)
- [Exakter Register-Diff](../build/phase09f/redaktion-freigabe-20261213/editorial.diff)
- [Zwei Live-Läufe und simulierte Zustandsspeicherung](../build/phase09f/redaktion-freigabe-20261213/live-nachweis.json)
- [Vollständige Regression mit Einzelzeiten](../build/phase09f/redaktion-freigabe-20261213/regression-final.json)
- [Isolierte Regression mit Einzelzeiten](../build/phase09f/redaktion-freigabe-20261213/isoliert-final.json)
- [Prüf- und Simulationszeiten](../build/phase09f/redaktion-freigabe-20261213/testuebersicht.json)
- [Alle 96 SHA-256-Paare und Git-Status](../build/phase09f/redaktion-freigabe-20261213/integritaet-final.json)

Die lokalen Build-Belege und temporären Register sind nicht Bestandteil des Übernahmeinventars. Phase 09F bleibt offen; diese lokale Übernahme erteilt keine abschließende Gesamtfreigabe.
