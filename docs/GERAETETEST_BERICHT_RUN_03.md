# Gerätediagnose- & Testbericht (Run-ID: RUN-20261204-03 - Test B)

**Run-ID:** `RUN-20261204-03`  
**Zielgerät:** Pixel 10 Pro (`Pixel 10 Pro`, Android `17`, SDK Level `37`, Serial: `adb-5B220DLCH00106-UXeLtP._adb-tls-connect._tcp`)  
**Datum/Uhrzeit:** 04. Dezember 2026  
**Anwendung:** RHZ 2026 - Band Planer (`com.rhz2026bandplaner`)  
**Version:** `1.3.0-beta.2` (versionCode `14`)  
**APK SHA-256:** `F4AB888C43FF039E6F7DD413665C56E21E8CBDE99F973946A21AB9F45C19A1F8`  
**Git-Branch / Commit:** `review/korrekturen-1-4` (`15059db34906be4a5e12bfbf586431b4e461dda3`)  
**Originalbackup (SharedPreferences):** `C:\Users\ka2133\AppData\Local\Temp\rhz_backups\rockharz_prefs_backup_run_03.xml`  

---

## 1. Testergebnisse für Test B (Vorlaufzeit)

**Test-Event:** `debug_test_run_03` (`RHZ TEST B RUN-20261204-03`)  
- **Ereignisbeginn:** `1796378947454` = `04.12.2026, 11:09:07.454 Uhr Europe/Berlin`  

| Tatsächlich ausgeführter Schritt | Gewählte Vorlaufzeit | Erwarteter Alarmzeitpunkt (`origWhen`) | Aus Android ausgelesener Alarmzeitpunkt (`origWhen`) | Ergebnis |
| :--- | :--- | :--- | :--- | :--- |
| 1. Initialeinstellung 5 Min Vorlauf | 5 Min (`11:04:07.454 Uhr`) | `1796378647454` | `1796378647454` | **BESTANDEN** |
| 2. Umschalten auf 10 Min Vorlauf | 10 Min (`10:59:07.454 Uhr`) | `1796378347454` | `1796378347454` (Exakt 300.000 ms früher; vorheriger Alarm ersetzt) | **BESTANDEN** |
| 3. Rückwechsel auf 5 Min Vorlauf | 5 Min (`11:04:07.454 Uhr`) | `1796378647454` | `1796378647454` (Entspricht exakt dem ersten Wert) | **BESTANDEN** |
| 4. App-Neustart nach 5 Min Vorlauf | 5 Min (`11:04:07.454 Uhr`) | `1796378647454` | `1796378647454` (Persistenz und Alarmwiederherstellung nach Neustart) | **BESTANDEN** |

---

## 2. Test B Gesamtergebnis
- **Status:** **BESTANDEN**
- **Test A:** Bereitgestellt und in Run-02 vom Nutzer bestätigt (**BESTANDEN**).
- **Test C–H:** **NICHT AUSGEFÜHRT**.

---

## 3. Bereinigung & Wiederherstellung
- Test-Events, Test-Favoriten und temporäre Test-Preferences wurden vollständig vom Gerät entfernt (verifiziert: keine verbliebenen Testalarme im AlarmManager).
- Ursprüngliche Benutzereinstellungen (`reminder_minutes = -1`) und der ursprüngliche Berechtigungszustand (`POST_NOTIFICATIONS` widerrufen wie vor Test A) wurden erfolgreich wiederhergestellt und verifiziert.
