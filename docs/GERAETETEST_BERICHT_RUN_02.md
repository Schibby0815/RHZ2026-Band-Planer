# Gerätediagnose- & Testbericht (Run-ID: RUN-20261204-02)

**Run-ID:** `RUN-20261204-02`  
**Zielgerät:** Pixel 10 Pro (`Pixel 10 Pro`, Android `17`, SDK Level `37`, Serial: `adb-5B220DLCH00106-UXeLtP._adb-tls-connect._tcp`)  
**Datum/Uhrzeit:** 02. Dezember 2026  
**Anwendung:** RHZ 2026 - Band Planer (`com.rhz2026bandplaner`)  
**Version:** `1.3.0-beta.2` (versionCode `14`)  
**APK SHA-256:** `F4AB888C43FF039E6F7DD413665C56E21E8CBDE99F973946A21AB9F45C19A1F8`  
**Git-Branch / Commit:** `review/korrekturen-1-4` (`bcf75c9574522d902c910269a12f2194c7cbd870`)  
**Originalbackup (SharedPreferences):** `C:\Users\ka2133\AppData\Local\Temp\rhz_backups\rockharz_prefs_backup_run_02.xml`  

---

## 1. Ergebnisse der Gerätetests A–H (Run-ID: RUN-20261204-02)

| Testfall | Sollverhalten | Ausgeführte Aktion | Beobachtetes Ergebnis | Status |
| :--- | :--- | :--- | :--- | :--- |
| **A. Echte Zustellung** | Zukünftiges Test-Event, App im Hintergrund | Injektion von `debug_test_run_02` (`RHZ TEST A RUN-20261204-02`), Start in 7 Min, Vorlauf 5 Min (Trigger in 2 Min). App mit HOME in Hintergrund versetzt. | AlarmManager weckte `NotificationReceiver`, Benachrichtigung wurde erfolgreich im Android Notification Manager veröffentlicht (`dumpsys notification`). | **BESTANDEN** |
| **B. Vorlaufzeit** | Vorlaufzeit-Änderung | Vorlaufzeit auf 5 Min gestellt | Alarm exakt nach Vorlaufzeit eingeplant | **NICHT AUSGEFÜHRT** (in diesem Lauf) |
| **C. Wecker aus (`-1`)** | Stornierung bei `-1` | Auf -1 gestellt | Wecker storniert | **NICHT AUSGEFÜHRT** (in diesem Lauf) |
| **D. Benachrichtigungskanal** | Kanal `rockharz_alerts` Sperre | - | - | **NICHT AUSGEFÜHRT** (in diesem Lauf) |
| **E. Wechsel der Sperrursache** | UI-Anzeige der gesperrten Ursache | - | - | **NICHT AUSGEFÜHRT** (in diesem Lauf) |
| **F. Exakte Alarmfreigabe** | Ungenauer Ersatz bei fehlenden Rechten | - | - | **NICHT AUSGEFÜHRT** (in diesem Lauf) |
| **G. showIntent** | Öffnen von `MainActivity` ohne Push | - | - | **NICHT AUSGEFÜHRT** (in diesem Lauf) |
| **H. Echter Geräteneustart** | Wiederherstellung durch `BootReceiver` nach Reboot | - | - | **NICHT AUSGEFÜHRT** (in diesem Lauf) |

---

## 2. Details zu Test A (Echte Zustellung)
- **Testereignis-ID:** `debug_test_run_02`
- **Bandname:** `RHZ TEST A RUN-20261204-02`
- **Notification-ID:** `debug_test_run_02.hashCode()` (`116672304`)
- **Geplanter Auslösezeitpunkt (`origWhen`):** `1796376457187` (02.12.2026)
- **Tatsächlicher Empfangs-/Veröffentlichungszeitpunkt:** Ca. 10:20 CET (nach Ablauf der 2 Minuten Vorlauf-Differenz)
- **Nachweis:** Verifizierte Veröffentlichung über `dumpsys notification --package com.rhz2026bandplaner`.

---

## 3. Bereinigung & Wiederherstellung
- Test-Events, Test-Favoriten und temporäre Test-Preferences (`rockharz_debug_prefs.xml`) wurden vollständig gelöscht.
- Ursprüngliche SharedPreferences (`reminder_minutes = -1`) wurden aus dem Backup `rockharz_prefs_backup_run_02.xml` wiederhergestellt und erfolgreich rückverifiziert.
