# Offizielle ROCKHARZ-Datenquellen, Analyse & technische Grenzen (Phase 07)

Dieses Dokument hält die tatsächlich am **10.12.2026** untersuchte Struktur der offiziellen ROCKHARZ-Webseite (`https://www.rockharz-festival.com/`), die rechtlichen/technischen Rahmenbedingungen (`robots.txt`, Impressum) sowie die bewusst dokumentierten technischen Grenzen des automatischen Datencheckers fest. Es werden keine Endpunkte, Daten oder Zeiten erfunden.

---

## 1. Rahmenbedingungen, `robots.txt` und Nutzungsregeln

- **Plattform:** WordPress-Installation auf `https://www.rockharz-festival.com/` (Veranstalter laut Impressum `/impressum`: VERUGA GmbH, 37520 Osterode am Harz).
- **`robots.txt` (`https://www.rockharz-festival.com/robots.txt`, abgerufen am 10.12.2026):**
  ```text
  User-agent: *
  Disallow: /wp-admin/
  Allow: /wp-admin/admin-ajax.php
  Disallow: /wp-login.php
  ```
  Der Datenchecker liest `robots.txt` vor jedem Live-Abruf per `urllib.robotparser.RobotFileParser` ein und bricht bei einem Verbot (`RobotsDisallowedError`) oder nicht abrufbarer `robots.txt` ab.
- **Urheberrecht / Medien:** Alle Bilder, Logos und Bandfotos auf `rockharz-festival.com` unterliegen dem Urheberrecht der Rechteinhaber bzw. des Veranstalters. Der Datenchecker übernimmt daher **keinerlei** ungeprüfte externe Medien, Bild-URLs, Logos, Spotify-Links oder `isApproved`-Kennzeichen. Es werden ausschließlich sachliche Programminformationen (Bandname, Auftrittstag, offizielle Auftrittszeiten, Bühne, Autogrammstunden, bestätigte Absagen/Ersatzbands sowie Quellen-URLs) normalisiert.
- **Schonender Betrieb:** Strikt nur HTTPS gegen `www.rockharz-festival.com`, Weiterleitungs-Allowlist (max. 3 Redirects), Timeout (15 s), begrenzte Wiederholungen (max. 2 Retries mit Backoff), Antwortgrößenlimit (5 MB), verbindliche Pause zwischen Einzelabrufen (`polite_delay_seconds = 1.0 s`) und sprechender User-Agent (`RHZ-Band-Planer-DataChecker/1.4.0-alpha.8`).

---

## 2. Tatsächlich gefundene offizielle Quellen

Die ROCKHARZ-Webseite stellt öffentliche, maschinenlesbare **WordPress REST API v2**-Endpunkte sowie XML-Sitemap und RSS-Feed bereit. Der Datenchecker bevorzugt diese strukturierten JSON-Endpunkte gegenüber vollständigem HTML-Scraping ganzer Frontend-Seiten; der eigentliche redaktionelle Inhalt liegt jedoch im Feld `content.rendered` als HTML vor.

| Datenbereich | Tatsächlicher Endpunkt / Quelle | Maschinenlesbar? | Tatsächlicher Befund (10.12.2026) |
| :--- | :--- | :--- | :--- |
| **Bandübersicht** | `/wp-json/wp/v2/pages?slug=bands` (Seite ID `65077`, URL `/bands`) | JSON-Hülle + HTML in `content.rendered` | Überschrift `<h3>Alle bisher bestätigten Bands des 2027er Line-Up!</h3>`; exakt **50** `<div class="band_item"><p><a title="..." rel="band">` Einträge. Dient primär zur dynamischen Jahresbestimmung und Vollständigkeitsprüfung. |
| **Bandankündigungen & News** | `/wp-json/wp/v2/posts?per_page=40&orderby=modified&order=desc` (ergänzend `/feed/`) | JSON-Hülle + HTML in `content.rendered` | Enthält offizielle News-Beiträge inkl. `modified_gmt` (z. B. `letzte-bandwelle-fuer-das-rockharz-2027`, Post `#85016`). |
| **Tagesaufteilung** | Offizieller News-Post `tagesaufteilung-und-tagestickets-fuer-das-rockharz-2027` (Post `#85254`, `modified_gmt: 2026-12-04T09:03:33`) | JSON-Hülle + HTML-Absätze | Enthält alle **50** Bands exakt aufgeteilt auf `Mittwoch, 7. Juli 2027` (9), `Donnerstag, 8. Juli 2027` (12), `Freitag, 9. Juli 2027` (14) und `Samstag, 10. Juli 2027` (15) – 100 % deckungsgleich mit dem Baseline-Datenbestand `festival_2027.json`. |
| **Festival-Zeitraum** | `/wp-json/wp/v2/pages?slug=festival-abc` (Seite ID `137`, URL `/infos/festival-abc`) | JSON-Hülle + HTML-Text | Enthält offiziellen Zeitraum (`07. bis 10. Juli 2027`) sowie den Hinweis, dass die Running Order typischerweise ca. 4–6 Wochen vor Festivalbeginn erscheint. |
| **Running Order** | Seitensuche `/wp-json/wp/v2/pages?search=running-order&per_page=10` sowie News-Posts | Derzeit für 2027 **nicht veröffentlicht** | Ehemalige 2026er Running-Order-Seite (`/infos/running-order-rockharz-2026`) liefert aktuell `404`. Für 2027 existiert noch keine Running Order. Der Datenchecker erzeugt **keine** künstlichen Zeiten oder Bühnen, sondern gibt `RUNNING_ORDER_NOT_PUBLISHED` aus. |
| **Autogrammstunden** | `/wp-json/wp/v2/pages?slug=autogrammstunden` (Seite ID `10440`, URL `/infos/autogrammstunden`) | JSON-Hülle + strukturiertes HTML | Enthält aktuell noch den Stand **2026** (`01.07.2026`–`04.07.2026`, `modified_gmt: 2026-06-28T12:54:43`) im Format `<h3>Mittwoch, 01.07.2026</h3><p>15:30 BANDNAME<br />...</p>`. Wird für Zieljahr 2027 sauber ignoriert (`SIGNINGS_NOT_PUBLISHED_FOR_YEAR`). |
| **Absagen & Ersatzbands** | Offizielle News-Posts (`/wp-json/wp/v2/posts`, z. B. historische Beispiele 2026: `#79646`, `#80646`, `#81617`) | Freitext-Prosa in `content.rendered` | Kein strukturierter JSON-Feed für Absagen. Meldungen erscheinen als deutsche Prosa (z. B. *„… haben ihr Gastspiel bei uns leider abgesagt … freuen uns sehr, … ankündigen“*, *„Aus persönlichen Gründen mussten … ihren Auftritt … leider absagen … Den Opener spielen … jetzt …“*). |
| **Sitemap & RSS** | `/wp-sitemap.xml`, `/feed/` | XML | Bestätigen den Bestand der veröffentlichten Seiten und News ohne versteckte JSON-Kalender-APIs. |

---

## 3. Beobachtete Schreibvarianten auf der offiziellen Webseite

Im direkten Abgleich zwischen der offiziellen Bandübersicht (`/bands`) und der offiziellen Tagesaufteilung (Post `#85254`) traten bereits am 10.12.2026 reale Schreibabweichungen auf derselben offiziellen Webseite auf:

| Schreibweise auf `/bands` | Kanonischer Name (Tagesaufteilung / Baseline) | Stabile `bandId` |
| :--- | :--- | :--- |
| `HANDGEMENG` | `Håndgemeng` | `band_h_ndgemeng` |
| `IGELS VS. SHARK` | `Igel vs. Shark` | `band_igel_vs_shark` |
| `SETYOURSAILS` | `Setyøursails` | `band_sety_ursails` |
| `SKALD` | `Skáld` | `band_sk_ld` |
| `STORMSEEKER` | `Storm Seeker` | `band_storm_seeker` |
| `DARTAGNAN` | `dArtagnan` | `band_dartagnan` |

Der Identitätsauflöser (`scripts/rockharz_checker/identity.py`) arbeitet strikt deterministisch:
- Eindeutige Diakritika-, Umlaut- und Leerzeichen-Varianten (`HANDGEMENG`, `SETYOURSAILS`, `SKALD`, `STORMSEEKER`, `DARTAGNAN`) werden über deterministische Normalisierung zugeordnet.
- Die real belegte offizielle Schreibvariante `IGELS VS. SHARK` → `band_igel_vs_shark` ist als explizites verifiziertes Alias-Mapping (`VERIFIED_OFFICIAL_ALIASES`) hinterlegt und erzeugt den transparenten Hinweis `VERIFIED_ALIAS_MATCHED`.
- **Schutz vor fehlerhafter Identitätszuordnung (Phase 07A):** Unscharfe Namensvergleiche (`SequenceMatcher`) dienen ausschließlich als Zuordnungsvorschläge (`FUZZY_MATCH_SUGGESTION`, Schweregrad `MANUAL_REVIEW`) und verändern **niemals** eigenständig bestehende Identitäten, Absagen oder Zeit-/Bühnenzuordnungen. Mehrdeutige Aliase erzeugen ebenfalls `MANUAL_REVIEW` (`AMBIGUOUS_BAND_ALIAS`), ohne zu raten.

---

## 4. Bekannte technische Grenzen

1. **Keine native strukturierte API für Running Order, Absagen oder Ersatzbands:** Die WP REST API liefert lediglich den HTML-Quelltext der redaktionellen Beiträge (`content.rendered`). Strukturelle Layout-Änderungen (z. B. Wechsel von `<div class="band_item">` oder Umstellung auf reine PDF-/Bild-Grafiken für die Running Order) können eine Anpassung der Parser in `scripts/rockharz_checker/parsers.py` erfordern. In diesem Fall schlägt die Struktur- bzw. Plausibilitätsprüfung kontrolliert fehl und erhält den letzten gültigen Datenbestand unverändert.
2. **PDF-/Bild-only Running Order:** Sollte der Veranstalter eine Running Order vorübergehend ausschließlich als JPG/PDF-Grafik ohne HTML-Text veröffentlichen, erkennt der Datenchecker keine künstlichen Zeiten, sondern weist per Prüfhinweis auf die manuelle Sichtung hin (bewusst keine unzuverlässige OCR-Automatik).
3. **Freitext-Prosa bei Absagen und Ersatzbands:** Da Absagen als deutschsprachiger Fließtext erscheinen, werden undatierte (`UNDATED_CANCELLATION_POST`), historische/mehrjährige (`HISTORICAL_OR_MULTIYEAR_CANCELLATION_POST`), mehrdeutige (`AMBIGUOUS_CANCELLATION_POST`, `AMBIGUOUS_REPLACEMENT_PAIRING`) sowie zu den aktuellen Line-up-Seiten widersprüchliche Meldungen (`CONTRADICTORY_CANCELLATION_VS_LINEUP`, `CONFLICTING_CANCELLATION_NOTICE`) **niemals** automatisch angewendet, sondern ausschließlich als `MANUAL_REVIEW`-Prüfhinweis ausgegeben. Gleiches gilt bei bloßem Fehlen einer Band ohne Nachweis (`MISSING_WITHOUT_CANCELLATION_PROOF`).
4. **Standarddauer von Autogrammstunden:** Die offizielle Autogrammstunden-Seite nennt üblicherweise nur Beginn-Uhrzeiten (z. B. `15:30 BANDNAME`) ohne Endzeit. Analog zum bestehenden 2026er Datenbestand setzt der Datenchecker für Einträge ohne explizite Endzeit `endTime = startTime + 30 Minuten` auf `Signing Area`.
5. **Keine automatische Anreicherung redaktioneller Bandprofile:** Neu erkannte Bands werden sauber mit stabiler `bandId`, leerer Bilderliste und offizieller Quellenangabe angelegt; Biografien, Herkunftsland, Gründungsjahr, Trivia, Spotify-IDs und rechtlich freigegebene Bandbilder bleiben manueller redaktioneller Pflege vorbehalten.
