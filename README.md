# Rockharz 2026 - Band Planer

Inoffizieller Planer für das Rockharz 2026. Running Order, Wecker und Favoriten.

<img width="300" height="300" alt="App Icon" src="https://github.com/user-attachments/assets/f6886d3e-e20c-4c1c-b2c0-f067e5beea47" />

Kostenlos, werbefrei & Open-Source!

Der **Rockharz 2026 Band Planer** ist ein inoffizielles, privates Fan-Projekt zur stressfreien Organisation deiner Konzert- und Autogrammstunden-Besuche auf dem Festivalgelände. Die App steht in keiner Verbindung zum Rockharz Festival oder den offiziellen Veranstaltern. Sie verzichtet auf unnötigen Ballast und läuft komplett offline.

---

## 📋 Features

- **Running Order:** Kompakte Übersicht von Mittwoch bis Samstag, komfortabel pro Tag ein- und ausklappbar.
- **Konzert- & Autogrammstunden-Favoriten:** Markiere Bands und Autogrammstunden separat per Herz-Symbol als Favoriten.
- **Flexibler Anzeigefilter:** Über das Stift-Icon (`✍️` / `🚫✍️`) lassen sich Autogrammstunden ein- und ausblenden.
- **Intelligenter Favoritenbereich:** Bei ausgeblendeten Autogrammstunden informiert die App transparent über verborgene Favoriten und bietet einen Direktbutton zum Einblenden an.
- **Pausen-Rechner:** Automatische Berechnung und Anzeige von Freizeit-Pausen zwischen deinen Favoriten.
- **Zentrale Alarmplanung & Band-Wecker:** Lokale Push-Benachrichtigung 5, 10, 15 oder 30 Minuten vor dem Auftritt. Der Wert `-1` deaktiviert die Erinnerungen explizit.
- **Entkoppeltes `showIntent`:** Das Antippen der Uhr-Anzeige im System öffnet die App ([MainActivity.kt](app/src/main/java/com/rhz2026bandplaner/MainActivity.kt)), ohne Benachrichtigungen auszulösen.
- **Dynamische Benachrichtigungstexte:** Vor Beginn wird die Startzeit genannt; bei verspäteter Zustellung wird angezeigt, dass das Event bereits läuft. Nach Ende wird die Benachrichtigung unterdrückt.
- **Gezielte Kanalprüfung (`rockharz_alerts`):** Erkennt gesperrte Benachrichtigungskanäle und bietet Direktlinks zu den spezifischen Kanal-Einstellungen.
- **Automatische Wiederherstellung:** Nach einem Geräteneustart (`BOOT_COMPLETED`) oder nach Berechtigungsänderungen werden alle Wecker automatisch neu eingeplant.
- **Feste Zeitzone (`Europe/Berlin`):** Auslösezeiten werden strikt in der Festival-Zeitzone berechnet. Die eingestellte Gerätezeitzone verändert die tatsächlichen Alarmzeitpunkte nicht.
- **Reinhör-Feature:** Tippe auf den Kopfhörer neben einer Band, um zur Spotify-Suche zu gelangen (Netzwerkverbindung erforderlich).
- **Design:** Augenschonender Dunkelmodus für nachts & heller Natur-Grün-Look für die Sonne.

---

## 🔐 Berechtigungen & Verhalten bei fehlender Freigabe

1. **Benachrichtigungsberechtigung (`POST_NOTIFICATIONS` ab API 33 & Kanal `rockharz_alerts`):**
   - Die vom Nutzer gewählte Vorlaufzeit wird dauerhaft in den SharedPreferences gespeichert – auch wenn die Systemberechtigung noch fehlt.
   - Bei gesperrten Benachrichtigungen oder gesperrtem Kanal weist die App in der Statusleiste (`🔔🚫`) und über eine Warnleiste darauf hin.
   - Nach nachträglicher Freigabe werden alle gespeicherten Favoriten automatisch mit der gewünschten Vorlaufzeit eingeplant, ohne dass Favoriten erneut angetippt werden müssen.
2. **Exakte Alarme (`SCHEDULE_EXACT_ALARM` ab API 31):**
   - Fehlt die Sonderfreigabe für exakte Alarme, verwendet die App automatisch den ungenauen Systemersatz (`setAndAllowWhileIdle`).
   - Die Oberfläche zeigt ehrlich an: *"Ungenauer Wecker (kann verzögert werden) ⚠️"* und bietet eine Aktion zur Freigabe über die Android-Systemeinstellungen (`ACTION_REQUEST_SCHEDULE_EXACT_ALARM`) an.
3. **Resilienz:**
   - Sämtliche Zugriffe auf den `AlarmManager` und den `NotificationManager` sind gegen `SecurityException` geschützt. Bei nachträglichem Entzug von Rechten stürzt die App nicht ab, sondern gleicht ihren Zustand beim nächsten Aufruf ab.

---

## 🛠️ Lokaler Debug-Build & Entwicklerhinweise

### Voraussetzungen
- **JDK (Gradle Daemon):** JDK 21 / JDK 17
- **Bytecode-Ziel:** Java 11 / JVM 11 (`KotlinCompile.compilerOptions.jvmTarget = JVM_11`)
- **Android SDK:** `compileSdk = 37` (Latest Preview/SDK Level), `targetSdk = 37`, `minSdk = 26` (Android 8.0 Oreo)
- **Gradle:** Gradle Wrapper Version `9.6.0` (AGP `9.5.3`, Kotlin `2.2.10`)

### Build- & Test-Befehle

- **Unit-Tests ausführen:**
  ```bash
  ./gradlew testDebugUnitTest
  ```
- **Debug-APK bauen:**
  ```bash
  ./gradlew assembleDebug
  ```
- **Frisches APK auf verbundenes Gerät/Emulator installieren:**
  ```bash
  ./gradlew clean app:installDebug
  ```

---

## 🧪 Testen von Erinnerungen mit vergangenen Festivalterminen

Da die echten Festivaltermine im Projekt im Juli 2026 liegen und aus Sicht eines aktuellen Systemdatums in der Vergangenheit liegen, ist der Testablauf wie folgt aufgebaut:

1. **Automatisierte Unit-Tests (`AlarmSchedulerTest`):**
   - Der `AlarmScheduler` verwendet eine injizierbare `java.time.Clock`. In den Unit-Tests wird eine feste `Clock` in der Zukunft (z. B. 01. Juli 2026, 10:00 Uhr Berlin-Zeit) vorgegeben, sodass alle Berechnungen, Filterungen, Zeitzonenwechsel und Freigabeabläufe vollständig deterministisch automatisiert getestet werden (16 Unit-Tests insgesamt im Projekt).
2. **Manuelle Zustelltests auf Geräten/Emulatoren:**
   - Für echte Benachrichtigungstests auf einem Testgerät können isolierte Test-Events mit einer zukünftigen Startzeit genutzt werden, ohne die mitgelieferten Festivaldaten zu verändern. Ein neustartbeständiger Debug-Testtermin ist für den nächsten Ausbauschritt vorgesehen.

---

## ℹ️ Technische Versionsangaben & Repository-Stand

- **`versionName` (in [app/build.gradle.kts](app/build.gradle.kts)):** `1.3.0-beta.2`
- **`versionCode`:** `14`
- **`compileSdk` / `targetSdk`:** `37`
- **`minSdk`:** `26`
- **Review-Branch:** `review/korrekturen-1-4`
- **Prüfstand Git-Tag:** `v1.3.0-beta.2`

---

## ⚖️ Rechtlicher Hinweis

Als rechtes Fan-Projekt steht die App in keiner offiziellen Verbindung zum Rockharz Festival oder dessen Veranstaltern. Alle Angaben ohne Gewähr!
