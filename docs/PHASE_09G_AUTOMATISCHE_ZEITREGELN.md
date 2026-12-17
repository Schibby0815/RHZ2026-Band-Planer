# Phase 09G Teil 5A – Spielzeitänderungen im lokalen Beobachtungsmodus

> Lokale Prüfnachweise liegen unter `build/phase09g/` und sind in einer Git-Kopie nicht enthalten. Die nachfolgenden Pfade zu diesen Nachweisen sind relativ zu diesem Verzeichnis.

Stand 15. Dezember 2026. Betriebsziel des Projektinhabers ist Variante B unter einer verbindlichen Zusatzkostengrenze von 0 Euro. Variante C bleibt für die manuelle Signierung und Bereitstellung verfügbar. Eine künftige automatische Entscheidung betrifft die Paketvorbereitung auf Betreiberseite. Über ein angebotenes Update entscheidet weiterhin jeder App-Nutzer. [Infrastrukturentscheidung](PHASE_09G_INFRASTRUKTUR_ENTSCHEIDUNG.md)

## Zweiter Korrekturlauf vom 15. Dezember 2026

Die unabhängige Prüfung bestätigte die elf Korrekturen der Regel v2 und fand drei weitere Widersprüche. Vor dem zweiten Eingriff ließen sich alle drei mit neu signierten synthetischen Berichten direkt und über die CLI reproduzieren. Jede CLI-Ausführung gab `AUTO_ELIGIBLE` mit Exitcode 0 zurück.

| Fall | Ursache | Entscheidung der Regel v3 |
|---|---|---|
| 36 · ABC beginnt nach dem Konzert | Die beiden Quellenabbildungen konnten denselben unzutreffenden Zeitraum enthalten. | Der offizielle Beginn und das Ende müssen mit den validierten Daten der Kandidatenedition übereinstimmen. Ein Konzert am 7. Juli bei gemeldetem Beginn am 8. Juli sperrt das Paket mit `FESTIVAL_PERIOD`. |
| 37 · Unmögliche Julitage | Die Prüfung betrachtete nur das Jahrespräfix. | Die Regel verlangt zwei echte Kalendertage in ISO-Schreibweise, im Zieljahr und in chronologischer Reihenfolge. Der 32. und 35. Juli ergeben `BLOCKED` mit `FESTIVAL_PERIOD`. |
| 42 · Offene Zeitänderung fehlt | Der Beobachter wertete zusätzliche offene IDs aus, erkannte aber eine ausgelassene Pflicht-ID nicht. | Aus Änderungen, Metadaten und den aktuell vorhandenen oder weitergeführten redaktionellen Hinweisen wird die offene Menge rekonstruiert. Fehlt eine Pflicht-ID, ergibt das `BLOCKED` mit `OPEN_REVIEWS`. |

Eine gültige, deklarierte Änderung des Festivalzeitraums kann redaktionell geprüft werden. Der Abgleich verwendet hierfür die neue Edition. Die Paketvalidierung prüft die zugeordneten Festivaltage einschließlich der bestehenden Grenze um 06:00 Uhr. Wenn das Festival-ABC beide Datumswerte als `null` meldet, liegt keine veröffentlichte Zeitspanne aus dieser Quelle vor. Ein einzelner fehlender Wert, eine leere Liste oder ein ungültiges Kalenderdatum ist ein technischer Fehler.

Eine korrekt als offen geführte Zeitverschiebung kann weiterhin eine Empfehlung erhalten. Zusätzliche unbekannte Hinweise erfordern laut Entscheidung des Projektinhabers manuelle Prüfung. Fehlende Pflicht-IDs, doppelte IDs, veraltete oder bereits entschiedene Einträge und unbekannte konkrete Änderungs-IDs sperren das Gesamtpaket. Ein fortgeführter Artikelhinweis muss als vorhandene Beobachtung zur gespeicherten Artikelrevision der Ausgabe gehören. Eine nachträgliche ausdrückliche Ablehnung sperrt auch einen Kandidaten, dessen Monitoraufnahme noch den früheren offenen Stand zeigt.

14 dauerhafte Regressionstests decken die drei Fehlentscheidungen und ihre Grenzfälle ab. Dazu gehören Schaltjahre, Kalender- und Datentypfehler, die zulässige leere ABC-Auskunft, eine echte Metadatenkorrektur im synthetischen Monitorlauf, genehmigte Änderungen, fehlende oder doppelte Pflicht-IDs sowie aktuelle und weitergeführte Hinweise. Die Namen stehen im Abschlussbericht.

Die Entscheidungsregel trägt `rhz-time-observer-v3`. Neue Test-Fixtures verwenden ausdrücklich das Belegformat `rhz-time-observer-v2`. Die bekannten Kennungen v1 und v3 sind für formgleiche signierte Belege älterer Aufrufer zugelassen, die ihre Regelkennung als Schemafeld eintragen. Für jede Kennung gelten dieselbe Signatur-, Lauf-, Inventar- und fachliche Prüfung. Die sechs gespeicherten Belege werden mit ihren ursprünglichen Signaturen geprüft. Bericht und Einzelergebnisse (lokal `teil5a-korrektur2-20261215-193525/Abschlussbericht.md`)

## Erster Korrekturlauf vom 15. Dezember 2026

Der Ausgangsstand bei `ed1bbae` reproduzierte elf falsche Empfehlungen in 41 unabhängig entworfenen Gegenproben. Jede der elf manipulierten Berichtskopien war mit dem temporären Schlüssel erneut bestätigt. Nach der Korrektur ergeben alle elf `BLOCKED`. Die übrigen 30 Entscheidungen entsprechen weiterhin ihrer Vorgabe.

| Gegenprobe | Ursache der früheren Empfehlung | Zusätzliche Prüfung |
|---|---|---|
| 6 | Das im Quellbeleg behauptete Jahr genügte. | Das tatsächlich erkannte Bandjahr muss passen. Tagesliste und Festivaldaten werden dem Zieljahr zugeordnet. Eine leere Autogrammseite darf noch Angaben aus einem Vorjahr tragen. |
| 14 | Die Anzahl der Änderungen blieb ungeprüft. | Getrennte ganzzahlige Zähler für Änderungen und Metadaten müssen der jeweiligen Listenlänge entsprechen. |
| 15 | Das Statusjahr war nicht an die Edition gebunden. | Status, Bericht, Erfolgsaufnahme und die Paketedition werden abgeglichen. |
| 16 | Die Versionen im Status blieben unberücksichtigt. | Beide Versionsangaben werden gegen Vorgänger und Kandidat geprüft. |
| 17 | Nur die äußeren Prüfzeitpunkte wurden verglichen. | Letzte Prüfung, letzter Erfolg und Erfolgsaufnahme gehören zum selben Lauf. Datenänderung und Veröffentlichung behalten ihre eigenen Zeitpunkte. |
| 18 | Ein inaktiver Beobachtungseintrag galt als ausreichend. | Jede aktuelle Änderung benötigt eine Beobachtung mit `present = true`. |
| 19 | Das Fehlen einer Beobachtung blieb unbemerkt. | Die vorhandenen konkreten Beobachtungen des Zieljahrs müssen genau die gemeldeten Änderungen abdecken. |
| 20 | Der Inhalt eines Eintrags wurde nicht mit der Änderung verglichen. | Identität, Werte, Quelle, Änderungsart und Erkennungszeit werden gegen den Bericht geprüft. |
| 21 | Der Ablehnungsstatus war als möglicher Erfolg zugelassen. | Eine gemeldete Ablehnung sperrt das Paket. Eine konkrete Ablehnung im Entscheidungsregister wirkt auch bei älterem Berichtsstand. |
| 22 | Für die Hinweisliste fehlte die Gegenrechnung. | Der Hinweiszähler muss ganzzahlig sein und der tatsächlichen Listenlänge entsprechen. Boolesche Werte sind für sämtliche Zähler unzulässig. |
| 24 | Event-ID und Band-ID wurden geprüft, der angezeigte Künstlername blieb frei. | Der vorhandene Aliasresolver muss Bericht und Beobachtung eindeutig derselben Band-ID zuordnen. |

Die strengeren fachlichen Regeln tragen die Version `rhz-time-observer-v2`. Der Beobachter akzeptiert synthetische Belege mit den ausdrücklich bekannten Schemaständen v1 und v2. Beide durchlaufen dieselbe Prüfung von Signatur, Berichtshash, getrennt ausgewähltem Lauf, Versuch, Commit, Quellinventar und Kanalkopf sowie sämtliche aktuellen Konsistenzregeln. Unbekannte Schemastände werden gesperrt. Die sechs gespeicherten Entscheidungen stimmen im vollständigen JSON mit ihren Referenzen überein, abgesehen vom Feld `ruleVersion`.

Die fünf betroffenen Projektdateien sind der Beobachter, seine Tests, die Fixture für synthetische Kandidaten, dieser Bericht und der Entwicklungsfahrplan. Die Fixture berechnet nach absichtlich veränderten Kandidatenbytes auch den zugehörigen Digest im Erfolgsstatus. Die Ganzpaketentscheidung, die beiden Simulationskennzeichen und die manuelle Veröffentlichung gelten weiterhin. Die unabhängige Abnahme des korrigierten Standes steht aus.

### Eigene Prüfung des korrigierten Standes

334 Python-Tests bestanden in 300,656 s einschließlich Prozessstart. Alle 313 bisherigen Testnamen sind enthalten. 21 weitere Tests sichern die Monitorwidersprüche, strikte Datentypen, zulässige Namensschreibweisen, den Inventardigest, die leere Vorjahres-Autogrammquelle und die Versionsbindung ab. Neun Host-JVM-Suiten ergaben 89 bestandene Fälle und einen übersprungenen Windows-Verzeichnislinktest. Die lokale Updatekette einschließlich Offline-Neustart und alle 81 HTTP-Abrufe bestanden. Alle Dateigrößen entsprechen der Referenz. Auch 24 Aktualitätsszenarien mit 396 Reihenfolgen, fünf ungültige Eingaben sowie je 12.960 Minuten auf beiden Berliner Zeitpfaden bestanden.

Ein lokaler Versuch erzeugte WinError 5 durch ein beim Umbenennen noch offenes Datei-Lesehandle. Nach dem Schließen gelang die Umbenennung. Für die früheren Fehler bleibt der verursachende Prozess offen. Die drei Prüfumgebungen für Vorversuche und der finale Belegsatz bleiben getrennt. Der vollständige Bericht enthält die 41 Vergleichszeilen, die Testnamen, die Laufzeiten und den Bestandsabgleich. Abschlussbericht (lokal `teil5a-korrektur-20261215-185910/Abschlussbericht.md`) · Finale Einzelnachweise (lokal `teil5a-korrektur-20261215-185910/abnahme/`)

## Was der Beobachter entscheidet

`rhz-time-observer-v3` liest den Vorgänger, den vollständigen Kandidaten, den Monitorbericht und das ausgewählte Entscheidungsregister. Zusätzlich erhält er den unabhängig ausgewählten Kanalkopf, einen öffentlichen **Test**schlüssel und einen signierten **synthetischen Beobachtungsbeleg**. Dieser bindet den Quellenprüfzeitpunkt, die unabhängig vorgewählte synthetische Lauf-ID, Versuch, Commit, Quellinventar und die vor/nach der Ausführung gemessenen Arbeitsbytes, die Herkunfts- und Vollständigkeitsangaben der Quellen, die Running-Order-Seite, die Deklaration weiterer Inhalte, Festival-ID, Sequenz und SHA-256 der Eingaben. Der erwartete Kopf und der öffentliche Prüfschlüssel müssen aus der getrennten Vertrauensstelle stammen. Für Teil 5A spielt die lokale Fixture diese Stelle. Ein unabhängiger realer Runner und die tatsächliche Herkunft einer offiziellen Webseite werden hier nicht attestiert.

Die Funktion `observe` liefert JSON mit Regelversion, Festival-ID/Jahr, Kanal, Sequenzen, SHA-256 beider Inventare, veränderten Pfaden und Prüfbefunden. Für bewertbare Auftritte enthält es IDs, Ausgangs- und Zieldaten, beide Dauern, Verschiebung in Minuten, Quelle, Prüfzeitpunkt und deutsche Erläuterung. Bei einem beschädigten Bestand kann die Prüfung bereits vor der sicheren Zuordnung einzelner Auftritte enden. Der Bericht trägt immer `simulationOnly: true` und `releaseAuthorized: false`. Kein Aufruf vom produktiven Monitor, Publisher oder App-Code. Die bestehende Freigabe mit Einzelentscheidungen, Freigabesignatur, Paketprüfung, Signatur und Rückstufungsschutz bleibt maßgeblich.

| Ergebnis | Bedingungen / Beispiele | Konsequenz für das Paket |
|---|---|---|
| `AUTO_ELIGIBLE` | Bereits vollständig bekannte Zeiten eines aktiven BAND-Termins verschieben sich gleich weit. IDs, Effektivdauer, Bühne und Festivaltag stimmen weiter überein. Alle Quellen und die konkrete Running-Order-Zeile sind eindeutig. | Ausschließlich Empfehlung. Jeder fachliche Unterschied im Paket muss die Regel bestehen. |
| `MANUAL_REVIEW` | Erste Running Order, erstmals bekannte Zeit, neue Band, Absage, Ersatz, Bühnen-/Tageswechsel, geänderte Dauer, Autogrammstunde, deklarierte Profil-, Spotify-, Bild- oder sonstige Redaktionsänderung, offener redaktioneller Hinweis. | Das gesamte Paket geht in die Redaktion. Recherche kann Vorschläge liefern. Sie erteilt keine Freigabe. |
| `BLOCKED` | Fehlende, unvollständige oder widersprüchliche Belege, unklare IDs, falscher Kopf, ungültige Generation, Signatur, Prüfsumme, Medienrechte, Archivschutz, falsches Zeitfenster, neue/vergrößerte Überschneidung auf derselben Bühne, nicht deklarierte Änderung oder ausdrückliche Ablehnung. | Der Kandidat muss aufgeklärt oder aus dem geltenden Vorgänger neu erzeugt werden. Eine anderweitig eindeutige Zeitänderung hebt die Sperre nicht auf. |
| `NO_CHANGE` | Vollständiger erfolgreicher Vergleich; identische Nutzdateien, unveränderte Generation, leere Änderungsliste, kein offener oder sperrender Befund. | Kein neues Paket erforderlich. Ein ausgebliebener Lauf ergibt keine Aussage zum Inhalt. |

### Beispiele für die Redaktion

| Beobachtung | Empfehlung |
|---|---|
| Gleiche Band auf der Rock Stage, 18:00–18:30 wird 18:15–18:45 | Automatisch geeignet, wenn die offizielle Zeile, Vorgänger und Prüfungen passen. |
| 00:15–00:45 wird 00:30–01:00 | Kann ebenfalls geeignet sein. Vor 06:00 gehört der Beginn zum vorangegangenen Festivaltag. |
| 05:40–06:10 wird 06:10–06:40 | Manueller Tageswechsel. Ein unverändert angegebener alter Festivaltag wäre technisch widersprüchlich. |
| Zwei bestätigte Verschiebungen plus Ersatzband | Beide Zeitverschiebungen bleiben im Bericht sichtbar. Der Ersatz und das Gesamtpaket gehen zur manuellen Prüfung. |
| Zeit unverändert, andere Bühne; neue Zeit plus andere Bühne; Beginn +15 und Ende +25 Minuten | Jeweils manuell. Die bisherige beratende Funktion `schedule_suggestions` konnte solche Fälle vorschlagen. |
| Zwei Konzerte laufen auf verschiedenen Bühnen gleichzeitig | Erlaubt. Führt dieselbe Änderung auf derselben Bühne zu einer neuen oder längeren Überschneidung, wird sie gesperrt. Unmittelbar angrenzende Zeitintervalle überlappen sich nicht. |
| Zusätzliches Bild mit unklaren Rechten; unbekannter Künstler im Zeitplan | Technische Sperre. Ein neues, ordnungsgemäß deklariertes Bild mit belegten Rechten bleibt redaktionell zu prüfen. |
| Abgesagter oder ersetzter Auftritt | Manuell. Eine bestehende ID gegen eine andere Identität auszutauschen verletzt zusätzlich die bestehende Bestandssicherung. Favoriten und Erinnerungen werden nicht übertragen. |

**Zeitmaß.** Die Quelldaten verwenden Berliner Ortszeit. Der Beobachter berechnet Verschiebungen und Dauer auf der UTC-Zeitachse. Linux kann die vorhandene IANA-Zeitzone verwenden. Auf dem geprüften Windows-Rechner ohne Python-TZif-Bestand wird die vorhandene dynamische Windows-Zeitzone für Berlin verwendet. In der Frühjahrs-Zeitlücke und der doppeldeutigen Herbststunde sperrt die Prüfung. Positive und negative Verschiebungen von 5, 15, 30 und 60 Minuten sowie eine kollisionsfreie Verschiebung von 180 Minuten sind synthetisch erprobt. **Empfehlung:** vor einer echten Running Order keine pauschale Maximalverschiebung festlegen. Große Änderungen können in der Vorschau auffällig gekennzeichnet werden. Die Spieldauer ist davon unabhängig: bisherige Vorschlagsgrenze sechs Stunden; darüber redaktionell prüfen, oberhalb der achtstündigen Parser-Plausibilitätsgrenze sperren.

### Geschlossene Liste für eine reine Zeitverschiebung

1. Im Zieljahr dürfen sich nur Anfang und Ende der betroffenen vorhandenen Auftritte, der vom Monitor abgeleitete Status und die zugehörige belegte Quellenreferenz ändern. Die bisherige Quellenhistorie bleibt erhalten. Der Parser liest die belegte Running Order erneut und gleicht Namen, Bühne, Tag und beide Zeiten mit dem Kandidaten ab. Mehrdeutige Zuordnungen oder voneinander abweichende Zeilen sperren.
2. Erlaubte Begleitänderungen sind die exakt folgende Datenversion, der unveröffentlichte Zeitstempel im Zieljahr, die passende Manifestzeile einschließlich Prüfsumme und die angehängten, inhaltlich gebundenen Protokolleinträge. Frühere Protokolleinträge bleiben erhalten. Eine deklarierte Zeitänderung muss dieselben Vorher-/Nachher-Werte, IDs und Quellen wie Auftritt und Protokoll haben.
3. Der echte Monitor serialisiert auch `bands.json` und `id_registry.json` neu. Als rein technische Änderung akzeptiert der Beobachter nur die vorhandene deterministische Serialisierung des bisherigen JSON-Inhalts. Geänderte Namen, Felder, Identitäten oder Spotify-Daten fallen nicht darunter. Der Schema- und Bestandsschutz sowie die Prüfung der Medienfreigaben gelten zusätzlich. Es findet keine Normalisierung signierter Dateien statt.
4. Eine gültige deklarierte weitere Fachänderung verhindert die automatische Gesamteignung. Eine ungemeldete Fachänderung sperrt. Die Bewertung gilt für den gesamten SHA-256-gebundenen Bestand. Bei einem abgelehnten konkreten Änderungsschlüssel bleibt das Paket gesperrt. Frühere redaktionelle Freigaben sind keine pauschale Freigabe einer neuen Generation.
5. Für eine spätere Trennung wären zwei neue Kandidaten aus dem **aktuellen** bestätigten Kopf erforderlich. Abhängigkeiten über Event-/Band-ID, Änderungsverlauf, Medien und Manifest vorab prüfen; jeden Kandidaten neu erzeugen, vollständig validieren und an einen eigenen Beleg binden. Nach Übernahme des ersten muss der zweite auf dessen Stand neu berechnet werden. Das Herauskopieren einzelner Dateien aus einem bereits geprüften Paket ist hierfür ungeeignet.

## Aktualitätszustand

Die getrennte Offline-Funktion `freshness` verarbeitet Ereignistyp, Abschlusszeitpunkt, Ergebnis und Vollständigkeit des Quellenvergleichs. Sie weist letzten vollständigen Vergleich, letzten automatischen und manuellen Lauf, letzten erfolgreichen automatischen Vergleich und letzten Fehlschlag getrennt aus. Datenänderung, Veröffentlichung und lokale Übernahme stammen aus ihren eigenen Nachweisen. Fehlende Informationen bleiben leer. `RECENT`, `STALE` und `UNKNOWN` beschreiben die Prüfuhr, nicht das Festivalprogramm.

| Simulierte Saison | Zielintervall | Überfällig ab |
|---|---:|---:|
| Nebensaison | 6 Stunden | 12 Stunden |
| Letzte vier Wochen | 1 Stunde | 2 Stunden |
| Festivaltage | 15 Minuten | 30 Minuten |

Ein manueller Nachhollauf um 11:59 UTC nach einem erfolglosen automatischen Versuch um 11:40 UTC machte den Datenvergleich um 12:00 UTC wieder frisch. Der letzte erfolgreiche automatische Vergleich vom Vortag blieb in allen drei Simulationen überfällig. Der letzte unabhängige reale Betriebsbefund vom 14.12.2026 um 23:22 MEZ lag bei einem sichtbaren automatischen Lauf für 34 fällige Starts. In Teil 5A gab es weder eine GitHub-Abfrage noch einen geänderten Zeitplan.

## Übertragung bei einer Zeitkorrektur

Die frühere Referenz umfasste 8.689.291 Bytes einschließlich 8.240.574 Bildbytes. Für diese neue Messung wurde ein anderer synthetischer Ausgangsbestand mit drei bereits bekannten Konzertzeiten erzeugt. Der echte Python-Monitor erzeugte die Ein- und Mehrfachänderungen. Ein Host-JVM-Test prüfte die lokal signierten Testindizes, nutzte die vorhandene App-Funktion zur Wiederverwendung von Medien und las die übrigen Antwortkörper über HTTP auf der Loopback-Adresse. Jeder geladene oder wiederverwendete Inhalt wurde an Größe und SHA-256 des Index gebunden. Ohne vorhandenen Bildbestand ist der Kaltabruf die Obergrenze; reale gebündelte, passende Bilder können schon beim ersten Update wiederverwendet werden.

| Synthetischer Abruf | HTTP-Antwortkörper in Bytes | Abrufe | Lokal wiederverwendete Bilder |
|---|---:|---:|---:|
| Vollständig, ohne passende lokale Bilder | 8.687.926 | 51 | 0 |
| Eine Verschiebung, vorhandene Bilder | 447.352 | 9 | 42 |
| Zwei Verschiebungen im gleichen Paket | 448.226 | 9 | 42 |
| Eine Verschiebung plus Austausch eines Bildes | 447.171 | 10 | 41 |
| Identische signierte Generation | 9.241 | 2 | Keine Nutzdateien angefordert |

Der Bildtausch verwendet einen **69 Byte** großen, lokal erzeugten Testpixel und kürzere beschreibende Metadaten. Deshalb ist die Zahl der Abrufe höher, die Gesamtzahl der Bytes in diesem Sonderfall trotzdem kleiner. Das ist keine Größenprognose für ein echtes Bandfoto. Die Dateien mit neuen Rohbytes bei einer reinen Verschiebung sind `json/festival_2027.json`, `manifest.json`, `changelog.json`, `bands.json` und `id_registry.json`. Die letzten beiden haben im Test nur eine neue Serialisierung. Ein neuer signierter Index und seine Signatur kommen für die Übertragung hinzu. Auch die unveränderten JSON-Dateien des anderen Jahres und des Designs werden im bestehenden Ablauf erneut abgerufen.

Gemessen wurden HTTP-Nutzbytes im Host-Test. TLS-, Header- und Funkaufwand, Pages-CDN, ein installierter Android-Transport und die Datenmenge auf einem Pixel wurden nicht gemessen. Der unabhängige Ende-zu-Ende-Hosttest prüft daneben die Bestätigung und den Offline-Neustart. Rechnerisch würde ein späterer Digest-Cache allein für die bytegleichen Dateien des anderen Jahres (38.947 Bytes) und des Designs (3.461 Bytes) bei der einzelnen Verschiebung weitere 42.408 Bytes sparen und den Abruf auf 404.944 Bytes senken. Diese Einsparung ist nicht gemessen oder implementiert. Die neu serialisierten Katalogdateien haben in dieser Generation andere Rohprüfsummen. Verifier, Downloader und App-Datenspeicher blieben in diesem Auftrag unverändert.

## Reproduktion und nächster Schritt

Python 3.12 im Checkout, ohne Netzverbindung: `python -m unittest discover -s scripts/tests -p "test_time_observer.py"`. Die vollständige Regression verwendet das Muster `test_*.py`. Für die JVM-Messung dient `Phase09GTimeTransferTest` als zusätzlicher Hosttest; die bestehende Variable `RHZ_09G_TEST_PYTHON` muss auf den lokalen Python-Interpreter zeigen. Der Test erzeugt nur unter `build/phase09g/zeitabruf-…` lokale synthetische Testfeeds. Einzel-, Mehrfach- und Bildvariante sind alternative, voneinander getrennte Versuche ab derselben Basis; sie bilden keine aufeinanderfolgende Paketfreigabe. Für einen Offline-Replay im Verzeichnis `scripts` steht `python -m rockharz_checker.time_observer --help` bereit. Wähle den erwarteten Kopf, die Laufselektion und den Prüfschlüssel getrennt vom Kandidaten. Der Replay-Beispielsatz enthält dafür `selected-head.json`, `selected-run.json` und `observer.pub`. Der CLI gibt den Bericht auf der Standardausgabe aus und meldet eine technische Sperre mit Exitcode 2.

Für Teil 5B vor jeder Einrichtung gemeinsam nachweisen: kostenlose private Ablage, wirksamer Ausgabenstopp, getrennte Lese-/Schreib- und Signierrechte, Schlüsselrotation, unabhängig geschützte Kanalreferenz, Wiederherstellung aus einer zweiten Kopie und betriebliche Erkennung ausgebliebener Quellenprüfungen. Bis zur unabhängigen Kontrolle bleibt die neue Regel rein beobachtend. Erste echte Running Order und neue Autogrammstunden stehen weiter zur Betriebsprüfung an. Geräteprüfungen folgen dem [Benutzerdaten-Testablauf](TESTPLAN.md) mit zusätzlichem Testfavoriten je Variante, Abgleich je Festivaljahr und getrennten manuellen und automatisierten Prüfungen. Freischaltung in Phase 10 und finale Veröffentlichung in Phase 11 erfordern spätere Freigaben.

### Unabhängige Nachprüfung

1. Den gespeicherten Stand `build/phase09g/teil5a-20261214` als Lesereferenz verwenden. Beispiele und Skripte für jede Wiederholung in ein eigenes Prüfverzeichnis kopieren. Der Korrekturlauf verwendet `ReplayV2.py` mit den sechs gespeicherten Belegen, einem ausdrücklich geprüften Versionswechsel und vollständigem Vergleich aller übrigen Ergebnisfelder.
2. Beim Beispiel „ersatz“ beide eindeutigen Zeitverschiebungen, die separate Absage und den Ersatz kontrollieren. Beim Beispiel „ablehnung“ muss der eine Auftritt gesperrt bleiben, während der andere seine fachliche Empfehlung behält. In beiden Fällen bleibt die Gesamtfreigabe ausgeschlossen.
3. In einer temporären Kopie Bild, Bandprofil, Festivaltag, Zeitspanne, Kanal, ausgewählten Lauf oder Beobachterbeleg einzeln ändern. Der Nachweis muss gesperrt werden. Für die inhaltliche Gegenprobe die synthetischen Belege im Testaufbau bewusst neu binden und erneut die tatsächlichen Nutzdaten kontrollieren.
4. Übertragungsnachweis je angefordertem Pfad mit Größe und lokalem SHA-256-Bestand vergleichen. Recheck derselben Generation benötigt ausschließlich Index und Signatur. Den Windows-Verzeichnislinktest auf einer später verfügbaren geeigneten Umgebung nachholen.

## Ausgangsnachweise der Regelversion v1

| Prüfung | Ergebnis | Dauer |
|---|---|---:|
| Vollständige Python-3.12-Regression | 313 bestanden, 0 Fehler, 0 übersprungen; identische 279 bestehende Testnamen und 34 neue Tests | 340,051 s |
| Acht bisherige Host-JVM-Suiten und zusätzlicher Transfertest | 89 bestanden, 0 Fehler, 1 bekannte Überspringung. Alle 89 bisherigen Namen einschließlich des übersprungenen Tests erhalten. | Gradle 42 s |
| Darin Ende-zu-Ende-Kette / neuer HTTP-Test | Bestätigung und Offline-Neustart erfolgreich / fünf Abrufvarianten erfolgreich | 12,609 s / 5,567 s |
| Sechs getrennte CLI-Replays | Jede gespeicherte Empfehlung vollständig identisch. Bei Ablehnung und fehlender Pflichtquelle Exitcode 2. | 0,551 bis 1,283 s je Prozess |

Die Einzelzeiten aller Tests stehen in Python-Nachweis (lokal `teil5a-20261214/python.json`) und JVM-Nachweis (lokal `teil5a-20261214/jvm.json`). Die lokalen Antwortgrößen je Datei (lokal `teil5a-20261214/transfer.json`), sechs Entscheidungen (lokal `teil5a-20261214/beispiele.json`), CLI-Replays (lokal `teil5a-20261214/replay.json`) und Saison-Simulationen (lokal `teil5a-20261214/aktualitaet.json`) liegen im nicht versionierten Build-Verzeichnis. Die Vergleichsprüfsumme über die 675 bisherigen geschützten Projektdateien lautet weiterhin `07AC651DF76540F1DDFA2DFF8E510CC0081B3D8A4F83CFFCA0219CE783109CA6`. Der offene Windows-Verzeichnislinktest sowie die reale Infrastruktur- und Geräteabnahme bleiben gesonderte Prüfpunkte.
