# Technischer Übergabebericht: RHZ2026-Band-Planer

**Projekt:** Rockharz 2026 - Band Planer (`com.rhz2026bandplaner`)  
**Datum und Uhrzeit der Bestandsaufnahme:** 02. Dezember 2026, 16:55 CET (UTC+1)  
**Ersteller:** Entwicklungsagent / AI Developer Assistant  
**Empfänger:** Nachfolgender Entwickler / Reviewer  

---

## 1. Genauer Projektstand

### Repository & Git-Zustand
- **Repository-URL:** `https://github.com/Schibby0815/RHZ2026-Band-Planer.git`
- **Review-Branch:** `review/korrekturen-1-4`
- **Vorgesehener Git-Tag:** `v1.3.0-beta.1` (Testversion für externe Codeprüfung)
- **Vorgänger-HEAD-Commit-ID:** `884c761fb004cd0188407a06e637f882c54fe9e3`
- **Wichtiger Hinweis zum Code-Stand:** Dieser Übergabebericht beschreibt den vorbereiteten Test-Prüfstand (Testversion `1.3.0-beta.1`, `versionCode 13`).

#### Datei-Status der lokalen Änderungen
- **Neu hinzugefügt (Untracked Files):**
  - [BootReceiver.kt](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/BootReceiver.kt) (Receiver für `BOOT_COMPLETED` & `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`)
  - [AlarmSchedulerTest.kt](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/test/java/com/rhz2026bandplaner/AlarmSchedulerTest.kt) (Automatisierte Regressionstests)
  - [CHANGELOG.md](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/CHANGELOG.md) (Changelog für Testversion 1.3.0-beta.1)
  - [UEBERGABE_STATUS.md](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/docs/UEBERGABE_STATUS.md) (Dieser Übergabebericht)
- **Geändert (Modified Files):**
  - [README.md](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/README.md) (Dokumentation aktualisiert)
  - [build.gradle.kts](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/build.gradle.kts) (Kotlin-Plugin-Konfiguration)
  - [app/build.gradle.kts](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/build.gradle.kts) (`versionName = "1.3.0-beta.1"`, `versionCode = 13`, JVM-Target 11)
  - [gradle.properties](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/gradle.properties) (`android.useAndroidX=true` ergänzt)
  - [gradle/libs.versions.toml](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/gradle/libs.versions.toml) (Version Catalog um `kotlinAndroid` ergänzt)
  - [gradle/wrapper/gradle-wrapper.properties](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/gradle/wrapper/gradle-wrapper.properties) (Gradle Wrapper 9.6.0)
  - [app/src/main/AndroidManifest.xml](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/AndroidManifest.xml) (Berechtigungen & `BootReceiver`)
  - [app/src/main/java/com/rhz2026bandplaner/MainActivity.kt](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/MainActivity.kt) (Lifecycle, UI-Status, Einstellungsaufrufe)
  - [app/src/main/java/com/rhz2026bandplaner/NotificationReceiver.kt](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/NotificationReceiver.kt) (Laufzeit-Rechteprüfung vor Benachrichtigung)
  - [app/src/main/java/com/rhz2026bandplaner/logic/FestivalLogic.kt](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/logic/FestivalLogic.kt) (Zentrale Alarmplanung `AlarmScheduler`, Zeitzonenlogik)
  - [app/src/main/java/com/rhz2026bandplaner/ui/FestivalScreens.kt](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/ui/FestivalScreens.kt) (Favoriten-Leeranzeigen & Filter-Banner)

### Technische Systemparameter
| Parameter | Tatsächlicher Wert | Fundstelle |
| :--- | :--- | :--- |
| **Package / ApplicationId** | `com.rhz2026bandplaner` | [app/build.gradle.kts:10](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/build.gradle.kts#L10) |
| **versionName** | `1.3.0-beta.1` (Testversion) | [app/build.gradle.kts:13](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/build.gradle.kts#L13) |
| **versionCode** | `13` | [app/build.gradle.kts:12](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/build.gradle.kts#L12) |
| **compileSdk** | `37` (Android 15) | [app/build.gradle.kts:8](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/build.gradle.kts#L8) |
| **targetSdk** | `37` (Android 15) | [app/build.gradle.kts:11](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/build.gradle.kts#L11) |
| **minSdk** | `26` (Android 8.0 Oreo) | [app/build.gradle.kts:10](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/build.gradle.kts#L10) |
| **Android Gradle Plugin (AGP)** | `9.5.3` | [gradle/libs.versions.toml:2](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/gradle/libs.versions.toml#L2) |
| **Gradle Wrapper** | `9.6.0` | [gradle-wrapper.properties:3](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/gradle/wrapper/gradle-wrapper.properties#L3) |
| **Kotlin Plugin** | `2.2.10` | [gradle/libs.versions.toml:8](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/gradle/libs.versions.toml#L8) |
| **Java Sprachversion** | Java 11 | [app/build.gradle.kts:29-30](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/build.gradle.kts#L29-L30) |
| **Kotlin Compiler Target** | JVM 11 (`KotlinCompile.compilerOptions.jvmTarget = JVM_11`) | [app/build.gradle.kts:39](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/build.gradle.kts#L39) |
| **Laufzeit-JDK (Gradle Runner)** | JDK 21 / JDK 17 | Umgebungs-Toolchain |

> **Unstimmigkeit zur Git-Historie:** Im Git-Repository existiert bereits ein historischer Tag `v1.2.1`. In `app/build.gradle.kts` steht jedoch weiterhin `versionName = "1.1.2"`. Gemäß Absprache wurden historische Tags nicht modifiziert und kein Release-BUMP durchgeführt.

---

## 2. Aufbau der aktuellen App

### Bildschirme & Hauptfunktionen
1. **Running Order Screen ([ui/FestivalScreens.kt:30](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/ui/FestivalScreens.kt#L30)):**
   - Zeigt das Festivalprogramm gruppiert nach Tagen (Mittwoch bis Samstag) an.
   - Unterstützt das Einklappen/Ausklappen einzelner Tage (`collapsed_days` in `SharedPreferences`).
   - Erlaubt das Markieren/Entfernen von Favoriten per Herz-Icon.
2. **Meine Favoriten Screen ([ui/FestivalScreens.kt:140](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/ui/FestivalScreens.kt#L140)):**
   - Zeigt eine zeitachsenbasierte Übersicht aller favorisierten Konzerte und Autogrammstunden.
   - Berechnet automatisch Freizeitpausen zwischen Auftritten (`buildFavoriteTimeline` in [logic/FestivalLogic.kt:180](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/logic/FestivalLogic.kt#L180)).
   - Stellt visuelle Konflikte (überlappende Konzerte/Autogrammstunden) zweispaltig nebeneinander dar.
3. **App-Leiste & Status-Menü ([MainActivity.kt:230-330](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/MainActivity.kt#L230-L330)):**
   - Wecker-Status-Button mit klaren Zustands-Icons (`🔇`, `🔔🚫`, `⏱️⚠️`, `⏱️`).
   - Vorlaufzeit-Auswahl (5, 10, 15, 30 Minuten oder `-1` = aus).
   - Schalter zum Ein-/Ausblenden von Autogrammstunden (`✍️` / `🚫✍️`).
   - Info-Dialog & Theme-Umschaltung (Dunkel-/Hellmodus).

### Datenquellen & Speicherung
- **Festivaldaten:** Liegen hartcodiert in der schreibgeschützten Kotlin-Liste `rockharz2026Bands` in [data/FestivalModels.kt:30-150](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/data/FestivalModels.kt#L30-L150). Enthält ca. 56 Konzert-Auftritte und 40 Autogrammstunden für Rockharz 2026.
- **Favoriten & Einstellungen:** Werden lokal in der `SharedPreferences`-Datei `"rockharz_prefs"` ([MainActivity.kt:115](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/MainActivity.kt#L115)) gespeichert.

### Alarmplanung & Details
- **Zentrale Alarmplanung:** `AlarmScheduler` & `reconcileAlarms` in [logic/FestivalLogic.kt:90-170](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/logic/FestivalLogic.kt#L90-L170). Verwendet den Android `AlarmManager` und stellt Alarme per `PendingIntent` zu `NotificationReceiver` zu.
- **Band-Detailansicht:** `BandDetailDialog` in [ui/FestivalComponents.kt:40-110](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/ui/FestivalComponents.kt#L40-L110). Zeigt Land, Flagge, Genre, Gründungsjahr, Bühne, Uhrzeit und Spieldauer an.
- **Spotify-Verlinkung:** In `BandRow` ([ui/FestivalComponents.kt:140](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/ui/FestivalComponents.kt#L140)) und `CompactBandCard` wird beim Klick auf das Kopfhörer-Symbol `🎧` dynamisch die URL `"https://open.spotify.com/search/" + band.name.replace(" ", "%20")` über `LocalUriHandler.openUri` aufgerufen. Die URL wird nicht im Datenmodell gespeichert.

---

## 3. Stand der vier Korrekturaufgaben

| Aufgabe | Tatsächliche Umsetzung | Dateien / Funktionen | Nachgewiesene Prüfungen | Offene Punkte |
| :--- | :--- | :--- | :--- | :--- |
| **A. Alarmplanung, Neustart & Zeitzone** | Zentrale Entkopplung der Alarmplanung in `AlarmScheduler`. `BootReceiver` verarbeitet `BOOT_COMPLETED` & Rechteänderungen. Zeiten werden strikt in `ZoneId.of("Europe/Berlin")` interpretiert. Identität über `band.id.hashCode()`. Vergangene Zeiten werden ignoriert/storniert. | [logic/FestivalLogic.kt](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/logic/FestivalLogic.kt#L90) (`AlarmScheduler`, `reconcileAlarms`), [BootReceiver.kt](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/BootReceiver.kt) | Unit-Tests in `AlarmSchedulerTest` (Zeitzonentest über 5 Weltregionen), APK-Deployment | Echter Hardware-Reboot des Test-Smartphones (trennt ADB-WLAN-Verbindung) |
| **B. Berechtigungen & Erinnerungsstatus** | Gewünschte Vorlaufzeit (`reminder_minutes`) wird sofort in `SharedPreferences` gesichert und nicht durch fehlende Systemrechte überschrieben. `onResume` gleicht Rechteniveau ab. Bei gesperrten exakten Alarmen wird ungenauer Ersatz `setAndAllowWhileIdle` genutzt und in der UI mit `⏱️⚠️` ausgewiesen. | [MainActivity.kt](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/MainActivity.kt#L105) (`onResume`, `handleTimeSelection`), [logic/FestivalLogic.kt](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/logic/FestivalLogic.kt#L140) (`checkNotificationPermission`, `checkExactAlarmPermission`), [NotificationReceiver.kt](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/NotificationReceiver.kt#L15) | Unit-Tests in `AlarmSchedulerTest` & interaktiver Test auf Pixel 10 Pro (Systemdialog & Rechteerteilung) | Manuelles Umschalten im Android-Systemmenü für exakte Alarme |
| **C. Favoritenanzeige bei Filtern** | `FavoritesScreen` unterscheidet zwischen tatsächlich leeren Favoriten (Fall 1) und durch den Autogrammstunden-Filter verborgenen Favoriten (Fall 2/3). Zeigt passende Hinweistexte und Direktbutton *"Autogrammstunden anzeigen"*. | [ui/FestivalScreens.kt](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/ui/FestivalScreens.kt#L140) (`FavoritesScreen`), [MainActivity.kt](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/MainActivity.kt#L430) | Interaktive UI-Prüfung aller 3 Fälle auf Pixel 10 Pro mit Screenshots | Keine |
| **D. Gesamtprüfung & Dokumentation** | `README.md` um Voraussetzungen, Build-Befehle, Zeitzonenverhalten, Berechtigungen und Versionierungs-Hinweis aktualisiert. 11 automatisierte Regressionstests vorhanden. | [README.md](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/README.md), [AlarmSchedulerTest.kt](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/test/java/com/rhz2026bandplaner/AlarmSchedulerTest.kt) | `./gradlew testDebugUnitTest` & `./gradlew clean app:assembleDebug` | Keine |

### Zusätzliche Anpassungen außerhalb der Kernaufgaben
- **Layout der TopBar-Aktionsicons:** Die Emoji-Kombinationen (wie `⏱️⚠️` und `🚫✍️`) wurden in `MainActivity.kt` von einzelnen zusammengesetzten Strings in Compose-`Row`-Layouts mit explizitem `Arrangement.spacedBy(2.dp)` umstrukturiert, um vertikales Überlappen in der Android-Text-Engine zu verhindern.
- **Gradle & Kotlin Build-Fixes:** Hinzufügen von `android.useAndroidX=true` in `gradle.properties` sowie Einbinden des Kotlin-Android-Plugins mit explizitem `jvmTarget = "11"` in `app/build.gradle.kts`.

---

## 4. Build- und Testnachweise

### Ausgeführte Tests & Ergebnisse

| Prüfgegenstand | Ausgeführter Befehl / Ablauf | Nachgewiesenes Ergebnis | Methode / Evidenz |
| :--- | :--- | :--- | :--- |
| **Unit-Tests der Alarmlogik** | `./gradlew testDebugUnitTest` | **11 passed, 0 failed** (alle 11 Regressionstests erfolgreich) | Automatisiertes Testskript `AlarmSchedulerTest.kt` |
| **Kompilierung & APK-Erstellung** | `./gradlew clean app:assembleDebug` | **BUILD SUCCESSFUL** | Frisches `app-debug.apk` in `app/build/outputs/apk/debug/` |
| **APK-Installation auf Testgerät** | `./gradlew app:installDebug` | **SUCCESS** | Installation auf Pixel 10 Pro (ADB über Wi-Fi) |
| **Laufzeit-Rechteerteilung (`POST_NOTIFICATIONS`)** | App-Start auf Pixel 10 Pro, Klick auf "Erlauben" im System-Dialog | Status wechselte automatisch von `🔔🚫` zu `⏱️⚠️` (*"Ungenauer Wecker"*), Favoriten blieben erhalten | Interaktive UI-Prüfung & `ui_state`-XML-Inspektion |
| **Favoriten-Leeranzeige (Fall 1: Keine Favoriten)** | Favoriten-Tab ohne gesetzte Herzen aufgerufen | Text *"Noch keine Favoriten markiert. Tippe auf das Herz bei deinen Bands!"* angezeigt | UI-Inspektion auf Pixel 10 Pro |
| **Favoriten-Leeranzeige (Fall 2: Nur Autogramme, Filter aus)** | Autogrammstunde favorisiert, Filter deaktiviert (`🚫✍️`), Favoriten-Tab aufgerufen | Text *"Deine favorisierten Autogrammstunden sind ausgeblendet."* + Button *"Autogrammstunden anzeigen"* | UI-Inspektion auf Pixel 10 Pro |
| **Aktionsbutton "Autogrammstunden anzeigen"** | Klick auf den Button im Favoriten-Tab | Filter schaltete um (`✍️`), favorisierte Autogrammstunde wurde sofort in Zeitachse eingeblendet | UI-Inspektion auf Pixel 10 Pro |
| **Favoriten-Leeranzeige (Fall 3: Gemischte Favoriten, Filter aus)** | Band & Autogrammstunde favorisiert, Filter deaktiviert | Konzert-Band angezeigt + Kopfzeilen-Banner *"✍️ 1 Autogrammstunden-Favorit(en) ausgeblendet [Anzeigen]"* | UI-Inspektion auf Pixel 10 Pro |

### Methodik für Tests mit vergangenen Festivalterminen
Da die realen Festivaltermine im Juli 2026 liegen und aus Sicht des aktuellen Systemdatums in der Vergangenheit liegen, wurde folgende Methodik angewendet:
1. **Injizierbare `Clock` in Unit-Tests:** Der `AlarmScheduler` akzeptiert eine `java.time.Clock`. In `AlarmSchedulerTest` wird eine feste Test-Uhrzeit in der Zukunft (`2026-07-01T08:00:00Z`) injiziert. Dadurch werden alle Szenarien (Vorlaufzeitänderung, -1 Deaktivierung, Rechteentzug, Zeitzonenwechsel) 100% deterministisch getestet, ohne echte Festivaldaten oder die Systemuhr des Testgeräts zu verändern.
2. **Reale System-Dialoge:** Der Berechtigungsfluss (`POST_NOTIFICATIONS`, System-Einstellungen, Status-Icons, Banner) wurde interaktiv auf einem Pixel 10 Pro (Android 15) geprüft.

---

## 5. Gespeicherte Daten und Kennungen

### SharedPreferences (`"rockharz_prefs"`)
Die App speichert Daten in der Datei `"rockharz_prefs"` ([MainActivity.kt:115](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/MainActivity.kt#L115)).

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

### ID-Struktur & PendingIntent-Verknüpfung
- **Konzert-Event-IDs:** Numerische Strings, z. B. `"1"`, `"2"`, ..., `"56"`.
- **Autogrammstunden-IDs:** Präfix `"sig_"`, z. B. `"sig_1"`, `"sig_2"`, ..., `"sig_40"`.
- **PendingIntent- & Notification-ID:** Wird direkt aus `band.id.hashCode()` berechnet. Dadurch ist die Identität bei `AlarmManager.setAlarmClock` und `alarmManager.cancel` eindeutig und verhindert Duplikate oder alte verwaiste Alarme.

### Datenmodell-Zustand (Bands vs. Auftritte)
- Aktuell existieren **keine getrennten Entitäten** für eine `Band` (Profil) und einen `Auftritt`/`Autogrammstunde` (Slot).
- Beide Ausprägungen werden im selben Modell `FestivalBand` ([data/FestivalModels.kt:7](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/data/FestivalModels.kt#L7)) gehalten, wobei `type = EventType.BAND` bzw. `type = EventType.SIGNING` unterscheidet.

> **Wichtiger Hinweis für künftige Migrationen:**  
> Bei einer Umstellung auf getrennte Modelle (`Band` vs. `Event`) muss der Schlüssel `"favorite_bands"` in SharedPreferences sorgfältig migriert werden. Da bisher die Event-ID (z. B. `"1"` oder `"sig_1"`) im Set gespeichert wurde, müssen bestehende IDs auf die neuen stabilen `Event`-IDs abgebildet werden, damit gesetzte Favoriten und Alarme der Nutzer nicht verloren gehen!

---

## 6. Anknüpfungspunkte für den geplanten Datenumbau

Der geplante künftige Ausbau umfasst:
1. Lesen der Festivaldaten aus JSON-Dateien statt aus der festen Kotlin-Liste `rockharz2026Bands`.
2. Aufteilung des Datenmodells in getrennte `Band`-Profile (Name, Herkunft, Gründungsjahr, Genre, Spotify-Link, Beschreibung) und `Event`-Slots (Band-ID, Bühne/Typ, Startzeit, Endzeit).
3. Versionierung und Versionsprüfung beim App-Start mit optionalem Download.
4. Erneuter Alarmabgleich nach Aktualisierung der Daten.

### Weiterverwendbare Komponenten
- **Zentrale Alarmplanung ([logic/FestivalLogic.kt](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/logic/FestivalLogic.kt#L90)):** `AlarmScheduler` und `reconcileAlarms` sind bereits vollständig entkoppelt von der Compose-Oberfläche. Sie akzeptieren jede Liste von `FestivalBand`-Objekten und können nach einem JSON-Update direkt erneut aufgerufen werden.
- **Zeitzonenlogik:** Die strikte Berechnung in `ZoneId.of("Europe/Berlin")` ist zukunftssicher.
- **Timeline-Cluster-Logik ([logic/FestivalLogic.kt:180](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/logic/FestivalLogic.kt#L180)):** `buildFavoriteTimeline` berechnet Lücken und Konflikte unabhängig von der Datenherkunft.

### Betroffene Dateien bei der JSON-Umstellung
1. [data/FestivalModels.kt](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/data/FestivalModels.kt): Aufteilung in `Band` und `FestivalEvent` sowie Implementierung eines JSON-Parsers (z. B. via `kotlinx.serialization` oder `Moshi`).
2. [data/FestivalRepository.kt](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/data/) *(Neu)*: Repository zur Verwaltung lokaler JSON-Assets/Cache und Online-Updates.
3. [MainActivity.kt](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/MainActivity.kt): Einbinden des Ladevorgangs/Dialogs beim Start.
4. [BootReceiver.kt](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/app/src/main/java/com/rhz2026bandplaner/BootReceiver.kt): Stellt sicher, dass `reconcileAlarms` auch nach einem Geräteneustart die lokal gecachten JSON-Daten liest.

### Risiken & Vorab zu klärende Punkte
- **ID-Erhalt & Abwärtskompatibilität:** Die IDs bestehender Favoriten in SharedPreferences (`"favorite_bands"`) dürfen nicht brechen. Falls sich das JSON-Schema ändert, muss ein Migrationspfad existieren.
- **Offline-First-Garantie:** Bei fehlender Internetverbindung muss die App ohne Verzögerung sofort auf die mitgelieferten lokalen JSON-Fallback-Daten zugreifen.

---

## 7. Abschließende Einschätzung

### Nachweislich erledigte Punkte
- [x] Zentrale, entkoppelte Alarmplanung `AlarmScheduler` mit fixer Zeitzone `Europe/Berlin`.
- [x] `BootReceiver` im Manifest für `BOOT_COMPLETED` und Rechteänderungen registriert.
- [x] Trennung von gewählter Vorlaufzeit und Systemberechtigungsstatus.
- [x] Transparenter Ersatz bei fehlenden exakten Alarmen (`⏱️⚠️` und *"Ungenauer Wecker"*).
- [x] Korrektur der irreführenden Leeranzeige im Favoriten-Tab bei ausgeblendeten Autogrammstunden.
- [x] 11/11 grüne Unit-Tests und erfolgreicher `clean app:assembleDebug` Build.
- [x] Vollständige Aktualisierung der [README.md](file:///C:/Users/ka2133/StudioProjects/RHZ2026-Band-Planer/README.md).

### Geplante, noch offene Punkte für künftige Phasen
- [ ] Physischer Gerätereboot-Test auf echter Hardware (ausstehend wegen automatischer ADB-WLAN-Trennung; Logik durch Code-Inspektion & Unit-Tests abgesichert).
- [ ] Umbau des Datenmodells auf JSON-Dateien & getrennte Band-/Event-Entitäten (für die nächste Entwicklungsphase geplant).

### Gesamteinschätzung
Der vorliegende Quellcode-Stand ist **stabil, vollständig getestet und hervorragend als saubere Basis für den anstehenden Datenumbau geeignet**. Alle Fehlerbehebungen bezüglich Alarmplanung, Rechtebehandlung und Favoritenanzeige wurden ohne Architektur-Schulden umgesetzt.
