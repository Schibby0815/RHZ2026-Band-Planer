# Phase 09F – gezielte Überschriftenkorrektur, 13. Dezember 2026

**Unabhängig technisch abgenommen:** 187/158 Tests, 166 Gegenfälle, 453 zusätzliche Katalogprüfungen und 95 Hashpaare bestätigt. Die nachfolgende ausdrücklich freigegebene lokale Übernahme der drei Bandwellen ist separat im [Redaktionsfreigabebericht](PHASE_09F_REDAKTION_FREIGABE.md) dokumentiert. Die folgenden Aussagen zur noch unverbindlichen Redaktion gelten für den historischen Stand dieses Titelkorrekturauftrags.

## Ausgangslage und Grenzen

Branch feature/festival-years-dynamic-data, HEAD 5c8286b1d064ed9ac088de7dec3b50a43409ec9e. Die anfänglichen 24 Projektdateien (15 geändert, neun neu) bleiben erhalten. Ausgangspunkt ist der unabhängig bestätigte zweite Korrekturlauf: 165 Python-Tests, 136 isolierte Tests, 94 Inventardateien. Keine bestehenden Tests entfernt oder abgeschwächt.

Start des Auftrags: **13.12.2026 21:50:04 Europe/Berlin / 20:50:04 UTC**. Einmalige repositoryweite GitHub-Abfrage mit event=schedule zu Beginn: **total_count=0**, abgeschlossen vor **21:51:05 MEZ**. Keine spätere Abfrage, Warteschleife, Workflow-Auslösung oder GitHub-Änderung. Daraus folgt keine Aussage über spätere Stunden. Beleg: [ausgangszustand.json](../build/phase09f/titelkorrektur-20261213/ausgangszustand.json).

Die unabhängigen Originalberichte, titelpruefung.py und development.json mit 166 Szenarien wurden vollständig gelesen und unverändert erhalten. Eigene Kopien und Ergebnisse liegen getrennt unter build/phase09f/titelkorrektur-20261213. Android-App, Version 1.4.0-alpha.14 (28), aktive Daten, redaktionelles Register, signierte Archivpakete, Workflows und Keepalive bleiben unverändert. Kein Commit und kein Push.

## Ursache und Korrektur

Der bisherige Zusatzabgleich in parse_announcement prüfte im Titel nur eine Künstlerliste hinter einer Jahreszahl mit bestimmtem Trenner. Erfasste der Text bereits Accept, blieben weitere Namen vor dem Jahr oder nach „mit“ ohne Prüfhinweis.

Der neue headline_needs_review prüft den vollständigen normalisierten Titel gegen die im Beitragstext belegten Namen. Er entfernt ausschließlich erkannte Festival-/Ankündigungsformulierungen an den Rändern, unabhängig von der Position des Jahres. Vollständige bekannte Namen, bestätigte Alias-IDs und explizite vollständige Textnamen haben Vorrang. Listentrenner werden nur akzeptiert, wenn alle Teilstücke bereits durch den Text belegt und eindeutig sind. Ein bekannter zusammengesetzter Künstler wird nicht nachträglich in andere Identitäten zerlegt.

Ein zusätzlicher Künstler, Identitätskonflikt oder unerklärter Rest erzeugt genau einen BAND_NEWS_REVIEW für die gesamte Artikelrevision. Der Titel erzeugt keine neue Künstleridentität. Bereits vorhandene Prüfhinweise werden nicht verdoppelt. Allgemeine oder vollständig zum Text passende Titel benötigen keinen zusätzlichen Hinweis. Der frühere pauschale Doppelpunktverdacht entfällt zugunsten dieses vollständigen Abgleichs.

Die Verarbeitung ist auf 1.024 Zeichen, 80 Wörter und 80 Rand-Abtragsschritte begrenzt; längere Titel gehen direkt in manuelle Prüfung. Aufgelöste Namen und Listenabgleiche werden lokal zwischengespeichert. Dies ist ein konservativer Grammatik-/Identitätsabgleich, keine universelle Interpretation beliebiger Veranstalterprosa.

Die Artikelrevision bleibt V2: Quelle, Festivaljahr, semantischer Titel, Text und relevante Links. Geänderte Titel oder Texte nach APPROVED/REJECTED erhalten eine neue Beobachtungs-ID mit PENDING. Frühere Entscheidung, firstSeen und Historie bleiben bestehen. Rein formales HTML behält die Revision. Keine Änderung des Zustandsformats, der Artikelrotation oder des Workflow-Aufrufs.

## Zehn unabhängige Titelprüfungen

Identischer Text in allen Fällen: „Neu bestätigt: Accept“. Morgenfalter Testkapelle ist ausschließlich synthetisch. Vor der ersten Codeänderung wurde das unveränderte unabhängige Skript ausgeführt: exakt fünf Abweichungen. Nach der Korrektur: alle zehn Fälle korrekt. In allen Fällen bleibt Accept die einzige aus dem Text erkannte Identität.

| Nr. | Titel | Erwartung | Vorher | Nachher |
|---|---|---|---|---|
| 1 | Neue Bands 2027 | Kein Prüfhinweis | korrekt | korrekt |
| 2 | Accept für das ROCKHARZ 2027 bestätigt | Kein Prüfhinweis | korrekt | korrekt |
| 3 | Neue Bands 2027 – Accept | Kein Prüfhinweis | korrekt | korrekt |
| 4 | Neue Bands 2027 – Accept und Morgenfalter Testkapelle | Ein Prüfhinweis | korrekt | korrekt |
| 5 | Neue Bands 2027 mit Accept und Morgenfalter Testkapelle | Ein Prüfhinweis | Hinweis fehlte | korrekt |
| 6 | Accept und Morgenfalter Testkapelle für das ROCKHARZ 2027 bestätigt | Ein Prüfhinweis | Hinweis fehlte | korrekt |
| 7 | Accept und Jinjer beim ROCKHARZ 2027 bestätigt | Ein Prüfhinweis | Hinweis fehlte | korrekt |
| 8 | Accept und Jinjer – neue Bands 2027 | Ein Prüfhinweis | Hinweis fehlte | korrekt |
| 9 | Accept &#124; Jinjer – ROCKHARZ 2027 | Ein Prüfhinweis | Hinweis fehlte | korrekt |
| 10 | Neue Bands 2027 – Accept und Jinjer | Ein Prüfhinweis | korrekt | korrekt |

## Zusätzliche Regression und fachliche Erwartungen

22 neue unittest-Methoden in test_rockharz_checker_headlines.py:

- Zehn unabhängig benannte Originalfälle.
- Zwölf weitere natürliche Titelvarianten; zwölf allgemeine/übereinstimmende Titel ohne Fehlalarm.
- 16 Kombinationen aus acht Trennern und zwei Formulierungen sowie zwölf Prüfungen mit sechs verschiedenen Strichformen/HTML.
- 24 Prüfungen für vollständige zusammengesetzte Namen und Künstlernamen, die selbst wie Festival-/Ankündigungsformulierungen aussehen.
- Bestätigte Aliasse, Sonderzeichen, unsichere Namen und Alias-Konflikte; Begrenzung überlanger Titel.
- Alle 50 realen Künstler mit unveränderter stabiler ID und ohne neuen Titel-Fehlalarm.
- Vollständige Abläufe von Titelergänzung über neue Beobachtungs-ID bis Wiederholung, nach APPROVED und REJECTED, mit öffentlicher Zustandsprojektion für einen frischen Runner.
- Drei reale Bandwellen mit temporären Freigaben, anschließender Wiederholung und späterer synthetischer Titeländerung.

Während der neuen Grenztests wurden drei fehlgeschlagene Unterprüfungen gefunden und behoben: Singular „Bestätigung“ sowie zwei Fälle, in denen ein vollständiger Künstlername wie „Neue Bands“ bzw. „Festival“ als Rahmenwort verschwunden wäre. Die Tests blieben unverändert; die Implementierung erhielt korrekte Singularformen und den Identitätsvorrang auch vor dem Entfernen von Rahmenwörtern. Diese Zwischenfehler bleiben im ersten Testbericht sichtbar.

Alle 166 unabhängigen Szenarien wurden als getrennte lokale Arbeitskopie gegen den aktuellen kopierten Code wiederholt. Lediglich die drei Dateipfade zu bereits vorhandenen öffentlichen Quellen-/Issue-Fixtures wurden angepasst. Szenarioabläufe wurden nicht geändert. Ergebnis: 161 unveränderte Szenarien; genau fünf beabsichtigte Änderungen mit neuem BAND_NEWS_REVIEW, new=1, open=1:

- headline-natural-before-year-known
- headline-natural-after-year-with
- headline-natural-bands-before-year
- headline-natural-pipe-before-year
- headline-revision-1

Keine abweichende Programmänderung, Identität, Paketsperre oder Recherchewirkung. Die bisherigen 122 übertragenen Sollfälle bleiben unverändert. Die 166 Szenarien sind nicht als weitere unittest-Methoden mitzuzählen. [Maschinenvergleich](../build/phase09f/titelkorrektur-20261213/gegenprobe-166-vergleich.json)

## Drei redaktionelle Entscheidungen vorbereitet

Gezielter Live-Abruf am 13.12.2026 um **22:01:49 Europe/Berlin** über den bestehenden sicheren HTTP-Client: offizielle WordPress-Beiträge (drei Bandwellen, Amon-Amarth-Ankündigung und Tagesaufteilung) sowie Bandübersicht. Beide Endpunkte HTTP 200; robots.txt, Allowlist, Größen- und Zeitgrenzen sowie schonende Abrufabstände bleiben aktiv. Es war kein vollständiger neuer Lauf gegen sämtliche Programmquellen.

Alle drei Artikel stimmen in Titel, Inhaltsprüfsumme und V2-Revision mit dem unabhängig geprüften Stand überein. Das Replay der aktuellen Quellen ergibt 50 bekannte und 50 beobachtete Künstler, null Programmänderungen und genau drei offene Hinweise.

| Artikel | Veröffentlichung | Zugeordnete Künstler | Empfehlung |
|---|---|---:|---|
| 81963 – erste Bandwelle | 05.07.2026 | 29 | APPROVED für die geprüfte unveränderte V2-Version |
| 84272 – Oktoberwelle | 09.10.2026 | 10 | APPROVED; Amon Amarth plus neun weitere, kein elfter Künstler |
| 85016 – letzte Bandwelle | 12.11.2026 | 11 | APPROVED für die geprüfte unveränderte V2-Version |

Die [ausführliche Entscheidungsvorbereitung](../build/phase09f/titelkorrektur-20261213/Redaktionelle-Entscheidungsvorbereitung.md) enthält offizielle URLs, aktuelle Überschriften, Veröffentlichungszeiten, vollständige Inhalts-/Revisionsprüfsummen, alte V1-IDs, bisherige und aktuelle V2-IDs, alle Zuordnungen und individuelle Begründungen. V2-IDs blieben unverändert; V1-Entscheidungen werden nicht automatisch übertragen.

Fünf getrennte Simulationen mit temporären Kopien: offen (drei Hinweise), APPROVED (null), identische Wiederholung (null), synthetische Titeländerung (ein neuer Hinweis), synthetische Textänderung (ein neuer Hinweis). In jedem Lauf null Programmänderungen und kein Paketkandidat. Produktives editorial.json und Basisdaten blieben bytegleich. entscheidungen-nur-vorschlag.json trägt proposalOnly:true und wird als produktives Register abgelehnt. Noch keine der Empfehlungen wurde übernommen.

## Verbleibende Grenzen und nächster Prüfablauf

1. Unabhängig lokalen Diff, alle bisherigen 24 Dateien und die zwei neuen Dateien prüfen. Die einzige neue Produktionslogik dieses Auftrags liegt in news.py; keine Änderung von Workflow, App, aktivem Datenbestand oder Signaturpaketen.
2. Zehn Titelbeispiele und weitere Varianten erneut ausführen, insbesondere vollständig zusammengesetzte Namen und überzählige Titelkünstler. Unknown/ambiguous bleibt manuelle Prüfung. Komplette Namen mit Rahmenwörtern dürfen nicht verschwinden.
3. Volle Python-Suite und isolierte Suite wiederholen; 95 SHA-256-Paare kontrollieren. Die direkte Workflow-Zustandsspeicherung, Ersatzbanderkennung und rotationsfeste Paketsperre bleiben Teil der bisherigen Tests.
4. Gesamtablauf nach APPROVED/REJECTED, reine HTML-Formatierung, Historienerhalt, proposalOnly-Sperre und Duplikatfreiheit prüfen. Keine alte Freigabe auf eine neue Artikelrevision anwenden.
5. Die drei Entscheidungsvorschläge anhand aktueller Quellen und gültiger V2-IDs gemeinsam prüfen. Erst danach ausdrücklich freigegebene Übernahme. Ein abgelehnter redaktioneller Hinweis betrifft nur seine Revision; eine abgelehnte konkrete Änderung sperrt weiterhin den vollständigen Kandidaten.
6. Echter schedule-Nachweis bleibt eigenständig offen; keine Aussage über erfolgreichen Stundenbetrieb aus lokalen Tests. Nach Veröffentlichung der Running Order tatsächliche Spielzeiten erneut prüfen. Erst danach Abschluss und GitHub-Sicherung von 09F.

Unbekannte freie Formulierungen können weiterhin einen konservativen Prüfhinweis auslösen. Vollständige Prosaverarbeitung wird nicht behauptet. Die bestehenden Grenzen von Feed-Historie, Artikelregister, Pflicht-Nachladen und Medienrevision bleiben unverändert. Die Live-Quellenprüfung ist zeitpunktbezogen.

09G bleibt geplant: signierte Pakete über GitHub Pages, automatische Update-Erkennung, Nutzerbestätigung, möglichst automatische Verarbeitung eindeutiger Spielzeitänderungen und gemeinsame Prüfung von Updateansicht, Änderungsliste und Drei-Punkte-Menü. Verständliche Vorschau, technische Detailansicht und Bildänderungen bleiben vorgemerkt. Gesehen-Markierungen, Festivalrückblicke, geschätzte Live-Minuten und jahresübergreifende Statistik ab 2026 bleiben ausschließlich Planung.

## Abschließende Testergebnisse und Integrität

Vorhandenes **CPython 3.12.10**, keine Installation. **187/187 Python-Tests und 158/158 isolierte Checker-Tests bestanden**, jeweils null Fehler, null Fehlschläge und null übersprungene Tests. Alle bisherigen 165/136 Methoden sind enthalten; 22 neue Methoden ergänzen sie. In der neuen Suite werden 145 direkte Titelbeispiele und 17 vollständige Checker-Abläufe separat protokolliert. Diese 162 Einzelergebnisse sind Unterprüfungen, keine weiteren unittest-Methoden.

| Prüfung | Umfang / Ergebnis | Gemessene Dauer |
|---|---|---:|
| Unabhängige Titelprüfung vorher | 10 Beispiele, exakt 5 reproduzierte Abweichungen | 0.771 s Prozess |
| Bestehende Regression nach erstem Patch | 165 bestanden | 115.636 s |
| Neue Grenztests, erster Lauf | 22 Methoden, 3 fehlgeschlagene Unterprüfungen | 3.362 s |
| Neue Grenztests nach Behebung | 22 bestanden | 3.460 s |
| Unabhängige Gegenprüfung | 166 Szenarien; 161 gleich, 5 gezielt korrigiert | 48.640 s |
| Vollständige Endregression | 187 bestanden | 116.588 s |
| Davon direkter Workflow-Skript-Roundtrip | Restore/Save/Restore/Wiederholung | 0.896 s |
| Davon bisherige Gegenprüfungsfälle | 122 unveränderte Sollfälle | 25.349 s |
| Davon drei vollständige Artikelrotationen | Fakten, Sperre und firstSeen erhalten | 4.106 s |
| Frische isolierte Regression | 158 bestanden | 108.224 s |
| Unabhängige Titelprüfung endgültig | 10 bestanden, keine neue Identität | 0.766 s Prozess |
| Distributionsgenerator | 95 Dateien | 1.215 s Prozess |
| Abschließender SHA-256-/Git-Abgleich | 95/95 identisch | 2.879 s |
| Gezielter offizieller Quellenabruf | 2 Endpunkte, HTTP 200 | 1.817 s |
| Redaktionsvorbereitung inkl. Live-Abruf | 5 erfolgreiche lokale Abläufe | 2.587 s |

Ein früher Zwischenkontrolllauf der zehn Titel war bereits erfolgreich, wurde aber ohne separate Zeitprotokollierung abgelegt. Dafür wird keine Zeit geschätzt. Jede Testmethode und die einzelnen Simulationsschritte haben ansonsten eigene Messwerte in den JSON-Belegen. Die teilweise ineinander enthaltenen Zeiten dürfen nicht addiert werden.

Gesamtsuite UTC: 2026-12-13T21:02:43.025001+00:00 bis 2026-12-13T21:04:39.613388+00:00. Isolierte Suite UTC: 2026-12-13T21:05:53.982404+00:00 bis 2026-12-13T21:07:42.207192+00:00. Keine JVM-, APK- oder Gerätetests gestartet, weil diese Änderung ausschließlich den Python-Checker betrifft. Kein GitHub-Workflow ausgelöst oder als schedule nachgewiesen; keine Workflowlaufzeit verfügbar.

Frischer isolierter Baum: build/phase09f/titel-master-20261213. Ausführung mit -I -B aus automation/rockharz-09f; nur dieser Code wird importiert. **95/95 SHA-256-Paare bytegleich.** Gegenüber dem unabhängig bestätigten 94-Dateien-Stand ist ausschließlich news.py verändert, 93 Dateien sind identisch; ein neues Titeltestmodul ergänzt das Inventar. Keine Zeilenendennormalisierung oder Mutation der kopierten Daten.

HEAD und Branch unverändert. Geschützte Git-Pfade app, .github, scripts/rockharz_checker/editorial.json und docs/band_research: leerer Diff zu HEAD. Vollständiger Git-Status enthält keine zusätzlichen Dateien in diesen Bereichen. git diff --check erfolgreich. Damit auch keine Änderung an App-Daten, signierten Archivpaketen, bestehenden Workflows, Keepalive oder Bildregister.

## Vollständiger lokaler Dateiumfang

Arbeitsbaum insgesamt **26 Projektdateien: 15 geändert, elf unversioniert**. Alle anfänglichen 24 bleiben erhalten. Zwei neue Dateien dieses Auftrags: Titeltestmodul und dieser Bericht. Das lokale Build-Verzeichnis ist ignoriert und gehört nicht zur späteren Übernahme.

In diesem Auftrag bearbeitete Dateien (11):

- [scripts/rockharz_checker/news.py](../scripts/rockharz_checker/news.py)
- [scripts/tests/test_rockharz_checker_headlines.py](../scripts/tests/test_rockharz_checker_headlines.py)
- [docs/phase09f-master-files.txt](phase09f-master-files.txt)
- [docs/ENTWICKLUNGSFAHRPLAN.md](ENTWICKLUNGSFAHRPLAN.md)
- [docs/ENTWICKLUNGSSTATUS.md](ENTWICKLUNGSSTATUS.md)
- [docs/UEBERGABE_STATUS.md](UEBERGABE_STATUS.md)
- [docs/GITHUB_ACTIONS_EINRICHTUNG.md](GITHUB_ACTIONS_EINRICHTUNG.md)
- [docs/PHASE_09F_PRUEFBERICHT.md](PHASE_09F_PRUEFBERICHT.md)
- [docs/TESTPLAN.md](TESTPLAN.md)
- [docs/PHASE_09F_KORREKTUR_ZWEI.md](PHASE_09F_KORREKTUR_ZWEI.md)
- [docs/PHASE_09F_TITELKORREKTUR.md](PHASE_09F_TITELKORREKTUR.md)

Die übrigen bisherigen Änderungen wurden nicht bearbeitet. Vollständiger Git-Status einschließlich aller 26 Pfade und jeder Inventarprüfsumme: [integritaet-final.json](../build/phase09f/titelkorrektur-20261213/integritaet-final.json).

Lokale maschinenlesbare Nachweise:

- [Alle Prüfzeiten und Ergebnisse](../build/phase09f/titelkorrektur-20261213/testuebersicht.json)
- [Zehn Titel vorher/nachher](../build/phase09f/titelkorrektur-20261213/titel-vorher-nachher.json)
- [Vollständige Regression, Einzelzeiten und Unterfälle](../build/phase09f/titelkorrektur-20261213/regression-final.json)
- [Isolierte Regression](../build/phase09f/titelkorrektur-20261213/isoliert-final.json)
- [166 unabhängige Szenarien](../build/phase09f/titelkorrektur-20261213/development.json)
- [Gezielter Quellenabruf](../build/phase09f/titelkorrektur-20261213/redaktion-live-quellen.json)
- [Redaktionssimulationen mit Beobachtungshistorie](../build/phase09f/titelkorrektur-20261213/redaktion-simulationen.json)
