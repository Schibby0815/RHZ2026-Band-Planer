# Phase 09G – Lokale Prüfung der signierten Updatekette

**14. Dezember 2026.** Auf dem Entwicklungsstand `ed1bbae` hat die Host-JVM einen vom Festivalmonitor erzeugten und vom Python-Publisher signierten Kandidaten übernommen. Nach Abschalten des lokalen Servers öffnete eine neue Instanz des App-Paketspeichers denselben Stand. Die unabhängige Abschlussabnahme von 09F liegt vor. Die Stundenfolge und die Prüfung neuer offizieller Spielzeiten und Autogrammstunden bleiben Betriebsaufgaben.

## Unabhängig geprüfter Stand aus Teil 1

| Bereich | Geprüfter Stand |
|---|---|
| Quellen → Kandidat | `rockharz_checker.runner.execute_check` vergleicht geprüfte Quellen mit einer Basis, erhält stabile IDs, validiert den Kandidaten und schreibt Bericht, Änderungen und Datei-SHA-256. Im lokalen Versuch stieg die Datenversion 2027 von 1 auf 2. Die Version und die Jahresdatei 2026 blieben gleich. |
| Redaktion und Recherche | Eine offene konkrete Änderung kann bereits einen technisch gültigen Kandidaten ergeben. Eine abgelehnte konkrete Änderung sperrt den ganzen Kandidaten. Unabhängige Recherche darf weiterlaufen. Die Entscheidung über einen redaktionellen Hinweis ist von der Entscheidung über eine Datenänderung getrennt. Die getestete Band-, Spotify- und Bildrecherche erstellt Vorschläge. Eine ungeklärte Identität oder Bildlizenz erfordert Nachprüfung. |
| Signierung | `publish_rockharz_package.py` und `rockharz_checker/signing.py` validieren den Bestand, stempeln das Zieljahr, binden Nutzdateien über Pfad, Größe und SHA-256 und signieren die exakten Indexbytes mit Ed25519. Der Publisher prüft das erzeugte Paket vor der Ausgabe. Der separate Modus `--verify-only` bestand mit dem öffentlichen Einmalschlüssel. |
| Erkennung und Annahme | `OnlineUpdateManager` prüft Index und Signatur vor den Nutzdaten. `OnlinePackageVerifier` prüft Kanal, Schlüsselstatus, Sequenz, Dateibindungen, Schema sowie die Kontinuität zum aktuellen Bestand. Vor der Aktivierung werden die Bestätigung über den Indexhash und das Paket erneut geprüft. `LocalPackageStore` verwaltet Staging, aktiven Stand, Rückfall, lokalen Medienbestand und eine dauerhafte Untergrenze gegen Rückschritte. |
| Archiv-Test-App | Eigene Keyliste, Kanal `archive_test` und Transport aus eingebetteten Testressourcen, einschließlich Offline- und Fehlerfällen. Die Python-Regression verifizierte die signierten Referenzpakete bis #14. Eine neue unveröffentlichte Archivsequenz wäre frühestens **#15**, zusätzlich gelten Jahresversions- und Kontinuitätsprüfungen. |
| Normale App | Debug und Release enthalten die Produktions-HTTPS-Basis-URL mit Pfad `/RHZ2026-Band-Planer/data/`, einen leeren Schlüsselring und eine gesperrte Übernahme. Der gebündelte Stand zählt als **#1**. Eine erste inhaltliche Aktualisierung braucht mindestens **#2**. Die syntaktische Publisher-Untergrenze 1 allein genügt für eine Änderung nicht. Der Test injizierte den öffentlichen Testschlüssel ausschließlich in die Host-Prüfung. |
| Bereitstellung | Auf `master@ddbca29` liegen Monitor, Signierbibliothek und Indexschema im Automatikbestand. Die Publishing-CLI und der auf dem Entwicklungsbranch vorbereitete Publish-Workflow fehlen dort. Selbst der vorbereitete Workflow gibt den Signierbefehl bisher lediglich aus. Es gibt dort keinen ausgeführten Kandidatendownload, Signierschritt oder Pages-Deploy. |

## Durchlauf und Belege

1. Der Host-Test kopierte die gebündelte Basis in ein frisches Verzeichnis unter `build/phase09g/kette-*`. Lokale WordPress-Fixtures enthielten ausschließlich im Versuch die neue Band **Klanglabor Testensemble**. Sämtliche Quellenantworten für diese Änderung stammten aus Dateien.
2. Der erste Monitorlauf meldete genau ein `NEW_BAND` und einen offenen Änderungsschlüssel. Nur das temporäre Testregister erhielt für diesen Schlüssel ein simuliertes `APPROVED`. Vor der Testsignatur stimmten die vollständigen 49 Dateihashes des ersten Berichts, des erneut geprüften Berichts und des tatsächlichen Kandidaten überein. Das echte Entscheidungsregister blieb unverändert.
3. Der reguläre Publisher erzeugte `site/data/package_index.json`, seine Signatur und 49 Nutzdateien. Der kanalspezifische Test nutzte den Wert `production` mit der wegwerfbaren Identität `local-09g-test-only`. Der Schlüssel wurde im Testprozess erzeugt und dem Signierer im Prozessumfeld übergeben. Im Testfeed stehen ausschließlich Index, Signatur und Nutzdateien. Es wurde kein privater Schlüssel als Nachweis aufbewahrt.
4. Ein nur an `127.0.0.1` gebundener statischer HTTP-Server lieferte die Indexdateien. Erst nach gültiger App-Indexprüfung wurden die gebundenen Dateien abgerufen. Der Kotlin-Verifizierer prüfte das vollständige Paket gegen die Ausgangsdaten. Ein falscher Bestätigungshash ließ den Speicher leer. Mit dem richtigen Hash wurde #2 aktiv. Nach Abschalten des Servers las ein neuer Store die Band offline ohne ungeprüftes Bandbild. Für die bereits aktive Sequenz stimmten alle Bindungen mit dem gespeicherten Index überein.
5. Derselbe Monitor sah beim Vergleich mit dem nun signierten Testbestand `NO_CHANGES` und erzeugte keinen weiteren Kandidaten. Der Test hat den lokalen Transport und den App-Verifizierer zusammen ausgeführt. Der HTTPS-Transport von Android, der Compose-Dialog, Android-Berechtigungen, Alarmzustellung und der tatsächliche Pages-Endpunkt wurden in diesem Durchlauf nicht auf einem Gerät ausgeführt.

| Ausgeführte Prüfung | Ergebnis | Dauer |
|---|---:|---:|
| Vollständige Python-3.12.10-Suite | 196 bestanden, 0 übersprungen | 105,496 s |
| Acht einschlägige Host-JVM-Suiten über `:app:testDebugUnitTest` | 88 bestanden, 1 übersprungen, 0 fehlgeschlagen | Gradle 23 s |
| Darin Python-Publisher → HTTP → Kotlin → Offline-Speicher | 1 bestanden | 4,038 s |
| Zusätzlicher Python-CLI-Lauf `--verify-only` | gültig gegen temporären Public Key und Basisstand | 0,420 s |

Windows verweigerte das Erstellen eines symbolischen Verzeichnislinks für `testDirectoryValidation_rejectsSymbolicDirectoryLinks`. Dieser eine Fall bleibt auf einem Host mit Symlink-Recht erneut auszuführen. Die JVM-Zahlen betreffen die acht ausgewählten Suiten. Die Erstprüfung dauerte 35 s und ergab zwei Fehler. Ein historischer JVM-Test erwartete 16:30 für eine Fixture, die nur den Beginn 16:00 nennt. Jetzt verlangt er eine leere Endzeit und prüft zusätzlich den belegten Zeitraum 18:00–18:45 eines zweiten Termins. Der erste Testschlüssel war in einer vom lokalen OpenSSL nicht akzeptierten PEM-Darstellung kodiert. Der Integrationstest verwendet jetzt die PKCS#8-Ausgabe des JDK. Nach den Korrekturen bestanden zwei Zwischenläufe mit je 21 Tests in je 21 s. Die Tabelle zählt den letzten, erweiterten Lauf. Es wurde kein GitHub-Workflow gestartet.

Maschinenlesbare Belege unter `build/phase09g/teil1-20261214/`: `python.json` und `jvm.json` mit Einzelzeiten sowie `nachweis.json` mit dem genauen Pfad des lokalen Testfeeds, Testindex-SHA-256 und den geschützten Git-Bäumen. Der zusätzliche CLI-Test nutzte `test-keyring.json` aus demselben Verzeichnis.

### Reproduktion im Entwicklungscheckout

Unter PowerShell `RHZ_09G_TEST_PYTHON` auf den absoluten Pfad einer vorhandenen Python-3.12-Umgebung setzen, die Ed25519 mit dem vorhandenen Kryptografieanbieter oder OpenSSL unterstützt. Das JDK der bestehenden Gradle-Konfiguration verwenden. Der Interoperabilitätstest wird ausdrücklich durch diese Variable eingeschaltet.

```powershell
$env:RHZ_09G_TEST_PYTHON = (Resolve-Path 'build/phase09f/python312/python.exe').Path
.\gradlew.bat --offline :app:testDebugUnitTest --tests '*Phase09GLocalUpdateChainTest' --rerun
```

Der Test protokolliert sein neu angelegtes Arbeitsverzeichnis. Dort stehen die Berichte für Ersterkennung, simulierte Freigabe und Wiederholung, der öffentliche Schlüssel, der statische Feed, das HTTP-Zugriffsprotokoll und der separat gespeicherte Offline-Bestand. Ein neuer Durchlauf verwendet einen neuen Schlüssel und Ordner. Den Feed ausschließlich lokal verwenden.

## Erfolgs- und Fehlerfälle

| Szenario | Beobachtetes Ergebnis |
|---|---|
| Neue synthetische Band | Eindeutige Event- und Band-ID, ein offener Vorschlag, nach lokaler Testentscheidung null offene Vorschläge. Kein erfundenes Bandfoto. |
| Bestehender Auftritt wechselt von 08:00–08:20 auf 08:10–08:30 und von Dark Stage auf Rock Stage | Der Python-Test erkannte genau `TIME_SHIFT` und `STAGE_SHIFT` für dieselbe Event-ID. Mitternacht und die 06:00-Festivaltagsgrenze sind separat abgedeckt. |
| Mehrdeutiger Alias, Ersatz oder fehlende Band | Manuelle Prüfung bei unsicherer Identität. Eine belegte Absage kann separat verarbeitet werden. Aus fehlenden Einträgen folgt keine bestätigte Absage. Ersatzauftritte erhalten keine geerbten Favoriten, Erinnerungen oder unbelegten Slots. |
| Quellenausfall, widersprüchliche Running Orders, PDF/Grafik ohne belastbare Termine | Fehler bzw. manueller Prüfauftrag. Bereits freigegebene Daten bleiben erhalten. |
| Profil- und Bildrecherche | Getrennte Offline-Fixtures prüfen Anbindung, Spotify-Mehrdeutigkeit, unabhängige Wiederholung nach Fehlern, gesperrte Motive und Rechte. Keine externe Live-Recherche für die synthetische Band. |
| Fehlende Datei, gleich lange manipulierte Datei, falsche Signatur, unbekannte Schlüssel-ID, falscher Kanal, Sequenz unter der Sicherheitsgrenze | Der App-Verifizierer verwarf alle Varianten des neu signierten Pakets vor der Aktivierung. |
| Identische Sequenz, Abbruch, Rückfall, Offline-Neustart | Identische Bindungen der aktivierten #2 sind aktuell. Die vorhandenen JVM-Tests prüfen veränderten Inhalt bei gleicher Sequenz, Zeigerwechsel-Abbruch sowie Rückfall auf den letzten gültigen Stand mit erhaltener Sicherheitsgrenze. |
| Wiederholte Quelle nach Testveröffentlichung | Kein erneuter Kandidat. |

## Anforderungen aus Teil 1

**Für eine spätere Automatisierung geeignet** sind eindeutige Zeit- oder Bühnenänderungen eines bereits identifizierten Auftritts, wenn Jahr, stabiler Eventschlüssel, Bühne, Kalenderdatum, Festivalzeitzone und Anfang/Ende plausibel sind und die offiziellen Quellen übereinstimmen. Änderungen gegen den letzten verifizierten Stand berechnen und Auswirkungen auf Erinnerungen vor der Nutzerbestätigung anzeigen.

**Redaktionell zurückstellen** sind mehrdeutige Band- oder Eventidentitäten, mehrere mögliche Slots, unklare Ersatzbeziehungen, widersprüchliche Jahres- oder Bühnenangaben, schwer auswertbare Anhänge und ungeklärte Bildrechte. Neu angelegte Identitäten und neue Medienfreigaben benötigen ihre eigenen Nachweise. Die bisherige Sperre bei einer abgelehnten konkreten Änderung gilt für den gesamten Kandidaten.

In Teil 1 akzeptierte der Publisher ein frei gewähltes Verzeichnis. Die Sequenzprüfung hing vom mitgegebenen Vorgänger ab, vorhandene Ausgaben konnten ersetzt werden. Daraus entstanden die unten geprüften Anforderungen an eine inhaltsgebundene Freigabe, einen dauerhaften Kanalstand, ein frisches Ziel und die Wiederaufnahme nach einem Abbruch.

Erst für die später freigegebene Bereitstellung einen eigenen Pages-Artefaktbaum mit `data/` verwenden. Den Build aus geprüftem Stand und Deploy trennen, nur gebundene Dateien aufnehmen, frühere signierte Fassungen revisionssicher verwahren und die veröffentlichte HTTPS-Antwort erneut gegen Index und Signatur prüfen. Mischstände aus neuem Index und alten CDN-Dateien müssen zu sicherem Abbruch und Wiederholbarkeit führen. Nur der Deploy-Job benötigt die Pages-/OIDC-Schreibrechte und das geschützte Environment. Schlüsselrotation und Vertrauensanker der normalen App vor öffentlicher Aktivierung gesondert prüfen. [GitHub-Dokumentation zu Pages-Workflows](https://docs.github.com/en/pages/getting-started-with-github-pages/using-custom-workflows-with-github-pages).

## Ausgangsliste für die gemeinsame Oberflächenprüfung

Diese Ausgangsliste stammt aus der Quelltextprüfung von Teil 1. Die inzwischen vorliegenden Gerätebefunde und die tatsächlich offenen Schritte stehen am Ende dieses Berichts.

| Oberfläche | Vorhanden | Gemeinsame Entscheidung |
|---|---|---|
| Start und manuelle Suche | `MainActivity` startet nach erfolgreichem lokalem Laden eine Hintergrundprüfung. Im Drei-Punkte-Menü steht „Nach Festival-Updates suchen“. | Status bei gesperrtem Endpunkt, Offlinebetrieb und Suchvorgang unterscheiden. |
| Vorschau und Nutzerauswahl | `OnlineUpdateDialog` zeigt Paketnummer, Änderungen nach Typ, betroffene Favoriten und Erinnerungshinweise. Aktionen „Jetzt aktualisieren“, „Änderungen ansehen“, „Später“. | Reihenfolge, Kurzansicht und eigener sichtbarer Updateindikator. |
| Historie und Details | „Änderungen“ ist ein eigener Tab. „Änderungen ansehen“ im Menü öffnet denselben Tab. | Position im Menü und optional einschaltbare technische Detailansicht in den Einstellungen. |
| Medien und Testpakete | Kein eigener Vorschauzähler für neue/geänderte Bandfotos. Die Testauswahl übernimmt die definierte Reihenfolge, #11 folgt derzeit nach #14. | Fotos verständlich benennen und Paketnummern numerisch sortieren. |
| Ausgeblendete Autogrammfavoriten | `FavoritesScreen` enthält den Hinweis samt Einblendaktion sowohl für eine leere sichtbare Auswahl als auch für den Mischfall mit sichtbaren Konzerten. | Sichtbarkeit und Bedienbarkeit beider vorhandener Fälle am Gerät prüfen. |

### Abhakliste für den späteren Pixel-10-Termin

- [ ] **Vor jeder einzelnen Installation, jedem Paketwechsel und jedem Gerätetest** je Variante und Festivaljahr alle vorhandenen Favoriten mit Ereignistyp, aktuelle Auswahl, Paketstand, Einstellungen, Design, Erinnerungsvorlauf, Benachrichtigungsstatus und Autogrammstundenfilter dokumentieren.
- [ ] Je Variante einen zusätzlichen, bisher unmarkierten Favoriten setzen, mit Jahr und Event festhalten und den Sollbestand erneut dokumentieren.
- [ ] Normale App und Archiv-Test-App getrennt starten. Manuellen Menüweg und automatische Prüfung abgleichen. Bisherigen aktiven Stand festhalten. Den Einmal-Testfeed aus diesem Versuch ausschließlich im Host-Labor belassen.
- [ ] Im Archiv-Test nur einen vom vorhandenen Stand aus zulässigen Übergang auswählen. Wenn bereits #14 aktiv ist, für einen neuen Übergang ein separat freigegebenes Folgepaket abwarten. Die gespeicherten Benutzerdaten beibehalten.
- [ ] Vorschau, „Später“, erneut manuell öffnen, Bestätigung und Änderungshistorie beurteilen. Betroffene Favoriten und erwartete Erinnerungsänderungen einschließlich abgesagter Auftritte einzeln prüfen.
- [ ] Reihenfolge #10 bis #14, Beschreibung von Bildänderungen, Platz für das Updatesymbol und gewünschte technische Detailansicht gemeinsam vergleichen.
- [ ] Autogrammfavoriten ausblenden und wieder einblenden. Mischfall mit Konzertfavoriten und ausschließlich ausgeblendete Autogrammfavoriten prüfen.
- [ ] Nach Installation, Paketwechsel und vollständigem Offline-Neustart sämtliche dokumentierten Zustände mit dem Sollbestand vergleichen. Anschließend ausschließlich selbst gesetzte Testfavoriten entfernen und den Endbestand dokumentieren.

Der Pixel 10 bleibt für die gemeinsame manuelle Abnahme reserviert. Automatisierte Gerätetests gehören auf ein getrenntes Testgerät. Persönliche Gesehen-Markierungen, Nachbestätigung der Favoriten von 2026, Abreiserückblick, geschätzte Live-Minuten und jahresübergreifende Statistik bleiben vorgemerkt. 2025 bleibt historischer Test- und Sicherungsbestand. Die öffentlichen Sicherheits-, Datenschutz- und Betaprüfungen gehören zu Phase 10, die finale Veröffentlichung zu Phase 11.


## Teil 2 – Lokale Veröffentlichungsfreigabe

Der Monitor schreibt mit `--record-provenance` eine lokale Lauf-ID, den Git-Commit, einen Digest des tatsächlich geladenen Checker-Quellbestands, den vollständigen Basisdigest sowie den SHA-256 des Berichts. Er vergleicht Quell- und Basisstand vor und nach der Ausführung. Das ermöglicht auch die Prüfung eines lokalen Entwicklungsstands mit Änderungen gegenüber HEAD. Eine externe CI-Attestierung ist ein gesonderter Schritt.

Der Publisher hat vier getrennte Operationen. Die bestehenden Hilfen `python scripts/publish_rockharz_package.py <operation> --help` zeigen die Argumente.

| Operation | Wirkung |
|---|---|
| `init` | Richtet einen neuen Kanal genau einmal ein. Im Kanalregister stehen der getrennte öffentliche Prüfschlüssel für die Freigabe und der öffentliche Paketschlüssel, der Pfad des verbindlichen Entscheidungsregisters und der geprüfte Ausgangsdigest. Schon die Erstregistrierung vergleicht den vollständigen Dateibestand mit der im Code gebundenen Referenzprüfsumme. Produktionsbasis ist der gebündelte Stand #1, Archivbasis ist das mit dem vorhandenen öffentlichen Archivschlüssel verifizierte Paket #14. |
| `prepare` | Ermittelt den Vorgänger aus dem Kanalregister und prüft den letzten exportierten Bestand. Ein privater Kandidatensnapshot muss mit sämtlichen Monitor-Prüfsummen übereinstimmen und Schema- und Kontinuitätsprüfungen bestehen. Das Ergebnis ist ein neuer kanonischer UTF-8-Freigabebeleg. |
| `publish` | Rekonstruiert den vollständigen Beleg, verlangt bytegenaue Gleichheit und eine gültige externe Ed25519-Freigabesignatur. Der Paketschlüssel muss dem im Kanal hinterlegten öffentlichen Schlüssel entsprechen. Die unveränderten Nutzbytes werden signiert, der Veröffentlichungszeitpunkt steht im signierten Index. Signatur, Freigabe, vollständige Paketdateien und Sequenz werden transaktional gespeichert. |
| `export` | Rekonstruiert eine bereits gespeicherte Sequenz aus denselben signierten Bytes. Freigabesignatur, Datei-Inventar, Paketsignatur und Nutzdaten werden erneut geprüft. Ausgegeben wird nur eine frische Generation unter `KANAL/packages/SEQUENZ/data/`. Ein bestehendes Ziel wird abgewiesen. |

Die getrennte Freigabestelle prüft Bericht und Differenz zum letzten gültigen Stand und signiert die **exakten Belegbytes** mit ihrem eigenen Ed25519-Schlüssel. Die Signaturdatei enthält die 64 binären Signaturbytes. Der Publisher nimmt ausschließlich den Paketprivatschlüssel über die eigens benannte Prozessvariable entgegen. Der Host-JVM-Test führt die gesamte Befehlsfolge mit zwei temporären Schlüsselpaaren aus. Der unabhängige Lesemodus `--verify-only` benötigt weiterhin nur den öffentlichen Schlüsselring. Historische Archivgeneratoren bleiben auf Testkennungen und Sequenzen #1 bis #14 begrenzt.

**Redaktion und mögliche Automatisierung.** Der Freigabebeleg bindet Jahr, Datenversion, Kanal, nächste Paketnummer, Vorgängersequenz und -digest, Herkunft, sämtliche Dateien und das Entscheidungsregister. Jede konkrete Änderung braucht `APPROVED`. Offene Prüfaufträge und abgelehnte konkrete Änderungen blockieren das komplette Paket. Ein abgeschlossener, abgelehnter redaktioneller Hinweis kann neben einer unabhängig genehmigten Änderung bestehen. Rein informative Hinweise wie die noch ausstehende Running Order erzeugen allein keine Sperre. Geänderte Dateien, ein anderer Monitorlauf oder ein verändertes Entscheidungsregister erfordern eine neue Prüfung.

Als mögliche spätere Vereinfachung weist der Beleg eindeutig zuordenbare Zeit-/Bühnenverschiebungen gesondert aus. Voraussetzungen sind dieselbe Band-, Festival- und Eventidentität, gleicher Festivaltag, bekannte Bühnen, vollständige plausible Zeitspannen, eine offizielle Running-Order-Quelle und ein bereits angesetzter Auftritt. Unklare Identitäten, Ersatzbands, unsichere Absagen, Quellenkonflikte und ungeklärte Medienrechte bleiben redaktionell. Diese Klassifikation erteilt keine Freigabe.

**Unterbrechung und Betrieb.** SQLite serialisiert kooperierende Publisher desselben lokalen Kanals. Vor dem Commit bleibt die letzte Sequenz gültig. Nach dem Commit lässt sich ein ausgebliebener Export mit `export` wiederholen. Die Ausgabe wird in einem eigenen temporären Verzeichnis aufgebaut und unter der Sequenz sichtbar gemacht. Bei vorhandenem oder beschädigtem Ziel Vorgang anhalten und den Zustand getrennt untersuchen. Nicht neu initialisieren. Der nächste Lauf muss genau die nächste Sequenz verwenden. Für die spätere Bereitstellung ausschließlich das geprüfte Verzeichnis `data/` auswählen. Register, Testberichte und Freigabeunterlagen bleiben privat.

**Vertrauensgrenze und nächster Schritt.** Die lokale Autorität setzt einen dem Herausgeber vorbehaltenen, dauerhaften Speicher auf einem lokalen Dateisystem voraus. Wer dessen Datenbank, Prüfschlüssel oder ausführbaren Code ersetzen kann, kontrolliert die Vertrauensbasis. Das Labor erlaubt für unabhängige Tests ausdrücklich neue Wurzeln. Für GitHub die einzige zulässige Wurzel/Identität je Kanal fest konfigurieren, geschützte Schlüsselrotation und unabhängigen Abgleich mit dem letzten veröffentlichten Index einrichten. Eine abgelaufene Actions-Cachekopie genügt nicht. Vor einem Deploy Herkunft über Repository, Run-ID, Versuch, Commit und Artefaktdigest unabhängig prüfen. Wiederherstellung auf frischem Runner, Sicherung gegen Rollback, endliche Aufbewahrung und CDN-Mischstände mit isolierten Schlüsseln nachweisen. Der bestehende Workflow gibt nur einen historischen Beispielbefehl aus.

### Gerätebefund vom 14. Dezember 2026

Der unabhängig dokumentierte Pixel-10-Termin bestätigte Offline-Neustart und Favoritenerhalt sowie den Hinweis auf zwei ausgeblendete Autogrammstunden neben sichtbaren Konzerten. Der Archiv-Verlauf nannte Bildänderungen „Programmstatus geändert“, #11 erschien hinter #14. Die normale App zeigte den gesperrten Online-Endpunkt bei manueller Suche zweimal an. Bei kurzen, parallelen Auftritten im historischen 2025er Archiv wurden Uhrzeiten abgeschnitten. Der Systemwecker war registriert. Die tatsächliche Alarmzustellung, der reine Autogrammfavoritenfall und ein neuer Paketwechsel ab #14 bleiben offen. Für den nächsten Gerätetermin gilt die Benutzerdatenprüfung aus TESTPLAN.md. Gestaltung, echte HTTPS-Übernahme der normalen App und gemeinsame manuelle Abnahme sind offen.

### Lokale Wiederholung

Im Entwicklungscheckout mit dem vorhandenen Python 3.12 `python -m unittest discover -s scripts/tests -p "test_*.py"` ausführen. Für die neuen Freigabefälle allein genügt das Muster `test_release_gate.py`. Für den Host-JVM-Durchlauf die Testvariable und den Gradle-Aufruf aus dem Abschnitt „Reproduktion im Entwicklungscheckout“ verwenden. Die synthetische Erstregistrierung prüft dieselben Ausgangsdigests wie der reguläre lokale Aufruf. Der Archivtest baut seine neue #15 in einem temporären Verzeichnis auf. Der separate Prüfmodus kann das signierte Paket mit dem öffentlichen Testschlüssel auch nach Ende des Signierprozesses prüfen.

Vor der späteren CI-Übernahme eine Wiederherstellungsübung mit den freigegebenen Register- und Exportkopien durchführen. Für einen abgebrochenen Export nur die schon registrierte Sequenz exportieren und den SHA-256 des Index mit dem gesicherten Stand vergleichen. Versionssprünge, eine zweite Registrierung desselben Kanals und eine abweichende Ausgangsprüfsumme sind jeweils Fehler.

### Ergebnis des Abschlusslaufs am 14. Dezember 2026

| Prüfung | Ergebnis | Dauer |
|---|---:|---:|
| Python 3.12.10, vollständige Regression | 216 bestanden, 0 Fehler, 0 übersprungen | 191,671 s |
| Darin Freigabe und Wiederanlauf | 20 Tests bestanden | 43,434 s summierte Methodenzeit |
| Darin historische signierte Archivkette #1–#14 | bestanden | 2,526 s |
| Darin echte Monitorlogik mit synthetischer Zeit- und Bühnenverschiebung | bestanden | 0,923 s |
| Acht Host-JVM-Suiten | 88 bestanden, 0 Fehler, 1 übersprungen | Gradle 35 s |
| Darin Monitor → Freigabe → Signatur → HTTP → App-Bestätigung → Offline-Neustart | bestanden | 8,098 s |
| Erneute Verifikation mit separatem Prozess und öffentlichem Testschlüssel | bestanden | 0,469 s |

Im ersten Python-Lauf bestanden 213 von 214 Tests in 162,883 s. Die neue Archivfixture übergab den signierten Vorgänger #14 als gebündelte Basis und wurde wegen der beiden zusätzlichen Indexdateien abgewiesen. Mit dem vorgesehenen Parameter für veröffentlichte Vorgänger bestanden 214 Tests in 162,419 s. Nach zusätzlicher Prüfung der gespeicherten Freigabesignatur bestanden 215 Tests in 173,684 s. Der letzte Lauf umfasst zusätzlich die veränderte, weiterhin schemagültige Ausgangsbasis vor der Erstregistrierung. Der frühere Durchlauf der acht Host-Suiten dauerte 30 s, davon entfielen 7,661 s auf die Integration. Die Windows-JVM konnte den symbolischen Verzeichnislink mangels Betriebssystemrecht nicht erzeugen. WSL war nicht installiert, Docker und Podman waren nicht auf dem Suchpfad verfügbar. Es wurde kein Workflow ausgeführt.

Maschinenlesbare Einzeldauern und Nachweise liegen im ignorierten Verzeichnis `build/phase09g/` in `teil2-gesamt.json` und `teil2-nachweis.json`.

## Fortsetzung in Teil 3

Die unabhängige Prüfung bestätigte Teil 2 einschließlich der zusätzlichen synthetischen Folgepakete. Die Übernahme auf einen frischen Runner und der Schutz gegen ältere gültige Sicherungen sind im Folgebericht dokumentiert. [Wiederherstellung und Pages-Vorbereitung](PHASE_09G_WIEDERHERSTELLUNG.md).
