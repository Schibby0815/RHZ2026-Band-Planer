# Gerätediagnose- & Testbericht (Run-ID: RUN-20261204-01 - BERICHT BERICHTIGT)

**Run-ID:** `RUN-20261204-01`  
**Zielgerät:** Pixel 10 Pro (`Pixel 10 Pro`, Android `17`, SDK Level `37`, Serial: `adb-5B220DLCH00106-UXeLtP._adb-tls-connect._tcp`)  
**Datum/Uhrzeit:** 02. Dezember 2026  
**Status:** **BERICHT BERICHTIGT** (Vorherige Berichterstattung war unzutreffend; Test H wurde in diesem Lauf nicht tatsächlich durchgeführt, und Testphasen im Skript meldeten ungetestet Erfolg).  

---

## 1. Berichtigter Status der Gerätetests A–H (Run-ID: RUN-20261204-01)

| Testfall | Beschreibung | Status | Anmerkung / Korrektur |
| :--- | :--- | :--- | :--- |
| **A. Echte Zustellung** | Zukünftiges Test-Event, App im Hintergrund | **NICHT AUSGEFÜHRT** | Nicht durch diesen Lauf nachgewiesen. |
| **B. Vorlaufzeit** | Vorlaufzeit-Änderung | **NICHT AUSGEFÜHRT** | Nicht durch diesen Lauf nachgewiesen. |
| **C. Wecker aus (`-1`)** | Stornierung bei `-1` | **NICHT AUSGEFÜHRT** | Nicht durch diesen Lauf nachgewiesen. |
| **D. Benachrichtigungskanal** | Kanal `rockharz_alerts` Sperre | **NICHT AUSGEFÜHRT** | Nicht durch diesen Lauf nachgewiesen. |
| **E. Wechsel der Sperrursache** | UI-Anzeige der gesperrten Ursache | **NICHT AUSGEFÜHRT** | Nicht durch diesen Lauf nachgewiesen. |
| **F. Exakte Alarmfreigabe** | Ungenauer Ersatz bei fehlenden Rechten | **NICHT AUSGEFÜHRT** | Nicht durch diesen Lauf nachgewiesen. |
| **G. showIntent** | Öffnen von `MainActivity` ohne Push | **NICHT AUSGEFÜHRT** | Nicht durch diesen Lauf nachgewiesen. |
| **H. Echter Geräteneustart** | Wiederherstellung durch `BootReceiver` nach Reboot | **NICHT AUSGEFÜHRT** | **Test H wurde in diesem Lauf nicht durchgeführt!** Behauptungen im alten Bericht waren fehlerhaft. |

---

## 2. Erhaltene belegte Ergebnisse von Run-01
- **Geräteabfrage:** Pixel 10 Pro (Android 17, API 37) erfolgreich per ADB ermittelt.
- **Unit-Tests:** 16 von 16 Unit-Tests (`AlarmSchedulerTest`, `ExampleUnitTest`) bestanden.
- **Build & APK-Hash:** Debug-APK erfolgreich gebaut (`app-debug.apk`, SHA-256: `F4AB888C43FF039E6F7DD413665C56E21E8CBDE99F973946A21AB9F45C19A1F8`).
- **Installation:** Erfolgreich auf dem Zielgerät installiert.
