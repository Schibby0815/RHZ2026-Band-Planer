# Datenarchitektur: Ist-Zustand & Architekturentscheidungen

Dieses Dokument beschreibt die aktuelle Datenstruktur der App sowie die offenen Architekturentscheidungen für die anstehende Phase 01.

---

## 1. Aktueller Ist-Zustand (1.3.0-beta.2 / Phase 00)

### Aktuelles Datenmodell (`app/src/main/java/com/rhz2026bandplaner/data/FestivalModels.kt`)
Im aktuellen Stand existiert eine einzige Datenklasse `FestivalBand`, die sowohl Konzertauftritte als auch Autogrammstunden repräsentiert:

```kotlin
enum class EventType {
    BAND,
    SIGNING
}

data class FestivalBand(
    val id: String,                  // z.B. "1" bis "56" oder "sig_1" bis "sig_40"
    val name: String,                // Name der Band
    val stage: String,               // z.B. "Dark Stage", "Rock Stage" oder "Autogrammstunde"
    val startTime: LocalDateTime,    // Startzeitpunkt (z.B. 2026-07-01T15:30)
    val endTime: LocalDateTime,      // Endzeitpunkt (z.B. 2026-07-01T16:15)
    val isFavorite: Boolean = false, // UI-Status
    val type: EventType = EventType.BAND,
    val country: String = "",        // Herkunftsland (z.B. "Finnland 🇫🇮")
    val genre: String = "",          // Genre
    val foundedYear: Int = 0         // Gründungsjahr
)
```

### Datenhaltung & Speicherung (Ist-Zustand)
- **Festivaldaten:** Liegen hartcodiert in der schreibgeschützten Liste `rockharz2026Bands` in `data/FestivalModels.kt`.
- **Favoriten & Einstellungen:** Werden in SharedPreferences (`rockharz_prefs`) gespeichert:
  - `"favorite_bands"`: `Set<String>` der favorisierten Event-IDs (z. B. `["1", "2", "sig_1"]`).
  - `"reminder_minutes"`: `Int` (5, 10, 15, 30 oder -1 für Wecker aus).
  - `"is_dark_mode"`: `Boolean`.
  - `"show_signings"`: `Boolean`.
  - `"collapsed_days"` & `"collapsed_favorites"`: Kommagetrennte Strings.

---

## 2. Offene Architekturentscheidungen für Phase 01

Für den Umbau auf ein dynamisches, jahresübergreifendes System müssen in Phase 01 folgende Grundsatzfragen entschieden und im Datenmodell verankert werden:

1. **Entkopplung von Band & Event (Slots):**
   - *Frage:* Wie genau wird eine zeitlose Band-Entität (`Band`) von ihren zeit- und jahresgebundenen Festivalauftritten (`FestivalEvent`) getrennt?
   - *Vorschlag:* `Band` enthält Stammdaten (Name, Herkunft, Genre, Gründungsjahr, Beschreibung, Bild-URLs, Spotify-ID). `FestivalEvent` enthält Referenzen (`bandId`, `year`, `startTime`, `endTime`, `stage`, `type`, `status`).

2. **Stabile ID-Konventionen:**
   - *Frage:* Wie verhindern wir ID-Kollisionen bei künftigen Festivaljahren oder Bandaustausch?
   - *Vorschlag:* Band-ID basiert auf einem slugifizierten Namen (z. B. `band_heavysaurus`). Event-ID enthält Jahr und Event-Typ (z. B. `evt_2026_heavysaurus_live`, `evt_2026_heavysaurus_sig`).

3. **JSON-Schema & Versionierung:**
   - *Frage:* Wie wird die JSON-Struktur aufgebaut, um Rückwärtskompatibilität und sauberes Caching zu garantieren?
   - *Vorschlag:* Wurzel-Objekt enthält `schemaVersion`, `dataVersion`, `updatedAt`, `year`, ein Array von `bands` und ein Array von `events`.

4. **Favoriten-Migration (Abwärtskompatibilität):**
   - *Frage:* Wie mappen wir bestehende numerische IDs (`"1"`, `"sig_1"`) von Nutzern der Version 1.3.0 auf die neuen stabilen Event-IDs, ohne dass gesetzte Favoriten verloren gehen?
   - *Vorschlag:* Ein dedizierter `FavoritesMigrator` wandelt bei Erststart von Phase 02 alte ID-Sets automatisch in das neue jahresspezifische Format (`favorite_events_2026`) um.

5. **Behandlung unvollständiger Zeitdaten:**
   - *Frage:* Wie repräsentieren wir Events, bei denen der Tag oder die Uhrzeit noch nicht feststeht (z. B. 2027er Ankündigungen)?
   - *Vorschlag:* `startTime` und `endTime` sind nullable (`LocalDateTime?`). Ein zusätzliches Feld `dayAssignment` erlaubt Tagesgruppen ohne Uhrzeit.
