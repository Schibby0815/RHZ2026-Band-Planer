# Phase 09F – zweiter technischer Korrekturlauf, 13. Dezember 2026

Historischer, unabhängig bestätigter Prüfstand (165/136 Tests, 94 Dateien). Die danach gezielt behobene Überschriftenlücke und der aktuelle Endstand stehen im [Titelkorrekturbericht](PHASE_09F_TITELKORREKTUR.md). Dieser Bericht bleibt als Vorher-Nachweis erhalten.

## Auftrag und Ausgangsstand

Nur lokale Korrekturen am Checker, seinen Tests und seiner Dokumentation. Keine produktive redaktionelle Entscheidung, GitHub-Änderung, Workflow-Auslösung oder Änderung von App, Festivaldaten, Medien, signierten Paketen und Versionsnummern. Phase 09F bleibt offen.

Branch: `feature/festival-years-dynamic-data`. HEAD: `5c8286b1d064ed9ac088de7dec3b50a43409ec9e`. Die anfänglichen 15 geänderten und fünf neuen Projektdateien des vorherigen Korrekturlaufs wurden erhalten. App-Version unverändert 1.4.0-alpha.14 (28). Die unabhängigen Originalunterlagen wurden nur gelesen; eigene Reproduktionen liegen getrennt im Build-Verzeichnis.

Start: **13.12.2026 21:09:41 Europe/Berlin / 20:09:41 UTC**. Einmalige repositoryweite GitHub-Abfrage mit `event=schedule&per_page=100&page=1` zu Beginn: **total_count=0**. Die Abfrage war vor **21:10:51 MEZ / 20:10:51 UTC** abgeschlossen. Keine Lauf-ID oder Workflowlaufzeit verfügbar; keine Warteschleife. Das ist eine zeitpunktbezogene Beobachtung. [Ausgangsbeleg](../build/phase09f/korrektur-zwei-20261213/ausgangszustand.json)

Der erste Korrekturlauf mit 137 Gesamttests, 108 isolierten Tests und 91 Dateien ist historisch im [ersten Bericht](PHASE_09F_REDAKTION_KORREKTUR.md) dokumentiert. Die unabhängige Prüfung bestätigte diesen Teststand, fand aber die folgenden zusätzlichen Funktionsfehler. Alle 122 Gegenprüfungsfälle wurden auf den aktuellen Code übertragen; unabhängige Originaldateien und Soll-/Ist-Ergebnisse wurden nicht überschrieben.

## Ursachen und Vorher-/Nachher-Verhalten

| Fehler | Reproduziertes Verhalten vorher | Korrektur |
|---|---|---|
| Direkter Workflow-Aufruf | Wiederherstellung des alten Checkpoints funktionierte; Save mit newsArticles scheiterte am relativen Import ohne Package-Kontext. | Eindeutiger Importpfad sowohl als Modul als auch beim direkten Start von workflow_state.py. Der Workflow selbst bleibt unverändert. |
| Amon Amarth, Igel vs. Shark, IGELS VS. SHARK | Wortteil „am“ bzw. Punkt beendete den erfassten Namen vorzeitig; falsche Ersatzidentität möglich. | Vollständigen bekannten Künstler samt bestätigtem Alias zuerst abgleichen. Präpositionen nur als ganze Wörter und nur vollständig erkannte Tages-/Festivalsuffixe entfernen. |
| Accept und Jinjer / Accept, Jinjer | Erste Band als einzige Ersatzband verwendet. | Vollständige Listen erfassen. Mehrdeutige Zuordnung bleibt manueller Prüfauftrag; eine unabhängig belegte Absage kann separat verarbeitet werden. Keine automatische Paarbildung allein aus zwei gleich langen Listen. |
| Gleichnamige Absage und Ersatz | Selbstersatz konnte weggefiltert und damit fälschlich als gewöhnliche Absage behandelt werden. | Widerspruch bleibt sichtbar; weder Selbstersatz noch Absage automatisch anwenden. Der redundante Hinweis „ohne Absagenachweis“ entfällt bei bereits erkanntem Absagekonflikt. |
| Rotation neuer Band | Paketänderung verschwand, wenn der Artikel außerhalb des 20er-Stapels lag. | Alle Artikel, die konkrete Erkenntnisse tragen, werden vor jedem Kandidaten erneut geladen. Reine Hinweise rotieren separat. |
| Rotation abgelehnter konkreter Änderung | Wechsel zwischen EDITORIAL_REJECTION und gültigem Kandidaten allein durch Artikelrotation. | Abgelehnte konkrete Änderung bleibt bei unveränderter Quelle in jedem Lauf vorhanden und sperrt das ganze Paket. Unabhängige Erkenntnisse und Recherche bleiben sichtbar. |
| Accept &#124; Jinjer | Gemeinsame neue Bandidentität. | Pipe ergänzt die konservative Listentrennung. Vollständige bekannte zusammengesetzte Namen bleiben ungeteilt; unbekannte Kombinationen brauchen Prüfung. |
| Weitere Künstler im Titel | Klar erkannter Text verdeckte zusätzliche Titelkünstler. | Explizite Künstlerliste nach Jahr und Titeltrenner mit den erkannten Textidentitäten abgleichen; zusätzliche oder unklare Namen eröffnen einen vollständigen Prüfauftrag. |
| Satzrest bei Ersatzband | Ein bekannter Namenspräfix hätte einen weiteren Künstler nach Punkt/Klammer verdecken können. | Nicht erklärte Satzreste werden nicht abgeschnitten; manuelle Prüfung statt falscher Ersatzzuordnung. |
| Beschädigte Entscheidungen beim Save | Öffentliche Feldprojektion konnte einen ausdrücklich ungültigen Entscheidungswert weglassen. | Ungültiger Entscheidungswert führt vor Schreibzugriffen zum Fehler. |
| Lokal verlorene Historie | Ein unvollständiger lokaler Checkpoint hätte frühere IDs/Historie durch einen kleineren gültigen Datensatz ersetzen können. | Restore legt lokal einen Vergleich der bereits validierten Beobachtungen an. Save prüft Erhalt von IDs, firstSeen, Jahr und Historienpräfix sowie dokumentierte Entscheidungswechsel vor jedem Remote-Schreiben. |

Der vollständige Vergleich aller 122 benannten Fälle wird im lokalen Build-Bericht abgelegt. Synthetische Künstler und Ereignisse existieren ausschließlich in temporären Testkopien, nicht in App-Daten oder redaktionellen Entscheidungen.

## Begrenzte Artikelprüfung ohne Paketflackern

Das bestehende Register erhält ein optionales, streng validiertes Feld `usage`:

- `REVIEW`: ausschließlich redaktioneller Hinweis; bis zu 20 fehlende Artikel je Lauf im rotierenden Stapel.
- `FACTS`: strukturierte Künstlererkenntnisse, Namensänderung oder Absage-/Ersatzmeldung; bei jedem Lauf erneut abrufen.
- `PROGRAM`: Tagesaufteilung oder Programmquelle; ebenfalls bei jedem Lauf erneut abrufen.

Alte Registereinträge ohne dieses Feld bleiben lesbar und werden vorsichtshalber vollständig nachgeladen. Nach erfolgreicher Auswertung erhalten sie eine konkrete Klassifikation. Bereits im aktuellen Feed vorhandene Artikel werden nicht nochmals heruntergeladen.

Die Grenze bleibt **200 registrierte Artikel**. Ein Include-Aufruf enthält höchstens **20 IDs**, somit höchstens **zehn zusätzliche Aufrufe** je Lauf. Das ergänzt die schon vorhandene begrenzte Feed-Paginierung; es ist keine Behauptung, dass der gesamte Checker nur zehn HTTP-Anfragen benötigt. Reine Hinweise brauchen bei 200 solchen Artikeln bis zu zehn erfolgreiche Läufe bis zur vollständigen Wiederprüfung. Ihre offenen IDs und Ersterfassungszeiten bleiben währenddessen erhalten.

Konkrete Erkenntnisse werden aus frisch abgerufenen Quellen rekonstruiert, nicht aus alten Freitexten wiederveröffentlicht. Geänderte oder zurückgenommene Meldungen werden neu bewertet; ihre frühere Entscheidung und Beobachtung bleiben historisch erhalten. Fehlende, doppelte, unvollständige oder nicht erreichbare Pflichtartikel erzeugen einen Fehler mit erhaltenem letztem erfolgreichen Stand. Ein solcher Lauf erzeugt keinen teilweise rekonstruierten Kandidaten. Bei Erreichen der Registergrenze kontrollierte Archivierung planen; keine automatische Löschung.

Das öffentliche Issue enthält weiterhin nur zulässige technische Zustandsfelder: numerische Artikel-ID, Jahr, Revision, Quellenfingerprint, Klassifikation und Cursor sowie begrenzte Beobachtungs-/Entscheidungshistorie. Keine freien Veranstaltermeldungen, Bildbytes, persönlichen Prüflisten oder internen Notizen. Der neue Vergleichsstand in previous.json bleibt ein lokales Arbeitsdokument des Checkpoint-Verfahrens.

## Direkter Workflow-Aufruf und simulierter Zustandsspeicher

Die Regression startet einen **eigenen Python-Prozess mit dem tatsächlichen Skriptpfad** und den Argumenten restore/save. Ein lokales sitecustomize-Testmodul ersetzt ausschließlich die gh-API-Aufrufe durch eine temporäre JSON-Datei. Unbekannte Aufrufe schlagen fehl; keine echten Tokens, GitHub-Schreibrechte oder externen Dienste werden verwendet. Zusätzlich bleiben Modulimport und die runpy-Gegenprüfung Bestandteil der Suite.

Nachweise umfassen alten öffentlichen Checkpoint, erweitertes newsArticles-Register, frühere Beobachtungs-IDs, Entscheidungshistorie, Save, Restore in einen neuen Ordner und erneuten identischen Save ohne POST/PATCH. Negative Fälle umfassen beschädigte Prüfsummen, unvollständige Indizes, fehlende lokale Dateien, ungültige Artikel-/Entscheidungswerte, verlorene Historie und konkurrierende Zustandsänderung. Der bisherige Remote-Inhalt bleibt bei diesen Fehlern erhalten.

Ein bereits vor dem Codewechsel wiederhergestelltes lokales previous.json ohne Vergleichshistorie darf nicht für Save weiterverwendet werden: Restore in einen neuen Ordner wiederholen. Der öffentliche Issue-Checkpoint benötigt keine Neuinitialisierung. Vor späterer freigegebener Übernahme bleibt eine Sicherung des gültigen Checkpoints erforderlich; Rückwechsel auf alten Code nicht ohne geprüfte Formatmigration.

## Fachlich korrigierte Testerwartungen

Es wurde kein bestehender Test entfernt oder auskommentiert. Zwei bisherige Erwartungen wurden fachlich korrigiert:

1. Der vorhandene Mehrband-Absagetest erwartete eine positionsweise Ersatzpaarung zweier Listen. Ohne Beleg ist das unzulässig. Er verlangt nun beide Absagen, keine automatische Ersatzpaarung und den Mehrdeutigkeitshinweis. Der separat eindeutig belegte PINHEAD-Ersatz bleibt gefordert.
2. Der Gwarx-Test blockierte auch die unabhängig belegte Arch-Enemy-Absage. Er verlangt jetzt exakt diese Absage, keine Gwarx-Identität und weiterhin den unsicheren Identitätshinweis.

Die neuen 122 Sollwertprüfungen bestätigen behobene Fehler ausdrücklich, statt die alten Fehlzustände zu konservieren. Bei Rotation werden nun 20 reine Hinweise plus die benötigten Faktenartikel ausgewertet; die frühere Zahl von nur 19 sichtbaren Hinweisen im Folgestapel ist deshalb keine richtige Sollvorgabe mehr.

## Reale Künstler und offene Redaktion

Die gespeicherten öffentlichen Veranstalterquellen vom 13.12.2026 werden reproduzierbar nachgespielt: alle 50 bekannten Künstler und stabilen Identitäten, 50 beobachtete Künstler, keine Programmänderung, genau drei offene Bandwellen. Die echte Amon-Amarth-Meldung und bekannte Schreibvarianten sind enthalten. Das ist **kein neuer Live-Abruf** in diesem Auftrag. Der unabhängige echte Live-Bericht wurde gelesen und unverändert erhalten.

Die drei Empfehlungen bleiben unverbindlich. Keine Änderung an editorial.json. Eine abgelehnte konkrete Datenänderung sperrt weiterhin den vollständigen Kandidaten, ein abgelehnter redaktioneller Hinweis lediglich seine eigene Hinweisversion. Keine Teilpaketfreigabe. Keine Übertragung von Favoriten, Erinnerungen, Profilen, Spotify-Identitäten oder Medien auf Ersatzbands.

## Grenzen und nächste unabhängige Kontrolle

1. Vollständigen lokalen Diff, alle bisherigen 20 Dateien und die neuen Tests/Fixture prüfen. Workflows, Android-App, aktive Daten, Bildregister und Archivpakete müssen unverändert sein.
2. Vollständige Python-Regression unter vorhandenem Python 3.12 wiederholen. Die 122 unabhängigen Unterfälle und sämtliche bisherigen 23/51 Szenarien sind zusätzlich zu den benannten Regressionstests enthalten; Unterfälle nicht als weitere unittest-Methoden zählen.
3. Frischen Baum mit prepare_monitor_distribution.py erzeugen, alle 94 Inventardateien per SHA-256 vergleichen und isoliert testen. Ausschließlich dieser Code darf importiert werden.
4. Den direkten workflow_state.py-Aufruf samt lokalem gh-Ersatz prüfen. Modulimport allein reicht nicht. Historienverlust, beschädigte Daten, Wiederholung und fehlende Berechtigungen prüfen; echte Issue-Schreibzugriffe bleiben separat freizugeben.
5. Mindestens drei komplette Hinweisrotationen prüfen: konkrete neue Band bleibt im Kandidaten, Ablehnung bleibt sperrend, unabhängige Recherche bleibt möglich. Anschließend echte Korrektur, Rücknahme, fehlende Antwort und Wiederanlauf simulieren.
6. Ersatzbeziehungen mit vollständigen Namen, Alias, Punkt, Umlaut, Wortgrenzen und Mehrfachlisten prüfen. Nicht eindeutig belegte Paarungen dürfen keine Ersatzidentität anlegen.
7. Aktuelle offizielle Quellen später separat live prüfen. Ein nachträglicher automatischer GitHub-Lauf ist ein eigenständiger Nachweis; aus diesen lokalen Simulationen folgt keine Aussage über den produktiven Stundenbetrieb.

Der Parser bleibt konservativ: nicht eindeutig strukturierte Prosa und unbekannte zusammengesetzte Künstlernamen benötigen redaktionelle Prüfung. Bereits registrierte Quellen werden nachgeladen; niemals erfasste alte Beiträge außerhalb der begrenzten Feed-Historie werden nicht rückwirkend vollständig erschlossen. Eine unter gleicher URL ausgetauschte Mediendatei ohne geänderten Artikel wird weiterhin nur durch die bestehende separate Anhangsrevision erkannt, nicht durch allgemeinen Vergleich aller Medien.

Nach technischer unabhängiger Kontrolle folgen die erneute Sichtung und ausdrücklich freizugebende Übernahme der drei gültigen Entscheidungen. Echter schedule-Nachweis und Prüfung tatsächlicher Spielzeiten nach Veröffentlichung der Running Order bleiben offen. Erst danach Abschluss und GitHub-Sicherung von 09F.

09G bleibt geplant: signierte Pakete über GitHub Pages, automatische Update-Erkennung, Nutzerbestätigung und gemeinsame Prüfung von Updateansicht und Drei-Punkte-Menü. Gesehen-Markierungen, Festivalrückblicke, geschätzte Live-Minuten und jahresübergreifende Statistiken ab 2026 bleiben vorgemerkt. Nichts davon wurde umgesetzt.

## Abschließende Ergebnisse und Integrität

Vorhandenes **CPython 3.12.10**, keine Installation. **165/165 Gesamttests und 136/136 isolierte Checker-Tests bestanden; jeweils null Fehler, null Fehlschläge und null übersprungene Tests.** Die bisherigen 137 beziehungsweise 108 Methoden bleiben enthalten; 28 neue Methoden wurden ergänzt. Die 122 unabhängigen Fälle sind Unterfälle einer ausdrücklich benannten Testmethode und werden nicht doppelt gezählt.

| Prüfung | Umfang | Gemessene Dauer |
|---|---:|---:|
| Eigene Vorher-Reproduktion | 122 Szenarien, Fehler bestätigt | 26.938 s |
| Endgültige vollständige Python-Regression | 165 Tests | 140.085 s |
| Darin neue Testmethoden | 28 | 54.722 s |
| Darin übertragene unabhängige Gegenprüfung | 122 Unterfälle | 34.783 s |
| Darin drei komplette Hinweisrotationen | 45 REVIEW + 2 FACTS, neun Folgeläufe | 5.749 s |
| Darin direkter Skript-Roundtrip | Restore/Save/Restore/identischer Save | 1.106 s |
| Frische isolierte Regression | 136 Tests | 107.468 s |
| Distributionsgenerator, Prozesslaufzeit | 94 Dateien | 1.370 s |
| Abschließender SHA-256-/Git-Abgleich | 94/94 identisch | 3.123 s |

Gesamtsuite UTC: 2026-12-13T20:36:12.171491+00:00 bis 2026-12-13T20:38:32.256989+00:00. Isolierte Suite UTC: 2026-12-13T20:39:07.913417+00:00 bis 2026-12-13T20:40:55.381783+00:00. Einzelzeiten sämtlicher Testmethoden, Unterfälle und direkter CLI-Unterprozesse stehen in den JSON-Nachweisen. JVM-, APK- und Gerätetests wurden wegen unveränderter Android-App nicht gestartet. Kein GitHub-Workflow wurde ausgeführt; dafür existiert keine Laufzeit.

Zwischenprüfungen wurden erhalten: Beim ersten Integrationslauf hatte ein mechanischer Austausch vorübergehend unveränderte Parser-Hilfsfunktionen entfernt (112 erfasste Tests, 71 Fehler, ein Fehlschlag). Diese Funktionen wurden vollständig aus dem unmittelbar zuvor gelesenen Stand wiederhergestellt. Danach blieben die zwei oben dokumentierten fachlichen Erwartungen. Die erste neue Suite hatte elf fehlgeschlagene Unterprüfungen: überwiegend ungeeigneter Feed-Anker bzw. Vergleich von lokalem und öffentlichem Zustand sowie noch anzupassende Rotations-Sollwerte und redundanter Konflikthinweis. Korrigiert und anschließend vollständig wiederholt: zunächst 156/156, erweitert 163/163 und abschließend 165/165 sowie isoliert 136/136. Kein solcher Zwischenfehler bleibt offen.

Frischer isolierter Baum: `build/phase09f/korrektur-zwei-master-20261213`. Gemessen mit `-I -B`; Importe und direkte CLI-Unterprozesse verwenden ausschließlich den isolierten Code unter automation/rockharz-09f. Alle 94 Inventardateien sind bytegleich zum geprüften Arbeitsbestand. Gegenüber den früheren 91 Inventardateien sind genau die sieben für diesen Korrekturlauf erwarteten Quell-/Testdateien verändert; die übrigen 84 sind unverändert. Drei neue Testdateien ergänzen das Inventar.

Git HEAD/Branch unverändert. Git-Diff der geschützten Pfade `app`, `.github`, `scripts/rockharz_checker/editorial.json` und `docs/band_research` ist leer. Damit auch keine Änderung an Android-App, aktiven Daten, signierten Archiv-Testpaketen, bestehenden Workflows oder Bildregister. `git diff --check` erfolgreich. Kein Commit und kein Push.

Lokale Nachweise:

- [Gesamtsuite mit jeder Testlaufzeit](../build/phase09f/korrektur-zwei-20261213/regression-final.json)
- [Isolierte Suite mit jeder Testlaufzeit](../build/phase09f/korrektur-zwei-20261213/isoliert-final.json)
- [122 Fälle vorher/nachher](../build/phase09f/korrektur-zwei-20261213/vorher-nachher-122.json)
- [Zustands-, Rotations- und Künstlernachweise](../build/phase09f/korrektur-zwei-20261213/zustand-rotation-reale-kuenstler.json)
- [Alle Prüfrunden und Einzelzeiten](../build/phase09f/korrektur-zwei-20261213/testuebersicht.json)
- [94 SHA-256-Paare und Git-Status](../build/phase09f/korrektur-zwei-20261213/integritaet-final.json)

## Vollständiger lokaler Dateiumfang

**24 geänderte oder neue versionierbare Projektdateien: 15 geändert, neun neu.** Die ursprünglichen 20 sind weiterhin vorhanden; vier wurden in diesem zweiten Auftrag neu ergänzt. In diesem Auftrag unveränderte Dateien aus dem ersten Korrekturlauf bleiben im Git-Status sichtbar.

- Geändert: `docs/ENTWICKLUNGSFAHRPLAN.md`
- Geändert: `docs/ENTWICKLUNGSSTATUS.md`
- Geändert: `docs/GITHUB_ACTIONS_EINRICHTUNG.md`
- Geändert: `docs/PHASE_09F_PRUEFBERICHT.md`
- Geändert: `docs/TESTPLAN.md`
- Geändert: `docs/UEBERGABE_STATUS.md`
- Geändert: `docs/phase09f-master-files.txt`
- Geändert: `scripts/rockharz_checker/diff_engine.py`
- Geändert: `scripts/rockharz_checker/identity.py`
- Geändert: `scripts/rockharz_checker/models.py`
- Geändert: `scripts/rockharz_checker/parsers.py`
- Geändert: `scripts/rockharz_checker/reporter.py`
- Geändert: `scripts/rockharz_checker/runner.py`
- Geändert: `scripts/rockharz_checker/workflow_state.py`
- Geändert: `scripts/tests/test_rockharz_checker.py`
- Neu: `docs/PHASE_09F_KORREKTUR_ZWEI.md`
- Neu: `docs/PHASE_09F_REDAKTION_KORREKTUR.md`
- Neu: `scripts/rockharz_checker/editorial.py`
- Neu: `scripts/rockharz_checker/news.py`
- Neu: `scripts/tests/editorial_round2_cases.py`
- Neu: `scripts/tests/fixtures/editorial_news_2027.json`
- Neu: `scripts/tests/fixtures/editorial_round2_2027.json`
- Neu: `scripts/tests/test_rockharz_checker_editorial.py`
- Neu: `scripts/tests/test_rockharz_checker_editorial_round2.py`

Die vier neuen Dateien dieses Auftrags sind der zweite technische Bericht, das neue Testmodul, der 122-Fälle-Helfer und die gekennzeichnete öffentliche Fixture. Messläufer, Simulationsergebnisse und isolierter Baum liegen ausschließlich im ignorierten Build-Verzeichnis. Die öffentlichen Fixtures enthalten keine privaten Prüflisten, Zugangsdaten oder Bilddateien.
