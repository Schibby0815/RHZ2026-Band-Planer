# Changelog - RHZ2026-Band-Planer

Alle wesentlichen Änderungen an diesem Projekt werden in dieser Datei dokumentiert.

---

## [1.3.0-beta.2] - 02.12.2026

### 🚀 Prüfstand-Korrekturen (Review-Branch: `review/korrekturen-1-4`, Git-Tag: `v1.3.0-beta.2`, `versionCode: 14`)

Behebung von Befunden aus der externen Codeprüfung:

1. **Gezielte Benachrichtigungskanal-Prüfung (`rockharz_alerts`):**
   - Berücksichtigung des spezifischen Benachrichtigungskanals *"rockharz_alerts"*.
   - Zentrale Wiederverwendung der Kanalerstellung in `ensureNotificationChannelExists`.
   - Ist der Kanal im System gesperrt (`IMPORTANCE_NONE`), zeigt die App den Status `"Status: Benachrichtigungskanal 'Festival Wecker' gesperrt 🚫"` und bietet einen direkten Button zu den Kanal-Einstellungen (`ACTION_CHANNEL_NOTIFICATION_SETTINGS`).
   - `checkNotificationPermission` prüft die App-weite Freigabe sowie den Kanalstatus konsistent bei App-Start, `onResume` und im Berechtigungs-Callback.

2. **Entkopplung von AlarmClockInfo (`showIntent`) und Alarmauslöser:**
   - In `AndroidAlarmDelegate` öffnet `AlarmClockInfo.showIntent` nun ein dediziertes Activity-`PendingIntent` für `MainActivity`.
   - Der Broadcast an `NotificationReceiver` dient ausschließlich dem zeitgesteuerten Auslösen des Alarms. Das Öffnen der Uhr-Details erzeugt keine Benachrichtigung und verändert geplante Alarme nicht.

3. **Anpassung der Benachrichtigungstexte bei verspäteter Zustellung:**
   - `AndroidAlarmDelegate` übermittelt `START_TIME_EPOCH` und `END_TIME_EPOCH` in den Intent-Extras.
   - `NotificationReceiver` berechnet den Text dynamisch via `formatNotificationText`:
     - **Vor Beginn:** Zeigt die tatsächliche Startzeit an (*"spielt um 15:30 Uhr auf der Dark Stage!"*).
     - **Während des Auftritts:** Zeigt an, dass das Event bereits läuft (*"spielt bereits seit 15:30 Uhr auf der Dark Stage!"*).
     - **Nach dem Ende:** Unterdrückt verspätete Benachrichtigungen vollständig.

4. **Dokumentations- & Test-Berichtigungen:**
   - Korrektur der Versionsangaben in `README.md`, `CHANGELOG.md` und `docs/UEBERGABE_STATUS.md`.
   - Korrektur der Testzählung: 14 automatisierte Unit-Tests in `AlarmSchedulerTest` (inklusive 3 neuer Tests für Benachrichtigungstext-Formatierung und Zeitgrenzen).
   - Ersetzung absoluter Dateilinks durch relative Repository-Links.
   - Dokumentation des Gradle-Daemon JDK 21 vs Java/Kotlin Bytecode-Ziel 11.
   - Richtigstellung: `compileSdk = 37` ist das neu unterstützte Android SDK Target Level (Android 15 Laufzeitumgebung = API 35).

---

## [1.3.0-beta.1] - 02.12.2026

### 🚀 Testversion zur externen Codeprüfung
Dieses Release dient als dedizierter Prüfstand (Review-Branch: `review/korrekturen-1-4`, Git-Tag: `v1.3.0-beta.1`, `versionCode: 13`) für die vier zuvor umgesetzten Korrekturpakete.

### 🛠️ Enthaltene Korrekturen & Refactorings

1. **Zentrale Alarmplanung & Neustart-Wiederherstellung:**
   - Implementierung der entkoppelten Klasse `AlarmScheduler` und der Hilfsfunktion `reconcileAlarms` in `FestivalLogic.kt`.
   - Registrierung von `BootReceiver` im `AndroidManifest.xml` für `BOOT_COMPLETED` und `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`.
   - Umstellung der Alarmzeitberechnung auf die feste Festivalzeitzone `ZoneId.of("Europe/Berlin")`.
   - Eindeutige PendingIntent-Identität über `band.id.hashCode()`, verhindert verwaiste oder doppelte Alarme.
   - Vergangene Auslösezeitpunkte erzeugen keine retroaktiven Sofort-Alarme.

2. **Berechtigungen & Erinnerungsstatus:**
   - Trennung von gewünschter Vorlaufzeit (`reminder_minutes` in `SharedPreferences`) und Systemberechtigungsstatus.
   - Die ausgewählte Vorlaufzeit (5, 10, 15, 30 Min) wird dauerhaft gesichert, bevor Berechtigungsdialoge geöffnet werden.
   - Automatische Nachplanung aller Favoriten bei nachträglicher Benachrichtigungsfreigabe (`POST_NOTIFICATIONS`).
   - Abgleich im Activity-Lifecycle (`onResume`) bei Rückkehr aus den Android-Systemeinstellungen.
   - Transparente Behandlung fehlender exakter Alarme auf Android 12+ (`canScheduleExactAlarms()`): Verwendung des ungenauen Ersatzes (`setAndAllowWhileIdle`) mit verständlichem UI-Status (`⏱️⚠️` / *"Ungenauer Wecker (kann verzögert werden)"*) und Aktions-Button zu den Systemeinstellungen.
   - Abgesicherte `AlarmManager`-Aufrufe gegen `SecurityException` bei Rechteentzug.

3. **Korrektur der Favoritenanzeige bei Filtern:**
   - Behebung der irreführenden Leeranzeige im Favoriten-Tab, wenn nur Autogrammstunden favorisiert sind und der Autogramm-Filter deaktiviert ist.
   - Unterscheidung zwischen *keinen Favoriten* (Standard-Hinweis) und *durch Filter ausgeblendeten Favoriten* (*"Deine favorisierten Autogrammstunden sind ausgeblendet."* + Button *"Autogrammstunden anzeigen"*).
   - Kopfzeilen-Banner bei gemischten Favoriten (Bands + Autogramme).

4. **UI & Build-Stabilität:**
   - Entzerrung der TopBar-Aktionsicons von einzelnen Emoji-Strings in horizontale Compose-`Row`-Layouts zur Vermeidung vertikal überlappender Emojis.
   - Konfiguration von `android.useAndroidX=true` in `gradle.properties` und explizites `jvmTarget = "11"` in `app/build.gradle.kts`.

---

### 🧪 Prüfstand & Testergebnisse

- **Automatisierte Unit-Tests:** 14 von 14 Tests in `AlarmSchedulerTest` bestanden (`./gradlew testDebugUnitTest`).
- **Kompilierung:** Debug-Build (`./gradlew clean app:assembleDebug`) erfolgreich.
- **Gerätetest:** Interaktiv auf Pixel 10 Pro (Android 15) über Wi-Fi Debugging verifiziert (Rechteerteilung, Status-Anzeigen, Filter-Aktionen).

### 📋 Noch offene Prüfungen
- Physischer Gerätereboot auf echter Hardware (ausstehend wegen automatischer ADB-WLAN-Trennung).
- Manuelles Umschalten der exakten Alarmberechtigung über das Android-Systemmenü (`ACTION_REQUEST_SCHEDULE_EXACT_ALARM`).
