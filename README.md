# Rockharz 2026 - Band Planer

Inoffizieller Android-Planer für ROCKHARZ ab 2026 mit Running Order, Konzert- und Autogrammfavoriten sowie lokalen Erinnerungen.

<img width="300" height="300" alt="App Icon" src="https://github.com/user-attachments/assets/f6886d3e-e20c-4c1c-b2c0-f067e5beea47" />

Kostenlos, werbefrei & Open-Source!

Der **Rockharz 2026 Band Planer** ist ein inoffizielles, privates Fan-Projekt zur stressfreien Organisation deiner Konzert- und Autogrammstunden-Besuche auf dem Festivalgelände. Die App steht in keiner Verbindung zum Rockharz Festival oder den offiziellen Veranstaltern. Sie verzichtet auf unnötigen Ballast und läuft komplett offline.

---

## Bandbilder in 1.4.0-alpha.14

Die normale App enthält Fotos für 20 von 58 Profilen aus 2026 und 22 von 50 aus 2027. Fotos und Lizenzinformationen lassen sich auch offline öffnen. Bei offenen Bildrechten erscheint ein Platzhalter. 2025 gehört ausschließlich zur Archiv-Test-App. Die unabhängige Abnahme vom 13. Dezember 2026 ist im [Testplan](docs/TESTPLAN.md) dokumentiert.

## Funktionen

- **Running Order:** Kompakte Übersicht von Mittwoch bis Samstag, komfortabel pro Tag ein- und ausklappbar.
- **Konzert- & Autogrammstunden-Favoriten:** Markiere Bands und Autogrammstunden separat per Herz-Symbol als Favoriten.
- **Flexibler Anzeigefilter:** Über das Stift-Icon (`✍️` / `🚫✍️`) lassen sich Autogrammstunden ein- und ausblenden.
- **Favoritenfilter:** Autogrammstunden lassen sich getrennt von Konzerten einblenden. Ein deutlicherer Hinweis für gemischte Favoritenlisten ist im Fahrplan vorgemerkt.
- **Pausen-Rechner:** Automatische Berechnung und Anzeige von Freizeit-Pausen zwischen deinen Favoriten.
- **Zentrale Alarmplanung & Band-Wecker:** Lokale Push-Benachrichtigung 5, 10, 15 oder 30 Minuten vor dem Auftritt. Der Wert `-1` deaktiviert die Erinnerungen explizit.
- **Entkoppeltes `showIntent`:** Das Antippen der Uhr-Anzeige im System öffnet die App ([MainActivity.kt](app/src/main/java/com/rhz2026bandplaner/MainActivity.kt)), ohne Benachrichtigungen auszulösen.
- **Dynamische Benachrichtigungstexte:** Vor Beginn wird die Startzeit genannt; bei verspäteter Zustellung wird angezeigt, dass das Event bereits läuft. Nach Ende wird die Benachrichtigung unterdrückt.
- **Gezielte Kanalprüfung (`rockharz_alerts`):** Erkennt gesperrte Benachrichtigungskanäle und bietet Direktlinks zu den spezifischen Kanal-Einstellungen.
- **Automatische Wiederherstellung (Getestet auf physischer Hardware):** Nach einem echten Geräteneustart (`BOOT_COMPLETED`) stellt `BootReceiver` alle exakten Wecker vollautomatisch **vor jedem App-Start** im System-`AlarmManager` wieder her.
- **Feste Zeitzone (`Europe/Berlin`):** Auslösezeiten werden strikt in der Festival-Zeitzone berechnet. Die eingestellte Gerätezeitzone verändert die tatsächlichen Alarmzeitpunkte nicht.
- **Spotify:** Das Kopfhörersymbol öffnet das verifizierte Künstlerprofil oder bei offener Zuordnung die Spotify-Suche.
- **Design:** Augenschonender Dunkelmodus für nachts & heller Natur-Grün-Look für die Sonne.

---

## 🔐 Berechtigungen & Verifiziertes Verhalten

1. **Benachrichtigungsberechtigung (`POST_NOTIFICATIONS` ab API 33 & Kanal `rockharz_alerts`):**
   - Die vom Nutzer gewählte Vorlaufzeit wird dauerhaft in den SharedPreferences gespeichert – auch wenn die Systemberechtigung noch fehlt.
   - Bei gesperrten Benachrichtigungen oder gesperrtem Kanal weist die App in der Statusleiste (`🔔🚫`) und über eine Warnleiste darauf hin.
   - Nach nachträglicher Freigabe werden alle gespeicherten Favoriten automatisch mit der gewünschten Vorlaufzeit eingeplant.
2. **Exakte Alarme (`SCHEDULE_EXACT_ALARM` ab API 31):**
   - Fehlt die Sonderfreigabe für exakte Alarme, verwendet die App automatisch den ungenauen Systemersatz (`setAndAllowWhileIdle`).
   - Die Oberfläche zeigt ehrlich an: *"Ungenauer Wecker (kann verzögert werden) ⚠️"* und bietet eine Aktion zur Freigabe über die Android-Systemeinstellungen an. Nach Wiedererteilung plant das System exakte Alarme automatisch neu.
3. **Resilienz:**
   - Sämtliche Zugriffe auf den `AlarmManager` und den `NotificationManager` sind gegen `SecurityException` geschützt.

---

## 🛠️ Lokaler Debug-Build & Entwicklerhinweise

### Voraussetzungen
- **JDK (Gradle Daemon):** JDK 21 / JDK 17
- **Bytecode-Ziel:** Java 11 / JVM 11 (`KotlinCompile.compilerOptions.jvmTarget = JVM_11`)
- **Android SDK:** `compileSdk = 37`, `targetSdk = 37`, `minSdk = 26` (Android 8.0 Oreo)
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

## ℹ️ Technische Versionsangaben & Repository-Stand

- **App-Version:** `1.4.0-alpha.14` (Phase 09E)
- **`versionCode`:** `28`
- **`compileSdk` / `targetSdk`:** `37`
- **`minSdk`:** `26`
- **Aktiver Entwicklungs-Branch:** `feature/festival-years-dynamic-data`
- **Letzter stabiler Git-Tag (historisch):** `v1.3.0-beta.2` (`versionCode = 14`, unverändert)

---

## ⚖️ Rechtlicher Hinweis

Als inoffizielles Fan-Projekt steht die App in keiner offiziellen Verbindung zum Rockharz Festival oder dessen Veranstaltern. Alle Angaben ohne Gewähr!
