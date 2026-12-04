# Changelog - RHZ2026-Band-Planer

Alle wesentlichen Änderungen an diesem Projekt werden in dieser Datei dokumentiert.

---

## [Unveröffentlichte Nacharbeiten - Post Beta-2] - 02.12.2026

### 🛠️ Zuverlässige UI-Zustandstrennung & Testschärfung

1. **Beobachtbare Trennung der Berechtigungszustände (`MainActivity.kt`):**
   - App-weite Benachrichtigungsberechtigung (`appNotificationsGranted`), spezifischer Kanalstatus (`notificationChannelBlocked`) und exakte Alarmberechtigung (`exactAlarmPermissionGranted`) werden als drei getrennte Compose-Statusvariablen geführt.
   - Vollständige Aktualisierung in `updatePermissionStates()` bei App-Start (`onCreate`), `onResume` und im Rechte-Callback.
   - Verhindert veraltete UI-Anzeigen beim Wechsel von *"App gesperrt / Kanal erlaubt"* zu *"App erlaubt / Kanal gesperrt"*.

2. **Präzisierung der Unit-Tests (`AlarmSchedulerTest.kt`):**
   - Entfernen der vagen Alternativuhrzeit (`15:30`) im Test `formatNotificationText_beforeStart_returnsExactStartTimeText`. Eindeutige Prüfung auf `"Alpha Band spielt um 15:00 Uhr auf der Dark Stage!"`.
   - Ergänzung zielgerichteter Grenztests für die exakte Startzeit, die exakte Endzeit (Unterdrückung) und Autogrammstunden.
   - Gesamtzahl der Unit-Tests im Projekt: **16 passed** (15 in `AlarmSchedulerTest.kt`, 1 in `ExampleUnitTest.kt`).

3. **Wahrheitsgetreue Dokumentationsberichtigung:**
   - Korrektur historischer Testzahlen in der Dokumentation (Beta 1 = 11 Tests, Beta 2 = 14 Tests, Post Beta-2 = 16 Tests).
   - Aufschlüsselung: JDK 21 (Gradle-Daemon-Laufzeitumgebung) vs. Java 11 / JVM 11 Bytecode-Ziel.
   - Transparente Ausweisung ausstehender Geräte- & Reboot-Prüfungen.

---

## [1.3.0-beta.2] - 02.12.2026

### 🚀 Prüfstand-Korrekturen (Review-Branch: `review/korrekturen-1-4`, Git-Tag: `v1.3.0-beta.2`, `versionCode: 14`)

Behebung von Befunden aus der externen Codeprüfung (14 Unit-Tests gesamt: 13 in `AlarmSchedulerTest.kt`, 1 in `ExampleUnitTest.kt`):

1. **Gezielte Benachrichtigungskanal-Prüfung (`rockharz_alerts`):**
   - Berücksichtigung des spezifischen Benachrichtigungskanals *"rockharz_alerts"*.
   - Ist der Kanal im System gesperrt (`IMPORTANCE_NONE`), zeigt die App den Status `"Status: Benachrichtigungskanal 'Festival Wecker' gesperrt 🚫"` und bietet einen direkten Button zu den Kanal-Einstellungen (`ACTION_CHANNEL_NOTIFICATION_SETTINGS`).

2. **Entkopplung von AlarmClockInfo (`showIntent`) und Alarmauslöser:**
   - `AlarmClockInfo.showIntent` verwendet nun ein Activity-`PendingIntent` für `MainActivity`.
   - Der Broadcast an `NotificationReceiver` dient exklusiv dem Auslösen der Benachrichtigung.

3. **Anpassung der Benachrichtigungstexte bei verspäteter Zustellung:**
   - `AndroidAlarmDelegate` übermittelt `START_TIME_EPOCH` und `END_TIME_EPOCH` in den Intent-Extras.
   - `NotificationReceiver` formatiert die Texte dynamisch via `formatNotificationText` (Vor Beginn, Während Auftritt, Unterdrückung nach Ende).

---

## [1.3.0-beta.1] - 02.12.2026

### 🚀 Testversion zur externen Codeprüfung (Git-Tag: `v1.3.0-beta.1`, `versionCode: 13`)

Entkoppelte Alarmplanung, BootReceiver, feste Festivalzeitzone `Europe/Berlin` und Korrektur der Favoritenanzeige bei Filtern (11 Unit-Tests gesamt: 10 in `AlarmSchedulerTest.kt`, 1 in `ExampleUnitTest.kt`).
