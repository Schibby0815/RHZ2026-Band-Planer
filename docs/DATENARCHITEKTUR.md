# Datenarchitektur: Datenmodelle & Stabile IDs (Phase 01 & 01b.2)

Dieses Dokument beschreibt die implementierten Kotlin-Datenmodelle, die verbindliche ID-Strategie, die persistente Alarm-ID-Registratur, den Validator sowie das Migrationskonzept für bestehende Favoriten.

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

## 2. Verbindliche ID-Strategie (`StableIdGenerator` & `AlarmIdRegistry`)

- **Band-ID:** Erzeugt durch Slugifizierung des Bandnamens mit Präfix `band_` (z. B. `band_heavysaurus`, `band_harakiri_for_the_sky`). Bei gleichnamigen Bands wird ein Disambiguierungs-Suffix angehängt (z. B. `band_custom_uk`, `band_custom_de`).
- **Event-ID:** Verbindung aus Festival-Slug, Band-ID, Typ und Index (z. B. `evt_rhz_2026_band_heavysaurus_live_1`, `evt_rhz_2026_band_heavysaurus_sig_1`).
- **Kollisionssichere Notification-ID:** Erzeugung von initialen Kandidaten-IDs über CRC32 des String-EventIDs.
  - *Klarstellung:* Raw-CRC32 allein erzeugt mathematisch nicht garantiert kollisionsfreie Werte. Die echte Kollisionsfreiheit und mathematische Eindeutigkeit wird erst durch das Alarm-ID-Register (`AlarmIdRegistry.getOrCreateAlarmId`) via Laufzeit-Registratur garantiert.
- **Resilienz:** Bei Namensänderungen, Zeitverschiebungen oder Bühnenwechseln bleibt die einmal vergebene `eventId` absolut unverändert.
- **Ersatzbands:** Erhalten eigene `bandId` und `eventId`. Keine automatische Übertragung von Favoriten abgesagter Bands.

---

## 3. Persistente Alarm-ID-Registratur (`AlarmIdRegistry.kt`)

Das Alarm-ID-Register wurde in Phase 01b.2 für robuste Persistenz und vollständige JVM-Testbarkeit gehärtet:

- **Speicherschnittstelle (`AlarmIdStorage`):** Entkopplung der Datenhaltung von Android-Kontexten für isolierte JVM-Unit-Tests.
- **Android-Adapter (`SharedPrefsAlarmIdStorage`):** Binds SharedPreferences über `SharedPreferencesBackend`.
- **Speicher-Validierung (`validateRawStorageMap`):** Sämtliche Rohdaten werden vor Lese- und Schreibzugriffen geprüft. Beschädigte Datenbestandteile (doppelte IDs, IDs <= 0, ungültige Datentypen, leere/blanke Event-IDs) führen zum Verweigern der ID-Vergabe (`IllegalStateException`). Beschädigte Speicher werden niemals automatisch repariert oder gelöscht.
- **Atomare Persistenz & Prozess-Sperre:** Eine neue ID wird erst nach bestätigtem Schreiberfolg zurückgegeben. Tritt bei `commit()` ein Fehler oder eine Exception auf, wird die betroffene Speicher-ID prozessweit gesperrt (`lockedStorageIds`), um unklare In-Memory-Zustände von SharedPreferences abzusichern.
- **Vollständige Speicherisolation:** Flüchti-In-Memory-Modus (`activeStorage == null`) und persistenter Modus (`activeStorage != null`) sind strikt voneinander getrennt. Persistente IDs werden nicht in das flüchtige Register übertragen und flüchtige IDs werden nicht von persistenten Speichern übernommen.
- **Synchronisierung & Thread-Sicherheit:** Alle Operationen sind über ein gemeinsames, zentrales Prozess-Lock (`globalLock`) synchronisiert.

---

## 4. Datenvalidator (`FestivalDataValidator`)

Der UI-unabhängige Datenvalidator führt vor der Verwendung von Festivaldaten folgende Prüfungen durch:
1. **Eindeutigkeit:** Erkennt doppelte Band-IDs und doppelte Event-IDs.
2. **Namensgleichheit:** Warnt bei gleichnamigen Bands ohne Disambiguierung.
3. **Referenz-Integrität:** Prüft, ob jedes Event eine existierende `bandId` referenziert.
4. **Zeit-Validität:** Prüft, ob `endTime` nach `startTime` liegt (sofern beide angegeben sind).
5. **Ersatzband-Referenzen:** Prüft, ob `replacedEventId` ein existierendes Event referenziert.

---

## 5. Migrationskonzept für 2026er Favoriten (`FavoritesMigrationHelper`)

Die Bestandskonzert-IDs (`"1"` bis `"56"`) und Autogramm-IDs (`"sig_1"` bis `"sig_40"`) aus der bisherigen Version 1.3.0 werden beim ersten Aufruf der Phase 02 automatisch und verlustfrei abgebildet:

| Alt-ID (1.3.0) | Typ | Zugeordnete neue Event-ID (1.4.0) |
| :--- | :--- | :--- |
| `"1"` | Concert | `evt_rhz_2026_band_heavysaurus_live_1` |
| `"2"` | Concert | `evt_rhz_2026_band_grabenschlampen_live_1` |
| `"sig_1"` | Signing | `evt_rhz_2026_band_grabenschlampen_sig_1` |

`FavoritesMigrationHelper.migrateFavorites` wandelt bestehende String-Sets aus `SharedPreferences` idempotent um und ignoriert bereits migrierte `evt_`-IDs.
