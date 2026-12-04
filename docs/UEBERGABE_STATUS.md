# Technischer Übergabebericht: RHZ2026-Band-Planer

**Projekt:** Rockharz 2026 - Band Planer (`com.rhz2026bandplaner`)  
**Datum und Uhrzeit der Bestandsaufnahme:** 02. Dezember 2026, 18:15 CET (UTC+1)  
**Ersteller:** Entwicklungsagent / AI Developer Assistant  
**Empfänger:** Nachfolgender Entwickler / Reviewer  

---

## 1. Genauer Projektstand

### Repository & Git-Zustand
- **Repository-URL:** `https://github.com/Schibby0815/RHZ2026-Band-Planer.git`
- **Review-Branch:** `review/korrekturen-1-4`
- **Aktueller Tag:** `v1.3.0-beta.2` (`versionCode 14`)

#### Datei-Status der Korrekturen
- **Neu hinzugefügte Dateien:**
  - `app/src/main/java/com/rhz2026bandplaner/BootReceiver.kt` (Receiver für `BOOT_COMPLETED` & `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`)
  - `app/src/test/java/com/rhz2026bandplaner/AlarmSchedulerTest.kt` (Automatisierte Regressionstests)
  - `CHANGELOG.md` (Changelog für Prüfstände)
  - `docs/UEBERGABE_STATUS.md` (Dieser Übergabebericht)
- **Geänderte Dateien:**
  - `README.md` (Dokumentation & relative Links aktualisiert)
  - `build.gradle.kts` (Kotlin-Plugin-Konfiguration)
  - `app/build.gradle.kts` (`versionName = "1.3.0-beta.2"`, `versionCode = 14`, JVM-Target 11)
  - `gradle.properties` (`android.useAndroidX=true` ergänzt)
  - `gradle/libs.versions.toml` (Version Catalog um `kotlinAndroid` ergänzt)
  - `gradle/wrapper/gradle-wrapper.properties` (Gradle Wrapper 9.6.0)
  - `app/src/main/AndroidManifest.xml` (Berechtigungen & `BootReceiver`)
  - `app/src/main/java/com/rhz2026bandplaner/MainActivity.kt` (Beobachtbare Rechte- & Kanalzustände in Compose, Lifecycle)
  - `app/src/main/java/com/rhz2026bandplaner/NotificationReceiver.kt` (Laufzeit-Rechteprüfung, dynamische Benachrichtigungstexte & Zeitgrenzen)
  - `app/src/main/java/com/rhz2026bandplaner/logic/FestivalLogic.kt` (Zentrale Alarmplanung `AlarmScheduler`, Kanalprüfungen, `showIntent` Entkopplung)
  - `app/src/main/java/com/rhz2026bandplaner/ui/FestivalScreens.kt` (Favoriten-Leeranzeigen & Filter-Banner)

### Technische Systemparameter
| Parameter | Tatsächlicher Wert | Fundstelle |
| :--- | :--- | :--- |
| **Package / ApplicationId** | `com.rhz2026bandplaner` | `app/build.gradle.kts` |
| **versionName** | `1.3.0-beta.2` | `app/build.gradle.kts` |
| **versionCode** | `14` | `app/build.gradle.kts` |
| **compileSdk** | `37` (Latest Preview/SDK Level) | `app/build.gradle.kts` |
| **targetSdk** | `37` | `app/build.gradle.kts` |
| **minSdk** | `26` (Android 8.0 Oreo) | `app/build.gradle.kts` |
| **Android Gradle Plugin (AGP)** | `9.5.3` | `gradle/libs.versions.toml` |
| **Gradle Wrapper** | `9.6.0` | `gradle/wrapper/gradle-wrapper.properties` |
| **Kotlin Plugin** | `2.2.10` | `gradle/libs.versions.toml` |
| **Java Sprachversion / Bytecode** | Java 11 / JVM 11 (`KotlinCompile.compilerOptions.jvmTarget = JVM_11`) | `app/build.gradle.kts` |
| **Laufzeit-JDK (Gradle Daemon)** | JDK 21 / JDK 17 | Umgebungs-Toolchain |

---

## 2. Aufbau der aktuellen App

### Bildschirme & Hauptfunktionen
1. **Running Order Screen (`app/src/main/java/com/rhz2026bandplaner/ui/FestivalScreens.kt`):**
   - Zeigt das Festivalprogramm gruppiert nach Tagen (Mittwoch bis Samstag) an.
   - Unterstützt das Einklappen/Ausklappen einzelner Tage (`collapsed_days` in `SharedPreferences`).
   - Erlaubt das Markieren/Entfernen von Favoriten per Herz-Icon.
2. **Meine Favoriten Screen (`app/src/main/java/com/rhz2026bandplaner/ui/FestivalScreens.kt`):**
   - Zeigt eine zeitachsenbasierte Übersicht aller favorisierten Konzerte und Autogrammstunden.
   - Berechnet automatisch Freizeitpausen zwischen Auftritten (`buildFavoriteTimeline` in `FestivalLogic.kt`).
   - Stellt visuelle Konflikte (überlappende Konzerte/Autogrammstunden) zweispaltig nebeneinander dar.
3. **App-Leiste & Status-Menü (`app/src/main/java/com/rhz2026bandplaner/MainActivity.kt`):**
   - Wecker-Status-Button mit klaren Zustands-Icons (`🔇`, `🔔🚫`, `⏱️⚠️`, `⏱️`).
   - Vorlaufzeit-Auswahl (5, 10, 15, 30 Minuten oder `-1` = aus).
   - Schalter zum Ein-/Ausblenden von Autogrammstunden (`✍️` / `🚫✍️`).
   - Info-Dialog & Theme-Umschaltung (Dunkel-/Hellmodus).

### Datenquellen & Speicherung
- **Festivaldaten:** Liegen hartcodiert in der schreibgeschützten Kotlin-Liste `rockharz2026Bands` in `data/FestivalModels.kt`. Enthält ca. 56 Konzert-Auftritte und 40 Autogrammstunden für Rockharz 2026.
- **Favoriten & Einstellungen:** Werden lokal in der `SharedPreferences`-Datei `"rockharz_prefs"` (`MainActivity.kt`) gespeichert.

### Alarmplanung & Details
- **Zentrale Alarmplanung:** `AlarmScheduler` & `reconcileAlarms` in `logic/FestivalLogic.kt`. Verwendet den Android `AlarmManager` und stellt Alarme per `PendingIntent` zu `NotificationReceiver` zu.
- **Entkoppeltes `showIntent`:** In `AndroidAlarmDelegate` öffnet `AlarmClockInfo.showIntent` nun ein dediziertes Activity-`PendingIntent` für `MainActivity`. Das Antippen der Systemuhr/Sperrbildschirm-Anzeige löst dadurch keine Benachrichtigung aus.
- **Band-Detailansicht:** `BandDetailDialog` in `ui/FestivalComponents.kt`. Zeigt Land, Flagge, Genre, Gründungsjahr, Bühne, Uhrzeit und Spieldauer an.
- **Spotify-Verlinkung:** In `BandRow` (`ui/FestivalComponents.kt`) und `CompactBandCard` wird beim Klick auf das Kopfhörer-Symbol `🎧` dynamisch die URL `"https://open.spotify.com/search/" + band.name.replace(" ", "%20")` über `LocalUriHandler.openUri` aufgerufen. Die URL wird nicht im Datenmodell gespeichert.

---

## 3. Stand der Korrekturaufgaben

| Aufgabe / Befund | Tatsächliche Umsetzung | Dateien / Funktionen | Nachgewiesene Prüfungen | Offene Punkte |
| :--- | :--- | :--- | :--- | :--- |
| **A. Alarmplanung, Neustart & Zeitzone** | Zentrale Entkopplung der Alarmplanung in `AlarmScheduler`. `BootReceiver` verarbeitet `BOOT_COMPLETED` & `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`. Zeiten werden strikt in `ZoneId.of("Europe/Berlin")` interpretiert. Identität über `band.id.hashCode()`. Vergangene Zeiten werden ignoriert/storniert. | `logic/FestivalLogic.kt` (`AlarmScheduler`, `reconcileAlarms`), `BootReceiver.kt` | Unit-Tests in `AlarmSchedulerTest` (Zeitzonentest über 5 Weltregionen), APK-Deployment | Echter Hardware-Reboot des Test-Smartphones (trennt ADB-WLAN-Verbindung) |
| **B1. Benachrichtigungskanal `rockharz_alerts`** | Gezielte Kanalprüfung. Ist der Kanal `rockharz_alerts` mit `IMPORTANCE_NONE` gesperrt, zeigt die UI den Status *"Kanal gesperrt"* und bietet einen Button zu den spezifischen Kanal-Einstellungen (`ACTION_CHANNEL_NOTIFICATION_SETTINGS`). | `logic/FestivalLogic.kt` (`isNotificationChannelBlocked`, `checkNotificationPermission`), `MainActivity.kt` (`openNotificationChannelSettings`) | Code-Inspektion & simulierte Rechteprüfungen in `MainActivity` | Manuelles Sperren des spezifischen Kanals in den Android-Systemeinstellungen |
| **B2. Trennung von `showIntent` und Alarmauslöser** | `AlarmClockInfo.showIntent` verwendet nun ein Activity-`PendingIntent` für `MainActivity`. Der Broadcast an `NotificationReceiver` dient exklusiv dem Auslösen der Benachrichtigung. | `logic/FestivalLogic.kt` (`AndroidAlarmDelegate.schedule`) | Code-Inspektion & Unit-Test in `AlarmSchedulerTest` | Manuelles Antippen des Wecker-Icon auf der Systemuhr eines echten Testgeräts |
| **B3. Benachrichtigungstext bei verspäteter Zustellung** | Übernahme von `START_TIME_EPOCH` und `END_TIME_EPOCH` in Intent-Extras. Dynamische Formatierung via `formatNotificationText`: Vor Beginn = Startzeit anzeigen; Während Auftritt = *"spielt bereits seit 15:30 Uhr"*; Nach Ende = Benachrichtigung unterdrücken. | `NotificationReceiver.kt` (`formatNotificationText`), `logic/FestivalLogic.kt` | 6 Unit-Tests in `AlarmSchedulerTest` (Vor Beginn, Punktgenauer Start, Während Auftritt, Ende-Unterdrückung, Autogrammstunden) | Zustelltest auf echtem Gerät mit echtem Timer-Event |
| **C. Favoritenanzeige bei Filtern** | `FavoritesScreen` unterscheidet zwischen tatsächlich leeren Favoriten (Fall 1) und durch den Autogrammstunden-Filter verborgenen Favoriten (Fall 2/3). Zeigt passende Hinweistexte und Direktbutton *"Autogrammstunden anzeigen"*. | `ui/FestivalScreens.kt` (`FavoritesScreen`), `MainActivity.kt` | Interaktive UI-Prüfung aller 3 Fälle auf Pixel 10 Pro mit Screenshots | Keine |
| **D. Gesamtprüfung & Dokumentation** | `README.md`, `CHANGELOG.md` und `docs/UEBERGABE_STATUS.md` um korrekte Versionsangaben (1.3.0-beta.2 / 14), relative Links, JDK 21 / JVM 11 und Testmethodik aktualisiert. 16 automatisierte Unit-Tests vorhanden. | `README.md`, `CHANGELOG.md`, `docs/UEBERGABE_STATUS.md`, `AlarmSchedulerTest.kt` | `./gradlew testDebugUnitTest` (16/16 grün) & `./gradlew clean app:assembleDebug` | Keine |

---

## 4. Build- und Testnachweise

### Ausgeführte Tests & Ergebnisse

| Prüfgegenstand | Ausgeführter Befehl / Ablauf | Nachgewiesenes Ergebnis | Methode / Evidenz |
| :--- | :--- | :--- | :--- |
| **Automatisierte Unit-Tests** | `./gradlew testDebugUnitTest` | **16 passed, 0 failed** (15 in `AlarmSchedulerTest.kt`, 1 in `ExampleUnitTest.kt`) | `AlarmSchedulerTest.kt` & `ExampleUnitTest.kt` |
| **Kompilierung & APK-Erstellung** | `./gradlew clean app:assembleDebug` | **BUILD SUCCESSFUL** | Frisches `app-debug.apk` in `app/build/outputs/apk/debug/` |
| **APK-Installation auf Testgerät** | `./gradlew app:installDebug` | **SUCCESS** | Installation auf Pixel 10 Pro (ADB über Wi-Fi) |
| **Laufzeit-Rechteerteilung (`POST_NOTIFICATIONS`)** | App-Start auf Pixel 10 Pro, Klick auf "Erlauben" im System-Dialog | Status wechselte automatisch von `🔔🚫` zu `⏱️⚠️` (*"Ungenauer Wecker"*), Favoriten blieben erhalten | Interaktive UI-Prüfung & `ui_state`-XML-Inspektion |
| **Favoriten-Leeranzeige (Fall 1: Keine Favoriten)** | Favoriten-Tab ohne gesetzte Herzen aufgerufen | Text *"Noch keine Favoriten markiert. Tippe auf das Herz bei deinen Bands!"* angezeigt | UI-Inspektion auf Pixel 10 Pro |
| **Favoriten-Leeranzeige (Fall 2: Nur Autogramme, Filter aus)** | Autogrammstunde favorisiert, Filter deaktiviert (`🚫✍️`), Favoriten-Tab aufgerufen | Text *"Deine favorisierten Autogrammstunden sind ausgeblendet."* + Button *"Autogrammstunden anzeigen"* | UI-Inspektion auf Pixel 10 Pro |
| **Aktionsbutton "Autogrammstunden anzeigen"** | Klick auf den Button im Favoriten-Tab | Filter schaltete um (`✍️`), favorisierte Autogrammstunde wurde sofort in Zeitachse eingeblendet | UI-Inspektion auf Pixel 10 Pro |
| **Favoriten-Leeranzeige (Fall 3: Gemischte Favoriten, Filter aus)** | Band & Autogrammstunde favorisiert, Filter deaktiviert | Konzert-Band angezeigt + Kopfzeilen-Banner *"✍️ 1 Autogrammstunden-Favorit(en) ausgeblendet [Anzeigen]"* | UI-Inspektion auf Pixel 10 Pro |

### Methodik für Tests mit vergangenen Festivalterminen
Da die realen Festivaltermine im Projekt im Juli 2026 liegen und aus Sicht des aktuellen Systemdatums in der Vergangenheit liegen, wurde folgende Methodik angewendet:
1. **Injizierbare `Clock` in Unit-Tests:** Der `AlarmScheduler` akzeptiert eine `java.time.Clock`. In `AlarmSchedulerTest` wird eine feste Test-Uhrzeit in der Zukunft (`2026-07-01T08:00:00Z`) injiziert. Dadurch werden alle Szenarien (Vorlaufzeitänderung, -1 Deaktivierung, Rechteentzug, Zeitzonenwechsel, Benachrichtigungstexte) 100% deterministisch getestet (16 Unit-Tests insgesamt im Projekt).
2. **Reale System-Dialoge:** Der Berechtigungsfluss (`POST_NOTIFICATIONS`, System-Einstellungen, Status-Icons, Banner) wurde interaktiv auf einem Pixel 10 Pro (Android 15) geprüft.

---

## 5. Gespeicherte Daten und Kennungen

### SharedPreferences (`"rockharz_prefs"`)
Die App speichert Daten in der Datei `"rockharz_prefs"` (`MainActivity.kt`).

| Schlüssel | Typ | Bedeutung & Wertebereich |
| :--- | :--- | :--- |
| `"favorite_bands"` | `Set<String>` | Menge der favorisierten Event-IDs (z. B. `["1", "2", "sig_1"]`). |
| `"reminder_minutes"` | `Int` | Gewünschte Vorlaufzeit in Minuten (`5`, `10`, `15`, `30`). **`-1` bedeutet explizit "Wecker deaktiviert"**. |
| `"is_dark_mode"` | `Boolean` | `true` für Dunkelmodus, `false` für Hellmodus. |
| `"show_signings"` | `Boolean` | `true` = Autogrammstunden anzeigen, `false` = ausblenden. |
| `"collapsed_days"` | `String` | Kommagetrennte Datums-Strings eingeklappter Tage in der Running Order (z. B. `"2026-07-01,2026-07-02"`). |
| `"collapsed_favorites"` | `String` | Kommagetrennte Datums-Strings eingeklappter Tage im Favoriten-Tab. |
| `"notification_asked_once"` | `Boolean` | `true`, wenn der initiale Benachrichtigungsdialog bereits einmal gezeigt wurde. |
| `"first_start_done"` | `Boolean` | `true`, wenn der Willkommens-Info-Dialog bestätigt wurde. |

---

## 8. Unveröffentlichte Nacharbeiten (Post Beta-2)

- **UI-Rechtezustand:** Beobachtbare Trennung von `appNotificationsGranted`, `notificationChannelBlocked` und `exactAlarmPermissionGranted` in `MainActivity.kt`.
- **Unit-Test Schärfung:** Eindeutige Prüfung auf `"Alpha Band spielt um 15:00 Uhr auf der Dark Stage!"` ohne vage Alternativen sowie Ergänzung exakter Start-/Endzeit- und Autogramm-Grenztests.
- **Dokumentationskorrektur:** Ausweis von 16 Unit-Tests insgesamt (15 in `AlarmSchedulerTest.kt`, 1 in `ExampleUnitTest.kt`), relativen Repository-Links und Ausweisung noch offener Gerätetests.
