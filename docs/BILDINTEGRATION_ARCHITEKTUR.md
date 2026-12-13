# Bildintegration, Medienfreigabe und Offline-Verfügbarkeit

## Stand nach der Geräteabnahme von Phase 09E

Der signierte Index erlaubt bis zu 50 Kerndateien und 500 Mediendateien bei höchstens 100 MiB pro Paket. Der persistente Offline-Bildspeicher ist auf 80 MiB begrenzt. Der Update-Manager prüft lokal vorhandene Medien anhand der gebundenen Größe und SHA-256, bevor er fehlende Bilddaten lädt. Im Archiv blieb beim Wechsel #13 → #14 der gesamte Bestand von 46 Bilddateien erhalten. Ergebnisse und Bildrechte sind im [Recherchebericht](BILDRECHERCHE_BERICHT.md) dokumentiert.

## Historischer Pilotstand von Phase 09D

Stand: **12.12.2026** | Zielversion: **`1.4.0-alpha.13` (`versionCode = 27`)** | Branch: `feature/festival-years-dynamic-data`

Dieses Dokument beschreibt die vollständige technische, rechtliche und sicherheitsrelevante Architektur für echte, einzeln geprüfte Bandfotos im **RHZ Band Planer**.

---

## 1. Ziele & Leitprinzipien

1. **Keine ungesicherten Rechte:** Jedes in der App angezeigte Bandfoto durchläuft eine verpflichtende Einzelprüfung auf eindeutige, standardisierte Lizenz (`CC BY`, `CC BY-SA`, `CC0` mit vollständiger SPDX-ID und HTTPS-Lizenz-URL), Urheberangabe, Quellseite und visuelle Motivkontrolle. Generische Angaben wie bloßes `{{Attribution}}` werden strikt abgelehnt; Bandlogos bleiben in der Pilotphase vollständig ausgeschlossen (`logoUrl: null`).
2. **Kryptografisch inhaltsgebundene Freigabe (`mediaVerification`):** Das Roh-JSON darf niemals selbst `isApproved: true` setzen (Schema `additionalProperties: false` lehnt es ab; `JsonDataParserValidator` setzt immer `isApproved = false`). Erst `FestivalDataPackageValidator` / `MediaValidator` befördern ein Bild nach vollständiger Prüfung des `RHZ-MEDIA-APPROVAL-V1`-Hashes (`approvalSha256`), der Paketdatei (SHA-256 + Magic Bytes + Größenlimit `<= 2 MB`) und der Lizenzvollständigkeit zur Laufzeit auf `isApproved = true`.
3. **Verbindlicher Offline-Betrieb:** Einmal über ein signiertes Paket oder verifizierten Abruf vorhandene Bandfotos liegen im dedizierten persistenten Offline-Speicher (`filesDir/band_images_offline`) bzw. im signierten aktiven Paket oder den gebündelten Assets und werden ohne jede Internetverbindung angezeigt.
4. **Sofortige Widerrufbarkeit (`REVOKED`):** Bei nachträglichem Lizenzwiderruf genügt ein neues signiertes Datenpaket mit `mediaVerification.status = "REVOKED"`. Die App sperrt das Bild sofort und löscht betroffene Dateien umgehend aus RAM-Cache, Temp-Cache (`cacheDir`) und persistentem Offline-Speicher (`filesDir/band_images_offline`).
5. **Keine hartcodierten Band-/URL-Listen:** Neue Bandfotos für künftige Festivaljahre (2027, 2028+) gelangen ohne App-Update allein über signierte Datenpakete in die App.

---

## 2. Pilot-Bildauswahl & Einzel-Rechteprüfung (13 geprüfte Fotos, 1 bewusst zurückgestellte Band)

Alle 13 Pilotfotos wurden als skalierte `960px`-JPEGs von Wikimedia Commons bezogen, einzeln auf Dateibeschreibungsseite, SPDX-Lizenz, Urheber und Motiv (Sichtprüfung) verifiziert und in `docs/band_research/pilot_band_images.json` protokolliert:

| Band (`bandId`) | Jahr | Bereich | `imageId` | Maße (px) | Größe | Lizenz (SPDX) | Urheber |
|---|---:|---|---|---:|---:|---|---|
| Heavysaurus (`band_heavysaurus`) | 2026 | Main + ArchiveTest + `#9` | `img_heavysaurus_live_2026` | 960×640 | 207.853 B | `CC-BY-SA-4.0` | Steffen Prößdorf |
| Feuerschwanz (`band_feuerschwanz`) | 2026 | Main + ArchiveTest + `#9` | `img_feuerschwanz_wacken_2024` | 960×1440 | 255.775 B | `CC-BY-SA-4.0` | Sven Mandel |
| Kreator (`band_kreator`) | 2026 | Main + ArchiveTest + `#9` | `img_kreator_tuska_2013` | 960×720 | 132.785 B | `CC-BY-SA-3.0` | Cecil |
| Doro (`band_doro`) | 2026 | Main + ArchiveTest + `#9` | `img_doro_norway_2009` | 960×720 | 209.242 B | `CC-BY-3.0` | Dark Apostrophe |
| Arch Enemy (`band_arch_enemy`) | 2027 | Main + ArchiveTest + `#9` | `img_arch_enemy_reload_2026` | 960×1439 | 289.438 B | `CC-BY-SA-4.0` | Josef Flottmeyer |
| Accept (`band_accept`) | 2027 | Main + ArchiveTest (v1) | `img_accept_wacken_2024_v1` | 960×640 | 93.886 B | `CC-BY-SA-4.0` | Sven Mandel |
| Gutalax (`band_gutalax`) | 2027 | Main + ArchiveTest + `#9` | `img_gutalax_orto_2019` | 960×665 | 80.362 B | `CC-BY-SA-4.0` | 56jhoG |
| Coppelius (`band_coppelius`) | 2027 | Main + ArchiveTest + `#9` | `img_coppelius_wgt_2013` | 960×639 | 91.118 B | `CC-BY-2.0` | Peter Samow |
| Apocalyptica (`band_apocalyptica`) | 2025 | ArchiveTest + `#9` | `img_apocalyptica_rockhal_2024` | 960×640 | 76.201 B | `CC-BY-4.0` | WanderingTrad |
| Aephanemer (`band_aephanemer`) | 2025 | ArchiveTest + `#9` | `img_aephanemer_2023` | 960×1279 | 338.742 B | `CC-BY-2.0` | Stéphane Gallay |
| Powerwolf (`band_powerwolf`) | 2025 | ArchiveTest + `#9` | `img_powerwolf_wacken_2026` | 960×720 | 128.474 B | `CC-BY-SA-4.0` | Josef Flottmeyer |
| Sabaton (`band_sabaton`) | 2027 | Signiertes Paket `#9` (neu) | `img_sabaton_norway_2010` | 960×720 | 160.721 B | `CC-BY-3.0` | Dark Apostrophe |
| Accept (`band_accept`) | 2027 | Signiertes Paket `#9` (Update v2) | `img_accept_wacken_2024_v2` | 960×1440 | 227.333 B | `CC-BY-SA-4.0` | Sven Mandel |

**Bewusst zurückgestellt:**
- **Rauhbein (`band_rauhbein`, 2026):** Sämtliche auf Wikimedia Commons vorhandenen Fotos (S. Bollmann, 2023–2026) tragen lediglich das generische Template `{{Attribution}}` ohne standardisierte Creative-Commons-Lizenz und Lizenz-URL. `band_rauhbein` bleibt daher bewusst ohne Foto (`images: []`).
- **Isolations-Testfall in Paket `#9`:** `band_dust_bolt` enthält im signierten Testpaket `#9` (`v9_band_images`) absichtlich einen unfreigegebenen Kandidaten (`mediaVerification: null`, Lizenz `"Attribution"`), der von der App sicher isoliert (`unapprovedImagesMap`) und niemals angezeigt wird.

---

## 3. Datenmodell, Schema & Freigabe-Prüfkette

### Schema (`app/src/main/resources/schema/bands.schema.json`)
- Optionale Zusatzfelder auf `BandImage`: `title`, `localAssetPath` (`^band_images/[a-zA-Z0-9._-]+\.(jpg|jpeg|png|webp)$`), `mimeType`, `width` (`1..2048`), `height` (`1..2048`), `fileSizeBytes` (`1..2097152`), `focalBiasY` (`0.0..1.0`).
- Optionales Zusatzfeld auf `LicenseInfo`: `modificationNotice` (dokumentiert Skalierungen/Bearbeitungen gemäß CC-Pflicht).
- Neues optionales Objekt `mediaVerification`:
  - `status`: `"VERIFIED"` oder `"REVOKED"`
  - `verifiedBandId`, `verifiedImageId`, `verifiedSha256` (64-stelliges Hex), `verifiedAt` (ISO-8601 UTC), `approvalSha256` (64-stelliges Hex), `sourceUrl` (HTTPS)
  - Bei `REVOKED`: zusätzlich `revokedAt` und `revocationReason`
- `isApproved` bleibt im JSON-Schema über `additionalProperties: false` strikt verboten.

### Deterministischer Freigabe-Hash (`RHZ-MEDIA-APPROVAL-V1`)
Identisch in Kotlin (`MediaVerification.computeApprovalSha256`) und Python (`validator.compute_media_approval_sha256`) berechnet als SHA-256 über die `\n`-getrennte kanonische Sequenz:
```
RHZ-MEDIA-APPROVAL-V1
bandId | imageId | imageType | url | localAssetPath | checksum | author | sourceUrl
license.licenseName | license.spdxId | license.url | license.attributionText | license.modificationNotice
```
Jede nachträgliche Manipulation an URL, Datei-Hash, Urheber, Lizenz, Namensnennung oder Bandzuordnung entwertet `approvalSha256` sofort.

### Validierung & Fehlerisolierung
- **Python (`scripts/rockharz_checker/validator.py`, `signing.py`, `diff_engine.py`):** Unterstützt binäre Dateien unter `band_images/*` (kein UTF-8-Decode, `<= 2 MB`, JPEG/PNG/WebP Magic Bytes, exakte Referenzierung durch `bands.json`, keine verwaisten Binärdateien). `diff_engine.py` übernimmt referenzierte `band_images/*`-Dateien byte-identisch in neue Kandidatenpakete. Manipulierte `VERIFIED`-Einträge erzeugen harte Validierungsfehler; fehlende `mediaVerification` oder `REVOKED` werden mit Warnung sicher isoliert.
- **Android (`MediaValidator.kt`, `FestivalDataPackageValidator.kt`, `OnlinePackageVerifier.kt`):** Befördert ausschließlich vollständig konsistente `VERIFIED`-Bilder auf `isApproved = true`. Unfreigegebene, manipulierte oder widerrufene Einträge werden in getrennten Maps (`unapprovedImagesMap`, `invalidImagesMap`, `revokedImagesMap`) isoliert, ohne das gesamte Festival- oder Bandprofil unbrauchbar zu machen. Bei Aktivierung eines Pakets entfernt `FestivalRepositoryManager` alle `revokedImages` sofort über `ImageCacheManager.purgeRevokedImagesForBands(...)`.

---

## 4. Speicherarchitektur, Sicherheit & Skalierung

### Klare Trennung der drei Speicherebenen (`ImageCacheModels.kt`)
1. **RAM-Cache (`LruCache`, max. `10 MB`):** Schneller In-Memory-Zugriff für bereits dekodierte `ImageBitmap`s; sofortige Bereinigung bei Widerruf (`evictImage`).
2. **Temporärer OS-Cache (`cacheDir/band_image_cache`, max. `10 MB`):** Kurzlebige Zwischenablage, darf vom Betriebssystem jederzeit verdrängt werden.
3. **Persistenter Offline-Speicher (`filesDir/band_images_offline`, `BandImageOfflineStore`, max. `40 MB`):**
   - Vom Betriebssystem nicht automatisch bereinigt → garantiert dauerhafte Offline-Verfügbarkeit.
   - Atomares Schreiben über `.tmp` + `FileDescriptor.sync()` + `ATOMIC_MOVE`/`REPLACE_EXISTING`.
   - Verifiziert Größe (`<= 2 MB`), Magic Bytes und exakten `SHA-256` **vor** dem Schreiben und **vor** jedem Dekodieren.
   - Beschädigte oder manipulierte Dateien werden beim Lesen automatisch gelöscht (`VerifiedImageBytesResult.Corrupted`).
   - Feste LRU-Verdrängung nach Änderungszeit bei Überschreiten von `40 MB`; Schutz vor Symlinks und Path-Traversal.

### Ladereihenfolge (`ImageCacheManager.loadBandImageState`)
1. Prüfung auf Widerruf (`REVOKED` → sofortige Bereinigung & Zustand `Revoked`) und Freigabe (`!isApproved` → `NoApprovedImage`).
2. RAM-Cache → Aktives signiertes Datenpaket (`LocalPackageStore.resolveActivePackageMediaFile`) → Persistenter Offline-Speicher (`BandImageOfflineStore`) → Gebündelte Assets (`assets/band_images/...`) → Temporärer Cache → Optionaler abgesicherter HTTPS-Abruf (`SafeImageDownloader`, nur wenn Online-Abruf aktiviert & Netz verfügbar).
3. Sicheres Dekodieren (`decodeBoundedBitmapFromBytes`): `inJustDecodeBounds`, Dekodierbomben-Sperre (`<= 16384 px` Rohmaße), Zweierpotenz-Downsampling (`calculateSafeInSampleSize` auf `<= 2048 px`).

### Abgesicherter HTTPS-Download (`SafeImageDownloader`)
- Erlaubt ausschließlich `https://` auf explizit freigegebenen Hosts (`upload.wikimedia.org`, `thumb.wikimedia.org`, `schibby0815.github.io`).
- Blockiert `http://`, `file://`, `data:`, `javascript:`, `localhost`, `.local`, `.internal` sowie private/Loopback/Link-Local/Multicast-IPv4/IPv6-Adressen — sowohl syntaktisch als auch nach DNS-Auflösung (`validateResolvedPublicHost`, Schutz vor DNS-Rebinding).
- Manuelle Redirect-Prüfung (max. 3 Hops, jeder Hop erneut gegen Allowlist & Public-IP geprüft), feste Timeouts (`8 s` Connect / `15 s` Read), Streaming-Cap `<= 2 MB`, Content-Type-, Magic-Byte- und SHA-256-Prüfung vor Rückgabe.

### Skalierung für zukünftige Vollimporte (167+ Bands & weitere Festivaljahre)
- **Pilotbestand:** 8 gebündelte Bilder in `main/assets` (`1,36 MB`), 11 in `archiveTest/assets` (`1,90 MB`), 12 in Paket `#9` (`2,20 MB`), Durchschnitt ~`170 KB` pro `960px`-JPEG.
- **Hochrechnung für 167 Bands:** Bei ~`150–180 KB` pro optimiertem WebP/JPEG entspräche ein vollständiger Satz von 167 Bandbildern ca. `25–30 MB` — bequem innerhalb des `40 MB`-Limits von `BandImageOfflineStore` und des `50 MB`-Paketlimits (`FestivalDataPackageValidator.MAX_TOTAL_PACKAGE_SIZE_BYTES`), jedoch zu groß für ein direktes Bündeln in der APK (`app-release-unsigned.apk` aktuell `3,44 MB`).
- **Empfohlene künftige Strategie (Phase 09E+):** Kleine Kernauswahl oder leere Assets in der APK, Vollbestand über signierte Pakete mit On-Demand-Abruf über `SafeImageDownloader` (oder signierte getrennte Jahres-Medienpakete) und dauerhafte Ablage im `40 MB`-Offline-Store.

---

## 5. Benutzeroberfläche & Lizenzanzeige (`FestivalComponents.kt`)

- **`BandDetailDialog` & Activity-Fenster-Overlay (`MainActivity.kt`, `FestivalComponents.kt`, `FestivalScreens.kt`, `ChangeHistoryScreen.kt`):**
  - Lädt Bilder asynchron auf `Dispatchers.IO` (`produceState`) und behandelt alle 6 Zustände (`NoApprovedImage`, `Loading`, `Loaded`, `OfflineUnavailable`, `InvalidOrCorrupted`, `Revoked`). Hochformatfotos (z. B. Feuerschwanz, Arch Enemy, Aephanemer, Accept v2) werden ohne Abschneiden von Köpfen über `ContentScale.Fit` auf abgedunkeltem Hintergrund gerendert; Querformatfotos nutzen `ContentScale.Crop` mit oberkantenbetontem `BiasAlignment` aus `focalBiasY`.
  - Wird im produktiven App-Fluss analog zu `ThemeEditorDialog` direkt im Root-`Box(Modifier.fillMaxSize())` der `MainActivity` gerendert (`useActivityWindowOverlay = true`, inkl. `BackHandler` und `navigationBarsPadding()`), ohne ein zusätzliches schwebendes Compose-1.7-`Dialog`-Fenster. Die Portrait-Ausrichtungssperre der `MainActivity` bleibt unverändert erhalten.
- **Kompakte Urheber- & Lizenzzeile + `BandImageLicenseDialog`:** Unter jedem angezeigten Foto erscheint eine kompakte Quellen-/Lizenzzeile sowie der antippbare Hinweis **`Bildinfo & Lizenz`**. Der Dialog (Standard-Material-3-`AlertDialog`) zeigt offline-lesbar Titel, Beschreibung, Urheber, Lizenz, SPDX-ID, Namensnennungstext, Bearbeitungshinweis, lokale Quelle (Paket/Asset/Offline-Speicher) sowie optionale externe Links zur Quell- und Lizenzseite, die **ausschließlich nach explizitem Nutzertipp** im Browser geöffnet werden.
- **`FullscreenImageZoomContent`, `FullscreenImageZoomDialog` & `FullscreenZoomMath` (`FullscreenZoomMath.kt`, `FestivalComponents.kt`):**
  - **Bewiesene Ursache der abgeschnittenen unteren Leiste im 1. Korrekturlauf (Compose UI `1.7.5` + Android 15+/API 37):** In `androidx.compose.ui.window.AndroidDialog.android.kt` (`ui-android:1.7.5`) nutzt `DialogWrapper` ab Android 12 (`Build.VERSION_CODES.S`) stets `R.style.DialogWindowTheme` (`windowIsFloating = true`) und überschreibt in `DialogLayout.internalOnMeasure`/`internalOnLayout` bei `usePlatformDefaultWidth = false` die verfügbare Fensterhöhe durch `displayHeight = configuration.screenHeightDp * density` sowie ein fixes Pixel-`window.setLayout(child.measuredWidth, child.measuredHeight)`. Unter erzwungenem Edge-to-Edge auf API 37 (`targetSdk = 37`) schob dies die untere Attributionsleiste um ~`58–60 dp` (`~150 px`) aus dem sichtbaren Bildschirm bzw. hinter die Android-Gestenleiste.
  - **Architektur-Fix (2. Korrekturlauf):** Der Vollbild-Bildbetrachter (`FullscreenImageZoomContent`) wird jetzt direkt als Vollbild-Layer innerhalb des regulären Edge-to-Edge-`MainActivity`-Fensters gerendert (mit `BackHandler`, temporär hellen Systemleisten-Icons auf schwarzem Vollbild-Hintergrund und exakten `WindowInsets.safeDrawing` ohne feste Geräte-Pixel-Offsets).
  - **Strikte 3-Zonen-Aufteilung innerhalb von `WindowInsets.safeDrawing`:**
    1. Obere Steuerungsleiste (`TOP_CONTROLS`, horizontal scrollbar als Fallback bei großer Systemschrift),
    2. Geklippter, streng begrenzter Zoom-/Pan-Viewport (`VIEWPORT` + `IMAGE_CONTENT`, `weight(1f).clipToBounds()`), der niemals hinter die Navigationsleiste oder über die Leisten ragen kann,
    3. Dedizierte untere Bildunterschrifts- und Urheber-/Lizenzleiste (`ATTRIBUTION_BAR`, vollständig oberhalb der Android-Navigationsleiste, antippbar zum Öffnen des `BandImageLicenseDialog`): Die Bildunterschrift liegt in einem eigenen begrenzt scrollbaren Container (`heightIn(max = 44..88.dp)`), sodass Fotograf/Urheber und Lizenz (`FullscreenZoomMath.formatAttributionLine`) auch bei extrem langen Texten, großer Systemschrift (`1.8x`) und kompakten Fenstern direkt beim Öffnen sichtbar bleiben.
  - **Lizenz-Äquivalenzprüfung ohne Doppelanzeige (`FullscreenZoomMath.formatAttributionLine`):** Erkennt gleichwertige SPDX- und Anzeigenamen-Schreibweisen unabhängig von Groß-/Kleinschreibung und Trennzeichen (`-`, `_`, Leerzeichen – z. B. `CC-BY-SA-4.0` ≡ `CC BY-SA 4.0`, `CC-BY-3.0` ≡ `CC BY 3.0`, `CC0-1.0` ≡ `CC0 1.0`), sodass Original-Namensnennungen wie `Sven Mandel / CC-BY-SA-4.0, via Wikimedia Commons` unverändert und ohne angehängtes `· CC BY-SA 4.0` erscheinen. Unterschiedliche Lizenzbedingungen (`CC BY 4.0` vs. `CC BY-SA 4.0` vs. `CC BY-NC 4.0`), Versionen (`3.0` vs. `4.0`) oder Portierungen (`3.0 DE` vs. `3.0`) bleiben strikt getrennt; fehlende Urheber- oder Lizenzangaben werden weiterhin ergänzt.
  - Begrenztes Zoomen (`1f..5f`) und achsenunabhängiges Verschieben (`FullscreenZoomMath`): bei `scale == 1f` sind horizontale und vertikale Pan-Grenzen exakt `0f` (kein Herausschieben aus dem Sichtbereich); bei Vergrößerung werden X- und Y-Grenzen separat aus eingepasster Bildgröße, Seitenverhältnis, Viewport und Zoomfaktor berechnet und bei Pinch-out, `-`-Button oder Viewport-Änderung automatisch nachgeklemmt. Konfliktfreier Doppeltipp (`1f ↔ 2.5f`) ergänzt Pinch-Zoom sowie `+`, `-` und `Reset`.

---

## 6. Vorbereitung auf automatische Bandrecherche & UTC-Prüfzeitstempel (Phase 09C → 09D+)

In `scripts/rockharz_checker/band_research.py` und `scripts/rockharz_checker/validator.py` wurden dauerhafte Schnittstellen und Plausibilitätsprüfungen vorbereitet:
- `ImageResearchCandidate` (mit fester Sicherheitssperre `is_auto_publishable: bool = False`)
- `evaluate_image_candidate_for_review(candidate)` (prüft URL, SPDX-Lizenz, Urheber, Dateipfad, SHA-256, Maße & Dateigröße; erteilt niemals automatische Freigabe)
- `build_verified_media_entry(candidate, verified_at=None)` (erzeugt nach manueller Prüfung einen `RHZ-MEDIA-APPROVAL-V1`-gebundenen `VERIFIED`-Eintrag, nutzt standardmäßig echte UTC-Zeit `datetime.now(timezone.utc)` und lehnt Zukunfts- oder Nicht-UTC-Zeitstempel über `is_plausible_real_utc_timestamp` ab; zulässige Uhrabweichungs-Toleranz (`Clock Skew`): **5 Minuten / `300 s`** in `validator.py` `max_future_skew_seconds = 300` sowie in `Phase09DBandImagesAndOfflineTest.kt` `Instant.now().plusSeconds(300)`)
- `build_revoked_media_entry(existing_image, band_id, revocation_reason, revoked_at)` (erzeugt einen verbindlichen `REVOKED`-Eintrag ohne `localAssetPath`)

### Nachverifikation der Prüfzeitstempel & Folgepaket `#10` (Korrekturlauf Phase 09D)
- **Ursache der Zeitstempelabweichung im Erststand (`#9`):** In `pilot_band_images.json` war lokal abgelesene deutsche Zeit (`11:45 CET = UTC+01:00`) irrtümlich als `2026-12-12T11:45:00Z` eingetragen worden, sodass der Wert ca. 39 Minuten nach dem APK-Build (`~11:06 UTC`) lag.
- **Bereinigung & Toleranzregel:** Alle 13 physischen Pilot-JPEGs wurden real gegen Größe, Magic Bytes, JPEG-SOF-Pixelmaße, SHA-256, `approvalSha256` und SPDX-Lizenz nachverifiziert und mit dem echten Live-UTC-Zeitstempel `2026-12-12T12:11:20Z` (`13:11:20 CET`) versehen. Die UTC-Plausibilitätsprüfung erlaubt für minimale Rechner-/Build-Uhrabweichungen konsistent eine **5-Minuten-Toleranz (`300 Sekunden`)** in die Zukunft (`validator.py` & `Phase09DBandImagesAndOfflineTest.kt`) und lehnt größere Zukunftsabweichungen (wie Zeitzonenfehler `+1 h`) strikt ab. Die gebündelten Assets (`main/assets`, `archiveTest/assets`) und `BundledPackageChecksums.kt` wurden neu erzeugt.
- **Folgepaket `#10` (`v10_band_images_verified_timestamps`):** Da Paket `#9` (`v9_band_images`) bereits signiert und auf `emulator-5554` abgenommen war, blieb `#9` zu 100 % unverändert. Stattdessen wurde das monoton darauf aufbauende, mit frischem ephemeren Testschlüssel `rhz-archivetest-ed25519-v9` signierte Paket **`#10`** (`packageSequence = 10`, `rhz-2027 dataVersion = 10`) mit den nachverifizierten echten UTC-Zeitstempeln bereitgestellt. Im 2. Korrekturlauf blieben Pakete `#1`–`#10` vollständig unverändert.

---

## 7. Bewertung der Datenschutzerklärung

- **Aktueller Stand (Phase 09D):** Alle Pilotbilder sind lokal im signierten Paket bzw. den gebündelten Assets enthalten. Im Normalbetrieb ohne aktiven Online-Bilddownload findet **kein automatischer Abruf von Drittservern** statt; externe Quell- und Lizenzlinks im `BandImageLicenseDialog` werden ausschließlich auf ausdrücklichen Klick des Nutzers im Systembrowser geöffnet.
- **Künftige Berücksichtigung vor Beta/Produktivfreigabe:** Sobald künftig On-Demand-Bildabrufe über `SafeImageDownloader` (z. B. von `upload.wikimedia.org` / `thumb.wikimedia.org` oder GitHub Pages) produktiv aktiviert werden, muss die Datenschutzerklärung vorab entsprechend erweitert werden (Übertragung der IP-Adresse an den jeweiligen Hosting-Server, lokale Speicherung im Offline-Bildspeicher, Verbleib bei Android-Backup-Einstellungen).

---

## 8. Ergebnis der unabhängigen Abnahme (12.12.2026 – Phase 09D abgeschlossen)

Die abschließende funktionale und automatisierte Prüfung von Phase 09D (`1.4.0-alpha.13` / `versionCode = 27`) wurde am **12.12.2026** unabhängig durch Codex erfolgreich abgeschlossen:

1. **Manuelle Abnahme auf Pixel 10 (`emulator-5554`, API 37):**
   - Beide App-Varianten (`RHZ Planer 2026` & `RHZ Archiv-Test`) per Update installiert; alle **17 ursprünglichen Favoriten** (7 Normal + 10 Archiv) sowie **2 vorab gesetzte Testfavoriten** (*Dust Bolt 2027* & *Dropkick Murphys 2027*), Designs, Dunkelmodus, Jahresauswahl (2027), Autogrammstunden- und Erinnerungsoptionen (15 Min.) blieben nach Update und Offline-Neustart vollständig erhalten; Testfavoriten anschließend sauber entfernt.
   - Vollbildansichten von **Accept v1**, **Accept v2**, **Sabaton**, **Heavysaurus** und **Feuerschwanz** zeigten vollständige, einmalige Urheber- und Lizenzangaben (u. a. `Sven Mandel / CC-BY-SA-4.0, via Wikimedia Commons` ohne doppeltes `· CC BY-SA 4.0` sowie `Dark Apostrophe, CC BY 3.0, via Wikimedia Commons`) vollständig oberhalb der Android-Gestenleiste. Zoom, Verschieben, Doppeltipp, Zurücksetzen, `BandImageLicenseDialog` und Rückkehr zur Liste bestanden.
   - Offline-Neustart beider Varianten im Flugmodus sowie SHA-256-Integritätsprüfung aller **12 Bilder** des aktiven Pakets `#10` erfolgreich; **Dust Bolt** blieb isoliert, **Rauhbein** bildfrei.
   - *Beobachtung:* Beim ersten Öffnen des Dialogs für *Accept v1* fror einmal die Emulatoranzeige ein (Android blieb erreichbar, kein App-Absturz, keine ANR-Meldung). Nach einem vollständigen Neustart desselben Emulators mit erhaltenen Daten ließ sich das Verhalten nicht reproduzieren; die Ursache bleibt offen.
2. **Automatisierte Android-Instrumentierungstests auf separatem API-37-Testemulator (`840×1024 px`, `160 dpi`):**
   - **7/7 Tests** in `Phase09DFullscreenImageUiAndroidTest` inkl. Zweifingerzoom bestanden (`19,402 s`, Espresso `3.7.0` behebt den früheren API-37-`InputManager.getInstance()`-Fehler).
   - Gegenprobe mit wiederhergestellter Mindesthöhe `viewport.height >= 100.dp` ebenfalls **7/7 Tests** bestanden (`19,962 s`, kleinste gemessene sichtbare Bildhöhe `187 dp` im Querformat-Testfenster `800×360 dp`).
3. **Weitere Prüfungen:** **52/52 Python-Tests** (Python `3.15.2`), **599 passed JVM-Tests** (2 bekannte Windows-Symlink-Skips, 0 failed), **4 APK-Builds** mit **0 Release-Leaks** / **0 Archiv-Testdaten in normalen APKs**, Pakete `#1`–`#10` unverändert. Verbleibende offene Prüfpunkte (**Python 3.12** & **Android API 26**) sind für **Phase 10** vorgemerkt.
