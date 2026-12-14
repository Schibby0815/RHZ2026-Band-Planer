# Phase 09F – erster technischer redaktioneller Korrekturlauf vom 13.12.2026

> Historischer Prüfstand des ersten Korrekturlaufs (137/108 Tests, 91 Dateien). Die unabhängige Nachprüfung fand weitere Fehler. Maßgeblich für den aktuellen lokalen Stand sind der [zweite Korrekturbericht](PHASE_09F_KORREKTUR_ZWEI.md) und das aktualisierte Inventar. Insbesondere gelten die früheren Aussagen über ausschließlich 20 ältere Artikel je Lauf und den getesteten direkten Skriptaufruf nicht als Nachweis des jetzt geforderten Verhaltens.

## Ergebnis und abgegrenzter Arbeitsstand

Lokal fertiggestellt, automatisiert geprüft und zur unabhängigen Nachprüfung vorbereitet. Keine abschließende Abnahme von 09F, keine GitHub-Änderung, keine produktive redaktionelle Entscheidung.

Ausgangsbranch: `feature/festival-years-dynamic-data`, Commit `5c8286b1d064ed9ac088de7dec3b50a43409ec9e`. Der anfängliche Arbeitsbaum war einschließlich unversionierter Dateien sauber. Dieser Commit bleibt unverändert. App-Version unverändert `1.4.0-alpha.14` (28).

Einmalige paginierte repositoryweite GitHub-Abfrage mit Ereignis `schedule`: **13.12.2026, 19:23:43.7271519 UTC / 20:23:43.7271519 Europe/Berlin**, null Läufe. Standardbranch `master`, Commit `f42944e6033d178230e931a69af596faf851c7ac`. Keine Warteschleife und kein ausgelöster Workflow. Das ist eine zeitpunktbezogene Beobachtung, keine Aussage über spätere Stunden. [Lokaler Ausgangsnachweis](../build/phase09f/korrektur-redaktion-20261213/ausgangszustand.json)

Bereits unabhängig bestätigte Vorgeschichte: gezielte master-Übernahme `6c40f67`, erfolgreiche manuelle Läufe `49108917823` und `49109123684`, aktivierter Stundenbetrieb, unveränderter Keepalive und Entfernung der temporären Gegenprobe mit `f42944e`. Der echte automatische Monitorlauf bleibt ein eigener Abnahmepunkt.

Vollständig berücksichtigt wurden Fahrplan, Übergabe, die vorherige lokale redaktionelle Untersuchung sowie die unabhängigen Unterlagen `Nachpruefung.md`, `Simulationen.json`, `pruefung.py` und `Wiederholung.json`. Externe Unterlagen wurden nur gelesen. Die neuen Tests importieren den aktuellen Arbeitsstand; der frühere feste master-Export wird nicht wieder als zu prüfende Implementierung verwendet.

## Fehlerursachen und Verhalten nach der Korrektur

| Fall | Vorher | Jetzt und dauerhafter Nachweis |
|---|---|---|
| „Accept, Jinjer“, „Accept und Jinjer“, „Accept / Jinjer“ | Zusammengesetzte neue Band-ID möglich. | Bekannte vollständige Namen zuerst abgleichen, erst dann eindeutig trennen. Zwei vorhandene Identitäten, keine neue Band. |
| Komma, Schrägstrich, und, &, + im Künstlernamen | Trennzeichen konnten als Bestandteil einer Sammelband übernommen werden. | Bekannte vollständige Künstlernamen bleiben ungeteilt; mehrdeutige unbekannte Kombinationen erzeugen einen Prüfauftrag statt einer erfundenen Sammelidentität. |
| Mehrere Absätze, HTML-Listen, alternative Bestätigungsformulierungen | Nur einzelne Muster erkannt; Rest des Beitrags konnte ohne Hinweis entfallen. | Mehrere Bestätigungen und eingeführte Listen verarbeiten; nicht eindeutig zuordenbare Resttexte und Titelinhalte zusätzlich zur Prüfung melden. |
| Reale Amon-Amarth-Meldung vom 07.10.2026 | Festivaljahr nur aus Titel/Slug gesucht; 2027 im Text übergangen. | Eindeutigen ROCKHARZ-Jahreskontext im Text berücksichtigen. Veröffentlichungsjahr bleibt getrennt. Reale Meldung ergibt keine neue Band und keinen zusätzlichen Fehlalarm. |
| Widerspruch zwischen Titel/URL/Text | Relevante Meldung konnte still ignoriert werden. | NEWS_YEAR_REVIEW; keine automatische Übernahme aus der widersprüchlichen Meldung. Die tatsächliche Juli-Rückschau „ROCKHARZ 2026 liegt hinter uns“ ist kein zweites Ankündigungsjahr. |
| Gwar/Gwarx; Ørn/Orn | Kurzer Tippfehler konnte neue Band werden; kurze Normalisierung konnte Künstler zusammenlegen. | Einfüge-/Lösch-/Tauschfehler kurzer Namen nur als Identitätsvorschlag. Kurze gefaltete Schreibweisen benötigen einen Beleg. Exakte bekannte Identitäten bleiben stabil. |
| Alias kollidiert mit exaktem Künstlernamen | Expliziter Alias konnte eine andere vorhandene Identität übersteuern. | Vereinigung der exakten und Alias-Treffer vor Auswahl; Konflikt führt zur manuellen Prüfung. IGELS VS. SHARK bleibt nur bei konfliktfreier belegter Zuordnung ein Alias. |
| Umbenennung auf vorhandenen Künstler | Zweite vorhandene Band konnte verdeckt und fälschlich als fehlend gemeldet werden. | Beide Identitäten schützen; Umbenennung redaktionell zuordnen. Kein automatischer Identitätstausch. |
| Titeländerung bei gleichem Text | Alter Hinweis und frühere Entscheidung blieben gültig. | V2-Prüfsumme bindet Quelle, Festivaljahr, Überschrift, semantischen Text und verlinkte Ressourcen. Relevante Änderung eröffnet eine neue Version. |
| Rein formales HTML | Roher HTML-Hash konnte unnötige neue Hinweise erzeugen. | Semantische Normalisierung ignoriert Darstellungseigenschaften, Kommentare und reine Leerraumänderungen; inhaltliche Änderungen bleiben relevant. |
| APPROVED/REJECTED-Schlüssel fehlen später | Frühere Entscheidungen konnten still auf PENDING zurückfallen. | Verständlicher Fehler, kein Kandidat, letzter erfolgreicher Stand und Entscheidungshistorie bleiben erhalten. |
| proposalOnly-Entwurf | Empfehlungsdatei wurde als produktives Entscheidungsregister akzeptiert. | Jeder proposalOnly-Schlüssel, auch false, wird abgelehnt. Strikte Schema-, Typ-, Größen-, Schlüssel- und Dublettenprüfung. |
| Ältere korrigierte Beiträge außerhalb des jüngsten Feeds | Keine erneute Prüfung nach gefundenem letzten News-Eintrag. | Begrenztes Register relevanter WordPress-IDs, rotierender Include-Abruf von höchstens 20 Artikeln je Lauf. |
| Offene Hinweise außerhalb des 20er-Stapels | Bei zusätzlich reproduzierter 21er-Gegenprobe fiel ein nicht abgerufener Hinweis zeitweise aus dem offenen Bestand. | Letzte bekannte Artikelrevision weiterführen; alle 21 Hinweise bleiben offen, IDs und firstSeen unverändert. Bericht nennt retainedObservationIds ausdrücklich. |
| Bestätigte Ersatzband | Zusätzlich unberechtigter Hinweis auf verschwundene Vorgängerband. | Explizit bestätigte Ersatzbeziehung bei der Fehlend-Prüfung berücksichtigen. Widersprüche und unsichere Identitäten bleiben gesperrt. |
| Ähnliche Prüfhinweise mit unterschiedlichen Entscheidungen | Eine verkürzte Zuordnung im Bericht konnte den falschen Freigabestatus anzeigen. | Jede Statusanzeige ist an die vollständige observationId gebunden. Separate Regression mit zwei fehlenden Bands und nur einer Zustimmung. |
| Fehler nach teilweiser Zustandsbearbeitung | Bereits veränderte Felder hätten beim Fehlerbericht übernommen werden können. | Letzten erfolgreichen Zustand als vollständige Kopie zurücknehmen; nur tatsächliche Fehler-/Prüfmetadaten ergänzen. |

[Alle 51 unabhängigen Vorher-/Nachher-Fälle](../build/phase09f/korrektur-redaktion-20261213/codex-51-vorher-nachher.json) enthalten die ursprünglichen unabhängigen Ergebnisse und die tatsächlich gemessenen Ergebnisse des korrigierten Codes. Synthetische Künstlernamen und Programme sind ausdrücklich Testdaten.

## Entscheidungen, historische Hinweise und Migration

Das produktive `scripts/rockharz_checker/editorial.json` wurde nicht geändert. Die drei bisherigen Empfehlungen sind weiterhin unverbindlich.

Das Entscheidungsregister benötigt exakt `schemaVersion: 1` und `decisions`. Erlaubte Werte je gültiger Beobachtungs-ID sind APPROVED oder REJECTED. Entwürfe, zusätzliche Felder, doppelte JSON-Schlüssel, ungültige Typen/IDs, unlesbare oder übergroße Dateien werden vor Recherche und Kandidatenerzeugung zurückgewiesen. Bereits gespeicherte Entscheidungen müssen weiter enthalten sein. Eine Entscheidung darf ausdrücklich geändert werden; die alte und neue Entscheidung mit UTC-Zeitpunkt werden erhalten. Stilles Entfernen ist kein Verfahren zum Widerruf.

V1 band den Titel nicht. Deshalb kann eine alte Zustimmung keinen unverändert geprüften V2-Titel belegen. Beim ersten nachweislich zuordenbaren Übergang bleibt die alte Beobachtung samt Entscheidung erhalten. `supersedes`/`supersededBy` verknüpfen die Versionen; die bisherige Ersterfassung wird übernommen. Die neue V2-Version bleibt PENDING. Weitere inhaltliche Revisionen erhalten ihre tatsächliche neue Ersterfassung. Ein identischer Wiederholungslauf erzeugt keine weitere Beobachtung. Frühere Entscheidungen werden nie ungeprüft auf eine neue Artikelversion übertragen.

Bei den drei realen V1-Hinweisen entstehen in der Simulation drei alte historische plus drei aktuelle V2-Einträge; genau drei sind offen. Die ursprüngliche Ersterfassung bleibt bei der einmaligen Migration erhalten. Eine erneute tatsächliche Sichtung der dann aktuellen Artikel muss den gültigen V2-IDs vorausgehen.

Eine **abgelehnte redaktionelle Meldung** schließt diesen Hinweis. Sie ist weder eine Sperre aller darin genannten Künstler noch eine Sperre unabhängiger Änderungen. Eine **abgelehnte konkrete Datenänderung** sperrt weiterhin den gesamten Kandidaten. Andere Änderungen bleiben im Bericht und ihre unabhängige Profil-/Spotify-/Bildrecherche läuft weiter. Es gibt keine Teilfreigabe. APPROVED veröffentlicht und signiert kein Paket und erteilt keine Bildrechte.

## Zustandsspeicherung und ältere Artikel

Der öffentliche Zustand wird nur um numerische WordPress-IDs, Festivaljahr, SHA-256-Version/Quellenfingerprint, Prüfcursor, Hinweisverknüpfungen und begrenzte Entscheidungshistorie erweitert. Keine neuen Titel-/Text-/URL-Freitextfelder, persönlichen Unterlagen oder Bildbytes im Issue.

Maximal 200 Artikel und 32 Entscheidungswechsel je Beobachtung; beim Erreichen einer Grenze kontrollierter Abbruch mit erforderlicher Archivierung statt Löschung. Bis zu 20 ältere aktive Artikel pro zusätzlicher Abfrage; bei 200 solchen Artikeln dauert eine vollständige Runde zehn erfolgreiche Läufe. Bis dahin bleiben ihre bekannten Hinweise erhalten. Fehlerhafte, gelöschte oder unvollständig beantwortete Artikelabrufe erhalten den letzten erfolgreichen Prüfstand und erzeugen einen Fehler statt „aktuell“.

Wiederherstellung des erweiterten Zustands auf einem frischen Runner wurde mit simulierter Issue-Schnittstelle geprüft. Es gab keinen echten Schreibzugriff auf Issue #1.

Spätere Übernahme: alle zusammengehörigen Module und Tests gleichzeitig übertragen, vorher gültigen Checkpoint sichern. Neue Implementierung liest vorhandene alte Checkpoints. Ein Rückwechsel auf den alten Code nach Schreiben neuer Felder ist **nicht** ungeprüft kompatibel: die alte strikte Projektion kann den erweiterten Checkpoint zurückweisen. Ein Rückwechsel benötigt ein ausdrücklich geprüftes Migrationsverfahren. Niemals mit RHZ09F-INITIALIZE-v1 zurücksetzen.

## Die 50 realen Künstler

Die gespeicherten öffentlichen Veranstalterdaten wurden als gekennzeichnete Testfixture nachgespielt, nicht erneut live abgerufen. Ergebnis: **50 bekannte und 50 beobachtete Bands**, keine neue Band, keine Programmänderung, kein Paketkandidat, genau drei offene Bandwellen. Die Wiederholung erzeugt keine neuen Beobachtungen. Die reale Amon-Meldung wird für 2027 erkannt.

Die bisher bestätigten Schreibvarianten HANDGEMENG/Håndgemeng, SKĀLD/Skáld und IGELS VS. SHARK behalten ihre Zuordnung. GRAVE DIIGGER bleibt ohne explizite Identitätsfreigabe ein manueller Vorschlag für Grave Digger; es entsteht keine falsche neue Band. Der unveränderte reale Bandlisten-Snapshot produziert diesen künstlich eingefügten Tippfehleralarm nicht.

Zusätzliche Bestandsschutztests vergleichen alle vorhandenen Bandobjekte samt Profil-/Spotify-/Bildangaben, alle bisherigen Events, 2026-Dateien und Bildbytes bei einem synthetischen Kandidaten. Keine Favoriten- oder Alarmübertragung auf Ersatzbands wird eingeführt. Android-Code und persönliche Daten werden nicht angesprochen. [Reale Wiederholungsnachweise](../build/phase09f/korrektur-redaktion-20261213/reale-50-wiederholung.json)

## Automatisierte Ergebnisse

Verwendet wurde die bereits vorhandene **CPython-3.12.10-Umgebung**, keine Installation. Endgültige vollständige Regression: **137 bestanden, 0 Fehler, 0 fehlgeschlagen, 0 übersprungen**. Davon 87 vorhandene Tests und 50 neue Testmethoden. Die bestehenden 58 Checker-Tests sind vollständig enthalten.

| Prüfung des Endstands | Umfang | Gemessene Dauer |
|---|---:|---:|
| Vollständige Python-Regression | 137 | 72.249 s |
| Darin bestehende Checker-Tests | 58 | 34.699 s |
| Darin zusätzliche Testmethoden | 50 | 27.245 s |
| Darin übertragene Untersuchungsszenarien | 23 | 6.874 s |
| Darin unabhängige Codex-Fallfolge | 51 Unterfälle in einer Testmethode | 10.670 s |
| Isolierter Übernahmebestand | 108 | 63.210 s |

Die Untergruppen sind bereits in der Gesamtsuite enthalten, ihre Zahlen und Laufzeiten werden nicht zusätzlich addiert. Die Gesamtzeiten des lokalen Messläufers umfassen auch Import/Erfassung; jede einzelne Testmethode und jeder execute_check-Simulationslauf besitzt einen eigenen Messwert in den JSON-Dateien. Die 51 Unterfälle bleiben als eine benannte unittest-Methode gezählt.

Ausführung der vollständigen Suite: 2026-12-13T19:58:01.738431+00:00 bis 2026-12-13T19:59:13.988415+00:00. Isolierte Suite: 2026-12-13T20:00:00.914761+00:00 bis 2026-12-13T20:01:04.124846+00:00. Alle Angaben in diesen ISO-Zeitstempeln sind UTC.

Frühe Prüfrunden und Fehler wurden aufbewahrt: Die erste neue Suite hatte drei Fehler (reale Juli-Jahresrückschau, ungeeigneter Einzelartikel-Abrufvertrag, eine falsch erwartete Bezeichnung eines bereits korrekten Konflikthinweises). Danach grün. Eine anschließende Gesamtrunde traf die bisherige feste Hinweisanzahl des Billing-Fixtures. Dieser Test prüft nun streng beide erforderlichen Hinweisarten und die neue Revisionsbindung; alle übrigen Kandidaten-/Änderungsassertionen bleiben bestehen. Die zusätzliche 21er-Stapel-Gegenprobe schlug vor der Korrektur nachvollziehbar fehl (0,300 s), danach bestand sie (0,379 s). Abschließend wurden vollständige und isolierte Suite erneut erfolgreich ausgeführt.

Kein bestehender Test wurde entfernt, auskommentiert oder abgeschwächt. Die frühere fehlerbestätigende Untersuchung wurde in korrekte Sollassertionen überführt. JVM-/APK-/Gerätetests wurden wegen unveränderter Android-App nicht erneut gestartet. Keine externe Recherche oder GitHub-Workflow-Laufzeit wird als lokale Simulation ausgegeben.

[Endgültige Regression](../build/phase09f/korrektur-redaktion-20261213/regression-endstand.json) · [Isolierte Regression](../build/phase09f/korrektur-redaktion-20261213/isoliert-endstand.json) · [Alle Prüfrunden und Einzelzeiten](../build/phase09f/korrektur-redaktion-20261213/testuebersicht.json)

## Isolierte Übernahme und Dateiumfang

Frischer Baum: `build/phase09f/korrektur-redaktion-master-endstand-20261213`. Ausführung mit isoliertem Python-Modus `-I -B` und Import des Codes aus `automation/rockharz-09f`, keine Rückverwendung des Entwicklungs-Codes.

Inventar jetzt **91 Dateien**: ursprüngliche 87 plus `news.py`, `editorial.py`, neue Tests und öffentliche News-Fixture. Der bestehende Generator kopiert und prüft jeden Eintrag per SHA-256. Der abschließende unabhängige Dateivergleich liegt unter [Integrität des Endstands](../build/phase09f/korrektur-redaktion-20261213/integritaet-endstand.json). Der Workflow bleibt unverändert; alle übrigen Inventardateien gehören bei einer späteren freigegebenen Übernahme unter `automation/rockharz-09f/`. Die neuen technischen Dokumente gehören zur Entwicklungsdokumentation, nicht zu den 91 Laufzeit-/Testdateien.

Veränderte oder neue versionierbare Projektdateien (20):

- `scripts/rockharz_checker/news.py` – neu, Artikelanalyse und V2-Revision.
- `scripts/rockharz_checker/editorial.py` – neu, strikte Entscheidungen und Historie.
- `scripts/rockharz_checker/identity.py` – Identitäts- und Alias-Konflikte.
- `scripts/rockharz_checker/parsers.py` – News-Anbindung, begrenzte Wiederprüfung.
- `scripts/rockharz_checker/models.py` – Artikelregister/Cursor im Snapshot.
- `scripts/rockharz_checker/runner.py` – Validierung, Migration, Bericht, Fehlererhalt.
- `scripts/rockharz_checker/reporter.py` – präziser Entscheidungsstatus und weitergeführte Meldungen.
- `scripts/rockharz_checker/diff_engine.py` – Umbenennungs- und Ersatzbandschutz.
- `scripts/rockharz_checker/workflow_state.py` – beschränkte öffentliche Persistenz.
- `scripts/tests/test_rockharz_checker_editorial.py` – neu, 50 Testmethoden.
- `scripts/tests/fixtures/editorial_news_2027.json` – neu, gekennzeichnete öffentliche Quellen.
- `scripts/tests/test_rockharz_checker.py` – bestehender Billing-Test präzisiert.
- `docs/phase09f-master-files.txt` – vier neue Inventareinträge.
- `docs/ENTWICKLUNGSFAHRPLAN.md`
- `docs/ENTWICKLUNGSSTATUS.md`
- `docs/UEBERGABE_STATUS.md`
- `docs/TESTPLAN.md`
- `docs/GITHUB_ACTIONS_EINRICHTUNG.md`
- `docs/PHASE_09F_PRUEFBERICHT.md`
- `docs/PHASE_09F_REDAKTION_KORREKTUR.md` – neu, dieser Bericht.

Weitere Messläufer, Ergebnisdateien und temporäre Kopien liegen ausschließlich im ignorierten Build-Verzeichnis. Keine privaten Prüfunterlagen oder Zugangsdaten sind in den neuen Projektdateien enthalten.

## Grenzen und unabhängige Nachprüfung

1. Parser bleibt bewusst konservativ und verwendet keine freie Sprachinterpretation. Unbekannte zusammengesetzte Künstlernamen und uneindeutige Prosa benötigen eine manuelle Identitätszuordnung. Eindeutige neue Bandlisten-/Listenpositionen können weiterhin recherchierbare Kandidaten erzeugen.
2. Das Artikelregister kann nur bereits erkannte relevante Artikel gezielt wiederprüfen. Bei der erstmaligen Einführung können nie zuvor erfasste ältere Artikel außerhalb des begrenzten Feeds nicht rückwirkend vollständig erschlossen werden.
3. Der Include-Abruf und seine Fehlerbehandlung wurden mit reproduzierbaren Fixtures geprüft. Ein zusätzlicher echter Live-Durchlauf dieser Korrekturen und die erstmalige GitHub-Persistenz gehören zur unabhängigen Prüfung vor Übernahme. Dieser Auftrag belegt keine neue offizielle Veröffentlichung.
4. Eine neue Änderung nach APPROVED/REJECTED muss wieder offen sein. Eine Rückkehr zu exakt demselben früher entschiedenen Quelleninhalt darf dessen exakte Version wiedererkennen.
5. Die Artikelrevision erkennt keinen Austausch identischer URLs bei unverändertem Artikeltext. Für erkannte Programmanhänge gilt weiterhin die bereits vorhandene separate Anhangsrevision; sie ist keine allgemeine Vollprüfung sämtlicher verlinkter Medien.
6. Kurze Namen werden strenger behandelt. Das kann zusätzliche Prüfhinweise erzeugen, schützt aber die bestehende Identität. Fehlende Bands allein sind weiterhin keine bestätigte Absage.
7. Keine automatische Bildfreigabe, Veröffentlichung, Signierung, Teilpaketfreigabe oder Änderungen am App-Bestand.

Unabhängige Kontrolle gemäß [TESTPLAN](TESTPLAN.md): zuerst Diff/Inventar/geschützte Pfade, dann 137 Gesamttests und frischen isolierten Baum mit 108 Tests wiederholen. Die 23 übertragenen Szenarien und die 51 benannten Codex-Fälle mit den unabhängigen Originalen vergleichen. Zusätzliche Gegenproben zu Alias-Kollision, Titel-/Textrevision, proposalOnly, Registerverlust, 21er-Stapel, V1-Migration und frischem Issue-Checkpoint durchführen. Alle 50 realen Künstler nachspielen und anschließend aktuelle Quellen separat live prüfen.

Danach separat die drei redaktionellen Entscheidungen sichten und freigeben. Echter schedule-Nachweis bleibt unabhängig erforderlich; erst anschließend Abschluss/Sicherung von 09F. 09G umfasst signierte Datenpakete über GitHub Pages, automatische/manuelle Update-Erkennung, bestätigte Übernahme, möglichst automatische eindeutige Spielzeitänderungen und gemeinsame Prüfung von Updatevorschau, Änderungsliste und Drei-Punkte-Menü. Gesehen-Markierungen, Festivalrückblicke, geschätzte Live-Minuten und jahresübergreifende Statistiken ab 2026 bleiben ausschließlich vorgemerkt. Die reale Running Order wird nach Veröffentlichung nochmals separat geprüft.
