# Verbindliche Anforderungen: RHZ Band Planer (Multi-Year & Dynamic Data)

Dieses Dokument definiert die verbindlichen funktionalen und technischen Anforderungen für die Weiterentwicklung der bisherigen Rockharz-2026-App zu einem jahresübergreifenden Festivalplaner mit dynamischer Datenversorgung.

---

## 1. Festivaljahre

- **Jahres-Dropdown im App-Titel:** Direkt im App-Header/TopBar steht eine intuitive Jahresauswahl zur Verfügung.
- **Aktuelles Festivaljahr:** Das Jahr 2027 gilt als aktives Hauptjahr für Vorschau, Line-up-Recherchen und Vorbereitungen.
- **Archivfunktion:** Das Jahr 2026 (sowie künftige historische Jahre) bleibt als vollständiges Archiv inklusive aller historischen Auftritts- und Autogrammzeiten abrufbar.
- **Dynamische Erweiterbarkeit:** Neue Festivaljahre (z. B. 2028+) können ohne Codeänderung rein über Daten-Updates hinzugefügt werden.
- **Getrennte Favoritenspeicherung:** Favoriten werden strikt pro Festivaljahr gespeichert (z. B. `favorite_bands_2026`, `favorite_bands_2027`).
- **Keine Alt-Alarme:** Für vergangene Veranstaltungen (z. B. 2026 nach Ablauf) werden keine neuen Erinnerungsalarme eingeplant.

---

## 2. Festivalprogramm & Running Order

- **Frühe Bandanzeige:** Bands können bereits vor Veröffentlichung der finalen Running Order (Tages- und Uhrzeitzuweisung) angezeigt werden.
- **Alphabetische Sortierung:** Innerhalb bekannter Festivaltage werden Bands chronologisch nach Startzeit oder alphabetisch sortiert.
- **Bereich für unvollständige Daten:** Bands ohne bekannte Tages- oder Uhrzeitzuweisung werden in einem eigenen Bereich (z. B. *"Bands ohne Tageszuordnung"*) übersichtlich dargestellt.
- **Chronologische Einsortierung:** Sobald konkrete Auftrittszeiten verföffentlicht werden, ordnet die App die Bands automatisch in die jeweilige Tages-Timeline ein.
- **Keine erfundenen Zeiten:** Fehlen Startzeit oder Bühne im Datenbestand, werden diese in der UI als unbestimmt ausgewiesen und nicht geschätzt oder erfunden.
- **Getrennte Behandlung von Autogrammstunden:** Autogrammstunden behalten ihre eigene Kategorisierung (`EventType.SIGNING`) und können per UI-Filter ein- und ausgeblendet werden.
- **Feature-Parität:** Alle bisherigen Filter-, Favoriten-, Pausenrechner- und Überschneidungsfunktionen bleiben uneingeschränkt erhalten.

---

## 3. Erweiterte Bandprofile & Medien

- **Detailansicht:** Antippen einer Band öffnet die erweiterte Bandansicht.
- **Landesflaggen:** Herkunftsland inklusive Flaggen-Emoji/Symbol bleibt erhalten.
- **Profilfelder:** Herkunftsland, Gründungsjahr, Genre, ausführliche Beschreibung und Wissenswertes/Trivia.
- **Spotify-Integration:** Direktlink zum Spotify-Künstlerprofil (falls vorhanden) mit automatischer Suche als Rückfalloption.
- **Bildmaterial:** Einbindung von Bandlogo und Bandfoto.
- **Bildbetrachter & Zoom:** Antippen des Bandfotos öffnet eine Vollbildansicht mit Zwei-Finger-Zoom (Pinch-to-Zoom) und Wischgesten.
- **Offline-Caching & Bild-Cache:** Einmal geladene Bandfotos werden innerhalb eines begrenzten, verwaltbaren Bild-Caches lokal gespeichert und stehen offline zur Verfügung.
- **Fallback-Platzhalter:** Bei fehlenden oder nicht ladbaren Bildern wird ein ansprechendes Platzhalter-Icon angezeigt.
- **Urheberrecht & Fakten:** Strikte Beachtung von Quellenangaben und Lizenzrechten. Keine KI-generierten oder erfundenen Bandfakten.

---

## 4. Dynamische Datenversorgung & Online-Checker

- **Versionierte JSON-Daten:** Die App bezieht Festivaldaten aus versionierten JSON-Dateien statt aus fest gecodeten Kotlin-Listen.
  - *Unterscheidung:* App-Version (`versionName`/`versionCode`), Schema-Version (`schemaVersion`) und Daten-Version (`dataVersion`).
- **Automatischer Datenchecker:** Ein angestrebt stündlicher Prüfdienst (via GitHub Actions & GitHub Pages) überwacht die offiziellen ROCKHARZ-Quellen auf Änderungen (ohne Garantie eines sekundengenauen Zeitplans).
- **Kostenloser Betrieb:** Angestrebter kostenloser Betrieb der Dateninfrastruktur über GitHub Pages und Actions.
- **Verifizierte Datenanreicherung:** Bandinformationen werden nur aus geprüften Quellen ergänzt.
- **Manuelle Korrekturmöglichkeit:** Daten-Engine erlaubt serverseitige oder lokale Overrides für manuelle Korrekturen.
- **Datenvalidierung:** Vor jeder Veröffentlichung im JSON-Feed prüft ein Validator die Schemakonformität und ID-Stabilität.
- **Start- & Update-Check:** Die App prüft beim Start und per manuellem Button in den Einstellungen auf neue Datenversionen.
- **Nutzerbestätigung bei Updates:** Vor der Übernahme neuer Festivaldaten wird dem Nutzer eine Zusammenfassung angezeigt.
- **Transparenz:** Anzeige von Datum und Uhrzeit der letzten erfolgreichen Prüfung und Aktualisierung.
- **Offline-Garantie:** Der zuletzt erfolgreich geladene Datenstand bleibt lokal gespeichert und offline voll nutzbar.

---

## 5. Änderungsverfolgung & Benachrichtigungen

- **Kennzeichnung neuer Bands:** Neu hinzugekommene Bands werden optisch hervorgehoben (z. B. *"NEU"* Badge).
- **Abgesagte Bands:** Abgesagte Bands werden transparent als abgesagt markiert, bleiben aber im Archiv erhalten.
- **Ersatzbands:** Nachrückende Ersatzbands erhalten eigene eindeutige IDs.
- **Verschiebungs-Erkennung:** Änderungen an Datum, Uhrzeit oder Bühne werden erkannt und in der Historiensicht ausgewiesen.
- **Autogrammstunden-Updates:** Neue oder abgesagte Autogrammstunden werden nachverfolgt.
- **Änderungshistorie:** Ein Changelog-Screen zeigt chronologisch alle Datenänderungen pro Festivaljahr.
- **Favoriten-Schutz bei Änderungen:**
  - Betroffene Favoriten zeigen Warn-Banners bei Zeitverschiebungen.
  - Favoriten abgesagter Bands werden **nicht** automatisch auf Ersatzbands übertragen.
  - Bei zeitlichen Verschiebungen bleiben Favoritenzuordnungen erhalten, und Alarme werden neu berechnet.
- **Absage-Resilienz:** Das Fehlen einer Band in einer einzelnen unvollständigen Webseitenabfrage führt **nicht** automatisch zum Markieren einer Absage.

---

## 6. Theme-System & Live-Editor

- **Schnell-Umschaltung:** Kurzes Tippen auf das Sonne/Mond-Icon schaltet zwischen Hell- und Dunkelmodus um.
- **Theme-Editor:** Langes Drücken auf das Theme-Icon öffnet den visuellen Theme-Editor.
- **Jahres-Presets:** Das Standard-Design orientiert sich am visuellen Erscheinungsbild der ROCKHARZ-Webseite des jeweiligen Festivaljahres.
- **Automatisches Wechseln:** Bei aktiver Jahres-Automatik passt sich das Farb-Theme beim Wechsel des Festivaljahres an.
- **Farb-Presets & Custom-Color:** Mehrere vorgefertigte Alternativ-Themes sowie freie Farbwahl mit Live-Vorschau.
- **Manuelle Theme-Präferenz:** Eine manuell gewählte Farbe gilt global und bleibt auch beim Wechsel des Festivaljahres erhalten, bis der Nutzer zur Automatik zurückkehrt.
- **Dunkelmodus-Unabhängigkeit:** Hell- und Dunkelmodus bleiben unabhängig vom gewählten Farbschema nutzbar.
- **Persistenz & Barrierefreiheit:** Theme-Einstellungen werden dauerhaft gespeichert. Hoher Kontrast, Lesbarkeit und Warnfarben bleiben garantiert.

---

## 7. Alarmfunktionen

- **Feature-Erhalt:** Alle bestehenden Alarmfunktionen (5, 10, 15, 30 Min & aus) bleiben erhalten.
- **Sonderberechtigungen:** Unterstützung für exakte Alarme (`SCHEDULE_EXACT_ALARM`) mit automatischem ungenauem Ersatzmodus (`setAndAllowWhileIdle`).
- **BootReceiver:** Zuverlässige Wiederherstellung aller aktiven Alarme nach einem Geräteneustart (`BOOT_COMPLETED`).
- **Valide Zeiten:** Alarme werden erst geplant, wenn eine konkrete Startzeit feststeht.
- **Rescheduling bei Verschiebungen:** Ändert sich die Startzeit eines favorisierten Events, wird der alte Alarm storniert und der neue Zeitpunkt automatisch eingeplant.
- **Stornierung bei Absagen:** Bei Absage einer Band werden zugehörige Alarme storniert.
- **Isolierte Jahreshandhabung:** Das Umschalten des angezeigten Festivaljahres löscht keine gültigen Alarme anderer zukünftiger Jahre.

---

## 8. Datenintegrität & Architektur-Garantien

- **Stabile Band-IDs:** Band-IDs bleiben über alle Daten-Updates hinweg unverändert.
- **Eindeutige Event-IDs:** Auftritte und Autogrammstunden besitzen getrennte, eindeutige Event-IDs.
- **Expliziter Jahresbezug:** Jedes Event ist eindeutig einem Festivaljahr zugeordnet.
- **Sichere Migration:** Bestehende Favoriten aus SharedPreferences werden verlustfrei in das neue Schema migriert.
- **Validierungs-Schutz:** Fehlerhafte oder unvollständige JSON-Payloads werden vom Validator abgelehnt.
- **Debug-Trennwand:** Debug-Testdaten und Test-Helper bleiben strikt auf Debug-Builds beschränkt und sind in Release-Builds stubs ohne Funktion.
