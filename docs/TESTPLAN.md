# Testplan: RHZ Band Planer (Multi-Year & Dynamic Data)

Dieses Dokument beschreibt die Teststrategie und Testfälle für die phasenweise Entwicklung des jahresübergreifenden Festivalplaners.

---

## 1. Testbereiche & Abdeckung

### A. Datenmodell, IDs & Persistenz (Phase 01, Phase 01b.2 & Phase 01b.3)
- [x] **Eindeutige Band- & Event-IDs:** `StableIdGenerator` erzeugt stabile Slugs und `AlarmIdRegistry` garantiert kollisionsfreie 31-Bit Notification-IDs.
- [x] **Fester Identitätsbestand:** `Legacy2026IdentitySeed` definiert unmodifiable Sammlungen für genau 58 Künstleridentitäten und 96 Event-Identitäten.
- [x] **Schema-Validierung & Vorab-Prüfung:** `FavoritesMigrationHelper` und `FestivalDataValidator` sichern ab, dass unvollständige Mappings (< 96 Einträge), zusätzliche Einträge (> 96 Einträge), vertauschte Ziel-IDs oder doppelte Alt-IDs vor Map-Konvertierung strikt abgelehnt werden und die Migration abbrechen (`IllegalStateException`).
- [x] **Disambiguierung:** Gleichnamige Bands erhalten Suffixe (z. B. `band_custom_uk`).
- [x] **Mitternacht-Auftritte:** Start vor Mitternacht und Ende nach Mitternacht werden korrekt verarbeitet.
- [x] **Inkomplette Events:** Ankündigungen ohne Zeiten sind zugelassen, aber als `isAlarmEligible = false` gekennzeichnet.
- [x] **Absagen & Ersatzbands:** Abgesagte Events sind nicht alarmfähig; Ersatzbands erhalten eigene IDs.
- [x] **Gehärtete Favoriten-Migration & Konfliktbehandlung:** `FavoritesMigrationHelper` behandelt historische Alt-IDs `21` und `24` bei unbekannter Herkunft (`migrateLegacyUserFavorites`) als Konflikte, weist sie nicht automatisch zu, übergibt Konfliktkandidaten in `conflictCandidates` und wahrt vollständige Idempotenz.
- [x] **Persistentes Alarm-ID-Register (`AlarmIdRegistry`):**
  - Wiederherstellung originaler IDs nach Instanz-Neuerstellung und veränderten Ladereihenfolgen.
  - Erkennung und Ablehnung beschädigter Speicherstände.
  - Absicherung gegen Schreibfehler durch dauerhafte Prozess-Sperre (`lockedStorageIds`).
  - Idempotente Behandlung identischer Zuordnungen.
  - Vollständige Speicherisolation zwischen flüchtigem In-Memory-Register und persistentem Speicher.
  - Prozessweite Thread-Sicherheit unter parallelem Zugriff mehrerer Threads.

### B. Multi-Year & Archiv (Phase 03 & 04)
- **Jahres-Wechsel:** Umschalten zwischen 2026 und 2027 passt UI und Liste sofort an.
- **Favoriten-Isolierung:** Markieren von Favoriten in 2027 beeinflusst die Favoriten von 2026 nicht.
- **Archiv-Schutz:** Für vergangene Veranstaltungen werden keine Alarme eingeplant.

### C. Bandprofile & Medien (Phase 05)
- **Detail-Anzeige:** Antippen zeigt Herkunft, Genre, Beschreibung, Gründungsjahr und Bilder.
- **Vollbild & Zoom:** Wisch- und Pinch-to-Zoom Gesten im Bildbetrachter.
- **Offline-Cache:** Nach einmaligem Laden sind Bilder offline aus dem Cache verfügbar. Bei Netzwerkfehler wird ein Platzhalter angezeigt.

### D. Themes & Live-Editor (Phase 06)
- **Hell/Dunkel:** Kurzes Tippen schaltet zuverlässig um.
- **Jahres-Presets:** Automatischer Theme-Wechsel beim Wechsel des Festivaljahres.
- **Manuelles Theme:** Manuelle Farbwahl bleibt jahresübergreifend bestehen, bis Automatik gewählt wird.

### E. Datenchecker & Änderungshistorie (Phase 07 & 08)
- **Schema-Prüfung:** Fehlerhafte Feeds werden von der App abgelehnt; der letzte valide Datenstand bleibt erhalten.
- **Änderungserkennung:** Neue Bands, Absagen und Zeitverschiebungen erzeugen optische Hinweise und Changelog-Einträge.
- **Resilienz:** Ein einzelner fehlgeschlagener HTTP-Request führt nicht fälschlicherweise zum Markieren von Absagen.

### F. Alarmplanung & BootReceiver (Phase 09 & 10)
- **Rescheduling:** Zeitverschiebungen aktualisieren geplante Alarme im `AlarmManager` (alt stornieren, neu planen).
- **Absagen:** Absagen stornieren Alarme.
- **Geräteneustart:** `BootReceiver` stellt alle Alarme nach `BOOT_COMPLETED` exakt wieder her.
- **Isolierung:** Das Betrachten von Archivjahren storniert keine zukünftigen Alarme.

---

## 2. Test-Durchführung & Test-Suites
- **Automatisierte Unit-Tests:** Begleiten jede Phase (`./gradlew testDebugUnitTest`).
- **Aktueller Teststand (Phase 01b.3): 153 Unit-Tests passed, 0 failed:**
  - `FavoritesMigrationFinalRegressionTest.kt` (19 Tests)
  - `FavoritesMigrationRegressionTest.kt` (14 Tests)
  - `FavoritesMigrationSafetyTest.kt` (10 Tests)
  - `CentralIdRegistryRegressionTest.kt` (18 Tests)
  - `FestivalDataModelTest.kt` (33 Tests)
  - `AlarmSchedulerTest.kt` (15 Tests)
  - `AlarmIdRegistryPersistenceTest.kt` (9 Tests)
  - `AlarmIdRegistrySafetyTest.kt` (10 Tests)
  - `AlarmIdRegistryAdapterRegressionTest.kt` (7 Tests)
  - `AlarmIdRegistryFinalRegressionTest.kt` (6 Tests)
  - `AlarmIdRegistryRegressionTest.kt` (7 Tests)
  - `ExampleUnitTest.kt` (1 Test)
- **Build-Varianten-Tests:** `./gradlew clean app:assembleDebug app:assembleRelease`.
- **Gerätetests:** Manuelle und skriptgestützte Prüfungen auf echten Testgeräten in Phase 10.
