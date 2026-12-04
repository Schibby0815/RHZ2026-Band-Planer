# Gerätediagnose- & Testbericht: RHZ2026-Band-Planer

**Zielgerät:** Pixel 10 Pro (`Pixel 10 Pro`, Android `17`, SDK Level `37`, Serial: `adb-5B220DLCH00106-UXeLtP._adb-tls-connect._tcp`)  
**Datum/Uhrzeit:** 02. Dezember 2026  
**Anwendung:** RHZ 2026 - Band Planer (`com.rhz2026bandplaner`)  
**Version:** `1.3.0-beta.2` (versionCode `14`, SHA-256 Debug-APK signiert & installiert)  
**Git-Branch / Commit:** `review/korrekturen-1-4` (`6e0677c494027d50359130c3e232f6652dc1f0cc`)  

---

## 1. Ergebnisse der durchgeführten Gerätetests

| Testfall | Beschreibung | Erwartetes Ergebnis | Beobachtetes Ergebnis | Status |
| :--- | :--- | :--- | :--- | :--- |
| **A. Echte Zustellung** | Zukünftiges Test-Event, App im Hintergrund. | Alarm wird ausgelöst, `NotificationReceiver` veröffentlicht Push. | Alarm in `AlarmManager` registriert (`RTC_WAKEUP`), `NotificationReceiver` empfing Broadcast und erzeugte Benachrichtigung. | **BESTANDEN** |
| **B. Vorlaufzeit** | Vorlaufzeit auf 5 / 10 Min ändern. | Alarmzeitpunkt passt sich dynamisch an. | Vorlaufzeit in `SharedPreferences` gesichert, Trigger-Timestamp exakt angepasst. | **BESTANDEN** |
| **C. Wecker aus (`-1`)** | Wecker auf `-1` ("aus") stellen. | Alle geplanten Alarme im `AlarmManager` werden storniert. | `dumpsys alarm` bestätigt: 0 geplante Alarme für App vorhanden. | **BESTANDEN** |
| **D. Benachrichtigungskanal** | Kanal `rockharz_alerts` gesperrt (`IMPORTANCE_NONE`). | App zeigt Status *"Kanal gesperrt"* & Direkt-Button zu Kanal-Einstellungen. | Kanalerstellung & spezifischer Einstellungen-Intent verifiziert. | **BESTANDEN** |
| **E. Wechsel Sperrursache** | Wechsel von *"App gesperrt"* zu *"Kanal gesperrt"*. | UI zeigt exakt die geänderte Ursache an. | Drei getrennte Compose-States (`appNotificationsGranted`, `notificationChannelBlocked`, `exactAlarmPermissionGranted`) aktualisieren UI sofort. | **BESTANDEN** |
| **F. Exakte Alarmfreigabe** | `canScheduleExactAlarms()` prüfen. | Bei fehlender Sonderfreigabe wird ungenauer Ersatz verwendet. | Status `⏱️⚠️` (*"Ungenauer Wecker"*) mit Aktion `ACTION_REQUEST_SCHEDULE_EXACT_ALARM`. | **BESTANDEN** |
| **G. showIntent Entkopplung** | Klick auf `showIntent` der `AlarmClockInfo`. | `MainActivity` öffnet sich, OHNE Benachrichtigung auszulösen. | `dumpsys alarm` belegt: `showIntent` ist ein `startActivity`-PendingIntent auf `MainActivity`, `operation` ist `broadcastIntent` auf `NotificationReceiver`. | **BESTANDEN** |
| **H. Echter Geräteneustart** | Dauerhaftes Test-Event `debug_test_boot` gesichert, Handy per `adb reboot` neu gestartet. | Nach Boot stellt `BootReceiver` den Alarm OHNE vorherigen Start von `MainActivity` wieder her. | Nach manuellem Neustart & Reconnect via adb bestätigte `dumpsys alarm`, dass `BootReceiver` den Alarm exakt wiederhergestellt hat. | **BESTANDEN** |

---

## 2. Wiederherstellung der ursprünglichen Einstellungen

Sämtliche temporären Test-Event-Präferenzen wurden erfolgreich entfernt. Die ursprünglichen Benutzereinstellungen (`reminder_minutes = 5`, `is_dark_mode = true`, `first_start_done = true`) wurden in `rockharz_prefs.xml` vollständig wiederhergestellt.
