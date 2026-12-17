# Phase 09G Teil 5B – Private Zustandsmigration

Stand 16.12.2026 · lokaler Migrationsprototyp mit synthetischen Eingaben unabhängig technisch abgenommen · Betrieb offen

Die unabhängige Nachprüfung hat die zehn Korrekturen zur fachlichen Kontinuität bestätigt. Sechs weitere Abweichungen betrafen die Entscheidungen zu Bandrecherchen. Der [zweite Korrekturlauf](#7-zweiter-korrekturlauf-zu-rechercheentscheidungen-am-16122026) prüft diese Entscheidungen getrennt vom Recherchefortschritt. Beide Kopien sind für die reguläre Weiterarbeit erforderlich. Eine einzige passende Kopie erlaubt Untersuchung und kontrollierte Reparatur. Es gibt keinen Veröffentlichungspfad. Alle hier genannten Generationen gehören ausschließlich zum Monitorlabor. Paketstände bleiben #1 und #14.

Die technische Abnahme der [Datentrennung](PHASE_09G_MONITOR_DATENTRENNUNG.md) vom 15.12.2026 gilt für den korrigierten Diagnosepfad. Die gemeinsame redaktionelle Entscheidung über die vier Meldungen bleibt offen. Der neue Versuch übernimmt die bestehenden Texte und ZIP-Inhalte unverändert.

## 1. Was im alten Zustand steckt

Grundlage am 16.12.2026 sind der [Workflow](../.github/workflows/rockharz-data-check.yml), [IssueCheckpoint und public_state](../scripts/rockharz_checker/workflow_state.py), [CheckerStatus](../scripts/rockharz_checker/models.py), [Monitor](../scripts/rockharz_checker/runner.py), [Entscheidungsregister](../scripts/rockharz_checker/editorial.py) und [Recherche](../scripts/rockharz_checker/band_research.py). Die Tabellen beschreiben den lokal untersuchten Code. Ein realer Issue-Inhalt wurde nicht abgerufen.

Der Workflow arbeitet unter `automation/rockharz-09f/`. Er rekonstruiert `build/monitor-state/` vor dem Lauf. Der Monitor liest und schreibt dort `checker_status.json` und gegebenenfalls `band_research_proposals.json`. Auch nach einem fehlgeschlagenen Monitorversuch kann der Speicherauftrag bei vorhandener Statusdatei laufen. Berichte und Artefakte unterliegen eigenen Ausgabewegen. Die spätere Migration muss diese Wege separat absichern.

Das gesperrte Issue enthält den Kopf `RHZ09F-v2`, SHA-256 des Index und JSON-Index. `RHZ09F-INITIALIZE-v1` ist nur bei expliziter Einrichtung zulässig. Beim Speichern trennt 09F die Beobachtungen als `history` ab. Pro Teil stehen bis zu 256 Blöcke mit höchstens 36.000 Rohbytes zur Verfügung. Unter 8.000 Rohbytes landet der Inhalt inline, sonst in Base64-Kommentaren. Der Index folgt nach den Blöcken. Alte und kürzlich verwaiste Blöcke können per Digest erneut verwendet werden. Die Grenzen sind 65.000 Zeichen im Issue-Body und 1.500 Kommentare. Base64 schützt keine Geheimnisse.

Beim Wiederherstellen prüft 09F Ziel, Prüfsummen, Base64 und Kommentarzuordnung. Ein temporäres Verzeichnis wird erst nach Prüfung umbenannt. `previous.json` hält den bisherigen Body-Hash, die Indexeinträge und Beobachtungen für die nächste Speicherung fest. Der Vergleich vor dem Schreiben erkennt Änderungen am Issue. Er garantiert keine verteilte Transaktion. Im Versuch übernimmt ein gesperrter synthetischer Transport die Rolle von Issue und Kommentaren, ohne Netzwerk oder Token.

## 2. Zuordnung der Felder

A und B enthalten je vier Nutzdateien und ein Manifest. In den Tabellen bezeichnet **Q** die Datei `source.json`, **Z** die Datei `checker.json`, **R** die Datei `research.json` und **P** die Datei `private.json`. Die Zeichenfolge nach dem Kürzel ist der Pfad bzw. Feldname. Die Spalte „Übernahme“ bezieht sich auf den tatsächlich gespeicherten alten Index. „Optional“ bedeutet, dass ohne Beleg kein Wert ergänzt wird. Bei verletzten Pflichtbedingungen stoppt der Import. Die Positivliste des alten Schreibers kann bereits vor dem Import Informationen beseitigt haben.

### Transport und Herkunft

| Quelle und bisheriger Ort | Bedeutung und privates Ziel | Prüfung | Übernahme, Fehlen und Verlust |
|---|---|---|---|
| Konfiguration, Repository, STATE_ISSUE, Kanal, Zieljahr | Herkunft, Referenz und Manifest `scope`, Q.channel | Vom Labor vorgegebenes `local/test#1`, Jahr 2026–2099, passende Festival-ID, production oder archive_test | Extern vorgeben. Ohne Zuordnung keine vertrauenswürdige Auswahl |
| Issue `title`, `locked`, `body`, `comments`, Ausschluss von pull_request | Q.title, locked, body, bodySha256 | Gesperrtes Maschinen-Issue, gültige Kommentarzahl, bekannter Kopf, kanonischer Index | Kopf und Inhalt vollständig. Anzahl nur Transportkontrolle, verwaiste Kommentare sind kein Fortschritt |
| Index `checker`, `history`, optional `research` samt `sha256`, `blocks` | Q.body und aufgelöste Z/R | Index- und Gesamthash je Teil, erlaubte Namen, Blockgrenzen und Pflichtteile | Vollständig je vorhandener Teil. Ohne Checker oder Historie Halt, ohne Recherche R = null und Sperre |
| Block `inline` oder `comment`, `sha256`, Kommentar `id`, `user.login`, `issue_url`, `body` | Q.body und Q.comments nach ID | Genau eine Bezugsart, positive ID, passender Bot und Issue-Pfad, Base64 und Blockhash | Alle referenzierten Blöcke. Falsche Identität oder fehlende Bytes verhindern die Rekonstruktion |
| Temporäre `previous.json` mit `body`, `records`, `observations` | Q.bodySha256, Index in Q.body und Z.observations | Beim Einlesen frisch aus dem geprüften Issue erzeugt | Ableitbar. Kein Rückgriff auf alte Arbeitsordner, Reste oder öffentliche Artefakte |

### Checker und Beobachtungen

| Herkunft und bisheriger Ort | Bedeutung und privates Ziel | Prüfung | Übernahme, Fehlen und Verlust |
|---|---|---|---|
| Checker `targetYear`, Snapshot `targetYear` | Z und Z.lastSuccessfulSnapshot, Jahresbindung | Echte Ganzzahlen und Übereinstimmung mit Referenz, sofern Snapshotjahr vorhanden | Zieljahr erforderlich, sonst Zuordnung unklar. Ältere Beobachtungen behalten ihr eigenes Jahr |
| Lauf `lastCheckAt`, `lastResult` | Z, letzter Versuch und Ergebnis | UTC-Kalenderzeit und bekannte 09F-Ergebniswerte, keine Rückstufung | Erforderlich, sonst Lauf nicht bewertbar |
| Erfolg `lastSuccessfulCheckAt`, Snapshot `checkedAt` | Z und Z.lastSuccessfulSnapshot, letzter vollständiger Vergleich | Gleicher Zeitpunkt, höchstens letzter Versuch, bei Erfolg gleich Versuch | Erforderlich im Labor. Ohne vollständigen Erfolg keine belastbare Erstmigration |
| Fehler `lastFailedCheck.checkedAt` | Z.lastFailedCheck, belegter letzter Fehler | UTC, bei aktuellem Fehler gleich Versuch, Erfolgssnapshot bleibt unverändert | Optional bei Erfolg, sonst Pflicht. Fehlender früherer Zeitpunkt ist unbekannt |
| `lastDataChangeAt`, `lastPublishedAt`, Snapshot `publishedAt` | Z bzw. Z.lastSuccessfulSnapshot, getrennte Datenänderung und Veröffentlichung | Vorhandene UTC-Werte höchstens letzter Versuch, frühere Top-Level-Zeitpunkte bleiben erhalten | Optional, keinesfalls aus Abrufzeit ableiten. Zeitpunkt der Nutzerübernahme gehört nicht zum Monitor |
| `baselineDataVersion`, `candidateDataVersion` | Z, verarbeiteter Datenstand | Falls vorhanden nichtnegative Ganzzahlen und beim Fortschreiben weiter vorhanden | Optional, ohne Werte kein Beleg für Paketstand. Keine Paketautorisierung aus diesen Nummern |
| `newestNewsId` | Z, Quellenfortschritt | Nichtnegative Ganzzahl, kein Rückgang | Optional, Verlust begünstigt erneutes Einlesen |
| Snapshot `knownBandCount`, `observedBandCount` | Z.lastSuccessfulSnapshot, Mengenvergleich | Nichtnegative Ganzzahlen sofern vorhanden | Optional. Keine Bandliste daraus ableitbar |
| Snapshot `approvedYearChecksum`, `baselineManifestSha256`, `candidateDigest` | Z.lastSuccessfulSnapshot, Datenbindung und Kandidatenvergleich | Jeweils 64 kleine Hexzeichen, sofern vorhanden | Optional. Fehlendes Originalpaket bleibt unbekannt, Digest ersetzt keine Freigabe |
| Snapshot `attachmentRevisions` | Z.lastSuccessfulSnapshot, Anhangschlüssel und Fassungen | Hash auf Hash | Vorhandene Paare vollständig. Alte Projektion kann fehlende Daten als leeres Objekt darstellen |
| Snapshot `newsArticles[id].year/revision/sourceFingerprint/usage`, `articleRecheckCursor` | Z.lastSuccessfulSnapshot, reihum erneut geprüfte Artikel | Bis 200 gültige IDs, Jahr, zwei Hashes, optional REVIEW/FACTS/PROGRAM, nichtnegativer ganzzahliger Zeiger | Falls gespeichert vollständig. Alter Standardwert 0 beim vorhandenen Register. Verlust eines vorhandenen Artikels erfordert separate Klärung, auch bei legitimer Archivierung |
| `pendingChangeDetectedAt[Schlüssel]` | Z, erste Erkennung noch unveröffentlichter Änderungen | 09F-Schlüssel, zugehörige Beobachtung, UTC, unverändert bei fortbestehendem Eintrag | Vorhandene Einträge vollständig. Zugriff auf Altbestand erforderlich, um verschwundene Einträge zu erklären |
| History `observations[hint_…/chg_…/meta_…]`, `year`, `firstSeen`, `present` | Z.observations, Identität, erste Sichtung, zuletzt vorhanden | Schlüsseltyp und Jahr passend, gültiger Zeitpunkt, boolesche Präsenz. Jahr und firstSeen unveränderlich | Vollständig nach Projektion. Verlust kann Doppelmeldungen erzeugen. Das alte Format setzt fehlende Präsenz auf false |
| `decision`, `decisionHistory[].from/to/at` | Z.observations, fachlicher Bearbeitungsstand | PENDING/APPROVED/REJECTED, bis 32 Übergänge, zusammenhängend, Zeitfolge, Endwert und vorhandenes Historienpräfix | Erhalten soweit vorhanden. Ohne Status Halt. Fehlende frühere Übergänge werden nicht erfunden. Offene Fälle sind keine Zustimmung |
| `supersedes`, `supersededBy` | Z.observations, alte und neue Revision | Gegenseitiger Verweis, gleiches Jahr, kein Zyklus, schon bekannte Verknüpfungen bleiben | Optional, für verknüpfte Revisionen erforderlich. Die alte Zustimmung geht nicht auf die neue Meldung über |

### Recherche, Entscheidungen und Lücken

| Herkunft und bisheriger Ort | Bedeutung und privates Ziel | Prüfung | Übernahme, Fehlen und Verlust |
|---|---|---|---|
| Recherche `schemaVersion`, `updatedAt`, `proposals[bandId].bandId` | R, Index je Band | Projektion Version 1, gültige übereinstimmende band_-ID, optional UTC | Umfang vorhandener Vorschläge, keine Garantie über nie gespeicherte Bands oder Entwürfe |
| `status`, `identityStatus`, `spotifyStatus` | R.proposals, Bearbeitung, identifizierte Band und Spotify-Prüfung | Statuspflicht und 09F-Wertelisten, optionale Detailzustände | Ungeprüft oder unbekannt bleibt ohne Freigabe. NETWORK_ERROR bleibt ein technisches Ergebnis |
| `researchedAt`, `lastAttemptAt`, `lastUpdatedAt`, `researchAttempts` | R.proposals, Wiederholungszeitpunkt und Anzahl | Recherchezeit Pflicht, optionale UTC-Felder, 1–1000 Versuche, kein Verlust früherer Zähler oder Zeiten | Vorhandene Werte erhalten. Bei Lücken keinen natürlichen Neustart der Recherche ableiten |
| `review.status`, `retryProtected` | R.proposals, redaktioneller Stand und Wiederholungsschutz | Passendes Statuspaar nach Abschnitt 7, boolescher Schutz darf nicht verloren gehen | Notiz kann den Schutz aktivieren. Der Text der Notiz ist aus dem Flag nicht rekonstruierbar |
| `proposalContentSha256` | R.proposals, Fingerabdruck eines Vorschlags | 64-stelliger Hash, bei APPROVED und APPLIED Pflicht | Ermöglicht einen Vergleich, liefert keinen Vorschlagstext |
| `proposedProfile.countryCode/foundedYear/wikidataId/musicBrainzId/spotifyId` | R.proposals, Profilauszug | 09F-Muster, Gründungsjahr 1800–2099, Spotify-ID 22 alphanumerische Zeichen | Nur erlaubte vorhandene Werte. Keine Urheberschaft oder Spotify-Freigabe daraus ableiten |
| `imageResearch.status`, `candidates[].sourceFingerprint/spdxId/commonsPageId` | R.proposals, Rechtestand und Quellbezug | Statusliste, Hash erforderlich je gespeicherten Kandidaten, erlaubter Lizenzcode, ID zwischen 1 und 2⁵³−1 | Teilweise. Quelle ggf. nur als URL-Hash. Weder Bild noch Rechtebeleg rekonstruierbar. Offene Rechte bleiben offen |
| Separates Register `schemaVersion`, `decisions[Schlüssel]` | P.editorial, autoritative redaktionelle Entscheidungen | Bestehender strikter Registerleser und Abgleich mit jeder Beobachtung. Nur ausdrückliche Zustimmungen und Ablehnungen | Außerhalb des Checkpoints. Fehlendes Register ist null und sperrt. Widerspruch verhindert die Übernahme |
| Auswahlregister, Konfliktnachweis zu Lauf und Versuch | P.conflicts, im Test betroffene Identität, Start, Auslöser, Kontext | Beleg aus dem lokalen Auswahlregister, leeres Objekt nur bei explizit bekanntem konfliktfreiem Stand | Kein 09F-Feld. Unbekannt = null und gesperrt. Jeder Konflikt sperrt auch nach Neustart. Keine automatische Auflösung |
| Separat verfügbare Originale | P.originals, im Test künstliche Notiz | Inventarbindung, früher übernommene Einträge unverändert erhalten | Kein Ersatz fehlender Originale. Für echten Betrieb Herkunft und Zulässigkeit pro Original prüfen |
| Durch 09F verworfene Felder | `observations[].item`, `lastError`, `lastFailedCheck.reason`, weitere Fehlerdaten, Snapshot `sources` und `observedChangeIds`, Bandname, Beschreibungen, URLs, Begründungen, Bilddaten und Notizen | Kein automatisches Rekonstruieren. Gesonderte geprüfte Originale erforderlich | Nicht im Checkpoint, auch nicht aus Base64 oder einem Hash ermittelbar |
| Vollständige Laufhistorie, Recherchecache, Rohartikel, vorherige Kandidaten, Signaturbelege, Benutzerzustände | Kein historisches Vollarchiv im Issue | Gesonderte private Nachweise je Zweck. Keine Einlagerung von Schlüsseln oder Benutzerdaten im Versuch | Fehlende Ereignisse bleiben unbekannt. Einzelne erfolgreiche und gescheiterte Zeitpunkte ersetzen keine Chronik |

**Verlustgrenze.** Der alte Schreiber normalisiert einzelne Werte und verwirft nicht zugelassene Felder. Ein nachträglicher Abgleich prüft nur das damals gespeicherte Ergebnis. Für einen unbekannten Index, ungültige Projektion oder nicht auflösbare Verweise gibt es keinen stillen Ersatz. Der Versuch akzeptiert bewusst nur den dargestellten Teilbereich mit bekanntem letzten Erfolg. Für historische Sonderformen, Redaktion während eines Zeitgleichstands, Artikelbereinigung und legitime Zählerrücksetzungen ist eine gesonderte Prüfung erforderlich. Die Laborablage der Konflikte ist ein Sperrnachweis, kein vollständiger Export der Auswahldatenbank.

## 3. Ablauf im Labor

[Prototyp](../scripts/tests/private_migration_fixture.py) und [Tests](../scripts/tests/test_private_migration.py) liegen ausschließlich im Testbaum. Die Versuchsumgebung arbeitet mit Wegwerfverzeichnissen, künstlichem Issue-Transport und flüchtigen Ed25519-Testschlüsseln. Grundlage sind die bestehenden Routinen für [Signaturbelege](../scripts/rockharz_checker/release_provenance.py), [Transaktionen](../scripts/rockharz_checker/release_checkpoint.py) und [Pfadprüfung](../scripts/rockharz_checker/release_gate.py). Der Prüfcode hängt weder am Workflow noch am Publisher.

1. Altstand unter lokaler Quellensperre mit dem vorhandenen 09F-Leser in einen frischen Ordner schreiben. Prüfsummen nach dem Trennen von Beobachtungen und Checker erneut prüfen. Nur im Index referenzierte Kommentare aufnehmen. Ein zusätzlicher verwaister Kommentar ändert den fachlichen Stand nicht.
2. Installation explizit anlegen. Ein separater, im Versuch als vertrauenswürdig angenommener Referenzdienst speichert in `reference.sqlite` eine mit einem Testschlüssel signierte Ursprungsquittung G0 über das ausgewählte Inventar. Der Prüfschlüssel kommt von außen. G0 trägt noch keine Nutzdaten. Fehlende Referenzen werden beim Öffnen niemals neu initialisiert.
3. Pro Fassung beschreibt `manifest.json` die exakten Felder `scope`, `generation`, `parent` und `files`. Scope enthält `format=rhz-private-monitor-lab-v1`, Jahr, Festival-ID, Kanal, Quelle und `simulationOnly=true`. Der Vorgänger ist SHA-256 der vollständigen signierten vorigen Quittung. Das Inventar bindet alle vier Nutzdateien an SHA-256 ihrer kanonischen UTF-8-JSON-Bytes. Der Hash des Manifests bestimmt zusammen mit der Generation den Verzeichnisnamen. Das signierte Manifest ist in der Referenz verankert. Der Geheimschlüssel steht in keiner Kopie.
4. Bestehende Referenz und vorherige Kopien prüfen. Gleicher bestätigter Inhalt bewirkt keine Neuanlage. Älteres Inventar, falscher erwarteter Vorgänger, verlorene Historie, rückläufige Zeiten oder widersprüchliche gleichzeitige Checkerstände stoppen den Import. Ein gescheiterter neuer Abruf darf den letzten Erfolg nicht ersetzen.
5. In A, dann B jeweils in einem neuen privaten Zwischenordner vollständig schreiben und innerhalb des Speichers umbenennen. Keine aktuelle Generation überschreiben. Bei bereits vorhandenem Ziel dessen gesamten Inhalt prüfen. Abbruchreste und andere Verzeichnisse können keinen Stand auswählen.
6. A und B getrennt öffnen. Exakte Dateimenge einschließlich Manifest, reguläre unverknüpfte Dateien, Hash, JSON ohne doppelte Schlüssel, kanonische Bytes und fachliche Bedingungen prüfen. Beide Ergebnisse einzeln mit allen Eingabefeldern vergleichen.
7. Unmittelbar vor Bestätigung unter Quellensperre und SQLite-Schreibtransaktion mit `BEGIN IMMEDIATE` die Kette, Quellinventar, Vorgänger und beide Kopien erneut lesen. Nur bei Übereinstimmung die nächste signierte Quittung und den Zeiger auf deren Hash gemeinsam bestätigen. Identische konkurrierende Wiederholungen führen zu einer Bestätigung. Ein später eintreffender anderer Schreiber darf die Referenz nicht überschreiben.
8. Nach einem Neustart von G0 aus jede Signatur, Format, Kontext, lückenlose Nummer, Vorgängerhash, Ursprungsinventar von G1 und Zeiger prüfen. Nur die beiden konkret referenzierten Verzeichnisse lesen. Die Wahl hängt weder von Dateizeitstempeln noch vom größten Verzeichnisnamen ab. Ein frischer Python-Prozess erhält nur den Installationspfad und den Prüfschlüssel.

## 4. Wiederherstellung und Sperren

| Befund | Erlaubte Handlung | Grenze |
|---|---|---|
| VERIFIED | Beide Kopien stimmen mit dem bestätigten Inventar überein. Lokalen Zustand lesen und einen späteren Import erproben | Kein Veröffentlichungsrecht |
| INITIALIZED | Nach expliziter Einrichtung ausschließlich den gebundenen Ursprung erneut importieren | Keine nutzbare Generation. Bei anderer Quelle gesonderte Klärung |
| INVESTIGATE | Eine vollständig belegte Kopie isoliert untersuchen. Nach menschlicher Prüfung Reparatur genau dieser Referenz vorbereiten | Reguläre Fortschreibung gesperrt. Kein Zusammenfügen von Teilkopien |
| NO_COPY | Auch bei zwei identischen älteren Kopien keine Auswahl | Externe passende Wiederherstellung erforderlich |
| REFERENCE | Weder Kopien auswählen noch reparieren | Vertrauensanker, Schlüssel und Kette unabhängig wiederherstellen und prüfen |
| INCOMPLETE | Verfügbare Angaben sichern und prüfen | Fehlende Recherche, Entscheidungsliste oder Konfliktinformation klären |
| IDENTITY_CONFLICT | Widerspruch samt Nachweis aufbewahren | Externe Klärung mit unabhängigen Herkunftsbelegen. Kein Löschen per Folgeimport oder manuellem Wiederholungsversuch |

Eine abweichende Kopie kann intern stimmig sein. Nur die vertrauenswürdige Referenz entscheidet, welche Fassung untersucht werden darf. Sind beide unpassend oder ist die Referenz unklar, gibt es keine Mehrheitsentscheidung. Die manuell aufgerufene Reparatur verlangt genau eine intakte Quelle und dieselbe erwartete Generation. Die abweichende Zielkopie wird bei Bedarf unter einem Quarantänenamen erhalten. Dann wird die passende Fassung aufgebaut und auf beiden Seiten erneut aus Dateien validiert. Die Referenz bleibt unverändert. Eine abgebrochene Reparatur lässt die gute Seite lesbar. Ein vorhandener fachlicher Konflikt bleibt auch nach einer erfolgreichen technischen Reparatur eine Sperre.

Eine verifizierte Kopie belegt die gespeicherte Information, nicht die Aktualität des Monitors. Bei einem Fehler bleiben letzter Versuch, letzter Erfolg, Datenänderung und Veröffentlichung getrennt. Die [Aktualitätsprüfung](../scripts/rockharz_checker/monitor_freshness.py) benötigt zusätzlich die Herkunft der Läufe. Ein manueller vollständiger Erfolg kann den Datenstand erneuern, während die Automatik weiter überfällig ist. Das Festivalprofil meldet dies ab genau 30 Minuten.

## 5. Erstlauf vor der Korrektur am 16.12.2026

**Fachlicher Vergleich.** Die unabhängige 540er-Prüfung vom 15.12.2026 diente als Muster. Der Migrationstest erzeugt je 180 genehmigte, abgelehnte und offene Beobachtungen. Er bildet ein eigenes separates Entscheidungsregister für die 360 ausdrücklichen Entscheidungen. Die synthetischen Eingaben enthalten zusätzlich Quellenfortschritt, Artikelrevision, Anhangsfassung, Fehlversuch, Ersterkennungszeit und Recherche. Die kanonischen Bytes aller vier rekonstruierten Objekte werden gegen den verfügbaren Altbestand geprüft, für A und B einzeln. Dies schließt alle gespeicherten Beobachtungen und Verlaufsfelder ein.

Mit [record_observations](../scripts/rockharz_checker/editorial.py) ergaben die 540 bekannten Schlüssel null Neumeldungen. Eine neue Band, eine neue Revision eines bekannten Hinweises und eine neue Spielzeit erzeugten genau drei neue Schlüssel. Der alte Hinweis blieb genehmigt. Die Revision behielt den ursprünglichen Erstzeitpunkt mit gegenseitiger Verknüpfung und blieb offen. Nach erneuter Sicherung und Wiederöffnung ergaben 543 Beobachtungen beim Wiederholen null neue Schlüssel. Das prüft die fachliche Meldemenge. Ein tatsächlicher Benachrichtigungsversand ist nicht Bestandteil des Versuchs.

Ein unterbrochener Rechercheversuch blieb als NETWORK_ERROR mit zwei Versuchen und Wiederholungsschutz erhalten. Selbst nach Ablauf der Wartezeit wurde die geschützte Band übersprungen. Der Ersatzzugriff auf die Recherchefunktion hätte den Test fehlschlagen lassen. Spotify blieb in der manuellen Prüfung, die Bildrechte ungeklärt. Die Störung einer Pflichtquelle veränderte nur den Versuch und Fehlerstand. Eine echte, im synthetischen [Auswahlregister](../scripts/tests/comparison_selection_fixture.py) ausgelöste widersprüchliche Laufregistrierung blieb nach Wiederöffnung und erneutem Import gesperrt.

**Datentrennung.** Private Notizen, temporäre Dateien und unterbrochene Schreibvorgänge enthielten ausschließlich künstliche Markierungen. Der Test prüft leere äußere Standard- und Fehlerausgabe, konstante Störungsrückgabe auch bei blockierter Diagnosedatei, keine ZIP-Datei in der Zustandsverwaltung und keine öffentliche Ausgabe bei Fehlern. Der separat aufgerufene positive Datenschutzversuch liefert ausschließlich `status.json` im öffentlichen ZIP. Die vorhandenen unabhängigen Prüfskripte wurden vor Ausführung jeweils bytegleich mit ihrem Hilfsmodul kopiert. Alle Einzelergebnisse entsprachen dem Stand vom 15.12.2026, ausgenommen Laufzeiten.

| Wiederholung | Ergebnis | Dauer des Skriptprozesses |
|---|---|---:|
| Gegenprobe | 23/23, einschließlich Diagnosefälle 20 bis 23, keine Abweichungen | 3,938 s |
| Fehlerkanal | 5/5, feste Statusrückgabe, 0 Bytes stderr, keine Fehlerspur, kein Artefakt | 3,984 s |
| Wiederherstellung | 540 → 541, 0 Doppelmeldungen, verwaister Block wiederverwendet, Inhalt, Verfasser und Issue-Zuordnung bei Manipulation abgewiesen | 2,843 s |
| Zusatzprüfung | 6/6, keine unkontrollierte Ausgabe | 2,656 s |

**Gesamtregression.** Die lokale Offline-Prüfumgebung mit Python 3.12.14 bestätigte alle 412 bisherigen Testnamen einschließlich 36 Datenschutztests und 21 neue Migrationstests. 433 bestanden, kein Fehler und kein Skip, 473,080 s Testzeit und 473,797 s mit Prozessstart. Im ersten Zwischenlauf nach Einbindung des Auswahlregisters fehlte der Modulpfad. Die Importreihenfolge wurde korrigiert und danach gezielt und vollständig geprüft.

Neun JVM-Suiten mit den bisherigen 90 Testnamen ergaben 89 Erfolge. Nur der bekannte Test für symbolische Verzeichnislinks unter Windows wurde übersprungen. Drei betroffene Testsuiten wurden mit Kotlin 2.2.10 neu kompiliert (6,906 s), für sechs unveränderte Suiten wurden die vorhandenen Klassen gegen den früheren Nachweis abgeglichen. Der JVM-Testprozess dauerte 27,687 s, der gesamte Vergleich einschließlich Vorbereitung 44,270 s. Die signierte lokale Updatekette mit Offline-Neustart und 81 lokalen HTTP-Antworten war erfolgreich.

| Synthetischer Abruf | Nutzbytes | Abrufe | Übernommene Bilder aus dem Cache | Messzeit |
|---|---:|---:|---:|---:|
| Vollbestand | 8.687.926 | 51 | 0 | 242 ms |
| Eine Verschiebung | 447.352 | 9 | 42 | 62 ms |
| Mehrere Verschiebungen | 448.226 | 9 | 42 | 65 ms |
| Synthetisches Ersatzbild | 447.171 | 10 | 41 | 75 ms |
| Gleiche Generation | 9.241 | 2 | 0 neu verarbeitet | 5 ms |

Die vier Beispiele wurden in 0,093 s erzeugt und in 0,016 s verglichen. Alle drei positiven Archive waren bytegleich, bei einer Störung entstand kein öffentliches Verzeichnis. Nach manuellem Wiederanlauf waren die Quellen aktuell und die Automatik weiter überfällig. Es fand kein echter Workflow- oder Gerätelauf statt.

### Testmatrix

21 Testmethoden im gezielten Endlauf, 17,676 s. Die ersten 42 Nummern entsprechen dem Auftrag. Weitere Nummern prüfen zusätzliche Sperren. Die 72 aufgezeichneten Beobachtungen enthalten auch die acht Wiederanläufe, fünf Referenzfehler und weitere Varianten. „Referenz“ bezeichnet die bestätigte Nummer. Eine Nummer ohne Nutzstand bedeutet ausdrücklich keine Auswahl. Die Sperre gilt am jeweiligen Messpunkt vor einem etwaigen Reparaturversuch. „OK“ bestätigt auch die erwartete Ablehnung. Bei den Fällen 16–23, 27–29, 32–35, 42–44 wurde die explizite Reparatur mit erneutem Doppelabgleich geprüft.

| Nr. | Ausgangslage | Soll | Ist | Referenz | Nutzstand | Sperre am Messpunkt | Test |
|---:|---|---|---|---|---|---|---|
| 1 | Vollständiger synthetischer 09F-Altstand, bestätigter Ursprung G0 | A und B lesen, erste Nutzfassung G1 bestätigen | VERIFIED | G1 | G1 · A+B | Keine Kopiensperre | OK |
| 2 | G1, gleicher Import erneut mit Ausgangswert 0 | Vorhandene G1 zurückgeben | VERIFIED | G1 | G1 · A+B | Keine Kopiensperre | OK |
| 3 | G1, vollständiger Fortschritt auf Artikel 124 | Einmalig auf G2 fortschreiben | VERIFIED | G2 | G2 · A+B | Keine Kopiensperre | OK |
| 4 | G2, neuer Python-Prozess nur mit Pfad und Prüfschlüssel | Inventar und G2 aus Referenz und Kopien rekonstruieren | VERIFIED · Prozess 0 | G2 | G2 · A+B | Keine Kopiensperre | OK |
| 5 | G2, getrennte Leser für beide Seiten | Jeweils vier Inhalte exakt gleich der Quelle | VERIFIED | G2 | G2 · A+B | Keine Kopiensperre | OK |
| 6 | G2, unveränderte Speicherung | G2 beibehalten, kein drittes Verzeichnis | VERIFIED | G2 | G2 · A+B | Keine Kopiensperre | OK |
| 7 | G1, Abbruch vor erster Sicherung | G1 bleibt lesbar | VERIFIED | G1 | G1 · A+B | G2 vorläufig | OK |
| 8 | G1, Abbruch mitten in A | G1 bleibt lesbar | VERIFIED | G1 | G1 · A+B | G2 vorläufig | OK |
| 9 | G1, A vollständig, B noch nicht begonnen | G1 bleibt lesbar | VERIFIED | G1 | G1 · A+B | G2 vorläufig | OK |
| 10 | G1, Abbruch mitten in B | G1 bleibt lesbar | VERIFIED | G1 | G1 · A+B | G2 vorläufig | OK |
| 11 | G1, beide geschrieben, noch nicht rückgelesen | G1 bleibt lesbar | VERIFIED | G1 | G1 · A+B | G2 vorläufig | OK |
| 12 | G1, A rückgelesen, B noch ungeprüft | G1 bleibt lesbar | VERIFIED | G1 | G1 · A+B | G2 vorläufig | OK |
| 13 | G1, beide geprüft, vor Referenzbestätigung | G1 bleibt lesbar | VERIFIED | G1 | G1 · A+B | G2 vorläufig | OK |
| 14 | G1, Abbruch nach Referenzbestätigung | G2 bleibt lesbar | VERIFIED | G2 | G2 · A+B | Keine Kopiensperre | OK |
| 15 | Neustart nach jedem der acht Abbrüche | Alle acht Versuche enden exakt bei G2 | 8× VERIFIED | G2 | G2 · A+B | Keine Kopiensperre | OK |
| 16 | G1, gesamter Speicher A fehlt | Nur B untersuchen, A explizit neu anlegen | INVESTIGATE | G1 | G1 · B | Bis Reparatur und Doppelprüfung | OK |
| 17 | G1, gesamter Speicher B fehlt | Nur A untersuchen, B explizit neu anlegen | INVESTIGATE | G1 | G1 · A | Bis Reparatur und Doppelprüfung | OK |
| 18 | G1, Checker in A überschrieben | Nur B untersuchen, A reparieren | INVESTIGATE | G1 | G1 · B | Bis Reparatur und Doppelprüfung | OK |
| 19 | G1, Recherche in B überschrieben | Nur A untersuchen, B reparieren | INVESTIGATE | G1 | G1 · A | Bis Reparatur und Doppelprüfung | OK |
| 20 | G1, einzelne Privatdatei in A fehlt | Nur B untersuchen, A reparieren | INVESTIGATE | G1 | G1 · B | Bis Reparatur und Doppelprüfung | OK |
| 21 | G1, Index in B unvollständig | Nur A untersuchen, B reparieren | INVESTIGATE | G1 | G1 · A | Bis Reparatur und Doppelprüfung | OK |
| 22 | G1, Prüfsummen im Manifest A falsch | Nur B untersuchen, A reparieren | INVESTIGATE | G1 | G1 · B | Bis Reparatur und Doppelprüfung | OK |
| 23 | G1, ungültige Metadaten in B | Nur A untersuchen, B reparieren | INVESTIGATE | G1 | G1 · A | Bis Reparatur und Doppelprüfung | OK |
| 24 | G1, beide Quelldateien beschädigt | Keine Nutzdaten auswählen | NO_COPY | G1 | – | Vollsperre | OK |
| 25 | G1, beide Speicher fehlen | Keine Nutzdaten, Reparatur und Neuinitialisierung gesperrt | NO_COPY | G1 | – | Vollsperre | OK |
| 26 | G2, Referenz fehlt, defekt, lückenhaft, falscher Schlüssel oder falsch verkettet | Fünfmal Halt vor Datenauswahl | 5× REFERENCE | – | – | Referenz klären | OK |
| 27 | Referenz G2, A hat nur G1, B bis G2 | Nur B zu G2 akzeptieren, A reparieren | INVESTIGATE | G2 | G2 · B | Bis Reparatur und Doppelprüfung | OK |
| 28 | Referenz G2, B hat nur G1, A bis G2 | Nur A zu G2 akzeptieren, B reparieren | INVESTIGATE | G2 | G2 · A | Bis Reparatur und Doppelprüfung | OK |
| 29 | G2, B verändert und Prüfsummen passend neu berechnet | Nur A stimmt mit der Referenz überein | INVESTIGATE | G2 | G2 · A | Bis Reparatur und Doppelprüfung | OK |
| 30 | G1, zwei vollständige G2 ohne Bestätigung | Nur G1 auswählen | VERIFIED | G1 | G1 · A+B | G2 vorläufig | OK |
| 31 | G2, Wiederangebot der ursprünglichen G1 | Rückstufung abweisen, G2 erhalten | VERIFIED · ROLLBACK | G2 | G2 · A+B | Alte Eingabe abgewiesen | OK |
| 32 | G2, Checker aus G1 in B | Nur A zu G2 akzeptieren | INVESTIGATE | G2 | G2 · A | Bis Reparatur und Doppelprüfung | OK |
| 33 | G2, abweichendes Festivaljahr und ID in B | Nur A zu G2 akzeptieren | INVESTIGATE | G2 | G2 · A | Bis Reparatur und Doppelprüfung | OK |
| 34 | G2, unbekanntes Format in B | Nur A zu G2 akzeptieren | INVESTIGATE | G2 | G2 · A | Bis Reparatur und Doppelprüfung | OK |
| 35 | G2, anderer Vorgänger in B | Nur A zu G2 akzeptieren | INVESTIGATE | G2 | G2 · A | Bis Reparatur und Doppelprüfung | OK |
| 36 | G2 bestätigt, beide Speicher nur bis G1 | Keine Nutzdaten, kein Rückfall | NO_COPY | G2 | – | Vollsperre | OK |
| 37 | G1, zwei per Barriere zeitgleich gestartete Schreiber | Zwei Rückgaben G2, eine neue Generation | VERIFIED | G2 | G2 · A+B | Keine Kopiensperre | OK |
| 38 | G1, jüngerer Schreiber kommt vor verspätetem zum Zug | Späten Schreiber abweisen, Artikel 125 in G2 | VERIFIED · Artikel 125 | G2 | G2 · A+B | Alte Eingabe abgewiesen | OK |
| 39 | G2, bestätigter Vorgang erneut mit Erwartung G1 | G2 idempotent zurückgeben | VERIFIED | G2 | G2 · A+B | Keine Kopiensperre | OK |
| 40 | G1, neue Quelle unmittelbar vor Bestätigung | Alten Entwurf sperren, danach nur aktuellen Stand speichern | VERIFIED · SOURCE_CHANGED | G1 | G1 · A+B | G2 vorläufig | OK |
| 41 | G1, Wiederherstellung während G2 nur in A vorliegt | Vollständig G1 lesen | VERIFIED | G1 | G1 · A+B | G2 vorläufig | OK |
| 42 | G1, Reparatur von B bricht beim Schreiben ab | Nur A lesbar, erneute Reparatur möglich | INVESTIGATE → repariert | G1 | G1 · A | Bis Reparatur und Doppelprüfung | OK |
| 43 | G1, nicht inventarisierte temporäre Datei in A | Nur B akzeptieren | INVESTIGATE | G1 | G1 · B | Bis Reparatur und Doppelprüfung | OK |
| 44 | G2, Archivkanal in B statt Normalkanal | Nur A akzeptieren | INVESTIGATE | G2 | G2 · A | Bis Reparatur und Doppelprüfung | OK |
| 45 | G1, Datei in A nach Prüfung von G2 entfernt | Bestätigung verhindern | VERIFIED | G1 | G1 · A+B | G2 vorläufig | OK |
| 46 | 540 Entscheidungen, Wiedererkennung und drei neue Schlüssel | 543 Einträge, 0 Doppelmeldungen, 0 neue Recherchen | VERIFIED · 543 | G2 | G2 · A+B | Keine Kopiensperre | OK |
| 47 | G1, danach fehlgeschlagene Pflichtprüfung | G2 erhält den letzten Erfolg von G1 | VERIFIED | G2 | G2 · A+B | Keine neue Quellenbestätigung | OK |
| 48 | G1, belegter Konflikt aus der Laufauswahl | G2 mit Sperre speichern, Löschen durch Folgeimport verhindern | IDENTITY_CONFLICT | G2 | G2 · A+B | Konflikt klären | OK |
| 49 | Erster Import ohne separates Entscheidungsregister | G1 als unvollständig erhalten | INCOMPLETE | G1 | G1 · A+B | Fehlende Belege | OK |
| 50 | Leere Quelle, anderer Ursprung, falsche Kommentarzuordnung oder widersprüchliche Entscheidung | Keine Nutzgeneration bestätigen | INITIALIZED | G0 | – | Kein Nutzstand | OK |
| 51 | Erstimport ohne Recherche bzw. ohne Konfliktnachweis | Zweimal Unvollständigkeit erkennen | 2× INCOMPLETE | G1 | G1 · A+B | Fehlende Belege | OK |
| 52 | G1, Verlust von Artikel, Original oder Versuchen, Zeitgleichheit, veränderte Ersterkennung, Scheinerfolg oder Revisionszyklus | Siebenmal G1 beibehalten | 7× VERIFIED | G1 | G1 · A+B | Keine Kopiensperre | OK |
| 53 | Erstimport nach A abgebrochen | G0 bleibt ohne Nutzdaten, danach wiederholbar | INITIALIZED | G0 | – | Kein Nutzstand | OK |
| 54 | G1, verwaister zusätzlicher Kommentar | Keine neue Generation | VERIFIED | G1 | G1 · A+B | Keine Kopiensperre | OK |

## 6. Korrekturlauf zur fachlichen Kontinuität am 16.12.2026

**Auslöser.** Die unabhängige Codex-Nachprüfung „Phase-09G-Teil5B-Zustandsmigration-2026-12-16“ bestätigte die 54 bisherigen Szenarien und alle 72 Beobachtungen. Zehn weitere Versuche belegten, dass beide intakten Kopien gemeinsam einen fachlich falschen Folgestand bestätigen konnten. Der Fehler ließ sich im Labor vollständig reproduzieren. Daraus folgt keine Aussage über einen Schaden im echten Monitorbetrieb.

### Fehler A – fehlgeschlagener Abruf

Der [09F-Monitor](../scripts/rockharz_checker/runner.py) stellt bei `ERROR_BASELINE_PRESERVED` den vorherigen Status wieder her und aktualisiert im Rohzustand nur `lastCheckAt`, `lastResult`, `lastFailedCheck` und `lastError`. Das wurde mit einer synthetischen Verschiebung um 15 Minuten und anschließend leerem Quellenordner überprüft. Die [09F-Projektion](../scripts/rockharz_checker/workflow_state.py) entfernt `lastError`, Fehlergrund und Anfragedetails. Aus `lastFailedCheck` bleibt nur `checkedAt`.

Bisher verglich der [Migrationsprototyp](../scripts/tests/private_migration_fixture.py) bei einem Fehler den Erfolgsschnappschuss vollständig, mehrere andere Felder aber nur auf Vorhandensein oder zeitliche Reihenfolge. Der Ersterkennungszeitpunkt wurde nur bei beidseitig vorhandenem Schlüssel verglichen. Das reichte nicht aus.

Jetzt gilt für Fehlerstände eine Positivliste der drei verbleibenden Diagnosefelder. Alle übrigen Checkerfelder einschließlich der Menge ihrer Schlüssel und aller verschachtelten Werte müssen kanonisch mit dem bisherigen Stand übereinstimmen. Eine neue Fehlermeldung darf eine eigene Laborgeneration erhalten. Die letzte vollständige fachliche Bestätigung bleibt erhalten. Bei einem späteren echten Erfolg können Änderungen entfallen und neue Datenstände eintreffen. Haben zwischen zwei Importen sowohl ein Erfolg als auch ein Fehler stattgefunden, muss der belegte erfolgreiche Zwischenstand zuerst importiert werden.

Für Recherchen gilt eine eigene Zeitfolge. Bereits bekannte Spotify-, Identitäts- und Bildprüfstände dürfen nicht still verschwinden. Geänderte Rechercheergebnisse erfordern beim bisherigen Vorschlag eine gestiegene Versuchszahl und eine fortgeschrittene Versuchszeit im belegten Speicherintervall. Ein unveränderter Versuchszähler oder ein bloß geändertes Datum reicht dafür nicht aus. Parallel zu einem Fehler akzeptiert das Labor außerdem einen gesonderten, zeitlich nachvollziehbaren Review mit passendem Ergebnis. Ohne neuen Versuch sind dabei nur Review, Status, Aktualisierungszeit und Wiederholungsschutz veränderlich. Die vorhandene Projektion liefert maschinell prüfbare Indizien. Die Echtheit einer Rechteprüfung, eines Versuchs oder der handelnden Person erfordert im Betrieb weitere unabhängige Nachweise.

### Fehler B – vorab entschiedene Schlüssel

Der alte Vergleich schützte Beobachtungen und das Vorhandensein des Registers. Er erfasste keinen Schlüssel, der ausschließlich im separaten Register vorhanden war. Bei einem späteren ersten Auftreten konnte deshalb eine frühere Ablehnung als PENDING erscheinen.

Der neue Abgleich prüft jeden früheren Registerschlüssel, unabhängig von Präsenz, Erfolg oder Fehler des Folgeabrufs. Für einen bisher unbeobachteten Schlüssel müssen dieselbe Zustimmung oder Ablehnung erhalten bleiben. Eine neue Beobachtung mit einem Übergang von PENDING reicht als Begründung für die Ersetzung einer früheren Vorentscheidung nicht aus. Zuerst muss die Vorentscheidung unverändert in den Beobachtungsbestand gelangen. Danach erlauben [load_decisions und record_observations](../scripts/rockharz_checker/editorial.py) einen ausdrücklich nachvollziehbaren Wechsel. Der alte Verlauf bleibt als Präfix erhalten. Der neue Übergang muss am bisherigen Entscheidungswert beginnen, zeitlich nach dem vorherigen Versuch liegen und zum neuen Registerwert führen. Bei abweichendem oder rückdatiertem Verlauf stoppt der Import.

Eine neue Revision kann den Erstzeitpunkt übernehmen. Für eine bereits entschiedene neu eintreffende Revision sind der eigene Registerschlüssel und ein eigener, neuer Verlauf ab PENDING erforderlich. Der Test weist sowohl kopierte Genehmigungs- als auch Ablehnungshistorien zurück. Der Prototyp akzeptiert auch eine eigenständig belegte Entscheidung mit demselben Ergebnis wie die frühere Fassung.

### Reproduktion und beide Nachläufe

Die Skripte und ihr Labor wurden vor jedem Start mit dem Original byteweise verglichen. Alle drei Programme liefen je Durchgang in frischen Verzeichnissen. Beide Nachläufe ergaben in jeder Reihe leere `unexpected`-Listen und für alle 29 Einzelwertungen `passed=true`. Die Ergebnisse beider Nachläufe stimmen fallweise überein. G1 bezeichnet die bei Ablehnung erhaltene vorige Generation, G2 die Übernahme eines zulässigen Folgestands.

| Reihe | Vorher | Nachlauf 1 | Nachlauf 2 | Abweichungen vor Korrektur |
|---|---:|---:|---:|---|
| GegenprobeMigration | 11/21 | 21/21 | 21/21 | 4–11, 14 und 19 |
| Monitorprobe | 1/4 | 4/4 | 4/4 | 2, 3 und 4 |
| Entscheidungsprobe | 2/4 | 4/4 | 4/4 | 2 und 4 |

| Eingriff | Vorher | Beide Nachläufe |
|---|---|---|
| 4 gelöschte Ersterkennung, 5 ausgeblendete offene Beobachtung | G2 | G1, FAILED_CHECK_CHANGED_STATE |
| 6 vorgezogener Artikelstand, 7 vorgezogene Datenänderung | G2 | G1, FAILED_CHECK_CHANGED_STATE |
| 8 andere Kandidatenversion, 9 vorgezogene Veröffentlichung | G2 | G1, FAILED_CHECK_CHANGED_STATE |
| 10 entfernter Spotify-Status | G2 | G1, LOST_RESEARCH_FIELD |
| 11 entfernter Rechteprüfstatus | G2 | G1, LOST_IMAGE_STATUS |
| 14 und 19 fehlende Vorab-Ablehnung nach Fehler bzw. Erfolg | G2 | G1, LOST_REGISTER_ENTRY |

Die vertiefenden Monitor- und Entscheidungsproben betreffen dieselben Ursachen. Sie sind keine fünf weiteren unabhängigen Fehler. Nach Wiederöffnung blieb die Ablehnung in allen vier Entscheidungsfällen bei der ersten Beobachtung REJECTED.

### Dauerhafte Zusatztests und Grenzen

Neun zusätzliche [Testmethoden](../scripts/tests/test_private_migration.py) prüfen den echten synthetischen Fehlerpfad, acht Manipulationen der Checkerfelder, verlorene und unbelegte Rechercheangaben nach Erfolg oder Fehler, gesonderte Recherche, Review und spätere Erfolgsfolge, Verlust oder Ersatz beider Vorentscheidungsarten, falsche Ersetzung beim Erstkontakt, Rückdatierung, belegte Wechsel in beide Richtungen und eigene Revisionsentscheidungen. Die negativen Varianten öffnen das Register erneut und vergleichen den vorherigen vollständigen Zustand, beide Kopien, die JSON-Dateien sowie die Referenzdatei bytegenau. Danach muss sich ein gültiger Folgeimport auf Grundlage einer intakten Quelle bestätigen lassen. Die Tests reparieren keinen realen Altbestand.

Der gezielte Endlauf bestand mit 30/30 Methoden in 37,235 s. Alle 54 ursprünglichen Szenarien mit 72 Beobachtungen einschließlich Häufigkeit blieben unverändert. Alle acht Wiederanläufe endeten bei G2. Die bestehende Migration von 540 auf 543 Beobachtungen erzeugte keine Doppelmeldung. Der unabhängige 09F-Wiederanlauf von 540 auf 541 ist eine separate Prüfung.

**Regression auf dem Korrekturstand.** Alle 433 früheren Testnamen sind enthalten. 442 Python-Tests bestanden in 484,329 s, 485,078 s einschließlich Prozessstart. Alle neun JVM-Suiten hatten dieselben 90 Testnamen und Ergebnisse wie in der Nachprüfung. 89 bestanden, der bekannte Test für symbolische Windows-Verzeichnislinks blieb übersprungen. Kompilierung dreier Testsuiten 6,078 s, JVM-Testprozess 29,484 s, gesamter lokaler Vergleich 43,910 s. Signierte Testkette und Offline-Neustart bestanden. Alle 81 lokalen HTTP-Antworten entsprachen bei Anzahl, Nutzbytes und Bildwiederverwendung dem Erstlauf in Abschnitt 5.

Die erneut bytegleich kopierten Datenschutzprüfungen vom 15.12.2026 bestanden mit 23/23, 5/5 und 6/6. Von vier öffentlichen Beispielen blieben alle Meldungen gleich. Drei positive ZIP-Archive waren bytegleich, bei einer technischen Störung wurde kein öffentliches Archiv erzeugt. Eine vollständige manuelle Prüfung erneuerte den Datenstand, die Zeitplanstörung blieb sichtbar. Die gemeinsame Textentscheidung bleibt offen.

**Nachweise zum Korrekturlauf.** Die unabhängigen Originale der Nachprüfung vom 16.12.2026 liegen unverändert außerhalb des Repositorys. Im ignorierten Verzeichnis `build/phase09g/migration-korrektur-20261216-171707/` enthalten `vorher/`, `nachher-1/`, `nachher-2/` und `datenschutz/` die geprüften Kopien, Laufzeiten, Quellstände und Einzelwerte. `Vorher-Nachher.md` zeigt alle 29 Wertungen. `Vergleich.json`, `Szenarien.json`, `Regression.json`, `Kotlinvergleich.json`, `Abruf.json`, `Beispielvergleich.json`, `Integritaet.json` und `Pruefbericht.md` dokumentieren den Endstand. Die unabhängige Prüfung bestätigte die zehn Korrekturen und führte zum zweiten Korrekturlauf in Abschnitt 7.

## 7. Zweiter Korrekturlauf zu Rechercheentscheidungen am 16.12.2026

### Befund

Die unabhängige Codex-Nachprüfung „Phase-09G-Teil5B-Zustandsmigration-Korrektur-2026-12-16“ bestätigte die Behebung aller zehn früheren Abweichungen. Die zusätzlichen Befunde betreffen die Vorschläge in `research.json`. Das allgemeine Entscheidungsregister in `private.json` bleibt unverändert.

Der [lokale Prototyp](../scripts/tests/private_migration_fixture.py) prüfte die Fortsetzung einer redaktionellen Entscheidung bei einem erfolgreichen Vergleich unvollständig. Bei einem fehlgeschlagenen Abruf konnte bereits ein nachgewiesener Rechercheversuch eine gleichzeitige redaktionelle Änderung verdecken. Zwei getrennt rücklesbare Kopien konnten dadurch denselben fachlichen Fehler enthalten.

| Folgeprobe | Bisher unzulässigerweise übernommen | Jetzt gesperrt durch |
|---|---|---|
| 5 | Ablehnung auf offen zurückgesetzt | `LOST_REVIEW` |
| 6 | Ablehnung still durch Genehmigung ersetzt | Fehlende Inhaltsbindung, bei vorhandenem Hash zusätzlich Prüfung des Originals |
| 7 | Abgelehnter Vorschlag ohne Entscheidungsstatus | `REVIEW_MISMATCH` |
| 8 | Abgelehnter Vorschlag mit positivem Prüfvermerk | `REVIEW_MISMATCH` |
| 9 und 15 | Neuer Versuch samt unbelegter Genehmigung nach Erfolg bzw. Fehlversuch | Eigener Freigabenachweis unabhängig von Zähler und Abruf |

In 6, 9 und 15 fehlte bereits der Hash (`MISSING_PROFILE_HASH`). Die vertiefende Freigabeprobe 2–4 enthält mehr Angaben. Auch dort stoppte der Import zuverlässig (`APPROVAL_PROOF`). Diese drei Fälle vertiefen dieselben Befunde.

### Fachliche Regeln für jede Band

| Vorgang | Zulässige Fortsetzung | Anlass zum Anhalten |
|---|---|---|
| Vollständiger Vergleich oder Abruffehler | Vorhandene Entscheidung unverändert mitführen. Die Regeln aus Abschnitt 6 gelten weiter. | Unbelegter Wechsel, Verlust eines Eintrags oder Widerspruch zwischen Status und Prüfvermerk |
| Recherche und Rechercheergebnis | Für bestehende Vorschläge gestiegene Versuchszahl und spätere Versuchszeit im Speicherintervall. Spotify-, Identitäts- und Bildprüfungen gesondert nachweisen. | Bloße Zeitangabe, versetzter Zähler ohne Beleg, Verlust des Wiederholungsschutzes oder Ableitung einer Entscheidung aus dem Versuch |
| Offener Vorschlag | `PENDING_REVIEW` oder `MANUAL_REVIEW_REQUIRED` mit `UNREVIEWED`. Separates Bearbeiten eines offenen Profils bei Erfolg mit neuer Aktualisierungszeit und Hash möglich. | Rückfall einer Entscheidung auf offen. Veränderter Profilauszug bei gleichem Hash |
| Ablehnung | `REJECTED` mit `REJECTED`. Ein erstes zeitlich belegtes Veto zum unveränderten offenen Vorschlag bleibt aus dem Altformat übernehmbar. Bei Umkehr einer Genehmigung oder geändertem Inhalt Original mit Prüfperson, Zeitpunkt und begründetem Veto verlangen. | Fehlende oder widersprüchliche Angaben, Rückdatierung oder alleiniger Statuswechsel |
| Genehmigung und Neubeurteilung | `APPROVED` mit `APPROVED` und Profilhash. Neue Genehmigung oder neue Fassung nur mit passendem Original und bestandener Prüfung von Identität, Profil und genehmigter Prüfsumme. | Fehlender Beleg, fremde Band, alte Genehmigung für geänderten Inhalt oder alleiniger neuer Zeitstempel |
| Übernahmevermerk | `APPLIED` mit `APPROVED` bleibt erhalten. Neuer Vermerk erst nach bestätigtem `APPROVED` für dieselbe Fassung, mit ursprünglicher Prüfzeit, passendem Original und späterem Übernahmezeitpunkt. | Direkter Sprung zur Übernahme, fehlendes Original oder andere Profilfassung |

`validate` prüft die Statuspaare und Zeitgrenzen auch beim Einlesen. `continuity` und `check_research` prüfen für jeden Folgestand die Fortsetzung der gespeicherten Daten. `check_review` bewertet die Entscheidung separat. Neue Entscheidungen liegen nach dem vorigen Speicherzeitpunkt und den bisherigen Vorschlagszeiten, frühestens beim neuen Versuch und spätestens beim aktuellen Recherchespeicherstand. Der Monitorzeitpunkt und der Recherchezeitpunkt dürfen auseinanderliegen. Eine spätere Recherche darf einen früheren unveränderten Prüfvermerk weiterführen.

### Aussagekraft der Projektion

[public_state](../scripts/rockharz_checker/workflow_state.py) kürzt das Profil und den Prüfvermerk. Ein historischer Status mit passendem Vermerk lässt sich erhalten, aber die Projektion allein kann keine Profilübernahme autorisieren. Der Laboreingang hält ein tatsächlich mitgegebenes Original nur im Arbeitsspeicher. Er vergleicht seine Projektion mit dem gespeicherten Zustand und prüft das Original vor dem Schreiben sowie vor Bestätigung erneut. Bei neuer Genehmigung gilt die unveränderte [verify_proposal_approval](../scripts/rockharz_checker/band_research.py). Weder Prüfperson noch Notiz oder vollständiges Profil werden dafür in die Kopien ergänzt. Aus einem gekürzten Altbestand lässt sich kein fehlendes Original erzeugen.

Die [Regressionstests](../scripts/tests/test_private_migration.py) nutzen die vorhandenen Funktionen zum Ablehnen, Genehmigen, Bearbeiten und Verifizieren. Eine Bearbeitung kann die alte Freigabe entwerten (`APPROVAL_INVALIDATED`). Dieser Zwischenstand ist in der bisherigen Projektion nicht als gültige Entscheidung darstellbar. Bis zur nachgewiesenen Neubeurteilung bleibt die bestätigte Fassung erhalten. Der Übernahmevermerk ist simuliert. Die Echtheit der handelnden Person und eine tatsächliche Profilübernahme sind außerhalb des Nachweises.

### Eigene Prüfungen

Neun zusätzliche Testmethoden decken beide Ausgangsentscheidungen, fehlende und widersprüchliche Vermerke, Wechsel mit und ohne neuen Versuch, Zeit- und Inhaltsbindung, die Weiterverwendung einer alten Freigabe, gemischte Register, Übernahme und ausdrückliche Neubeurteilung ab. In 24 negativen Varianten wurde die Installation in einem frischen Python-Prozess geöffnet. G2, beide Kopien, Inventar, Referenz, Rechercheergebnis und Wiederholungsschutz blieben erhalten. Der nächste korrekte Folgestand erreichte G3. Auch die positiven Folgen mit getrennten Zeiten und einem Neustart liefen durch.

| Unveränderte unabhängige Programme | Vorher | Endlauf 1 | Endlauf 2 |
|---|---:|---:|---:|
| Folgeprobe | 11/17 | 17/17 | 17/17 |
| Freigabeprobe | 2/5 | 5/5 | 5/5 |
| Mischprobe | 2/2 | 2/2 | 2/2 |
| Frühere GegenprobeMigration | bereits unabhängig bestätigt | 21/21 | 21/21 |
| Monitorprobe | bereits unabhängig bestätigt | 4/4 | 4/4 |
| Entscheidungsprobe | bereits unabhängig bestätigt | 4/4 | 4/4 |

Alle vorhandenen Abweichungslisten der Nachläufe waren leer. Bei der Mischprobe wurden beide Einzelergebnisse ausgewertet. Nur die echte synthetische Neubeurteilung bestand die Prüfung des vollständigen Originals in der Freigabeprobe. Keine der fünf gekürzten Fassungen bestand sie.

- Die 39 gezielten Migrationstests bestanden in 75,515 s. Alle 54 Szenarien und 72 Einzelbeobachtungen stimmten mit den Referenzen überein, einschließlich acht Abbruchpunkten mit Wiederanlauf, Konkurrenz, Referenzverlust, getrenntem Rücklesen und Reparatur. Die Wiedererkennung ergab 540 → 543 Einträge ohne Doppelmeldung oder erneuten Rechercheaufruf.
- Python 3.12.14 bestand 451/451 Tests in 548,348 s, darunter alle 442 bisherigen Namen und 36 Datenschutztests. Kein Fehler und keine Auslassung. Unabhängige Datenschutzprüfungen lokal mit 23/23, 5/5 Prozessfällen und 6/6 Zusatzfällen bestanden. Der separate Wiederanlauf ergab 540 → 541 ohne Doppelmeldung.
- Neun JVM-Suiten offline mit 89 bestandenen Tests und einer Auslassung bei symbolischen Verzeichnislinks unter Windows. Alle 90 bisherigen Testnamen und Ergebnisse erhalten. Drei Suiten neu übersetzt, sechs aus unverändertem, abgeglichenem Bytecode ausgeführt. Die signierte lokale Updatekette samt Offline-Neustart und alle 81 HTTP-Abrufe bestanden. Die fünf Übertragungsmengen blieben unverändert.
- Vier unveränderte Betriebsmeldungen, drei bytegleiche Archive mit ausschließlich `status.json`, kein öffentliches Archiv beim Abruffehler. Die lokale Vorschau bestand auch separat bei 360 und 960 Pixeln. Die redaktionelle Entscheidung bleibt offen.

Der unabhängige Bericht vom 16.12.2026 verbleibt außerhalb des Projekts. Die eigenen lokalen Belege liegen unter `build/phase09g/migration-korrektur2-20261216-182221/`. Dort dokumentieren `Vorher-Nachher.md`, `Vergleich.json`, `Szenarien.json`, `Integritaet.json` und `Pruefbericht.md` die Einzelwerte, Laufzeiten und den Vergleich mit den Referenzen.

### Unabhängige technische Abnahme am 16.12.2026

**Codex hat den lokalen Migrationsprototyp nach beiden Korrekturläufen abgenommen.** Quelle ist der außerhalb des Repositorys verwahrte Bericht „Phase-09G-Teil5B-Zustandsmigration-Korrektur-2-2026-12-16“, Nachpruefung.md vom 16.12.2026. Die zweimaligen Nachläufe bestätigten fallweise 17/17 Folgeproben, 5/5 Freigabeproben, beide Mischläufe sowie 21/21, 4/4 und 4/4 der früheren Prüfgruppen. Die sechs neuen und die zehn früheren Fehler sind behoben.

- **10/10 Doppelproben.** Bei zwei Bandprofilen mussten Genehmigung und Veto gemeinsam wechseln. Nach Erfolg und Fehlversuch blieben unvollständige, rückdatierte, falsch gebundene oder unmittelbar vor Bestätigung verschwundene Belege gesperrt. In allen acht abgewiesenen Fällen blieben Referenz und vorheriger Stand erhalten. Der nächste vollständig belegte Versuch gelang. Beide gültigen Wechsel wurden jeweils gemeinsam bestätigt.
- **6/6 Profilwechsel.** Geändertes Herkunftsland und eine nur im Original vorhandene geänderte Beschreibung wurden mit alter Genehmigung abgewiesen, auch bei neu berechnetem Hash. Eine ausdrückliche Neubeurteilung erlaubte die neue Fassung. Keine gekürzte Fassung genügte für eine echte Profilfreigabe.
- **Bestätigter Umfang.** 451/451 Python-Tests, 39 gezielte Testmethoden mit 54 Szenarien und 72 Einzelbeobachtungen, neun JVM-Suiten mit 89 bestandenen Tests und einem bekannten Windows-Skip für symbolische Verzeichnislinks. Signierte lokale Kette, Offline-Neustart und 81/81 HTTP-Abrufe bestanden. Alle 675 geschützten Dateien unverändert und 764 Arbeitspfade bestätigt. Drei positive Beispielarchive unverändert, keines bei Störung.

Die Abnahme gilt ausschließlich für die synthetische lokale Erprobung. Echte Profilübernahme, Migration von Betriebsdaten, physisch getrennte Sicherung, redaktionelle Freigabe der Texte, Gestaltung und produktive Veröffentlichung sind davon nicht erfasst.

## 8. Grenzen und nächste gemeinsame Entscheidung

- Zwei getrennte Verzeichnisbäume auf demselben Windows-Rechner belegen die getrennte Rücklesbarkeit. Hardwareausfall, Verlust des Rechners, gemeinsame Administratorrechte, Stromausfall, Korruption der Dateisysteme und physische Unabhängigkeit sind damit ungeprüft. Ein Abbruch im Versuch ist eine ausgelöste Ausnahme. Ein echter Prozessabsturz kann weitere Arbeitsreste hinterlassen.
- Die SQLite-Referenz ist die **angenommene** vertrauenswürdige Instanz. Manipulierte Einzelquittungen, Lücken oder ein falscher Schlüssel werden erkannt. Eine vollständige gemeinsame Rücksetzung von Referenz samt Zeiger und Kopien auf einen früheren korrekt signierten Stand lässt sich lokal ohne einen zusätzlichen unabhängigen aktuellen Anker nicht erkennen. Das Testverfahren schützt keine echte Schlüsselablage. Es prüft weder eine verteilte Sperre noch die Echtheit eines realen GitHub-Ausgangsstands.
- Die Quellensperre gilt für kooperierende Laborschreiber mit demselben Transport. Die Referenztransaktion serialisiert konkurrierende Bestätigungen. Das beweist keine belastbare Reihenfolge externer Festivalquellen. Für den Betrieb müssen daher der [Auswahlmechanismus](PHASE_09G_LAUFAUSWAHL.md), Herkunft, Laufversuch, geschützter Kanalstand und letzter vollständiger Quellenvergleich unabhängig verifiziert bleiben.
- Die Kopien sind private Testverzeichnisse mit unverschlüsselten synthetischen Daten. Vor einem Betrieb sind abgetrennte Prozesse, Zugriffsschutz, getrennte Lese-, Schreib-, Prüf- und Reparaturrechte, Verschlüsselung, Schlüsselrotation, Aufbewahrung und kontrollierte Löschung erforderlich. Ausgabe- und Fehlerwege einschließlich öffentlicher Artefakte sind dann erneut zu prüfen.
- Vor einer späteren Umstellung Alt-Schreiber anhalten, vollständige Quelle samt privaten Zusatzbelegen inventarisieren, Konflikte klären, externe Ursprungsreferenz festhalten und separat wiederherstellbare Kopien prüfen. Den eingefrorenen Ausgangsstand als Nachweis erhalten. Einen Vergleich ohne Versand im Schattenbetrieb ausführen, Entscheidungsschlüssel, Quellenfortschritt und Meldemengen abgleichen. Nur einen Schreiber zulassen. Bei Zweifel anhalten und den letzten bestätigten Stand untersuchen. Keine leere Initialisierung und keine parallele Weiterführung zweier Register.
- Unter [0 € Zusatzkosten](PHASE_09G_TEIL_5B_NULLKOSTEN.md) zuerst prüfen, ob bereits geeignete getrennte Speichermedien und eine unabhängig geschützte Referenz verfügbar sind. Eine zeitweise getrennte zweite Sicherung passt zu Variante C, wenn sie bei jeder Bestätigung verfügbar und rücklesbar ist. Bei Abwesenheit pausiert die Bestätigung. Variante B setzt zusätzlich durchgehend erreichbare, unabhängig geschützte Systeme, verlässliche Überwachung, Signierplatz und nachgewiesene Kostensperre voraus. Hardware, laufende Zusatzkosten und tatsächliche Verfügbarkeit sind offen. Keine Neuanschaffung und kein kostenpflichtiger Dienst sind vorausgesetzt. Ohne Nachweis bleibt es beim lokalen Versuch.
- Offen sind die gemeinsame Prüfung der vier unveränderten Betriebsmeldungen und des Bedienentwurfs sowie die [Betriebs- und Infrastrukturentscheidung](PHASE_09G_BETRIEBSVERGLEICH.md). Erst anschließend die gewählte Variante planen. Nutzer bestätigen jede Übernahme selbst. Kein Pilot ohne gesonderte Freigabe. Phase 09G bleibt offen.

**Quellen und Belege.** Unabhängiger Codex-Bericht „Phase-09G-Teil5B-Datentrennung-Korrektur-2026-12-15“, Nachprüfung vom 15.12.2026, außerhalb des Repositorys. Eigene lokale Belege vom 16.12.2026 liegen im ignorierten Verzeichnis `build/phase09g/private-migration-20261216-163947/`. Dort enthalten `Pruefmatrix.json` und `Migrationslauf.txt` die Einzelfälle, `extern/` die bytegeprüften Kopien samt Ergebnissen und `Pruefbericht.md` den Abschlussvergleich. Reproduktion im isolierten Projekt mit der vorhandenen Python-Prüfumgebung per `python -B -m unittest discover -s scripts/tests -p test_private_migration.py -v`. Die optionale Umgebungsvariable `RHZ_MIGRATION_MATRIX=1` protokolliert ausschließlich synthetische Fallnummern, Referenz, verfügbare Seiten und Ergebniscode.
