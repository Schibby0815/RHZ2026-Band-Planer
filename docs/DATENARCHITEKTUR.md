# Datenarchitektur: Datenmodelle & Stabile IDs (Phase 01b.4)

Dieses Dokument beschreibt die implementierten Kotlin-Datenmodelle, die verbindliche ID-Strategie, die persistente Alarm-ID-Registratur, den gehärteten Datenvalidator, den festen Identitätsbestand (`Legacy2026IdentitySeed`) sowie das Migrationskonzept für Favoriten.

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
    val festivalId: String,                // z.B. "rhz-2026", "rhz-2027"
    val year: Int,                         // 2026, 2027
    val name: String,                      // "ROCKHARZ 2026"
    val startDate: String?,                // "2026-07-01"
    val endDate: String?,                  // "2026-07-04"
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

- **Band-ID:** Erzeugt durch Slugifizierung des Bandnamens mit Präfix `band_` (z. B. `band_heavysaurus`). Bei gleichnamigen Bands wird ein Disambiguierungs-Suffix angehängt (z. B. `band_custom_uk`, `band_custom_de`).
- **Event-ID:** Verbindung aus Festival-Slug, Band-ID, Typ und Index (z. B. `evt_rhz_2026_band_heavysaurus_live_1`).
- **Kollisionssichere Notification-ID:** Erzeugung von initialen Kandidaten-IDs über CRC32 der Event-ID; Kollisionsfreiheit garantiert das Alarm-ID-Register (`AlarmIdRegistry.getOrCreateAlarmId`).
- **Resilienz:** Bei Namensänderungen, Zeitverschiebungen oder Bühnenwechseln bleibt die einmal vergebene `eventId` absolut unverändert.
- **Ersatzbands:** Erhalten eigene `bandId` und `eventId`. Keine automatische Übertragung von Favoriten abgesagter Bands.

---

## 3. Fester Identitätsbestand (`Legacy2026IdentitySeed.kt`)

Zur Verhinderung dynamischer Laufzeit-Abweichungen und zur Durchsetzung strikter Unveränderlichkeit:
- **58 Künstleridentitäten (`BANDS`):** Feste Zuordnung von `bandId`, `canonicalName`, `internalSourceKey` und `knownAliases`.
- **96 Event-Identitäten (`EVENTS`):** Feste Zuordnung von `eventId`, `festivalId` (`rhz-2026`), `bandId`, `type` und `slotIndex` (`1`).
- **Unveränderlichkeit:** `BANDS`, `EVENTS` und `LEGACY_TO_NEW_EVENT_ID_MAP` sind über `Collections.unmodifiableList` / `Collections.unmodifiableMap` geschützt.

---

## 4. Gehärteter Datenvalidator & Validierungsmodi (`FestivalDataValidator`)

Der Datenvalidator stellt die Integrität aller Festivaldaten sicher und bietet zwei klare Betriebsmodi:

### A. Kompatibilitätsmodus (`strictMode = false`)
- Ermöglicht das Laden älterer Datenbestände und synthetischer Test-Assets (`festival_2027.json`).
- Akzeptiert umgekehrte Ersatzband-Referenzrichtungen mit einer Warnung.

### B. Strikter Importmodus (`strictMode = true`)
- **Strikte Formatierung:** `festivalId` muss exakt `rhz-YYYY` entsprechen (z. B. `rhz-2026`).
- **Ersatzband-Referenzrichtung:** Ausschließlich `CANCELLED`-Events dürfen `replacedEventId` besitzen (Referenz vom abgesagten Event auf das Ersatz-Event).
- **Festivaltagesgrenze (06:00 Uhr Ortszeit):**
  - Vor 06:00 Uhr morgens zählt ein Auftritt zum vorherigen Festivaltag.
  - Ab exakt 06:00 Uhr zählt er zum neuen Festivaltag.
  - Auftritte am Tag nach `endDate` ab 06:00 Uhr sind unzulässig.
- **Datums- & Kalenderjahrkonsistenz:** `startDate` und `endDate` müssen im angegebenen Festivaljahr `yearData.year` liegen.
- **Pflicht-Registratur:** Erfordert ein geladenes `CentralIdRegistry`. Nicht registrierte Events oder unvollständige Band-Zuordnungen werden abgelehnt.
- **Running Order Vollständigkeit:** Bei `FULL_RUNNING_ORDER` oder `strictMode` müssen alle aktiven Events (`SCHEDULED`, `SHIFTED`) vollständige Start-/Endzeiten und Bühnen besitzen.

---

## 5. Kontextbezogene Alarmprüfung (`isEventAlarmSchedulableContextually`)

UI-unabhängige Methode zur Verifizierung der Alarmfähigkeit eines Events:
- Nutzt die tatsächliche Zeitzone des Festivaljahres (`yearData.timeZone`).
- Strikter Ausschluss abgesagter Events und archivierter Festivaljahre (`ARCHIVED`).
- Prüfung gegen Festivalzeitraum, Kalenderjahre und korrekten Festivaltag (`dayDate`).
- Verifizierung der Zeitumstellung (Sommer-/Winterzeit): Lehnt ungültige lokale Zeitlücken (Spring Forward Gap) und mehrdeutige Uhrzeiten (Fall Back Ambiguity) ab.
- Zugelassene Erinnerungsintervalle: ausschließlich `5`, `10`, `15` oder `30` Minuten.
- Der Auslösezeitpunkt muss strikt in der Zukunft liegen.

---

## 6. Gehärtetes Migrationskonzept (`FavoritesMigrationHelper`)

- **Vorab-Validierung (`validateActiveMapping` & `validateMappingJson`):** Strikte Prüfung aller 96 Mapping-Einträge vor Konvertierung.
- **Historische Konflikte (Alt-IDs 21 und 24):** Werden bei unbekannter Herkunft nicht automatisch zugeordnet, sondern verbleiben in `conflictingIds` mit beiden Kandidaten in `conflictCandidates`.
- **Idempotenz:** Mehrfache Ausführung liefert exakt identische Migrationsergebnisse.

> [!NOTE]
> Die tatsächliche produktive Alarmplanung (`AlarmScheduler`) wird in Phase 09 angebunden. Die produktive SharedPreferences-Migration der Nutzerdaten erfolgt in Phase 02.
