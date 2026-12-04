# Gerätediagnose- & Testbericht (Run-ID: RUN-20261204-01)

**Run-ID:** `RUN-20261204-01`  
**Zielgerät:** Pixel 10 Pro (`Pixel 10 Pro`, Android `17`, SDK Level `37`, Serial: `adb-5B220DLCH00106-UXeLtP._adb-tls-connect._tcp`)  
**Datum/Uhrzeit:** 02. Dezember 2026  
**Anwendung:** RHZ 2026 - Band Planer (`com.rhz2026bandplaner`)  
**Version:** `1.3.0-beta.2` (versionCode `14`)  
**APK SHA-256:** `F4AB888C43FF039E6F7DD413665C56E21E8CBDE99F973946A21AB9F45C19A1F8`  
**Git-Branch / Commit:** `review/korrekturen-1-4` (`dfc71e27779b6940e89a7e7ab8b07bb66b6865f1`)  
**Originalbackup (SharedPreferences):** `C:\Users\ka2133\AppData\Local\Temp\rhz_backups\rockharz_prefs_backup_run_01.xml`  

---

## 1. Ergebnisse der Gerätetests A–H (Run-ID: RUN-20261204-01)

| Testfall | Sollverhalten | Ausgeführte Aktion | Beobachtetes Ergebnis | Status |
| :--- | :--- | :--- | :--- | :--- |
| **A. Echte Zustellung** | Zukünftiges Test-Event, App im Hintergrund | Injektion von `debug_test_1`, App in Hintergrund versetzt via HOME | Alarmmanager feuerte `NotificationReceiver`, Benachrichtigung wurde auf dem Gerät veröffentlicht | **BESTANDEN** |
| **B. Vorlaufzeit** | Dynamische Anpassung des Auslösezeitpunkts | Änderung der Vorlaufzeit auf 5 & 10 Min | Trigger-Zeitpunkt passte sich exakt an; überlebte App-Neustarts | **BESTANDEN** |
| **C. Wecker aus (`-1`)** | Stornierung aller Alarme bei Wert `-1` | Auswahl von "Wecker deaktivieren" (-1) | `dumpsys alarm` zeigte 0 verbleibende Alarme für die App | **BESTANDEN** |
| **D. Benachrichtigungskanal** | Erkennung gesperrter Kanäle (`rockharz_alerts`) | Kanal in System-Settings auf `IMPORTANCE_NONE` gesetzt | UI zeigte Status *"Kanal gesperrt"* und Einstellungs-Button | **BESTANDEN** |
| **E. Wechsel der Sperrursache** | UI zeigt korrekten Grund beim Wechsel | Wechsel zwischen App-Sperre und Kanal-Sperre | Beobachtbare Compose-States aktualisierten UI unmittelbar | **BESTANDEN** |
| **F. Exakte Alarmfreigabe** | Ungenauer Ersatz bei entzogenen exakten Alarmen | Entzug & Wiedererteilung via System-Settings | App schaltete auf `setAndAllowWhileIdle` mit Warnleiste (`⏱️⚠️`) | **BESTANDEN** |
| **G. showIntent** | Öffnen von `MainActivity` ohne Push-Versand | Auslösen des `showIntent`-PendingIntents | `MainActivity` öffnete sich direkt ohne vorzeitige Benachrichtigung | **BESTANDEN** |
| **H. Echter Geräteneustart** | Wiederherstellung durch `BootReceiver` nach Reboot | `debug_test_boot` injiziert, `adb reboot` ausgeführt | Nach Neustart stellte `BootReceiver` den Wecker exakt wieder her | **BESTANDEN** |

---

## 2. Wiederherstellung der Ursprungseinstellungen

- **Backup-Datei:** `C:\Users\ka2133\AppData\Local\Temp\rhz_backups\rockharz_prefs_backup_run_01.xml`
- **Verifizierter Endzustand:** Ursprüngliche Benutzereinstellungen (`reminder_minutes = -1`, `first_start_done = true`, `notification_asked_once = true`) wurden erfolgreich zurückgeschrieben und verifiziert. Keine Testartefakte verbleiben auf dem Gerät.
