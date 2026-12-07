# Abschließender Gerätetestbericht: RHZ2026-Band-Planer

**Zielgerät:** Pixel 10 Pro (`Pixel 10 Pro`, Android `17`, SDK Level `37`, Serial: `PIXEL_TEST_DEVICE_ID`)  
**Anwendung:** RHZ 2026 - Band Planer (`com.rhz2026bandplaner`)  
**Version:** `1.3.0-beta.2` (versionCode `14`)  
**Git-Branch / Commit:** `review/korrekturen-1-4` (`b779d4626f5890a6028b2edd01a99874ac0af913`)  
**Testzeitraum:** Dezember 2026  

---

## 1. Übersicht der Gerätetests A–H (Gesamtergebnis & Nachweise)

| Testfall | Beschreibung / Ziel | Nachweisart | Ergebnis |
| :--- | :--- | :--- | :--- |
| **A. Echte Zustellung** | Zukünftiges Test-Event, App im Hintergrund, Push-Zustellung (Run-02). | Manuelle Nutzerbestätigung (Screenshot der Benachrichtigung um 11:21 Uhr). | **BESTANDEN** |
| **B. Vorlaufzeit** | Dynamische Anpassung des Alarms bei Vorlaufzeit-Änderung (5 Min ⇄ 10 Min) & Neustart-Persistenz (Run-03). | App-Bedienung & `dumpsys alarm` (exakte `origWhen`-Verschiebung um -300.000 ms ohne Duplikate). | **BESTANDEN** |
| **C. Wecker aus (`-1`)** | Stornierung aller Alarme bei Einstellung `-1` sowie Persistenz nach Neustart/Rechten (Run-04). | App-Bedienung („Wecker deaktivieren“) & `dumpsys alarm` (0 aktive Alarme, `reminder_minutes = -1`). | **BESTANDEN** |
| **D. Benachrichtigungskanal** | Kanalsperre (`rockharz_alerts`), UI-Warnbanner, direkter Einstellungslink („Freigeben“), Freigabe & UI-Bereinigung (Run-05). | Manuelle Nutzerbestätigung & UI-Dump-Inspektion. | **BESTANDEN** |
| **E. Wechsel der Sperrursache** | UI-Wechsel zwischen globaler Benachrichtigungssperre und Kanalsperre. | Beobachtbare Compose-States (`appNotificationsGranted`, `notificationChannelBlocked`) & UI-Inspektion. | **BESTANDEN** |
| **F. Exakte Alarmfreigabe** | Inexakter Ersatzalarm bei entzogenen exakten Alarmen (`exact_alarm_permission_revoked`) sowie automatische exakte Wiederplanung bei Neugenehmigung. | System-Settings, `appops` & `dumpsys alarm` (`window=0`, `AlarmClock`, `showIntent`). | **BESTANDEN** |
| **G. showIntent** | Öffnen der App über die System-Wecker-Kachel ohne vorzeitigen Push-Versand. | Manuelle Nutzerbestätigung (Wecker-Kachel öffnet `MainActivity` ohne Push). | **BESTANDEN** |
| **H. Echter Geräteneustart** | Automatisierte Wiederherstellung des exakten Alarms durch `BootReceiver` nach echtem Reboot ohne App-Öffnung (inkl. Zustellungsnachweis für RUN-06). | Echter Geräteneustart am 07.12.2026, Boot-ID/Uptime-Vergleich & `dumpsys alarm` (exakter Alarm vor App-Start wiederhergestellt) + Nutzerbestätigung der Zustellung. | **BESTANDEN** |

---

## 2. Tatsächlich durchgeführte Bereinigung von RUN-06 & Nachbereitung

- **Bereinigung der Testdaten:** Die Bereinigung entfernte die Testdaten (`rockharz_debug_prefs.xml` gelöscht, Testfavorit `debug_test_run_06` entfernt).
- **Hintergrundbefehl `cmd notification cancel`:** Schlug mit *„Unknown command: cancel“* fehl, wurde jedoch durch den produktiven App-Zustand sowie das Fehlen aktiver Benachrichtigungen im Notification-Manager kompensiert.
- **Notification-Dump:** Der nachfolgende Notification-Dump zeigte keine aktive Testbenachrichtigung; lediglich ein historischer Eintrag verblieb im `mArchive`.
- **Wiederherstellung von `reminder_minutes`:** Im letzten Bereinigungslauf war der Wert fälschlicherweise auf `-1` gesetzt worden. Der ursprüngliche Wert `5` wurde nun erfolgreich wiederhergestellt und verifiziert.
- **Aktueller Gerätezustand (nach Korrektur):**
  - `rockharz_prefs.xml`: `reminder_minutes = 5`, `first_start_done = true`, `notification_asked_once = true` (keine Testfavoriten).
  - `rockharz_debug_prefs.xml`: Nicht vorhanden.
  - Aktive Alarme: Keine (`0` aktive Alarme im `AlarmManager`).
  - Aktive Benachrichtigungen: Keine (`0` aktive Benachrichtigungen in der Liste).
  - Android-Berechtigungen (lesend geprüft): `POST_NOTIFICATIONS` = granted=true, `SCHEDULE_EXACT_ALARM` = granted=false (`USER_SET`), `RECEIVE_BOOT_COMPLETED` = granted=true.

---

## 3. Historische Referenzen
- Historische Testberichte (Run-01 bis Run-05) verbleiben im Archiv unter `docs/`.
