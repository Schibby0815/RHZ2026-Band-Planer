# Datenarchitektur: Datenmodelle, Stabile IDs, Theme-, Medien-, Datenchecker-, Online-Update-, Dynamische Alarm-, Bandrecherche- & Bildintegrations-Architektur (Stand Phase 09D / 1.4.0-alpha.13)

Dieses Dokument beschreibt die implementierten Kotlin-Datenmodelle, die verbindliche ID-Strategie, die persistente Alarm-ID-Registratur, den gehärteten Datenvalidator, den festen Identitätsbestand (`Legacy2026IdentitySeed`), den Datenpaket-Validator (`FestivalDataPackageValidator`), die Medienisolierung, das Migrationskonzept für Favoriten sowie die automatische Bandrecherche und dynamische Spotify-Verlinkung.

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
    val spotifyVerification: SpotifyVerification? = null, // Phase 09C: Signierte dynamische Spotify-Freigabe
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
  - Unterscheidung: Ungültige Hex-Codes erzeugen Fehler (`Error`) und bleiben strikt beim Speichern sowie Laden gesperrt (`canSave == false`, Fallback auf `DEFAULT_ROCKHARZ`), während niedriger Kontrast Warnungen (`Warning`) erzeugt; im Theme-Editor (`ThemeSettingsManager.validateForSave` / `ContrastWarningConfirmationDialog`) lösen Kontrastwarnungen eine stets lesbare Sicherheitsabfrage (*„Weiter bearbeiten“* / *„Trotzdem speichern“*) aus, und ausdrücklich bestätigte Niedrigkontrast-Designs bleiben auch nach einem App-Neustart erhalten.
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

## 6. Serialisierte Favoritenpersistenz (`FavoriteSaveCoordinator` & `FavoriteSaveRuntime`), Ausrichtung & Offene Punkte (Stand Phase 06B / 1.4.0-alpha.7)

- **Serialisierte & lebenszyklusfeste Favoritenspeicherung:** `FavoriteSaveRuntime` hält pro Anwendungsprozess eine gemeinsame `FavoriteSaveCoordinator`-Instanz auf einem dedizierten `CoroutineScope(SupervisorJob() + Dispatchers.IO)`. Dadurch gehen ausstehende Commits bei Activity-Neuerstellung, Bildschirmrotation oder Abbruch des UI-`CoroutineScope` nicht verloren (`MainActivity` trennt im `DisposableEffect` lediglich den UI-Listener). Während einer Activity-Neuerstellung ohne aktiven UI-Listener auftretende Speicher- oder Alarmfehler werden in `pendingUndeliveredResults` gepuffert und bei erneuter Listener-Bindung nachgereicht, sofern sie nicht zwischenzeitlich durch neuere erfolgreiche Commits überholt wurden. Veraltete Schreibvorgänge und veraltete Fehlerergebnisse (`FavoriteSaveCoordinator.shouldApplyResult`) werden verworfen, damit neuere erfolgreiche Favoritenänderungen niemals überschrieben werden. Speicherfehler (`storageErrorMessage`) und Alarmfehler (`alarmErrorMessage`) werden strikt getrennt behandelt (kein Rollback und keine Speichersperre bei reinem Alarmfehler nach erfolgreichem Commit). Bei `SharedPreferences`-Lesefehlern schreibt `FestivalRepositoryManager.saveFavorites` bzw. die Migration niemals über bestehende Daten, und `FavoriteSaveResult.persistedFavoriteIds` liefert `null` statt `emptySet()`, sodass bestehende und unbekannte Favoriten bei Lesefehlern nicht verloren gehen. Fehlgeschlagene Queue-Einreihungen melden unmittelbar ein Fehlerergebnis; Worker-Ausnahmen beenden den Worker nicht und blockieren `awaitIdle()` niemals dauerhaft; Alarme werden strikt erst nach erfolgreichem Commit abgeglichen.
- **Kontrastgeschützte Theme-Wiederherstellung & Ausrichtungssperre:** Die Bedienoberfläche des Theme-Editors (`ThemeEditorDialog`) sowie der Einstiegs-Info-Dialog bei kontrastarmen eigenen Farben nutzen das kontrastgeprüfte Standarddesign (`ThemePreset.DEFAULT_ROCKHARZ`), während `ThemeLivePreviewCard` weiterhin die individuell gewählten Farben darstellt – so bleiben Theme-Editor und Rückkehr zum automatischen Jahresdesign selbst bei extrem kontrastarmen Designs stets erreichbar und lesbar. `MainActivity` ist in `app/src/main/AndroidManifest.xml` (gemeinsam für Debug, Release und ArchiveTest) fest auf `android:screenOrientation="portrait"` gesetzt; sämtliche Compose-Dialoge (`BandDetailDialog`, `FullscreenImageZoomDialog`, `ThemeEditorDialog`, `InfoDialog`) verbleiben dadurch auf Smartphones im Hochformat. *Betriebssystembedingte Einschränkung:* Ab Android 16 (API 36+) sowie teilweise herstellerseitig ab Android 12L ignoriert Android feste Ausrichtungssperren auf großen Displays (`smallestScreenWidthDp >= 600dp`, z. B. Tablets, aufgeklappte Foldables, Desktop- oder Multi-Window-Modi). Die Lebenszyklus-Absicherung über `FavoriteSaveRuntime` bleibt daher unabhängig von der Portrait-Sperre unverändert aktiv.

---

## 7. Automatischer ROCKHARZ-Datenchecker & Kandidaten-Pipeline (Stand Phase 07 / 07A / 1.4.0-alpha.8)

- **Architekturtreue Weiterverwendung:** Der plattformübergreifende Python-Datenchecker (`scripts/check_rockharz_data.py` & `scripts/rockharz_checker/`, pure stdlib, Python-3.12-AST-geprüft) baut unmittelbar auf dem bestehenden JSON-Paketformat (`manifest.json`, `bands.json`, `id_registry.json`, `themes.json`, `changelog.json`, `json/festival_YYYY.json`), den Draft-07-Schemas (`app/src/main/resources/schema/`) sowie den stabilen ID-Regeln (`StableIdGenerator`, inkl. historischer `band_tyr`-Schutzregel und explizitem offiziellem Alias `IGELS VS. SHARK` → `band_igel_vs_shark`) auf.
- **Strikte Identitäts-, Pfad-, Baseline- & Veröffentlichungsabsicherung:** Unscharfe Namensvergleiche und mehrdeutige/historische/widersprüchliche Absagen erzeugen ausschließlich `MANUAL_REVIEW`-Hinweise und verändern niemals eigenständig Daten. Baseline-Pakete werden vor Verarbeitung vollständig validiert, Pfadüberschneidungen und Symlinks blockiert und veraltete Kandidaten bei Fehlerläufen entfernt. Unveröffentlichte Kandidaten tragen strikt `publishedAt: null`; bei wiederholter Erkennung bleibt der ursprüngliche `detectedAt`-Zeitstempel erhalten; auch isolierte Festivaldaten- und Programmstatus-Änderungen werden erkannt. Phase 07/07A läuft ausschließlich im zustandslosen Dry-Run- und Kandidaten-Modus (`.github/workflows/rockharz-data-check.yml`, `permissions: contents: read`, SHA-gepinnte Actions, `persist-credentials: false`).
- **Detaildokumentation & Phase-08-Signaturmodell:** Quellenanalyse und Grenzen siehe `docs/DATENQUELLEN_ROCKHARZ.md`; GitHub-Actions-Einrichtung, Kontingente, Hosting-Optionen und das korrigierte Phase-08-Vertrauensmodell (vollständig Ed25519-signierter Paketindex über `manifest.json`, `bands.json`, `id_registry.json`, `themes.json`, `changelog.json` und alle `json/festival_YYYY.json`, da `manifest.json` allein nur Jahresdateien bindet) siehe `docs/GITHUB_ACTIONS_EINRICHTUNG.md`.

## 8. Kryptografisch signierte Online-Datenpakete, lokale Übernahme & Änderungshistorie (Stand Phase 08 / 08A / 1.4.0-alpha.9)

- **Gezielte Absicherung des Python-Datencheckers vor Online-Nutzung (`scripts/rockharz_checker/`):**
  - Ersatzbands erben Auftrittstag, Uhrzeit und Bühne abgesagter Bands **nicht** automatisch, sofern diese nicht ausdrücklich bestätigt sind (`REPLACEMENT_SLOT_UNCONFIRMED`).
  - Bereits abgesagte Events (`EventStatus.CANCELLED`, Band und Autogrammstunde) werden bei späteren Prüfläufen nicht aufgrund noch vorhandener alter Webseiten-Einträge neu angelegt (`CANCELLED_BAND_STILL_LISTED`, `CANCELLED_SIGNING_STILL_LISTED`).
  - Mehrere Auftritte derselben Band werden nicht mehr blind nach HTML-Listenposition zugeordnet; exakte Slot-Übereinstimmungen werden stabil gematcht, unklare Mehr-Event-Änderungen erzeugen `AMBIGUOUS_MULTI_EVENT_IDENTITY` (`MANUAL_REVIEW`).
  - Festivaldaten- und Programmstatus-Änderungen werden zusätzlich als `FESTIVAL_DATE_CHANGE` und `PROGRAM_STATUS_CHANGE` in `changelog.json` erfasst.
  - Persistenter Baselineschutz: `--published-baseline-dir` vergleicht neue Kandidaten bevorzugt gegen den letzten gültigen veröffentlichten Datenbestand statt dauerhaft gegen gebündelte App-Assets; strikter JSON-Parser (`strict_json_loads`) lehnt doppelte JSON-Schlüssel ab.
- **Kryptografisch signierter Paketindex (`package_index.json` + `package_index.json.sig`):**
  - Schema: `app/src/main/resources/schema/package_index.schema.json` (Draft-07).
  - Signaturalgorithmus: Standard-Ed25519 (RFC 8032) ohne Eigenkryptografie – Python-Signierpipeline über `cryptography` oder OpenSSL 3 (`scripts/rockharz_checker/signing.py`, `scripts/publish_rockharz_package.py`), Android-Verifikation über BouncyCastle `org.bouncycastle:bcprov-jdk18on` (`Ed25519SignatureVerifier.kt`, konfiguriert für `minSdk = 26` und auf API-37-Emulator verifiziert; dedizierter API-26-Emulator-Nachweis als offene Beta-Freigabeprüfung dokumentiert).
  - Vollständige kryptografische Bindung **sämtlicher** Paketdateien (`manifest.json`, `bands.json`, `id_registry.json`, `themes.json`, `changelog.json` sowie aller `json/festival_YYYY.json`) über Dateipfad, Bytegröße und SHA-256-Prüfsumme sowie `packageSequence`, `channel`, `publishedAt`, `keyId`.
  - **Schlüsselwechsel-Konzept (`KeyStatus`):** Unterstützung mehrerer vertrauenswürdiger öffentlicher Schlüssel per `keyId` (`ACTIVE`, `VERIFY_ONLY` für Übergangsphasen, `REVOKED` für gesperrte Schlüssel). Keine privaten Produktionsschlüssel im Repository oder in der App; strikte Trennung von Test- (`app/src/archiveTest/`) und Produktions-Builds (`app/src/debug/`, `app/src/release/`).
- **Sichere lokale Datenübernahme & Phase-08A-Härtung (`SafeOnlineHttpClient`, `OnlinePackageVerifier`, `LocalPackageStore`, `OnlineUpdateManager`, `FavoriteSaveCoordinator`):**
  - Ausschließlich festgelegte HTTPS-Endpunkte, manuelle Redirect-Prüfung (max. 3), Timeouts, Größenlimits, Pfad- und Symlink-Schutz, strikte UTF-8-Prüfung und Ablehnung doppelter JSON-Schlüssel.
  - Vollständige Validierung von Ed25519-Signatur, Prüfsummen, Schemata, `FestivalDataPackageValidator`, Identitätsschutz (`CentralIdRegistry`), Archivschutz und strikt steigender `packageSequence` / `dataVersion`.
  - **Saubere Zeitstempel-Garantie (Phase 08A):** `lastSuccessfulCheckAt` (`KEY_LAST_SUCCESSFUL_CHECK_UTC`) und `lastPublishedChangeAt` werden erst aktualisiert, nachdem Signatur-, Integritäts- und vollständige Paketprüfung (inkl. Inhaltsprüfung bei gleicher Sequenz) erfolgreich abgeschlossen wurden. `lastCheckAt`, `lastSuccessfulCheckAt`, `lastPublishedChangeAt` und `lastLocalAdoptionAt` werden getrennt gespeichert.
  - **Ausfallsicherer Rollback- & Equivocation-Schutz (`PackageSecurityFloor`, Phase 08A):** Die höchste akzeptierte `packageSequence`, zugehörige Index- und Datei-SHA-256-Bindungen, pro-Jahr-`dataVersion` sowie `latestYear` werden atomar in `security_floor.json` und redundant in `SharedPreferences` (`KEY_SECURITY_FLOOR_BACKUP_JSON`) gesichert. Ein lokaler Rückfall auf ein älteres bereits validiertes Paket oder gebündelte Assets setzt diese Sicherheitsgrenzen **niemals** zurück. Online-Angebote unterhalb des Security-Floors oder mit abweichendem Inhalt bei identischer `packageSequence` werden strikt abgelehnt; ein aktiver lokaler Rückfall bleibt offline nutzbar und wird in der Ansicht „Änderungen“ transparent ausgewiesen.
  - **Schutz vor veralteten Update-Angeboten & Nebenläufigkeit (Phase 08A):** Bei fehlgeschlagenen, offline oder aktuellen Folgeprüfungen wird ein zuvor angebotenes `pendingOnlineUpdate` verworfen und der Dialog geschlossen. Ein monotoner Generationszähler (`OnlineUpdateSessionTracker`) verhindert, dass parallele oder verspätete Prüfergebnisse neuere UI-Zustände überschreiben. Bei der Aktivierung prüft `applyPendingUpdate` exakt den vom Nutzer bestätigten Paketindex (`confirmedPackageIndexSha256`) erneut gegen die Sicherheitsgrenzen und serialisiert Paketaktivierung sowie Favoritenspeicherung exklusiv über `OnlineUpdateManager.activationMutex` und `FavoriteSaveCoordinator.runExclusiveWithFavorites(...)`.
  - Herunterladen und Schreiben in isolierten Staging-Ordner mit `fsync`, Re-Verifikation von Disk und atomarem Zeigerwechsel (`active_state.json`); Erhalt des zuletzt gültigen Pakets als automatische Rückfallmöglichkeit; jederzeitige Offline-Nutzung; unveränderter Weiterbetrieb bei Fehlern oder Abbruch während der Aktivierung.
  - **Produktive Aktivierungssperre bis Phase 09:** `OnlineUpdateEnvironment.isOnlineActivationAllowed` ist in `debug` und `release` bewusst auf `false` gesperrt, bis die dynamische Alarm-Nachführung in Phase 09 umgesetzt ist; in `RHZ Archiv-Test` (`archiveTest`) läuft der vollständige signierte Simulationsmodus mit eindeutig getrennten Testpaketen und Testschlüsseln.
  - **Favoriten- & Statusschutz:** Favoriten, Benutzereinstellungen, Theme-Auswahl, Filter und betrachtetes Festivaljahr bleiben bei Updates erhalten; abgesagte Bands werden mit `EventStatus.CANCELLED` („ABGESAGT“) gekennzeichnet und nicht gelöscht; keine automatische Favoritenübertragung auf Ersatzbands; keine Änderung der Alarmarchitektur in Phase 08/08A.
- **Änderungshistorie (`ChangeHistoryHelper`, `ChangeHistoryScreen`, `OnlineUpdateDialog`):**
  - Jahresbezogene Ansicht „Änderungen“ (neueste zuerst, nach Kategorien filterbar, Gegenüberstellung Bisher/Neu, Quellenangabe, Favoriten-Kennzeichnung, Antippen öffnet Bandprofil, duplikatfrei bei wiederholter Prüfung).
  - Saubere Unterscheidung der 4 Zeit-/Versionsangaben: *Letzte erfolgreiche Online-Prüfung*, *Letzte veröffentlichte Datenänderung*, *Zeitpunkt der letzten lokalen Datenübernahme* und *Aktuell verwendete Datenversion* sowie verständliche Offline- und Rückfall-Statusanzeige.

## 9. Dynamische Alarmplanung und sichere Datenaktualisierung (Stand Phase 09 / 1.4.0-alpha.10)

- **Gemeinsame gültige Datenquelle für alle Alarmpfade (`FestivalRepositoryManager.loadActiveAlarmPackageSync`):**
  - App-Start, Vorlaufzeitwechsel, Online-Paketaktivierung, `BootReceiver` und `NotificationReceiver` greifen einheitlich auf dieselbe Datenquelle zu (aktives validiertes lokales Online-Paket → gültiges Rückfallpaket → gebündelte App-Assets) und ermitteln über `resolveActiveAlarmYear(...)` stets das tatsächliche aktive (nicht-archivierte) Festivaljahr – unabhängig davon, welches Archivjahr der Nutzer gerade betrachtet.
- **Idempotenter, fehlertoleranter Abgleich (`DynamicAlarmReconciler` & `AlarmSyncStateStore`):**
  - Speichert pro tatsächlich eingeplantem Alarm einen unveränderlichen Fingerabdruck (`ScheduledAlarmRecord`: Event-ID, Jahr, Bandname, Bühne, Signing-Flag, Start-/End-/Auslösezeit, Vorlaufzeit, Exaktheit, Paketsequenz) sowie den ausstehenden Abgleichschlüssel (`pendingSyncTargetKey`) synchron via `.commit()` in `rockharz_alarm_sync_state`.
  - Behandelt Zeit-/Tagesverschiebung (alt stornieren, neu planen), Bühnenwechsel (PendingIntent-Text aktualisieren), bestätigte Absage (`EventStatus.CANCELLED`: Alarm stornieren, Favorit erhalten), Ersatzband (streng getrennt, keine automatische Favoriten-/Erinnerungsübernahme), erstmalige Terminierung, Autogrammstunden, entfernte Favoriten, Vorlaufzeitänderung sowie ausgeschalteten Wecker (`-1`) einheitlich in `Europe/Berlin` mit `06:00`-Uhr-Festivaltagesgrenze.
  - Wiederholte Läufe mit unverändertem Stand erzeugen **0** redundante `AlarmManager`-Aufrufe; Stornierungen betreffen ausschließlich eigene bekannte/getrackte Event-IDs (niemals `FavoritesMigrationHelper.HISTORICAL_CONFLICT_IDS`).
- **Azyklische Sperrreihenfolge & Konsistenz bei Abstürzen (`LocalPackageStore`, `OnlineUpdateManager`, `FavoriteSaveCoordinator`):**
  - Strikte Sperrreihenfolge ohne Deadlock-Gefahr: `OnlineUpdateManager.activationMutex` → `FavoriteSaveCoordinator.executionMutex` → `LocalPackageStore.storeLock` → `FestivalRepositoryManager.migrationLock` → `AlarmIdRegistry.globalLock` → `SharedPrefsAlarmSyncStorage.globalLock`.
  - Bei der atomaren Aktivierung eines Pakets wird `alarmSyncPending = true` direkt in `active_state.json` festgehalten und erst nach vollständigem Abgleich über `markAlarmSyncResult(...)` zurückgesetzt. Bei einem Fehler beim Schreiben von `security_floor.json` nach dem atomaren Commit von `active_state.json` wird das bereits aktivierte Paket nicht gelöscht und nicht irrtümlich als fehlgeschlagen gemeldet; beim nächsten Start rekonstruiert `loadActiveOrFallbackPackage()` `security_floor.json` automatisch.
- **Systemereignisse & Live-Validierung (`BootReceiver`, `NotificationReceiver`):**
  - `BootReceiver` stellt Alarme bei `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED` und `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` serialisiert über `FavoriteSaveRuntime` wieder her.
  - `NotificationReceiver` prüft über `NotificationDeliveryValidator` zum Auslösezeitpunkt live gegen das aktive Paket (Event-ID, Favoritenstatus, Zeitabweichung ≤ 60 s, nicht abgesagt/archiviert/beendet, Wecker aktiv, Berechtigung), unterdrückt veraltete PendingIntents und nutzt aktuelle Bühnen-/Banddaten.
- **Produktive Online-Aktivierung & offene Punkte für die Produktivfreigabe:**
  - `OnlineUpdateEnvironment.isOnlineActivationAllowed` bleibt in `debug` und `release` bis zum Abschluss der manuellen Abnahme, der Kompatibilitätsprüfungen (Python `3.12` und Android API `26`), der Erzeugung produktiver Ed25519-Schlüssel außerhalb des Repositories, des Merges auf `master` mit GitHub-Pages-Aktivierung sowie der physischen Gerätetests (Phase 10) auf `false` gesperrt.

## 10. Automatische Bandrecherche, inhaltsgebundene Freigabe & dynamische Spotify-Verlinkung (Stand Phase 09C / 1.4.0-alpha.12)

- **Dauerhafte Recherche- & Freigabe-Pipeline (`scripts/rockharz_checker/band_research.py`, `scripts/research_new_bands.py`, `scripts/check_rockharz_data.py`, `.github/workflows/rockharz-band-research.yml`):**
  - Reine Python-3.12-Standardbibliothek ohne kostenpflichtige KI-APIs; recherchiert neu erkannte Bands gegen MusicBrainz, Wikidata, offizielle Band-Webseiten und Spotify-oEmbed mit HTTPS-/Host-/Größen-/Retry-/Rate-Limit-Schutz sowie persistentem Cache (`research_cache.json`).
  - Schützt kuratierte Phase-09B-Profile (`CuratedProfileGuard`) und stabile `bandId`s, markiert Homonyme (`AMBIGUOUS`), fehlende Belege, Jahreskonflikte (`YEAR_CONFLICT`) und Solokünstler-Geburtsjahre (`SOLO_ARTIST_NO_BIRTH_YEAR`) transparent als `MANUAL_REVIEW_REQUIRED` ohne automatischen Spotify-Link und erfindet keine Fakten oder Trivia.
  - Jede redaktionelle Freigabe (`approve`) ist über `approvedContentSha256` und `approvedBandId` kryptografisch an Store-Schlüssel, äußere `bandId`, `proposedProfile.bandId`, Bandnamen und Profilinhalt gebunden; spätere Änderungen oder Identitäts-Umbiegungen (`APPROVAL_INVALIDATED` / `IDENTITY_MISMATCH`) werden vor jeder Ausgabeänderung abgelehnt.
  - `apply_approved_proposals` erhält bereits angewendete (`APPLIED`) Vorschläge bei wiederholten Läufen idempotent, blockiert überlappende Ein-/Ausgabeverzeichnisse, Verknüpfungen (Symlinks/Junctions), fremde nicht-leere Ordner sowie Projektbestände und ersetzt das Ausgabeverzeichnis transaktional mit automatischem Rollback bei Fehlern.
- **Dynamische Spotify-Vertrauenskette (`bands.schema.json`, `SpotifyVerification`, `FestivalDataPackageValidator.kt`, `validator.py`, `FestivalRepositoryManager.kt`, `SpotifyHelper.kt`, `FestivalComponents.kt`):**
  - Optionales `spotifyVerification`-Objekt (`status = "VERIFIED"`, `verifiedBandId`, `verifiedSpotifyId`, `verifiedAt`, `approvalSha256`, `sourceUrl`) wird in Python und Android streng gegen `bandId`, `spotifyId`, `spotifyUrl` (`https://open.spotify.com/artist/<22-Zeichen-ID>`) sowie die identische Zuordnung in `id_registry.json` validiert.
  - Ab App-Version `1.4.0-alpha.12` (`versionCode = 26`) öffnen neue Bands aus aktivierten, Ed25519-signierten Datenpaketen (`isFromTrustedPackage = true`) direkt ihr verifiziertes Spotify-Profil ohne festen Eintrag in `SpotifyHelper.VERIFIED_ARTIST_MAP`. Bestehende 164 Links, 3 Fallbacks und Pakete `#1`–`#7` bleiben zu 100 % abwärtskompatibel; unverifizierte oder widersprüchliche Angaben fallen jederzeit sicher auf die Spotify-Suche zurück.
  - **Robuster Spotify-Suchfallback:** Unverifizierte Bands versuchen auf Android zunächst den nativen Deep-Link `spotify:search:<query>` und fallen ohne installierte Spotify-App im mobilen Browser auf `https://open.spotify.com/search/results/<query>` zurück (verhindert Spotifys Mobile-Web-Redirect von `/search/<query>` auf `/search/recent`).
  - Detaildokumentation siehe `docs/BAND_RECHERCHE_AUTOMATIK.md`.

## 11. Technische Integration echter Bandbilder, Medienfreigabe & Offline-Verfügbarkeit (Stand Phase 09D / 1.4.0-alpha.13)

- **Inhaltsgebundene Medienfreigabe & Widerruf (`bands.schema.json`, `DynamicFestivalModels.kt`, `MediaValidator.kt`, `FestivalDataPackageValidator.kt`, `validator.py`, `signing.py`, `diff_engine.py`):**
  - Optionales `mediaVerification`-Objekt (`status = VERIFIED | REVOKED`, `verifiedBandId`, `verifiedImageId`, `verifiedSha256`, `verifiedAt`, `approvalSha256`, `sourceUrl` sowie `revokedAt`/`revocationReason` bei Widerruf). Das Feld `isApproved` bleibt im Roh-JSON strikt verboten (`additionalProperties: false`) und wird ausschließlich zur Laufzeit nach Prüfung von `RHZ-MEDIA-APPROVAL-V1` (`approvalSha256`), SPDX-Lizenzvollständigkeit (ohne generisches `Attribution`) und binärer Dateiintegrität (SHA-256 + Magic Bytes + `<= 2 MB`) gesetzt.
  - Binäre Paketdateien unter `band_images/*.{jpg,jpeg,png,webp}` sind vollständig in `package_index.json` (Ed25519-signiert) und `BundledPackageChecksums.kt` gebunden; `diff_engine.py` übernimmt referenzierte `band_images/*` byte-identisch in neue Kandidatenpakete.
  - Unfreigegebene, manipulierte oder widerrufene Bilder werden sicher isoliert (`unapprovedImagesMap`, `invalidImagesMap`, `revokedImagesMap`), ohne Bandprofile oder Datenpakete zu beschädigen; widerrufene Bilder werden bei Paketaktivierung sofort aus RAM, Temp-Cache und Offline-Speicher entfernt.
- **Dreistufige Offline-Speicherarchitektur & sicherer Downloader (`ImageCacheModels.kt`, `LocalPackageStore.kt`, `FestivalRepositoryManager.kt`, `FestivalComponents.kt`):**
  - Klare Trennung zwischen RAM-Cache (`10 MB`), temporärem OS-Cache (`cacheDir/band_image_cache`, `10 MB`) und dediziertem persistentem Offline-Speicher (`filesDir/band_images_offline`, `BandImageOfflineStore`, `40 MB`, atomares Schreiben mit `fd.sync()`, SHA-256-/Magic-Byte-Prüfung, automatisches Löschen korrupter Dateien, LRU-Limit).
  - Abgesicherter HTTPS-Downloader (`SafeImageDownloader`) mit Host-Allowlist (`upload.wikimedia.org`, `thumb.wikimedia.org`, `schibby0815.github.io`), DNS-Public-IP-/SSRF-Schutz, max. 3 validierten Redirects, `<= 2 MB`-Stream-Cap und sicherem Bitmap-Downsampling (`<= 2048 px`).
  - `BandDetailDialog` und `FullscreenImageZoomContent` (mit begrenztem Zoom/Pan & Doppeltipp via `FullscreenZoomMath.kt`, gerendert direkt im regulären Edge-to-Edge-Activity-Fenster der `MainActivity` statt im Compose-1.7-`Dialog`-Fenster, sodass die untere Urheber-/Lizenzleiste unter Android 15+/API 37 stets vollständig oberhalb der Navigationsleiste liegt; inkl. lizenzäquivalenter Deduplizierung in `formatAttributionLine` für SPDX-/Anzeigenamen wie `CC-BY-SA-4.0` ≡ `CC BY-SA 4.0`) sowie `BandImageLicenseDialog` unterstützen alle 6 Ladezustände, Hochformat-/Querformat-Framing, kompakte Quellenangaben und offline-lesbare Lizenzinformationen (externe Links nur auf Nutzertipp).
  - **Pilotbestand & Testpakete:** 13 einzeln geprüfte CC-Bandfotos (`docs/band_research/pilot_band_images.json`; 11 im Bundled-Bestand + `2` Updates in `#9`/`#10`; 10 Pilotbands), inklusive vollständigem Online-Testpfad `#9` (Erstauslieferung + Accept v1) -> `#10` (Accept v2 + Feuerschwanz-Update + Widerruf von `biohazard` ohne Auswirkung auf bestehende Pakete `#1`–`#8`).
  - **Abnahmestatus (Phase 09D abgeschlossen):** Unabhängig durch Codex am 12.12.2026 abgenommen (manuelle Vollbild-, Lizenz-, Offline-Neustart-, `#10`-Integritäts- und Benutzerdaten-Prüfung auf Pixel 10 `emulator-5554` sowie **7/7** Android-UI-Tests in `Phase09DFullscreenImageUiAndroidTest` inkl. Zweifingerzoom und wiederhergestellter `100.dp`-Grenze auf separatem API-37-Testemulator mit Espresso `3.7.0`). Detaildokumentation siehe `docs/BILDINTEGRATION_ARCHITEKTUR.md`.

Folgende offene Punkte und Beta-Freigabeprüfungen bleiben für Phase 10 und die spätere Produktivfreigabe dokumentiert:
1. **Offene Kompatibilitätsprüfungen für Beta-Freigabe (Phase 10):** Reale Ausführung der Python-Testsuite unter **Python 3.12** (lokal Python `3.15.2`; **52/52 Tests** + AST-Audit bestanden) sowie Ed25519-Verifikation, lokale Paketaktivierung, Alarmplanung, dynamische Spotify-Auflösung und Bandbild-Offline-Speicherung auf einem separaten **Android-API-26-Testemulator/-Gerät** (die 7 Phase-09D-UI-Tests wurden auf einem separaten API-37-Testemulator mit Espresso `3.7.0` erfolgreich bestanden; `emulator-5554` bleibt als manuelles Abnahmegerät gemäß `docs/TESTPLAN.md` geschützt).
2. **Produktive Signierschlüssel und Veröffentlichungspipeline:** Erzeugung produktiver Ed25519-Schlüssel außerhalb des Repositories, Einbindung der öffentlichen Produktivschlüssel, Merge der vorbereiteten Workflows auf `master` (unter Erhalt des bereits auf `master` aktiven `.github/workflows/keepalive.yml`, Commits `76ae3bf` & `db9f600`), Aktivierung von GitHub Pages (Phase 09F/09G) sowie anschließende Freischaltung von `isOnlineActivationAllowed`.
3. **Vollständiger Import geprüfter Bandbilder (Phase 09E):** Schrittweise Ergänzung weiterer einzeln geprüfter Bandfotos für sämtliche Festivaljahre sowie automatische Bildvorschläge für neu erkannte Bands über die Phase-09D-Architektur (inkl. Entscheidung über On-Demand-Downloads vs. separate signierte Medienpakete).
4. **Spätere UI-Überarbeitung, interaktives App-Tutorial & Datenschutzerklärung:** Vorgemerkte Folgeaufgaben gemäß `docs/ENTWICKLUNGSFAHRPLAN.md` nach Abstimmung mit dem Nutzer (insb. Prüfung der Datenschutzerklärung vor etwaiger Aktivierung von On-Demand-Bildabrufen).
5. **Vollständiger Bibliotheks-, Lizenz- und Sicherheits-Audit:** Formales Audit von `com.networknt:json-schema-validator`, Jackson und `org.bouncycastle:bcprov-jdk18on`.
6. **Physische Gerätetests und Beta (Phase 10):** Abschließende Laufzeit-, Boot-, Doze-, Native-Spotify-App- und Regressionstests auf echten physischen Geräten, spätere Bereinigung alter Paritäts-Textberichte (`app/docs/*parity*report*.txt`) sowie Beta-Release `1.4.0-beta.1`.
