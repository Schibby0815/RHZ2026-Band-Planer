# Datenarchitektur: Datenmodelle, Stabile IDs, Theme- & Medienarchitektur (Stand Phase 06 / 1.4.0-alpha.7)

Dieses Dokument beschreibt die implementierten Kotlin-Datenmodelle, die verbindliche ID-Strategie, die persistente Alarm-ID-Registratur, den gehärteten Datenvalidator, den festen Identitätsbestand (`Legacy2026IdentitySeed`), den Datenpaket-Validator (`FestivalDataPackageValidator`), die Medienisolierung sowie das Migrationskonzept für Favoriten.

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

## 3. Theme-Architektur, Jahresdesigns & Kontrastprüfung (`ThemeValidator` & `ThemeSettingsManager`)

- **UI-unabhängige WCAG-Kontrastberechnung:**
  - Berechnung der relativen Luminanz für strikt 6-stellige `#RRGGBB`-Hex-Farben.
  - Formel für Kontrastverhältnis: $(L_1 + 0.05) / (L_2 + 0.05)$.
  - Zielkontrast für normalen Text: mindestens 4,5:1 (WCAG 2.1 AA). Ungerundeter Vergleich verhindert fälschliche Freigaben.
  - Unterscheidung: Ungültige Hex-Codes erzeugen Fehler (`Error`), während niedriger Kontrast Warnungen (`Warning`) erzeugt; im Theme-Editor (`ThemeSettingsManager.validateForSave`) blockieren sowohl Fehler als auch Kontrastwarnungen das Speichern.
- **Sicheres Standarddesign (`ThemePreset.DEFAULT_ROCKHARZ`):**
  - Stellt bei fehlendem, ungültigem oder beschädigtem gespeicherten Theme ein hochkontrastreiches Fallback-Theme bereit. Alle Farbpaare erreichen mindestens 4.5:1.
- **Validierte Jahres- & Alternativ-Presets (`themes.json` & `FestivalThemeCatalog`):**
  - Produktives Datenpaket (`app/src/main/assets/themes.json`): 6 Presets (`theme_rockharz_2027`, `theme_rockharz_2026`, `theme_rockharz_default`, `theme_inferno`, `theme_steel`, `theme_purple_metal`).
  - Archiv-Testpaket (`app/src/archiveTest/assets/themes.json`): 7 Presets (zusätzlich `theme_rockharz_2025`, da `FestivalDataPackageValidator` nur Presets erlaubt, deren `festivalYearRef` im jeweiligen `manifest.json` enthalten ist).
  - Historische Quellen der Jahresdesigns:
    - **2025:** Wayback Machine Snapshot `20250617102559` (`rockharz-festival.com`) – Karmesinrot/Pergament/Glut-Gold.
    - **2026:** Wayback Machine Snapshot `20260604103146` (`rockharz-festival.com`) – Moos-/Kiefernwaldgrün/Elfenbein/Salbei-Gold.
    - **2027:** Live-Webseite `rockharz-festival.com` (`header2027-1200x276.jpg`, abgerufen 10.12.2026) – Mitternachts-Petrol/Pergament/Bernstein-Gold.
  - Sämtliche Presets besitzen eigenständige, deutlich unterscheidbare Hell- und Dunkelpaletten mit 0 WCAG-Warnungen ($\ge 4{,}87:1$).
- **Theme-Auswahlmodell, Serialisierung & Persistenz (`UserThemeSettings`, `UserThemeSettingsSerializer`, `ThemeSettingsManager`):**
  - **Automatik-Modus (`AUTOMATIC`):** Wählt automatisch das Theme des aktuell betrachteten Festivaljahres (`yearThemePresetId` / `festivalYearRef`).
  - **Manuelles Preset (`MANUAL_PRESET`) & Eigene Farben (`CUSTOM_COLORS`):** Gelten jahresübergreifend (Jahreswechsel überschreibt Auswahl nicht). Priorisiert lokale Snapshots (`manualPresetSnapshot`), falls Presets entfernt werden.
  - **Verlustfreie Migration & Persistenz:** Übernimmt die bisherige Einstellung `is_dark_mode` verlustfrei in `user_theme_settings_json`, speichert synchronisiert mit geprüftem `.commit()` und synchronisiert `is_dark_mode` abwärtskompatibel zurück.

---

## 4. Medien- & Paketisolierung (`MediaValidator` & `FestivalDataPackageValidator`)

- **Medientypen:** Bandlogos (`LOGO`), Fotos (`PHOTO`, `BANNER`), Beschreibungen (`caption`), Autoren (`author`) und Quell-URLs (`sourceUrl`).
- **Sicherheitsvorgaben:**
  - Ausschließlich sichere HTTPS-URLs (`https://...`) mit `java.net.URI` ohne eingebettete Zugangsdaten (`rawUserInfo != null`) oder Leerzeichen.
  - Striktes Verbot von `file://`, `content://`, `javascript:`, `data:` und unsicheren `http://`-URLs in importierten Festivaldaten.
  - Prüfsummen: Fehlende Prüfsumme (`null`) erlaubt; ausdrücklich leere (`""`) oder ungültige Prüfsummen werden abgelehnt.
- **Differenzierte Medienisolierung:**
  - `MediaValidator.validateBandImagesDetailed` unterscheidet `approvedImages`, `unapprovedImages` und `invalidImages`.
  - Bei formell und fachlich valide importierten Paketen werden ungültige Medien isoliert in `invalidImagesMap` bzw. `unapprovedImagesMap` abgelegt, während valide Künstlerstammdaten und geeignete Medien erhalten und voll nutzbar bleiben.

---

## 5. Vorbereitung der Offline-Bildverwaltung (`ImageCacheKeyGenerator`)

- **UI-unabhängiges Cache-Modell (`ImageCacheEntry` & `CacheStatus`):**
  - Enthält `bandId`, `imageId`, `sourceUrl`, `contentChecksum`, `localCacheKey`, `fileSizeBytes`, `lastFetchedAtEpochMilli` und `availabilityStatus`.
- **Eindeutige Cache-Identität:**
  - `ImageCacheKeyGenerator.generateCacheKey` erzeugt rein alphanumerische Schlüssel (`cache_${cleanBand}_${cleanImage}_${fullSha256}`).
  - Der 64-stellige SHA-256-Hash kombiniert längencodierte ursprüngliche Eingaben (unter Erhalt der Groß/Kleinschreibung); schließt Pfadkollisionen (`band_a-b` vs `band_a_b`) aus.

---

## 6. Serialisierte Favoritenpersistenz (`FavoriteSaveCoordinator`) & Offene Punkte (Stand Phase 06 / 1.4.0-alpha.7)

- **Serialisierte Favoritenspeicherung:** `FavoriteSaveCoordinator` serialisiert alle Favoritenänderungen über eine FIFO-IO-Warteschlange mit jahresbezogenen Sequenznummern. Veraltete Schreibvorgänge werden abgewiesen; `awaitIdle()` synchronisiert ausstehende Commits vor Jahreswechseln; `FestivalRepositoryManager.saveFavorites(..., knownEventIds)` erhält unbekannte/nicht mehr zuordenbare Favoriten-IDs dauerhaft, ohne bewusst entfernte bekannte Favoriten wiederherzustellen; Alarme werden strikt erst nach erfolgreichem Commit abgeglichen.

Folgende Prüfpunkte bleiben für die nachfolgenden Phasen dokumentiert:
1. **Offene Bandrecherche:** Ergänzung noch ausstehender Banddetails und laufende Pflege der 2027er Running Order (Phase 07+).
2. **Spotify-Verifizierung:** Verifizierung noch offener/fehlender Spotify-Künstler-IDs einzelner Bands (bis dahin sicherer Such-Fallback über `SpotifyHelper`).
3. **Echte Bandbilder & Medienprüfung:** Einbindung rechtlich freigegebener Bandbilder (`isApproved = true`) und End-to-End-Prüfung mit `MediaValidator` und `ImageCacheManager`.
4. **Bibliotheks-Sicherheitsprüfung:** Audit von `com.networknt:json-schema-validator` und Jackson.
5. **Repository-Altlasten:** Spätere Bereinigung alter Paritäts-Textberichte (`app/docs/*parity*report*.txt`).
6. **Physische Gerätetests:** Abschließende Laufzeitprüfung auf echter Hardware (Phase 10).
