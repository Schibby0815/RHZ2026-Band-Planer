# Phase 09F – Prüfbericht und aktueller Übergabestand

## Abschlusskontrolle am 14. Dezember 2026

**Sicherung und Funktionstest.** Der [Entwicklungscommit f868fb9](https://github.com/Schibby0815/RHZ2026-Band-Planer/commit/f868fb997a27555a2ef8f807eb0844e730432201) sichert alle 32 vorgesehenen Dateien. Im [master-Commit ddbca29](https://github.com/Schibby0815/RHZ2026-Band-Planer/commit/ddbca294759faf64491fa4784b68ddbe5de037c5) änderten sich ausschließlich 20 Monitor- und Testdateien. Für alle 96 Inventarpfade stimmen Git-Objekt-ID, Dateimodus und SHA-256 überein. Für 46 Dateien bestätigte sich die erwartete CRLF/LF-Normalisierung. App-Baum, Workflow, Keepalive und sämtliche Festivaldaten blieben unverändert.

Die lokale Regression unter Python 3.12.10 ergab 196/196 in 121,216 s und die isolierte Wiederholung 167/167 in 109,079 s. Keine Fehler oder Überspringungen. Der manuelle Lauf auf master dauerte 56 s, darin 167 Tests in 31,316 s. Alle sechs Quellen lieferten HTTP 200. Für 2027 wurden 50 Künstler und 50 Tageszuordnungen bestätigt. Der Bericht meldete `NO_CHANGES`, null offene Bandwellen und keinen Paketkandidaten. [Manueller Funktionstest 49355191308](https://github.com/Schibby0815/RHZ2026-Band-Planer/actions/runs/49355191308).

Issue #1 bewahrte alle drei V1-IDs und ihre Ersterfassung. Jeder V2-Nachfolger hat genau einen genehmigten Entscheidungswechsel. Vorheriger und neuer Index sowie sämtliche Blöcke wurden separat nachgerechnet. Das einzige Artefakt 16791733540 (5.039 Byte) enthält den JSON- und den Markdown-Bericht. Sein SHA-256 `41d77432d1ee074150daeae7ae7452a06e73215c7509dbdd703384e89f3f6b04` stimmt mit GitHub und Jobprotokoll überein. Um 19:05:44 Uhr MEZ war für 29 verstrichene Solltermine weiterhin genau ein automatischer Monitorlauf sichtbar.

Die unabhängige redaktionelle Abnahme umfasst 196 Python-Tests, 167 isolierte Tests, 166 Vergleichsszenarien, 27 zusätzliche Registerprüfungen und 96 geprüfte Inventardateien. Die V2-Fassungen der Artikel 81963, 84272 und 85016 sind freigegeben. Ihre 29, 10 und 11 Künstler decken alle 50 Zuordnungen ab. Inhaltlich geänderte Fassungen erhalten einen neuen Prüfauftrag.

Der erste automatische Monitorlauf auf `master` wurde am 14.12.2026 unabhängig abgenommen. Er lief von 05:25:30 bis 05:27:23 Uhr MEZ. 58 Tests bestanden, sechs Quellen antworteten, alle 50 Künstler wurden erkannt. Es gab keine Programmänderung, neue Beobachtung oder Paketerzeugung. Berichtsarchiv und Checkpoint in Issue #1 wurden unabhängig verifiziert. [Zeitplanlauf 49212196934](https://github.com/Schibby0815/RHZ2026-Band-Planer/actions/runs/49212196934).

Bei der unabhängigen Kontrolle um 17:04 Uhr MEZ war für 27 fällige Termine ein automatischer Lauf sichtbar. Auch die erneute Abfrage nach 18:51 Uhr MEZ ergab nur diesen Lauf. Ein Abstand zwischen automatischen Ausführungen lässt sich erst mit einem zweiten Start bestimmen. Weitere Startzeiten, neue Autogrammstunden und die tatsächlichen Spielzeiten nach Veröffentlichung der Running Order sind im Betrieb zu prüfen.

Der automatische Lauf nutzte die frühere Fassung auf `f42944e`. Für die aktuelle Fassung werden der manuelle Funktionslauf, Zustand vor und nach der Migration, Git-Inventar und SHA-256 des heruntergeladenen Berichts separat im lokalen Abschlussverzeichnis `build/phase09f/abschluss-20261214/` belegt. [Redaktionelle Prüfung](PHASE_09F_REDAKTION_FREIGABE.md).

## Historischer Prüfstand vor der GitHub-Einrichtung

Die folgenden Messungen und Live-Berichte dokumentieren den damaligen Stand ab `62c30fa`. Unter Python 3.12.14 bestätigte die unabhängige Nachprüfung 87 von 87 Tests, davon 58 im isolierten Bestand, sowie 25 weitere Szenarien und alle 87 damaligen Übernahmedateien. Zwei Live-Läufe erkannten 50 Bands und drei offene Prüfaufträge. Die darauf folgende GitHub-Einrichtung ist inzwischen erfolgt; diese historische Darstellung ist kein erneuter Einrichtungsauftrag.

## Korrekturen nach der unabhängigen Funktionsprüfung

Die externe Prüfung vom 13. Dezember 2026 bestätigte den damaligen Bestand von 75 bzw. 46 Tests unter Python 3.12.14. Drei Funktionsfehler ließen sich mit ihren lokalen Testdaten reproduzieren. Bericht, Testskript und Beleg-JSON wurden lesend ausgewertet. Das Skript lief als Kopie im Build-Verzeichnis.

| Befund | Korrektur und dauerhafte Gegenprobe |
| --- | --- |
| Ein Datum ohne Jahr oder ein ungültiges Datum ließ den vorherigen Tag aktiv. | Running Order, Autogrammstunden und Tagesaufteilung teilen sich die Tagesgrenzenerkennung. Ein vollständiges Datum bzw. ein eindeutiger Programmkontext belegt das Jahr für eine Kurzform. Kalenderdatum und Wochentag werden abgeglichen. Der Bühnenkontext endet an der Abschnittsgrenze. Ein ungültiger Tag bricht die Verarbeitung vor einem Paketkandidaten ab. 06:00-Uhr-Grenze und Kalenderdatum bei Auftritten nach Mitternacht sind separat geprüft. |
| Anhangprüfung fehlte bei Autogrammen und bei einer teilweise lesbaren Running Order. | Beide Quellentypen werden zusätzlich zu ihren Textterminen auf Programmdateien geprüft. Ausgabejahr aus Dateiname, Linktext und Abschnitt, eindeutige historische Dateien, Vorschaubilder und typische dekorative Medien sind mit Fixtures abgedeckt. Identische Verweise bleiben beim Ändern der umgebenden Seite derselbe Auftrag. |
| Paket mit einer Ablehnung sperrte die Recherche aller neuen Bands. | Die Auswahl erfolgt je Band und Änderungs-ID. Im unabhängigen Fall bleibt das Paket gesperrt. Ausschließlich die zweite Testband erhält einen Recherchevorschlag. Wiederholung, Erhalt bereits recherchierter Identitäten und begrenzte Wiederholungen bei Netzfehlern sind geprüft. |

Der öffentliche Issue-Checkpoint verwendet einen auf zulässige Felder begrenzten Datensatz. Persönliche Prüflisten, Review-Notizen, rohe Quelltexte, Bildbytes und Fehlerfreitexte werden vor jeder Übertragung ausgefiltert. Lokale API-Simulationen prüfen Integrität, Veröffentlichungsreihenfolge, Wiederanlauf nach fehlgeschlagenem Indexwechsel, Wiederverwendung von Datenblöcken, fehlende Berechtigungen und die Obergrenze von 1.500 Kommentaren. Die langfristige öffentliche Zusammenfassung enthält überprüfbare Katalogreferenzen und Medienfingerprints. Vollständige Recherchetexte sind im lokalen Ergebnis bzw. im befristeten Laufartefakt einsehbar. [Einrichtung, Feldumfang und Prüfplan](GITHUB_ACTIONS_EINRICHTUNG.md)

## Ergebnis am offiziellen Datenbestand

Der isolierte Übernahmebaum wurde am 13. Dezember um 11:51:31 UTC gegen die Veranstalterquellen ausgeführt, die Wiederholung um 11:51:52 UTC. Beide Läufe meldeten `NO_CHANGES` beim Vergleich der Programmdaten für 2027, Datenversion 1. Die Bandseite und die Tagesaufteilung enthalten je 50 Einträge. Das Festival-ABC nennt den 7. bis 10. Juli 2027. Die geprüften Quellen lieferten keine auswertbaren Spielzeiten oder Bühnen für 2027. Die Autogrammseite trägt die Ausgabe 2026. Es gab keinen relevanten aktuellen Dokumentanhang für einen Live-HEAD-Vergleich. Der Nachweis eines URL-gleichen Austauschs mit geänderter HTTP-Kennung stammt aus den Simulationen. Die konkrete Schreibvariante „IGELS VS. SHARK“ blieb derselben Band-ID zugeordnet.

Sechs Hinweise im Bericht umfassen drei offene Prüfaufträge zu Veranstaltertexten über die Bandwellen. Die anderen Hinweise betreffen Running Order, historische Autogrammdaten und die Schreibvariante. Der erste Lauf registrierte drei neue Beobachtungen, die Wiederholung null. Es gab keinen neuen offiziellen Banddatensatz, keine festgestellte Absage, keine neue Bildrecherche und keinen Live-Paketkandidaten. Das Quelleninventar enthält HTTP-Status und MIME-Typen sowie 100 RSS-Einträge. [Quellen, URLs und Auswertbarkeit](DATENQUELLEN_ROCKHARZ.md)

Lokale Belege, relativ zum Projektverzeichnis:

- `build/phase09f/korrektur-final-live1/change_report.md` und `change_report.json`
- `build/phase09f/korrektur-final-live1/source_inventory.json`
- `build/phase09f/korrektur-final-live2/change_report.json`
- `build/phase09f/nur-testdaten/change_report.json` und `candidate_package/` für das simulierte Änderungsbeispiel
- `build/phase09f/korrektur-final/` als isolierter, geprüfter Übernahmebaum mit 87 Dateien
- `build/phase09f/korrektur-belege/belege-rockharz-09f.json` mit 25 unabhängigen Simulationen und dem abschließenden Bytevergleich der Ausgangsdaten

## Erkennung, Datenhaltung und Schutz

| Beobachtung | Verhalten |
| --- | --- |
| Neue oder wiederkehrende Band | Eindeutige Identität und Festivalzuordnung aus Bandliste, expliziter Ankündigung oder Programm. Erneute Nennung behält die bestehende ID. |
| Schreibweise oder Namensänderung | Normalisierung und belegte Aliase erhalten stabile IDs. Eine explizite Umbenennung erzeugt einen redaktionellen Hinweis mit altem und neuem Namen. Unsichere Treffer und mehrere mögliche Identitäten werden zur Prüfung zurückgestellt. Dauerhafte neue Aliase bedürfen der redaktionellen Pflege des Identitätsregisters. |
| Datum, Uhrzeit und Bühne | Erste Veröffentlichung und Änderung werden mit Alt-/Neuwert ausgewiesen. Programmdaten unterstützen Text, Tabellen und passend strukturierte MusicEvent-Daten. Der Festivaltag wechselt um 06:00 Uhr Ortszeit. |
| Autogrammstunden | Neue Termine, Verschiebungen und ausdrücklich belegte Absagen werden getrennt verarbeitet. Fehlende Endzeiten bleiben offen. |
| Absage oder Ersatz | Explizite Meldung und eindeutige Identität erforderlich. Eine verschwundene Nennung allein erhält den bisherigen Eintrag. Ein Ersatz übernimmt einen Slot nur mit eigenem Beleg. |
| Neues Jahr | Eine eindeutig datierte neue Bandübersicht kann einen Jahreskandidaten erzeugen. Ein früherer Termin-Hinweis für ein Folgejahr erzeugt einen Prüfauftrag. Archivdaten bleiben erhalten. |
| Mehrdeutiges oder widersprüchliches Material | Je nach Befund Rückfrage im Bericht oder Fehlerabbruch mit erhaltener Baseline. Dies gilt auch für fehlgeschlagene Teilabrufe. Eine Grafik oder PDF wird mit Link zur manuellen Auswertung vorgelegt. |
| Bandprofil, Spotify und Bild | Die bestehende Recherche arbeitet für neu erkannte Bands und Ersatzbands. Herkunft, Länderkennung, Gründungsjahr, Genre, Beschreibung, Trivia, Website, Spotify-Nachweis oder Suchfallback sowie Bildquellen, Urheber und Lizenz werden als Vorschläge mit Quellen und offenen Fragen gespeichert. Jeder fertige Vorschlag wird einzeln gesichert. Ein Recherchefehler wird getrennt vom offiziellen Programmbefund protokolliert. Die zwölf Bildablehnungen und 33 offenen Rechteklärungen behalten ihren Status. |

Die freigegebene Baseline wird mit Jahresprüfsumme identifiziert, die letzte Veröffentlichung mit ihrem veröffentlichten Zeitstempel. Ein erfolgreicher Quellensnapshot, letzte Fehlprüfung, Beobachtungen mit Erstsichtung und aktuellem Vorkommen sowie Recherchevorschläge werden unabhängig von den temporären Artefakten gespeichert. Das Archiv der redaktionellen Entscheidungen liegt versioniert in `editorial.json`. Ein Prüfbericht kann deshalb gleichzeitig null neue Programmänderungen und offene redaktionelle Entscheidungen enthalten.

Im späteren GitHub-Betrieb liest jeder neue Runner dasselbe gesperrte Zustands-Issue. Der Index wird nach dem Schreiben der geprüften Blöcke gewechselt. Die Einrichtung sieht einen einzigen schreibenden Workflow mit gemeinsamer Concurrency-Gruppe vor. Fremde Kommentare, beschädigte Blöcke, fehlende vorherige Dateien und zwischenzeitlich geänderte Indizes führen zum Abbruch. Große Datenblöcke sind auf 256 × 36.000 Byte je Wert und der Index auf 65.000 Zeichen begrenzt. Ein manuell gelöschtes Issue muss wiederhergestellt werden. [Einrichtung und Wiederanlauf](GITHUB_ACTIONS_EINRICHTUNG.md)

## Historische automatisierte Nachweise vor der GitHub-Einrichtung

| Prüfung | Lokales Ergebnis |
| --- | --- |
| Vollständige Python-Regression, CPython 3.12.10 unter Windows | 87 Tests bestanden, 0 Fehler, 0 übersprungen, 46,546 s. Alle bisherigen 75 und zwölf neue Tests. |
| Workflow-Testauswahl ausschließlich aus den 87 Übernahmedateien, CPython 3.12.10 | 58 Tests bestanden, 0 Fehler, 0 übersprungen, 36,233 s. Teilmenge der 87 Tests. Der Interpreter lief mit -I -B. |
| Vollständiger offizieller Abruf mit zusätzlichem Quelleninventar | Exitcode 0, 9,061 s |
| Reguläre Wiederholung mit vorhandenem Zustand | Exitcode 0, 4,855 s |
| Lokales Änderungsbeispiel mit dem eingecheckten Testdatenbestand | 11 Programmänderungen, unveröffentlichter Kandidat v2. Paket- und Baselineschutz erfolgreich, 49 Datei-Prüfsummen, 42 unverändert wiederverwendete Mediendateien. |
| 25 unabhängige Simulationen aus der externen Skriptkopie | Alle 25 im isolierten Lieferbaum ausgeführt. Arch Enemy im zweiten Tagesabschnitt am 8. Juli. Der 32. Juli erzeugt einen Fehler und keinen Kandidaten. Gemischte Programme behalten lesbare Termine und liefern den Anhang zur Prüfung. Bei Ablehnung der ersten Testband wurde die zweite recherchiert. Die Ausgangsdaten blieben bytegleich. |
| Übernahmeinventar | 87 einzeln per SHA-256 verglichene Kopien. Der übrige Android-Entwicklungsbaum wird auf dem Standardbranch nicht benötigt. |

Die Testfälle enthalten unter anderem eine vollständige Running Order, eine Verschiebung um zehn Minuten, Bühnenwechsel, Mitternacht, Absage und Ersatz, Mehrfachauftritte, zwei neue Bands mit Recherche, zunächst fehlende Quellen, nachträglich wiederhergestellte Nachrichtenanschlüsse, abgelehnte Entscheidungen und einen vollständig frischen Runner. Die GitHub-Zustandsverwaltung wurde mit lokalen API-Antworten geprüft. Der Simulator deckt Wiederholung, Konflikte, beschädigte Daten und einen unterbrochenen Schreibvorgang ab. Eine zwischenzeitlich entdeckte Referenz auf eine veraltete Vorschlagsliste wurde korrigiert. Der Wiederholungstest prüft jetzt beide Vorschläge und die Anzahl der externen Abfragen.

## Betriebsgrenzen und Ressourcen

- Abrufe erfolgen auf erlaubten HTTPS-Zielen mit robots.txt-Prüfung, begrenzter Antwortgröße, Zeitlimits und begrenzten Wiederholungen. Regulär werden 40 aktuelle Beiträge gelesen. Bei Bedarf werden bis zu fünf Nachrichtenseiten zum letzten bekannten Beitrag verfolgt. Eine größere Lücke benötigt redaktionelle Prüfung.
- Freitext, unklare Bühnen, nicht eindeutig jahrgangsgebundene Meldungen, geänderte Seitenstrukturen und nicht lesbare Anhänge erfordern weiterhin Menschen. Die HTML-Auswertung deckt beobachtete und getestete Muster ab. Neue Veranstalterformate müssen mit neuen Fixtures belegt werden. Relevante Anhänge werden per HEAD auf geänderte Versionskennungen geprüft. Ein Austausch bei identischer URL und unveränderten oder fehlenden HTTP-Kennungen bleibt ohne zusätzlichen Inhaltsvergleich unentdeckt. Bis zu zwölf verschiedene aktuelle Anhang-URLs werden je Lauf geprüft.
- Strukturierte MusicEvent-Zeiten benötigen einen geeigneten Band- und Bühnenbeleg. Der Parser akzeptiert als strukturierte Ortszeit ausdrücklich bestätigte Sommertermine mit Offset +02:00. Die reale 2027er Running Order lässt sich erst nach ihrer Veröffentlichung gegen diesen Parser prüfen.
- Der lokale Richtwert beträgt rund 41,1 Sekunden je gewöhnlichem Lauf für Workflow-Tests und Quellenvergleich. 720 Läufe in 30 Tagen entsprechen rund 8,2 Stunden reiner Laufzeit. Hinzu kommen Checkout, Runnerstart, GitHub-API und Artefaktübertragung. Neue Bands erhalten auf dem Linux-Runner bis zu 120 Sekunden ergänzende Recherche pro Lauf. Der Job ist auf zwölf Minuten begrenzt. Der reale GitHub-Verbrauch wird bei der Aktivierung gemessen. Standard-Runner öffentlicher Repositorys fallen unter GitHubs kostenfreie Nutzung. [GitHub-Abrechnung](https://docs.github.com/en/billing/concepts/product-billing/github-actions)
- Kandidaten werden vollständig validiert. Ein identischer weiter offener Kandidat erzeugt im Zeitplan kein zweites Medienartefakt. Ein manueller Lauf kann ihn erneut bereitstellen. Produktive Signierung und bestätigte Übernahme in die normale App gehören zum gesonderten 09G-Auftrag.

## Historische Freigabepunkte der Ersteinrichtung

Diese Schritte wurden bis einschließlich der manuellen GitHub-Abnahme und Aktivierung bereits durchgeführt. Offen bleibt der echte Zeitplannachweis. Für den neuen lokalen Korrekturstand gilt der aktuelle Nachprüfungsplan im verlinkten Korrekturbericht; Issue #1 nicht neu initialisieren.

Der bei der Prüfung von GitHub gemeldete Standardbranch war `master` bei `db9f600f240152d14e3bc34bfb6b6770ee74e90f`. Sein Keepalive-Blob hatte die Git-Objekt-ID `41aa0eea2badd34419dbdce683d63aa14e333891`. Für die Aktivierung den dann aktuellen Standardbranch erneut prüfen.

1. Unabhängige Kontrolle einschließlich erneuter Quellensichtung und Wiederholung der Tests. [Prüfplan](TESTPLAN.md)
2. Ausschließlich das angegebene Inventar übernehmen. Nur der Workflow liegt im Workflowverzeichnis, die übrigen 86 Dateien liegen unter `automation/rockharz-09f/`. [Vollständige Dateiliste](phase09f-master-files.txt)
3. Nach separater Sicherungsfreigabe und gezielter Übernahme den Keepalive vergleichen und den gesperrten Zustandsspeicher konfigurieren. Zwei manuelle Actions-Läufe mit demselben Issue prüfen, dann stündlich aktivieren und einen echten Zeitplanlauf nachweisen. Lauf-IDs, Berichte, Paketstatus und unveränderten Keepalive dokumentieren. [Aktivierungsablauf](GITHUB_ACTIONS_EINRICHTUNG.md)
4. 09G, die gemeinsame Oberflächenüberarbeitung und „Mein Festival“ bleiben im Fahrplan. [Weitere Entwicklung](ENTWICKLUNGSFAHRPLAN.md)
