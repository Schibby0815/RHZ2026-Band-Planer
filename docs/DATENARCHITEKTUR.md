# Datenarchitektur: Datenmodelle & Stabile IDs (Phase 01)

Dieses Dokument beschreibt die in Phase 01 implementierten Kotlin-Datenmodelle, die verbindliche ID-Strategie, den Validator sowie das Migrationskonzept für bestehende Favoriten.

---

## 1. Implementierte Datenmodelle (`data/DynamicFestivalModels.kt`)

### A. Band-Entität (`Band`)
Zeitlose Band-Stammdaten, unabhängig von einzelnen Festivaljahren oder Auftritten:

```kotlin
data class Band(
    val bandId: String,                    // Permanenter Slug, z.B. "band_heavysaurus"
    val name: String,                      // Anzeigename
    val alternativeNames: List<String>,    // z.B. ["Heavysaurus Finland"]
    val country: String?,                  // z.B. "Finnland"
    val countryCode: String?,              // ISO-2, z.B. "FI"
    val foundedYear: Int?,                 // z.B. 2009
    val genre: String?,                    // z.B. "Dino Metal"
    val subgenres: List<String>,
    val description: String?,              // Kurzbeschreibung
    val trivia: String?,                   // Wissenswertes
    val spotifyUrl: String?,               // Link zum Profil
    val spotifyId: String?,                // Spotify Artist ID
    val musicBrainzId: String?,            // External ID
    val wikidataId: String?,               // External ID
    val logoUrl: String?,
    val images: List<BandImage>,           // Medienliste
    val sources: List<DataSourceRef>       // Quellenangaben
)
```

### B. Festival-Event (`FestivalEvent`)
Konkreter Auftritt oder Autogrammstunde in einem bestimmten Festivaljahr:

```kotlin
data class FestivalEvent(
    val eventId: String,                   // Permanenter Slug, z.B. "evt_rhz_2026_band_heavysaurus_live_1"
    val bandId: String,                    // Referenz auf Band.bandId
    val festivalId: String,                // z.B. "rhz-2026", "rhz-2027"
    val type: EventType,                   // BAND oder SIGNING
    val dayDate: String?,                  // ISO-Datum, z.B. "2026-07-01"
    val startTime: LocalDateTime?,         // Nullable bei unvollständiger Running Order
    val endTime: LocalDateTime?,           // Nullable
    val stage: String?,                    // z.B. "Dark Stage"
    val status: EventStatus,               // ANNOUNCED, SCHEDULED, SHIFTED, CANCELLED
    val replacedEventId: String?,          // Referenz bei Ersatzband
    val sources: List<DataSourceRef>
) {
    val isAlarmEligible: Boolean
        get() = status != EventStatus.CANCELLED && startTime != null && endTime != null
}
```

### C. Festivaljahr (`FestivalYearData`)
Repräsentiert ein Festivaljahr mit seinen zugeordneten Bands und Events:

```kotlin
data class FestivalYearData(
    val festivalId: String,                // z.B. "rhz-2027"
    val year: Int,                         // 2027
    val name: String,                      // "ROCKHARZ 2027"
    val startDate: String?,                // "2027-07-07"
    val endDate: String?,                  // "2027-07-10"
    val timeZone: String = "Europe/Berlin",
    val programStatus: ProgramStatus,      // ANNOUNCED, PARTIALLY_SCHEDULED, FULL_RUNNING_ORDER, ARCHIVED
    val bandIds: List<String>,
    val eventIds: List<String>,
    val themePresetId: String?,
    val dataVersion: Int,
    val publishedAt: String?,
    val sources: List<DataSourceRef>
)
```

---

## 2. Verbindliche ID-Strategie (`StableIdGenerator`)

- **Band-ID:** Erzeugt durch Slugifizierung des Bandnamens mit Präfix `band_` (z. B. `band_heavysaurus`, `band_harakiri_for_the_sky`). Bei gleichnamigen Bands wird ein Disambiguierungs-Suffix angehängt (z. B. `band_custom_uk`, `band_custom_de`).
- **Event-ID:** Verbindung aus Festival-Slug, Band-ID, Typ und Index (z. B. `evt_rhz_2026_band_heavysaurus_live_1`, `evt_rhz_2026_band_heavysaurus_sig_1`).
- **Kollisionssichere Notification-ID:** Generierung eines positiven 31-Bit Integers über CRC32 des String-EventIDs (`StableIdGenerator.generateNotificationId`). Verhindert Überläufe und Kollisionen in `PendingIntent` Request-Codes.
- **Resilienz:** Bei Namensänderungen, Zeitverschiebungen oder Bühnenwechseln bleibt die einmal vergebene `eventId` absolut unverändert.
- **Ersatzbands:** Erhalten eigene `bandId` und `eventId`. Keine automatische Übertragung von Favoriten abgesagter Bands.

---

## 3. Datenvalidator (`FestivalDataValidator`)

Der UI-unabhängige Datenvalidator führt vor der Verwendung von Festivaldaten folgende Prüfungen durch:
1. **Eindeutigkeit:** Erkennt doppelte Band-IDs und doppelte Event-IDs.
2. **Namensgleichheit:** Warnt bei gleichnamigen Bands ohne Disambiguierung.
3. **Referenz-Integrität:** Prüft, ob jedes Event eine existierende `bandId` referenziert.
4. **Zeit-Validität:** Prüft, ob `endTime` nach `startTime` liegt (sofern beide angegeben sind).
5. **Ersatzband-Referenzen:** Prüft, ob `replacedEventId` ein existierendes Event referenziert.

---

## 4. Migrationskonzept für 2026er Favoriten (`FavoritesMigrationHelper`)

Die Bestandskonzert-IDs (`"1"` bis `"56"`) und Autogramm-IDs (`"sig_1"` bis `"sig_40"`) aus der bisherigen Version 1.3.0 werden beim ersten Aufruf der Phase 02 automatisch und verlustfrei abgebildet:

| Alt-ID (1.3.0) | Typ | Zugeordnete neue Event-ID (1.4.0) |
| :--- | :--- | :--- |
| `"1"` | Concert | `evt_rhz_2026_band_heavysaurus_live_1` |
| `"2"` | Concert | `evt_rhz_2026_band_grabenschlampen_live_1` |
| `"sig_1"` | Signing | `evt_rhz_2026_band_grabenschlampen_sig_1` |

`FavoritesMigrationHelper.migrateFavorites` wandelt bestehende String-Sets aus `SharedPreferences` idempotent um und ignoriert bereits migrierte `evt_`-IDs.
