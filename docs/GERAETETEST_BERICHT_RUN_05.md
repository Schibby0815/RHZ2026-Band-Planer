# Gerätediagnose- & Testbericht (Run-ID: RUN-20261204-05 - Test D Vollständiger Abschluss)

**Run-ID:** `RUN-20261204-05`  
**Zielgerät:** Pixel 10 Pro (`Pixel 10 Pro`, Android `17`, SDK Level `37`, Serial: `adb-5B220DLCH00106-UXeLtP._adb-tls-connect._tcp`)  
**Datum/Uhrzeit:** 04. Dezember 2026  
**Anwendung:** RHZ 2026 - Band Planer (`com.rhz2026bandplaner`)  
**Version:** `1.3.0-beta.2` (versionCode `14`)  
**APK SHA-256:** `F4AB888C43FF039E6F7DD413665C56E21E8CBDE99F973946A21AB9F45C19A1F8`  
**Git-Branch / Commit:** `review/korrekturen-1-4` (`1b7fe285fbe2cb3bba4ee47ae14c5e1d12949ede`)  
**Originalbackup (SharedPreferences):** `C:\Users\ka2133\AppData\Local\Temp\rhz_backups\rockharz_prefs_backup_run_05.xml`  

---

## 1. Vollständige Testergebnisse für Test D (Benachrichtigungskanal)

| Tatsächlich ausgeführter Schritt | Beobachteter Zustand | Zugehöriger Nachweis | Status |
| :--- | :--- | :--- | :--- |
| 1. Ausgangszustand erfassen | `reminder_minutes = -1`, `POST_NOTIFICATIONS = false`, Kanal `rockharz_alerts` vorhanden. | `run-as cat rockharz_prefs.xml`, `dumpsys package` und `dumpsys notification`. | **BESTANDEN** |
| 2. Kanal gesperrt (bei erlaubten App-Benachrichtigungen) | `POST_NOTIFICATIONS = true`, Kanal `rockharz_alerts` via Systemeinstellungen auf `IMPORTANCE_NONE` (Wichtigkeit 0) geschaltet. | System-Settings und `dumpsys notification` bestätigen Kanalblockierung. | **BESTANDEN** |
| 3. Sichtbare App-Anzeige nach Rückkehr | UI zeigt Warnleiste mit Text *"⚠️ Benachrichtigungskanal 'Festival Wecker' gesperrt"* und Button *"Freigeben"*. TopBar-Icon zeigt `🔔🚫`. | `ui_state`-XML-Inspektion und visueller Screenshot-Nachweis. | **BESTANDEN** |
| 4. Tatsächlich geöffnetes Ziel des Freigeben-Buttons | Klick auf *"Freigeben"* öffnet exakt die Kanaleinstellung für `"Festival Wecker"` (`rockharz_alerts`) der App `com.rhz2026bandplaner`. | Android Settings `SubSettings` und UI-Dump zeigen die korrekte Kanalansicht. | **BESTANDEN** |
| 5. Kanal gezielt freigeben & Rückkehr zur App | Auf der korrekten Kanaleinstellung Schalter von Aus auf Ein geschaltet. Über Zurück-Navigation zu `com.rhz2026bandplaner/.MainActivity` zurückgekehrt. | Fokus auf `MainActivity` verifiziert, UI-Dump bestätigt Verschwinden der Warnleiste und des Freigeben-Buttons. | **BESTANDEN** |
| 6. Verifizierter ursprünglicher Endzustand | `reminder_minutes = -1`, `POST_NOTIFICATIONS = false` (widerrufen), keine Testalarme im `AlarmManager` vorhanden. | Rücklese-Kontrolle via `run-as`, `dumpsys package` und `dumpsys alarm`. | **BESTANDEN** |

---

## 2. Test D Gesamtergebnis
- **Status:** **BESTANDEN**
- **Test A:** Vom Nutzer bestätigt (**BESTANDEN**).
- **Test B:** In Run-03 ausgeführt und verifiziert (**BESTANDEN**).
- **Test C:** In Run-04 ausgeführt und verifiziert (**BESTANDEN**).
- **Test D:** In Run-05 vollständig ausgeführt und verifiziert (**BESTANDEN**).
- **Test E–H:** **Offen**.
