# ROCKHARZ mobil betreiben · Phase 09G Teil 5B

> **Stand 30.12.2026** · Für den Betreiberzugang gilt [Tailscale Personal](#privater-abruf). Die technische Grundkonfiguration ist abgenommen. Phase 09G bleibt offen.

> **Historischer Stand vom 17.12.2026** · Der folgende Vergleich dokumentiert den bisherigen Windows-Entwurf. Für einen Raspberry Pi 4 als Referenzplattform sind rund 1–2 € zusätzliche Stromkosten pro Monat vorgesehen. Alle anderen Zusatzkosten bleiben bei 0 €. Die Pi-Alternative, die getrennten Ausfälle von Smartphone und Hintergrundprüfung und die aktuelle Messplanung stehen im [Raspberry-Pi-Konzept](PHASE_09G_RASPBERRY_PI.md). [Gemeinsame Prüfliste](PHASE_09G_PI_PRUEFLISTE.html). Die Gestaltungsvorlage ist bestätigt. Die Umsetzung und die Plattform sind noch nicht abgenommen.

<a id="festivalzentrale"></a>
## Festivalzentrale

**Stand 17.12.2026.** Die Gestaltungsvorlage ist bestätigt. Die [Festivalzentrale](PHASE_09G_BETREIBER_MOBIL_VORSCHAU.html) lässt sich direkt als lokale Datei öffnen. Anmeldung und zweiten Faktor simulieren. Es werden weder Zugangsdaten noch eine Netzwerkverbindung benötigt. Alle Änderungen verfallen beim Neuladen. Die gemeinsame [Abnahme mit 80 Punkten](PHASE_09G_PI_PRUEFLISTE.html) steht noch aus.

### Auswirkungen für Besucher · Entscheidung vom 17.12.2026

Der Betreiber verwendet künftig eine einzige Festivalzentrale. Die [frühere Freigabevorschau](PHASE_09G_FREIGABEVORSCHAU.html) bleibt als unveränderter Entwicklungsnachweis erhalten. Es gibt keinen zweiten Freigabeweg. Die folgenden Hinweise ergänzen ausschließlich die lokale Simulation.

**Was ein Besucher erwarten kann.** In der Detailansicht stehen die Folgen der jeweiligen Änderung. Bei Zeitkorrekturen ergibt sich der Unterschied aus den beiden Zeitintervallen, auch bei einer reinen Änderung der Dauer. Solange Angaben fehlen oder einander widersprechen, bleibt die neue Erinnerungszeit offen. Im Mischpaket sind die Folgen pro Auftritt getrennt dargestellt. Die Sperre einer Teilfreigabe bleibt bestehen.

- Die App [ordnet Favoriten pro Festivaljahr dem Auftritt zu](../app/src/main/java/com/rhz2026bandplaner/data/FestivalRepositoryManager.kt#L199-L201). Eine Verschiebung mit gleicher Auftrittskennung erhält die Zuordnung. Eine Ersatzband braucht einen eigenen Eintrag. Favoriten und Erinnerungen dürfen nicht auf sie übergehen. Im vereinfachten Bühnenplan der Simulation steht ein Platzhalter für die Besetzung. Er belegt keine produktive Vergabe von Auftrittskennungen.
- Nach einer bestätigten [Updateübernahme](../app/src/main/java/com/rhz2026bandplaner/data/OnlineUpdateManager.kt#L640-L660) versucht die App den [Erinnerungsabgleich](../app/src/main/java/com/rhz2026bandplaner/logic/DynamicAlarmReconciler.kt#L128-L154). Er setzt das aktive, nicht archivierte Jahr, einen Favoriten, aktivierte Erinnerungen, die Benachrichtigungserlaubnis, eine gültige Spielzeit und einen noch ausstehenden Auslösezeitpunkt voraus. Beginn und Vorlauf bestimmen die Uhrzeit. Ein geändertes Ende löst ebenfalls einen neuen Abgleich aus. Bei einem Bühnenwechsel aktualisiert sich der Hinweis auf die Bühne.
- Bei einer Absage bleibt die Markierung dem abgesagten Eintrag zugeordnet. Die App entfernt dessen Alarm beim Abgleich und [unterdrückt veraltete Benachrichtigungen](../app/src/main/java/com/rhz2026bandplaner/NotificationReceiver.kt#L154-L177). Bei einem fehlenden Auftritt unterdrückt die App ebenfalls die Benachrichtigung. Ob ein bestimmtes Gerät aktualisiert wurde, ist der Zentrale unbekannt. Die Simulation nutzt keine Besucherdaten.

**Welcher Stand wurde geprüft?** Allgemeine Vergleiche, Prüfungen des konkreten Vorschlags und persönliche Zeitentscheidungen sind getrennt. Die Uhr läuft ab dem 7. Juli 2027 in virtuellen Berliner Minuten. Eine neue Fassung erbt keinen Prüfvermerk und keine Freigabe der alten Fassung. Der Entscheidungsverlauf erhält den Quellenstand der damaligen Entscheidung. Bei fehlenden Zeitpunkten oder Belegen wird die Lücke benannt. Die vorhandenen Karten dienen weiterhin zur Auswahl einzelner Spielzeiten. Angaben ohne benannte Quelle bleiben als Vorschlag erkennbar.

Die persönliche Kurzsichtung mit sechs unabhängigen Beispielen bleibt getrennt von den automatisierten Tests. Die frühere 80-Punkte-Liste bleibt für die Dokumentation bestehen. Für die aktuelle gemeinsame Sichtung genügt die Kurzfassung im lokalen Buildbereich.

Die Startseite beantwortet zuerst „Was muss ich entscheiden?“. Darunter stehen die Arbeit des Systems, blockierte Fälle mit Grund und der Verlauf. Es können zugleich aktuelle Daten und ein gestörter Zeitplan vorliegen. Eine manuelle Prüfung ersetzt den fehlenden automatischen Erfolg nicht. „Alles erledigt“ setzt einen funktionierenden Betrieb ohne ausstehende Aufgaben voraus.

<a id="betreiberhinweise"></a>
### Private Hinweise bei Handlungsbedarf · Anforderung vom 17.12.2026

Der Betreiber soll auch bei geschlossener Festivalzentrale auf dem Smartphone erfahren, wann sein Eingreifen nötig ist. Dieser Punkt ist ein verbindliches Kriterium für die [Infrastrukturentscheidung](PHASE_09G_RASPBERRY_PI.md). Bisher gibt es dafür weder eine Zustellung noch einen gewählten Dienst. Der spätere Vergleich der Wege ist ein eigener Auftrag.

| Anlass | Erwünschtes Verhalten |
|---|---|
| Widersprüchliche Spielzeit, offene redaktionelle Entscheidung | Einmal auf die konkrete Aufgabe hinweisen, sobald der Betreiber sie bearbeiten kann. |
| Blockierte Veröffentlichung, fehlgeschlagene Sicherung | Den Handlungsbedarf kenntlich machen. Eine regulär laufende Prüfung erzeugt keinen Alarm. Freigabe und technische Sperren bleiben wirksam. |
| Quellen oder System anhaltend gestört | Nach der für den Betrieb vereinbarten Ausfallregel melden. Letzten vollständigen Vergleich und automatischen Zeitplan getrennt bewerten. Erfolgreiche Routineprüfungen bleiben still. |
| Raspberry Pi oder Internet am Betriebsstandort ausgefallen | Ein vom Pi und seinem Anschluss unabhängiger Beobachter muss ausbleibende Lebenszeichen erkennen und den Betreiber unabhängig erreichen können. Ohne weiteren Nachweis nur die fehlende Erreichbarkeit melden. |

**Ein Vorgang, ein offener Hinweis.** Im späteren privaten Zustand müssen Vorgang, betroffene Fassung, Handlungsbedarf und Zustellstand zusammengehören. Ein unveränderter Fall bleibt sichtbar, ohne alle 15 Minuten erneut zu klingeln. Neue wesentliche Informationen aktualisieren ihn. Nach einem Funkloch den aktuellen Bestand abgleichen, erledigte und überholte Meldungen verwerfen und weiterhin relevante Fälle gebündelt anbieten. Fehlgeschlagene Zustellung kenntlich machen. Für den Transport ist zu prüfen, ob alte Hinweise ablaufen oder ersetzt werden können. Eine bereits zugestellte Sperrbildschirmmeldung lässt sich möglicherweise nicht zurückholen.

**Sicher öffnen.** Auf dem Sperrbildschirm genügt ein neutraler Hinweis. Keine ungeprüften Inhalte, internen Kennungen, Notizen, Zugangsdaten oder Fehlerdetails übertragen. Nach persönlicher Anmeldung und Berechtigungsprüfung möglichst direkt den aktuellen Vorgang öffnen. Ist er inzwischen erledigt, den aktuellen Stand anzeigen. Öffnen, Lesen, Wegwischen und Zeitablauf erteilen niemals eine Zustimmung. Jede Entscheidung braucht den geprüften aktuellen Stand und eine eigene ausdrückliche Handlung. Die Übernahme in die App bleibt beim jeweiligen Nutzer. Betreiberhinweise sind von den [öffentlichen Betriebsangaben](PHASE_09G_MONITOR_DATENTRENNUNG.md) und von Besucherbenachrichtigungen getrennt.

**Vor einer Betriebsprobe nachweisen.** Geschlossene Oberfläche, zwölf gleiche Vergleiche, mehrere gleichzeitige Fälle, Funkloch mit zwischenzeitlicher Erledigung, mehrfach fehlgeschlagene Zustellung, verlorenes Gerät, ausgefallener Pi und unterbrochener Heimanschluss müssen separat erprobt werden. Vor der Plattformentscheidung Erkennungsfrist, Zustellgrenzen, Datenschutz und dauerhafte Kostenfreiheit prüfen. Für den Pi 4 mit 4 GB, SSD und bevorzugtem LAN sind etwa 1–2 € zusätzlicher Strom im Monat akzeptiert. Alle anderen Zusatzkosten einschließlich Zustellung und Ausfallerkennung bleiben bei 0 €. Ein getrenntes NAS bleibt ausschließlich Sicherungsziel.

<a id="spielzeitkorrektur"></a>
### Spielzeiten nach der unabhängigen Nachprüfung · 17.12.2026

**Zwei Zeiten entscheiden, ein Update freigeben.** Im Beispiel hatte der Betreiber Glutwald auf 18:20–18:50 Uhr gesetzt. Beide Quellen nannten später 18:25–18:55 Uhr. Der Vergleich war aktuell, die persönliche Entscheidung galt aber für die frühere Fassung. Im Mischpaket zeigte die Vorschau Glutwald trotzdem als bestätigt und verwies nur auf Waldzeichen. Die Prüfung des ganzen Pakets verhinderte dann sogar das getrennte Speichern der ersten Klärung.

| Befund | Korrigierter Bedienweg | Verbleibender Schutz |
|---|---|---|
| N14, N15, N17 · Unzutreffender Status und keine zweite Klärung | Im Mischpaket ist für jede Band sichtbar, welche Zeit noch offen ist. Beide Aktionen sind erreichbar. Die erste Klärung prüft die gewählte Zeit gegen den veröffentlichten Spielplan. Die zweite vervollständigt den gemeinsamen Vorschlag. | Eine neue Abweichung entwertet die betroffene Entscheidung und die Paketfreigabe. Die gültige Entscheidung der anderen Band bleibt erhalten. Keine Teilveröffentlichung. |
| N02, N06 · Die Sperre für abgeschlossene Entscheidungen verhinderte auch den Quellenvergleich | Nach „Spielzeit erneut bearbeiten“ funktioniert „Quellen erneut prüfen“ für veröffentlichte und beibehaltene Zeiten. Der Entwurf und der gültige Stand stehen getrennt. Das Ergebnis nennt Prüfzeit, Abweichung, aktuellen veröffentlichten Zeitraum und Handlungsbedarf. | Bei 29 Minuten ist eine Auswahl möglich. Ab 30 Minuten braucht es einen neuen erfolgreichen Vergleich. Bei Verbindungsabbruch bleibt der letzte Erfolg sichtbar. Eine manuelle Prüfung repariert keinen Zeitplan. |
| N10 · Bereits das Öffnen entzog dem Paket seine Nachweise | Öffnen, Tippen und Verwerfen betreffen nur den Entwurf. Eine weiterhin gültige Vorbereitung bleibt bereit oder bewusst zurückgestellt. | Der Abbruch spielt keine alten Nachweise zurück. Geänderte Quellen, ein neuer Vorgänger und weggefallene Voraussetzungen bleiben wirksam. Die bestätigte Änderung verlangt eine neue Paketprüfung. |

**So sind die Zähler zu lesen.** Gezählt wird je Vorgang. In der normalen Mischprobe sind von neun offenen Vorgängen vier für die Veröffentlichung gesperrt. Acht sind bearbeitbar, darunter drei Zeitklärungen. Wenn auch Glutwald neu abweicht, sind alle neun bearbeitbar, darunter vier Zeitklärungen. Die vier Veröffentlichungssperren bleiben zunächst bestehen. Ein neuer Quellenabruf allein entscheidet keine dieser Fragen.

**Gemeinsame Probe.** Mit den [Punkten 67–80](PHASE_09G_PI_PRUEFLISTE.html) beide Reihenfolgen durchspielen. Vor der gemeinsamen Freigabe werden beide Auftrittsidentitäten, Quellenstände, Fassungen und die zusammengeführte Bühnenbelegung gegen den aktuellen Vorgänger geprüft. Erst danach folgen die simulierten Prüfungen von Signatur, Sicherungen und Referenz. Im Test enthält genau ein veröffentlichtes Demo-Update Glutwald 18:25–18:55 Uhr und Waldzeichen 20:15–20:45 Uhr. Erneutes Drücken erzeugt kein zweites Update. Begründungen und Notizen bleiben privat. Die App-Nutzer entscheiden weiterhin selbst über die Übernahme.

**Nachweis.** Der unabhängige Bericht und die beiden Prüfreihen vom 17.12.2026 sind die Grundlage. Vorher bestanden je 79/79 und 24/30. Auf dem Korrekturstand bestanden in getrennten unveränderten Kopien zweimal je 79/79 und 30/30 bei 390 und 960 Pixeln. Auch die früheren Reihen mit 24, 39 und 34 Fällen bestanden je Breite, die Anleitung mit 17 Fällen bei 320, 390, 960 und 1440 Pixeln. Für 34 Fälle und die Anleitung gelten die unten dokumentierten früheren Anpassungen. Die Anleitung prüft jetzt 80 Nummern.

Im Projekt bestanden bei 320, 360, 390, 412, 430, 768, 960 und 1440 Pixeln je 935 Bedien- und Layoutschritte, 677 Spielzeitschritte, 22 zeitgesteuerte und 875 neue Schritte. Die isolierte Python-Regression bestand mit 456/456 Tests einschließlich aller 455 bisherigen Namen und `test_mobile_joint_decisions_and_drafts`. Die anschließende unabhängige Nachprüfung vom 17.12.2026 bestätigte die Behebung aller sechs Abweichungen. Bei 390 und 960 Pixeln bestanden zweimal je 79/79, 30/30 und 73/73 Fälle. Die zusätzlichen Wege 67–80 bestanden je 22/22 Kontrollen bei 360, 390 und 960 Pixeln. Die Kurzrunde ist teilweise bestätigt. Für offene Bedienwege gibt es eine separat geprüfte lokale Bedienhilfe mit vier unabhängig startbaren Beispielen. Die Weiterentwicklung ist möglich. Die vollständige persönliche Abnahme einschließlich der 80 Punkte bleibt offen. Die folgenden Ergebnisse mit 66 Punkten beschreiben die frühere Erweiterung.

### Manuelle Spielzeiten · Entscheidung vom 17.12.2026

Widersprüche wie im Beispiel Ascheregen erfordern eine persönliche Klärungsmöglichkeit. Die [lokale Simulation](PHASE_09G_BETREIBER_MOBIL_VORSCHAU.html) zeigt den Weg bis zum geprüften Testangebot. Die technische Nachprüfung des **Vorgängerstands** ist abgeschlossen. Die Nachprüfung dieser Erweiterung führte zu den oben beschriebenen Korrekturen. Die gemeinsame visuelle und funktionale Abnahme bleibt offen. Grundlage sind die Spielzeitentscheidung und die beiden unabhängigen Berichte zu Abnahmevorbereitung und Festivalzentrale-Korrektur vom 17.12.2026.

**Schnelle Probe.** Anmelden, zweiten Faktor simulieren und Ascheregen öffnen. Webseite 19:00 und Running Order 19:30 liefern nur den Beginn. Es gibt keinen belegten veröffentlichten Vorgänger. Running Order übernehmen, 45 Minuten ergänzen und beispielsweise Bühnenansage wählen. Die Vorschau zeigt 19:30–20:15. „Spielzeit bestätigen“ hält die redaktionelle Klärung fest. „Korrigierte Spielzeit freigeben“ bestätigt erst die geprüfte Fassung. Im normalen Ablauf bereitet die Simulation das Paket dann selbst vor. In der Einzelprobe erfolgen die technischen Schritte per Tastendruck. „Update veröffentlichen“ bleibt eine eigene Entscheidung. Die spätere App-Übernahme bestätigt jeder Nutzer selbst.

| Fall | Entscheidung und Wirkung |
|---|---|
| Morgenrot | Die Running Order meldet 22:15 ohne Ende. Der bisherige bestätigte Zeitraum 22:00–23:00 erlaubt den Vorschlag von 60 Minuten. Erst ausdrückliche Übernahme ergibt 23:15. |
| Waldzeichen | Spielplan und unbestätigte Meldung persönlich prüfen. Separat klärbar oder im Beispiel „Uhrzeit unklar“ gemeinsam mit Glutwald. Nur ein neuer Gesamtvorschlag mit beiden Auftritten darf gemeinsam freigegeben werden. |
| Glutwald | Der direkte Weg für die eindeutige Verschiebung bleibt. Eine eigene Korrektur ist über „Weitere Optionen“ möglich. Die Automatikprobe darf eine persönliche Festlegung nicht überschreiben. |
| Unabhängige Änderung | Etwa Sternbruch getrennt bearbeiten. Jeder Vorschlag entsteht aus dem zuletzt bestätigten Stand. Ändert sich dieser, verfallen die alten Paketnachweise. Bleibt die Sachentscheidung verwendbar, genügt eine neue Paketfreigabe nach Prüfung. Entsteht durch Kupfermond ein neuer Bühnenkonflikt, muss dieser zuerst geklärt werden. |

**Zeit und Bühne.** Keine Vorauswahl von Quelle oder Grund. Die bisherige Zeit kann nur aus dem bestätigten Bühnenplan stammen. Gleiche Zeit bedeutet interne Klärung ohne unnötige neue Paketnummer. Für eigene Zeiten stehen Tastatur und Uhr zur Wahl. Ende oder Minuten reichen. Beides zusammen muss stimmen. Die Probe rechnet mit Berliner Ortsminuten im synthetischen Juli 2027 ohne Zeitumstellung. Ein Beginn am 8. Juli vor 06:00 gehört noch zum Festivaltag 7. Juli, ab 06:00 beginnt der neue Festivaltag. Die Eingabe gilt immer für den angezeigten Festivaltag. Die Vorschau zeigt den Kalenderwechsel. Die Probe verwendet ein viertägiges Testfenster ab 7. Juli. Sie verschiebt keine Auftritte auf andere Festivaltage.

Es gelten die [Zeitregeln](PHASE_09G_AUTOMATISCHE_ZEITREGELN.md) einschließlich positiver Dauer, redaktionellem Hinweis über sechs Stunden und Sperre über acht Stunden. Anfang und Ende dürfen nicht gleich sein. Paarweise wird pro Bühne die Überlappungsdauer gegenüber dem Vorgänger geprüft. Aneinandergrenzende Auftritte sind möglich. Als zusätzlicher synthetischer Nachbar dient Nebelgrat auf der Talbühne von 21:30 bis 22:00. Die lokale Rechnung ist keine allgemeine Implementierung für Jahreswechsel, Zeitumstellungen oder andere Festivaleditionen.

#### Was beim nächsten Vergleich erhalten bleibt

Die private Entscheidung enthält Festivaljahr, Auftritts- und Bandkennung, Name, Bühne, Tag, ursprüngliche Quellenangaben, ausgewählten Zeitraum, Auswahlweg, Grund, optionale Notiz, Entscheidungszeit, Ursprung, ersetzte und neue Fassung. Der Abrufzeitpunkt ist kein fachlicher Unterschied. Der bestätigte Bühnenplan bleibt bis zum erfolgreichen Abschluss unverändert. „Spielzeit erneut bearbeiten“ erzeugt beim Bestätigen eine neue Entscheidung mit Bezug zur früheren Fassung. Frühere Quellen und Entscheidungen sind privat nachvollziehbar.

| Folgeprobe | Erwarteter Zustand |
|---|---|
| A · Identische Angaben | Auch nach zwölf Vergleichen bleibt genau eine Sachentscheidung erhalten. Eine noch erforderliche Paketfreigabe bleibt offen. |
| B und C · Eine oder alle Quellen bestätigen | Eine passende Ergänzung wird privat vermerkt. Kein neuer Inhalt, keine zusätzliche Veröffentlichung. Eine verlorene oder widersprechende Angabe gilt nicht als Bestätigung. |
| D und E · Einzelne oder gemeinsame Abweichung | Bisherige Entscheidung und neue Angaben nebeneinander prüfen. Der Paketentwurf verfällt. Auch bei neuer Einigkeit entscheidet der Inhaber erneut. |
| F · Andere Band | Unveränderte Sachentscheidung behalten. Den gesamten Testplan samt Auftrittsbezug, Vorgängergeneration und Überschneidungen erneut prüfen. Keine alte Signatur oder Sicherung übernehmen. |
| G · Drei Stunden ohne Empfang | Unter Testfälle zwölf Vergleiche zu je 15 Minuten simulieren. Unveränderte Angaben erzeugen keine Aufgabe. Eine neue Abweichung erscheint nach Anmeldung einmal gebündelt. Zeitablauf erteilt keine Zustimmung. |

**Zustellung und Schutz.** Für Zeitentscheidung und redaktionelle Paketfreigabe getrennt den Eingang prüfen. Bei unbekanntem Status nur den gespeicherten Stand abrufen. Bei Verlust selbst erneut entscheiden. Bei Eingang und anschließender Quellenänderung gilt die alte Zustimmung ausschließlich für die alte Fassung. Ein unabhängiges Zwischenpaket kann eine erneute Freigabe erfordern. Ungeklärte Identität, neue oder vergrößerte Kollision, fehlende Aktualität, fehlerhafte technische Voraussetzungen, fehlende Signatur, Sicherungen oder geschützte Referenz lassen sich mit einer Zeitangabe nicht übergehen. Keine Übernahme ungeprüfter Bilder oder fremder Favoriten und Erinnerungen.

Die Simulation trennt ihre private Liste von der Projektion des Bühnenplans. Sie schreibt weder Begründung noch Notiz in die Paketdaten oder die Veröffentlichungsliste. Alle Daten gehen beim Neuladen verloren. Es gibt keine echte Signierung, Sicherung oder Veröffentlichung. Produktiv wären ein zugriffsgeschütztes, dauerhaftes Entscheidungsregister mit eindeutigen Zustellbelegen, versionsgebundenen Nachweisen, zwei rücklesbaren Sicherungen, unabhängiger Referenz und erneuter Prüfung am tatsächlichen Kanalstand erforderlich. Die öffentliche Ausgabe benötigt weiterhin die [Positivliste](PHASE_09G_MONITOR_DATENTRENNUNG.md). Die [private Migration](PHASE_09G_PRIVATE_ZUSTANDSMIGRATION.md) ist eine gesonderte lokale Erprobung. Die produktive Logik und die Regel v3 bleiben unverändert.

#### Prüferwartungen im Vergleich

| Bisher | Jetzt | Unveränderte Schutzwirkung |
|---|---|---|
| Start und Rücksetzen mit 8 offenen, 2 gesperrten und 6 bearbeitbaren Fällen | 8 bearbeitbar, davon 2 persönlich klärbar und zugleich für die Veröffentlichung gesperrt | Ascheregen und Morgenrot bleiben bis zur Klärung ohne direkte Freigabe. |
| Nach separater Automatikprobe 8 offen, 3 gesperrt, 5 bearbeitbar | 8 bearbeitbar, davon 3 Zeitklärungen | Waldzeichen bleibt unabhängig von der Veröffentlichung Glutwalds offen. |
| Mischpaket mit 9 offenen, 4 gesperrten und 5 bearbeitbaren Fällen, alle Sperren im Wartebereich | 8 bearbeitbar, davon 3 Zeitklärungen. Glutwald wartet auf Waldzeichen. „Gesperrt“ zeigt alle 4. | Keine Teilfreigabe. Manuelle Quellenprüfung, Anmeldung und technische Wiederherstellung ändern daran nichts. |
| Erneute Quellenprüfung als Hauptaktion bei unklarer Zeit | Quelle auswählen oder selbst eintragen. Das Nachprüfen bleibt erreichbar. Der Filter „Klärbar“ ergänzt die bisherigen vier Filter. | Wiederholtes Abrufen ersetzt keine Entscheidung. Zurückstellen löst nichts aus. |
| Liste 01–46 | 01–66 mit 20 zusätzlichen Punkten. Erläuterung sowie 10, 16, 19 und 34 präzisiert. | Schritte 25 und 27 beginnen weiterhin mit einem frischen Beispiel. Alle Kästchen, sichtbare Folge, Fortschritt, Abbruch und Rücksetzen werden geprüft. |

**Lokaler Nachweis vom 17.12.2026.** [Projekt-Browsertest](../scripts/tests/test_operator_preview.py) bei 320, 360, 390, 412, 430, 768, 960 und 1440 Pixeln. Je 935 bisherige, 677 neue und 22 zeitgesteuerte Schritte sowie die Prüflistenkontrolle bestanden. Helle und dunkle Darstellung, Schrift bis 150 %, Zielgrößen, Überläufe und Offline-Verhalten im Browser geprüft. Eine echte einhändige Festivalprobe steht aus.

Die externen Originale blieben unangetastet. Je 390 und 960 Pixel bestanden in lokalen Kopien 24/24 und 39/39 unverändert. Bei der 34er-Reihe bestand ursprünglich nur die Zählererwartung U01 nicht (33/34). Die getrennte Fassung erwartet 8 bearbeitbare Fälle einschließlich 2 Zeitklärungen und bestand je 34/34. Die alte Anleitung stoppte vor dem Browser am festen Umfang 46. Die getrennte Kopie prüft 66 Nummern, aktualisiert den Zähler in 30 und verlangt zusätzlich die Auswahlwege für Ascheregen, Morgenrot und Waldzeichen. Je 17/17 bei 320, 390, 960 und 1440 Pixeln. Alle bisherigen Sperraussagen bleiben bestehen. Diese Wiederholungen durch die Entwicklung sind keine unabhängige Abnahme des neuen Stands.

Die vollständige isolierte Python-Regression bestand mit 455/455 Tests, davon alle 454 bisherigen Testnamen und neu `test_mobile_editorial_times`. Keine Auslassung. Die Umsetzung für Bühnenwechsel, Absagen, Ersatzbands und Profilkorrekturen bleibt eine spätere gemeinsame Entscheidung.

### Gemeinsame Bedienprobe

Die Auswahl **Simulation** beginnt jedes Beispiel mit einem eigenen Teststand. Für eine laufende Prüfung die Schaltflächen im Vorgang benutzen. Die hervorgehobene Aktion richtet sich jeweils nach dem nächsten zulässigen Schritt.

| Beispiel | Nächste Handlung | Woran der Abschluss erkennbar ist |
|---|---|---|
| Neue Spielzeit | Bei Glutwald Quellen vergleichen und „Neue Zeit freigeben“ wählen. | Die Freigabe startet die simulierte Signaturprüfung und das Rücklesen beider Sicherungen. Erst bei bestätigter Referenz und gültiger Fassung wird „Update veröffentlichen“ angeboten. Nach der separaten Zustimmung zeigen drei Häkchen den kontrollierten Abschluss. App-Nutzer entscheiden selbst. |
| Uhrzeit unklar | Waldzeichen persönlich klären oder bei Bedarf erneut prüfen. | Die bestätigte Zeit für Glutwald genügt nicht. Bis die Angabe zu Waldzeichen geklärt ist, bleibt das gesamte Paket gesperrt. Der Hinweis auf 15 Minuten ist an die aktive Überwachung gebunden. |
| Ausfall der Sicherung | „Sicherung erneut prüfen“ zunächst bei ausgefallenem Ziel versuchen. Dann unter „Simulation · Testfälle“ das NAS wieder erreichbar machen und erneut prüfen. | Zustimmung und erste Kopie bleiben erhalten. Die Erreichbarkeit allein genügt nicht. Bei einer beschädigten Kopie oder fehlenden Referenz bleibt die Veröffentlichung gesperrt. |
| Funkloch beim Senden | „Freigabestand abrufen“ wählen. Auch „Freigabe fehlt“ und die geänderte Fassung unter den Testfällen ausprobieren. | Der Abruf bestätigt die einmalige Zustimmung, meldet ihr Fehlen oder verlangt die Prüfung der neuen Fassung. Er erteilt keine Zustimmung. |

Bei einer neuen Band zuerst Pflichtangaben und widersprüchliche Jahresangaben prüfen. Ergänzungen wie Wissenswertes und Subgenres dürfen leer bleiben. Ungeprüfte Spotify-Links und ungeklärte Bilder bleiben draußen. Die Sichtprüfung eines Bildes ersetzt keinen Rechtenachweis. Ersatzbands benötigen eine eigene Identitätsprüfung. Favoriten und Erinnerungen wechseln nicht automatisch zur Ersatzband.

### Zuordnung der bisherigen Prüfwege

| Bisherige Aufgabe | Neuer Weg |
|---|---|
| Dringende Fälle, Sperren, Filter | Start zeigt die bearbeitbaren Fälle zuerst. „Prüfen“ ergänzt die vier bisherigen Filter um „Klärbar“. Im Mischpaket sind 9 offen, 4 für die Veröffentlichung gesperrt und 8 redaktionell bearbeitbar. Drei Zeitklärungen zählen in beiden Gruppen. |
| Erledigten Vorgang wiederfinden | Start → Erledigt → Verlauf oder Prüfen → Erledigt. |
| Quellen, Revision und Sperrgrund prüfen | Vorgang → Quellen vergleichen, Warum gesperrt oder Voraussetzungen und Details. |
| Signatur und Sicherungen einzeln prüfen | Vor der Anmeldung „Simulation · Testfälle“ → „Einzelschritte für die Prüfprobe“. Im normalen Ablauf führt das System diese Schritte nach der Entscheidung selbst aus. |
| Systemausfall oder künftige Automatik durchspielen | System → Simulation · Testfälle. Die künftige Automatik ist nur in der ausdrücklichen Festivalprobe vorgesehen. Bei ausbleibender Antwort gibt es keine Zustimmung. |
| Sicherungen untersuchen und wiederherstellen | Sicherung oder System → Sicherung und Wiederherstellung. |

### Korrektur der Festivalzentrale am 17.12.2026

Der unabhängige Bericht vom 17.12.2026 zur Festivalzentrale und seine Wiederholung dokumentieren bei 390 und 960 Pixeln jeweils sechs Abweichungen. Die lokale Wiederholung vor der Änderung bestätigte jeweils 28/34. In diesen Situationen blieb die Veröffentlichung gesperrt.

| Fall | Ursache im bisherigen Entwurf | Korrigierter Ablauf |
|---|---|---|
| U15 | Der Zweig für eine geänderte Quelle meldete pauschal einen Eingang, selbst wenn kein Auftrag angekommen war. | Beim Senden die Fassung festhalten und den Eingang getrennt dafür belegen. Ein unbekannter Stand erlaubt nur einen erneuten Abruf. Bei verlorener Nachricht bleibt der Verlauf ohne Zustimmung. Eine eingegangene alte Entscheidung bleibt als solche sichtbar. Nach Quellenwechsel die neue Fassung erneut prüfen und ausdrücklich entscheiden. |
| U20 | Die Abschlussmeldung übersah das ausstehende Rücklesen nach einer wiederhergestellten Verbindung. | Start verweist direkt auf die Sicherungsprüfung. Erst nach Rücklesen und Referenzabgleich beider Kopien darf die Entwarnung erscheinen. Offene Aufgaben, laufende Vorbereitungen, Sperren, Wiederherstellung und gestörte Überwachung schließen sie aus. |
| U31 | Die persönliche Auftrittsbestätigung überdauerte als allgemeiner Wahrheitswert den Wechsel der Fassung. | Nur die Bestätigung der aktuellen Fassung zählt. Beim Wechsel entfallen auch bisherige Profil-, Sicht- und Rechtebestätigungen. Frühere Bildentscheidungen bleiben im Verlauf. Ersatzbands bekommen weder Favoriten noch Erinnerungen des alten Auftritts. |
| U02 | Eine feste Überschrift behauptete laufende Arbeit, obwohl der automatische Vergleich ausgeblieben war. | „Das System arbeitet“ erscheint während der Vorbereitung. Sonst zeigt die Überschrift den Zustand der Überwachung. Ein einmaliger manueller Erfolg erneuert die Datenlage. Die Zeitplanstörung bleibt bis zum automatischen Erfolg sichtbar. |
| U23 | Ein noch nicht gesetztes Prüfergebnis der zweiten Kopie wurde als Verlust gedeutet. | Beim alleinigen Signierausfall wartet die Signatur. Die Sicherung hat noch nicht begonnen. |
| U25 | Auch bei einem Verbindungsfehler zu GitHub erschien die unbelegte Verlustmeldung. | GitHub wieder verbinden und vollständig vergleichen. Die Paketansicht trennt den Verbindungsfehler vom tatsächlichen Speicherfortschritt. |

**Bedienprobe.** Die [zusätzlichen Prüfpunkte 37–46](PHASE_09G_PI_PRUEFLISTE.html) ergänzen die ersten 36. Unter „Simulation · Testfälle“ lässt sich beim Senden der spätere Abruf unterbrechen und wieder ermöglichen. Vor der Freigabe lässt sich alternativ der Ausfall des Signierdienstes oder von GitHub für den Beginn der Vorbereitung vormerken. Dadurch kann der Betreiber die kurze Phase ohne Zeitdruck prüfen. Die getrennte Browserprobe löst die Störungen auch während der zeitgesteuerten Vorbereitung aus.

**Sicherung.** Eine noch nicht begonnene Kopie, eine anstehende oder laufende Sicherung, eine geprüfte Kopie, ein unerreichbares Ziel, ein belegter Verlust, ein Schaden und ein erforderliches erneutes Lesen haben unterschiedliche Bedeutungen. Das Beispiel „Ausfall der Sicherung“ simuliert ausdrücklich eine fehlende zweite Kopie nach der ersten. Der Verbindungsausfall allein beweist keinen Datenverlust. Nach einer Unterbrechung endet der laufende Vorbereitungsschritt. Alle erkannten Störungen bleiben einzeln wirksam. Die erneute Prüfung darf erst nach Beseitigung der Hindernisse erfolgreich abschließen.

**Lokaler Nachweis.** Zwei frische Wiederholungen mit je 34/34 bei 390 und 960 Pixeln. Die früheren Gegenproben erreichten je 24/24. Die Arbeitskopien haben durch die IDE Windows-Zeilenenden erhalten. Die Skripte und Erwartungen stimmen nach Vereinheitlichung der Zeilenenden mit den Originalen überein. Der [Projekt-Browsertest](../scripts/tests/test_operator_preview.py) prüfte die acht unten genannten Breiten mit je 935 Bedien- und Layoutschritten sowie 22 zusätzlichen zeitgesteuerten Kontrollen. Alle 46 Häkchen, Nummern, der Fortschritt, das Zurücksetzen und der Link zur Vorschau wurden auf jeder Breite geprüft. Die Prüfung umfasst die helle und dunkle Darstellung, im dunklen Durchgang 150 % Schriftgröße. Alle 454 Python-Tests bestanden ohne Auslassungen, einschließlich der 453 bisherigen Testnamen und der neuen Prüfung für unterbrochene Vorbereitungen.

Die Belege, Wartezeiten, Speicher und Dienste sind lokal simuliert. Es gibt keinen dauerhaft gespeicherten Zustellbeleg oder echten Zugriff auf die genannten Systeme. Die unabhängige Nachprüfung dieser sechs Korrekturen ist laut Bericht vom 17.12.2026 bestanden. Die neue Spielzeiterweiterung und die gemeinsame Abnahme bleiben offen.

### Frühere Prüfung der Neugestaltung am 17.12.2026

Der [Browsertest](../scripts/tests/test_operator_preview.py) durchlief bei 320, 360, 390, 412, 430, 768, 960 und 1440 Pixeln je 613 Bedien- und Layoutschritte. Das sind Kontrollpunkte innerhalb der Abläufe. Enthalten sind beide Farbschemata, die dunkle Darstellung mit 150 % Schriftgröße, die Grenzen bei 29, 30 und 31 Minuten, die vier Beispiele und die Prüfungen gegen wiederholtes Bestätigen. Der Prüflistentest prüfte je Breite die sichtbare Nummerierung 01–36, alle Häkchen, Fortschritt, Abbruch, Zurücksetzen und Verknüpfung. Bei den separaten Gegenproben öffnet eine lokale Arbeitskopie die eingeklappten Testfunktionen und wählt die Einzelschritte. Bei 390 und 960 Pixeln bestanden jeweils alle 24 fachlichen Erwartungen. Die unabhängige Prüfung der neuen Umsetzung steht aus.

Die lokale Python-Regression bestand mit 453 Tests ohne Auslassungen. Der Vergleich mit den 452 früheren Namen enthält zusätzlich die inzwischen vorhandene Prüflistenkontrolle. Die Browserläufe mit synthetischen Testdaten ersetzen keine Bedienprobe mit dem eigenen Smartphone.

Die Simulation führt keine reale Signatur, Sicherung oder Veröffentlichung durch. Das Bildschirmdesign ist keine Berechtigung zur Inbetriebnahme. Der weitere Verlauf der ursprünglichen Windows-Planung ist unten als historischer Stand erhalten.

Planungsstand und Herstellerprüfung vom 17.12.2026 · [Interaktive Simulation](PHASE_09G_BETREIBER_MOBIL_VORSCHAU.html) · [Betriebsvergleich](PHASE_09G_BETRIEBSVERGLEICH.md) · [Fahrplan](ENTWICKLUNGSFAHRPLAN.md)

**Entscheidungsvorschlag für die Sichtung.** Zuerst die Bedienung am Handy für C durchspielen. Danach denselben Ablauf für mehrere Stunden ohne Empfang bewerten. Wenn bei Funkstille eindeutige Verschiebungen weiterlaufen sollen, muss der geschützte Hintergrund bereits online sein. Ein ausgeschalteter PC kann weder seine Weboberfläche bereitstellen noch selbst über diese Seite einen Startauftrag empfangen.

Der unabhängige Bericht „Phase-09G-Teil5B-Betriebsvergleich-2026-12-16“, Nachprüfung und Nachtrag vom 16.12.2026, bestätigt die frühere Vorlage. Er liegt außerhalb des Projekts. Die laufenden Aufgaben sollen im geschützten Smartphone-Browser möglich sein. Ein Start von außen ist eine gesondert zu prüfende Option. Das NAS ist ausschließlich ein zusätzliches Sicherungsziel. Dort sind keine ROCKHARZ-Anwendung, Webserver, Container, VPN-Endpunkte, Weckdienste, Administrationsdienste oder Signierer für das Projekt vorgesehen.

## 1. Was bei mehrstündigem Funkloch geschieht

| Situation | Was weiterlaufen kann | Sichere Grenze |
|---|---|---|
| Handy offline, PC aus | Öffentliche 09F-Abgleiche bei tatsächlichem Start, bisheriges öffentliches Angebot | Keine private Seite, keine neue Zustimmung, keine private Verarbeitung mit den vorgesehenen lokalen Speichern |
| Handy offline, PC und private Kette betriebsbereit | Im künftigen B getrennte Prüfung eindeutig belegter Zeitverschiebungen. Bei C nur Vorarbeit. | Freigaben für Zweifel bleiben offen. Keine automatische Teilfreigabe eines gemischten Pakets. |
| PC erreichbar, Sicherung oder Referenz fehlt | Datierte Anzeige und Untersuchung | Keine neue Bestätigung, Signatur oder Aktivierung. Letztes geprüftes Angebot beibehalten. |
| Handy wieder online | Sitzung prüfen, bestätigte Quittungen und offene aktuelle Fassungen neu laden | Keine ungeprüfte Wiederholung aus lokalem Speicher. Überholte Vorlagen erneut vorlegen. |
| Besucher offline | Zuletzt übernommener Plan | Erst ein vollständiges, signaturgeprüftes Angebot nach Wiederverbindung anzeigen. Übernahme bleibt persönliche Entscheidung. |

**Ohne Handy, eingeschalteten PC und NAS-Dienst ist ein privater Nullkostenbetrieb nicht nachgewiesen.** Ein externer Zeitgeber könnte einen ausdrücklich öffentlichen Erfolgszeitpunkt beobachten. Eine statische Seite oder ein Zeitgeber kann die private Ausführung, unabhängige Referenz, zwei Rückleseprüfungen und Signierung nicht ersetzen. Eine externe private Kette erforderte eine eigenständige Bewertung von Vertrauen, Speicher, Zugang, Ausfallbereichen und Kosten. Kein Zugriff aus einem öffentlichen Runner auf das Betriebsnetz oder das NAS.

**Aktualität.** 15.12.2026, 20:32:17 MEZ, historisch drei automatische Starts bei 55 Sollterminen, drei manuelle Starts und sechs erfolgreiche Vergleiche. Keine aktuelle Betriebsabfrage. GitHub dokumentiert Verzögerungen und mögliche Ausfälle. Der bisherige Stundentakt reicht schon planmäßig nicht. Im Festivalmodell alle 15 Minuten vergleichen und den letzten vollständigen Erfolg unabhängig überwachen. Ab exakt 30:00 Minuten ohne Erfolg die automatische Veröffentlichung sperren. Ein vollständiger manueller Erfolg erneuert die Datenlage. Die Zeitplanstörung bleibt bis zum automatischen Erfolg sichtbar. Ausbleiben bedeutet nie „unverändert“. Bei Ausfall des Kontrollwegs keine Aktualität vermuten. [Festivalprobe](PHASE_09G_FESTIVALPROBE.md) · [GitHub-Zeitpläne](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#schedule)

## 2. Vom Fernstart bis zum neuen Angebot

1. **Start von außen.** Bei Bedarf einen getrennten Startweg für das Smartphone vorsehen. Später ausdrücklich über Mobilfunk ohne Heim-WLAN und ohne Desktop-Anmeldung erproben. Klären, welcher vorhandene, separat erreichbare Empfänger den Start annimmt. Wenn der VPN-Endpunkt selbst auf dem ausgeschalteten PC liegt, kann er den Start nicht vermitteln. Ohne verfügbaren Weg warten oder vorab eingeschaltet lassen, sofern genehmigt und kostenneutral.
2. **Hochfahren.** Geplanter Windows-Dienst unter eingeschränkter Dienstidentität mit automatischem Systemstart ohne Desktop. Privater Zugang muss ebenfalls ohne Benutzeranmeldung verfügbar werden. Zeit, Netz, Speicher, Dienstidentität und vertrauenswürdige Referenz auf Bereitschaft prüfen. Bei Startfehler, gesperrtem Startvolume oder fehlender Uhrzeit keinen unsicheren Ersatz anbieten. Wiederanlauf erst nach Abgleich laufender Aufträge. Keine automatische Desktop-Anmeldung und kein Fernsteuerungszwang. [Microsoft zu Diensten](https://learn.microsoft.com/en-us/windows/win32/services/services) · [Startreihenfolge](https://learn.microsoft.com/en-us/windows/win32/services/automatically-starting-services)
3. **Zugang.** Ausschließlich ein berechtigtes Gerät darf den privaten HTTPS-Endpunkt erreichen. Kein öffentlicher Anmeldepfad. App-Backend nur lokal bzw. an die abgesicherte Schnittstelle binden. Netzwerkzugang allein verleiht keine Redaktionsrechte. Keine Weiterleitung zu Windows-Desktop, DSM, SMB, Datenbank oder Signierer. Der Browser erhält nur die für diese Rolle erforderlichen Angaben.
4. **Persönliche Anmeldung.** Passkey mit lokaler Benutzerverifikation und serverseitiger Kontrolle von Challenge, Ursprung, Dienstkennung und Verifikationsmerkmal, alternativ persönliche Anmeldung mit tatsächlich unabhängigem zweiten Faktor. Vorab getrennten Wiederherstellungsfaktor vorsehen. Keine biometrischen Rohdaten an den Planer. Kurze Sitzungen mit Inaktivitäts- und Absolutgrenze, sichere HttpOnly-Cookies mit SameSite, Schutz gegen fremd ausgelöste Schreibanfragen, Neuanmeldung vor sensibler Bestätigung. Bei jeder Anfrage Rollen und konkretes Objekt prüfen. Keine vertraulichen Browser-Caches oder Inhalte in Sperrbildschirmmeldungen. [OWASP zu MFA und Passkeys](https://cheatsheetseries.owasp.org/cheatsheets/Multifactor_Authentication_Cheat_Sheet.html) · [Berechtigungen](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html) · [Sitzungen](https://cheatsheetseries.owasp.org/cheatsheets/Session_Management_Cheat_Sheet.html)
5. **Entscheidung.** Dienst erstellt befristete Vorgangskennung für Person, Aktion, Festivaljahr, Kanal, bestätigten Vorgänger, Kandidatenhash, Quellenbeleg und Revision. Vorschau exakt dieser Fassung vorlegen. Zustimmung und Ergebnisquittung in einer Transaktion speichern. Dieselbe Kennung und derselbe Inhalt liefern dieselbe Quittung. Andere Inhalte unter gleicher Kennung sperren. Bei Abbruch zuerst mit erneuter Berechtigungsprüfung nachsehen. Fehlt die Quittung, Status klären und höchstens denselben gültigen Auftrag wiederholen. Keine Offline-Zustimmung mit späterem Blindversand. [Transaktionsfreigabe](https://cheatsheetseries.owasp.org/cheatsheets/Transaction_Authorization_Cheat_Sheet.html)
6. **Prüfen und signieren.** Laufversuch, Vollständigkeit, Quellenreihenfolge, Sperren, Rechte, Vorgänger und Frische unmittelbar vor Signatur, Sicherung und Aktivierung erneut prüfen. Kanal exklusiv fortschreiben. Widersprüche oder ungeklärte Identitätskonflikte sperren auch nach Neustart. Bei B nur reine zulässige Zeitverschiebungen nach gesonderter Autorisierung. Die abgenommene Regel v3 erteilt heute ausschließlich Empfehlungen. Separater Signierer akzeptiert nur den geprüften Auftrag, keine beliebigen Daten. Private Schlüssel getrennt von Browser, Webdienst, Backup und Veröffentlichung halten. Test und Produktion trennen, Rotation und Widerruf vorab erproben. [Laufauswahl](PHASE_09G_LAUFAUSWAHL.md)
7. **Sichern und veröffentlichen.** Vorherige bestätigte Generation behalten. Neuen Stand erst nach getrenntem Rücklesen beider Kopien und Prüfung des geschützten Vorgängers bestätigen. Nur freigegebene signierte Paketdateien und minimal zulässige Angaben an den öffentlichen Kanal übertragen. Inhalt und Angebot von außen zurücklesen. Bei unklarem Ausgang erst Kanal und Quittung untersuchen. Nach bereits wirksamer Fehlveröffentlichung nur eine neu autorisierte Korrektur. Keine Rückstufung. Die Nutzer entscheiden bei ihrem nächsten erfolgreichen Abruf. Keine automatische Übernahme.
8. **Beenden.** Für C erst nach bestätigter Sicherung, geklärter Ausgabe und leerer Auftragswarteschlange ein kontrolliertes Herunterfahren erwägen. Ansonsten den Rechner erreichbar lassen und Störung anzeigen. Abmelden allein beendet keinen Auftrag. Kein allgemeiner mobiler Systemzugriff.

Das öffentliche 09F-Status-Issue filtert nicht automatisch zuvor hochgeladene Berichte und Rechercheartefakte. Private Monitorinformationen, Rohprofile, Rechtebelege, Fehlerdetails und Wiederherstellung bleiben in abgetrennten Prozessen. Vor Umstellung alle Ausgabepfade einschließlich Protokollen, Kommentaren, Zusammenfassungen und Abbruchfällen erneut prüfen. Die vier öffentlichen Meldungen bleiben unverändert und redaktionell offen. [Datentrennung](PHASE_09G_MONITOR_DATENTRENNUNG.md)

## 3. Private Verbindung über Tailscale

**30.12.2026 · [Serverabschluss 9H.4](PHASE_09G_RASPBERRY_PI.md#serverabschluss-9h4).** Für den privaten Betreiberzugang gilt Tailscale Personal. Der Plan vom 29.12. mit eigenem WireGuard und IPv64.net bleibt als Ausweichlösung erhalten. Für die öffentliche Website, die Besucher-PWA und freigegebene Datenpakete bleibt GitHub Pages vorgesehen. Besucher erhalten keinen Zugang zum privaten Netz.

### Privater Abruf

| Nachweis | Stand am 01.01.2027 |
|---|---|
| Privater Netzweg | Der befristete HTTPS-Testtext war am Pixel über 5G nur mit Tailscale erreichbar. Der Heim-PC hatte auch bei ausgeschaltetem Pixel Zugriff. Nach dem Pi-Neustart gelangen beide Abrufe. Die Testseite ist abgeschaltet. |
| [Heim-PC-Probe 9H.5](PHASE_09G_RASPBERRY_PI.md#heim-pc-probe-9h5) | Ohne Tailscale kein Zugriff. Nach Wiederverbindung war dieselbe temporäre Testseite wieder erreichbar. Anschließend wurde die Eingangssperre kontrolliert wiederhergestellt. Die persönliche App-Anmeldung bleibt offen. |
| Persönliche Anmeldung | Die Anmeldung zur Tailscale-Verwaltung ohne Pixel gelang. Für RHZ sind eigene Passkeys und getrennt widerrufbare Sitzungen auf Pixel und Heim-PC vorgesehen. Die echte Anmeldung an der Festivalzentrale und der unabhängige Entzug bleiben offen. |
| Offline-Hinweise | Die separate Pixel-Probe ist abgeschlossen. Die stille Meldung zeigte „1 offene Aufgabe“ ohne Ton und Vibration. Die dringende Probe wurde insgesamt bestätigt. Ihr Kanal war später am Gerät nicht mehr separat auslesbar. |
| [Erster privater Pixel-Abruf](PHASE_09G_RASPBERRY_PI.md#erster-privater-pixel-abruf) | „RHZ Abrufprobe“ 1.0-probe auf dem Pixel 10 Pro zeigte über Mobilfunk mit Tailscale nach genau einem manuellen Abruf „Abruf bestätigt · 1 offene Testaufgabe (Bildfrage)“. Danach wurden die Eingaben gelöscht und die App geschlossen. |
| [Netzprobe und Mehrfachabrufe](#netzprobe-und-mehrfachabrufe) | Die funktionale Leseprobe ist bestanden. Ein zusätzlicher Abruf in Test C bleibt ungeklärt. |
| Betreiber-App | Die getrennte Leseprobe verwendete nur synthetische Daten. Persönliche Anmeldung, schreibende Entscheidungen, echte Aufgaben, Dauerbetrieb und die durchgängige signierte Veröffentlichung bleiben offen. |

**Lokale Rückkehrprobe vom 30.12.2026 bestanden.** Die Prüfung mit gültiger und abgelaufener Sitzung fand im Emulator statt.

### Netzprobe und Mehrfachabrufe

**01.01.2027 · 19 von 19 Funktionsprüfungen und ein zusätzlicher normaler Kontrollabruf bestanden.** Geprüft wurde die unveränderte „RHZ Abrufprobe“ 1.0-probe auf dem Pixel 10 Pro mit synthetischen Bildfragen. Die App-Reaktionen wurden am Gerät bestätigt. Die [Serverzählung und Rückstellung](PHASE_09G_RASPBERRY_PI.md#abschluss-der-netzprobe) sind getrennt dokumentiert.

| Prüfungen | Bestätigtes Verhalten |
|---|---|
| 01–03 | 01 Abruf über Mobilfunk, 02 Flugmodus vor dem Abruf, 03 Mobilfunk wieder verfügbar |
| 04–07 | 04 fehlender Tailscale-Zugang, 05 erneute Verbindung, 06 Wechsel von Mobilfunk zu WLAN, 07 zurück zu Mobilfunk |
| 08–09 | 08 Verbindungsverlust während eines Abrufs mit erwarteter Fehlermeldung, 09 Wiederverbindung nach Abbruch |
| 10–12 | 10 falsche Vergleichszahl abgewiesen, 11 korrigierte akzeptiert, 12 abgelaufene Antwort abgewiesen |
| 13–15 | 13 unerreichbarer Server kontrolliert behandelt, 14 Eingaben gelöscht und App geschlossen, 15 ungültige Eingaben lokal abgewiesen |
| 16–19 | 16 simulierter HTTP-503-Fehler, 17 Zeitüberschreitung, 18 Erholung nach Serverfehler, 19 Kontrolle auf unbeabsichtigte Mehrfachabrufe |

Verbindungs- und Lesezeitlimit betragen je fünf Sekunden. Für die Zeitüberschreitung wurde die Serverantwort um zwölf Sekunden verzögert. Die Zeiten sind keine Messung der Netzwerklatenz. Der Bildschirminhalt blieb bei der Spiegelung durch `FLAG_SECURE` geschützt. Beim Verlassen löscht `onStop` die Eingaben, fordert den Abbruch einer laufenden Aufgabe an und verwirft verspätete Ergebnisse. Das Löschen wurde am Gerät bestätigt.

**Gezielte Gegenprobe mit Serverzähler.** 12 von 13 Prüfungen entsprachen dem Soll. Die Spalten zählen Serverabrufe, unabhängig vom Ergebnis in der App.

| Fall | Situation | Ist | Soll |
|---|---|---:|---:|
| A | Normaler Einzelabruf | 1 | 1 |
| B | Offline-Abruf | 0 | 0 |
| C | Netzrückkehr ohne vorgesehenen Tastendruck | 1 | 0 |
| D | Manueller Abruf nach Netzrückkehr | 1 | 1 |
| E | Tailscale getrennt | 0 | 0 |
| F | Tailscale wieder verbunden | 0 | 0 |
| G | Manueller Abruf nach VPN-Rückkehr | 1 | 1 |
| H | WLAN eingeschaltet | 0 | 0 |
| I | WLAN ausgeschaltet | 0 | 0 |
| J | Schneller Doppeltipp | 1 | 1 |
| K | Zeitüberschreitung | 1 | 1 |
| L | Hintergrund und Rückkehr | 0 | 0 |
| M | Leerlauf | 0 | 0 |

**Kontrollierte Wiederholung nach bestätigter Offline-Fehlermeldung.** Beide Offline-Abrufe B1 und B2 führten zu je null Serverabrufen. C1 begann 19 Sekunden nach der dokumentierten Fehlermeldung ohne zusätzliche vorgegebene Wartezeit. Nach B2 blieben auch 60 Sekunden zusätzlicher Offline-Wartezeit ohne Abruf. In C1 und C2 waren Mobilfunk und Tailscale wieder verbunden. Die Fehlermeldung blieb jeweils stehen, der Zähler blieb bei null. Nur der bewusste Kontrollabruf erreichte den Server genau einmal und bestätigte die Bildfrage.

**Bewertung.** In C sind der vorherige App-Zustand und eine mögliche Bedienung ungeklärt. Ein Zusammenhang mit der ersten allgemeinen Runde ist nicht belegt. In der geprüften App startet der Abruf per Tipp. Währenddessen ist die Taste gesperrt. Die Anwendungslogik enthält weder eine automatische Wiederholung noch einen Start bei Netzrückkehr. Wiederholungen in tieferen Schichten sind damit nicht ausgeschlossen. Ein reproduzierbarer App-Fehler ist nicht nachgewiesen. Die Ursache bleibt offen.

**Nächster lokaler Schritt nach bestätigter Sicherung.** Die Verbindung gezielt wiederherstellen, solange die erste Anfrage noch läuft. Je synthetischem Versuch Tastendruck, Start in der App, Ankunft am Testdienst und Abschluss zeitlich zuordnen. Mit der bereits bestätigten Rückkehr nach einer Fehlermeldung vergleichen. Eine noch laufende Anfrage ist eine Hypothese.

### Vor schreibenden Entscheidungen

- Eine eindeutige Vorgangskennung je bewusster Entscheidung an die exakt geprüfte Fassung binden. Abweichenden Inhalt unter derselben Kennung sperren.
- Serverseitig idempotent verarbeiten. Auch bei paralleler Zustellung oder einem Abbruch nach Speicherung darf dieselbe Entscheidung nur einmal wirken. Ergebnis und Empfangsbestätigung gemeinsam dauerhaft speichern.
- Nach Verbindungsabbruch zuerst den Status der ursprünglichen Kennung mit erneuter Berechtigungsprüfung abfragen. Die vorhandene Bestätigung zurückgeben und keine neue Entscheidung auslösen. Solange der Status unklar ist, bleibt der Vorgang offen.
- Die Änderungshistorie muss Fassung, Entscheidung und Ergebnis nachvollziehbar zuordnen. Die Wirkung bei Netzrückkehr vor Abschluss einer Anfrage gesondert prüfen. Diese Anforderungen sind für den realen Schreibweg noch offen.

### Früherer Variantenvergleich

| Kandidat | Nutzen und Voraussetzungen | Lizenz, Grenzen und offene Kosten |
|---|---|---|
| VPN bei bestehender Einrichtung | Zuerst prüfen, ob der bestehende Weg über Mobilfunk vor dem PC-Start erreichbar ist. Getrennte Gerätefreigabe, Einschränkung auf genau den HTTPS-Dienst, Widerruf und keine pauschale Heimnetzfreigabe erforderlich. | Anbieter, Modell, Lizenz und Verfügbarkeit unbekannt. Nur bei bereits abgedeckter Nutzung ohne Mehrpreis geeignet. |
| Tailscale mit privatem Serve | Gerätezulassung und eng gefasste Zugriffsregeln, nur Telefon zum Webdienst. Private Weiterleitung zu lokalem Dienst. Kein öffentliches Funnel. Unbeaufsichtigter Windows-Modus kann nach Neustart ohne Desktop arbeiten. Wenn nur der PC Endpunkt ist, bleibt der Startweg separat. | Personal laut Hersteller 0 USD ausschließlich für geeignete nichtkommerzielle Privatnutzung. Bis sechs Nutzer, drei ACL-Gruppen, unbegrenzte Nutzergeräte, zunächst 50 markierte Ressourcen. Nutzungszweck eines öffentlich angebotenen Festivalplaners vorab prüfen. Keine automatische Testphase über eigene Domain in Kauf nehmen. Externe Identitäts- und Koordinationsabhängigkeit. |
| WireGuard auf einem bereits geeigneten, getrennten Zugangspunkt | Direkter Tunnel möglich, wenn Gegenstelle und Mobilfunkpfad erreichbar sind. Geräte-Schlüssel, Routen, Filter, Widerruf, Namensauflösung, HTTPS und Erreichbarkeit selbst verantworten. Ein reiner PC-Endpunkt löst den Fernstart ebenfalls nicht. | Freie Implementierungen, Kernelteile GPLv2, andere Komponenten je nach Projekt etwa MIT, BSD, Apache oder GPL. Kein bezahlter Vermittlungsdienst im Modell. Geräteunterstützung, Anschluss, NAT, mögliche öffentliche Adresskosten und Wartung offen. |

Tailscale ohne eigene Zugriffspolitik kann alle Geräte untereinander zulassen. Explizite minimale Regeln und Negativtests sind daher Pflicht im geplanten Betrieb. Öffentlich protokollierte Zertifikate können Geräte- und Netzbezeichnungen sichtbar machen. Neutrale Namen und private Erreichbarkeit getrennt beurteilen. Keine private Ordnerinformation im Namen.

Herstellerquellen vom 17.12.2026 · [Tailscale-Tarife und Testphasen](https://tailscale.com/pricing) · [Vertragsbedingungen](https://tailscale.com/terms) · [Windows ohne Anmeldung](https://tailscale.com/docs/how-to/run-unattended) · [Serve](https://tailscale.com/docs/features/tailscale-serve) · [Zugriffsregeln](https://tailscale.com/docs/features/access-control/acls) · [Zertifikatsnamen](https://tailscale.com/docs/how-to/set-up-https-certificates) · [WireGuard und Lizenzen](https://www.wireguard.com/) · [Gegenstellen und NAT](https://www.wireguard.com/quickstart/)
## 4. Das NAS bleibt ein reines Sicherungsziel

**Ein Passwort allein genügt nicht.** Es kann den Zugang zum Ordner begrenzen. Es verhindert weder Rechte über andere Gruppen noch Löschen, Verschlüsseln oder Überschreiben mit gültigen Schreibrechten. Zwei kopierte Verzeichnisse auf einem Gerät und zwei Datenträger im selben Gehäuse sind keine unabhängigen Ausfallbereiche.

| Rolle | Zulässige Aufgabe | Ausgeschlossen |
|---|---|---|
| Smartphone und Webdienst | Freigabeauftrag an den Prüfdienst, Anzeige knapper Ergebnisse | NAS-Konto, DSM, Verwaltungsnetz, private Freigaben, Paketschlüssel |
| Separater Sicherungsprozess auf dem PC | Geprüfte verschlüsselte Generation mit Manifest in eigenem Projektordner neu anlegen, Rückleseprüfung veranlassen | Globale Freigaben, Administratorrechte, Löschen alter Generationen, Änderung des Referenzstands |
| Getrennt berechtigter Prüfer | Vom tatsächlichen Ziel neu lesen, entschlüsseln und gegen den vertrauenswürdigen Sollstand prüfen | Schreiben oder Reparieren über dieselbe Leseberechtigung |
| Unabhängige Verwaltung | Aufbewahrung, geregelte Reparatur, aktuelle Referenz und Notfallzugang schützen | Freigabe aus einem bloßen Statuswert, Schlüssel im Sicherungsordner |

**Spätere Abnahmekriterien, keine Einrichtung in diesem Auftrag**

1. Eigene Freigabe ausschließlich für das Projekt und eigenes Nicht-Admin-Konto. Keine Nutzung des persönlichen NAS-Kontos. Zugangsdaten ausschließlich für den Sicherungsprozess im geschützten Speicher des Rechners. Nur der benötigte Zugriff aus dem privaten Netz, keine öffentliche Freigabe.
2. Rechte einzeln und über sämtliche Gruppen, vererbte Ordnerrechte, erweiterte Freigaben, Anwendungsrechte und Standardgruppen bewerten. Alle anderen privaten Freigaben ausschließen. Synology weist darauf hin, dass die Vorschau erweiterte Freigaberechte nicht vollständig berücksichtigt. Später mit eigens angelegten Testobjekten Positiv- und Negativprüfungen durchführen. Auflisten, Lesen, Anlegen, Umbenennen und Löschen außerhalb des Projektbereichs müssen scheitern. Keine Sichtung privater Dateien. [Synology zu effektiven Rechten](https://kb.synology.com/en-sg/DSM/tutorial/no_access_after_granting_permission)
3. A lokal, B im vorgesehenen Projektordner. Eigene unverwechselbare Generation mit Vorgänger, Kanal, Jahr und Dateihashes. Beide neu öffnen und alle Inhalte gegen erwartetes Inventar prüfen, jeweils ohne Nutzdaten der anderen Kopie. Kein Vergleich nur mit selbst mitgelieferten Prüfsummen. Integrität und Entschlüsselbarkeit regelmäßig durch getrennten Wiederanlauf prüfen. Kein Kopieren privater Schlüssel.
4. Alte Generationen dürfen auch mit kompromittierter Schreibberechtigung nicht verändert oder über das übergeordnete Verzeichnis entfernt werden. Wirksamkeit mit Testgenerationen prüfen. Falls der vorhandene Speicher das nicht leisten kann, zusätzlich getrennt verwahrte, zeitweise offline gehaltene Generationen und eine unabhängige Aufbewahrung vorsehen. Ein offline liegender Ersatz kann bei Nichtverfügbarkeit die notwendige zweite Rückleseprüfung nicht ersetzen. Keine Annahme über DSM-Version, Dateisystem, vorhandene Dienste oder Schutzfunktionen. [CISA zur Wiederherstellbarkeit](https://www.cisa.gov/sites/default/files/publications/CISA_MS-ISAC_Ransomware%20Guide_S508C_.pdf#page=3)
5. Den zuletzt bestätigten Stand einschließlich Generation, Vorgänger und Inventar außerhalb der gemeinsamen Schreib- und Rücksetzrechte von Rechner und NAS schützen. Für C kommt ein gesondert verwahrter aktueller Nachweis in Betracht. B benötigt eine unabhängig erreichbare, kontrolliert fortschreibbare Referenz. Eine Datei auf demselben Rechner oder ein alter signierter Nachweis allein schützt nicht vor gemeinsamer Rücksetzung.

**Ausfallregeln.** Eine einzige passende Kopie erlaubt Untersuchung und kontrollierte Reparatur. Altdaten erhalten, in getrenntem Bereich neu aufbauen, beide erneut lesen und bestätigen. Fehlen beide, widersprechen sie sich ungeklärt oder fehlt die aktuelle Referenz, bleibt der Betrieb gesperrt. Kein leeres Erstprofil und keine Wahl nach höchster Nummer. Nach Verlust oder Kompromittierung des Rechners Zugang sperren, NAS-Schreibrecht und betroffene Sitzungen widerrufen, Signierung stoppen, Schlüsselrisiko untersuchen und gegebenenfalls rotieren. Nur von sauberer Umgebung aus die unabhängige Referenz und früher geschützte Kopien prüfen. Ohne zweiten verifizierten Stand keine reguläre Wiederaufnahme. Gemeinsame Standort- und Administratorrisiken bleiben offen. [Lokal abgenommene Zustandsmigration](PHASE_09G_PRIVATE_ZUSTANDSMIGRATION.md)

**Verlorenes Handy.** Von einem getrennten vertrauenswürdigen Gerät den Netzzugang des verlorenen Geräts, App-Sitzungen, Gerätedaten und betroffene Anmeldefaktoren sperren bzw. widerrufen. Unbestätigte Aufträge stoppen, Quittungen prüfen. Ein Ersatzgerät braucht eine neue vertrauenswürdige Zulassung. Das verlorene Gerät kann nicht sein eigener Wiederherstellungsweg sein. Kein Notfallzugang über das öffentliche Status-Issue.

## 5. Betriebsweisen und Kosten

| Kriterium | C auf Abruf | B während des Festivals | Kombiniert |
|---|---|---|---|
| Verfügbarkeit | Erst nach externem Start und Bereitschaft aller Dienste | PC und unabhängige Prüfstellen durchgehend erforderlich | Außerhalb C, vor Festivalbeginn geplanter Wechsel, danach zurück zu C |
| Aufwand unterwegs, geschätzt | Starten, anmelden, prüfen, Fassung bestätigen und Ergebnis kontrollieren | Nach späterer Abnahme keine Routinebestätigung für eindeutige Verschiebungen. Zweifel und Störungen bleiben persönlich. | Zusätzlicher Übergabecheck, im Festival wie B |
| Funkloch | Keine persönliche Freigabe und ggf. kein Fernstart | Eindeutige Fälle können unabhängig vom Handy weiterlaufen | Nur während des vorbereiteten B-Zeitfensters |
| Datenschutz und Risiken | Kürzere Erreichbarkeit, aber Startweg und Bereitschaft kritisch | Längere Erreichbarkeit, strengere Rechte, aktuelle Schlüssel, Zeitgeber und Not-Aus nötig | Dieselben Schutzpflichten, zusätzlich Gefahr konkurrierender Schreiber |
| Strombeispiel | 20 W zusätzlich für 4 h pro Monat | 5 W zusätzlich für vier Tage rund um die Uhr | Beide Lasten ohne zeitliche Überschneidung |
| Beispielkosten Monat / Jahr | 0,028 € / 0,336 € | 0,168 € im Festivalmonat, sonst 0 € / 0,168 € | 0,196 € im Festivalmonat, sonst 0,028 € / 0,504 € |

**Alle drei Strombeispiele verfehlen die strikte Grenze.** Frei gewählte Rechenwerte mit 0,35 €/kWh. Zusatzkosten = zusätzliche mittlere Watt × Stunden ÷ 1.000 × Preis je kWh. Kein gemessener Verbrauch. Für einen fairen Vergleich bei gleichem Mehrverbrauch kosten 5 W je Stunde 0,00175 €, 96 Stunden 0,168 €. Bereits laufende NAS- oder Netztechnik nur mit zusätzlichem Verbrauch ansetzen. Hardware, Übertragung, Mobilfunk, Sicherungen und Diensttarife mitrechnen. Nur nachgewiesen keine zusätzlichen Ausgaben erfüllen 0 €. Ohne Nachweis keine Betriebsfreigabe.

Für einen Wechsel C → B zuerst alte Aufträge abschließen, letzten vollständigen Vergleich, beide Sicherungen und Referenz abgleichen, genau einen Schreiber zulassen und Automatik befristet aktivieren. Vor Rückkehr zu C Automatik explizit sperren, laufende Aufträge klären, Rücklesen und Quittungen kontrollieren. Kein stiller Wechsel bei Störung.

**Alternative ohne eigenen Dauerrechner.** Öffentliche Standardrunner sind für projektbezogene Prüfungen ohne Rechenentgelt verfügbar. Vertrauliche Arbeitsdaten gehören dort nicht hinein. Für einen privaten Linux-x64-Standardjob mit zwei Kernen, zwei abgerechneten Minuten je Lauf und 0,006 USD pro Minute ergeben vier Viertelstundentage 384 Läufe und 4,608 USD Verbrauchswert. Mit sonst stündlichem Takt im 30-Tage-Monat sind es 1.008 Läufe und 12,096 USD, im 31-Tage-Monat 1.032 und 12,384 USD. Damit wäre der geteilte Free-Betrag von 12 USD bereits ohne Wiederholungen und Speicher überschritten. Das ist keine Rechnung für den öffentlichen Monitor. Keine Ausweichroute mit Zukauf. Vor jeder Betriebsauswahl müssen wirksame Sperren für alle abrechenbaren Leistungen einschließlich Speicher, Wiederholungen und Auslieferung nachgewiesen sein. Eine Warnung allein reicht nicht. Keine Kontoprüfung durchgeführt. [Runnerpreise](https://docs.github.com/en/billing/reference/actions-runner-pricing) · [Inklusivnutzung](https://docs.github.com/en/billing/concepts/product-billing/github-actions) · [Budgets](https://docs.github.com/en/billing/concepts/budgets-and-alerts)

## 6. Gemeinsamer Rundgang

[Neue Einzeldatei im Browser öffnen](PHASE_09G_BETREIBER_MOBIL_VORSCHAU.html). Anmeldung und zweiten Faktor nur anklicken. Keine Zugangsdaten eingeben. Der Zurücksetzen-Pfeil rechts oben startet nach Bestätigung neu. Alle Werte bleiben nur im Speicher des geöffneten Dokuments. Ein Neuladen verwirft den gesamten Stand, Abmelden allein lässt den simulierten Hintergrund bestehen. Keine echten Entscheidungen eintragen.

| Nr. | Bedienprobe | Erwartung |
|---:|---|---|
| 1 | Anmeldung und zweiter Faktor | Start zeigt aktuelle Daten bei gestörtem Zeitplan |
| 2 | Prüfen → Glutwald → Quelle ansehen | +15 Minuten bei zweimal 30 Minuten Dauer |
| 3 | Fjordfunken → Angaben bearbeiten | Jahreskonflikt prüfen, speichern und Profil bestätigen |
| 4 | Spotify-Vorschlag ablehnen | Kein Link im Paket |
| 5 | Bandbild ansehen, zurückstellen, ablehnen und Ersatz suchen | Erst Motiv B nach Sicht- und Rechteprüfung genehmigen |
| 6 | Eisenflut prüfen | Eigenständige Identität vor Zustimmung bestätigen |
| 7 | Ascheregen und Morgenrot öffnen | Quellen oder eigene Zeit mit Begründung klären. Keine direkte Freigabe bei Konflikt oder unvollständiger Running Order |
| 8 | Nach Signatur NAS-Ausfall simulieren | Sicherung und Veröffentlichung gesperrt. Nach Rückkehr beide Kopien prüfen. |
| 9 | Zurücksetzen, bei Glutwald Abbruch vormerken und Zustimmung senden | Verbindung weg, Empfang unklar |
| 10 | Verbindung und Status prüfen | Eine bestätigte Zustimmung sichtbar, noch kein veröffentlichtes Paket |
| 11 | Nach dem Abschluss doppelte Übermittlung testen | Verlauf und Generation bleiben unverändert |
| 12 | In neuer Probe auf der Bestätigungsseite Quelle ändern | Alte Zustimmung blockiert, erneute Prüfung nötig |
| 13 | Erneut prüfen, zustimmen, signieren, beide Kopien rücklesen, Abschluss bestätigen | Testangebot einmal veröffentlicht und kontrolliert. Übernahme beim Nutzer offen. |
| 14 | System → Abmelden | Zugang wieder gesperrt |

Die Nummern benennen getrennte Proben. Für einen durchgängigen Weg 9 → 10 → 13 → 11 spielen. Die acht Fälle sind voneinander unabhängige Übungspakete. Im echten Monitor verhindert jede Sperre die Freigabe des gesamten betroffenen Pakets. Über „System“ zusätzlich drei Stunden Ausfall, GitHub- und Quellenfehler, verlorenes Gerät und fehlende Referenz erproben. Erfolgreiches Reparieren, erneute Anmeldung, Signatur, Kontrollabruf und Sperrung sind nur simulierte Zustandswechsel. Fehlerschalter zurückstellen ersetzt keine technische Entstörung.

## 7. Prüfnachweis und offene Abnahme

Lokale Prüfung am 17.12.2026 mit vorhandenem Python 3.12.14 und Edge im isolierten Browserprofil. [Automatisierter Test](../scripts/tests/test_operator_preview.py) mit temporärer Seite, deaktivierter Hintergrundvernetzung und blockierter Namensauflösung. Die Seite bindet Grafik, Stil und Logik lokal ein. Der Test prüft die Inhaltsrichtlinie, fehlende externe Einbindungen und Ressourceneinträge, überstehende Elemente, Mindesthöhe der sichtbaren Schaltflächen, Navigation und Zustandswechsel einschließlich Sperren. Kein echter VPN-, NAS-, Anmelde-, Mobilfunk- oder Geräteversuch.

| Breite in CSS-Pixeln | Bedienabläufe 1–14, Reset und zusätzliche Ausfälle | Horizontale Überläufe im Test | Externe Seitenressourcen |
|---:|---|---:|---:|
| 320 | bestanden | 0 | 0 |
| 360 | bestanden | 0 | 0 |
| 390 | bestanden | 0 | 0 |
| 412 | bestanden | 0 | 0 |
| 430 | bestanden | 0 | 0 |
| 768 | bestanden | 0 | 0 |
| 960 | bestanden | 0 | 0 |
| 1440 | bestanden | 0 | 0 |

Die 451 bisherigen Python-Tests bestanden in einer eigenen isolierten Kopie des Ausgangsstands in 495,713 s (496,797 s mit Prozessstart). Kein Fehler und keine Auslassung. Der neue Test lief gesondert auf dem Entwurf, zuerst in 28,324 s und nach Erweiterung um die lange Ausfallprobe und die erneute Abschlussprüfung in 24,704 s. Die gemeinsame Kontrolle der Gestaltung, Lesbarkeit und echten Touch-Bedienung bleibt offen. Der 390-Pixel-Sichtvergleich zeigte im ersten Durchlauf Anmeldung, Start und Zeitdetail. Das sind Browseransichten, keine echten Geräte. Die bisherigen JVM- und HTTP-Ergebnisse stammen aus der vorherigen Abnahme. Lokale Belege unter `build/phase09g/mobil-20261217-081636/`. Es wurden keine Workflows ausgeführt.

**Gemeinsame Sichtung vor jeder Umsetzung**

- Findet der Inhaber auch bei wenig Zeit und nach einem Funkloch den letzten bestätigten Stand, die dringenden Fälle und den Unterschied zwischen Quittung und Veröffentlichung?
- Sind die Schritte für neue Bands, Bildrechte, Ersatz, erneute Prüfung und Sperren verständlich und mit einer Hand bedienbar? Die vier öffentlichen Texte und der [bisherige Entwurf](PHASE_09G_FREIGABEVORSCHAU.html) bleiben redaktionell offen.
- Für den Pi ist der private Netzweg gewählt. App-Anmeldung, Betriebsmodus, unabhängige Referenz, Strommehrverbrauch, Zugriffsgrenzen und Sicherungen bleiben gesondert nachzuweisen. Kein Pilot ohne gesonderte Freigabe. Phase 09G bleibt offen.
