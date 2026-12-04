# Gerätediagnose- & Testbericht (Run-ID: RUN-20261204-02 - KORRIGIERT)

**Run-ID:** `RUN-20261204-02`  
**Zielgerät:** Pixel 10 Pro (`Pixel 10 Pro`, Android `17`, SDK Level `37`, Serial: `adb-5B220DLCH00106-UXeLtP._adb-tls-connect._tcp`)  
**Datum/Uhrzeit:** 04. Dezember 2026  
**Anwendung:** RHZ 2026 - Band Planer (`com.rhz2026bandplaner`)  
**Version:** `1.3.0-beta.2` (versionCode `14`)  
**APK SHA-256:** `F4AB888C43FF039E6F7DD413665C56E21E8CBDE99F973946A21AB9F45C19A1F8`  
**Git-Branch / Commit:** `review/korrekturen-1-4` (`15059db34906be4a5e12bfbf586431b4e461dda3`)  

---

## 1. Ergebnisse der Gerätetests A–H (Run-ID: RUN-20261204-02)

| Testfall | Sollverhalten | Ausgeführte Aktion | Beobachtetes Ergebnis | Status |
| :--- | :--- | :--- | :--- | :--- |
| **A. Echte Zustellung** | Zukünftiges Test-Event, App im Hintergrund | Injektion von `debug_test_run_02` (`RHZ TEST A RUN-20261204-02`), Start am 04.12.2026 um 10:32:37, Vorlauf 5 Min (Trigger um 10:27:37). App mit HOME in Hintergrund versetzt. | Alarmplanung im AlarmManager protokolliert; sichtbare Zustellung vom Nutzer auf dem Gerät bestätigt. (Hinweis: Notification-Dump enthielt zum Zeitpunkt der Abfrage keinen aktiven NotificationRecord mehr). | **BESTANDEN** |
| **B–H** | Weitere Testfälle | - | - | **NICHT AUSGEFÜHRT** |

---

## 2. Details zu Test A (Echte Zustellung)
- **Testereignis-ID:** `debug_test_run_02`
- **Bandname:** `RHZ TEST A RUN-20261204-02`
- **Notification-ID / hashCode (berechnet):** `-488341353`
- **Geplanter Auslösezeitpunkt (`origWhen`):** `1796376457187` = `04.12.2026, 10:27:37.187 Uhr Europe/Berlin`
- **Ereignisbeginn:** `1796376757187` = `04.12.2026, 10:32:37.187 Uhr`
- **Tatsächlicher Empfangszeitpunkt:** Nicht exakt gemessen (vom Nutzer visuell bestätigt).
- **Nachweis:** Alarmplanung im AlarmManager protokolliert; sichtbare Zustellung vom Nutzer bestätigt.

---

## 3. Bereinigung & Wiederherstellung
- Test-Events, Test-Favoriten und temporäre Test-Preferences wurden vollständig vom Gerät entfernt.
- Ursprüngliche Benutzereinstellungen (`reminder_minutes = -1`) wurden erfolgreich wiederhergestellt.
