# Gerätediagnose- & Testbericht (Run-ID: RUN-20261204-04 - Test C)

**Run-ID:** `RUN-20261204-04`  
**Zielgerät:** Pixel 10 Pro (`Pixel 10 Pro`, Android `17`, SDK Level `37`, Serial: `adb-5B220DLCH00106-UXeLtP._adb-tls-connect._tcp`)  
**Datum/Uhrzeit:** 04. Dezember 2026  
**Anwendung:** RHZ 2026 - Band Planer (`com.rhz2026bandplaner`)  
**Version:** `1.3.0-beta.2` (versionCode `14`)  
**APK SHA-256:** `F4AB888C43FF039E6F7DD413665C56E21E8CBDE99F973946A21AB9F45C19A1F8`  
**Git-Branch / Commit:** `review/korrekturen-1-4` (`da32e03de635fe2b78695e296a072f6660926a49`)  
**Originalbackup (SharedPreferences):** `C:\Users\ka2133\AppData\Local\Temp\rhz_backups\rockharz_prefs_backup_run_04.xml`  

---

## 1. Testergebnisse für Test C (Wecker deaktivieren)

**Test-Event:** `debug_test_run_04` (`RHZ TEST C RUN-20261204-04`)  
- **Ereignisbeginn:** `1796379055119` = `04.12.2026, 11:30:55.119 Uhr Europe/Berlin`  
- **Geplanter Auslösezeitpunkt (5 Min Vorlauf):** `1796378755119` = `11:25:55.119 Uhr`  

| Tatsächlich ausgeführter Schritt | Beobachteter Zustand | Zugehöriger Nachweis | Status |
| :--- | :--- | :--- | :--- |
| 1. Alarm nachweisen | Zukünftiger Alarm für `debug_test_run_04` ist im System-`AlarmManager` registriert (`origWhen = 1796378755119`). | `dumpsys alarm` Listeneintrag mit PendingIntent-Zuordnung. | **BESTANDEN** |
| 2. Wecker über App ausschalten | App-Menü geöffnet, „Wecker deaktivieren“ ausgewählt. UI zeigt `🔇`, `reminder_minutes` = `-1`. Alarm ist nicht mehr im `AlarmManager` vorhanden. | `dumpsys alarm` (kein aktiver `origWhen` mehr) + `rockharz_prefs.xml` (`reminder_minutes = -1`). | **BESTANDEN** |
| 3. Persistenz prüfen ("aus" bleibt erhalten) | Nach App-Hintergrundwechsel (HOME), Neustart und temporärem Rechte-Toggle bleibt `reminder_minutes` auf `-1` und es wird kein Testalarm neu geplant. | `dumpsys alarm` und SharedPreferences-Kontrolle nach App-Aktivitäten. | **BESTANDEN** |
| 4. Bereinigung & Wiederherstellung | Test-Events entfernt, SharedPreferences-Backup und ursprünglicher Berechtigungszustand (`POST_NOTIFICATIONS` widerrufen) erfolgreich rückverifiziert. | Rücklese-Kontrolle via `run-as` und `dumpsys package`. | **BESTANDEN** |

---

## 2. Zentraler Nachweis für Test C (Sequenz)
> **Alarm vorhanden (`origWhen = 1796378755119`) → in der App deaktiviert ("Wecker deaktivieren") → Alarm entfernt (0 aktive Alarme im AlarmManager, `reminder_minutes = -1`).**

---

## 3. Gesamtstatus
- **Test A:** Vom Nutzer bestätigt (**BESTANDEN**).
- **Test B:** In Run-03 ausgeführt und verifiziert (**BESTANDEN**).
- **Test C:** In Run-04 ausgeführt und verifiziert (**BESTANDEN**).
- **Test D–H:** **Offen** (nicht in diesem Auftrag auszuführen).
- **Geräteneustart:** Nicht durchgeführt. Keine Versionsnummern oder Git-Tags geändert.
