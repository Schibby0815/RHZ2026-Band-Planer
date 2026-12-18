# Testplan: RHZ Band Planer (Multi-Year & Dynamic Data)

## Abschlussregression im Windows-Labor

**18.12.2026 · Phase 09G Teil 5B.** Arbeitsbestand mit 778 Pfaden auf `1b0d4d4`. Ausschließlich lokale Proben. Die unabhängige Kontrolle ist abgeschlossen. Der Windows-Laborumfang ist gemeinsam technisch abgenommen und zur Sicherung freigegeben.

**Unabhängige Wiederholung durch Codex.** Alle 494 Python-Tests in 19 Gruppen bestanden in 979,188 s, einschließlich der 492 ursprünglichen Test-IDs und der Tests 32 und 33. Test 27 bestand mit der korrigierten Prüfhilfe. Der Konkurrenztest scheiterte mit Windows-1252 im Kindprozess erneut. Mit `PYTHONUTF8=1` bestanden die Gegenprobe und der Gesamtlauf. Diese Umgebungsbedingung bleibt verbindlich.

Die separate Paketprobe bestand mit 6/6 Methoden und 467/467 Schritten. Codex bestätigte die beiden Signierungsdurchgänge und wiederholte die Tests 32 und 33 mit Windows- und LF-Arbeitsbytes. Bei beiden JVM-Wiederholungen stimmten alle 90 Testnamen und Ergebnisse überein. Die einzige Auslassung betrifft weiterhin symbolische Verzeichnislinks unter Windows. Der Abgleich bestätigte 81 lokale Abrufe der Transferprüfung und separat 51 der Updatekette, die Wiederverwendung aller 42 Bilder bei reinen Zeitänderungen, die Ersparnis von 8.240.574 Byte und den Offline-Neustart nach simulierter Übernahme.

### Vollständige Python-Testsammlung

Aus dem Projektstamm in einer eigenen PowerShell-Sitzung mit CPython 3.12.14 und `cryptography` 50.0.2. Die Variable `$Python` enthält den vollständigen Interpreterpfad. UTF-8 auch für die von den Tests gestarteten Python-Prozesse setzen.

```powershell
$env:PYTHONUTF8 = '1'
& $Python -E -s -B -X utf8 -m unittest discover -s scripts/tests -v --durations 0
```

**494/494 in 1.022,680 s** (Gesamtaufruf 1.024,572 s). Alle 19 Gruppen mit identischen Test-IDs, sämtliche 492 ursprünglichen Tests und zusätzlich 32 und 33. Keine fehlenden, neuen, umbenannten, doppelten oder übersprungenen Tests. Gegenüber dem historischen Lauf unter `paketlabor-20261218` änderte sich nur das Ergebnis von Test 27. Test 27 bestand in 0,820 s, 32 in 2,388 s und 33 in 1,618 s.

**Reproduzierbare Umgebungsabhängigkeit.** Im ersten aktuellen Durchgang ohne UTF-8-Vorgabe für Kindprozesse bestanden 493/494 in 738,710 s. Test 27 war bereits erfolgreich. Im Konkurrenztest `test_two_separate_runner_processes_race_one_authoritative_release` konnte der UTF-8-Hauptprozess die erwartete Ablehnung des zweiten Schreibers nicht lesen. Der Kindprozess gab das „ü“ in „Infrastrukturprüfung“ als Windows-1252-Byte `fc` aus. Dadurch fehlte der Text für die Prüfung auf „fortgeschrieben“. Die isolierte Reproduktion scheiterte in 30,919 s und bestand mit UTF-8 im Kindprozess in 31,548 s, jeweils einschließlich Klassenaufbau. Mit identischem Testaufruf und UTF-8 für die Kinder bestand anschließend der vollständige Lauf. Kein Eingriff in Tests oder Programmcode. Die Abhängigkeit von der Prozessumgebung besteht fort.

### Getrennte Laborprüfungen

Jeweils den unten dokumentierten Paketaufruf mit frischem Arbeitsbereich verwenden. Die Vergleichsbasis sind die zwei abgenommenen Durchgänge unter `zuordnung-20261218`. Pro Schritt Namen, Folge, Erwartung, Ergebnis, Code und alle gespeicherten Zustände vor und nach der Aktion abgleichen. Zufallswerte anhand ihrer Zuordnung und Wiederverwendung bewerten. Gleiche feste Prüfsummen beibehalten. Die Auswertung zählt Änderungen an Befehlen, Freigaben, Widerrufen, Paketregister, Uploads, Referenz und aktiver Ausgabe je Schritt.

| Methode | Schritte je Lauf | Lauf 1 in s | Lauf 2 in s |
|---|---:|---:|---:|
| Zuordnung verspäteter Befehle | 49 | 58,550 | 47,121 |
| Schreibgrenzen | 107 | 130,277 | 114,371 |
| Unterbrechungen und Wiederanläufe | 51 | 59,594 | 43,771 |
| Abschließende Freigabeprüfungen | 49 | 56,332 | 48,299 |
| Zusätzliche Bedienprüfungen | 126 | 113,593 | 107,028 |
| Freigabe und Gegenproben | 85 | 73,049 | 66,729 |
| **6/6 Methoden** | **467** | **491,398** | **427,322** |

Keine Abweichung zu den beiden Referenzen. 60 unterschiedliche öffentliche Rollenfingerabdrücke. [Zustände und Schutzwirkungen](PHASE_09G_AUTOMATISCHE_SIGNIERUNG.md#ergebnis-der-abschlussregression).

Die [isolierte Windows-Probe](#isolierte-signierungsprobe-32-und-33) lief zusätzlich zweimal mit Auswahl `both`. 32 und 33 bestanden in 2,675 und 1,880 s sowie 2,773 und 1,717 s. Die Starter liefen 6,773 und 6,923 s. Sechs unterschiedliche temporäre Testschlüssel. Die [vier LF-Prüfsummen](PHASE_09G_RASPBERRY_PI.md#neuer-windows-prüfstand) und alle Rohbytevergleiche stimmten. Je Test 32 drei gültige und sieben abgelehnte Prüfungen. Je Test 33 vollständiger Folgevergleich mit `NO_CHANGES`, null Änderungen, keinem Kandidaten und anschließend `ERROR_PATH_SAFETY` bei Überlappung. Alle Laborbereiche bereinigt.

### Neun Host-JVM-Suiten

Mit dem vorhandenen Interpreter in `RHZ_09G_TEST_PYTHON`, JBR 21.0.11 und Gradle 9.6.0 offline in einer frischen Projektkopie ausgeführt. `:app:testDebugUnitTest` mit den neun bisherigen Klassen aus dem lokalen Kotlinvergleich. Alle 90 Namen und Ergebnisse stimmen mit den früheren Protokollen überein. 89 bestanden, keine Fehler. Einzig `FestivalDataPackageValidatorTest/testDirectoryValidation_rejectsSymbolicDirectoryLinks` wurde wegen der Windows-Rechte für symbolische Links übersprungen. Gradle-Aufruf 88,233 s.

- [Signierte lokale Updatekette](PHASE_09G_LOKALE_UPDATEKETTE.md) in 11,448 s. 51 erfolgreiche Loopback-Abrufe. Falsche Bestätigung abgewiesen, richtige Bestätigung akzeptiert. Offline Folge 2 ohne Rückfall wieder geöffnet, zusätzlich dreimal nach simuliertem Altern um 30 Tage. Folgeabgleich ohne Änderung oder Kandidaten.
- [Transferprüfung](PHASE_09G_AUTOMATISCHE_ZEITREGELN.md) in 4,836 s. Separat 81 erfolgreiche Loopback-Abrufe mit denselben Pfaden und Bytezahlen wie zuvor. Kaltstart 51 Abrufe, eine und mehrere Verschiebungen je 9 mit 42 wiederverwendeten Bildern, Bildwechsel 10 mit 41 wiederverwendeten Bildern und unveränderter Index 2 Abrufe. Bei einer Verschiebung 8.240.574 Byte gegenüber dem Kaltstart eingespart.

Einzelzeiten, Namenslisten, Zustandsvergleiche und Sollwerte liegen lokal unter `build/phase09g/abschluss-20261218-133343/`. Prüfzeiten einzelner Methoden sind in den Programmzeiten enthalten. Kein Gerätetest und keine echte Updateübernahme. Der vollständige Benutzerdatenablauf weiter unten bleibt verbindlich.

## Reguläre synthetische Paketprobe

**Windows, 18.12.2026 · Phase 09G Teil 5B.** Eigenständige unittest-Auswahl außerhalb der normalen Testsuche. Aus dem Projektstamm in PowerShell mit dem vorhandenen CPython 3.12.14 samt `cryptography` 50.0.2 und einem eigenen temporären Arbeitsbereich ausführen. `$Python` enthält den vollständigen Interpreterpfad.

```powershell
Push-Location scripts/tests
try {
    1..2 | ForEach-Object {
        & $Python -E -s -B -X utf8 -m unittest -v --durations 0 package_lab
        if ($LASTEXITCODE -ne 0) { throw "Paketprobe fehlgeschlagen" }
    }
} finally {
    Pop-Location
}
```

Der [Treiber](../scripts/tests/package_lab.py) verwendet [synthetische Daten und Freigabeprüfung](../scripts/tests/package_lab_fixture.py) sowie [kurzlebige Arbeitsprozesse](../scripts/tests/package_lab_roles.py). Zusätzlich braucht er die normalen Checker-Module, sieben lokale Schemas, die lokale Monitor-Workflowdatei zur Prüfsummenbildung sowie die Testhilfen `fixture_builder`, `time_observer_fixture` und `comparison_selection_fixture`. Keine Zugangsdaten, echten Festivalbestände oder externen Dienste bereitstellen. Die Liste der 73 Dateien für die frühere Signierungsprobe reicht hierfür nicht.

Pro Methode entsteht ein privates JSON-Protokoll unter `build/phase09g/package-lab`. Optional bezeichnet `RHZ_LAB_NAME` einen eigenen Unterordner unter `build/phase09g` (ASCII-Buchstaben, Ziffern und Bindestriche). `scenarios` enthält Erwartung, Ergebnis, Code und Sekunden. Die Hashes `before` und `after` verweisen auf `states`. Code 4 bedeutet erwartete Ablehnung im Kindprozess, 73 einen absichtlichen Prozessabbruch und `null` eine direkt abgefangene Ausnahme ohne eigenen Prozess. Bei Konkurrenz stehen zwei Ergebnisse nebeneinander. Auch `completed`, `clean` und das abschließende unittest-Ergebnis prüfen. [Ablauf und Grenzen](PHASE_09G_AUTOMATISCHE_SIGNIERUNG.md#windows-labor-am-18-dezember-2026).

**Erstprobe vor der Korrektur.** Die Tabelle und die drei folgenden Punkte dokumentieren den damaligen Stand mit zwei Methoden.

| Messung in Sekunden | Lauf 1 | Lauf 2 |
|---|---:|---:|
| Freigabe und Gegenproben | 71,017 | 69,143 |
| Abbrüche und Wiederanläufe | 43,565 | 43,046 |
| unittest gesamt, jeweils 2/2 | 114,583 | 112,190 |

- Je Freigabeprobe 85 protokollierte Schritte einschließlich 45 Ablehnungen mit Zustandsvergleich. Darunter abweichender Ursprung, fehlende oder veränderte Zustimmung, widersprüchliche Quellen, veraltete Auswahl, manipulierte Dateien und Signaturen, Kanal, Schlüsselrollen, Sequenz und Vorgänger, fehlerhafte Sicherungen und Referenzen, unvollständiges oder privates Angebot. Vier Prozesspaare konkurrieren um Zustimmung, Paket, Referenz und Aktivierung. Je Folge genau ein gespeicherter Beleg, ein Paket und je ein wirksames Schreiben der Referenz und der Aktivierung.
- Je Wiederanlaufprobe 51 Schritte. Elf harte Unterbrechungen nach Entscheidung, nach dem signierten Register-Commit, im Export, nach A, nach B, nach dem Rücklesen, unmittelbar vor und nach der Referenzbestätigung, im Upload sowie unmittelbar vor und nach der Aktivierung. Beide Kopien wieder getrennt prüfen. Kein erneutes Signieren beim Export. Die vorherige Ausgabe muss bis zur vollständigen Umschaltung lesbar bleiben.
- Vier frische Arbeitsbereiche, 20 verschiedene öffentliche Rollenfingerabdrücke und vollständige Bereinigung. Die Schritte sind Teilprüfungen in zwei Methoden. Die Android-Prüfung mit dem [verbindlichen Benutzerdatenablauf](#4-verbindlicher-testablauf-zum-schutz-der-benutzerdaten--trennung-der-testumgebungen) bleibt ein eigener Auftrag.

**Historischer Regressionsbefund vor der Kompatibilitätskorrektur.** Die frühere Referenz von 492/492 schloss 32 und 33 aus. Die vollständige lokale Testsuche ergab 493/494 in 696,091 s ohne Auslassungen. Davon 491/492 aus der Referenz und zusätzlich 32 und 33 bestanden. [Test 27](../scripts/tests/test_rockharz_checker.py#L1284-L1301) verbietet `sysconfig` in sämtlichen Python-Quellen unter `scripts`. Die später hinzugekommene Signierhilfe importierte in Zeile 6 von `1b0d4d4` das Modul. Auch isoliert scheiterte die Regel. Beide Dateien blieben unverändert. Die vier damaligen Methodenausführungen im Labor sind separat gezählt. Die unabhängige Prüfung bestätigte, dass Test 27 auf `f193d4e` besteht und auf `1b0d4d4` am Import scheitert. `sysconfig.get_platform()` funktioniert unter Python 3.12.14. Test und Signierhilfe blieben im Korrekturlauf zur Aktivierung unverändert.

### Späte Freigabeprüfungen

Nach der ersten [Korrektur der Aktivierung](PHASE_09G_AUTOMATISCHE_SIGNIERUNG.md#freigabe-bis-zur-aktivierung) führte der obige Befehl vier Methoden je Durchgang aus. Die früheren Messungen für zwei Methoden bleiben separat erhalten. Die unabhängige Kontrolle hatte zusätzlich 14 Gegenproben bestanden. In zwölf weiteren Fällen auf Windows und in der LF-Kopie ergaben sich sieben Abweichungen. Die lokale Vorprobe mit der alten Logik reproduzierte genau diese sieben in 45,800 s.

| Jeweils vor einer neuen wirksamen Änderung | Referenz vorher | Aktivierung vorher | Referenz korrigiert | Aktivierung korrigiert |
|---|---|---|---|---|
| Unverändert | 3/2 | 3/3 | 3/2 | 3/3 |
| Abgelaufen | 3/2 | 3/3 | 2/2 | 3/2 |
| Neuer Vergleich läuft | 2/2 | 3/3 | 2/2 | 3/2 |
| Entscheidung zurückgezogen | 2/2 | 3/3 | 2/2 | 3/2 |
| Nachrichtenbeleg fehlt | 2/2 | 3/3 | 2/2 | 3/2 |
| Auftragssignatur beschädigt | 3/2 | 3/3 | 2/2 | 3/2 |

Die Angaben nennen bestätigte und sichtbare Folge **nach** dem jeweiligen Versuch. Ausgang jeweils 2/2 vor dem Referenzwechsel und 3/2 vor der Aktivierung. [Zwölf Fälle und zusätzliche Prüfungen](../scripts/tests/package_lab.py#L604-L737). Pro Störung die gespeicherten Zustände und das aktive Inventar vor und nach dem Aufruf vergleichen. Die positiven Kontrollversuche und Fehlerfälle laufen mit separat wiederhergestelltem Laborzustand.

- Die älteste Antwort ist um 12:00 UTC eingegangen. Um 12:29:59,999999 UTC darf der Auftrag noch wirken. Um 12:30:00 und 12:30:00,000001 UTC muss er sperren. Ein Neustart verlängert keine Frist.
- Alle sieben Rollen einzeln verändern. Fehlende, alte und widersprüchliche Belege, ungültige Auftragssignatur, abweichende gültige Zustimmung, geänderte Nutzbytes und Sicherungen sowie überholte Auswahl müssen sperren.
- Je Übergang in zwei getrennten Versuchen die bereits ausgeführte, noch unbestätigte SQL-Änderung anhalten. Der zweite Prozess versucht ohne Wartezeit einen weiteren Lauf einzutragen und den Auftrag zu ändern. Beide Versuche müssen an der SQLite-Sperre scheitern. Ablauf oder ein direkt eingebrachter Widerruf vor dem Commit müssen die Änderung einschließlich Zähler zurücknehmen.
- Bei 3/2 den unveränderten Auftrag nach vorübergehendem Belegverlust mit beiden wiederhergestellten Sicherungen erneut prüfen. Eine alte Entscheidungsdatei darf einen gespeicherten Widerruf nicht aufheben. Verlorene Antworten nach erfolgreichem Commit auch bei inzwischen abgelaufener Gültigkeit ohne neuen Schreibzugriff bestätigen.

**Korrekturlauf am 18.12.2026.** In einem Zwischenlauf bestanden alle zwölf Fälle. Bei einem absichtlich entfernten Auftrag erwartete die neue Zustandsprüfung nach der korrekten Sperre noch zwei Einträge. Sie prüft nun die jeweils exakt erwarteten Folgen. Die folgenden beiden vollständigen Durchgänge erfolgten danach.

| Messung in Sekunden | Korrekturlauf 1 | Korrekturlauf 2 |
|---|---:|---:|
| Zwölf späte Fälle, jeweils 12/12 | 54,453 | 51,237 |
| Zusätzliche Prüfungen an der Schreibgrenze | 132,258 | 115,343 |
| Freigabe und Gegenproben | 77,707 | 72,967 |
| Abbrüche und Wiederanläufe | 51,904 | 46,917 |
| unittest gesamt, jeweils 4/4 | 316,325 | 286,465 |
| Programm einschließlich Start und Ende | 317,344 | 287,354 |

Je Lauf 292 protokollierte Schritte einschließlich 49 für die zwölf späten Fälle und deren Aufbau sowie 107 für die zusätzlichen Prüfungen. Die bisherigen 85 und 51 Schritte blieben erhalten. Alle acht Arbeitsbereiche wurden bereinigt, die 40 öffentlichen Rollenfingerabdrücke waren verschieden. Bei allen zehn Sperren der zwölf Fälle pro Durchgang blieben die Vergleichswerte des gespeicherten Zustands und das aktive Angebot unverändert.

Die gezielte Regression bestand mit 246/246 in 421,617 s ohne Auslassungen. Sie umfasste 20 Freigabe-, 17 Infrastruktur-, 71 Zeitbeobachtungs-, 53 Laufauswahl-, 39 Migrations- und 46 Herkunftsprüfungen. Die vollständige Abschlussregression war für die Zeit nach der gesonderten Korrektur von Test 27 vorgesehen.

### Zuordnung von Bedienbefehlen

**Zweite Korrektur am 18.12.2026.** Der [Laboraufruf](#reguläre-synthetische-paketprobe) führt nun sechs Methoden je Durchgang aus. Die [Bedienbefehle](PHASE_09G_AUTOMATISCHE_SIGNIERUNG.md#verspätete-bedienbefehle) gelten genau für den angezeigten Auftrag. Die unabhängige Prüfung mit Windows-Arbeitsbytes und einer LF-Kopie ergab jeweils 2/6. Die eigene Vorprobe unter Windows reproduzierte in 43,428 s alle vier Abweichungen. Bei jeder wich sowohl die Befehlswirkung als auch die anschließende Verarbeitung ab. Die acht fehlgeschlagenen Einzelprüfungen gehören zu vier Fällen.

**[Sechs Zuordnungsfälle](../scripts/tests/package_lab.py#L739-L783).** Die ursprüngliche Konfiguration der ersten Änderung für denselben Auftritt aufbewahren. Die zweite Änderung mit eigener ID signieren, in A und B sichern und getrennt zurücklesen. Anschließend in unabhängigen Testvarianten die alten Befehle und den aktuellen Widerruf zustellen. Die Zahlen nennen Referenz und sichtbare Folge **nach der Folgeaktion**.

| Zeitpunkt | Befehl | Erwartete Antwort | Anschließende Verarbeitung |
|---|---|---|---|
| 2/2 vor Referenzwechsel | Widerruf 2 | STALE_ORDER | ADVANCED auf 3/2 |
| 2/2 vor Referenzwechsel | Zustimmung 2 | STALE_ORDER | ADVANCED auf 3/2 |
| 2/2 vor Referenzwechsel | Widerruf 3 | WITHDRAWN | REVOKED, bleibt 2/2 |
| 3/2 vor Aktivierung | Widerruf 2 | STALE_ORDER | ACTIVATED auf 3/3 |
| 3/2 vor Aktivierung | Zustimmung 2 | STALE_ORDER | ACTIVATED auf 3/3 |
| 3/2 vor Aktivierung | Widerruf 3 | WITHDRAWN | REVOKED, bleibt 3/2 |

**[Wiederholung und Konkurrenz](../scripts/tests/package_lab.py#L785-L919).** Für jede Variante den gespeicherten Zustand vor und nach dem Versuch vergleichen. Dazu gehören die konkrete Entscheidung und ihre Prüfsumme, Befehle, Freigaben, Widerrufe, Paketregister und Exporte, Referenzen, aktive Dateien und Schreibzähler. Ein alter Befehl muss den Zustand unverändert lassen. Ein aktueller Befehl darf genau einen passenden Eintrag und die zugehörige Entscheidung bewirken.

- Bei erstmaliger Zustimmung sowie vor Referenzwechsel und Aktivierung jeweils einen alten Widerruf und eine alte Zustimmung mit dem aktuellen Befehl konkurrieren lassen. Beide Reihenfolgen mit einer echten SQLite-Sperre erzwingen. Den aktuellen Auftrag anschließend regulär fortsetzen oder bei wirksamem Widerruf sperren.
- Veraltete Ansichten, fehlende Auftragskennung, abweichende Fassung, falschen Kanal, andere Änderungs-ID, geänderten Bericht, ausgetauschten Kandidaten und widersprüchliche Freigaben prüfen. Eine erneute Zustellung darf keinen Widerruf aufheben.
- Nach dem Speichern der Zustimmung, des Widerrufs oder der Aktivierung den Arbeitsprozess vor der Antwort beenden. Im frischen Prozess die vorhandene Wirkung ohne weiteren Eintrag bestätigen. Bei 3/3 darf ein Widerrufsversuch nur den aktiven Stand melden. Eine zusätzlich simulierte spätere Ablehnung und ein Fristablauf dürfen eine reine Aktivierungsbestätigung nicht verhindern.
- Bei der späteren mobilen Abnahme auch eine alte geöffnete Ansicht, Doppelbedienung und Wiederholung nach einem Funkloch praktisch prüfen. Ein Empfangshinweis darf weder die dauerhafte Entscheidung noch die erfolgreiche Veröffentlichung vorwegnehmen. Bei ungewissem Ausgang die ursprüngliche Kennung abfragen. Keine automatische Anwendung auf eine neuere Fassung.

| Methode in Sekunden | Lauf 1 | Lauf 2 |
|---|---:|---:|
| Sechs Zuordnungsfälle mit Aufbau | 52,496 | 49,096 |
| Weitere Bedienprüfungen | 120,022 | 107,849 |
| Zwölf späte Freigabefälle mit Aufbau | 56,488 | 49,049 |
| Schreibgrenzen | 128,734 | 116,682 |
| Freigabe und Gegenproben | 74,396 | 72,490 |
| Abbrüche und Wiederanläufe | 50,679 | 46,303 |
| unittest gesamt, jeweils 6/6 Methoden | 482,819 | 441,470 |
| Programm einschließlich Start und Ende | 484,515 | 442,465 |

Je Durchgang 467 Schritte. Die bisherigen 292 stimmen bei Namen, Folge, Erwartung, Ergebnis und Rückgabewert mit beiden vorherigen Läufen überein. Bei einem Widerrufsversuch nach bereits abgeschlossener Aktivierung lautet die Antwort jetzt ausdrücklich `ACTIVE`. Die Entscheidung bleibt erhalten. Die 175 zusätzlichen Schritte verteilen sich auf die sechs Zuordnungsfälle samt Vorbereitung und Folgeaktionen (49) und weitere Bedienprüfungen (126). Beide Male 6/6 Zuordnungsfälle und 12/12 späte Freigabefälle bestanden. Je zwölf geordnete Konkurrenzversuche und drei Doppelzustellungen mit genau einer wirksamen Entscheidung. Alle zwölf Arbeitsbereiche bereinigt, 60 verschiedene öffentliche Rollenfingerabdrücke.

Die erneute gezielte Regression bestand mit denselben 246 Test-IDs in 412,184 s ohne Auslassungen. Die unabhängige Nachprüfung bestätigte die 246 Ergebnisse per Protokollabgleich. Die vollständige Abschlussregression ist oben gesondert dokumentiert.

## Kompatibilität der Windows-Signierungsprobe

**18.12.2026 · Lokaler Prüfstand nach der Bedienprobe.** Aus `scripts/tests` mit CPython 3.12.14 und `-E -s -B -X utf8 -m unittest -v test_rockharz_checker.RockharzDataCheckerTest.test_27_python_312_compatibility_audit` prüfen. Vorher scheiterte die Importregel nach 0,571 s ausschließlich an `sysconfig`. Anschließend bestand dieselbe Methode in 0,658 s. Alle 65 Python-Dateien unter `scripts` einschließlich der drei Labormodule erfüllten die 3.12-Grammatik und die unveränderte Importregel. SHA-256 der Testdatei mit LF `1642d1ee8bc0a28a46e616244dcfdc68f3c69189f14540daecc1c87670db72ea`. Das frühere Gesamtergebnis 493/494 bleibt historisch.

**Architektur.** Den realen Windows-Befund `win-amd64` vor und nach der Änderung vergleichen. Zusätzlich vier gültige Kombinationen und 18 Ablehnungen mit synthetischen Eingaben prüfen. Dazu gehören fehlende, unbekannte, doppelte und abgeschnittene Angaben sowie widersprüchliche Wortbreiten. Alle 23 Prüfungen bestanden. Nur der AMD64-Interpreter lief tatsächlich.

**Wiederholung mit den [neuen Referenzwerten](PHASE_09G_RASPBERRY_PI.md#neuer-windows-prüfstand).** 32 und 33 einzeln in 2,989 und 2,186 s. Beide gemeinsamen Durchgänge dauerten im Starter 7,323 und 7,235 s. Weitere zehn Durchgänge mit je 2/2 bestanden. Geprüft wurden Windows-Arbeitsbytes, Git-Windows-Filter, LF, LF mit allen Windows-Prüfmitteln sowie einzeln mit Windows-Liste, -Hilfe oder -Starter, dateiweise gemischte Fassungen und Windows-Eingaben mit allen LF-Prüfmitteln oder nur LF-Hilfe. 26 erfolgreiche Methoden ohne Auslassungen, 39 verschiedene öffentliche Fingerabdrücke, alle temporären Bereiche bereinigt.

**34/34 Ablehnungen.** Die bisherigen Fälle unten einschließlich der unabhängigen Gegenproben wiederholt. Zusätzlich unter anderem falscher Festwert, gleich langer Austausch der Architekturangabe, fehlendes Modul und ungültige Zeilenenden der Prüfmittel. 32 Sperren beim Eingabeabgleich, zwei bei Änderungen der Quellbytes während Test 32. Bei verändertem Pfad oder gemeinsam manipulierter Eingabe und Liste greift bereits der feste Listenwert. Einzelzeiten, Rohwerte und Ablehnungsgründe lokal unter `build/phase09g/audit27-20261218-124438/`.

## Isolierte Signierungsprobe 32 und 33

Aus dem Projektstamm in **PowerShell 7** (ab 7.2, hier 7.6.9) den geprüften Interpreter über die lokale Variable `$Python` übergeben. Erforderlich sind CPython mit `cryptography` und ein privater temporärer Bereich. Windows PowerShell 5.1 blockierte den Start in der unabhängigen Prüfung. Keine Ausführungsrichtlinie ändern oder umgehen. Vorher Starter, Testhilfe und [Inventar](../scripts/tests/signing_probe.sha256) gegen die [festgelegten LF-Prüfsummen](PHASE_09G_RASPBERRY_PI.md#übergabe-für-die-signierungsprobe) abgleichen.

```powershell
./scripts/tests/signing_probe.ps1 -Python $Python -Selection 32
./scripts/tests/signing_probe.ps1 -Python $Python -Selection 33
./scripts/tests/signing_probe.ps1 -Python $Python -Selection both
./scripts/tests/signing_probe.ps1 -Python $Python -Selection both
```

Ausschließlich diese unveränderten Methoden ausführen.

- `test_rockharz_checker.RockharzDataCheckerTest.test_32_ed25519_package_index_signing_verification_and_security_guards`
- `test_rockharz_checker.RockharzDataCheckerTest.test_33_checker_diffs_against_last_published_baseline_not_bundled_assets`

Pro Methode eine neue Kopie, nur `archive_test` mit Folge 2. Die JSON-Protokolle auf vollständige IDs, Anbieteraufrufe, verschiedene öffentliche Fingerabdrücke über alle Läufe, Code 0, keine Skips, unveränderte Rohwerte je Baum und Bereinigung prüfen. [Ergebnisse und Aussagegrenzen](PHASE_09G_AUTOMATISCHE_SIGNIERUNG.md#windows-probe-am-18-dezember-2026). Die Kopie muss dem [kanonischen Git-Bestand](PHASE_09G_AUTOMATISCHE_SIGNIERUNG.md#wiederherstellung-aus-git) entsprechen. Original und Kopie dürfen sich ausschließlich in den dort festgelegten Zeilenenden unterscheiden. Die früheren 492/492 bleiben die Referenz. Der neue Prüfaufbau ergänzt ausschließlich diese zwei damals ausgeschlossenen Methoden außerhalb der allgemeinen Testsuche. Bestehende Test- und Produktivpfade wurden nicht geändert. Deshalb beschränkte sich die erneute Ausführung auf diese beiden Methoden.

Bei der Wiederherstellungsprüfung ausschließlich in frischen Kopien arbeiten. Jeweils beide Tests für Arbeitsbytes, Git-Filterausgabe, Git-Objekte mit LF, dateiweise unterschiedliche zulässige Fassungen und Git-Objekte mit Windows-Liste ausführen. Folgende 15 Gegenproben müssen vor Testbeginn scheitern.

- Zusätzliches Leerzeichen in Paket-JSON, geändertes Schema, geänderte Python-Quelle, fehlende Eingabe, verändertes Bild, geänderte Testhilfe und CRLF statt LF in Paket-JSON.
- Veränderte Prüfsumme, doppelte Liste, zusätzliches Leerzeichen in der Liste und zusätzlicher Eintrag mit übergeordnetem Pfad.
- BOM, zusätzliche Leerzeile, einzelnes CR und gemischte Zeilenenden innerhalb einer Datei.

**Abnahme vom 18.12.2026.** Die unabhängige Kontrolle bestätigte alle 16 erfolgreichen Methodenausführungen, 24 verschiedene öffentliche Fingerabdrücke und 15/15 Sperren im Korrekturlauf. Die eigene Gegenprüfung von Codex ergab fünfmal 2/2, 17/17 gesperrte Varianten sowie eine weitere Pfadsperre und zwei erkannte Änderungen während der Ausführung. Die sieben Negativfälle in Test 32 sowie `NO_CHANGES` und `ERROR_PATH_SAFETY` in Test 33 sind bestätigt.

**Git-Sicherung vom 18.12.2026 bestätigt.** Alle 71 Eingaben und drei Prüfmittel ließen sich aus `1b0d4d4` wiederherstellen. Der unabhängige Abgleich bestätigte die drei LF-Prüfsummen und den Gesamtwert der 73 Labordateien. [Schritt 12b auf ARM64](PHASE_09G_RASPBERRY_PI.md#übergabe-für-die-signierungsprobe) ist separat bestanden. Bei künftigen Wiederholungen nur mit 2/2 ohne Auslassungen, unveränderten Eingaben und vollständiger Bereinigung fortfahren.

## Lesende Herkunftsprüfung in Phase 09G Teil 4

Den ausgewählten Lauf anhand seiner numerischen Repository-, Workflow-, Run-, Versuchs- und Artefaktidentität prüfen. Serverdigest, unabhängig vorgegebene Prüfsumme, heruntergeladene Bytes, exaktes ZIP-Inventar, Job und Schritte abgleichen. Die gespeicherten Testantworten offline mit falschen Identitäten, fehlenden Schritten, abgelaufenem oder veränderten Artefakt und Transportfehlern prüfen. Den Abbruch beim letzten Umbenennen der statischen Site und den Wiederanlauf mit identischem akzeptiertem Kopf testen. [Anleitung und Grenzen](PHASE_09G_GITHUB_HERKUNFT.md)

Im Offline-Replay die Laufnummer und den JSON-Typ der Versuchsnummer einzeln ändern. Startzeit des Hauptlaufs entfernen oder hinter das Jobende setzen und die Aktualisierung vor die Erstellung setzen. Funktion und tatsächlichen CLI-Prozess prüfen. In jedem Fehlerfall sind eine feldbezogene Diagnose, ein Fehlercode und das Ausbleiben des Erfolgsbelegs erforderlich. Beim vollständigen Original bleiben Kandidat, Quellattestierung und Freigabe auf `false`. Für einen synthetischen Wiederholungsversuch unterschiedliche plausible Zeitstempel in beiden Laufansichten und ein älteres Artefakt desselben Laufs einbeziehen.

## Lokale Infrastrukturprüfung in Phase 09G Teil 3

Die Runnerprozesse und der getrennte lokale Referenzdienst prüfen Paketfolgen, Konkurrenz, Rücksetzungsversuch, Herkunft, gemischte Generationen und Wiederherstellung. Der Host-JVM-Pfad prüft das lokal bereitgestellte Angebot und den erneuten Offline-Start. Die tatsächlich verwendeten Testdaten und die Grenzen der GitHub-Simulation sind im Prüfbericht beschrieben. [Wiederherstellung und Pages-Vorbereitung](PHASE_09G_WIEDERHERSTELLUNG.md). Der Benutzerdatenablauf vor jeder späteren Installation, Paketübernahme und Geräteprüfung bleibt verbindlich.

## Abschlussprüfung und Betriebsbeobachtung am 14. Dezember 2026

Die Abschlusswiederholung unter Python 3.12.10 ergab 196 bestandene Tests in 121,216 s sowie 167 im frischen isolierten Baum in 109,079 s, jeweils ohne Fehler oder Überspringungen. Auf GitHub ergab der manuelle Funktionstest weitere 167 bestandene Tests in 31,316 s. Einzelzeiten der lokalen Methoden stehen in den JSON-Protokollen. [Manueller Funktionstest 49355191308](https://github.com/Schibby0815/RHZ2026-Band-Planer/actions/runs/49355191308).

Die unabhängige redaktionelle Abnahme umfasst 196 Python-Tests, 167 isolierte Tests, 166 Vergleichsszenarien, 27 zusätzliche Registerprüfungen und 96 geprüfte Inventardateien. Die V2-Fassungen der Artikel 81963, 84272 und 85016 sind freigegeben. Ihre 29, 10 und 11 Künstler decken alle 50 Zuordnungen ab. Inhaltlich geänderte Fassungen erhalten einen neuen Prüfauftrag.

Der erste automatische Monitorlauf auf `master` wurde am 14.12.2026 unabhängig abgenommen. Er lief von 05:25:30 bis 05:27:23 Uhr MEZ. 58 Tests bestanden, sechs Quellen antworteten, alle 50 Künstler wurden erkannt. Es gab keine Programmänderung, neue Beobachtung oder Paketerzeugung. Berichtsarchiv und Checkpoint in Issue #1 wurden unabhängig verifiziert. [Zeitplanlauf 49212196934](https://github.com/Schibby0815/RHZ2026-Band-Planer/actions/runs/49212196934).

Bei der unabhängigen Kontrolle um 17:04 Uhr MEZ war für 27 fällige Termine ein automatischer Lauf sichtbar. Auch die erneute Abfrage nach 18:51 Uhr MEZ ergab nur diesen Lauf. Ein Abstand zwischen automatischen Ausführungen lässt sich erst mit einem zweiten Start bestimmen. Weitere Startzeiten, neue Autogrammstunden und die tatsächlichen Spielzeiten nach Veröffentlichung der Running Order sind im Betrieb zu prüfen.

Für die unabhängige Nachprüfung beide Remote-Commits, alle 96 Git-Objekte und SHA-256-Werte, geschützte Bäume sowie das Archiv des manuellen Funktionslaufs mit den lokalen Abschlussbelegen vergleichen.

## Prüfanleitung der abgeschlossenen lokalen redaktionellen Übernahme vom 13. Dezember 2026

Die Überschriftenkorrektur ist unabhängig technisch abgenommen: 187 Tests, 158 isolierte Tests, 166 Szenarien und 453 zusätzliche Katalogprüfungen. Ihr Prüfabschnitt bleibt als historischer Nachweis erhalten. Aktuell maßgeblich: [lokale Freigabe und Messergebnisse](PHASE_09F_REDAKTION_FREIGABE.md).

1. Genau die drei ausdrücklich freigegebenen V2-IDs in scripts/rockharz_checker/editorial.json prüfen. SchemaVersion 1, Status APPROVED, keine V1-Schlüssel und keine weiteren Freigaben. Aktuelle Quellen gegen vorbereitete Titel, Inhalte, URLs, Artikelnummern und Zuordnungen abgleichen.
2. Kopie des bisherigen GitHub-Zustands wiederherstellen, lokal prüfen, ausschließlich simuliert speichern und in frischen Runner-Ordnern erneut wiederherstellen. Keine echten Issue-Schreibzugriffe. V1-Historie, firstSeen und Entscheidungen erhalten; drei neue V2-Nachfolger sind eine einmalige Migration und keine doppelten Prüfaufträge.
3. Neue Tests in test_rockharz_checker_approved_editorial.py prüfen: befülltes Register, geschlossene Hinweise, Wiederholung, identischer Save ohne Schreibzugriff, Artikeländerungen nach Freigabe, reine Formatierung, unvollständiges Register und beschädigter Zustand. Konkrete REJECTED-Änderung sperrt weiterhin den vollständigen Kandidaten.
4. Synthetische Altprüfungen über execute_fixture_check verwenden ihr eigenes leeres oder explizit übergebenes Register. Der Helfer ersetzt keine Ergebnisse und verändert keine Sollwerte. Ein neuer Test verhindert ausdrücklich einen Zugriff solcher Standardfixtures auf das produktive Register. Absichtlich ungültige Testregister bleiben ungültig.
5. Zwei echte CLI-Dry-Runs mit dem lokalen produktiven Register und gemeinsamem simuliertem persistentem Zustand: bei unveränderten Quellen 50/50 Künstler, null Programmänderungen, null offene Bandwellen, kein Kandidat; zweiter Lauf ohne neue IDs.
6. Vollständige Python-Regression und frische isolierte Regression mit vorhandener Python-3.12-Umgebung ausführen. Alle bisherigen 187/158 Methoden erhalten, neun neue ergänzen. Inventar 96 Dateien vollständig per SHA-256 abgleichen.
7. App, aktive Daten, signierte Pakete, Workflows und Keepalive bleiben ohne Diff. editorial.json ist jetzt die ausdrücklich autorisierte Ausnahme: exakt drei Freigaben. Kein Commit/Push und keine GitHub-Änderung.
8. Nach unabhängiger Kontrolle bleibt der echte schedule-Nachweis separat offen. Tatsächliche Spielzeiten nach Veröffentlichung prüfen. Abschluss und GitHub-Sicherung von 09F ausschließlich auf gesonderten Auftrag.

## Historische Prüfung der unabhängig abgenommenen Überschriftenerkennung

Maßgeblich ist der lokale Bericht [PHASE_09F_TITELKORREKTUR.md](PHASE_09F_TITELKORREKTUR.md). Die folgende frühere Prüfliste bleibt fachlich gültig; ihre alten Testzahlen sind historische Zwischenstände. Alle bisherigen 165 Python-/136 isolierten Tests bleiben erhalten, ergänzt um 22 Titeltestmethoden. Inventar jetzt 95 Dateien.

1. Alle anfänglichen 24 Projektdateien erhalten; Git-Status/HEAD und geschützte Pfade kontrollieren. Keine produktive Entscheidung, Workflow-, App-, Daten- oder Archivpaketänderung.
2. Unveränderte unabhängige titelpruefung.py gegen aktuellen Arbeitsstand: zehn Beispiele, null Abweichungen. Die Vorher-Reproduktion mit fünf Abweichungen ist separat im Build-Verzeichnis gesichert. Keine neue Identität aus der Überschrift.
3. Neue Regression test_rockharz_checker_headlines.py prüfen: Titel vor/nach dem Jahr, mit/für/beim, Bestätigungsformen, acht Listentrenner, sechs Strichformen, Sonderzeichen, Alias-Konflikte und vollständige zusammengesetzte Namen. Allgemeine und mit dem Text übereinstimmende Titel ohne Zusatzhinweis.
4. Vollständigen Ablauf nach APPROVED und REJECTED prüfen: geänderter Titel erhält neue ID/PENDING, alter Entscheidungsverlauf bleibt erhalten; Wiederholung ohne Duplikate. Rein formales HTML behält die Revision. Textänderungen bleiben ebenfalls prüfpflichtig.
5. Die bisherigen 122 Fälle unverändert wiederholen. Zusätzlich lokale Arbeitskopie der unabhängigen 166 Gegenfälle gegen aktuellen Code ausführen: genau fünf dokumentierte neue Titelprüfhinweise, sonst 161 unveränderte Ergebnisse. Synthetische Namen ausschließlich in lokalen Fixtures.
6. Alle 50 realen Künstler und IDs prüfen. Drei live unveränderte Bandwellen in temporären Kopien APPROVED setzen: null offene Hinweise, null Änderungen, kein Kandidat. Nach späterer Titel-/Textänderung genau ein neuer Prüfhinweis. Produktives editorial.json bytegleich.
7. Vollständige Suite unter vorhandenem Python 3.12 ausführen. Frischen Bestand mit prepare_monitor_distribution.py erzeugen, alle 95 Dateien SHA-256-abgleichen und isoliert mit -I -B testen. Keine bestehenden Tests abschwächen oder entfernen.
8. Erst nach unabhängiger Kontrolle gemeinsame Entscheidung über drei Freigaben; Übernahme nur ausdrücklich autorisiert. Schedule-Nachweis und Prüfung echter Spielzeiten nach Running-Order-Veröffentlichung bleiben eigenständig offen.

## Historische Prüfung des zweiten redaktionellen Korrekturlaufs

Der aktuelle Code wird gegen den zweiten Korrekturlauf geprüft, nicht gegen den alten master-Export. [Ergebnisse, Ursachen und Grenzen](PHASE_09F_KORREKTUR_ZWEI.md). Die bisherigen 23 Untersuchungsszenarien und 51 Codex-Unterfälle bleiben erhalten. Zusätzlich enthält die Suite die 122 benannten Gegenprüfungsfälle mit korrigierten Sollwerten und weitere Grenzfalltests. Unterfälle werden nicht zusätzlich zur Zahl der unittest-Methoden gezählt.

1. Git-Status einschließlich neuer Dateien kontrollieren. Ausgangspunkt `5c8286b`, Branch `feature/festival-years-dynamic-data`. App, Festivaldaten, `editorial.json`, signierte Testpakete und Workflows dürfen keinen Diff haben.
2. Unter vorhandenem Python 3.12 `python -B -m unittest discover -s scripts/tests -p "test_*.py" -v` ausführen. Neue Tests: `test_rockharz_checker_editorial_round2.py`, Helfer `editorial_round2_cases.py`, öffentliche Fixture `fixtures/editorial_round2_2027.json`. Bestehende 137 Tests müssen weiterhin enthalten sein; keine Installation erforderlich.
3. `python scripts/prepare_monitor_distribution.py --name unabh-redaktion-zwei` erzeugt einen frischen isolierten Baum. Alle 94 Inventardateien per SHA-256 vergleichen. Im Unterordner `automation/rockharz-09f` ausschließlich dessen Code und Tests `test_rockharz_checker*.py` ausführen, möglichst `-I -B`. Der direkte CLI-Unterprozess muss ebenfalls den isolierten Skriptpfad verwenden.
4. Die 51 Unterfälle anhand der Namen aus dem unabhängigen `pruefung.py` vergleichen. Insbesondere Accept/Jinjer dürfen nie eine gemeinsame neue Identität bilden; unklare neue Listen brauchen einen Hinweis. Titel-, Text- und Quellenänderungen nach APPROVED/REJECTED müssen neu geprüft werden. Rein formales HTML behält die Version.
5. Entscheidungsdateien mit `proposalOnly` (auch false), unbekannten Feldern, doppelten Schlüsseln, falscher Version oder ungültigen Werten müssen scheitern. Fehlende frühere Entscheidungen dürfen nicht aus dem gespeicherten Zustand verschwinden. V1-Historie, Verknüpfungen zu V2 und tatsächliche Ersterfassungszeiten prüfen.
6. Kurze Tippfehler, Ørn/Orn, exakte Alias-Kollisionen und Umbenennung auf einen schon vorhandenen Künstler prüfen. Bei abgelehnter konkreter Änderung bleibt das ganze Paket blockiert; unabhängige Änderungen und die zweite Recherche bleiben sichtbar. Kein Favoritentransfer auf Ersatzbands.
7. Gespeicherte offizielle Quellen vom 13.12.2026 nachspielen: 50 Band-IDs und Tageszuordnungen, genau drei weiterhin offene Bandwellen, keine neue Band oder Paketänderung. Die reale Amon-Meldung vom 07.10.2026 muss über ihren Text dem Jahr 2027 zugeordnet werden. Ein solcher Replay ist kein aktueller Live-Abruf.
8. Artikelrotation getrennt prüfen: REVIEW bis zu 20 pro Lauf; FACTS/PROGRAM sowie Alteinträge ohne usage vor jedem Kandidaten vollständig nachladen. Maximal 200 Artikel/zehn Include-Aufrufe, höchstens 20 IDs pro Aufruf. 21 offene Hinweise erhalten; mit 45 Hinweisen und zwei Fakten mindestens drei volle Rotationen durchführen. Neue Band/Kandidat und abgelehnte konkrete Änderung dürfen nicht flackern. Fehlende/doppelte Antworten erhalten den Checkpoint, tatsächliche Rücknahme wird neu bewertet. IDs, firstSeen und Entscheidungshistorie bleiben erhalten.
9. Nach unabhängiger Kontrolle separat die aktuellen drei Artikel erneut sichten und die gültigen V2-IDs freigeben. Das produktive Register bleibt bis dahin leer. Den echten schedule-Lauf in einem eigenen Auftrag nachweisen; keine GitHub-Änderung oder Zeitplanänderung durch diesen Testplan.
10. Nach Veröffentlichung der echten Running Order weiterhin HTML/JSON-Zeilen, Uhrzeiten, Bühnen, Mitternacht und die 06:00-Uhr-Grenze gegen reale Belege prüfen. PDF/Grafiken bei unsicherer Auswertung manuell bearbeiten. Danach Abschluss/Sicherung von 09F; 09G bleibt getrennt.

Zusätzliche Pflichtprüfung: `workflow_state.py` direkt als Hauptprogramm starten, nicht nur importieren. Lokal simuliertes gh: Restore des alten Zustands, Save mit newsArticles/Historie, erneuter Restore und identischer Save ohne neue Schreiboperation. Beschädigter Index, fehlende Datei, ungültige Entscheidung, verlorene ID/Historie und konkurrierender Zustand müssen ohne überschriebenen Remote-Inhalt scheitern. Keine echte GitHub-Schreiboperation.

Ersatzfälle: Amon Amarth, Igel vs. Shark, IGELS VS. SHARK, Håndgemeng, Accept/Jinjer mit Komma/und/Pipe sowie Satzreste und gleich lange Mehrfachlisten. Vollständige Künstler vor Zerlegung prüfen; mehrdeutige Paarung manuell, unabhängig belegte Absage separat. Titel ergänzt Künstler bei unverändertem Text: neuer vollständiger Prüfauftrag. Bekannte zusammengesetzte Namen schützen.

Lokale Messwerte und Maschinenberichte: `build/phase09f/korrektur-zwei-20261213/`. Frühere Prüfungen zu Datum, Anhängen, Identitäten, Rechteprüfung und Zustandssicherheit bleiben erhalten. Die unabhängigen Originalergebnisse liegen unverändert außerhalb des Repositorys.

## Ergebnis der unabhängigen Pixel-10-Abnahme vom 13. Dezember 2026

Beide vorhandenen Installationen wurden auf API 37 von Alpha 13 (27) auf Alpha 14 (28) aktualisiert. Die Archiv-Test-App übernahm #10 → #11 → #12 → #13 → #14. Bei #12 kamen 32 Fotos hinzu, bei #13 zwei weitere. Bei #14 änderten sich Bildangaben. Für alle 46 Bilddateien stimmten Prüfsummen, Dateinummern, Größen und Änderungszeiten vor und nach der Übernahme sowie nach dem Offline-Neustart überein. Das übertragene Datenvolumen wurde nicht gemessen.

Im Stichprobentest waren JPEGs, die PNGs von Drone und Mixed Up Everything sowie die zugehörigen Lizenzinformationen sichtbar. Vollbild, Zoom und Zurücksetzen funktionierten. Jayler, Biohazard und Rauhbein zeigten die erwarteten Platzhalter. Nach Beenden und Neustarten beider Apps ohne Netz waren Bilder und Nachweise weiterhin zugänglich.

Alle 17 ursprünglichen Favoriten einschließlich zweier historischer Autogrammstunden blieben erhalten. Sechs zusätzliche Testmarkierungen wurden gesetzt, kontrolliert und anschließend entfernt. Beide Apps behielten ihre Einstellungen, Designs, Jahresauswahl und Erinnerungsvorläufe. Der Prüfumfang für Erinnerungen umfasste Einstellungen und Berechtigungsstatus. Eine tatsächliche zeitgesteuerte Zustellung wurde in diesem Lauf nicht ausgelöst.

### Prüfablauf für die Wiederholung

1. **Vor jeder einzelnen Installation und jeder Paketübernahme** für normale App und Archiv-Test-App getrennt alle Favoriten mit Jahr, Tag, Band und Ereignistyp dokumentieren. Aktuelles Festivaljahr, Erinnerungszeit, Benachrichtigungseinstellungen, Design einschließlich eigener Farben und aktuellen Paketstand festhalten. Je betroffener Variante mindestens einen weiteren, bisher freien Konzert- oder Autogrammfavoriten setzen, eindeutig als eigenen Testfavoriten protokollieren und den Sollbestand erneut festhalten. Falls die App noch fehlt, den fehlenden Bestand ausdrücklich protokollieren.
2. Bestehende Installationen mit beibehaltener App-ID und passender Signatur aktualisieren. Bei Signaturkonflikt anhalten. Nach jeder Installation den gesamten Sollbestand, Design, Einstellungen und Erinnerungen vergleichen. Die vier Buildprodukte dienen unterschiedlichen Zwecken; für den Bedienvergleich sind Debug und ArchiveTest vorgesehen.
3. Normale App prüfen. Jahresliste 2026/27. Drone (2026) und Mixed Up Everything (2027) zeigen PNGs, Alestorm (2027) ein JPEG. Vollbild öffnen, zoomen, Nachweis, Fotograf und Lizenz prüfen. Biohazard und Jayler zeigen Platzhalter. Rauhbein bleibt ohne Foto. Jahr 2025 und Archiv-Testmenü dürfen in der normalen App nicht erscheinen.
4. Im Archiv zunächst den aktiven Paketstand ermitteln. Bei Stand bis #11 die Folge #11 → #12 → #13 → #14 prüfen. Jeden Schritt einzeln bestätigen, zuvor Schritt 1 wiederholen, nach jeder Übernahme sofort beide App-Varianten vergleichen. Kein Downgrade oder Löschen von App-Daten zum Erzwingen eines früheren Stands. Bei einem bereits höheren Paketstand den übersprungenen Schritt protokollieren. #11 enthält die zwölf Archiv-Pilotmedien. #12 ergänzt 32 Fotos, #13 ergänzt Necrotted und Annisokay. #14 korrigiert die Bildmetadaten bei gleichen Bildbytes, insbesondere Jinjer (700 × 467). Bildwechsel bei Accept im historischen Testfeed und Bildnachweis im Vollbild kontrollieren. Sabatons Archiv-Testprofil bleibt von der normalen App getrennt.
5. Netzwerk abschalten, beide Apps vollständig schließen und offline neu öffnen. Bilder, Bildnachweise, Jahr, vollständige Konzert- und Autogrammfavoriten, Design, Einstellungen und Erinnerungszeit mit den dokumentierten Sollwerten vergleichen. Netzwerk in den Ausgangszustand zurückversetzen. Ausschließlich selbst gesetzte Testfavoriten entfernen und den ursprünglichen Bestand bestätigen. Abweichungen mit Variante, Paketnummer und Schritt dokumentieren.

Dieses Dokument beschreibt die Teststrategie und Testfälle für die phasenweise Entwicklung des jahresübergreifenden Festivalplaners.

---

## 1. Testbereiche & Abdeckung

### A. Datenmodell, IDs & Persistenz (Phase 01 bis Phase 01b.5)
- [x] **Eindeutige Band- & Event-IDs:** `StableIdGenerator` erzeugt stabile Slugs und `AlarmIdRegistry` garantiert kollisionsfreie 31-Bit Notification-IDs.
- [x] **Fester Identitätsbestand:** `Legacy2026IdentitySeed` definiert unmodifiable Sammlungen für genau 58 Künstleridentitäten und 96 Event-Identitäten.
- [x] **Schema-Validierung & Strikter Parser-Integration (`JsonSchemaValidator` & `JsonDataParserValidator`):**
  - **Bibliothek:** `com.networknt:json-schema-validator:1.0.87` (Draft-07).
  - **Einzige Schema-Quelle:** `src/main/resources/schema/` (im Debug- & Release-APK nachgewiesen).
  - **Einheitlicher Strikter Importpfad:** `parseStrictManifest`, `parseStrictBands`, `parseStrictFestivalYearData`, `parseStrictThemes`, `parseStrictChangeLog`.
- [x] **Datenpaket-Validator & Restkorrekturen:** `FestivalDataPackageValidator` führt All-or-Nothing Paketvalidierungen mit verpflichtenden SHA-256-Prüfsummen durch.

### B. Theme-, Medien- & Importabsicherung (Phase 01b.6 / 01b.7 Teil C2)
- [x] **WCAG-Kontrastberechnung (`ThemeValidator.kt`):** Relative Luminanzberechnung, ungerundeter Vergleich, Fallback auf `DEFAULT_ROCKHARZ` (alle Farbpaare $\ge 4.5:1$).
- [x] **Theme-Auswahlmodell & Serialisierung:** `UserThemeSettingsSerializer` speichert und lädt Einstellungen, Farbschemata und Snapshots vollumfänglich und verlustfrei.
- [x] **Medien- & Quellenvalidierung (`MediaValidator.kt`):** Exakte URI-Prüfung (`isSecureUrl`) ohne vorzeitiges Trimming; Ausschluss eingebetteter Zugangsdaten; Differenzierung zwischen formal gültigen, ungeklärten, isolierten ungültigen und freigegebenen Medien (`MediaValidator.validateBandImagesDetailed`).
- [x] **Dateisicherheit & Verzeichnisschutz (`FestivalDataPackageValidator.kt`):** Symlink-Sperre ohne Verfolgung (`NOFOLLOW_LINKS`), Pfadgrenzen mit `Path.startsWith`, Sofortabbruch bei Limitüberschreitung.
- [x] **Offline-Cache-Schlüssel (`ImageCacheKeyGenerator`):** Kollisionsfreie 64-stellige SHA-256-Hashes mit NUL-Bytes und Längencodierung.
- [x] **451 Unit-Tests passed (100 % GREEN)**; 25 geschützte bisherige Testdateien aus Phase 01b.7 Teil B2 mit identischen SHA-256-Prüfsummen.

### C. Jahresdesigns, Theme-Editor & Produktions-Härtung (Phase 06 / 1.4.0-alpha.7)
- [x] **Automatische Jahresdesign-Auswahl & globale manuelle Überschreibung (`Phase06ThemeAndMigrationTest.kt`):** Automatisches Umschalten beim Jahreswechsel (2025/2026/2027) sowie unveränderter Erhalt globaler manueller Presets und eigener Farben über Jahreswechsel hinweg.
- [x] **Unterschiedliche Hell-/Dunkelpaletten & WCAG-Prüfung:** Nachweis distincter Hell- und Dunkelpaletten aller 7 Presets (einschließlich aller Jahres- und Alternativ-Presets) mit 0 WCAG-Fehlern und 0 Warnungen ($\ge 4{,}5:1$).
- [x] **Eigene Farben, übersteuerbare Kontrastwarnung, Speicherung, Neustart, Abbrechen & Rückkehr zur Automatik:** Gültige Farben mit ausreichendem Kontrast speichern direkt ohne Rückfrage; strikte Blockierung ungültiger `#RRGGBB`-HEX-Werte beim Speichern (auch bei Übersteuerung) und Laden (Fallback auf `DEFAULT_ROCKHARZ`); übersteuerbare Kontrastwarnung über separaten, kontrastisolierten Bestätigungsdialog (*„Geringer Farbkontrast“* mit *„Weiter bearbeiten“* und *„Trotzdem speichern“*); bestätigte Niedrigkontrast-Designs bleiben nach App-Neustart und Hell-/Dunkel-Umschaltung unverändert erhalten; Bedienoberfläche des Theme-Editors (sowie Info-Dialog bei kontrastarmen eigenen Farben) im sicheren Standarddesign bei individueller Live-Vorschau; verlustfreie Übernahme von `is_dark_mode`; unveränderter Zustand bei Abbrechen; jederzeitige Rückkehr zum Standard-/Jahresdesign; automatische Jahresdesigns und Presets erfüllen weiterhin strikt WCAG AA ohne Warnungen.
- [x] **Theme-Editor Ergonomie, produktive Zustandsverwaltung & Hochformat (`Phase06BThemeEditorControlsTest.kt` & `ThemeEditorAndOrientationAndroidTest.kt`):** Prüfung der Pfeil-Sichtbarkeit und Scroll-Offset-Begrenzung (`HorizontalScrollableStripWithArrows`), direkte Offset-zu-Farbton-Abbildung (Tippen & Ziehen auf dem Regenbogen inkl. Randbegrenzung), verlustfreie HSV/HEX-Synchronisation, produktive `CustomColorEditorState`-Regressionstests über **alle 7 Farbrollen getrennt im Hell- und Dunkelmodus** (inkl. Nachweis, dass Farbtonänderungen über einen persistenten Callback ausschließlich die gewählte Rolle der aktiven Palette ändern und niemals die Akzentfarbe oder Gegenpalette überschreiben), Speichern & erneutes Öffnen aller 14 Farben, beide Dialogentscheidungen (`ThemeSaveConfirmationState`) & Neustart-Persistenz bei geringem Kontrast sowie Manifest-Prüfung der Hochformat-Sperre (`ActivityInfo.SCREEN_ORIENTATION_PORTRAIT`).
- [x] **Favoritenmigration, serialisierte Speicherung, Lebenszyklus, Fehlerfälle & Alarm-Stabilität (`Phase06ThemeAndMigrationTest.kt` & `FavoriteSaveCoordinatorRegressionTest.kt`):** Abgesicherte Interim-ID-Migration für 2025/2026/2027 inkl. bereits migrierter 2026er Bestände; strikte FIFO-Persistierung schneller aufeinanderfolgender Favoritenänderungen; Überleben ausstehender Commits nach Trennen des UI-Listeners (Activity-Wechsel/Rotation); Pufferung und Nachlieferung von Speicher-/Alarmfehlern nach Activity-Neuerstellung; Verwerfung veralteter Fehlerergebnisse (`FavoriteSaveCoordinator.shouldApplyResult`), damit neuere erfolgreiche Änderungen nicht überschrieben werden; strikte Trennung von Speicher- und Alarmfehlern (`storageErrorMessage` vs. `alarmErrorMessage` ohne Rollback bei reinem Alarmfehler); Lesefehler-Schutz ohne Überschreiben oder `emptySet()`-Verlust bestehender/unbekannter Favoriten; sofortige Fehlermeldung bei abgelehnter Queue-Einreihung; Ausnahmefestigkeit des Workers ohne dauerhaftes Blockieren von `awaitIdle()`; Ablehnung veralteter Schreibvorgänge pro Jahr; korrekte Jahreszuordnung bei Jahreswechseln; dauerhafter Erhalt unbekannter/nicht mehr zuordenbarer Favoriten ohne Wiederherstellung bewusst entfernter bekannter Favoriten; Alarmabgleich erst nach erfolgreichem Commit; Speichersperre bei Commit-Fehler; strikte `bandId`-Bindung bei Spotify-Links; einheitliche 06:00-Uhr-Tagesgrenze und Nachweis unveränderter Alarme bei Theme-Wechseln.

### D. Automatischer ROCKHARZ-Datenchecker & GitHub Actions Vorbereitung (Phase 07 / 07A / 1.4.0-alpha.8)
- [x] **Automatisierte Python-Testsuite (`scripts/tests/test_rockharz_checker.py`, 26 Tests):** Deckt reproduzierbar ab: Keine Änderungen (inkl. explizit verifiziertem Alias `IGELS VS. SHARK` → `band_igel_vs_shark` sowie Normalisierungsvarianten), neue Band (ohne erfundene Zeiten/Bühnen), bestätigte Absage + Ersatzband (inkl. realer ROCKHARZ-Prosamuster), fehlender Eintrag ohne Absagenachweis (`MISSING_WITHOUT_CANCELLATION_PROOF`), Tages-/Zeit-/Bühnenänderungen, Auftritt über Mitternacht (`06:00`-Uhr-Festivaltagesgrenze), neue und geänderte Autogrammstunden, Netzwerkfehler & HTTPS-/Redirect-/robots.txt-/5-MB-Schutz, fehlerhafte/veränderte HTML-Struktur, unvollständige Daten, deterministische wiederholte Prüfungen, Schutz bestehender IDs & historischer Archivjahre (`festival_2026.json` byte-identisch, `Týr -> band_tyr`), Schutz manueller Korrekturen & kuratierter Bandprofile, Workflow-Sicherheitsprüfung (inkl. Commit-SHA-Pinning & `persist-credentials: false`), eingechecktes Beispiel-Änderungsszenario sowie sämtliche **Phase-07A-Regressionstests**: Fuzzy-Ähnlichkeit nur als `MANUAL_REVIEW`-Vorschlag (niemals automatische Änderung/Absage/Verschiebung), mehrdeutige Aliase ohne Raten, Blockierung historischer/mehrjähriger/undatierter/widersprüchlicher Absagemeldungen, `publishedAt == null` auf unveröffentlichten Kandidaten & Erhalt des ursprünglichen `detectedAt` bei wiederholter Erkennung, Erkennung isolierter Festivaldaten-/Programmstatus-Änderungen, Ablehnung korrupter Baselines & automatische Bereinigung alter Kandidaten bei Fehlerläufen, Pfadüberschneidungs-/Asset-/Symlink-Schutz sowie Python-3.12-AST-Kompatibilitätsprüfung.
- [x] **Kotlin-Kreuzvalidierung (`Phase07DataCheckerCompatibilityTest.kt`, 2 Tests):** Führt `scripts/check_rockharz_data.py` gegen das eingecheckte Beispielszenario aus und validiert den erzeugten `candidate_package/`-Ordner (inkl. `publishedAt == null`) direkt über den produktiven Android-`FestivalDataPackageValidator.validatePackageDirectory(...)` (NetworkNT Draft-07 + `FestivalDataValidator` + SHA-256 + Archivschutz) sowie die ID-Parität zu `StableIdGenerator`.
- [x] **Echter, schonender Live-Dry-Run:** Ausführung von `python scripts/check_rockharz_data.py --output-dir build/rockharz-checker-dryrun --dry-run` gegen `https://www.rockharz-festival.com/` (`NO_CHANGES`, Zieljahr `2027`, 50/50 Bands deckungsgleich, 3 transparente Prüfhinweise inkl. `VERIFIED_ALIAS_MATCHED`).

### E. Dynamische Online-Datenupdates, Ed25519-Signierung, Änderungshistorie & Phase-08A-Absicherung (Phase 08 / 08A / 1.4.0-alpha.9)
- [x] **Erweiterte Python-Testsuite (`scripts/tests/test_rockharz_checker.py`, 32 Tests):** Regressionstests (`test_28` bis `test_33`) für: keine ungeprüfte Slot-Vererbung bei Ersatzbands (`REPLACEMENT_SLOT_UNCONFIRMED`), kein Wiederanlegen bereits abgesagter Bands/Autogrammstunden (`CANCELLED_BAND_STILL_LISTED` / `CANCELLED_SIGNING_STILL_LISTED`), Schutz vor Positionsraten bei mehrfachen Bandauftritten (`AMBIGUOUS_MULTI_EVENT_IDENTITY`), Ed25519-Signierung & Verifikation inkl. Schlüsselrotation (`ACTIVE`/`VERIFY_ONLY`/`REVOKED`), Manipulations-, Downgrade- und doppelter-JSON-Schlüssel-Ablehnung sowie Vergleich gegen zuletzt veröffentlichte Baseline (`--published-baseline-dir`). *Hinweis:* Ausgeführt auf lokalem Python `3.15.2` + automatisiertem Python-3.12-AST-Audit (`test_27_python_312_compatibility_audit`); reale Ausführung unter Python `3.12` als offene Beta-Freigabeprüfung dokumentiert.
- [x] **Kotlin-Unit-Tests (`Phase08OnlineUpdateAndHistoryTest.kt`, inkl. Phase-08A-Regressionstests `test09`–`test12`):** Deckt sämtliche Online-Update-, Historien- und Abschluss-Szenarien ab: keine verfügbaren Updates, verfügbares Update mit allen Zählern & Favoritenwarnung, *Später*-Rückstellung ohne wiederholte Anzeige bei gleicher `packageSequence`, erfolgreiche atomare Übernahme, manipuliertes Paket, Netzwerkabbruch, ungültige/manipulierte Ed25519-Signatur, unbekannter/gesperrter Schlüssel, Versionsrückschritt, doppelte JSON-Schlüssel, ungültiges UTF-8, App-Neustart nach Update, Offline-Nutzung, Favoritenerhalt ohne Übertragung auf Ersatzbands, Änderungshistorie ohne Duplikate (neueste zuerst, filterbar, Metadatenänderungen), Schutz historischer Archivjahre, Abbruch während der Aktivierung mit Rückfall auf letztes gültiges Paket, Isolierung der produktiven Umgebung (`isOnlineActivationAllowed == false` in `debug`/`release`) sowie sämtliche **Phase-08A-Restkorrekturen**: `lastSuccessfulCheckAt` erst nach vollständig erfolgreicher Verifikation, dauerhafter `PackageSecurityFloor` über lokale Rückfälle hinweg (inkl. Ablehnung von Downgrades, Jahrgangsversions-Rückschritten und inhaltsabweichender Pakete bei identischer `packageSequence`), Verifikation des exakt bestätigten Pakets (`confirmedPackageIndexSha256`), Generationsschutz gegen parallele/verspätete Prüfergebnisse (`OnlineUpdateSessionTracker`) und exklusive Serialisierung von Aktivierung und Favoritenspeicherung (`FavoriteSaveCoordinator.runExclusiveWithFavorites`).
- [x] **Android-Instrumentierungstests (`Phase08OnlineUpdateAndroidTest.kt` auf `emulator-5554`, API 37):** Echte On-Device-Ed25519-Signaturprüfung (BouncyCastle), On-Device-Staging/Aktivierung/Abbruch-Rückfall, Compose-UI-Tests für `OnlineUpdateDialog` und `ChangeHistoryScreen` sowie `testPhase08ARegressionFixesOnAndroidRuntime` (manipuliertes Paket ohne Erfolgszeitstempel, Security-Floor über lokalen Rückfall, Equivocation-Ablehnung, Hash-Bindung). *Hinweis:* Dedizierter Lauf auf Android API 26 als offene Beta-Freigabeprüfung dokumentiert (lokal nur API-37-AVD installiert).
- [x] **Manuelle Abnahmetests (Phase 08, 10/10 bestanden durch Nutzer):** Alle 10 manuellen Abnahmetests in `RHZ Archiv-Test` erfolgreich abgenommen (Hintergrundprüfung beim Start, Dialog *„Festival-Update verfügbar“* inkl. Favoritenwarnung, *Änderungen ansehen* & Tab *„Änderungen“* mit 4 Zeit-/Versionsangaben und Kategorie-Filtern, *Später*-Rückstellung & manuelle Neuprüfung, kontrollierte Update-Übernahme mit Erhalt von Favoriten/Theme/Einstellungen, Anzeige abgesagter Bands als `ABGESAGT` ohne Favoritenübertragung, Öffnen des Bandprofils aus der Änderungshistorie, App-Neustart & Offline-Betrieb, Ablehnung manipulierter/ungültiger Testpakete sowie unveränderter produktiver Sperrmodus in der normalen App).
- [x] **Release- & Debug-APK-Isolations-Audit:** Automatisierte Prüfung von `app-release-unsigned.apk` und `app-debug.apk` bestätigt **0** Test-Feed-Dateien, **0** Testschlüssel und **0** Testendpunkte; `app-archiveTest.apk` enthält exklusiv die 50 Dateien des signierten Test-Feeds (`online_test_feed/`).

### F. Dynamische Alarmplanung, sichere Datenaktualisierung & Phase-09A-Abschluss (Phase 09 / 09A / 1.4.0-alpha.10)
- [x] **Kotlin-Unit-Tests (`Phase09DynamicAlarmPlanningTest.kt`, 19 Tests):** Deckt verbindlich ab: geänderte Auftrittszeit (alt storniert, neu geplant + Hinweis), geänderter Auftrittstag, geänderte Bühne (inkl. aktualisiertem Text), bestätigte Bandabsage (Alarm storniert, Favoritenmarkierung erhalten) + Ersatzband (ohne Favorit/Alarm), erstmals terminierter Favorit + neue/verschobene Autogrammstunden, entfernter Favorit, Vorlaufzeitänderung (5 → 30 Min), Wecker aus (`-1`), Idempotenz bei wiederholtem Abgleich (0 redundante AlarmManager-Aufrufe), `Europe/Berlin` & `06:00`-Uhr-Grenze / Nach-Mitternacht / Vergangenheit / verstrichene Vorlaufzeit / Archivjahre, fehlende Berechtigung, Teilfehler mit dauerhaftem `pendingSyncTargetKey` & sauberer Fortsetzung nach Neustart, `NotificationDeliveryValidator` (Live-Zustellung vs. Unterdrückung veralteter/abgesagter/entfavorisierter/beendeter Broadcasts), `BootReceiver.SUPPORTED_ACTIONS` (alle 5 Systemereignisse), `LocalPackageStore`-Konsistenz bei Schreibfehler in `security_floor.json` nach `active_state.json`-Commit inkl. Neustart-Rekonstruktion, Abbruch vor Pointer-Commit, deadlocksichere Serialisierung mit `FavoriteSaveCoordinator.runExclusiveWithFavorites`, `ChangeHistoryHelper`-Alarmhinweise, Schutz historischer Konflikt-IDs sowie **Phase-09A-Regressionstests (`test17`–`test19`)**: strikt monotone `alarmGeneration` inkl. JSON-Roundtrip, Unterdrückung verspäteter Broadcasts ohne Stornierung neuerer gültiger Alarme (`shouldCancelStaleIntent == false`), sowie gekoppeltes signiertes Update `v3_key_rotation → v4_alarm_update` inkl. Änderungshistorie, Downgrade- und Manipulationsschutz.
- [x] **Echte Android-Instrumentierungstests (`Phase09DynamicAlarmAndroidTest.kt`, 6 Tests auf `emulator-5554`, API 37):**
  1. Echte `AlarmManager`-Einplanung & Verifikation real registrierter `PendingIntent`s via `FLAG_NO_CREATE` für Band + Autogrammstunde, Zeitverschiebung + Bühnenwechsel, Bandabsage (PendingIntent entfernt) sowie Wecker aus (`-1`).
  2. Vollständige End-to-End-Kopplung von `OnlineUpdateManager.applyPendingUpdate` mit realem `reconcileAlarmsFromActivePackage` und simuliertem `security_floor.json`-Schreibfehler auf dem echten Android-Dateisystem inkl. Erhalt abgesagter Favoriten und Neustart-Rekonstruktion.
  3. Laden über das gemeinsame aktive lokale Online-Paket (`FestivalRepositoryManager.loadActiveAlarmPackageSync`) und Live-Validierung über `NotificationDeliveryValidator`.
  4. **Phase 09A (`test04`):** Verspäteter Generation-1-Broadcast wird vom echten `NotificationReceiver` unterdrückt, ohne den inzwischen geplanten Generation-2-`PendingIntent` im Android-`AlarmManager` zu stornieren; anschließende Generation-2-Zustellung gelingt.
  5. **Phase 09A (`test05`):** Gekoppeltes signiertes Online-Update `#3 → #4` (`v4_alarm_update`) mit realem Android-`AlarmManager` (Zeit-/Bühnenverschiebung & Signing-Absage), Änderungshistorie & Alarmhinweisen, Ablehnung eines manipulierten Folgepakets `#5` ohne Veränderung von Daten oder gültigen Alarmen sowie Prozessabbruch vor und nach Paketaktivierung inkl. `alarmSyncPending`-Wiederherstellung.
  6. **Phase 09A (`test06`):** Gleichzeitige Online-Paketaktivierung und veralteter Alarm-Broadcast laufen serialisiert über `FavoriteSaveRuntime.runExclusiveWithFavorites` ohne Deadlock oder Fehl-Stornierung.
- [x] **Tatsächlicher Emulator-Neustart (`emulator-5554`, API 37):**
  - Zukünftigen Testalarm im Alarm-Labor von `RHZ Archiv-Test` geplant und vor dem Neustart per `dumpsys alarm` nachgewiesen.
  - Vollständigen `adb -s emulator-5554 reboot` durchgeführt; `BOOT_COMPLETED` an `BootReceiver` und automatische Wiederherstellung im `AlarmManager` **ohne vorheriges Öffnen der App** (`NO_ACTIVITY_OPENED`) nachgewiesen.
  - Reale Benachrichtigungszustellung (`dumpsys notification`, `id=234783031`) mit genau 1 Auslösung (**0 doppelte Alarme**) sowie vollständigem Erhalt aller Favoriten, Einstellungen und übernommenen Pakete (`activeSequence = 3`, `highestAcceptedSequence = 3`) belegt; anschließend Labor-Events sauber entfernt.
- [x] **Manuelle Abnahmetests (Phase 09, 9/9 bestanden durch Nutzer):** Alle 9 manuellen Abnahmetests in `RHZ Archiv-Test` erfolgreich bestanden.
- [x] **Isoliertes Alarm-Testlabor & signiertes Testpaket `#4` (`RHZ Archiv-Test`):** 6 manuell prüfbare Szenarien (`ArchiveTestAlarmLab.kt`) und `v4_alarm_update` strikt isoliert in `app/src/archiveTest/`; Byte-Audit bestätigt **0 Leaks** (einschließlich `archivetest_alarm_`, `rhz_archivetest_alarm_lab`, `v4_alarm_update`, `rhz-archivetest-ed25519-v3`) in `app-debug.apk` und `app-release-unsigned.apk`.

### G. Vollständige Bandrecherche, Spotify-Verifizierung, Redaktioneller Korrekturlauf & signierte Testpakete `#5`–`#7` (Phase 09B / 1.4.0-alpha.11)
- [x] **Kotlin-Unit-Tests (`Phase09BBandResearchAndSpotifyTest.kt`, 7 Tests):** Prüft verbindlich:
  1. Vollständigkeit und Eindeutigkeit der kuratierten Kandidatenbestände (`docs/band_research/band_profiles_{2025,2026,2027}.json`: 59 + 58 + 50 = 167 eindeutige `bandId`s).
  2. Schema-, Prüfsummen- und Qualitätsprüfung von `app/src/main/assets` (108 Bands, 2026/2027, ohne 2025) und `app/src/archiveTest/assets` (167 Bands, 2025/2026/2027) inkl. 100 % Konsistenz aller 108 gemeinsamen Bands, unveränderter Event-Zahlen (2025: 99, 2026: 96, 2027: 50), 100 % HTTPS-Quellen mit `fetchedAt` sowie strikt `images.isEmpty()` & `logoUrl == null`.
  3. Vollständige Spotify-Verifizierung über `SpotifyHelper` (**164 verifizierte Artist-IDs**, **3 dokumentierte Suchlink-Fallbacks**, Mismatch-Schutz und Homonym-Disambiguierung).
  4. Streng monotone Ed25519-Verifikation des unveränderten Testpakets **`#5` (`v5_band_profiles`, `packageSequence = 5`, `rhz-2027 dataVersion = 5`, `rhz-archivetest-ed25519-v4`)** nach `#4` und direkt nach `#3` inkl. Downgrade- und Manipulationsschutz.
  5. Redaktioneller Korrekturlauf & Konfliktregister (`docs/band_research/source_conflict_resolutions.json`: 42 Prüffälle inkl. `band_rauhbein` `2021` bestätigt mit Projektideen-Hinweis 2019 & Primärquellen, alle 6 korrigierten Gründungsjahre `band_coppelius == 1997`, `band_nachtblut == 2007`, `band_sodom == 1982`, `band_saxon == 1977`, `band_solstafir == 1995`, `band_die_habenichtse == 2012`, `band_frog_leap == null`, sowie aktualisierte Besetzungstexte für `band_eisbrecher` und `band_all_for_metal`).
  6. Streng monotone Ed25519-Verifikation des unveränderten Testpakets **`#6` (`v6_band_profiles_editorial`, `packageSequence = 6`, `rhz-2027 dataVersion = 6`, `rhz-archivetest-ed25519-v5`)** nach `#3 → #4 → #5 → #6` und direkt `#3 → #6` ohne Reset des Sicherheitsbodens inkl. Downgrade- und Manipulationsablehnung.
  7. Streng monotone Ed25519-Verifikation des neuen Folgepakets **`#7` (`v7_band_profiles_rauhbein`, `packageSequence = 7`, `rhz-2027 dataVersion = 7`, `rhz-archivetest-ed25519-v6`)** nach `#3 → #4 → #5 → #6 → #7` und direkt `#3 → #7` ohne Reset des Sicherheitsbodens inkl. Prüfung von `band_rauhbein` (`2021`, Trivia 2019/Ende 2021, Primärquellen) sowie Downgrade- (`#7 → #6`) und Manipulationsablehnung.
- [x] **Python-Schema- & Domainvalidierung:** `validate_package_directory` bestätigt **0 Fehler / 0 Warnungen** für `app/src/main/assets` und `app/src/archiveTest/assets`; `publish_rockharz_package.py --verify-only` bestätigt Ed25519-Signatur und Indexbindung für `#7` (`v7_band_profiles_rauhbein`).

- [x] **Manuelle Abnahme (Phase 09B, erfolgreich abgeschlossen durch Nutzer):** Alle manuellen Abschlussprüfungen in `RHZ Planer 2026` und `RHZ Archiv-Test` bestanden: `Rauhbein` zeigt Gründungsjahr `2021` inkl. Erklärung zu Projektideen 2019, Bandstart Ende 2021 und Live-Start Frühjahr 2022 sowie verifiziertem Spotify-Profil; `Coppelius` zeigt Gründungsjahr `1997`; das Jahr `2025` bleibt in der normalen App ausgeblendet; `RHZ Archiv-Test` hat Paket `#7` (`v7_band_profiles_rauhbein`) erfolgreich ohne Reset übernommen; Favoriten und Einstellungen sind vollständig erhalten geblieben.

### H. Automatische Bandrecherche, inhaltsgebundene Freigabe & dynamische Spotify-Links (Phase 09C / 1.4.0-alpha.12)
- [x] **Python-Testsuite (`scripts/tests/test_band_research.py`, 12 neue Tests + 32 bestehende = 44 Tests gesamt):**
  1. Eindeutige neue Band (`Sabaton`) -> vollständiger Vorschlag, Freigabe, Anwendung inkl. `spotifyVerification` & `id_registry.json`-Sync + Paketvalidierung.
  2. Namensgleiche/mehrdeutige Band (`Eclipse`) -> `AMBIGUOUS` / `MANUAL_REVIEW_REQUIRED`, kein automatischer Spotify-Link.
  3. Fehlende Angaben (offen statt erfunden), Gründungsjahr-Konflikt (`YEAR_CONFLICT`) sowie Solokünstler-Geburtsjahrschutz (`SOLO_ARTIST_NO_BIRTH_YEAR`, Phase-09B-Regressionsregel).
  4. Netzwerkfehler & unsichere URLs (HTTP, localhost, private IP, Zugangsdaten) brechen den Datenchecker (`execute_check(..., research_new_bands=True)`) niemals ab und korrumpieren keine Bestandsdaten.
  5. Bestandsschutz für kuratierte Phase-09B-Profile (`band_coppelius`, `band_rauhbein`) & Konfliktentscheidungen.
  6. Idempotenz wiederholter Läufe & HTTP-Cache (`research_cache.json`, 0 redundante Abrufe).
  7. Freigabe, Ablehnung und automatische Entwertung (`APPROVAL_INVALIDATED`) nach `edit_proposal` sowie nach direkter Manipulation der Vorschlagsdatei.
  8. Python-Validator (`validator.py`) lehnt gefälschte/widersprüchliche `spotifyVerification` ab.
  9. Ed25519-Verifikation des signierten Testpakets **`#8` (`v8_new_band_spotify`, `packageSequence = 8`, `rhz-archivetest-ed25519-v7`)** monoton über `#7`, sowie Python-3.12-AST-Kompatibilitätsaudit über alle neuen Skripte.
  10. **Korrekturlauf – Idempotentes wiederholtes `apply`:** Zweimaliges Anwenden derselben Freigabe auf dieselbe Ausgabe erhält Bandprofil, `spotifyVerification` und `id_registry.json` byte-identisch.
  11. **Korrekturlauf – Zielband-Bindung (`IDENTITY_MISMATCH`):** Gemeinsames Umbiegen von Store-Schlüssel und äußerer `bandId` bei unverändertem `proposedProfile` und Freigabehash wird vor jeder Ausgabeänderung strikt abgelehnt.
  12. **Korrekturlauf – Ausgabepfad-Schutz & Rollback:** Identische/überlappende Pfade (inkl. Ausgabeordner enthält Eingabeordner), Verknüpfungen (NTFS-Junction/Symlink), Forschungsdaten, nicht-leere fremde Verzeichnisse und geschützte Projektbestände werden abgelehnt; ein simulierter Fehler beim Ersetzen stellt den bisherigen gültigen Stand wieder her (ausschließlich in isolierten Temp-Verzeichnissen getestet).
- [x] **Kotlin-Unit-Tests (`Phase09CAutoResearchAndDynamicSpotifyTest.kt`, 5 Tests):**
  1. Beweis, dass `band_sabaton` NICHT in `SpotifyHelper.VERIFIED_ARTIST_MAP` steht und dennoch über das signierte Paket `#8` den Direktlink `https://open.spotify.com/artist/3o2dn2O0FCVsWDFSh8qxgG` auflöst (während `band_blind_guardian` ohne `spotifyId` den mobilen Suchfallback `https://open.spotify.com/search/results/Blind%20Guardian` inkl. `spotify:search:Blind%20Guardian` nutzt).
  2. Unvertrauenswürdige Aufrufe, fehlende/gefälschte `spotifyVerification`, falsche `bandId`/`spotifyUrl`/`approvalSha256` und Kollisionen mit bekannten Bands fallen jederzeit sicher auf die Spotify-Suche zurück.
  3. `FestivalDataPackageValidator` lehnt manipulierte `spotifyVerification` oder fehlende `id_registry.json`-Synchronisierung ab.
  4. Streng monotone Ed25519-Verifikation `#7 → #8` und `#3 → #8`, Neustart-Persistenz im `LocalPackageStore`, Downgrade- (`#8 → #7`) und Manipulationsablehnung.
  5. Kein Leak von `band_sabaton` in `main/assets` oder `archiveTest/assets`; alle historischen Pakete `#1`–`#7` bleiben unverändert valide.
- [x] **Android-Instrumentierungstests (`Phase09CDynamicSpotifyAndroidTest.kt` auf `emulator-5554`, API 37):** End-to-End On-Device-Aktivierung eines Ed25519-signierten Updates mit neuer Band (`band_sabaton`, nicht fest verdrahtet), Neustart-Persistenz, dynamisch verifizierter Spotify-Direktlink sowie Downgrade- und Manipulationsablehnung.
- [x] **Manuelle Abnahme (Phase 09C, erfolgreich abgeschlossen auf Pixel 10 / Android API 37):**
  - Übernahme des signierten Datenpakets `#7` auf `#8` in `RHZ Archiv-Test`.
  - Automatisch recherchiertes und freigegebenes `Sabaton`-Bandprofil vollständig sichtbar.
  - Dynamisch ergänzter und verifizierter Spotify-Direktlink für `Sabaton` öffnet die richtige Spotify-Künstlerseite über **Running Order**, **Bandprofil** und **Favoriten**.
  - Bestehender Spotify-Direktlink für `Rauhbein` funktioniert weiterhin.
  - Korrigierter Spotify-Such-Fallback für `Blind Guardian` funktioniert über alle drei Einstiegspunkte (Running Order, Bandprofil, Favoriten).
  - Spotify-Such-Fallback für `Third Class Party` funktioniert auch in der normalen App mit korrekt vorbelegtem Suchfeld; kein ungewollter Redirect auf eine leere Spotify-Suchseite (`/search/recent`).
  - Paket `#8` bleibt nach App- und Emulator-Neustart erhalten; ältere Datenpakete werden weiterhin abgelehnt.
  - Archiv-Favoriten, Jahresdesign und 15-Minuten-Erinnerung bleiben vollständig erhalten.
  - Die normale App enthält ausschließlich `2026` und `2027` sowie keinen `Sabaton`-Testauftritt.
  - Alle **12 Python-Tests** der automatischen Bandrecherche wurden zusätzlich unabhängig erfolgreich ausgeführt.
  - **Dokumentierte Einschränkung:** Sämtliche Spotify-Prüfungen der Phase-09C-Abnahme erfolgten über **Chrome ohne installierte native Spotify-App**. Der native App-Deep-Link (`spotify:search:<query>`) bzw. das Verhalten mit installierter Spotify-App bleibt als ergänzende Geräteprüfung auf einem Gerät mit Spotify-App vorgemerkt.
- [x] **Manuelle Abnahme des historischen 09D-Pilotstands** (Checkliste in `docs/BILDINTEGRATION_ARCHITEKTUR.md` §8)
  - Normale App (`app-debug.apk`): 8 gebündelte Pilotfotos (Quer- & Hochformat), `BandImageLicenseDialog`, Vollbild-Zoom, Flugmodus-Offline-Anzeige, `Rauhbein` bildfrei, 2025/Sabaton/`v9_band_images` nicht enthalten.
  - Archiv-Test-App (`app-archiveTest.apk`): 11 gebündelte Pilotfotos (inkl. 2025), signiertes Update `#8 → #9` (`v9_band_images`), `Sabaton` neu mit Foto & Spotify-Direktlink, `Accept` auf Foto v2 aktualisiert, `Dust Bolt` unfreigegeben isoliert, Offline-/Neustart-Persistenz, Downgrade-Ablehnung `#9 → #8`, Erhalt aller Favoriten, Einstellungen & Designs gemäß §4.

---

## 2. Test-Durchführung & Test-Suites
- **Automatisierte Python-Script-Tests:** `python -m unittest discover -s scripts/tests -p "test_*.py" -v`
- **Automatisierte Kotlin-Unit-Tests:** `./gradlew :app:testDebugUnitTest --rerun-tasks` (mit vollständiger JUnit-XML-Auswertung und SHA-256-Asset-Prüfsummenvergleich).
- **Historischer technischer Zwischenstand (Phase 09D / `1.4.0-alpha.13` / `versionCode = 27` – Vor manueller Abnahme):**
  - **Python-Script-Tests (`scripts/tests/`):** **51 passed, 0 failed** (inkl. 7 neuer Phase-09D-Tests in `scripts/tests/test_band_media.py`, 12 Phase-09C-Tests in `test_band_research.py`, 32 Datenchecker-Tests in `test_rockharz_checker.py`, Python-3.12-AST-Audit & Ed25519-Verifikation von `#1`–`#9` inkl. `v9_band_images`).
  - **Kotlin-Unit-Tests (`:app:testDebugUnitTest --rerun-tasks`):** **593 passed, 2 skipped, 0 failed** (595 gesamt; inkl. 8 neuer Phase-09D-Tests in `Phase09DBandImagesAndOfflineTest.kt`).
  - **Gründe für die 2 übersprungenen Tests:**
    1. `FestivalDataPackageValidatorTest#testDirectoryValidation_rejectsSymbolicDirectoryLinks` — `AssumptionViolatedException` (*OS verweigert die Erstellung symbolischer Links* unter Windows ohne Entwicklermodus/Admin-Recht).
    2. `FinalReleaseGateTest#testReleaseGate_symbolicLinksRejection` — `AssumptionViolatedException` (*OS verweigert symbolische Links* unter Windows ohne entsprechende Berechtigung).
  - **Android-Instrumentierungstests (`connectedDebugAndroidTest`):** **Noch offen / bewusst nicht ausgeführt** (einziges verbundenes Gerät ist das geschützte manuelle Abnahmegerät `emulator-5554`; Ausführung erst auf separatem, isoliertem Testemulator gemäß §4).
  - **Build-Varianten-Tests & APK-Audit:** `./gradlew :app:assembleDebug :app:assembleRelease :app:assembleArchiveTest :app:assembleDebugAndroidTest` — alle 4 Builds erfolgreich (`app-debug.apk` `21,64 MB`, `app-release-unsigned.apk` `3,44 MB`, `app-archiveTest.apk` `24,18 MB`, `app-debug-androidTest.apk` `1,06 MB`); Byte-Audit bestätigt **0 Test-Leaks** (`v9_band_images`, `v8_new_band_spotify`, `band_sabaton`, `online_test_feed`, `festival_2025`, `archiveTest`-exklusive Bilder, `rhz-archivetest-ed25519`-Schlüssel) in `app-debug.apk` (225 ZIP-Einträge) und `app-release-unsigned.apk` (174 ZIP-Einträge).
  - **Historische Pakete `#1`–`#8`:** Alle 8 bestehenden signierten Pakete blieben zu **100 % unverändert** und verifizieren weiterhin fehlerfrei.
- **Vorheriger Abnahmestand (Phase 09C / `1.4.0-alpha.12`):** 44 Python-Tests, 585 Unit-Tests passed (2 skipped), 25/25 Android-Tests (API 37), manuelle Abnahme auf Pixel 10 bestanden (Chrome ohne native Spotify-App), alle 4 Builds mit 0 Leaks bestanden.
- **Vorheriger Abnahmestand (Phase 09B / `1.4.0-alpha.11`):** 32 Python-Tests, 580 Unit-Tests passed (2 skipped), 24/24 Android-Tests, manuelle Abnahme bestanden, alle 4 Builds bestanden.
- **Vorheriger Abnahmestand (Phase 09 / 09A / `1.4.0-alpha.10`):** 32 Python-Tests, 573 Unit-Tests passed (2 skipped), 24/24 Android-Tests, 9/9 manuelle Abnahmetests + realer Emulator-Neustarttest, alle 4 Builds bestanden.
- **Vorheriger Abnahmestand (Phase 08 / 08A / `1.4.0-alpha.9`):** 32 Python-Tests, 554 Unit-Tests passed (2 skipped), 18/18 Android-Tests, 10/10 manuelle Abnahmetests, alle 4 Builds bestanden.
- **Vorheriger Abnahmestand (Phase 07 / 07A / `1.4.0-alpha.8`):** 26 Python-Tests, 542 Unit-Tests passed (2 skipped), 16/16 Android-Tests, alle 4 Builds bestanden.
- **Vorheriger Abnahmestand (Phase 06 / `1.4.0-alpha.7`):** 540 Unit-Tests passed (2 skipped), 16/16 Android-Tests, 29/29 manuelle Abnahmetests bestanden.
- **Historischer Zwischenstand (Phase 01b.7 Teil C2):** 451 Unit-Tests passed, 0 failed (inkl. 25 geschützter Kerntestdateien).
- **Gerätetests:** Manuelle und skriptgestützte Prüfungen auf echten physischen Testgeräten (sowie API-26-, Python-3.12- und Native-Spotify-App-Freigabeprüfungen) bis zur Beta-Freigabe (Phase 10).

---

## 3. Befund zum Erhalt der Favoriten (Phase 09C – Technische Ursachenanalyse)

Bei der Nachprüfung von Phase 09C wurde festgestellt, dass die normale App (`com.rhz2026bandplaner`) nach dem vorherigen automatisierten Instrumentierungstestlauf keine Favoriten mehr enthielt, den Willkommensdialog erneut anzeigte und die Benachrichtigungsberechtigung zurückgesetzt war, während `RHZ Archiv-Test` (`com.rhz2026bandplaner.archiveTest`) vollständig unberührt blieb.

### Verifizierte Projektkonfiguration & Ursache
- **Paket-IDs (`app/build.gradle.kts`):** `defaultConfig.applicationId` ist `"com.rhz2026bandplaner"` (direkt genutzt von `debug` und `release`), während der Build-Typ `archiveTest` `applicationIdSuffix = ".archiveTest"` setzt (`com.rhz2026bandplaner.archiveTest`).
- **Gradle / AGP-Verhalten (`gradle/libs.versions.toml`, `app/build.gradle.kts`, `gradle.properties`):** Das Projekt verwendet AGP `9.5.3` mit der Android Test Engine `1.0.8` / Unified Test Platform (UTP) ohne Überschreibung der Test-Deinstallation. Der Task `:app:connectedDebugAndroidTest` führt Instrumentierungstests standardmäßig gegen **alle** verbundenen Geräte aus (`emulator-5554`), zielt auf `com.rhz2026bandplaner` (plus `com.rhz2026bandplaner.test`) und **deinstalliert die getestete App nach Testabschluss standardmäßig**, wodurch sämtliche App-Daten (`SharedPreferences`, Favoriten, Willkommens-Status und Laufzeitberechtigungen) entfernt werden. `com.rhz2026bandplaner.archiveTest` ist wegen der separaten `applicationId` davon nicht betroffen.
- **Zeitlicher Nachweis (`app/build/outputs/androidTest-results/connected/debug/TEST-Pixel_10(AVD) - 17.xml`):**
  - `:app:connectedDebugAndroidTest` endete am `11.12.2026` um `16:14:57` UTC → Deinstallation von `com.rhz2026bandplaner` durch die Android Test Engine `1.0.8`.
  - Das anschließende `adb install -r` der Debug-APK um `16:15:06` UTC erfolgte dadurch auf eine nicht mehr vorhandene Installation und wurde von Android als neue Erstinstallation gewertet.

### Gegenprüfung & Wiederhergestellter Zustand
- Die sieben ursprünglichen Favoriten der normalen App wurden manuell wiederhergestellt (**2026:** *Heavysaurus*, *Soulbound*, *Harakiri For The Sky*; **2027:** *Angelus Apatrida*, *Arch Enemy*, *Gutalax*, *Motörizer*).
- Gegenprobe mit zusätzlich markiertem Testfavoriten (*Third Class Party*): Das Einspielen der prüfsummengleichen Debug-APK mittels `adb install -r` **ohne** vorherigen Instrumentierungstest erhielt sämtliche **8 Favoriten** vollständig. Nach Entfernen des Testfavoriten (*Third Class Party*) und App-Neustart blieben alle **7 ursprünglichen Favoriten** unverändert erhalten.
- Die Benachrichtigungsberechtigung der normalen App bleibt im aktuellen Zustand (momentan gesperrt) unverändert.

---

## 4. Verbindlicher Testablauf zum Schutz der Benutzerdaten & Trennung der Testumgebungen

Dieser Ablauf gilt dauerhaft und verbindlich für alle zukünftigen Entwicklungsphasen.

### A. Vor jeder Installation, jedem Datenupdate und jedem Gerätetest

Die technische Sichtprüfung auf dem Pixel 10 vom 14.12.2026 ist dokumentiert. Ein neuer Paketwechsel ab Archiv #14 und die Übernahme der normalen App über HTTPS bleiben offen. Die lokale Veröffentlichung wird auf dem Host mit temporären, getrennten Freigabe- und Paketschlüsseln geprüft. Einzelne Veröffentlichungsfehler, Konkurrenz und Wiederherstellung sowie den Ablauf Python → HTTP → Kotlin → Bestätigung → Offline-Neustart wiederholen. [Prüfbericht und Reproduktion](PHASE_09G_LOKALE_UPDATEKETTE.md). Für jeden Geräte- und Paketwechsel gelten die folgenden Schutzschritte.
- [ ] Vorhandene Favoriten getrennt nach App-Variante (`RHZ Planer 2026` vs. `RHZ Archiv-Test`) und Festivaljahr (`2025`, `2026`, `2027`, …) erfassen.
- [ ] Aktuelle Einstellungen vollständig dokumentieren.
- [ ] Aktives Jahresdesign bzw. Theme-Einstellung erfassen.
- [ ] Erinnerungszeiten (Vorlaufzeit) und Benachrichtigungsstatus erfassen.
- [ ] Einstellung der Autogrammstunden erfassen.
- [ ] Aktiven Datenpaketstand (`packageSequence` / Datenversion) dokumentieren.
- [ ] Gezielt zusätzliche, zuvor unmarkierte Testfavoriten setzen.
- [ ] Namen sowie App-/Jahreszuordnung der gesetzten Testfavoriten dokumentieren.

### B. Nach jeder Installation und jedem Datenupdate
- [ ] Vorhandene und zusätzlich gesetzte Favoriten vollständig mit dem Ausgangsstand vergleichen.
- [ ] Einstellungen und Design mit dem Ausgangsstand vergleichen.
- [ ] Datenpaketstand kontrollieren.
- [ ] App vollständig schließen und erneut starten.
- [ ] Datenerhalt nach Neustart erneut überprüfen.
- [ ] Ausschließlich die selbst hinzugefügten Testfavoriten wieder entfernen.
- [ ] Abschließenden Zustand dokumentieren.

### C. Verbindliche Trennung der Testumgebungen
- **Dauerhaftes manuelles Abnahmegerät:** Der Pixel-10-Emulator `emulator-5554` ist ausschließlich das dauerhafte manuelle Abnahmegerät.
- **Keine destruktiven Instrumentierungstests auf `emulator-5554`:** Automatisierte Instrumentierungstests (`connectedDebugAndroidTest` o. Ä.), die Apps deinstallieren oder deren Daten zurücksetzen können, dürfen auf `emulator-5554` künftig **nicht** mehr ausgeführt werden.
- **Separater, isolierter Testemulator:** Für automatisierte Android-Instrumentierungstests ist künftig ein eigener, isolierter Testemulator zu verwenden.
- **Schutz gegen versehentliche Mehrfach-Ausführung in Gradle:** Vor jedem Gradle-Gerätetest ist verbindlich sicherzustellen, dass Gradle nicht alle verbundenen Geräte anspricht (z. B. durch explizites Setzen von `ANDROID_SERIAL=<serial-des-testemulators>` und/oder Trennen bzw. Nicht-Verbinden des Abnahmegeräts `emulator-5554`).
- **Eingriffsverbot auf dem Abnahmegerät:** Keine Deinstallation (`adb uninstall`), kein `pm clear`, kein Zurücksetzen des Emulators und keine eigenmächtigen Änderungen an Android-Berechtigungen auf dem Abnahmegerät.

---

## 5. Automatisierte Regressionstests & unabhängige Abnahme Phase 09D (abgeschlossen)

### A. Eigene Prüfungen (Entwicklungs- & Abschlusslauf)
- **Kotlin-JVM-Suite (`Phase09DBandImagesAndOfflineTest.kt` – 14 Tests; gesamt 46 Suites, 601 gesamt, 599 passed, 2 bekannte Windows-Symlink-Skips, 0 failed):**
  - Schema-Ablehnung von rohem `isApproved=true` & Laufzeit-Promotion ausschließlich nach `RHZ-MEDIA-APPROVAL-V1`- und Lizenzprüfung.
  - Isolierung unfreigegebener, manipulierter und generischer (`Attribution`) Bilder sowie sofortige Bereinigung widerrufener Bilder (`REVOKED`).
  - Persistenter Offline-Speicher (`BandImageOfflineStore`): atomares Schreiben, SHA-256-/Magic-Byte-Verifikation, Selbstlöschung beschädigter Dateien, LRU-Speicherlimit.
  - Abgesicherter Downloader (`SafeImageDownloader`): HTTPS-/Host-Allowlist, SSRF- & DNS-Rebinding-Schutz, sicheres Downsampling (`<= 2048 px`).
  - **Vollbild-Zoom, begrenztes Verschieben & Attributionszeile (`FullscreenZoomMath`):** Pan-Grenzen exakt `0f` bei `1x` (inkl. zweifachem Hochwischen auf Sabaton-4:3-Foto), unabhängige X/Y-Grenzen im Hoch- und Querformat, Nachklemmen beim Herauszoomen (`-`/Pinch-out) und Orientierungswechsel, `Reset`, konfliktfreier Doppeltipp (`1x ↔ 2.5x`) sowie lizenzäquivalente Urheber-/Lizenz-Formatierung (`formatAttributionLine`): Regressionstests über **alle 13 realen Pilotfotos** aus `pilot_band_images.json` sowie `main/assets`, `archiveTest/assets` und Paket `#10` (keine Lizenzdopplung wie `Sven Mandel / CC-BY-SA-4.0, via Wikimedia Commons · CC BY-SA 4.0`), strikte Unterscheidung verschiedener Versionen (`3.0` vs. `4.0`), Lizenzbedingungen (`CC BY 4.0` vs. `CC BY-SA 4.0` / `CC BY-NC 4.0`) und Portierungen (`3.0 DE` vs. `3.0`).
  - **Gecachter Bildaustausch (`v1 → v2`):** Nachweis, dass ein zuvor im `BandImageOfflineStore` gecachtes Bild (`Accept v1`) nach Update auf `Accept v2` (sowohl bei neuer `imageId` + neuer Prüfsumme als auch bei gleicher `imageId` + neuer Prüfsumme) zuverlässig durch `v2` ersetzt wird, niemals auf `v1` zurückfällt und einen Kaltstart ohne Internet überlebt.
  - **Signierte Pakete `#1`–`#10` & UTC-Zeitstempel-Plausibilität:** Monotone Verifikation `#9 → #10` (`v10_band_images_verified_timestamps`, Key `rhz-archivetest-ed25519-v9`), Downgrade-Ablehnung `#10 → #9`, vollständige Unverändertheit von `#1`–`#10` sowie Plausibilitätsprüfung aller `verifiedAt`-Zeitstempel (striktes UTC `Z`, **5-Minuten-Clock-Skew-Toleranz / `300 s`** in die Zukunft in `validator.py` und `Phase09DBandImagesAndOfflineTest.kt`).
- **Automatisierter Compose-UI-Sichtbarkeits-, Semantik- & Bounds-Test (`app/src/androidTest/.../Phase09DFullscreenImageUiAndroidTest.kt` – 7 UI-Tests, in `app-debug-androidTest.apk` kompiliert, AndroidX Test API-37-kompatibel über `espresso-core:3.7.0`, `ext:junit:1.3.0`, `test:core:1.7.0`, `test:runner:1.7.0`):**
  - Verwendet konsequent `useUnmergedTree = true` für `CAPTION_TEXT`, `ATTRIBUTION_TEXT` und `IMAGE_CONTENT`, misst reale Fenster-/Safe-Area-Grenzen dynamisch gegen `ROOT` (`getBoundsInRoot()` / `getUnclippedBoundsInRoot()`) inkl. wiederhergestellter Mindesthöhe `viewport.height >= 100.dp` und übernimmt bei `fontScale = 1.8f` die echte Host-Displaydichte:
    - 1-zeilige Bildunterschrift (`Sabaton`, `Dark Apostrophe, CC BY 3.0, via Wikimedia Commons`), Pixel-10-Insets (`52 dp` / `24 dp`).
    - 2-zeilige Bildunterschrift (`Accept v2`, Hochformat `960×1440`, `Sven Mandel / CC-BY-SA-4.0, via Wikimedia Commons`), 3-Button-Navigationsleiste (`48 dp`).
    - Zoom (`+`, `-`, Doppeltipp, `Reset`) und Pan nach unten (`Feuerschwanz`, `Sven Mandel / CC-BY-SA-4.0, via Wikimedia Commons`).
    - Zweifinger-Pinch-Zoom & Pan (`twoFingerPinchZoomAndPan_keepsImageClippedAndAttributionBarUnmoved`): echte `pinch(...)`-Gesten (Pinch-Out & Pinch-In) + Verschieben + `Reset` mit Verifikation der realen Zoom-Skala über `StateDescription`, geklipptem `IMAGE_CONTENT` innerhalb von `VIEWPORT` und unveränderter `ATTRIBUTION_BAR`.
    - Große Systemschrift (`fontScale = 1.8f`), kleines Display (`<= 360×640 dp`) & extrem lange Bildunterschrift.
    - Kompaktes Querformat-Fenster (`<= 800×360 dp`) inkl. horizontaler Cutouts (`48 dp` links/rechts) bei unveränderter Portrait-Sperre der `MainActivity`.
    - Tipp auf `ⓘ Lizenz`, untere Attributionsleiste und Schließen-Button.
- **Lokale Compose-Preview-Sicht- & Semantik-Prüfung (Android Studio):** `@Preview`-Varianten mit den korrigierten `#10`-Metadaten lokal gerendert und verifiziert.
- **Python-Suite (`scripts/tests/test_band_media.py` – 8 Tests; gesamt 52/52 unter Python 3.15.2 bestanden):** Konsistenz-, UTC-Plausibilitäts- (`max_future_skew_seconds = 300`) und End-to-End-Signaturprüfung der Pakete `#1`–`#10`.
- **Builds, Trennungs-Audit & Git-Prüfung:** Alle 4 APK-Builds (`debug`, `release`, `archiveTest`, `debugAndroidTest`) erfolgreich, **0 Release-Leaks** / **0 Archiv-Testdaten in normalen APKs**, `#1`–`#10` unverändert, `git diff --check` sauber.

### B. Unabhängige Prüfung & Abnahme durch Codex (12.12.2026)
- **Manuelle Abnahme auf Pixel 10 (`emulator-5554`, API 37):**
  - Update beider App-Varianten (`app-debug.apk` & `app-archiveTest.apk`) ohne Datenverlust; Erhalt aller **17 ursprünglichen Favoriten** (7 Normal + 10 Archiv) sowie der **2 vorab gesetzten Testfavoriten** (*Dust Bolt 2027* Normal, *Dropkick Murphys 2027* Archiv) nach Update und Offline-Neustart sowie anschließendes gezieltes Entfernen ausschließlich der Testfavoriten (wieder 7/7 und 10/10).
  - Erhalt sämtlicher Einstellungen, Jahresdesigns, Dunkelmodus, Jahresauswahl (2027), eingeklappter Tage, Autogrammstunden- & Erinnerungsoptionen (15 Min., Systemalarm eingetragen).
  - Vollbildprüfung von **Accept v1**, **Accept v2**, **Sabaton**, **Heavysaurus** und **Feuerschwanz**: vollständige, einmalige Urheber- und Lizenzangaben (ohne doppeltes `· CC BY-SA 4.0`) sauber oberhalb der Gestenleiste; Zoom, Verschieben, Doppeltipp, Zurücksetzen, Lizenzdialog und Rückkehr zur Liste bestanden.
  - Offline-Neustart beider App-Varianten im Flugmodus sowie SHA-256-Integritätsprüfung aller **12 Bilder** des aktiven Pakets `#10` erfolgreich.
  - *Dokumentierte Beobachtung:* Beim ersten Öffnen des Dialogs für *Accept v1* fror einmal die gesamte Emulatoranzeige ein (Android blieb per ADB erreichbar, kein App-Absturz und keine ANR-Meldung). Nach einem vollständigen Neustart desselben Emulators mit erhaltenen Daten ließ sich der Ablauf nicht reproduzieren; Ursache offen.
- **Automatisierte Android-Instrumentierungstests auf separatem API-37-Testemulator (`x86_64`, `840×1024 px`, `160 dpi`):**
  - Alle **7/7 Tests** der Klasse `Phase09DFullscreenImageUiAndroidTest` inkl. Zweifingerzoom in `19,402 s` bestanden (früherer Espresso-API-37-Fehler vollständig behoben).
  - Gegenprobe mit wiederhergestellter Mindesthöhe `viewport.height >= 100.dp` ebenfalls **7/7 Tests** in `19,962 s` bestanden (kleinste gemessene sichtbare Bildhöhe `187 dp` im kompakten Querformat-Testfenster `800×360 dp`; SHA-256 der geprüften Testdatei identisch zur im Repository wiederhergestellten Fassung).
- **Unabhängige Bestätigung von Python- (52/52) & JVM-Tests (599 passed / 2 skipped / 0 failed) sowie APK-Trennung.**

### C. Verbleibende offene Prüfpunkte (für Phase 10 vorgemerkt)
- Reale Ausführung der Python-Testsuite unter **Python 3.12** (lokal `3.15.2` + AST-Audit).
- Geräte-/Emulatorprüfung unter **Android API 26** (Ed25519 über BouncyCastle, lokale Paketaktivierung, Alarmplanung, Offline-Bildspeicher) sowie physische Gerätetests inkl. nativer Spotify-App.
