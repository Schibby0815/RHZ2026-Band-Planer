# Phase 09G Teil 4 – Herkunft des GitHub-Prüfberichts

## Nachweis für Lauf Nr. 4

Am 14.12.2026 bestätigte die GitHub-REST-API die Repository-ID 1261947584 für `Schibby0815/RHZ2026-Band-Planer`. Der Standardbranch war `master` bei `ddbca294759faf64491fa4784b68ddbe5de037c5`, der Entwicklungsbranch bei `ed1bbae1682ef5ad5b600e03018d5b09da404f9a`. Die lokale Remote-Tracking-Referenz `origin/master` zeigte noch auf `f42944e`. Die Prüfung verwendet den über die Laufdaten bestimmten Commit. [Manueller Referenzlauf](https://github.com/Schibby0815/RHZ2026-Band-Planer/actions/runs/49355191308)

| Nachweis | Feststellung aus GitHub |
|---|---|
| Workflow | ID 452250153, aktiv, `.github/workflows/rockharz-data-check.yml`, Git-Blob `4321f9d055e0d12d54ce515d5a3a9808611d3d44` |
| Bytes des Workflows am Laufcommit | SHA-256 `21a1d0936f359aeb034fbdded84e0715c20d8b75be267a90acbc4f21dfb73653` |
| Lauf und Job | `workflow_dispatch`, Versuch 1. Lauf 18:02:27–18:03:23 UTC, Job 151886977547 von 18:02:32 bis 18:03:22 UTC |
| Schritte | Checkout, Python-Einrichtung, 167 Tests in 31,316 s, Zustandsabruf, Quellenvergleich, Zusammenfassung, Berichtsupload und Zustandssicherung erfolgreich. Der bedingte Kandidatenupload war übersprungen. |
| Artefakt | ID 16791733540, 5.039 Bytes, angelegt 18:03:18 UTC, laut API bis 21.12.2026 18:03:17 UTC verfügbar. Das Uploadprotokoll nennt ID und Digest. |
| Integrität | SHA-256 `41d77432d1ee074150daeae7ae7452a06e73215c7509dbdd703384e89f3f6b04` für Download, API-Angabe, lokale unabhängige ZIP-Kopie und Vergleichsvorgabe. |
| Inventar | Genau `rockharz-checker/change_report.json` und `rockharz-checker/change_report.md`. Keine weiteren ZIP-Einträge. |
| Festivaldaten im Bericht | 50 bekannte und 50 beobachtete Künstler für 2027, 50 Tageszuordnungen, sechs erfolgreiche Quellenantworten, null Programmänderungen, null offene Bandwellen. Die Running Order war noch nicht auswertbar. Die Autogrammseite führte das Vorjahr. |

Die lokale Prüfkopie vom Abschluss von 09F liefert einen zusätzlichen Vergleich der damaligen Bytes. Für die aktuelle Prüfung wurden Metadaten, Jobprotokoll und ZIP erneut über GitHub abgerufen. Der Prüfer verbindet die ausgewählte Autorität mit Run, Versuch, Workflowblob, Jobschritten, Artefaktzuordnung und ZIP-Digest. Der Bericht bestätigt den damaligen Monitorbefund. Für eine Veröffentlichung fehlen ein Paketkandidat, eine gebundene Freigabe und unabhängige Messdaten der auf dem Runner ausgeführten Quellen. Die Rückgabewerte `executedSourceVerified` und `releaseAuthorized` bleiben falsch. Der bestehende simulierte Herkunftsnachweis aus Teil 3 bleibt vom Live-Leser getrennt.

## Offline-Korrektur nach unabhängiger Prüfung

Das unveränderte ZIP hat 5.039 Bytes und den oben angegebenen SHA-256. Die lokal archivierten Metadaten unter `build/phase09g/teil4-verifiziert/metadata.json` haben SHA-256 `3e304257ac79af855e461caab4b93f194146c36091b6f61a4c2b5e749b4947b9`. Für jeden Versuch wurde genau ein Feld in einer Kopie verändert. Die unabhängigen Originale wurden ausschließlich gelesen.

| Eingabe | Ursache des früheren Erfolgs | Heutige Prüfung |
|---|---|---|
| Versuch nennt Laufnummer 5, Hauptlauf 4 | Die Laufnummer wurde ausgelesen, aber beim Verifizieren ausgelassen. | Beide Ansichten müssen die ausgewählte Laufnummer 4 als JSON-Ganzzahl ausweisen. |
| Hauptlauf startet um 19:02:27 UTC nach dem Jobende | Nur die Startzeit aus der Versuchsantwort ging in die Zeitprüfung ein. | Jede Ansicht muss vor oder mit dem Job beginnen. |
| Aktualisierung des Hauptlaufs um 17:02:27 UTC vor Erstellung | Die Aktualisierungszeit des Hauptlaufs wurde ignoriert. | Erstellung, Start, Jobfenster, Aktualisierung und Beobachtungszeit bilden in jeder Ansicht eine gültige Reihenfolge. |
| Startzeit des Hauptlaufs fehlt | Das ignorierte Feld durfte auch vollständig fehlen. | Beide Ansichten brauchen den vollständigen Zeitstempel mit Zeitzone. |
| Versuchsnummer ist JSON-`true` | Python behandelt `True == 1` als wahr. | Der Prüfer kontrolliert zuerst den konkreten JSON-Typ, danach den Wert. |

Vor der Änderung erhielten alle fünf Varianten über Funktion und CLI `REPORT_VERIFIED` mit Prozesscode 0. Jetzt liefern sie eine feldbezogene Diagnose und Prozesscode 1. Die fünf bereits vom Vorgänger erkannten Varianten derselben unabhängigen Matrix lieferten früher Tracebacks und enden jetzt mit kurzen Diagnosen. Das Original ergibt weiterhin `REPORT_VERIFIED`. Die drei Eigenschaften `candidate`, `executedSourceVerified` und `releaseAuthorized` bleiben falsch.

Repository-, Workflow-, Run-, Job- und Artefaktidentität, Größen, Zähler und Schrittfolge werden typisiert geprüft. Der ausgewählte Job ist auf ID 151886977547 festgelegt. Ausgeführte Schritte müssen zeitlich in den Job passen. Übersprungene Schritte dürfen ohne gemessene Zeiten vorliegen. Neue Abrufe bewahren die Aktualisierungszeit des Artefakts auf, soweit GitHub sie liefert. Das ältere Metadatenarchiv enthält dieses Feld nicht. Wo es vorliegt, muss es zwischen Artefakterstellung und Beobachtung liegen. Die Ablaufprüfung eines Replays bezieht sich auf den dokumentierten Beobachtungszeitpunkt.

Für einen Wiederholungsversuch bleiben Run-ID und Laufnummer stabil. Der ausgewählte Versuch hat eine eigene Job- und Artefaktidentität. Haupt- und Versuchsantwort müssen beide den ausgewählten Versuch nennen. Verschiedene plausible Start- und Aktualisierungszeiten sind zulässig. Eindeutig gekennzeichnete Artefakte älterer Versuche dürfen bereits vor diesem Job vorhanden gewesen sein. Widersprüche, doppelte Artefakt-IDs und nicht zuordenbare zusätzliche Artefakte sperren die Bestätigung. Dieser Wiederholungsfall ist lokal simuliert.

Fehlende oder falsch typisierte Felder, doppelte JSON-Schlüssel, ungültige Datumsangaben, fehlende Dateien und beschädigte Nachweise liefern am CLI eine kurze Fehlerausgabe auf stderr. Die Diagnose nennt das betroffene Feld oder die Prüfstufe. Ein Regressionstest lässt absichtlich einen internen Programmierfehler auftreten und prüft, dass dieser sichtbar bleibt.

Die Vorher-Nachher-Matrix, alle Einzelzeiten, der Testnamenvergleich und die Prüfprotokolle liegen unter `build/phase09g/teil4-konsistenz/`. Der letzte Live-Betriebsbefund stammt aus der unabhängigen Kontrolle am 14.12.2026 um 22:07:09 MEZ mit einem automatischen Lauf bei 32 fälligen Terminen. Dieser Korrekturlauf verwendet ausschließlich gespeicherte Nachweise. Die ausstehende Bestätigung der ausgeführten Quellen und der private Wiederanlauf auf echten Runnern gehören zu Teil 5.

### Messungen des Korrekturlaufs

| Prüfung | Ergebnis | Gemessene Dauer |
|---|---|---:|
| Unabhängige Matrix vor der Änderung | Original angenommen. Fünf ungültige Fälle angenommen. Fünf weitere Fälle mit Traceback abgewiesen. | 2,281 s |
| Dieselbe Matrix auf dem Endstand | Original angenommen, zehn ungültige Varianten über Funktion und CLI abgewiesen, null Tracebacks | 2,375 s |
| Unverändertes Original innerhalb dieser Matrix | Drei Schutzflags falsch, Ergebnisdatei mit `REPORT_VERIFIED` | 0,015 s interne Replay-Prüfung |
| Wiederholte unabhängige Gegenprobe | 44 ungültige Nachweise abgewiesen, gültiges Archiv angenommen, vier Zeitplangrenzen erfolgreich | 0,172 s Prüfung, 2,134 s Prozess |
| Vollständiges Python 3.12.10 | 279 bestanden, null Fehler, null übersprungen. 262 bisherige Testnamen erhalten und 17 neue Tests. Ein vorheriger Durchlauf bestand mit 278 Tests in 271,914 s. | 253,890 s |
| WinError 5 beim abschließenden Umbenennen | Alter aktiver Stand erhalten, erneute Bereitstellung erfolgreich | 13,260 s Testmethode |
| Unterbrochener Upload und Wiederherstellung derselben Sequenz | Mischbestand gesperrt, reparierte Generation angenommen | 8,181 s Testmethode |
| Acht Host-JVM-Suiten | Alle 89 Testnamen erhalten. 88 bestanden, der bekannte Windows-Verzeichnislinktest wurde übersprungen, null Fehler | 40,051 s Prozess, Gradle 38 s |
| Ende-zu-Ende innerhalb der JVM-Suiten | Lokale Updatekette bis zur Bestätigung und zum Offline-Neustart bestanden | 12,452 s |
| GitHub-Workflows | Ausschließlich Offline-Auswertung gespeicherter Antworten. Neue Ausführungen 0. | entfällt |

Beide lokalen Veröffentlichungskanäle konnten auf frischen simulierten Runnern fortgesetzt werden. Für den Verzeichnislinktest standen weder eine installierte WSL-Umgebung noch Docker oder Podman im Suchpfad zur Verfügung. Die Einzelzeiten sind in `python-final.json`, `endstand.json` und `abschluss.json` im genannten Build-Ordner erfasst.

## Reproduktion

Mit dem vorhandenen Python 3.12 im Projektstamm ausführen. Für jeden Lauf einen neuen Unterordner in `build/` wählen.

```powershell
.\build\phase09f\python312\python.exe scripts/check_github_provenance.py --out build/phase09g/herkunft-live --existing-git-credential
.\build\phase09f\python312\python.exe scripts/check_github_provenance.py --out build/phase09g/herkunft-replay --replay build/phase09g/herkunft-live
```

Der optionale Parameter `--archive` vergleicht eine separat verwahrte ZIP-Datei mit den Live-Metadaten. `--replay` liest gespeicherte Antworten und ZIP ohne Netzverbindung. Das Replay belegt die Reproduzierbarkeit der Auswertung. Der heutige Zugriffs- und Aufbewahrungsstatus muss live geprüft werden. Der Leser sendet ausschließlich GET, beschränkt Antwortgrößen und Wiederholungen und überträgt das API-Zugangsmerkmal ausschließlich an die GitHub-API. Downloadweiterleitungen erhalten es nicht. Joblogs werden nur auf Testausgabe und Uploadbelege ausgewertet. Für die ausgewählte Referenz ist das erwartete Berichtsinventar geschlossen. Ein anderer Workflowstand oder eine neue Artefaktart erfordert eine separat geprüfte Auswahl.

## Lokale Ergebnisse vom 14. Dezember 2026

| Prüfung | Ergebnis | Dauer |
|---|---|---:|
| Python 3.12.10, abschließende Vollregression | 262 bestanden, null Fehler, null übersprungen. Alle bisherigen 232 Testnamen enthalten. | 248,330 s |
| 29 Offline-GitHub-Gegenproben innerhalb der Regression | Referenzmetadaten, falsche Identitäten, Workflowbytes, Commit, Versuch, Jobschritte, Digest, Aufbewahrung, ZIP-Inventar, Download und begrenzte Wiederholungen geprüft | 0,039 s summierte Methodenzeit |
| Windows-Umbenennung innerhalb der Regression | WinError 5 genau beim letzten Umbenennen injiziert. Alter Site-Bestand einschließlich aller Dateiprüfsummen intakt. Annahmekopf erhalten. Drei reale erneute Bereitstellungen derselben angenommenen Generation erfolgreich. Kein spontaner WinError 5 in diesen drei Versuchen. | 11,247 s |
| Acht lokale JVM-Suiten auf dem Host | 88 bestanden, eine betriebssystembedingte Überspringung, null Fehler. Endgültige Ausführung mit Offline-Gradle. | 36,707 s Prozess, Gradle 34 s |
| Lokaler Ende-zu-Ende-Fall innerhalb der JVM-Suiten | Synthetischer Monitorlauf bis zur App-Bestätigung und erneutem Offline-Öffnen | 13,499 s |
| Lesender Live-Durchgang und Offline-Replay | Beide `REPORT_VERIFIED`; separater Vergleich des extern archivierten ZIP erfolgreich | 16,625 s und 0,015 s |
| Bereits existierende GitHub-Läufe | Automatischer Lauf 49212196934 und manueller Referenzlauf 49355191308 | 113 s und 56 s |

Der vorherige vollständige lokale Durchgang hatte 260 bestandene Python-Tests in 247,408 s sowie 88 bestandene JVM-Tests und dieselbe Überspringung in 41,433 s Prozesslaufzeit. Zwei zusätzliche Gegenproben kontrollieren jetzt Ablaufdatum und Beobachtungszeit auch bei widersprüchlichem Verfügbarkeitsflag. Der erste Live-Abruf dauerte 10,437 s. Der Windows-Test für symbolische Verzeichnislinks bleibt offen. WSL war nicht installiert, Docker und Podman waren nicht auf dem Suchpfad. Die spontane Ursache des früheren WinError 5 ist weiterhin unbestimmt.

Die lokalen Nachweise unter `build/phase09g/` enthalten die Dateien `teil4-python-final.json`, `teil4-testvergleich-final.json`, `teil4-jvm-final.json`, die Ergebnisse in `teil4-verifiziert/` und das separat ausgeführte `teil4-replay/result.json`. Python- und JVM-Dateien enthalten auch die Einzelzeiten. Der bisherige lokale Projektstand mit acht geänderten und zwölf unversionierten Dateien blieb erhalten. Sechs Dateien kamen hinzu. Teil 4 ergänzte außerdem den vorhandenen Infrastrukturtest, den Testplan, die Actions-Dokumentation und den Fahrplan.

## Quellbestand und Betriebsbefund

Alle 96 versionierten Inventarpfade der beiden Live-Git-Bäume stimmen in Objekt-ID und Dateimodus überein. 95 Dateien liegen auf master unter `automation/rockharz-09f/`, der Workflow im regulären Workflowverzeichnis. Im Monitorunterbaum gab es keine zusätzlichen Dateien. Der Arbeitsbaum unterscheidet sich vom Git-Stand. Bei 18 Python-Dateien sind es ausschließlich Zeilenenden. Sieben JSON-Schemas bleiben für strikte Bytevergleiche abweichend. Zu den neun in Teil 3 gezählten neuen oder fachlich veränderten Python-Pfaden kommen die drei Leser- und Prüferskripte aus Teil 4 hinzu. Die Rohprüfsumme des Windows-Workflows lautet `83524e4518f0b67ad73c7402f144c1481ad2c850b67bc17b63cc1cd65f718bd0`. Der Vergleich verändert keine Dateien. Die Zuordnung zum Git-Blob allein misst weder Python-Importpfade noch die vor und nach dem Lauf tatsächlich vorhandenen Bytes.

Bei der Abfrage am 14.12.2026 um 22:00:58 MEZ waren seit der Aktivierung am Vortag um 13:45:49 MEZ 32 Starttermine fällig. GitHub meldete einen automatischen Lauf, gestartet um 05:25:30 und erfolgreich beendet um 05:27:23 MEZ. Sein Prüfbericht enthielt damals drei offene Hinweise, 50 beobachtete Bands und keine Programmänderungen. Die manuelle Ausführung am Abend verarbeitete die drei geprüften Entscheidungen. Issue #1 war offen und gesperrt, hatte null Kommentare und ließ sich einschließlich Index-, Block- und Dateiprüfsummen in ein frisches lokales Verzeichnis wiederherstellen. Der letzte dokumentierte Änderungszeitpunkt war 18:03:19 UTC. Ein Abstand zwischen automatischen Läufen lässt sich erst nach einem zweiten Start bestimmen. Fehlende Lauf-IDs haben keinen Jobstatus. [Automatischer Lauf](https://github.com/Schibby0815/RHZ2026-Band-Planer/actions/runs/49212196934) · [Zustands-Issue](https://github.com/Schibby0815/RHZ2026-Band-Planer/issues/1)

## Teil 5 zur gemeinsamen Entscheidung

Vor der Auswahl eines privaten Referenzrepositorys den vorhandenen Tarif bestätigen. GitHub Free unterstützt Branchschutz in öffentlichen Repositories. Für geschützte private Branches nennt GitHub Pro, Team oder Enterprise. GitHub-eigene Artefaktattestierungen stehen bei Free, Pro und Team für öffentliche Repositories zur Verfügung, bei privaten erst mit Enterprise Cloud. Für einen kostenfreien ersten Versuch kommt daher eine öffentliche Attestierung eines ausschließlich synthetischen Testartefakts bei separat gesicherten privaten Objektbytes in Betracht. Fehlt im bestehenden Tarif der erforderliche Schutz des privaten Kanalzeigers, muss die unabhängige Referenz in einem bereits verfügbaren getrennten Vertrauensdienst liegen oder der Versuch lokal bleiben. Die genaue Kontodeckung wurde nicht abgefragt. [Verfügbarkeit des Branchschutzes](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-protected-branches/about-protected-branches) · [Verfügbarkeit und Rechte für Attestierungen](https://docs.github.com/en/actions/how-tos/secure-your-work/use-artifact-attestations/use-artifact-attestations)

1. **Testumfang und Herkunft.** Einen ausschließlich manuell startbaren, isolierten Versuch mit festgelegtem Commit und synthetischer Änderung freigeben. Getrennte Runner A und B, eigener Test-Namensraum, eigene Schlüssel und Sequenzen. Das Auslesen echter Festivaldaten bleibt vom synthetischen Kandidaten getrennt. Den geprüften Checkout, rekursiven Monitorbaum, relevante Abhängigkeiten, unveränderte Arbeitsbytes vor und nach Ausführung, verwendeten Python-Interpreter und tatsächlich importierte lokale Module erfassen. Vorher und nachher dieselben geprüften Pfade und einen sauberen Importpfad erzwingen. Bericht, Entscheidung, Kandidateninventar und Paketdigest als gemeinsam gebundenen Prüfgegenstand exportieren. Der unabhängige Prüfer muss den attestierten Gegenstand mit den geladenen Bytes und der vorab festgelegten Repository-, Workflow- und Ref-Policy vergleichen. Lauf-ID und Versuch mit einem unabhängigen API-Abruf bestätigen. Öffentliche Attestierungen können im öffentlichen Transparenzprotokoll sichtbar werden. Für den Versuch ausschließlich unbedenkliche Testdaten und Digests vorsehen. [GitHub-Artefaktattestierungen](https://docs.github.com/en/actions/concepts/security/artifact-attestations)
2. **Rechte.** Der Verifizierer benötigt Repository-Metadaten, `contents: read`, `actions: read` und für die Betriebsprüfung `issues: read`. Ein späterer separater Attestierungsjob benötigt für GitHub-Attestierungen `id-token: write` und `attestations: write`. Dem Prüfer keine Schreibrechte erteilen. Pro Dienst eine getrennte, auf den privaten Zielspeicher begrenzte Identität festlegen. Der Objektschreiber darf den Kanalzeiger nicht setzen. Der Referenzdienst darf ausschließlich den erwarteten Kopf bedingt durch einen neuen Kopf ersetzen. GitHub-Berechtigungen gelten teils repositoryweit. Wo ein Schreibrecht breiter als ein Ref ist, getrennte private Repositories bzw. getrennte Dienste und Schutzregeln wählen. Betreiberfreigabe für Identitäten, geschützte Umgebung, Regeln gegen Force-Push, Löschen und Bypass vor dem ersten Schreibversuch. [GitHub-Sicherheitsempfehlungen](https://docs.github.com/en/actions/reference/security/secure-use)
3. **Speicher und Wiederherstellung.** Privater inhaltsadressierter Speicher für unveränderliche Bytes, getrennt administrierter Ref-Dienst für Kanal, Sequenz, Vorgänger, Index- und Checkpointdigest. Objektbytes zuerst schreiben und zurücklesen. Anschließend den Ref nur bei unverändertem Vorgänger fortschreiben. Einen von beiden Diensten unabhängig verwahrten signierten Kopfbeleg pro angenommener Sequenz sowie eine getrennte, wiederherstellbare Objektkopie sichern. Bei Verlust beider Dienste mit dem jüngsten unabhängigen Beleg wiederherstellen und alle Digests prüfen. Fehlt dieser Beleg, bleibt der Kanal gesperrt. Betreiber müssen Verwahrung, Offline-Kopie, Zugriffsrollen und Wiederherstellungsverantwortlichen festlegen.
4. **Schlüssel.** Signier-, Freigabe- und Checkpointrollen beider Kanäle trennen. Im Pilot nur Wegwerfschlüssel. Vor einem späteren echten Betrieb Schlüsselkennung, Vertrauensanker, Verwahrung, Widerruf, Übergangssequenz und konsistente Verifikation alter Pakete festlegen. Rotation mit überlappender Vertrauensphase auf beiden Runnern prüfen. Ein kompromittierter alter Schlüssel darf keinen jüngeren Kanalstand überschreiben.
5. **Aufbewahrung und Kosten.** Der aktuelle Workflow verwendet sieben Tage für Berichtsartefakte. Das Referenz-ZIP belegt 5.039 Bytes. Bei identischer Größe und 168 stündlichen Berichten entspräche das 846.552 Bytes je Siebentagefenster. Der lokale synthetische Paketindex aus Teil 3 enthält 8.680.053 Bytes Nutzdaten, davon 8.240.574 Bytes Bilder. Als Untergrenze je unabhängigem Vollbackup die eindeutigen Objektbytes plus Register, Signaturen, Berichte und Schlüsselbelege ansetzen. Unveränderte Medien lassen sich im privaten Objektspeicher über ihre Inhaltsadresse wiederverwenden. Vor Freigabe tatsächliches Volumen einschließlich Zweitkopie, Wachstum, freie Speicherquote, Tarif, Schutzregel-Verfügbarkeit und wirksames Ausgabenlimit prüfen. Standardrunner öffentlicher Repositories sind laut GitHub kostenlos. Private Runnerzeit, Speicherüberschreitungen und größere Runner können Kosten verursachen. Ohne bestätigte Deckung im bestehenden Kontingent bleibt der Pilot lokal. [GitHub-Abrechnung](https://docs.github.com/en/billing/concepts/product-billing/github-actions)
6. **Abnahmereihenfolge.** Erst die oben genannten Freigaben einholen. Danach auf Runner A ausschließlich den synthetischen Kandidaten verarbeiten, auf Runner B aus dem privaten Bestand wiederherstellen und Quellmessung sowie Attestierung unabhängig verifizieren. Alten Kopf, vertauschten Kanal, falschen Versuch und fehlende Objekte als Gegenproben einsetzen. Nachweis der Wiederherstellung und Entscheidung über einen Folgeversuch dokumentieren. Eine Pages-Freischaltung bleibt Phase 10 vorbehalten, die finale Veröffentlichung Phase 11.

Die vorhandenen Gerätebefunde, der Favoriten-Testablauf und die Betriebsprüfung echter Spielzeiten und Autogrammstunden bleiben im [Testplan](TESTPLAN.md) und im [Entwicklungsfahrplan](ENTWICKLUNGSFAHRPLAN.md) geführt.
