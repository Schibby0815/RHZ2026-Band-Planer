# Technischer Übergabebericht: RHZ2026-Band-Planer

## Übergabe zum Abschluss von Phase 09F

Der Entwicklungscommit [f868fb9](https://github.com/Schibby0815/RHZ2026-Band-Planer/commit/f868fb997a27555a2ef8f807eb0844e730432201) umfasst 32 Dateien. Der gezielte [master-Commit ddbca29](https://github.com/Schibby0815/RHZ2026-Band-Planer/commit/ddbca294759faf64491fa4784b68ddbe5de037c5) änderte 20 der 96 Inventardateien. Alle Git-Objekt-IDs und SHA-256 stimmen paarweise überein. Das Abschlussverzeichnis enthält die beiden Testprotokolle, den Vorher-/Nachher-Vergleich des Checkpoints, das Originalarchiv und die vollständige Dateiliste. [Manueller Funktionstest 49355191308](https://github.com/Schibby0815/RHZ2026-Band-Planer/actions/runs/49355191308).

Die unabhängige redaktionelle Abnahme umfasst 196 Python-Tests, 167 isolierte Tests, 166 Vergleichsszenarien, 27 zusätzliche Registerprüfungen und 96 geprüfte Inventardateien. Die V2-Fassungen der Artikel 81963, 84272 und 85016 sind freigegeben. Ihre 29, 10 und 11 Künstler decken alle 50 Zuordnungen ab. Inhaltlich geänderte Fassungen erhalten einen neuen Prüfauftrag.

Der erste automatische Monitorlauf auf `master` wurde am 14.12.2026 unabhängig abgenommen. Er lief von 05:25:30 bis 05:27:23 Uhr MEZ. 58 Tests bestanden, sechs Quellen antworteten, alle 50 Künstler wurden erkannt. Es gab keine Programmänderung, neue Beobachtung oder Paketerzeugung. Berichtsarchiv und Checkpoint in Issue #1 wurden unabhängig verifiziert. [Zeitplanlauf 49212196934](https://github.com/Schibby0815/RHZ2026-Band-Planer/actions/runs/49212196934).

Bei der unabhängigen Kontrolle um 17:04 Uhr MEZ war für 27 fällige Termine ein automatischer Lauf sichtbar. Auch die erneute Abfrage nach 18:51 Uhr MEZ ergab nur diesen Lauf. Ein Abstand zwischen automatischen Ausführungen lässt sich erst mit einem zweiten Start bestimmen. Weitere Startzeiten, neue Autogrammstunden und die tatsächlichen Spielzeiten nach Veröffentlichung der Running Order sind im Betrieb zu prüfen.

Für die Übernahme sind die 96 Pfade aus `docs/phase09f-master-files.txt` verbindlich. Den Workflow am bisherigen Pfad und die übrigen Dateien unter `automation/rockharz-09f/` vergleichen. Für beide Commits Git-Objekt-ID und SHA-256 der gespeicherten Bytes prüfen. Beim manuellen Funktionstest V1-Historie, drei genehmigte V2-Nachfolger, unveränderte Ersterfassung und Paketstatus mit dem vorigen Checkpoint vergleichen.

[Prüfbericht](PHASE_09F_PRUEFBERICHT.md) · [Entwicklungsfahrplan](ENTWICKLUNGSFAHRPLAN.md).

## Übergabestand zum Abschluss von 09E vom 13. Dezember 2026

**Unabhängig technisch und manuell abgenommen am 13. Dezember 2026.** Branch `feature/festival-years-dynamic-data`, Ausgangscommit `b602a78`, Arbeitsversion `1.4.0-alpha.14` (28).

Vor der ersten Änderung wurden 16 geänderte Dateien, 26 unversionierte Dateien und 163 Recherchedateien außerhalb des Repositorys gesichert. Alle 205 ZIP-Einträge wurden einzeln per SHA-256 verglichen. Lokaler Sicherungsname im Dokumente-Ordner: `RHZ-09E-vor-Import-20261213-015404-72aa8f.zip`. SHA-256 `42f75ee07cd08f6a445976883e35eab1af2ea002a85ddb60c529f170a1766926`.

### Einstieg für die Weiterentwicklung

- Bildregister und [Recherchebericht](BILDRECHERCHE_BERICHT.md) enthalten die Jahreszahlen und den Status je Band. 34 neue Freigaben, zwölf konkrete Ablehnungen, 33 visuelle Bestätigungen mit offener redaktioneller Rechteklärung. Bildabdeckung 20/58 (2026) und 22/50 (2027). 2025 bleibt historische Testgrundlage.
- Der lokale Import läuft über `scripts/research_new_bands.py import-review --decisions "<externe gefilterte JSON>" --expected-sha256 c0b6eaaeaff434b4870d2ab66dcd31050b5f2cd67b155b0f3cc5b89c7421e1a0`. Dazu werden die gesicherten Quellmetadaten und Arbeitsvorschauen aus `build/band_image_review` benötigt. Bei fehlender Arbeitsvorschau wird die zum Export gehörende Sicherung geprüft. Der letzte Wiederholungslauf erkannte 34 vorhandene Freigaben und zwölf Ablehnungen. Für 33 offene Fälle meldet die CLI erwartungsgemäß einen von null verschiedenen Rückgabewert. Das Register blieb beim Wiederholungslauf vor Ergänzung des Abnahmevermerks byteidentisch, SHA-256 `c6338b6f7d6cc05fb8f0aa8fd7fc3cda5c8b55ec922ca1a219de4f0a67996365`.
- Die Recherche für neue Bands erzeugt kombinierte Vorschläge für Profil, Spotify und Bildquellen. Gesperrte Quellen und bekannte Prüfsummen werden bei Recherche bzw. Freigabe berücksichtigt. Die Bestandsrecherche überspringt rein historische Jahre. Manuskripte, Prüfliste und nicht freigegebene Vorschaubilder gehören nicht zu den APK-Assets.
- Signierte Testpakete #1–#10 sind gegenüber Git unverändert. Alle 22 Dateien von #11 stimmen bytegenau mit der Sicherung überein. #12 ergänzt 32 Fotos. #13 ergänzt Necrotted und Annisokay nach Abgleich der lokalisierten CC-Lizenzlinks. #14 korrigiert die Metadaten unskalierter Originaldateien, darunter die tatsächlichen 700 × 467 Pixel bei Jinjer. Die früher signierten Stände bleiben erhalten. Neue Testschlüssel wurden nach dem bestehenden Archivverfahren im Speicher erzeugt. In der Archiv-Test-App liegen die öffentlichen Prüfschlüssel.
- Stand am Ende von 09E war 09F als nächste Phase vorgesehen. Die unabhängige [Geräteabnahme](TESTPLAN.md) bestätigte den Erhalt aller 17 ursprünglichen Favoriten und der persönlichen Einstellungen. Die Beobachtungen zur Oberfläche sind im [Fahrplan](ENTWICKLUNGSFAHRPLAN.md) vorgemerkt.

### Automatisierter Nachweis

Python 3.15.2: **61/61** bestanden. Gradle/JVM: **607 Tests in 47 Suites, 605 bestanden, zwei übersprungen, null Fehler**. Die beiden übersprungenen Tests setzen unter Windows die Berechtigung für symbolische Links voraus (`FestivalDataPackageValidatorTest`, `FinalReleaseGateTest`). Die sechs Tests der reparierten 09E-JVM-Klasse sind vollständig gelaufen. Testbericht lokal unter `app/build/reports/tests/testDebugUnitTest/index.html`.

Die Python-Suite wurde mit `python -m unittest discover -s scripts/tests -p "test_*.py"` ausgeführt. Gradle lief offline mit dem JBR von Android Studio und den Tasks `:app:test :app:assembleDebug :app:assembleArchiveTest :app:assembleRelease :app:assembleDebugAndroidTest`. Der AndroidTest-Build erzeugt das Test-APK. Die Instrumentierung bleibt von der Geräteabnahme getrennt.

Die Prüffälle bestätigen ein synthetisches Paket mit 128 Dateien, getrennte Obergrenzen von 50 Kern- und 500 Mediendateien, manipulierte Daten, ungültige Lizenzen, Jahresgrenzen, negative Sichtentscheidung, Wiederaufnahme nach einem Konflikt, doppelte Einspielung, Bildwechsel, Widerruf, Offline-Neustart und Bereinigung. Der lokale Pakettest weist bei #11 → #12 zwölf wiederverwendete und 32 neue Bilddateien nach, bei #12 → #13 44 wiederverwendete und zwei neue, bei #13 → #14 alle 46 wiederverwendet. Favoriten-, Alarm-, Einstellungs- und Designregressionen sind Bestandteil der JVM-Suite. Der unabhängige Gerätetest bestätigte den persönlichen Ausgangszustand nach Entfernung der sechs Testmarkierungen.

| Paket | SHA-256 des signierten Index |
|---|---|
| #11 | `6c22394a1fb70311ec5aa606688e734b3c70effa490639a5308669e4277d2754` |
| #12 | `8fbac0c2b903cd0c0533fb04f4aa59e2166f05a3536c801a8dddfba2e4d521a8` |
| #13 | `68a1de5e3d1a07140fa43bfbc4be937a616e5d37868677503dd4aa299710a5aa` |
| #14 | `797b1a800185f87c52a7d4f7a3c6be49e02629543660a0a6031e1e4ba5c9aa7c` |

**Builds vor der unabhängigen Geräteabnahme**

| Variante | APK relativ zu `app/build/outputs/apk/` | Bytes | SHA-256 |
|---|---|---:|---|
| Debug | `debug/app-debug.apk` | 29741503 | `0662dae72b111a47d247ac8c0230870155a23a9e0d24b3409ecf60b97b37c84a` |
| ArchiveTest | `archiveTest/app-archiveTest.apk` | 64182217 | `003e60ff5f547f962323e10407f0df01d2a12202273240b7243d646346bf22ef` |
| Release (unsigniert) | `release/app-release-unsigned.apk` | 10512973 | `d57bbc163ad7e5964a3c811a1ccc503684004cf8658f44631497647c599efc45` |
| AndroidTest | `androidTest/debug/app-debug-androidTest.apk` | 1210254 | `b9bb64ebbadd5f8c6f7ad248389aeb96e411edc3cec893b20a8cd67a77a66629` |

Der byteweise SHA-256-Abgleich aus den gebauten APKs umfasst 49 Festival-Assets je normaler Variante und 53 in ArchiveTest. Debug und Release enthalten jeweils 42 Fotos und keine Archiv-Fixtures oder Archiv-Prüfschlüssel. Die drei neuen Paketindizes in der Archiv-APK sind byteidentisch mit den signierten Prüffassungen. Release ist unsigniert. Das Projekt wurde weder veröffentlicht noch auf ein Gerät übertragen.

---

## Erneute Abschlussprüfung vor der GitHub-Sicherung

Die vollständige Python-Suite und die Gradle-Ziele wurden erneut ausgeführt, Gradle mit `--rerun-tasks` und ohne Gerätezugriff. 61 Python-Tests bestanden. Die 47 JVM-Suites meldeten 605 bestandene Tests, zwei bekannte Windows-Symlink-Skips und keine Fehler. Alle vier Buildziele waren erfolgreich.

| Variante | APK relativ zu `app/build/outputs/apk/` | Bytes | SHA-256 |
|---|---|---:|---|
| Debug | `debug/app-debug.apk` | 29641253 | `9a593f83105b11e33467e336d3dd3d99df7c5dd77e618f046850fb8f27b092dd` |
| ArchiveTest | `archiveTest/app-archiveTest.apk` | 64180254 | `4899dad3a1746d05c9c653d9a8f32dfc72ee27e004648e7511f6a89bf6af11aa` |
| Release (unsigniert) | `release/app-release-unsigned.apk` | 10512973 | `d57bbc163ad7e5964a3c811a1ccc503684004cf8658f44631497647c599efc45` |
| AndroidTest | `androidTest/debug/app-debug-androidTest.apk` | 1102554 | `157842dbb12f912abd6cb823626b4dfd70a3c185d35124e2b001705369dfea42` |

Die aktuellen APK-Prüfsummen kennzeichnen den Neubau. Je 49 Festivaldateien in Debug und Release sowie 388 Festival- und Testressourcen in ArchiveTest wurden direkt aus den APKs gegen den Projektbestand geprüft. Der Release-Build und die signierten Paketindizes haben dieselben SHA-256-Werte wie vor der Geräteabnahme. Für die neu gebauten Debug-, ArchiveTest- und AndroidTest-APKs gelten die Werte der zweiten Tabelle.

## Historische Übergabe vom 2. Dezember 2026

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
