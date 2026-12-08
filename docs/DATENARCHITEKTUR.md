# Datenarchitektur: Datenmodelle, Stabile IDs & Datenpaketvalidierung (Phase 01b.5)

Dieses Dokument beschreibt die implementierten Kotlin-Datenmodelle, die verbindliche ID-Strategie, die persistente Alarm-ID-Registratur, den gehärteten Datenvalidator, den festen Identitätsbestand (`Legacy2026IdentitySeed`), den Datenpaket-Validator (`FestivalDataPackageValidator`) sowie das Migrationskonzept für Favoriten.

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

## 4. Mehrinstanzen-Schutz & Safe Merge in `CentralIdRegistry`

- **Mehrinstanzen-Dateisperre:** PFAD-basierte Thread-Sperre (`PATH_LOCKS` via `File.canonicalPath`) verhindert Race Conditions zwischen verschiedenen Registry-Instanzen innerhalb desselben Prozesses.
- **Verlustfreier Merge:** Führt Properties bekannter Bands (MusicBrainz, Spotify, Wikidata, interne Schlüssel, Aliase) verlustfrei zusammen. Erhält Spotify-Groß/Kleinschreibung exakt bei.
- **Isolierter Kandidatenbestand:** Zusammenführung erfolgt zunächst in einer isolierten Map-Kopie. Bei Fehlern wird weder der Datenträger noch die In-Memory-Instanz teilweise verändert.
- **Verbot leerer Ausgangsdateien:** Eine leere 0-Byte-Datei gilt im normalen Speichermodus nicht als gültiger Ausgangsbestand (`isExplicitReinitialization = false`).
- **Schutzgrenzen:**
  - *Prozessgrenzen:* Die Synchronisierung über `canonicalPath` schützt Threads innerhalb desselben JVM-Prozesses. Für prozessübergreifenden Schutz wären OS-Level File-Locks erforderlich.
  - *Stromausfälle:* Der atomare Austausch über AtomicMove / POSIX rename und `fd.sync()` gewährleistet Dateiintegrität, schützt jedoch nicht vor Verlust ungespeicherter In-Memory-Änderungen bei plötzlichem Spannungsverlust.

---

## 5. Schema-Sicherheit & Referenzprüfung (`JsonSchemaValidator`)

- **Interne $ref JSON-Pointer:** Bei `$ref` sind ausschließlich interne JSON-Pointer-Referenzen (beginnend mit `#`) erlaubt. Externe oder relative Referenzen werden strikt mit einer `IllegalArgumentException` abgelehnt.
- **Schema-ID & Metaschema:** Externe/relative `$id`-Attribute sowie unbekannte Metaschemas werden unterbunden.
- **Einheitliche Kompilierung:** Produktive Schema-Ladelogik und Test-Ladelogik verwenden dieselbe interne Prüf- und Kompilierungsfunktion (`loadSchemaFromJsonString`).

---

## 6. Verbindlicher Datenpaket-Validator (`FestivalDataPackageValidator`)

Verbindlicher strikter Validator für vollständige Festival-Datenpakete vor der Übernahme:
- **Keine Zustandsänderung (All-or-Nothing):** Liefert entweder ein vollständig verifiziertes Datenpaket (`PackageValidationResult.Success`) oder ein eindeutiges negatives Ergebnis mit konkreten Fehlerursachen (`PackageValidationResult.Error`).
- **Verpflichtende SHA-256-Prüfsummen:** Strikter Abgleich aller Prüfsummen (`manifest.json` über `expectedManifestSha256`, Paketdateien `bands.json`, `themes.json`, `id_registry.json`, `changelog.json` über `expectedPackageChecksums`, Festivaljahre über Manifest-Prüfsummen).
- **Strikte UTF-8-Dekodierung:** Standardisierte UTF-8-Dekodierung ohne stillschweigende Ersatzzeichen (`CharacterCodingException`).
- **Paketgrenzen & Exakte Pfade:** 10 MB pro Datei Limit, 50 MB Paketgesamtgröße, max. 100 Dateien. Exakter Pfadabgleich ohne relative Fallbacks.
- **Dateiübergreifende Referenzprüfungen:**
  - *Manifest:* Schema-Version 1, eindeutige Festivaljahre & Festival-IDs, Vorhandensein des `latestYear`, Konsistenz zwischen Manifest-Eintrag und Jahredaten.
  - *Bands & Events:* Eindeutigkeit aller IDs, vollständiger Registry-Abgleich aller Bands in `bands.json` und externer Identitäten.
  - *Themes:* Eindeutigkeit von Theme-IDs, Referenzprüfung gegen `yearData.themePresetId`, Verifikation aller nicht nullwertigen `festivalYearRef` gegen das Manifest.
  - *Changelog:* Eindeutige `changeId`, Datenrevisionsprüfung (`dataVersion` <= Festivaljahr-Revision), Event-Zugehörigkeit zum angegebenen Festival, Konsistenz zwischen `eventId.bandId` und `entry.bandId`.

---

## 7. Kontextbezogene Alarmprüfung (`isEventAlarmSchedulableContextually`)

UI-unabhängige Methode zur Verifizierung der Alarmfähigkeit eines Events:
- Nutzt die tatsächliche Zeitzone des Festivaljahres (`yearData.timeZone`).
- Strikter Ausschluss abgesagter Events und archivierter Festivaljahre (`ARCHIVED`).
- Prüfung gegen Festivalzeitraum, Kalenderjahre und korrekten Festivaltag (`dayDate`).
- Verifizierung der Zeitumstellung (Sommer-/Winterzeit): Lehnt ungültige lokale Zeitlücken (Spring Forward Gap) und mehrdeutige Uhrzeiten (Fall Back Ambiguity) ab.
- Zugelassene Erinnerungsintervalle: ausschließlich `5`, `10`, `15` oder `30` Minuten.
- Der Auslösezeitpunkt muss strikt in der Zukunft liegen.

---

## 8. Gehärtetes Migrationskonzept (`FavoritesMigrationHelper`)

- **Vorab-Validierung (`validateActiveMapping` & `validateMappingJson`):** Strikte Prüfung aller 96 Mapping-Einträge vor Konvertierung. JSON-Deserialisierung ersetzt keine fehlenden Pflichtfelder durch Standardwerte.
- **Kontrollierter Migrationsabbruch:** `migrateFavoritesWithMapping` führt eine automatische Validierung durch und bricht bei ungültiger Grundlage mit `IllegalStateException` ab.
- **Historische Konflikte (Alt-IDs 21 und 24):** Werden bei unbekannter Herkunft nicht automatisch zugeordnet, sondern verbleiben in `conflictingIds` mit beiden Kandidaten in `conflictCandidates`.
- **Idempotenz:** Mehrfache Ausführung liefert exakt identische Migrationsergebnisse.

> [!NOTE]
> Die tatsächliche produktive Alarmplanung (`AlarmScheduler`) wird in Phase 09 angebunden. Die produktive SharedPreferences-Migration der Nutzerdaten erfolgt in Phase 02 nach Freigabe des historischen App-Versionsvergleichs (gemeint sind historische App-Releases vor Version 1.4.0-alpha.1, wie v1.3.0).
