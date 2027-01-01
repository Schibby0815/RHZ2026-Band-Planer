# ROCKHARZ auf dem Raspberry Pi

**Plattformentscheidung vom 17.12.2026 · Phase 09G Teil 5B offen**
[Mobile Festivalprobe](PHASE_09G_BETREIBER_MOBIL_VORSCHAU.html) · [Gemeinsam abhaken](PHASE_09G_PI_PRUEFLISTE.html) · [Bisheriger Vergleich](PHASE_09G_BETRIEBSVERGLEICH.md) · [Fahrplan](ENTWICKLUNGSFAHRPLAN.md)

## Verbindliches Ziel für den Betrieb

Der vorhandene **Pi 4 mit 4 GB RAM und SSD, bevorzugt per LAN**, ist die zentrale Plattform. Er soll nach bestandener Leistungs- und Sicherheitsprüfung zulässige Festival-Datenpakete selbst signieren. Die private Festivalzentrale bleibt am Smartphone bedienbar. Der Windows-PC bleibt aus, ohne Wake-on-LAN oder Desktop-Fernsteuerung. Kein verpflichtender zweiter Signaturserver, keine Anschaffungen, keine Bezahlangebote oder Zusatzkontingente. Für den Pi einschließlich SSD und Netzteil sind etwa 1–2 € Strom im Monat akzeptabel. Der Verbrauch ist zu messen.

**Stand 30.12.2026.** Die [technische Grundkonfiguration und der private HTTPS-Test](#serverabschluss-9h4) sind im geprüften Umfang abgenommen. Keine Freigabe für ROCKHARZ-Betriebsdienste, produktive Schlüssel, Versand, Automatik oder Veröffentlichung. Die letzte bestätigte Ausgabe gilt, solange ein Nachweis fehlt. Warten und fehlender Handyempfang ersetzen keine Entscheidung. Die Besucher entscheiden einzeln über die Übernahme.

[Signierung und Alternativen](PHASE_09G_AUTOMATISCHE_SIGNIERUNG.md) · [Private Hinweise und Funkloch](PHASE_09G_BETREIBERBENACHRICHTIGUNGEN.md) · [Abstimmung](#abgleich-mit-der-servereinrichtung) · [Abnahme auf dem echten Pi](#leistungsprobe-auf-dem-pi)

## Abgleich mit der Servereinrichtung

Historischer Stand vom 17.12.2026 laut separater Einrichtung. Für Start und Zugang gilt der [Abgleich vom 30.12.2026](#serverabschluss-9h4). Hier kein Gerätezugriff und kein Lauf des Hilfsprogramms.

| Kategorie | Abstimmung und Nachweis |
|---|---|
| **Bereits passend eingerichtet** | Debian Trixie ARM64 auf Pi 4 mit SSD, SSH per Schlüssel, Firewall und automatische Debian-Sicherheitsupdates. Dienstkonto `rhz-monitor` ohne interaktive Anmeldung, für den Dienst schreibgeschütztes Programm unter `/opt/rhz-monitor`, Daten unter `/var/lib/rhz-monitor`, isolierte Umgebung `/opt/rhz-monitor/venv` mit Python 3.13.5. Zeitzone, Sommer- und Winterzeit, Zertifikate, SQLite und Schreibrechte erfolgreich geprüft gemeldet. |
| **Noch zu prüfen** | LAN nach der separaten Umstellung, synchronisierte Zeit nach Kaltstart, SSD-Durchsatz und Zustand, Last und Dauerbetrieb, rekursive Rechte, weitere Dienstrollen sowie physisch unabhängige Sicherung und Wiederanlauf. |
| **Später erforderlich** | Eigene Konten und Verzeichnisse je Rolle, geschützte Übergaben, privater Handy-Zugang und Sitzungsentzug, Regel für Wartung und Neustart, verbindliche Referenz, Sicherungsrechte, Wiederherstellungsprobe, unabhängige Ausfallkontrolle. Die isolierte Ed25519-Probe ist in Schritt 12b belegt. Die Betriebsumgebung bleibt getrennt zu prüfen. |
| **Bis zur ausdrücklichen Freigabe zurückstellen** | ROCKHARZ-Dauerbetrieb, Timer, Netzzugänge, NAS-Anbindung, externe Beobachter, Zustellwege, Schlüsselbereitstellung und Ausgabe. Erst gesondert freigegebene lokale Vorarbeiten und isolierter Geräteversuch, danach eigene Betriebsentscheidung. |
| **Mögliche Konflikte mit der bisherigen Einrichtung** | Schreibversuche für Cache, temporäre Daten oder Testausgaben im Programmbaum in eigene Arbeitsbereiche verlagern. Keine Freigabe des gesamten Verzeichnisses. Die Monitor-Umgebung darf für den Signierer weder veränderbare Bibliotheken noch Startskripte liefern. Firewall kann spätere Abrufe und privaten Zugang begrenzen. Keine pauschale Portöffnung. Updates oder Neustarts dürfen einen Auftrag nicht doppelt starten. SSH-Zugang ist keine Signierberechtigung. |

## Ergebnis von Schritt 8

**Bestanden auf dem Raspberry Pi 4 mit 4 GB RAM und SSD.** Grundlage sind der übermittelte Bildschirmnachweis, der Bericht der separaten Einrichtung und die unabhängige lokale Nachprüfung. In diesem Abgleich gab es keine neue Verbindung zum Gerät.

| Merkmal | Bestätigtes Ergebnis |
|---|---|
| Zweiter Lauf | Offlinecheck 1.1, ARM64 (aarch64), Python 3.13.5, Konto `rhz-monitor`, isoliertes Netz |
| Umfang | Git `caa94be`, 94 verwendete Projektdateien, 165/165 ausgewählte Tests bestanden, keine Fehler oder Auslassungen, Eingaben unverändert |
| Europe/Berlin | 17.12.2026, 21:14:14 bis 21:17:51 Uhr MEZ |
| Dauer | 215,764 s reine Testzeit, 216,7 s einschließlich Vorbereitung und Abschluss im Programm. Keine Addition der Zeiten. |
| Speicher | Höchstwert 179,3 MiB für den Hauptprozess. Der Gesamtbedarf aller Prozesse wurde nicht gemessen. |
| SHA-256 der Testnamen | `a7148475a80452afbb034db89a36b35ed9c35116c357159b7f27134320d440ee` |
| SHA-256 des verwendeten Projektinventars | `42c6eb3b39d3b8ed8567e5c5295679f033f2c3283a197d07cbd7ee4df39360e3` |

**Fehlerhistorie.** Der erste Lauf erreichte 156/165 in 209,778 s. Der Prüfrahmen blockierte in neun Fällen den beabsichtigten lokalen Hilfsprozess beim Linux-Ereignis `os.posix_spawn`. Version 1.1 gleicht das Folgeereignis mit dem zuvor geprüften Aufruf ab. Die neun Fehler sind behoben. Die Windows-Referenz erreichte 165/165 in 90,870 s bei 91,5 s Programmlaufzeit. Die neun separaten Nachstellungen waren laut Bericht ebenfalls erfolgreich.

**Aussagekraft.** Codex ermittelte die Auswahl unabhängig aus dem Quellcode. 157 fest definierte Methoden und zehn dynamische Titeltests ergeben nach Ausschluss von [Test 32 und 33](../scripts/tests/test_rockharz_checker.py#L1638-L1839) genau 165 Namen. Die sortierten vollständigen IDs in UTF-8 mit je einem abschließenden LF stimmen mit dem Bericht samt Prüfsumme überein. Das Bildschirmfoto belegt die Gesamtzahl, enthält aber weder die vollständige Namensliste noch einen separaten numerischen Prozessrückgabewert. Der zusätzliche Namensvergleich auf dem Gerät ist mit Schritt 9 separat belegt.

Alle 96 Dateien des vollständigen Monitorinventars blieben laut unabhängiger Nachprüfung bis `f193d4e` identisch. Der gemessene Lauf bleibt dem früheren Commit zugeordnet. Die beiden ausgeschlossenen Tests liefen am 18.12.2026 separat auf Windows. Keine Betriebsfreigabe.

## Ergebnisse der Schritte 9 und 10

**Schritt 9 am 17.12.2026.** Auf Entwicklungsrechner und Raspberry Pi wurden dieselben 165 vollständigen Testnamen aus dem Inventar zu `caa94be` ermittelt. Auf ARM64 mit Python 3.13.5 dauerte der Namensabgleich 1,0 s und endete mit Rückgabewert 0. Die Prüfsumme stimmt mit der oben angegebenen überein. Das war eine Ermittlung der Auswahl ohne erneute Testausführung. Die bestandenen Funktionstests und ihre Laufzeiten gehören zu Schritt 8.

Die Systemzeit war per NTP synchronisiert. Die abgefragten Programm- und Python-Verzeichnisse waren für das Dienstkonto lesbar und ausführbar, das Datenverzeichnis zusätzlich beschreibbar. Rund 99 GiB frei, 35,5 °C und keine gesetzten Drosselungswarnungen beim Abgleich sind Momentaufnahmen außerhalb der Lastprobe. Der Pi nutzt vorerst WLAN. Die LAN-Umstellung ist für den 18.12.2026 in der separaten Einrichtung vorgesehen. Ein erfolgreicher LAN-Betrieb ist noch nicht belegt.

**Schritt 10 am 17.12.2026.** SanDisk SSD mit 120 GB (111,8 GiB), USB 3, Treiber `uas`, ausgehandelt 5 Gbit/s. Die abweichende Anzeige `ROTA=1` bleibt ungeklärt. Die Verbindungsgeschwindigkeit belegt keine tatsächliche Lese- oder Schreibrate, Datenträgergesundheit oder Langzeitstabilität. Betriebssystem, Programm und Daten teilen dieselbe ext4-Partition. Zwei Verzeichnisse darauf ergeben keine physisch unabhängige Sicherung. Ein getrennt geschütztes und erfolgreich rückgelesenes zweites Ziel bleibt nachzuweisen.

Die Basis passt zu einem isolierten Monitor. Die Trennung der übrigen Rollen lässt sich aus dieser Installation noch nicht ableiten.

## Übergabe für die Signierungsprobe

**Schritt 12b am 18.12.2026 bestanden.** Nach der [Windows-Abnahme](PHASE_09G_AUTOMATISCHE_SIGNIERUNG.md#wiederherstellung-aus-git) liefen 32 und 33 auf dem Pi 4 mit dem gesicherten Stand `1b0d4d4`, Python 3.13.5 und `cryptography` 43.0.0 zweimal mit je 2/2 (8,906 und 8,909 s). Sechs verschiedene flüchtige Schlüssel laut Steuerung. Der unabhängige Abgleich bestätigte die Übereinstimmung von Messwerten, Konsolenauszügen, Bericht und Git-Transportbestand. Die 165 Offline-Tests aus Schritt 8 bleiben ein eigener Nachweis. Die Probe betraf ausschließlich Folge 2 im Archivtest. Der Server-Chat betreut weiterhin die Einrichtung.

**Historischer Übergabeplan und Vorgaben für eine gesondert freigegebene Wiederholung**

1. Separates Testkonto ohne Netz, Zugangsdaten oder Bestandsarchive. Je Methode unter einem frischen privaten Verzeichnis die Unterordner `input` und `work` anlegen. Nur `work` ist für die Testausgaben bestimmt. Die [71 Eingaben](../scripts/tests/signing_probe.sha256), die Liste selbst und die [Testhilfe](../scripts/tests/signing_probe.py) unter `input` mit relativen Projektpfaden bereitstellen. Vor dem Start gegen die unabhängig bestätigten Sollwerte prüfen.
2. Ed25519 mit PKCS#8, PEM und rohen öffentlichen Schlüsseln vorab in der isolierten Umgebung prüfen. Bei fehlender Unterstützung stoppen. Kein automatischer OpenSSL-Prozess.
3. Der Windows-Starter bleibt auf Windows. Im Serverauftrag die äußeren Kontrollen unter Linux nachbilden. Nur die geprüften Dateien zulassen, vor und nach jedem Test Original und Kopie mit SHA-256 abgleichen. Jeweils aus `input/scripts/tests` mit bereinigter Umgebung und `TMPDIR` auf dem leeren `work` genau `python3 -E -s -B -m unittest -v signing_probe.case32` bzw. `signing_probe.case33` starten. Importliste, Auditverhalten, Pfadschutz, Einzelzeiten, Rückgabewerte und Speicher einschließlich Kindern prüfen. Eigene temporäre Bäume auch bei Fehlern entfernen.
4. Zweimal 2/2 ohne Auslassungen, Code 0, verschiedene Schlüssel, unveränderte Eingaben und vollständige Bereinigung erwarten. Für die reguläre Kette auf dem Pi bleiben getrennte Rollen, unabhängiges Rücklesen, Last, Stromverbrauch und Wiederanlauf offen.

**Historischer Übergabebestand für Linux aus `1b0d4d4`.** Die folgenden SHA-256-Werte beziehen sich auf LF. Den Starter nur als Referenz für den Windows-Abgleich verwenden.

| Prüfmittel | SHA-256 |
|---|---|
| Prüfliste | `88c6c46162e39b8de41b9aea57ca18c86341514ff739e9cf16ef8e62ff7db47f` |
| Python-Testhilfe | `14416d9d1fa783c77a7f3c8f69680270af87a51ac45341fe7dde02c00aa83767` |
| Windows-Starter | `a0f3f8254003c5401f85273c48a84d6cc1d970674628806811272a5bd3366fa7` |

Zuerst die Liste gegen den festen Wert prüfen. Nur die 15 gelisteten Python-Quellen, sieben gelisteten Schemas, die Liste und die Testhilfe dürfen pro Datei einheitlich LF oder CRLF haben. Ausschließlich in der Laborkopie CRLF durch LF ersetzen. Gemischte Zeilenenden innerhalb einer Datei und einzelne CR ablehnen. Keine weitere Bereinigung. Alle 49 Assets unverändert übernehmen, ebenso später erzeugte Index- und Paketbytes. Abweichende Inhalte, zusätzliche, fehlende oder verknüpfte Eingaben sperren.

Vor und nach der Ausführung die SHA-256 der Rohbytes von Quelle und verwendeter Kopie getrennt vergleichen. Die Kopie muss direkt die LF-Sollwerte erfüllen. Der [Korrekturlauf](PHASE_09G_AUTOMATISCHE_SIGNIERUNG.md#wiederherstellung-aus-git) beschreibt die Bildung des Gesamtwerts der 73 Dateien. Der auf Windows bestätigte SHA-256-Gesamtwert der kanonischen Kopie lautet `786db0c6a686600aa0e99133b6bfd6044f430c1e2858ca6f03e0a7734a851fe2`. Den Windows-Starter separat kontrollieren.

### Neuer Windows-Prüfstand

**18.12.2026 · Nach Korrektur von Test 27, noch ohne neuen Commit.** Die folgenden SHA-256-Werte gelten für die [Windows-Wiederholung](TESTPLAN.md#kompatibilität-der-windows-signierungsprobe) mit LF. Schritt 12b bestätigt ausschließlich den Stand `1b0d4d44532529a0052aa88782ce5b6f9cf3d9b4` und die obigen historischen Werte.

| Prüfmittel | SHA-256 |
|---|---|
| Prüfliste mit 71 unveränderten Eingaben | `88c6c46162e39b8de41b9aea57ca18c86341514ff739e9cf16ef8e62ff7db47f` |
| Python-Testhilfe | `f494b7dcda81ecf020a66978e1c1bd50e5a605e0bcaa2839946267b6aec1c20d` |
| Windows-Starter, separat | `437b43bb14b2a20618b49dfd45380bd2031942f05efd6675bff5fe19b05447c2` |
| Kanonische 73 Dateien | `cdff7448f20d0b52b3634706676c8d8b6882702e178f05c3c31960e3db104da6` |

**18.12.2026 · Windows-Labor gemeinsam technisch abgenommen.** Die unabhängige Kontrolle der Abschlussregression ist abgeschlossen. Der ARM64-Nachweis aus Schritt 12b gilt weiterhin ausschließlich für `1b0d4d44532529a0052aa88782ce5b6f9cf3d9b4`. Die neue Prüfhilfe wurde auf ARM64 noch nicht ausgeführt.

Nach der GitHub-Sicherung, ihrer unabhängigen Kontrolle und der Wiederherstellung aus Git den neuen Commit, den daraus rekonstruierten Transportbestand und seine Prüfsumme getrennt verifizieren. Im Chat „Server einrichten“ eine eigene Fassung der äußeren Prüfung mit den bestätigten neuen Sollwerten vorbereiten. Originalprogramm und Messwerte von Schritt 12b erhalten. Vor einer ARM64-Bestätigung dieses Standes die isolierten Tests 32 und 33 auf dem Pi zweimal vollständig mit jeweils 2/2 nach den obigen Vorgaben wiederholen. Die unveränderte Linux-Ermittlung allein belegt keine Ausführung der neuen Hilfe.

## Sieben Zuständigkeiten auf einem Gerät

Vorschlag für den Einstieg mit persönlicher Entscheidung auch bei Spielzeiten. Die Bezeichnungen C (persönlich) und B (spätere begrenzte Automatik) im Betriebsvergleich sind unabhängig von den Buchstaben der Signierungsvarianten.

| Eigene Dienstrolle | Darf | Darf nicht |
|---|---|---|
| Monitor | Erlaubte offizielle Ziele lesen, begrenzte Belege mit Zeitpunkt, Rolle und Herkunft ablegen | Entscheiden, Pakete signieren, Schlüssel lesen oder ausgeben |
| Private Festivalzentrale | Aktuelle Vorgänge nach Anmeldung zeigen, ausdrückliche Entscheidung zur genauen Fassung erfassen | Signierschlüssel lesen, beliebige Signieraufträge auslösen oder den Kanal ändern |
| Paketvorbereitung | Aus bestätigter Basis und erlaubtem Unterschied ein abgeschlossenes Inventar mit Kandidat erzeugen | Den Vorgänger festlegen, Freigabe ersetzen oder nachträglich geprüfte Bytes ändern |
| Signierung | Nur eigene Daten-Schlüsselrolle nutzen, konkreten Auftrag selbst rekonstruieren, prüfen und exakt geprüfte Bytes signieren | APK-Schlüssel besitzen, freie Pfade, URLs oder beliebige Prüfsummen signieren, veröffentlichen |
| Sicherung | Neue Generation A auf SSD und B ausschließlich im geschützten DS220+-Ordner ablegen und getrennt zurücklesen lassen | Frühere Generationen löschen, private NAS-Daten sehen oder produktive Schlüssel sichern |
| Veröffentlichung | Fertige Ausgabe verifizieren, Sperren und beide Rücklesebelege prüfen, bedingt genau einmal umschalten und öffentlich zurücklesen | Pakete umschreiben, Freigaben erteilen, Referenz allein bestimmen oder Entwicklung ändern |
| Betreiberhinweise | Handlungsbedarf und Zustellstand abgleichen, nur neutrale Hinweise bündeln | Rohberichte, Zugänge oder Freigaben versenden, Entscheidungen durch Zustellung ersetzen |

Je Rolle eigenes Konto ohne interaktive Anmeldung, schreibgeschützter Code, eigene Daten und knappe Rechte für lokale Übergaben. Nur definierte Datensätze annehmen, keine gemeinsamen beschreibbaren Programmverzeichnisse. Ausgangsnetz pro Aufgabe begrenzen, Signierer ohne allgemeines Netzrecht. Keine Schlüssel in Webprozessen, Umgebungsprotokollen, Diagnoseabbildern oder Paketkopien. Wirksamkeit der [systemd-Beschränkungen](https://www.freedesktop.org/software/systemd/man/latest/systemd.exec.html) durch verweigerte Lese-, Schreib- und Aufrufversuche nachweisen.

**Was der Signierer selbst prüfen muss.** Geschützten Vorgänger, Kanal, Jahr, Folge, zulässige Schlüsselrolle, frische vollständige Belege aller sieben Quellenrollen und das gesamte Inventar einschließlich unerwarteter Dateien abgleichen. Unterschiede selbst aus den Nutzdaten berechnen. Persönliche Freigabe und separate Freigabesignatur an genau diese Fassung binden, Gültigkeit und Einmaligkeit prüfen. Ein Web-Klick, ein Monitorurteil oder ein vom Paketbauer mitgelieferter Hash allein genügt nie. Bei Wechsel des Standes neu prüfen. Signatur des exakten Index und alle referenzierten Bytes vor Ausgabe nochmals mit einem getrennten Leser prüfen. Die bestehende Freigabeprüfung bleibt bestehen. Wie der persönliche Nachweis manipulationssicher zustande kommt, ist offen.

**Was ein einzelner Pi nicht beweist.** Ein Fehler in der Oberfläche soll am fehlenden Schlüsselzugriff und an der Inhaltsprüfung scheitern. Wer das ganze Gerät kontrolliert, kann Prüfprogramme ersetzen, lokale Rückmeldungen fälschen oder einen entsperrten Schlüssel missbrauchen. Bei voller Paketberechtigung könnte die App erfundene Inhalte akzeptieren. Selbst ein appseitig beschränkter Zeitschlüssel könnte formal passende falsche Zeiten erzeugen. Eine zweite lokale Prüfung hilft gegen Fehler, bleibt aber unter derselben Administration. Die tatsächliche Richtigkeit braucht eigene aktuelle Quellenbelege außerhalb dieser Kontrolle, etwa einen persönlichen Gegenvergleich auf dem Handy über einen vom Pi unabhängigen Weg. Dieser schützt allein noch keinen kompromittierten Ausgabeweg. Ohne belastbare Bindung und unabhängige Kontrolle keine unbeaufsichtigte Freigabe.

**Praktische Grenze.** Als erste Referenzprobe kann der Inhaber auf einem unabhängig kontrollierten Gerät den extern geprüften letzten Stand mit Kanal, Folge, Vorgänger und Inventarhash getrennt festhalten. Der Pi darf ihn nicht überschreiben. Angenommene und tatsächlich beobachtete Ausgabe getrennt führen. Ein altes Offline-Foto oder ein erneuter Abruf derselben Pi-Datenbank beweist keine Aktualität. Fehlt bei der nächsten Umschaltung der frische unabhängige Vergleich, wartet das Paket. Ein Ausfallwächter bestätigt keine Inhalte. Ein Verfahren für unbeaufsichtigte Fortschreibung und unabhängiges Rücklesen trotz Vollzugriff ist offen. Dafür ist kein zweiter Signaturserver beschlossen.

**Schlüsselvorfall.** Bei Verlust oder Verdacht über einen unabhängigen Verwaltungszugang Ausgabe stoppen, Schreibrechte und Sitzungen entziehen, betroffene Schlüssel sperren und den letzten extern bestätigten Stand ermitteln. Eine lokale Sperre allein erreicht installierte Apps nicht. Vertrauenswechsel und Ablehnung alter Schlüssel in der App vorab testen, bei Bedarf per freigegebenem App-Update. Vertraulich verwahrten Wiederherstellungsweg für Schlüssel außerhalb beider Kopien getrennt prüfen. Verdächtige Schlüssel ersetzen, nie wieder einsetzen. Auf sauberer Basis beide Kopien rekonstruieren, Manipulationsverdacht klären und nur mit neuer höherer Folge fortsetzen. Rückstufung und gleich nummerierte andere Inhalte ablehnen. [TUF zu Angriffen auf Aktualisierungen](https://theupdateframework.io/docs/security/) dient als Vergleich, keine Einführung eines neuen Verfahrens. Beide hier verlinkten technischen Quellen abgerufen am 17.12.2026.

## Leistungsprobe auf dem Pi

**USV laut Betreiberangabe vom 18.12.2026.** Pi und Router sind an eine USV angeschlossen, die laut Projektinhaber mindestens 15 Minuten überbrücken kann. Die tatsächliche Laufzeit unter Betriebslast wurde noch nicht gemessen. Die praktische Prüfung erfolgt ausschließlich im Chat „Server einrichten“.

- Bei kurzem Netzausfall den Weiterbetrieb von Pi und Router prüfen und die Erreichbarkeit der privaten Festivalzentrale von außerhalb getrennt messen. Die weitere Netztechnik und der Anschluss des Anbieters können ausfallen.
- Bei längerem Ausfall die mögliche Meldung eines niedrigen Ladestands, die verbleibende Zeit für ein geordnetes Herunterfahren und den automatischen Wiederanlauf nach Rückkehr der Stromversorgung prüfen.
- Unterbrochene Schreibvorgänge einschließlich des Zeitfensters zwischen Dateiersetzung und Datenbankabschluss gezielt erproben. Letzte gültige Ausgabe, gespeicherte Entscheidung, Paketbytes und Schutz vor doppelter Wirkung nach dem Neustart kontrollieren. Die USV ersetzt die Wiederherstellungsprüfung nach Prozess- und Datenbankabbrüchen nicht.

**Nur ein späterer Prüfplan.** Vorher Umfang und Schwellen gemeinsam bestätigen. Tatsächlicher Pi mit SSD und Netzteil, festgehaltene Softwareversionen, fiktive Quellenantworten und Medien, getrennte temporäre Testschlüssel je Rolle, isolierte Testkanäle und Wegwerfbestände. Keine öffentlichen Ziele, produktiven Kennungen, echten Benachrichtigungen oder Änderungen an bestehenden Testpaketen. Eine nachgebildete zweite Ablage prüft die Logik. Der Nachweis der realen B-Rechte und des unabhängigen Rücklesens bleibt bis zum separat erlaubten Versuch im geschützten Sicherungsordner offen.

| Versuch | Messung und vorgeschlagene Abnahme |
|---|---|
| Normalbetrieb und Last | Leerlauf, Kaltstart und je mindestens 20 Durchläufe ohne Änderung, mit reiner Verschiebung und mit großem manuell bestätigtem Medienpaket. Von Quellenvergleich über Vorbereitung, Signatur, Verifikation, beide Rücklesevorgänge bis zur simulierten Ausgabe je Stufe und insgesamt Dauer, Median, 95. Perzentil und Maximum protokollieren. Menschliche Wartezeit getrennt. Jeder fehlerfreie Lauf unter 15 Minuten, 95. Perzentil höchstens 10 Minuten je Serie, keine parallele Aufholschlange. |
| Ressourcen und Bedienbarkeit | CPU je Dienst und gesamt, Temperatur, Drosselung, Spitzen-RSS und Speichermaximum des gesamten Dienstverbunds, geringster verfügbarer RAM, Swap und freier Platz protokollieren. Unter Last gleichzeitig private Ansicht abrufen. Vorschlag mindestens 20 % RAM verfügbar, keine Speicherabbrüche, dauerhafte Swap-Last oder thermische Drosselung, Antwort der Testansicht in 95 % der Abrufe unter 2 Sekunden im LAN. |
| Strom | Mindestens sieben repräsentative Tage einschließlich Last und Leerlauf mit vorhandenem oder geliehenem Messgerät an der Steckdose messen. kWh durch Messstunden teilen, mit 730 Stunden und tatsächlichem Tarif multiplizieren. Bis etwa 2 €/Monat im Ziel, darüber vor Dauerbetrieb neu entscheiden. Ohne Messung offen. |
| Inhaltsprüfung | Ein separater Prüflauf mit fest vorgegebenem öffentlichem Testschlüssel und unabhängigem Sollbestand prüft Signatur und jede Datei. Zusätzlich außerhalb des Pi nachprüfen. Ein verändertes Byte, Zusatzdatei, falscher Schlüssel, abweichender Vorgänger, abgelaufene, wiederholte oder falsche Freigabe müssen stets sperren. Gültiger Fall ergibt genau die erwarteten Bytes. |
| Zehn verbindliche Einzelproben | Die auf Windows erweiterten [Sieben-Rollen-Prüfungen](PHASE_09G_AUTOMATISCHE_SIGNIERUNG.md#zehn-gegenproben) bei der späteren Geräteprobe getrennt nachvollziehen. Für `news` und `orderSearch` **jeweils einzeln** ändern, unerreichbar machen, veralten lassen, in Widerspruch setzen und im Nachweis auslassen. Alles andere bleibt gleich. Änderung entwertet die alte Freigabe und erzwingt Neubewertung. Bei Lücke oder Konflikt keine Ausgabe. Nur vollständig belegte reine Verschiebungen kommen später für Automatik infrage. |
| Ausfälle | Internet vor Abruf und nach simulierter Umschaltung trennen, B abschalten oder verfälschen, isolierten Speicher begrenzen, Zeit ungültig machen. Keine Ausgabe ohne vollständige Belege. Bei unklarer Antwort zuerst Ziel und Referenz abgleichen. Keine Wiederholung auf Verdacht. Letzten gültigen Stand und alte Kopien erhalten. |
| Neustart und Konkurrenz | Vor und nach Signatur, Sicherung und Umschaltung unterbrechen, neu starten und zwei Aufträge für denselben Vorgänger einspielen. Bei Konkurrenz höchstens ein Gewinner, anderer Auftrag neu zu bewerten. Journal, Uhr, Referenz und Kanal vor Fortsetzung abgleichen. Kein Teilstand sichtbar, keine doppelte Entscheidung oder Ausgabe. |
| Verlust und Rückkehr | Aus A und B jeweils allein in leere Testumgebung wiederherstellen und mit unabhängiger Referenz vergleichen. Gemeinsames Zurücksetzen beider Kopien, Löschversuch durch Schreiber und gesperrten Schlüssel testen. Veraltete Kopien müssen auffallen, alte Generationen geschützt bleiben. Erst nach erneutem Rücklesen beider vollständigen Bestände weiter. |

Pro Fall Soll, Ist, Zeitstempel, Messreihe, Fehler und Wiederanlauf dokumentieren. Jeder unerlaubte Erfolg sperrt die Abnahme. Temporäre Schlüssel nach der Probe verwerfen. Ein Windows-Lauf, eine bestandene Monitorprobe oder gute Leistungswerte allein geben keinen Produktionsbetrieb frei.

## Einordnung der bisherigen Untersuchung

Die frühere Plattformfrage ist entschieden. [Private Betreiberhinweise](PHASE_09G_MOBILER_BETRIEB.md#betreiberhinweise) sollen auch bei geschlossener Oberfläche funktionieren. Für einen Ausfall des Pi oder des Anschlusses bleibt eine unabhängige Kontrolle nötig. Nach unabhängiger Kontrolle und persönlicher Sichtung der Beispiele 01 „Neue Spielzeit“, 03 „Nach drei Stunden Funkloch“ und 04 „Lebenszeichen fehlt“ ist die [private Android-Betreiber-App](PHASE_09G_BETREIBERBENACHRICHTIGUNGEN.md#private-installation-und-aktualisierung) zur ersten Erprobung gewählt. Web Push bleibt die Alternative. Kein APK-Schlüssel auf dem Pi. Zustellung, Datenschutz und kostenlose Nutzbarkeit vor dem Betrieb nachweisen.

Die bisherige Untersuchung und die mobilen Simulationen bleiben als Vergleich erhalten. Automatische Abläufe darin setzen einen späteren gesonderten Nachweis voraus. Der Vergleich mit Windows ist historisch.

Betriebssystem, Datensicherung, Dienste, freier Platz, Kühlung und reale Stromaufnahme im Zusammenspiel prüfen. WLAN am selben Router überbrückt weder dessen Ausfall noch den des Anschlusses. Das NAS dient ausschließlich der Sicherung.

**Stand der ursprünglichen Untersuchung.** Keine Einrichtung, Hardwareverbindung oder Freigabe. Die vier öffentlichen Meldungen waren damals redaktionell offen und wurden inzwischen laut [Fahrplan](ENTWICKLUNGSFAHRPLAN.md) bestätigt. Normales Paket #1 und Archiv-Test #14 bleiben getrennt. Alle Herstellerlinks wurden am 17.12.2026 geprüft. Die Codebezüge gelten für den lokalen Arbeitsstand auf Basis von `ed1bbae`, einschließlich der noch unversionierten Arbeit.

## Was auf ARM64 tragfähig erscheint

**Belegt** bezeichnet Herstellerangaben oder den vorhandenen Quellpfad. **Plausibel** bedeutet portabel erscheinende Software. **Anpassung** kennzeichnet fehlende Betriebsintegration. Die folgende Tabelle beschreibt die frühere statische Einschätzung. Der erfolgreiche ARM64-Monitortest ist oben separat ausgewiesen. Eine erfolgreiche vollständige Erprobung auf dem Gerät steht aus.

| Bereich | Befund und Einordnung | Späterer Nachweis oder notwendige Anpassung |
|---|---|---|
| Plattform | **Belegt** durch [Pi 4](https://www.raspberrypi.com/products/raspberry-pi-4-model-b/), 64-Bit-CPU, Gigabit-LAN und USB 3. [Raspberry Pi OS Lite 64 Bit](https://www.raspberrypi.com/software/operating-systems/) auf Debian Trixie war ein Kandidat ohne Desktop. Als installiert gemeldet ist Debian Trixie ARM64. | Bestand zuerst sichern und Kompatibilität der bestehenden Nutzung klären. ARM64 und USB-Anbindung sind bestätigt. Stromversorgung unter SSD-Last, Neustart und Temperaturverlauf prüfen. Keine Neuinstallation voraussetzen. |
| Python | **Plausibel.** [09F](../.github/workflows/rockharz-data-check.yml) verwendet Ubuntu und Python 3.12. [Debian Trixie](https://packages.debian.org/trixie/python3) liefert standardmäßig 3.13. HTTP, JSON, HTML-Verarbeitung, Prüfsummen, ZIP und SQLite nutzen weitgehend die Standardbibliothek. | Zielversion in isolierter Umgebung prüfen, einschließlich SSL/CA, SQLite, UTF-8 und Dateirechten. 3.12-Testerfolg deckt 3.13 nicht ab. Abhängigkeiten und Bezugsquellen reproduzierbar festhalten. |
| Quellen und Vergleich | **Plausibel.** [CLI](../scripts/check_rockharz_data.py), [Runner](../scripts/rockharz_checker/runner.py), Parser und Differenzbildung arbeiten dateibasiert. Die Forschungsfrist nutzt bei Verfügbarkeit SIGALRM. | Eigener Prozess für den Monitor. [Signalhandler](https://docs.python.org/3/library/signal.html) nur im Hauptthread registrieren. Langsame, unvollständige und überlappende Läufe testen. Abrufabstände, Netzfristen und Rücksicht auf die Quellen prüfen. |
| Zeit | **Plausibel.** [Berliner Zeit](../scripts/rockharz_checker/berlin_time.py) nutzt [ZoneInfo](https://docs.python.org/3/library/zoneinfo.html). Der Ersatzweg über ctypes und WinDLL gilt nur für Windows. | Verfügbare Zone Europe/Berlin und aktuelle tzdata nachweisen. Sommerzeitlücke, Doppelstunde, Mitternacht und 06-Uhr-Grenze prüfen. Ohne sichere Uhr keine Entscheidung. |
| Recherche | **Plausibel.** [Bandrecherche](../scripts/rockharz_checker/band_research.py) nutzt u. a. MusicBrainz, Wikidata und Commons. Quellenabhängig, keine externe KI oder bezahlte API eingeplant. | Anfragen pro Host bündeln und begrenzen. [MusicBrainz](https://musicbrainz.org/doc/MusicBrainz_API/Rate_Limiting) nennt durchschnittlich eine Anfrage pro Sekunde je IP. Wiederholungen mit Wartezeit, Quellenrechte und Nutzungszweck prüfen. Kontingent erschöpft bedeutet warten. |
| Spotify | **Plausibel.** Künstler-ID, URL und [oEmbed](https://developer.spotify.com/documentation/embeds/reference/oembed) helfen beim Abgleich. Ein Namensgleichklang belegt keine Identität. | Geänderte Antwort, Sperre oder Unklarheit ohne Link belassen. Manuelle Bestätigung. Kein kostenpflichtiger oder erweiterter API-Zugang vorausgesetzt. |
| Bilder und Profile | **Plausibel.** [Recherchewerkzeug](../scripts/research_new_bands.py) mit Rechte- und Prüfvermerken, [Validator](../scripts/rockharz_checker/validator.py) mit Format-, Kennungs- und Konsistenzprüfungen. | Dateigrößen, Typ, Hash, Zuordnung und Quellenbeleg am Ziel testen. Sichtprüfung und Rechteentscheidung bleiben getrennt. Eine gespeicherte Zustimmung ersetzt keine inhaltsgebundene Profilfreigabe. |
| Entscheidungen | **Anpassung.** [Redaktion](../scripts/rockharz_checker/editorial.py) und [Regel v3](../scripts/rockharz_checker/time_observer.py) sind vorhanden. [Laufauswahl](PHASE_09G_LAUFAUSWAHL.md) und [Migration](PHASE_09G_PRIVATE_ZUSTANDSMIGRATION.md) sind lokale Labore. | Kein produktiver Austausch des Issue-Zustands. SQLite nur auf lokaler Platte, einzelner Schreiber, Konfliktsperren und verifizierte Wiederherstellung testen. Keine gemeinsam geöffnete SQLite-Datei auf SMB, siehe [SQLite](https://www.sqlite.org/useovernet.html). |
| Paketbau | **Plausibel.** [Publisher](../scripts/publish_rockharz_package.py), [Freigabe](../scripts/rockharz_checker/release_gate.py) und Bereitstellung prüfen Bestände und Vorgänger. | Linux-Großschreibung, Pfadgrenzen, umask, Symlinks, Sperren, freien Platz und schreibgeschützte Verzeichnisse testen. Staging und Umbenennen im selben Dateisystem. Dauerhaftigkeit nach Stromverlust gesondert prüfen. |
| Signatur und Verifikation | **Teilbeleg.** [Ed25519](../scripts/rockharz_checker/signing.py) über cryptography oder OpenSSL 3 im Suchpfad. Zusätzliche feste Git-für-Windows-Pfade helfen unter Linux nicht. Ein [AArch64-Wheel](https://pypi.org/project/cryptography/50.0.2/) für CPython mit passender ABI und glibc ist veröffentlicht. | Kompatible, gepflegte Version und Binärquelle nach [Herstellerhinweisen](https://cryptography.io/en/latest/installation/) auswählen. Testhelfer importieren cryptography direkt. Kein Verlass allein auf den CLI-Ersatz. Mit Wegwerfschlüsseln beide Richtungen prüfen, einschließlich Android-Verifikation und manipuliertem Paket. |
| Private Weboberfläche | **Anpassung.** Diese HTML-Datei arbeitet ohne Server. Sie bietet keine Anmeldung, Datenbank oder Rechteprüfung. | Separater HTTPS-Dienst, Autorisierung jeder Aktion, Sitzungswiderruf und Abruf der tatsächlich gespeicherten Entscheidung. Browser und HTML dürfen nie die Freigabe erzwingen. |
| Herkunft und GitHub | **Anpassung.** [Quellnachweis](../scripts/rockharz_checker/source_provenance.py) nutzt Git-Objekte, [Leser](../scripts/rockharz_checker/github_reader.py) u. a. Git-Anmeldedaten, [09F-Zustand](../scripts/rockharz_checker/workflow_state.py) die gh-CLI. Ein Pi-Lauf besitzt keine GitHub-Runner-Herkunft. | Git, ggf. gh, Rechte und Nichtinteraktivität getrennt nachweisen. Keine Übernahme eines Windows-Credential-Stores. Vertrauenswürdige Pi-Laufidentität samt Codefassung und Quellenbeleg neu definieren, keine GitHub-Herkunft erfinden. |
| Sicherung und Wiederanlauf | **Anpassung.** Zwei lokale Kopien und Referenz sind synthetisch erprobt. Das belegt keine NAS-Semantik. | Rücklesen jeder Kopie bei getrennter anderer Kopie, Abbruch, Vollstand, konkurrierende Schreiber, Verlust und ältere Generation testen. Systemstart ohne Desktop und ohne stillen Leerstart. |
| Testwerkzeuge | **Offen.** PowerShell-Hilfen, Windows-Edge-Pfad, lokale Android-Studio/JVM-Werkzeuge und Windows-Linkrechte sind plattformspezifisch. Der [Browsertest](../scripts/tests/test_operator_preview.py) kennt auch Chromium oder Chrome. | Android-Build und Desktop-Abnahme können getrennt bleiben. Kein Android Studio auf dem Pi erforderlich. Produktionsmodule getrennt vom Testinventar auf ARM64 prüfen. |

## Abläufe und Vertrauensgrenzen

1. **Pi am LAN.** Ein lesender Abrufprozess ohne Ausgabe- oder Signierrecht holt nur erlaubte Quellen. Ziel im Festivalmodus sind 15 Minuten, entsprechend 96 Sollterminen pro Tag. Kein Dauerfeuer nach Netzrückkehr. Pro Lauf sind Start, Versuch, Quellenrevisionen, Vollständigkeit, Erfolg und Fehler getrennt aufzubewahren. Später fertig bedeutet nicht fachlich neuer. Ungeklärte Identitätskonflikte bleiben über Neustarts und Wiederholungen gesperrt.
2. **Private Verarbeitung.** Ein eigener Dienst vergleicht gegen den bestätigten Stand. Nur er schreibt Beobachtungen, Vorschläge und Entscheidungshistorie. Kein unkontrolliertes Laden fremder URLs aus dem Webformular. Die Webrolle sieht nur benötigte Vorgänge und sendet eng definierte Aufträge. Jeder Auftrag bindet Benutzer, Vorgang, konkrete Revision, Inhalt, Kanal, Vorgänger und einmalige Vorgangskennung. Nach Verbindungsabbruch zuerst den gespeicherten Erfolg abfragen. Neue Fassung erneut vorlegen. Warten ist keine Zustimmung.
3. **Regel und Freigabe.** `rhz-time-observer-v3` bleibt eine Empfehlung. `festival-selection-lab-v2` ist ein Labor. Nur reine vollständig belegte BAND-Verschiebungen mit eindeutiger Identität, gleichem Tag, gleicher Bühne, gleicher Dauer, gleicher Verschiebung beider Endpunkte und ohne unzulässige Überlappung kommen in B infrage. Unklare Quelle oder technische Sperre stoppt das ganze Paket. Ersatz, Absage, neue Band, Rechte und Profiländerungen bleiben bei der Redaktion. Keine Teilveröffentlichung eines gemischten Kandidaten. Bei veraltetem Stand oder fehlender Reihenfolge auf frische vollständige Belege warten.
4. **Getrennte Signierung.** Der Paketbauer übergibt nur unveränderliche, inventarisierte Daten. Ein eigener Prüfer rekonstruiert die Freigabe am aktuellen Vorgänger und prüft unmittelbar vor Signatur, Sicherung und Kanalwechsel erneut. Das Telefon signiert keine Pakete. Kein universeller Signieraufruf durch die Webrolle. Schlüsselrotation, getrennte Testschlüssel, Widerruf und sauberer Wiederanlauf sind Voraussetzungen.
5. **Sicherung vor Aktivierung.** Erst nach Rücklesen und Abgleich beider Kopien A und B mit dem erwarteten signierten Bestand sowie unabhängiger Referenz darf der Kanal zum genau erwarteten Vorgänger fortgeschrieben werden. Ein konkurrierender Gewinner erzwingt Neubewertung. Bei unklarer Antwort erst Ziel und Referenz lesen. Unvollständige Generationen isolieren. Neuere Korrekturgeneration statt Rückstufung.
6. **GitHub.** Entwicklungsrepository getrennt vom vorgesehenen öffentlichen Ausgabekanal halten. Nur geprüfte signierte Pakete und explizit zulässige Metadaten über eng begrenztes Schreibrecht, keine Rechte für Entwicklung oder Workflows. Danach öffentliches Rücklesen samt Hash, Signatur und Generation. Erst dann Angebot an die normale App, Übernahme nur durch den Nutzer. Keine Rohberichte, Vorschläge, Wiederherstellungsdaten oder Schlüssel in Logs, Artefakten oder Issues. Der bisherige Issue-Filter deckt frühere Uploads nicht ab, siehe [Datentrennung](PHASE_09G_MONITOR_DATENTRENNUNG.md).
7. **Ausfall bemerken.** Lokal Dienstzustand, Zeit, freien Platz, letzte vollständige sowie letzte automatische Prüfung und Alter der Sicherungen prüfen. Extern wäre ein unabhängiger Leser einer minimalen, authentischen und gegen Wiederholung geschützten Lebensmeldung möglich. Dafür getrennte, eingeschränkte Berechtigung vorsehen, niemals den Paketschlüssel. Älteres oder fehlendes Signal bedeutet unbekannten Zustand. GitHub kann selbst ausfallen. Ein Pi kann seinen eigenen Totalausfall nicht zuverlässig melden.

**Gemeinsame Hardware ist eine gemeinsame Ausfallgrenze.** Getrennte Unix-Konten, isolierte Prozesse, nur lesbare Programmdateien, begrenzte Verzeichnisse, Ressourcenlimits und enge Netzregeln begrenzen Folgen eines Webfehlers. Ein kompromittierter Kernel oder Administrator kann auf demselben Gerät Regeln, Referenz und Schlüssel angreifen. Der lokale Signierer ist das Planungsziel. Unabhängige Kontrolle und aktuelle Referenz müssen zusätzlich nachgewiesen werden. Fehlt der Nachweis, wird nicht veröffentlicht.

## Privater Zugang mit dem Smartphone

### Serverabschluss 9H.4

**30.12.2026 · Im geprüften Umfang abgenommen.** Laut Serverbericht gilt für den privaten Betreiberzugang des kostenlosen, werbefreien Fanprojekts Tailscale Personal. Die Planung vom 29.12. mit eigenem WireGuard und IPv64.net bleibt als Ausweichlösung erhalten. Bisher sind keine Zusatzkosten gemeldet. Für RHZ wurde keine zusätzliche Routerfreigabe eingerichtet. Für Besucher bleibt GitHub Pages vorgesehen.

| Prüfung | Beleg und Grenze |
|---|---|
| Start ohne Anmeldung | Der Pi startet ohne Desktop und automatische Anmeldung. Die synthetische Bootprobe endete nach 8,49 s vor der ersten Anmeldung nach 11,24 s. Der erledigte Auftrag lief kein zweites Mal. Der wartende blieb offen. Die Testinstallation ist entfernt. |
| SSH und Firewall | SSH nur per Schlüssel, zweite Anmeldung erfolgreich. Die TCP-Weiterleitung über SSH blieb erlaubt. Eingehende und weitergeleitete Verbindungen werden standardmäßig verworfen. Die gezielte IPv6-Prüfung steht aus. |
| Privates HTTPS | Die vorgelegte Zugriffsregel erlaubt Pixel und Heim-PC den Zugriff auf den HTTPS-Dienst des Pi. Serve stellte vorübergehend einen Testtext bereit. Das Pixel erreichte ihn über 5G mit Tailscale. Nach Trennung des VPN war er unerreichbar. Der erneute Abruf nach Wiederverbindung gelang. Der Heim-PC erreichte ihn bei ausgeschaltetem Pixel. |
| Kontrollierter Pi-Neustart | Tailscale meldete nach 15,03 s „Running“. Die erste lokale Anmeldung folgte nach 56,01 s. Beide Geräte erreichten den Testtext danach wieder. Dies war ein eigener Lauf, keine USV-Lastprobe. |
| Geräteverwaltung | Die Anmeldung zur Tailscale-Verwaltung gelang ohne Pixel. Auf allen vier Geräten war der Schlüsselablauf deaktiviert. Nach Aktivierung der manuellen Gerätefreigabe blieben alle vier verbunden und Home Assistant funktionierte weiterhin. Die Aufnahme eines neuen Geräts wurde nicht erprobt. |

**Stand bei Übergabe.** Die RHZ-Testseite ist abgeschaltet, die Eingangssperre wieder aktiv. Auf dem Pi ist für RHZ weder Serve noch Funnel aktiv. Der separate Home-Assistant-Funnel bleibt unverändert. Eine automatische Rückstellung ohne manuellen Eingriff wurde nicht beobachtet.

### Heim-PC-Probe 9H.5

**30.12.2026 · Gemeinsame Prüfung im Server-Chat bestanden.** Geprüft wurde nur eine zeitlich begrenzte private HTTPS-Testseite mit synthetischem Inhalt.

| Schritt | Ergebnis |
|---|---|
| A · Ausgangslage | Eingangssperre aktiv. Zwei SSH-Sitzungen über LAN bestätigten den vom VPN unabhängigen Rückweg. Auf dem Pi war weder Serve noch Funnel eingerichtet. |
| B · Teststart | Die Testseite war mit Tailscale erreichbar. Für die Rückstellung war ein separater Timer eingerichtet. |
| C · Ohne Tailscale | Nur der Heim-PC wurde vom VPN getrennt. Der Testdienst lief unverändert weiter. Der PC konnte die Seite nicht mehr abrufen. |
| D · Nach Wiederverbindung | Der PC rief denselben frischen Testinhalt ohne Zertifikatswarnung ab. Beide LAN-Sitzungen blieben verfügbar. |
| E · Kontrollierte Rückstellung | Eingangssperre aktiv, Testdienst und Timer beendet, keine Serve- oder Funnel-Konfiguration auf dem Pi. Tailscale blieb online. Die Abschlusskontrolle zeigte keine fehlerhaften Dienste. |

Die kontrollierte Rückstellung belegt noch keine automatische Rückstellung bei ausbleibendem manuellen Eingriff. Der separate Home-Assistant-Funnel blieb unverändert. Persönliche App-Anmeldung, produktive Festivalzentrale, Signierung und automatische Veröffentlichung waren nicht Teil der Probe. Phase 09G/5B bleibt offen.

### Erster privater Pixel-Abruf

**01.01.2027 · Gemeinsame Leseprobe nach 9H.5 bestanden.** Zwei SSH-Verbindungen über LAN sicherten den Rückweg. Der Pi war zeitsynchron, Tailscale online und die Eingangssperre zunächst aktiv.

- Ein lokaler Testdienst lieferte ausschließlich eine befristete synthetische JSON-Antwort mit fünf Feldern und 110 Byte. Tailscale Serve stellte sie vorübergehend über privates HTTPS bereit. Ein separater Timer sicherte die Rückstellung ab.
- Der Server bestätigte den Antwortversand. Die [Abrufprobe auf dem Pixel](PHASE_09G_MOBILER_BETRIEB.md#privater-abruf) zeigte das erwartete Ergebnis. Eine vollständige Aufzeichnung der HTTP-Header auf dem Übertragungsweg und eine Messung der Netzantwortzeit liegen nicht vor.
- Nach kontrollierter Rückstellung war die Eingangssperre aktiv. Testdienst und Timer waren beendet, der Testport frei. Auf dem Pi blieb keine Serve- oder Funnel-Konfiguration. Der LAN-Rückweg funktionierte, Tailscale meldete keine Warnungen und die Systemkontrolle keine fehlerhaften Dienste.

Die automatische Rückstellung ohne manuellen Eingriff bleibt offen. Der bestehende Home-Assistant-Funnel und 09F blieben unverändert. Keine öffentliche Freigabe, keine Zusatzkosten und kein produktiver Betrieb.

### Abschluss der Netzprobe

**01.01.2027 · [Gemeinsame Leseprobe am Pixel](PHASE_09G_MOBILER_BETRIEB.md#netzprobe-und-mehrfachabrufe).** Ein befristeter lokaler Python-Dienst lieferte synthetische Bildfragen über privates HTTPS mit Tailscale Serve. Zwei unabhängige SSH-Verbindungen über LAN und separate Sicherheitszeitgeber standen bereit. Die Rückmeldungen am Gerät und die serverseitigen Zähler wurden getrennt ausgewertet.

| Durchgang | Beobachtung auf dem Server |
|---|---|
| Erste allgemeine Runde | Sechs Antworten mit HTTP 200 bei fünf erwarteten erfolgreichen Abrufen. Ursache offen. |
| Zweite allgemeine Runde | Elf Abrufe. Acht Schreibvorgänge mit HTTP 200, einer mit HTTP 503 und zwei unterbrochene Verbindungen bei Test 17. Für Test 17 wurden zwei manuelle Tastendrücke bestätigt. |
| Test 08 | Der Dienst konnte nach zwölf Sekunden HTTP 200 schreiben. Der Empfang auf dem Pixel ist damit nicht belegt. Am Gerät wurde das erwartete Fehlerverhalten bestätigt. |
| Test 19 | Genau ein Abruf, anschließend 6 Minuten und 1 Sekunde ohne weiteren Abruf. |
| Gezielte Zählung | In A bis M keine Abrufe außerhalb der Testfenster. In der kontrollierten Wiederholung von B und C kam ausschließlich der abschließende manuelle Kontrollabruf an. |

**Kontrollierte Rückstellung bestätigt.** Eingangssperre aktiv, lokaler Dienst beendet, Testport frei, HTTPS-Testdienst und Sicherheitstimer inaktiv. Auf dem Pi blieb keine Serve- oder Funnel-Konfiguration. Der Systemzustand war „running“. Das automatische Auslaufen ohne manuellen Eingriff wurde nicht geprüft. Der Zugang blieb befristet. Keine produktiven Daten oder Zusatzkosten. 09F und der Home-Assistant-Funnel blieben unverändert.

**Offene Nachweise**

- Den Wiederanlauf am Heim-PC nach einem Windows-Neustart gesondert prüfen.
- IPv6 gezielt prüfen und die Funnel-Berechtigung auf den benötigten Umfang für Home Assistant begrenzen. Geräte unabhängig widerrufen und erneut zulassen, ohne den einzigen Rückweg zu gefährden. Die [App-Anmeldung](PHASE_09G_MOBILER_BETRIEB.md#privater-abruf) bleibt eine eigene Prüfung.
- Die automatische Rückstellung ohne manuellen Eingriff, Zertifikatserneuerung, Zeitabgleich vor zeitabhängigen Aktionen und Pflege der Pi- und Tailscale-Pakete nachweisen.
- USV und Wiederanlauf unter Last sowie die [getrennte Synology-Sicherung mit Rücklesen](#getrennter-sicherungsspeicher-und-wiederherstellung) prüfen. Geschützte Signierschlüssel und ein vom Pi unabhängiger Referenzstand bleiben Voraussetzungen. Die durchgängige signierte Veröffentlichung ist offen. Der bestehende 09F-Betrieb bleibt unverändert.

### Früherer Variantenvergleich

Die folgende Gegenüberstellung dokumentiert den Stand vor der Entscheidung für Tailscale Personal.

| Kriterium | Tailscale | WireGuard in Eigenbetrieb |
|---|---|---|
| Kosten und Nutzungszweck | [Personal](https://tailscale.com/pricing) derzeit 0 USD, bis sechs Nutzer, unbegrenzte Nutzergeräte, für nichtkommerzielle Privatnutzung. Eignung des öffentlich angebotenen Planers anhand der [Bedingungen](https://tailscale.com/terms) offen. Keine Testphase, kein Upgrade oder Zusatzprodukt. | [Freie Implementierungen](https://www.wireguard.com/), Kernel GPLv2, andere Komponenten je nach Projekt. Kein Abo für den eigenen Tunnel. Nur geeignet, wenn Anschluss, Adresse, Namensauflösung und Gegenstelle ohne Mehrpreis vorhanden sind. |
| Spätere Einrichtung | [Raspberry Pi OS](https://tailscale.com/docs/install/linux) und [Android](https://tailscale.com/download/android) mit persönlich autorisierten Geräten. Private HTTPS-Weiterleitung etwa über [Serve](https://tailscale.com/docs/features/tailscale-serve), kein Funnel. | [Android und Debian/Linux](https://www.wireguard.com/install/) mit eigenen Geräteschlüsseln, fester Tunneladresse und Gegenstelle. HTTPS samt vertrauenswürdiger Namensauflösung gesondert lösen. |
| Router und Empfang | [NAT-Traversal](https://tailscale.com/docs/reference/faq/firewall-ports) meist ohne eingehende Freigabe. Vermittlung über DERP möglich, zusätzliche Latenz. Wechsel zwischen Mobilfunk und WLAN praktisch testen. | Erreichbarer UDP-Endpunkt nötig. Bei Pi hinter NAT eventuell gezielte Weiterleitung, bei IPv6 gezielte Firewallregel. CGNAT oder UDP-Filter können den direkten Weg verhindern. [Keepalive](https://www.wireguard.com/quickstart/) erhält bei Bedarf NAT-Zuordnungen, schafft keinen Empfang. |
| Anmeldung | [Zugriffsregeln](https://tailscale.com/docs/features/access-control/acls) explizit setzen, ohne eigene Regeln droht allgemeiner Zugriff. [MFA beim Identitätsanbieter](https://tailscale.com/docs/multifactor-auth). Server-Schlüsselablauf planen. | Peer-Schlüssel identifiziert ein Gerät. Persönliche Anmeldung, zweiter Faktor und Rollen sind separat erforderlich. |
| Beschränkung | Nur zugelassenes Betreibergerät zur privaten HTTPS-Adresse und zum Webport. Keine Subnetze, Exit-Nodes oder SSH-Rechte. [Zertifikatsnamen](https://tailscale.com/docs/how-to/set-up-https-certificates) können öffentlich sichtbar sein, neutrale Namen wählen. | Nur die Zieladresse im Tunnel, kein Standardweg. Zusätzlich serverseitig nur den Webport aus dieser Peer-Adresse erlauben. Kein Routing oder Forwarding ins LAN. AllowedIPs allein beschränkt keine Ports. |
| Telefon verloren | Über getrennten vertrauenswürdigen Zugang [Gerät entfernen](https://tailscale.com/docs/features/access-control/device-management/how-to/remove), Wiederanmeldung verhindern und Gerätefreigabe prüfen. | Vom getrennten Wartungszugang Peer entfernen, altes Profil sperren und neues Schlüsselpaar nur dem Ersatzgerät zuordnen. |
| Wartung und Dritte | Weniger NAT-Aufwand, Abhängigkeit von Identitätsanbieter, Steuerdienst, ggf. Relays und fortbestehender Tarifeignung. | Höherer eigener Aufwand für Netz, Schlüsselwechsel, Erreichbarkeit, Sperrung und Notfallzugang. Keine zusätzliche zentrale Vermittlung eingeplant. |

**Bei Ausfall des privaten Zugangs** bleibt die Betreiberseite geschlossen. Mobile Entscheidungen warten, bis der private Zugang wieder möglich ist.

**Für beide Wege.** Browser nur an den privaten HTTPS-Endpunkt. App-Dienst auf Loopback hinter privatem Zugang, eingehend standardmäßig sperren. Negative Tests gegen SSH, DSM, SMB, Router, andere LAN-/VPN-Geräte, IPv6 und fremde Konten. Persönlicher Passkey mit Benutzerprüfung oder zweiter Faktor, getrennt hinterlegte Wiederherstellung, kurze widerrufbare Sitzungen, sichere Cookies, CSRF-Schutz und erneute Bestätigung des konkreten Auftrags. Bei Geräteverlust zusätzlich Websitzungen und Anmeldemittel entziehen, ausstehende Aktionen anhalten und Protokoll prüfen. Siehe [OWASP MFA](https://cheatsheetseries.owasp.org/cheatsheets/Multifactor_Authentication_Cheat_Sheet.html), [Sitzungen](https://cheatsheetseries.owasp.org/cheatsheets/Session_Management_Cheat_Sheet.html) und [Transaktionsbindung](https://cheatsheetseries.owasp.org/cheatsheets/Transaction_Authorization_Cheat_Sheet.html).

**Mobil** sind Status, Vergleich anfordern, Quellen einsehen, Texte prüfen, redaktionell entscheiden, zurückstellen, bestätigte Vorgänge nachlesen und eine sichere Pause sinnvoll. Bei Empfangslücken kleine textbasierte Ansichten vor Bildern, Uhrzeit des letzten belegten Standes sichtbar lassen. Keine Offline-Zustimmung in einer Sendewarteschlange. **Getrennte Wartung** für Netz, Konten, Gerätewiderruf, Paketschlüssel, Host-Updates, Dateizugriff, Reparatur einer Sicherung, Referenzwechsel und Aufhebung ungeklärter Konflikte. Kein Terminal, Dateibrowser, Desktop oder NAS-Login in der Betreiberansicht.

## Getrennter Sicherungsspeicher und Wiederherstellung

A liegt lokal. B ist eine eigenständig rücklesbare Kopie in einem dedizierten Projektordner. Nur der getrennte Sicherungsprozess erhält ein eigenes Konto ohne Administration. Weder Webdienst noch Monitor, Signierer oder Telefon kennen dessen Zugang. Keine Paketsignierschlüssel im Abbild. Keine öffentliche NAS-Erreichbarkeit, keine ROCKHARZ-Dienste, Container oder VPN-Endpunkte auf dem NAS. Keine Annahme über DSM, Dateisystem oder verfügbare Funktionen.

- Vor Nutzung effektive [Benutzer-, Gruppen- und Ordnerrechte](https://kb.synology.com/en-sg/DSM/tutorial/no_access_after_granting_permission) einschließlich Vererbung prüfen. Nur Projektordner, kein Lesen, Auflisten, Schreiben oder Löschen in anderen Freigaben. Übertragen nur fertig inventarisierter Generationen. Neue Namen je Generation. Neuer Zugang zum Rücklesen ohne Schreibrecht, soweit verfügbar.
- Ein Ordnerkennwort schützt vor fremder Anmeldung. Ein berechtigter Schreiber kann je nach Rechten auch löschen, verschlüsseln oder ersetzen. Frühere Generationen separat gegen Veränderung und Löschung durch diesen Schreiber schützen, z. B. durch nachgewiesene wirksame Speicherrechte oder getrennt verwahrte unveränderliche Kopien. Verfügbarkeit offen. Eine Versionierung unter denselben kompromittierbaren Rechten reicht nicht. Siehe [CISA zur Wiederherstellung](https://www.cisa.gov/stopransomware/ransomware-guide).
- Jüngste bestätigte Referenz getrennt von A, B und deren Schreibern schützen. Sie bindet Format, Kanal, Jahr, vollständiges Inventar, Inhalt, Generation und Vorgänger. Niemals nach Dateidatum, höchster Nummer oder Mehrheit allein wählen. Fehlt ein Nachweis, regulären Betrieb sperren. Eine belegte Einzelkopie darf nur für Untersuchung und kontrollierte Reparatur dienen. Widerspruch, gemeinsame Rückstufung oder verlorene Referenz erfordern unabhängige Klärung. Niemals als leere Neuinstallation beginnen.
- Bei Verlust des Pi Schreibrechte und betroffene Schlüssel sperren, vertrauenswürdige Umgebung wiederherstellen, B gegen unabhängige Referenz prüfen, A neu aufbauen, beide erneut lesen und frische Quellen prüfen. Bei Kompromittierung auch Schlüsselrotation und unabhängige Kontrolle des öffentlichen Kanals. Zwei Geräte am gleichen Ort teilen Strom-, Brand- und Diebstahlrisiken. Räumlich unabhängige Wiederherstellung bleibt offen.

## Dauerbetrieb und Ressourcen

**Planung, keine Messung.** 4 GB erscheinen für zeitversetzte Python-Aufgaben und eine kleine private Webansicht plausibel. Nur ein Vergleich und ein Paketbau zur Zeit, Recherche, Medien und Sicherung begrenzen. Keine lokalen Android-Builds oder dauerhaften Testbrowser einplanen. Vorher Grundlast vorhandener Dienste messen, dann Spitzen von RSS, verfügbarem RAM, Swap, Temperatur, Drosselung, freien Bytes und Inodes bei Kaltstart, vollem Vergleich, Bildänderungen, Signatur und Rücklesen zusammen erfassen. Bei Speicherdruck oder Laufzeit über dem 15-Minuten-Takt keine parallele Aufholschlange starten.

[Lokale Übertragungsmessung](PHASE_09G_LOKALE_UPDATEKETTE.md) als Größenordnung, nicht als Messung der SSD-Belegung. 8.687.926 Bytes Vollabruf, davon 8.240.574 Bytes für 42 Bilder. 447.352 Bytes bei einer Verschiebung sagen nichts über die Größe einer vollständigen Sicherung aus. 100 unkomprimierte Kopien des Vollabrufs entsprächen rund 869 MB **je Ziel**. Eine Kopie täglich rund 3,17 GB pro Jahr. Daher nicht nach jedem Vergleich ein komplettes öffentliches Paket archivieren. Zustandsänderungen separat versionieren und auf beiden Zielen prüfen. Bei beispielhaft 100 kB privatem Log je Viertelstunde entstehen 9,6 MB pro Tag, 288 MB in 30 Tagen, rund 3,5 GB im Jahr ohne Rotation. Reale Bilder, private Daten, Datenbanken, Staging, Dateisystem und bestehende Belegung zusätzlich messen. Geschützte Historie von rotierenden Diagnoseprotokollen trennen. Platzreserve für mindestens zwei neue Vollstände plus temporäre Daten und Wiederherstellung kalkulieren. Vor Engpass pausieren, keine letzte bestätigte Kopie löschen.

**Neustart.** Geplanter [systemd-Timer](https://www.freedesktop.org/software/systemd/man/latest/systemd.timer.html) und eigener [Dienst](https://www.freedesktop.org/software/systemd/man/latest/systemd.service.html) mit begrenzten Neustarts und Wartezeiten. Nach Stromausfall zuerst Laufwerk, Referenz und beide Bestände prüfen. Keine zuverlässige Uhr nach Kaltstart voraussetzen. [Zeitsynchronisation abwarten](https://www.freedesktop.org/software/systemd/man/latest/systemd-time-wait-sync.service.html) und den tatsächlich verwendeten Zeitdienst sowie Sprünge gegenüber der letzten Referenz prüfen. UTC für Belege, Berlin für Anzeige, monotone Zeit für Fristen im laufenden Prozess. Bei unsicherer Zeit sperren. Danach LAN, DNS, TLS und Quellen testen. Verpasste Intervalle als Lücke dokumentieren, einmal frisch vergleichen, nie rückwirkend Erfolge eintragen. Kandidaten neu bewerten, unbekannte Veröffentlichungsantwort zuerst am Kanal auflösen. Ausfall bis zum nächsten echten automatischen Erfolg separat sichtbar lassen.

**Pflege.** Wöchentlich und vor Festivalbeginn [offizielle Sicherheits- und Systemaktualisierungen](https://www.raspberrypi.com/documentation/computers/os.html) sowie Python-Abhängigkeiten, VPN und Schlüsselablauf prüfen. Akute Lücken kurzfristig behandeln, bei Bedarf pausieren. Vor Updates Wiederherstellbarkeit sichern, danach Neustart, Rechte, Uhr, Vergleich, Signaturprüfung und Rücklesen testen. Keine ungeprüfte Hauptversionsumstellung am Festivaltag.

## Strom und Betriebsvergleich

Beispiel mit 365 Tagen, 8.760 Stunden, 730 Stunden je Durchschnittsmonat und 0,35 €/kWh. Verbrauch = mittlere Wirkleistung an der Steckdose × Stunden / 1.000. Kosten mit ungerundeten Werten berechnet.

| Ø Leistung inklusive SSD und Netzteil | kWh/Monat | €/Monat | kWh/Jahr | €/Jahr |
|---|---:|---:|---:|---:|
| 3 W | 2,19 | 0,77 | 26,28 | 9,20 |
| 5 W | 3,65 | 1,28 | 43,80 | 15,33 |
| 8 W | 5,84 | 2,04 | 70,08 | 24,53 |

1 € entspricht 3,91 W, 2 € entsprechen 7,83 W im Monatsmittel. Bei 31 Tagen sind es für 2 € nur 7,68 W. Weniger als 1 € ist unproblematisch. 8 W liegen knapp über 2 € und sind nicht als eingehalten gewertet. **Nur für Pi-Strom** ist die frühere Vorgabe auf ungefähr 1–2 €/Monat erweitert. Für weitere Ausgaben bleiben 0 € verbindlich. Mehrverbrauch durch NAS-Aufwachen oder den Windows-Signierplatz gesondert erfassen und ohne Klärung nicht als kostenfrei ansetzen.

**Messplan für einen gesonderten Auftrag.** Vorhandenes geeignetes Zwischenmessgerät verwenden oder kostenlos ausleihen. Ohne geeignetes Gerät bleibt der Nachweis offen. Tarif und Abrechnungszeitraum festhalten. Bestehende Nutzung zuerst ohne ROCKHARZ über mehrere typische Tage erfassen. Danach 7–14 Tage an der Steckdose einschließlich Netzteilverlusten und SSD messen, mit Leerlauf, 96 Sollterminen pro Tag, zusätzlichen Recherchen, Bildwechseln, beiden Sicherungen, Neustart und Festivallast. Je Phase Start, Ende, kWh und Anzahl erfolgreicher Läufe notieren. Mittlere Watt = 1.000 × kWh / Stunden. Gesamtwert und Mehrverbrauch gegenüber einer vergleichbaren Ausgangswoche getrennt ausweisen, bei sonst ausgeschaltetem Pi den gesamten Betrieb ansetzen. Keine doppelte Addition von SSD oder Verlusten. Mit tatsächlichem Tarif auf Monat und Jahr hochrechnen, Messunsicherheit und Lastspitzen berücksichtigen. Bei Überschreitung Dienstumfang oder Laufzeiten neu entscheiden.

| Weg | Verfügbarkeit und Arbeit unterwegs | Schutz, Kosten und Grenze |
|---|---|---|
| Pi am LAN, zunächst C, später eventuell B | Zeitplan unabhängig von GitHub-Starts, kein Fernstart für die Sichtung. Betrieb bei Handy-Ausfall denkbar. | Laufende Pflege und Heimanschluss nötig. Strom messen. Schlüsselarchitektur, zweite Sicherung, unabhängige Referenz und Ausfallwächter offen. |
| Windows auf Abruf (verworfen) | Früher betrachtete Möglichkeit eines getrennten Prüfers mit Dienststart. | PC bleibt aus. Weder Fernstart noch Mehrverbrauch eingeplant. |
| Vollständig in der Cloud | Kein Heimrechner nötig. Kostensicherer privater Speicher, Berechtigungen, Signierung, Sicherung und verlässlicher Takt sind nicht nachgewiesen. | [Öffentliche Standardrunner](https://docs.github.com/en/billing/concepts/product-billing/github-actions) sind derzeit kostenfrei, aber kein vertraulicher Dauerbetrieb. Private Kontingente und [Budgets](https://docs.github.com/en/billing/concepts/budgets-and-alerts) allein belegen keine vollständige Ausgabensperre. Kein Abo, keine Testphase. |

**GitHub bleibt als Ausgabekanal denkbar.** [Releases](https://docs.github.com/en/repositories/releasing-projects-on-github/about-releases) erlauben derzeit bis 1.000 Assets je Release unter je 2 GiB. Ein öffentlicher Kanal braucht trotzdem eine getrennt gesicherte aktuelle Referenz und Prüfung von Umleitungen, Verfügbarkeit und Nutzungsbedingungen. [Pages](https://docs.github.com/en/pages/getting-started-with-github-pages/github-pages-limits) hat u. a. eine weiche Bandbreitengrenze von 100 GB/Monat. Keine dauerhafte Zusage. Vor Nutzung Kostenstopp für alle betroffenen Produkte nachweisen. Der [historische Vergleich](PHASE_09G_BETRIEBSVERGLEICH.md) am 15.12.2026 um 20:32:17 MEZ ergab 3 automatische Starts bei 55 Sollterminen und 3 manuelle Starts. Alle sechs Vergleiche waren erfolgreich. [Geplante Actions](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#schedule) können verspätet sein oder entfallen. Kein heutiger Live-Befund und keine garantierte Ausfallerkennung. GitHub als zusätzliche Gegenprüfung, niemals paralleler unkoordinierter Schreiber oder automatischer Ersatzsignierer. Notbetrieb zunächst nur lesend.

## Ausfallprobe und Verhalten auf dem Festival

Es gibt drei unabhängige Fragen. Kann das Handy den Dienst erreichen? Wie lange liegt der letzte vollständige Erfolg zurück? Funktioniert der automatische Zeitplan? Die Vorschau arbeitet in virtuellen Minuten am synthetischen Testtag, ohne Geräteabfrage, Netz, echte Signatur, Anmeldung oder dauerhafte Speicherung. Die Startwerte sind bewusst unterschiedlich. Der letzte Erfolg liegt zwei Minuten zurück und der automatische Lauf ist überfällig. Der Systembereich zeigt Laufzeit, Verbindungen, Sicherung, Speicher und offene Vorgänge. Ein Solltermin belegt keinen Start.

| Probe | Im Browser durchgespieltes Ergebnis | Grenze im Betrieb |
|---|---|---|
| A · Nur Mobilfunk fehlt | Drei Stunden im Zeitraffer, zwölf vollständige Vergleiche im 15-Minuten-Abstand. Beim zweiten Lauf Glutwald +15 Minuten, 18:15–18:45, signiert, A+B gelesen, einmal veröffentlicht und kontrolliert. Beim vierten Lauf **eigener späterer Vorgang** Waldzeichen zur persönlichen Klärung. Nach erneuter Anmeldung Verlauf und Paket einsehen. Wiederholung ohne Duplikat. | Nur eine ausdrücklich gewählte Zukunftssimulation. Keine allgemeine Automatik. Die übrigen Übungsfälle sind unabhängige Beispiele. Bei der Gegenprobe mit demselben Mischpaket bleibt die ganze Freigabe gesperrt. |
| B · Handy und Pi weg | 0 von 12 erfolgreich. Vorherigen Stand und vorbereitete Daten behalten. Nach Neustart bis zu einem vollständigen Vergleich gesperrt. Manueller Erfolg aktualisiert nur den fachlichen Stand. | Ein tatsächlicher Neustart muss Uhr, Speicher, Referenz und offene Aufträge zusätzlich prüfen. |
| C · Heimanschluss weg | Drei fehlgeschlagene Versuche. Kein neuer Erfolgszeitpunkt. Vorbereitete Arbeit bleibt erhalten. Nach Rückkehr erst vollständig vergleichen. | Das lokale Testpanel ist weiter bedienbar. Von unterwegs wäre der heimische Webdienst währenddessen unerreichbar. |
| D · Empfang direkt nach Zustimmung weg | Bestätigte Fassung genau einmal nachlesen. Bei zwischenzeitlicher Änderung erscheint die neue Fassung ohne alten Auftrag und erfordert erneute Prüfung. | Server benötigt dauerhafte, eindeutige Vorgangskennungen. Unbekannter Empfang bedeutet weder Zustimmung noch erneutes Senden. |
| E · GitHub oder Sicherung weg | GitHub sperrt die Veröffentlichung, nach Rückkehr neu prüfen. Fehlender NAS-Nachweis entwertet die Sicherungsstufe. Erst nach beidseitigem Rücklesen fortsetzen. Fehlende Referenz und fehlender Signierer sperren ebenfalls. | Remoteantwort, wirksame Berechtigungen und tatsächliche Ausfallsicherheit sind offen. |
| Zeitgrenze | Nach automatischem Erfolg bei 29 Minuten aktuell, ab genau 30 und bei 31 Minuten überfällig. Ein neuer manueller Erfolg behebt die Zeitplanstörung nicht. | Zeit ohne vollständigen Erfolg messen, niemals seit letztem Versuch. |

Weitere Ausfälle sind **Planungsfälle**, keine Tests am Gerät.

| Störung | Sicheres Verhalten |
|---|---|
| Stromausfall zu Hause | Pi, Router und B können gemeinsam fehlen. Letztes geprüftes Paket bleibt maßgeblich. Nach Wiederkehr vollständiges Startverfahren und neuer Vergleich. |
| Routerausfall | Ohne LAN-Pfad weder Fernzugang noch verlässlich B. Heimnetz reparieren, keine automatische Öffnung anderer Zugänge. |
| Internetanschluss | Kein Abruf und kein Hochladen. Lokal erhaltene Arbeit nach Rückkehr gegen Quellen und Kanal neu prüfen. |
| SSD defekt oder voll | Schreiben und Aktivieren stoppen. Keine leere Erstinstallation. B und getrennte Referenz für beaufsichtigte Wiederherstellung benötigen. |
| Pi defekt | Gerätezugang sperren, letzten Stand erhalten. Erst nach gesichertem Wiederaufbau und Ausschluss des alten Schreibers fortsetzen. Kein Ausweichen auf Windows. |
| NAS fehlt | Beobachtungen höchstens vorläufig halten. Keine bestätigte neue Generation mit nur A. |
| GitHub fehlt | Soweit Quellen erreichbar bleiben, lokal weiter vergleichen. Vor Fortsetzung Remotezustand und eventuell bereits angenommenen Auftrag abgleichen. |
| Mobilfunk fehlt | C wartet. B könnte später nur belegte eigenständige Zeitpakete verarbeiten. Keine Zustimmung durch Nichterreichbarkeit. |
| Mehrere Störungen zugleich | Jede Sperre einzeln auflösen. Telefon wieder online behebt weder Referenzverlust noch Heimnetzausfall. Kein paralleles Veröffentlichen aus der Cloud. |

## Nachweise und Entscheidung

[Automatisierter Browsertest](../scripts/tests/test_operator_preview.py) vom 17.12.2026 mit abgeschirmtem lokalen Chromium-Profil. Der erweiterte Einzeltest meldete 352 Prüfschritte je Breite bei 320, 360, 390, 412, 430, 768, 960 und 1440 CSS-Pixeln. Darin enthalten sind die 14 bisherigen Bedienabläufe, zusätzliche Zustandswechsel und Gegenproben mit anderer Identität, Bühne, Dauer und anderem Tag, ausdrücklicher Ablehnung, gesperrtem Mischpaket und mehreren Ausfällen. Der Zähler umfasst Layoutkontrollen nach Bedienhandlungen, keine 352 unabhängigen Testfälle. Geprüft wurden sichtbare Grenzen, horizontale Überläufe, Schaltflächen und Aufklappziele ab 44 px, CSP, fehlende externe Ressourcen und Zurücksetzen. Browserprüfung ersetzt keine Abnahme am Telefon.

Die isolierte Python-Regression ergab 452 von 452 erfolgreich, darunter sämtliche 451 zuvor erfassten Testnamen und der mobile Browsertest. Keine übersprungenen Tests. Dauer laut unittest 514,335 s, Prüfhülle 515,875 s. Der letzte gesonderte Vorschaulauf dauerte laut unittest 16,143 s. Bei der separaten Listenprobe wurden auf allen acht Breiten je 29 Häkchen, Fortschrittsanzeige, Zurücksetzen, Seitenbreite und ausbleibende Ressourcenabrufe geprüft. Die lokale Browserausführung dafür dauerte 4,304 s. Die Prüfliste speichert nichts dauerhaft. Keine Geräte-, JVM- oder echten Workflowläufe in diesem Auftrag.

Die frühere unabhängige Wiederholung vom 17.12.2026 mit 126 Schritten je Breite und 768 kontrollierten Arbeitspfaden betrifft ausschließlich die Ausgangsversion. Die neue Fassung wartet auf gemeinsame visuelle und funktionale Abnahme. Die [46 Punkte zur Festivalzentrale](PHASE_09G_PI_PRUEFLISTE.html) sind eine lokale Arbeitshilfe ohne Speicherung oder Freigabewirkung. Die 32 fachlichen Prüfpunkte zur Mischpaketfassung sind darin weiterhin enthalten. Die [neuen Bedienwege](PHASE_09G_MOBILER_BETRIEB.md#festivalzentrale) folgen dem am 17.12.2026 bestätigten Entwurf.

**Nachtrag zur Mischpaketprobe vom 17.12.2026.** Die 352 Schritte und 29 Häkchen oben dokumentieren die ursprüngliche Pi-Fassung. Codex bestätigte die 352 Schritte auf allen acht Breiten. Die Zusatzprüfung deckte eine abweichende Anzeige auf. Die Sperre der Veröffentlichung griff bereits. Die korrigierte Simulation zeigt bei der Mischpaketprobe neun offene Fälle, darunter vier gesperrte und fünf redaktionell bearbeitbare. Die 32-Punkte-Liste prüft Karten, Details, Filter und Anzahl getrennt. Zurückgestellte Fälle bleiben offen. Ein Dienstausfall kann eine Aktion unterbrechen, ohne die fachliche Zuordnung zu ändern. Vor der Plattformentscheidung bleibt die sichere automatische Signierung bei ausgeschaltetem Windows-Rechner zu untersuchen.

1. Zunächst A und B direkt vergleichen, dann D mit geänderter Fassung und E durchspielen. Sind Rückblick, Alter, Sperre und nächste Handlung sofort verständlich?
2. Sind Warten, fehlender Empfang und eine unbekannte Serverstörung bei der gewählten Pi-Plattform klar unterscheidbar?
3. Der private Netzweg ist für die befristete Testseite und die funktionale Leseprobe der separaten Test-App belegt. Vor Betrieb bleiben App-Anmeldung, unabhängiger Referenzstand, getrennte Sicherung und Schutz bei Geräteverlust nachzuweisen. Ohne diese Nachweise bleibt B gesperrt.

Die Plattform steht fest. Für die weiteren Schritte gilt der [Entwicklungsfahrplan](ENTWICKLUNGSFAHRPLAN.md). Keine Betriebsfreigabe und keine Änderung an App oder 09F-Automatisierung.
