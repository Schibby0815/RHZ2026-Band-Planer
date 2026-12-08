# Datenarchitektur: Datenmodelle, Stabile IDs, Theme- & Medienarchitektur (Phase 01b.6)

Dieses Dokument beschreibt die implementierten Kotlin-Datenmodelle, die verbindliche ID-Strategie, die persistente Alarm-ID-Registratur, den gehärteten Datenvalidator, den festen Identitätsbestand (`Legacy2026IdentitySeed`), den Datenpaket-Validator (`FestivalDataPackageValidator`), die Theme- und Medienvalidierung sowie das Migrationskonzept für Favoriten.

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

## 3. Theme-Architektur & Kontrastprüfung (`ThemeValidator`)

- **UI-unabhängige WCAG-Kontrastberechnung:**
  - Berechnung der relativen Luminanz für sRGB-Farben.
  - Formel für Kontrastverhältnis: $(L_1 + 0.05) / (L_2 + 0.05)$.
  - Zielkontrast für normalen Text: mindestens 4,5:1 (WCAG 2.1 AA).
  - Reiner Schwarz-Weiß-Kontrast (`#000000` / `#FFFFFF`) beträgt exakt **21:1**; identische Farben liefern **1:1**.
  - Unterscheidung: Ungültige Hex-Codes erzeugen Fehler (`Error`), während niedriger Kontrast Warnungen (`Warning`) erzeugt, um das Theme verwendbar zu halten.
- **Sicheres Standarddesign (`ThemePreset.DEFAULT_ROCKHARZ`):**
  - Stellt bei fehlendem oder ungültigem Jahres-Preset ein hochkontrastreiches Fallback-Theme bereit.
- **Theme-Auswahlmodell (`UserThemeSettings` & `ThemeValidator.resolveActiveTheme`):**
  - **Automatik-Modus:** Wählt automatisch das Theme des aktuell betrachteten Festivaljahres.
  - **Manuelles Preset & Custom-Farben:** Gelten jahresübergreifend und werden durch Jahreswechsel oder Datenupdates nicht überschrieben.
  - **Rückkehr zu Automatik:** Stellt die automatische Jahreszuordnung wieder her.
  - Unabhängige Hell-/Dunkel-Modi (`SYSTEM`, `LIGHT`, `DARK`).

---

## 4. Medien- & Quellenvalidierung (`MediaValidator`)

- **Medientypen:** Bandlogos (`LOGO`), Fotos (`PHOTO`, `BANNER`), Beschreibungen (`caption`), Autoren (`author`) und Quell-URLs (`sourceUrl`).
- **Sicherheitsvorgaben:**
  - Ausschließlich sichere HTTPS-URLs (`https://...`) für externe Medien.
  - Striktes Verbot von `file://`, `content://`, `javascript:`, `data:` und unsicheren `http://`-URLs in importierten Festivaldaten.
  - Optionale SHA-256-Inhaltsprüfsummen (64 Hex-Zeichen).
  - Eindeutigkeit der `imageId` innerhalb einer Band.
- **Umgang mit ungeklärten Lizenzen:** Fehlen Lizenzangaben, wird das Bild als `unapprovedImage` mit Warnung erfasst. Ungeklärte Medien machen die übrigen Künstlerdaten nicht unbrauchbar.

---

## 5. Vorbereitung der Offline-Bildverwaltung (`ImageCacheKeyGenerator`)

- **UI-unabhängiges Cache-Modell (`ImageCacheEntry` & `CacheStatus`):**
  - Enthält `bandId`, `imageId`, `sourceUrl`, `contentChecksum`, `localCacheKey`, `fileSizeBytes`, `lastFetchedAtEpochMilli` und `availabilityStatus`.
- **Eindeutige Cache-Identität:**
  - `ImageCacheKeyGenerator.generateCacheKey` erzeugt rein alphanumerische Schlüssel (`cache_${bandId}_${imageId}_${hash}`).
  - Der Hash kombiniert Quell-URL und Inhaltsprüfsumme; bei geänderten URLs oder aktualisierten Bildinhalten ändert sich die Cache-Identität automatisch.
- **Sicherheit:** Keinerlei Bilddownloads und keine direkte Übernahme externer Dateipfade in dieser Phase.

---

## 6. Verbindliche offene Punkte für Phase 01b.7 (Abschlussprüfung)

Folgende Prüfpunkte sind für Phase 01b.7 voreingesteuert und werden vor Beginn von Phase 02 verifiziert:
1. Leere oder ausschließlich aus Leerzeichen bestehende JSON-Dokumente im Paketimport ablehnen.
2. Vollständige Übereinstimmung zwischen geladenen und im Manifest angegebenen Festivaljahren erzwingen.
3. Paketgrößen und Dateianzahl bereits während des Verzeichnisimports begrenzen.
4. Symbolische Verzeichnislinks und nicht deklarierte Paketdateien ablehnen.
5. Widersprüchliche Prüfsummenangaben erkennen.
6. Konsistente Normalisierung der Registry-Identitäten.
7. Verlustfreier Merge auch bei leeren statt nullwertigen Identitätsfeldern.
8. Vollständige Einzelprüfung der tatsächlich importierten 96 Originalevents und Künstlerstammdaten einschließlich Länderinformationen, Genre und Gründungsjahr.
9. Historische App-Versionsprüfung vor Version 1.4.0-alpha.1 (gemeint sind historische App-Releases wie v1.3.0) einschließlich Alt-IDs 21 und 24.
10. Offene DST-Regressionsprüfungen.
11. Sicherheitsprüfung der eingebundenen Bibliotheken (Jackson, networknt).
12. Tatsächliche Android-Laufzeitprüfung auf einem Testgerät.

> [!CAUTION]
> Keine produktive JSON-Umstellung oder SharedPreferences-Migration, solange diese Freigabepunkte offen sind.
