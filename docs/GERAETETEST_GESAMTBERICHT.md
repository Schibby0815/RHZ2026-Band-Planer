# Abschließender Gerätetestbericht: RHZ2026-Band-Planer

**Zielgerät:** Pixel 10 Pro (`Pixel 10 Pro`, Android `17`, SDK Level `37`)  
**Anwendung:** RHZ 2026 - Band Planer (`com.rhz2026bandplaner`)  
**Version:** `1.3.0-beta.2` (versionCode `14`)  
**Git-Branch / Commit:** `review/korrekturen-1-4` (`3041cfbec85be8b37060e87f35475a5fa43e307f`)  
**Testzeitraum:** Dezember 2026  

---

## 1. Übersicht der Gerätetests A–H (Gesamtergebnis)

| Testfall | Beschreibung / Ziel | Nachweisart | Ergebnis |
| :--- | :--- | :--- | :--- |
| **A. Echte Zustellung** | Zukünftiges Test-Event, App im Hintergrund, Push-Zustellung. | Manuelle Nutzerbestätigung (Screenshot der Benachrichtigung um 11:21 Uhr) & System-Log. | **BESTANDEN** |
| **B. Vorlaufzeit** | Dynamische Anpassung des Alarms bei Vorlaufzeit-Änderung (5 Min ⇄ 10 Min) & Neustart-Persistenz. | App-Bedienung & `dumpsys alarm` (exakte `origWhen`-Verschiebung um -300.000 ms ohne Duplikate). | **BESTANDEN** |
| **C. Wecker aus (`-1`)** | Stornierung aller Alarme bei Einstellung `-1` sowie Persistenz nach Neustart/Rechten. | App-Bedienung („Wecker deaktivieren“) & `dumpsys alarm` (0 aktive Alarme, `reminder_minutes = -1`). | **BESTANDEN** |
| **D. Benachrichtigungskanal** | Kanalsperre (`rockharz_alerts`), UI-Warnbanner, direkter Einstellungslink („Freigeben“), Freigabe & UI-Bereinigung. | Manuelle Nutzerbestätigung per Screenshot & UI-Dump-Inspektion. | **BESTANDEN** |
| **E. Wechsel der Sperrursache** | UI-Wechsel zwischen globaler Benachrichtigungssperre und Kanalsperre. | Beobachtbare Compose-States (`appNotificationsGranted`, `notificationChannelBlocked`) & UI-Inspektion. | **BESTANDEN** |
| **F. Exakte Alarmfreigabe** | Inexakter Ersatzalarm bei entzogenen exakten Alarmen (`exact_alarm_permission_revoked`) sowie automatische exakte Wiederplanung bei Neugenehmigung. | System-Settings, `appops` & `dumpsys alarm` (`window=0`, `AlarmClock`, `showIntent`). | **BESTANDEN** |
| **G. showIntent** | Öffnen der App über die System-Wecker-Kachel ohne vorzeitigen Push-Versand. | Manuelle Nutzerbestätigung (Wecker-Kachel öffnet `MainActivity` ohne Push). | **BESTANDEN** |
| **H. Echter Geräteneustart** | Automatisierte Wiederherstellung des exakten Alarms durch `BootReceiver` nach echtem Reboot ohne App-Öffnung. | Echter Geräteneustart am 07.12.2026, Boot-ID/Uptime-Vergleich & `dumpsys alarm` (exakter Alarm vor App-Start wiederhergestellt). | **BESTANDEN** |

---

## 2. Detaillierte Nachweise nach Testkategorien

### **Automatisierte Nachweise (Unit-Tests)**
- **Test-Suite:** `AlarmSchedulerTest` (15 Tests) + `ExampleUnitTest` (1 Test).
- **Ergebnis:** 16 von 16 Unit-Tests bestanden (`./gradlew testDebugUnitTest`).
- **Abgedeckte Aspekte:** Zeitzonenunabhängigkeit (5 Weltregionen), Vorlaufzeit-Berechnung, Berechtigungs- und Kanalfilter, Textformatierung bei verspäteter Zustellung (Vor Beginn, Während Auftritt, Nach Ende).

### **Manuelle Nutzerbestätigungen (UI & System)**
- **Test A:** Die Testbenachrichtigung *„RHZ TEST F RUN-06 spielt um 11:13 Uhr auf der Debug Stage!“* wurde vom Nutzer um 11:21 Uhr visuell bestätigt.
- **Test D & E:** Kanalsperre und globale Sperre wurden im System und in der App-UI (TopBar-Icon `🔔🚫`, Warnbanner mit Button *"Freigeben"*, Direktlink zu Kanal-Einstellungen) verifiziert.
- **Test G:** Antippen der System-Wecker-Kachel öffnete direkt die `MainActivity` ohne Push-Auslösung.

### **Verifizierte System- & Alarm-Manager-Zustände**
- **Test B & C:** Vorlaufzeitwechsel (5 min ⇄ 10 min) und Deaktivierung (`-1`) wurden im Android `AlarmManager` über `dumpsys alarm` punktgenau nachgewiesen.
- **Test F & H:** Nach Entzug der Sonderberechtigung sprang der Alarm auf ein inexaktes Fenster (`window=+1h0m0s0ms`). Nach Neugenehmigung sowie nach dem echten Geräteneustart am 07.12.2026 stellte `BootReceiver` den exakten Alarm (`window=0`, `AlarmClock`, `showIntent`) vollautomatisch **vor jedem App-Start** wieder her.

---

## 3. Bereinigung & Wiederherstellung
- Alle Test-Events (`debug_test_run_06`), Test-Favoriten und Debug-Preferences wurden vollständig von den Geräten entfernt.
- Die ursprünglichen Benutzereinstellungen (`reminder_minutes = -1`) und der ursprüngliche Berechtigungszustand (`POST_NOTIFICATIONS = false`) wurden aus dem gültigen Backup (`rockharz_prefs_backup_run_06.xml`) wiederhergestellt und verifiziert.
