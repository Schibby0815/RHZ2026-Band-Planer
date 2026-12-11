# Bandrecherche & Spotify-Verifizierung – Übersicht (Phase 09B)

Stand der Live-Recherche, Spotify-Verifizierung & redaktionellen Konfliktprüfung: **2026-12-11 (UTC)**  
Erfasster Gesamtbestand: **167 Bands** über die Festivaljahre **2025 (59)**, **2026 (58)** und **2027 (50)**.  
Kandidatenbestand & Konfliktregister im Repository: `docs/band_research/band_profiles_2025.json`, `band_profiles_2026.json`, `band_profiles_2027.json`, `source_conflict_resolutions.json`.

> **Präzisierung zur Verifikationsaussage:** Alle 167 Bandprofile sind vollständig recherchiert und quellenbelegt; **164 / 167** Spotify-Künstlerlinks wurden live über Spotify oEmbed verifiziert (3 bewusste Suchlink-Fallbacks). Bei **38** Gründungsjahren mit abweichenden Datenbankangaben (Wikidata/MusicBrainz vs. Primärquellen) wurden redaktionelle Einzelentscheidungen getroffen: **6** korrigiert, **1** bewusst offen (`band_frog_leap`, kein Geburtsjahr übernommen), **21** mit Doppeldatums-/Vorgänger-/Umbenennungshinweis und **10** eindeutig zugunsten der Bandgründung bestätigt. Nicht eindeutig belegbare Felder sind transparent als **offen** gekennzeichnet.

## 1. Bestandsaufnahme & Abdeckung (Vorher vs. Nachher)

| Kennzahl | Ausgangsbestand (alpha.10) | Nach Phase 09B (alpha.11) | Offen / Hinweis |
| --- | ---: | ---: | --- |
| Bands gesamt (2025 + 2026 + 2027) | 167 | 167 | 100 % unveränderte `bandId`-Identitäten |
| Herkunftsland (`country`) | 107 / 167 (64,1 %) | 167 / 167 (100,0 %) | `Dogma` als `International` korrigiert; `All For Metal` als deutsch-italienisch (`DE`) erläutert |
| ISO-Ländercode (`countryCode`) | 107 / 167 (64,1 %) | 166 / 167 (99,4 %) | 1 offen: `Dogma` (international, kein einzelner ISO-2-Code) |
| Gründungsjahr (`foundedYear`) | 107 / 167 (64,1 %) | 164 / 167 (98,2 %) | 3 offen: `Grabenschlampen`, `Ernie Fleetenkieker`, `Frog Leap` (kein Geburtsjahr); 21 mit dokumentierter Vorgänger-/Umbenennungs- oder Doppeldatums-Historie |
| Hauptgenre (`genre`) | 107 / 167 (64,1 %) | 167 / 167 (100,0 %) | Alle 167 gepflegt |
| Subgenres (`subgenres`) | 62 / 167 (37,1 %) | 167 / 167 (100,0 %) | Alle 167 gepflegt |
| Eigenständige Kurzbeschreibung (`description`) | 62 / 167 (37,1 %) | 167 / 167 (100,0 %) | Alle 167 eigenständig formuliert & Besetzungen redaktionell geprüft |
| Wissenswertes / Besonderheiten (`trivia`) | 62 / 167 (37,1 %) | 167 / 167 (100,0 %) | Alle 167 ergänzt (inkl. transparenter Vorgänger-/Umbenennungshinweise) |
| Verifizierte HTTPS-Webseite / Labelseite (`sources`) | 2 / 167 (1,2 %) | 162 / 167 (97,0 %) | 5 ohne erreichbare HTTPS-Homepage (dokumentiert) |
| Verifizierter Spotify-Künstlerlink (`spotifyId`) | 2 / 167 (1,2 %) | 164 / 167 (98,2 %) | Alle 164 live über Spotify oEmbed geprüft |
| Bewusster Spotify-Suchlink-Fallback | 165 / 167 | 3 / 167 (1,8 %) | `Grabenschlampen`, `Ernie Fleetenkieker`, `Third Class Party` |
| Verknüpfte Wikidata-ID (`wikidataId`) | 0 / 167 | 150 / 167 (89,8 %) | Keine ungeprüften/mehrdeutigen Treffer |
| Verknüpfte MusicBrainz-ID (`musicBrainzId`) | 0 / 167 | 163 / 167 (97,6 %) | Keine Homonym-Fehltreffer |

## 2. Jahresübergreifende Künstler- und Personenbezüge

Bei der Auswertung aller drei Festivaljahre traten **keine doppelten `bandId`s** auf (`59 + 58 + 50 = 167` eindeutige Einträge). Bestehende Band-IDs wurden strikt beibehalten und nicht zusammengeführt. Folgende belegte personelle Verbindungen zwischen Acts verschiedener Jahrgänge wurden dokumentiert:

- **Robert-Martin „Robse“ Dahn:** `band_robse` (2025, Soloprojekt) ↔ ehemaliger Frontmann von `band_equilibrium` (2027)
- **Ben Metzner („Prinz Hodenherz“):** `band_feuerschwanz` (2026) ↔ `band_dartagnan` (2027)
- **Tim „Tetzel“ Schmidt:** `band_asenblut` (2025) ↔ `band_all_for_metal` (2027)
- **Christopher Bowes:** `band_gloryhammer` (2025, Gründer/Keyboard) ↔ `band_alestorm` (2027, Frontmann)
- **Simon Erichsen („Mr. Hurley“):** `band_mr_hurley_die_pulveraffen` (2025) ↔ `band_rodeo_5000` (2026)
- **Ilja John Lappin:** `band_mono_inc` (2025) ↔ `band_pinhead` (2026, Gründer)
- **Petri Lindroos:** `band_ensiferum` (2026) ↔ `band_warmen` (2026, Sänger seit 2023)

## 3. Behobene Fehler, Veraltungen und Widersprüche

- **`band_dogma` (Dogma, 2026):** Herkunft korrigiert: Altbestand 'Italien' (IT) durch 'International' (countryCode null) ersetzt, da Dogma ein multinationales Projekt mit Ursprung in Uruguay/Südamerika und geheim gehaltener Besetzung ist (Wikidata Q141005840, MNRK Heavy).
- **`band_dogma` (Dogma, 2026):** Gründungsjahr korrigiert: 2021 -> 2019 (Konzeption 2019, Social-Media-Start 2021, Label-Debüt 2022).
- **`band_grabenschlampen` (Grabenschlampen, 2026):** Profil ergänzt: Im 2026-Altbestand (reiner Autogrammstunden-Eintrag) fehlten Herkunft, Genre, Beschreibung und Besonderheiten vollständig; DE-Herkunft und Crew-Profil ergänzt, Gründungsjahr und Spotify-Künstlerlink fachlich offen.
- **`band_ernie_fleetenkieker` (Ernie Fleetenkieker, 2026):** Profil ergänzt: Im 2026-Altbestand (reiner Autogrammstunden-Eintrag) fehlten Herkunft, Genre, Beschreibung und Besonderheiten vollständig; DE-Herkunft, Webseite (krachmuckertv.de) und Profil ergänzt, Spotify-Künstlerlink unter diesem Namen offen.
- **`band_motoerizer` (Motörizer, 2027):** Gründungsjahr korrigiert: 2011 -> 2012 gemäß offizieller Band-Webseite motorizer.de (Kiel).
- **`band_metal_church` (Metal Church, 2027):** Sprachfehler in Trivia korrigiert ('probt' -> 'probte').
- **`band_third_class_party` (Third Class Party, 2027):** Fehlinformation im Altbestand korrigiert: Gründungsjahr 2021 sowie unbelegte Contest-Angaben ersetzt durch belegte Gründung im Oktober 2026 durch Ex-Mitglieder von The O'Reillys and the Paddyhats (thirdclassparty.de / MusicBrainz). Zum Abrufdatum noch kein Spotify-Künstlerprofil vorhanden (Suchlink-Fallback).
- **`band_accept` (Accept, 2027):** Grammatikfehler in Beschreibung korrigiert ('Gitarren-Ikonen' -> 'Gitarren-Ikone').
- **`band_dartagnan` (Dartagnan, 2027):** Trivia präzisiert ('Alle Alben' -> 'mehrere Studioalben', da 'Verehrt und verdammt' Platz 11 erreichte) und jahresübergreifende Verbindung zu Feuerschwanz ergänzt.
- **`band_vanaheim` (Vanaheim, 2027):** Anglizismus in Trivia korrigiert ('financed' -> 'finanziert').
- **Besetzungsprüfungen (Stand 2026):** Aktuelle Besetzungswechsel wurden für u. a. `Arch Enemy` (Lauren Hart seit 02/2026, bestehende Korrektur aus Phase 08 erhalten), `Burning Witches` (Abschied Laura Guldemond 10/2026), `Beast In Black` (Markus Venehsalo seit 06/2026), `Primal Fear` (Neubesetzung 2024 & Live-Rückkehr Mat Sinner 2025), `Equilibrium` (Fabian Getto, *Equinox* 2025), `Eluveitie` (*Ànv* 2025), `Fear Factory` (Milo Silvestro), `Cradle of Filth` (Joff Bailey 2026) und `Gloryhammer` (Sozos Michael) überprüft.
- **Homonym-Abgrenzungen (Auswahl):** `Tragedy` (US-Disco-Metal-Tribute statt Crust-Punk), `Robse` (DE-Metal statt franz. Rap), `Pinhead` (Ilja John Lappin statt Pinhead Gunpowder), `Vanaheim` (NL-Folk-Metal statt CZ/NO), `Defects` (UK-Metalcore 2021 statt 1979 Punk), `Our Promise` (Stuttgart 2020 statt Mexiko), `Dogma` (MNRK Heavy statt armenischer Band), `Rhapsody of Fire` (aktives Hauptprofil `3IjLXN4eSksdGj8uDE4Jm1` statt Alt-Katalog `Rhapsody`), `ASP` (verifiziertes Profil `7cWnPCnFKYKg5W0JKaf118`), `Emperor` (`6jPWrSmxOd9mj7Xaj4EP2Y`), `Angelus Apatrida` (`3bnPBquC93vbHmamojAf59`), `Frog Leap` (offizielles Spotify-Künstlerprofil `Leo` / `5KWOCu1saEHAhPiLKlOLIy`).

## 3b. Redaktioneller Korrekturlauf & systematischer Quellenkonflikt-Abgleich (42 Prüffälle)

Vor der gemeinsamen Abnahme wurden sämtliche **167 Banddatensätze** systematisch gegen die gespeicherten Wikidata- und MusicBrainz-Antworten sowie offizielle Primärquellen (Band-Webseiten, Label-Biografien, dokumentierte Bandjubiläen) abgeglichen (einschließlich gezieltem Nachlauf für `band_rauhbein`). Alle **42 Einzelentscheidungen** inkl. konkreter Quellen-URLs und tatsächlicher Abrufdaten sind maschinenlesbar im Repository unter [`docs/band_research/source_conflict_resolutions.json`](band_research/source_conflict_resolutions.json) dauerhaft archiviert.

### Korrigierte Gründungsjahre (6 Bands), offener Solokünstler-Fall (1) & Besetzungs-Updates (2)

| Band-ID | Band | Jahr | Feld | Bisher | Neu | Abweichende Quellenwerte | Entscheidung & Kurzbegründung |
| --- | --- | :---: | --- | :---: | :---: | --- | --- |
| `band_coppelius` | Coppelius | 2027 | `foundedYear` | `2000` | **`1997`** | WD `1997`, MB `1997`, Wacken `1997` (fiktive Lore: 19. Jh.) | **Korrigiert** (auch im Generator-Seed bereinigt); inszenierte 19.-Jh.-Geschichte im Trivia eingeordnet. |
| `band_nachtblut` | Nachtblut | 2025 | `foundedYear` | `2005` | **`2007`** | WD `2005`, MB `2007`, dewiki `2007`, 20-Jahre-Show 2027 | **Korrigiert**: 2005 war erste Idee (Interview Skoll 07/2025), Bandgründung 2007. |
| `band_sodom` | Sodom | 2025 | `foundedYear` | `1981` | **`1982`** | WD `1981/1982`, MB `1981`, `sodomized.info` `1982` | **Korrigiert**: Offizielle Bandzählung ab 1982 (30/40-Jahre-Jubiläen, EP *1982*); erste Proben 1981 im Text erwähnt. |
| `band_saxon` | Saxon | 2025 | `foundedYear` | `1976` | **`1977`** | WD `1975`, MB `1976`, `saxon747.com` `1977` (ab 1979 Saxon) | **Korrigiert** gemäß offizieller Band-Webseite (Gründung 1977 als *Son of a Bitch*, ab 1979 *Saxon*). |
| `band_solstafir` | Solstafir | 2025 | `foundedYear` | `1994` | **`1995`** | WD `1994`, MB `1995-01`, Season of Mist `Jan 1995` | **Korrigiert** gemäß Label-Biografie & 30-Jahre-Aussage 2025; Vorläufer Ende 1994 im Text erwähnt. |
| `band_die_habenichtse` | Die Habenichtse | 2026 | `foundedYear` | `2013` | **`2012`** | WD `2012`, dewiki `2012`, Bandhistorie `2012` (Debüt 2013) | **Korrigiert**: Gründung 2012 (LARP-Wurzeln 10/2011); `2013` war das Debütalbum. |
| `band_frog_leap` | Frog Leap | 2025 | `foundedYear` | `null` | **`null`** | MB `1978-10-10` (Geburtsdatum Leo Moracchioli) | **Offen belassen (kein Geburtsjahr)**: Studio (2010/11), YouTube (2006) & Live-Band (2018) im Trivia eingeordnet. |
| `band_eisbrecher` | Eisbrecher | 2027 | `description` | *mit Noel Pix* | **aktualisiert** | Ausstieg Noel Pix im Februar 2024 | **Besetzung aktualisiert** in Kandidaten, Generator und Assets; Ausstieg 02/2024 im Trivia dokumentiert. |
| `band_all_for_metal` | All For Metal | 2027 | `description` / `countryCode` | *Antonio Calanna* / `DE` | **Amerigo Vitiello** / **`DE`** | Ausstieg Calanna 01/2026; MB `XW` (`begin_area=Germany`) | **Besetzung aktualisiert** (Amerigo Vitiello seit 2026); `DE` als Gründungsort bestätigt (deutsch-italienisch im Text erklärt). |

### Ausdrücklich geprüfte & bestätigte Konfliktfälle (Auswahl – alle 32 in `source_conflict_resolutions.json`)

- **Offizielle Bandzählung vs. Projektidee / Soloprojekt / Erstauftritt / Archiv:** `band_rauhbein` (**2021** bestätigt; MB/dewiki/Deutsche-Mugge-Einleitung `2019` = frühe Projektkonzeption in Rosdorf, von der Band im DieHausis-Interview 10/2023 ausdrücklich korrigiert [*„wir sind zusammen seit 2021“*]; `rauhbein-foundation.de/uber-uns/` zählt Bandgeschichte ab Ende 2021 bzw. 2026 als *„fünftes Bandjahr“*, ebenso `perception.music/artists/rauhbein/` – beide Eckdaten 2019 & Ende 2021 im Trivia ergänzt), `band_lord_of_the_lost` (**2009** bestätigt; WD/MB `2007` = Chris-Harms-Soloprojekt *Lord*; *15 Years* 2024), `band_subway_to_sally` (**1992** bestätigt; WD/MB `1990` = erster Auftritt; offizielle Bandzählung ab 1992 mit Eric Fish – Beschreibung präzisiert), `band_turbobier` (**2014** bestätigt; WD/MB `2013` = SRA-Eintrag; *10 Jahre*-Tour 2024 auf `turbobier.at`), `band_avatarium` (**2013** bestätigt; `avatarium.se`/WD/MB `2013`; erste Demos Ende 2012 transparent als `2012/2013` im Text).
- **Umbenennungen & Vorgängerprojekte (mit Doppeldatums-Hinweis im Profil):** `band_majestica` (**2019** Neustart aus *ReinXeed* [MB `2000`, WD `2004`]), `band_motorjesus` (**1992** `motorjesus.net`/AFM als *The Shitheadz*; MB `2006` Umbenennung), `band_korpiklaani` (**2003** `korpiklaani.com`/MB; WD `1993` = *Shamaani Duo*/*Shaman* 1997), `band_rhapsody_of_fire` (**1993** *Thundercross*; MB `1995` *Rhapsody*; 2006 *Rhapsody of Fire*), `band_final_cry` (**1989** *Parricide*; MB `1992` *Final Cry*), `band_accept` (**1976** 50th Anniversary 1976–2026; WD `1968` *Band X* / MB `1971`), `band_alestorm` (**2004** *Battleheart*; MB `2007` *Alestorm*), `band_fear_factory` (**1989** *Ulceration*; MB `1990-10-31` *Fear Factory*), `band_myrath` (**2001** *X-Tazy*; MB `2006` *Myrath*).
- **Solokünstler (Geburtsjahre strikt verworfen):** `band_alice_cooper` (**1964** Bandwurzeln *Old School 1964–1974*, Bandname 1968, Solo 1975; MB Geburtsjahr `1948` verworfen), `band_doro` (**1989** Solodebüt *Force Majeure*; MB `1964` verworfen), `band_bruce_dickinson` (**1989** Start Solokarriere; MB `1958` verworfen).
- **Weitere 15 geprüfte Einzelfälle (alle bestätigt):** `band_draconian` (`1994` vs. MB `1995`), `band_haggefugg` (`2015` vs. MB `2014`), `band_biohazard` (`1987` vs. MB `1988`), `band_airbourne` (`2003` vs. MB `2004` / enwiki Ende `2001`), `band_tailgunner` (`2022` vs. MB `2018` Konzept), `band_soen` (`2004` Konzeption vs. WD `2010` Ankündigung), `band_arch_enemy` (`1995` vs. WD/MB `1996` Debüt), `band_dust_bolt` (`2007` vs. MB `2006` Schülerband), `band_eisbrecher` (`2003` vs. MB `2002-09`), `band_equilibrium` (`2001` vs. WD `2003` Demo), `band_h_blockx` (`1990` vs. WD `1991`), `band_mixed_up_everything` (`2016` vs. WD `2012` Cover-Videos), `band_gwar` (`1984` Erstgründung vs. MB/`gwar.net` `1985` Jubiläumszählung, Doppelzählung im Text), `band_sety_ursails` (`2017` vs. MB `2018` Debüt), `band_vulvarine` (`2019` vs. MB `2020` Debüt).

## 4. Offene Angaben (bewusst nicht erfunden)

| Band-ID | Band | Jahr | Offene Felder | Begründung |
| --- | --- | :---: | --- | --- |
| `band_dogma` | Dogma | 2026 | countryCode | Internationales Projekt ohne einzelnen ISO-2-Code |
| `band_rodeo_5000` | Rodeo 5000 | 2026 | officialWebsite | Keine per HTTPS erreichbare eigenständige Band-Homepage zum Abrufdatum |
| `band_biohazard` | Biohazard | 2026 | officialWebsite | Keine per HTTPS erreichbare eigenständige Band-Homepage zum Abrufdatum |
| `band_artillery` | Artillery | 2026 | officialWebsite | Keine per HTTPS erreichbare eigenständige Band-Homepage zum Abrufdatum |
| `band_grabenschlampen` | Grabenschlampen | 2026 | foundedYear, officialWebsite, spotifyId | Kein eindeutig belegtes Band-Gründungsjahr; Kein eindeutiges Spotify-Künstlerprofil vorhanden (Suchlink-Fallback aktiv); Keine per HTTPS erreichbare eigenständige Band-Homepage zum Abrufdatum |
| `band_ernie_fleetenkieker` | Ernie Fleetenkieker | 2026 | foundedYear, spotifyId | Kein eindeutig belegtes Band-Gründungsjahr; Kein eindeutiges Spotify-Künstlerprofil vorhanden (Suchlink-Fallback aktiv) |
| `band_third_class_party` | Third Class Party | 2027 | spotifyId | Kein eindeutiges Spotify-Künstlerprofil vorhanden (Suchlink-Fallback aktiv) |
| `band_jayler` | Jayler | 2027 | officialWebsite | Keine per HTTPS erreichbare eigenständige Band-Homepage zum Abrufdatum |
| `band_frog_leap` | Frog Leap | 2025 | foundedYear | Kein eindeutig belegtes Band-Gründungsjahr |

## 5. Vollständige Bandtabelle (167 Einträge)

| Jahr | Band-ID | Band | Herkunft | Jahr | Hauptgenre | Spotify-Status | Webseite (HTTPS) | Wikidata / MusicBrainz |
| :---: | --- | --- | --- | :---: | --- | --- | --- | --- |
| 2025 | `band_abbath_performs_immortal` | Abbath performs Immortal | 🇳🇴 Norwegen (NO) | 2015 | Black Metal | ✅ `1epGwdbjU7JSGVBHlqptpx` | [Link](https://www.abbath.net/) | Q21043186 / 266a5f1d… |
| 2025 | `band_aephanemer` | Aephanemer | 🇫🇷 Frankreich (FR) | 2013 | Symphonic Melodic Death Metal | ✅ `1M2nK2dOXJjcCuW3SQEzET` | [Link](https://aephanemer.com/) | Q72934785 / 114a7dd2… |
| 2025 | `band_any_given_day` | Any Given Day | 🇩🇪 Deutschland (DE) | 2012 | Metalcore | ✅ `4p6RoajGbtqLSfYZpFxHyU` | [Link](https://www.anygivenday.eu/) | Q18118512 / 196c671b… |
| 2025 | `band_apocalyptica` | Apocalyptica | 🇫🇮 Finnland (FI) | 1993 | Cello Metal / Symphonic Metal | ✅ `4Lm0pUvmisUHMdoky5ch2I` | [Link](https://www.apocalyptica.com/) | Q484421 / 788ad31c… |
| 2025 | `band_april_art` | April Art | 🇩🇪 Deutschland (DE) | 2014 | Modern Rock / Alternative Metal | ✅ `5SIU6vqESwt2muetzRSX7f` | [Link](https://www.aprilart.de/) | Q108085736 / 5f45af19… |
| 2025 | `band_arctis` | Arctis | 🇫🇮 Finnland (FI) | 2017 | Modern Metal / Alternative Metal | ✅ `28NEaGWW9MKwryzTsFX8ko` | [Link](https://arctisofficial.com/) | 7b15bd88… |
| 2025 | `band_asenblut` | Asenblut | 🇩🇪 Deutschland (DE) | 2006 | Pagan / Melodic Death Metal | ✅ `1iuwMlGW6i8UojhyL0rQZi` | [Link](https://www.asenblut.de/) | Q66287282 / 5bc58cc0… |
| 2025 | `band_asp` | ASP | 🇩🇪 Deutschland (DE) | 1999 | Gothic Novel Rock / Dark Rock | ✅ `7cWnPCnFKYKg5W0JKaf118` | [Link](https://www.aspswelten.de/) | Q297978 / 8de149a4… |
| 2025 | `band_avatarium` | Avatarium | 🇸🇪 Schweden (SE) | 2013 | Doom Metal / Dark Rock | ✅ `2W5ONRbOs5vXUbedSWJQlA` | [Link](https://avatarium.se/) | Q15648360 / bd6ea258… |
| 2025 | `band_bokassa` | Bokassa | 🇳🇴 Norwegen (NO) | 2015 | Stoner Punk / Hardcore | ✅ `3QgBKy7myJIAIMe1A1y7uq` | [Link](https://www.bokassaband.com/) | Q65050692 / 5a580a39… |
| 2025 | `band_clawfinger` | Clawfinger | 🇸🇪 Schweden (SE) | 1989 | Rap Metal / Crossover | ✅ `1xE3snzm12GBK259IqEFlY` | [Link](https://www.clawfinger.net/) | Q833370 / f16d25c6… |
| 2025 | `band_combichrist` | Combichrist | 🇺🇸 Vereinigte Staaten (US) | 2003 | Industrial Metal / Aggrotech | ✅ `5556RAgwP70PnXbaUTGNbR` | [Link](https://combichristchurch.com/) | Q266782 / c29f4522… |
| 2025 | `band_cradle_of_filth` | Cradle of Filth | 🇬🇧 Vereinigtes Königreich (GB) | 1991 | Extreme Gothic Metal | ✅ `0NTSMFFapnyZfvmCwzcYPd` | [Link](https://www.cradleoffilth.com/) | Q487479 / 7e26cbe1… |
| 2025 | `band_dark_tranquillity` | Dark Tranquillity | 🇸🇪 Schweden (SE) | 1989 | Melodic Death Metal | ✅ `5EHvXKnNz78jkAVgTQLQ5O` | [Link](https://www.darktranquillity.com/) | Q157026 / 9d30e408… |
| 2025 | `band_defects` | Defects | 🇬🇧 Vereinigtes Königreich (GB) | 2021 | Metalcore / Modern Metal | ✅ `1GcIqiLEyWGgVdglxShjZ3` | [Link](https://www.defectsofficial.com/) | 09720054… |
| 2025 | `band_deliver_the_galaxy` | Deliver the Galaxy | 🇩🇪 Deutschland (DE) | 2010 | Melodic Death Metal | ✅ `5Ni6tngW9U8ZWBvIYSEcHM` | [Link](https://www.deliverthegalaxy.com/) | Q139257979 / 10460472… |
| 2025 | `band_deserted_fear` | Deserted Fear | 🇩🇪 Deutschland (DE) | 2007 | Death Metal | ✅ `3CDoiu519MbxFWcwRFH7cH` | [Link](https://www.desertedfear.de/) | Q15805318 / 6df8c070… |
| 2025 | `band_die_kassierer` | Die Kassierer | 🇩🇪 Deutschland (DE) | 1985 | Punk Rock / Fun Punk | ✅ `2rkUO6EuQHFdR9rrakgfJR` | [Link](https://www.kassierer.de/) | Q896480 / 7df129b4… |
| 2025 | `band_draconian` | Draconian | 🇸🇪 Schweden (SE) | 1994 | Gothic / Death-Doom Metal | ✅ `1TX9g1uSl0B0DQIE9lBqmU` | [Link](https://draconianofficial.com/) | Q160574 / 54d76201… |
| 2025 | `band_dragonforce` | Dragonforce | 🇬🇧 Vereinigtes Königreich (GB) | 1999 | Extreme Power Metal | ✅ `2pH3wEn4eYlMMIIQyKPbVR` | [Link](https://dragonforce.com/) | Q212715 / ef58d4c9… |
| 2025 | `band_excrementory_grindfuckers` | Excrementory Grindfuckers | 🇩🇪 Deutschland (DE) | 2001 | Grindcore / Fun Metal | ✅ `3LB1BBuItGcDVtmEdmJBLh` | [Link](https://www.excrementorygrindfuckers.com/) | Q729218 / 0151f780… |
| 2025 | `band_frog_leap` | Frog Leap | 🇳🇴 Norwegen (NO) | offen | Metal Cover / Heavy Metal | ✅ `5KWOCu1saEHAhPiLKlOLIy` | [Link](https://frogleapstudios.com/) | Q64853267 / 81dfcb61… |
| 2025 | `band_frozen_crown` | Frozen Crown | 🇮🇹 Italien (IT) | 2017 | Power Metal | ✅ `6hbGneO1qRnmz6xflK4n8E` | [Link](https://frozencrown.net/) | Q59294224 / df650352… |
| 2025 | `band_gloryhammer` | Gloryhammer | 🇬🇧 Vereinigtes Königreich (GB) | 2010 | Symphonic Power Metal | ✅ `7dkEByOe0oHqc54qU4hwzV` | [Link](https://www.gloryhammer.com/) | Q11838832 / 85997032… |
| 2025 | `band_grand_magus` | Grand Magus | 🇸🇪 Schweden (SE) | 1996 | Heavy Metal / Doom Metal | ✅ `7GTkjp7qsfmx8iJzBUQLmN` | [Link](https://www.grandmagus.com/) | Q1363063 / 83fbfa8e… |
| 2025 | `band_green_lung` | Green Lung | 🇬🇧 Vereinigtes Königreich (GB) | 2017 | Stoner / Doom Metal | ✅ `2MIoyDjdxCUdnV59UqbJGk` | [Link](https://www.greenlung.co.uk/) | Q121775411 / 36274201… |
| 2025 | `band_harpyie` | Harpyie | 🇩🇪 Deutschland (DE) | 2011 | Folk Metal / Mittelalter-Rock | ✅ `6Z48DAdZXTdQ65IiDAyKRC` | [Link](https://www.harpyien.de/) | Q1586070 / c4cc7b51… |
| 2025 | `band_heaven_shall_burn` | Heaven Shall Burn | 🇩🇪 Deutschland (DE) | 1996 | Melodic Death Metal / Metalcore | ✅ `4sy5qWfwUwpGYBnCKnwfcW` | [Link](https://www.heavenshallburn.com/) | Q158333 / d044577e… |
| 2025 | `band_in_extremo` | In Extremo | 🇩🇪 Deutschland (DE) | 1995 | Mittelalter-Metal / Folk Metal | ✅ `4MAvEYtgY8yNljGP697n4F` | [Link](https://www.inextremo.de/) | Q326034 / 8ebd161e… |
| 2025 | `band_insomnium` | Insomnium | 🇫🇮 Finnland (FI) | 1997 | Melodic Death Metal | ✅ `3uIgLG971oRM5fe6v8lvQS` | [Link](https://www.insomnium.net/) | Q1146675 / c1f8e226… |
| 2025 | `band_j_b_o` | J.B.O. | 🇩🇪 Deutschland (DE) | 1989 | Fun Metal / Comedy Rock | ✅ `6xyJPaGMOPyGyVlqAU2GqE` | [Link](https://www.jbo.de/) | Q324635 / 11780147… |
| 2025 | `band_king_diamond` | King Diamond | 🇩🇰 Dänemark (DK) | 1985 | Heavy Metal | ✅ `5i0ph60TnwTlIGrOZAmcZa` | [Link](https://kingdiamondcoven.com/) | Q3241839 / 00565b31… |
| 2025 | `band_kupfergold` | Kupfergold | 🇩🇪 Deutschland (DE) | 2018 | Mittelalter-Folk Rock | ✅ `5ziUNRAHfR28SgsINMc66V` | [Link](https://www.kupfergoldband.de/) | Q135551939 / f5bcadc7… |
| 2025 | `band_memoriam` | Memoriam | 🇬🇧 Vereinigtes Königreich (GB) | 2016 | Old-School Death Metal | ✅ `2EAy7g3Ga8hS10hAHMf6C4` | [Link](https://www.reaper-entertainment.com/home) | Q52232494 / 6fc6177f… |
| 2025 | `band_mister_misery` | Mister Misery | 🇸🇪 Schweden (SE) | 2018 | Modern Metal / Horror Metal | ✅ `6Dj5ptalBwr1kD35IljMeg` | [Link](https://mistermisery.com/) | Q128948764 / 80437550… |
| 2025 | `band_mono_inc` | Mono Inc. | 🇩🇪 Deutschland (DE) | 2000 | Dark Rock / Gothic Rock | ✅ `1189BemPY7h2lgaH1pkzGX` | [Link](https://www.mono-inc.com/) | Q551559 / 77cf7619… |
| 2025 | `band_mr_hurley_die_pulveraffen` | Mr. Hurley & die Pulveraffen | 🇩🇪 Deutschland (DE) | 2009 | Pirate Folk / Mittelalter-Rock | ✅ `1Q5sHMaELij3vfxK4DpMOa` | [Link](https://www.pulveraffen.de/) | Q17325244 / f9d70a0e… |
| 2025 | `band_nachtblut` | Nachtblut | 🇩🇪 Deutschland (DE) | 2007 | Dark Metal | ✅ `5B0OyK2i2akNMaYj3voQ3j` | [Link](https://www.nachtblut.com/) | Q1962664 / 0bd05469… |
| 2025 | `band_non_est_deus` | Non Est Deus | 🇩🇪 Deutschland (DE) | 2017 | Black Metal | ✅ `3CAMaX2bss4c0E7K4O0dTf` | [Link](https://noisebringer.de/index.php/de/projekte/non-est-deus) | Q130604447 / 7d8664aa… |
| 2025 | `band_overkill` | Overkill | 🇺🇸 Vereinigte Staaten (US) | 1980 | Thrash Metal | ✅ `0NmYchKQ8JIR9QHYJA0FRe` | [Link](https://www.wreckingcrew.com/) | Q648949 / 97fa7dd1… |
| 2025 | `band_powerwolf` | Powerwolf | 🇩🇪 Deutschland (DE) | 2003 | Power Metal | ✅ `5HFkc3t0HYETL4JeEbDB1v` | [Link](https://www.powerwolf.org/) | Q706748 / 3ef77bdc… |
| 2025 | `band_primal_fear` | Primal Fear | 🇩🇪 Deutschland (DE) | 1997 | Power Metal / Heavy Metal | ✅ `1yfiDL3YUEJlQCgb5Pun6g` | [Link](https://primalfear.de/) | Q163112 / 32567eb3… |
| 2025 | `band_pro_pain` | Pro-Pain | 🇺🇸 Vereinigte Staaten (US) | 1992 | Hardcore / Groove Metal | ✅ `56F64pmwSSCcmS1CxAnPk8` | [Link](https://www.pro-pain.com/) | Q2089767 / ee94cb90… |
| 2025 | `band_rhapsody_of_fire` | Rhapsody of Fire | 🇮🇹 Italien (IT) | 1993 | Symphonic Power Metal | ✅ `3IjLXN4eSksdGj8uDE4Jm1` | [Link](https://www.rhapsodyoffire.com/) | Q193174 / 4e0dffde… |
| 2025 | `band_robse` | Robse | 🇩🇪 Deutschland (DE) | 2022 | Epic / Melodic Death Metal | ✅ `0PAgqTEnNzA1taXdwTasKN` | [Link](https://www.robse-band.com/) | 38695dc5… |
| 2025 | `band_saxon` | Saxon | 🇬🇧 Vereinigtes Königreich (GB) | 1977 | Heavy Metal (NWOBHM) | ✅ `71vVmHeNgCVSa5SVmfvscU` | [Link](https://www.saxon747.com/) | Q504090 / bbd80354… |
| 2025 | `band_seasons_in_black` | Seasons in Black | 🇩🇪 Deutschland (DE) | 1996 | Dark Metal / Doomcore | ✅ `7wD8wvpCVxcQhLC9eoTGO1` | [Link](https://www.seasonsinblack.com/) | Q135337621 / 7ee3554f… |
| 2025 | `band_sodom` | Sodom | 🇩🇪 Deutschland (DE) | 1982 | Thrash Metal | ✅ `6SYbLA9utoNsllunR1TnkM` | [Link](https://www.sodomized.info/) | Q156523 / 2251718f… |
| 2025 | `band_solstafir` | Solstafir | 🇮🇸 Island (IS) | 1995 | Post-Metal / Atmospheric Rock | ✅ `721C5U5rM8J0jjq6IQuSBK` | [Link](https://solstafir.is/) | Q1551819 / 5f976464… |
| 2025 | `band_soulfly` | Soulfly | 🇺🇸 Vereinigte Staaten (US) | 1997 | Groove Metal / Thrash Metal | ✅ `6159IBm5gLPwG4BcJXseXc` | [Link](https://www.soulfly.com/) | Q178642 / 832a43c7… |
| 2025 | `band_the_gems` | The Gems | 🇸🇪 Schweden (SE) | 2023 | Hard Rock / Classic Rock | ✅ `735eXziB2hC9TFcx6wjBsf` | [Link](https://www.thegems.se/) | Q124395889 / c4beba47… |
| 2025 | `band_the_new_roses` | The New Roses | 🇩🇪 Deutschland (DE) | 2007 | Hard Rock | ✅ `2ghTzEV6dCWpF9BDF9Kp3y` | [Link](https://thenewroses.com/) | Q15850525 / b628255c… |
| 2025 | `band_tragedy` | Tragedy | 🇺🇸 Vereinigte Staaten (US) | 2006 | Comedy Metal / Heavy Metal Tribute | ✅ `7b0yxxyDBE2QtBBr3Fa1xD` | [Link](https://www.letsmaketragedyhappen.com/) | 0255b7f5… |
| 2025 | `band_tyr` | Týr | 🇫🇴 Färöer (FO) | 1998 | Folk Metal / Viking Metal | ✅ `6TmGNPW2oDM5uaXBILozGa` | [Link](https://tyr.fo/) | Q524495 / 50fc4742… |
| 2025 | `band_vader` | Vader | 🇵🇱 Polen (PL) | 1983 | Death Metal / Thrash Metal | ✅ `2s5DSt9VBNzAn2TbtDHzFZ` | [Link](https://vader-store.com/) | Q622982 / db859a53… |
| 2025 | `band_velvet_rush` | Velvet Rush | 🇩🇪 Deutschland (DE) | 2023 | Hard Rock / Classic Rock | ✅ `2MorUzc2WoEC4CA8VKjRuK` | [Link](https://www.velvetrush.com/) | 50301701… |
| 2025 | `band_versengold` | Versengold | 🇩🇪 Deutschland (DE) | 2003 | Folk Rock / Mittelalter-Folk | ✅ `4tGxWZaAkt50t9VZxSxOGZ` | [Link](https://www.versengold.com/) | Q2518081 / 36cb1e0a… |
| 2025 | `band_visions_of_atlantis` | Visions of Atlantis | 🇦🇹 Österreich (AT) | 2000 | Symphonic Metal | ✅ `5kanN1nKzrkW1m2gZmo82x` | [Link](https://www.visionsofatlantis.com/) | Q694913 / 24ac23ce… |
| 2025 | `band_warkings` | Warkings | 🇦🇹 Österreich (AT) | 2018 | Power Metal | ✅ `7DXUeaMULtMVFmmaKFzH3E` | [Link](https://www.warkings.rocks/) | Q98177644 / f33ef314… |
| 2026 | `band_agnostic_front` | Agnostic Front | 🇺🇸 USA (US) | 1980 | Hardcore Punk | ✅ `3zDvanHxaETiHltPkKKYhT` | [Link](https://www.agnosticfront.com/) | Q395013 / 40b8a690… |
| 2026 | `band_airbourne` | Airbourne | 🇦🇺 Australien (AU) | 2003 | Hard Rock | ✅ `6urzdpGY5yUimWZsgJUoTb` | [Link](https://www.airbournerock.com/) | Q408139 / 5365f55c… |
| 2026 | `band_alice_cooper` | Alice Cooper | 🇺🇸 USA (US) | 1964 | Hard Rock / Shock Rock | ✅ `3EhbVgyfGd7HkpsagwL9GS` | [Link](https://alicecooper.com/) | Q332032 / ee58c59f… |
| 2026 | `band_annisokay` | Annisokay | 🇩🇪 Deutschland (DE) | 2007 | Post-Hardcore / Metalcore | ✅ `7lAi1Cv19DsukgGjbZQxFg` | [Link](https://annisokay.com/) | Q14550979 / 2a64bd71… |
| 2026 | `band_artillery` | Artillery | 🇩🇰 Dänemark (DK) | 1982 | Thrash Metal | ✅ `6N62Sla6F2uuEzNALo6720` | offen | Q713037 / bd7febcc… |
| 2026 | `band_avatar` | Avatar | 🇸🇪 Schweden (SE) | 2001 | Melodic Death/Alternative | ✅ `4jpaXieuls7LVzG1uma5Rs` | [Link](https://avatarmetal.com/) | Q790261 / a8d77515… |
| 2026 | `band_betontod` | Betontod | 🇩🇪 Deutschland (DE) | 1990 | Punk Rock | ✅ `1yHqgdbtHjBHnyc1Qk0b1f` | [Link](https://www.betontod.de/) | Q327235 / 9ae757bc… |
| 2026 | `band_biohazard` | Biohazard | 🇺🇸 USA (US) | 1987 | Hardcore / Alternative Metal | ✅ `3nhxXtHwC2TookQyqQlFK1` | offen | Q803876 / be5fe2ab… |
| 2026 | `band_black_label_society` | Black Label Society | 🇺🇸 USA (US) | 1998 | Heavy/Groove Metal | ✅ `0zfT626RwO6zN3RDYeRit5` | [Link](https://zakkwylde.com/) | Q727736 / a8e935c6… |
| 2026 | `band_crypta` | Crypta | 🇧🇷 Brasilien (BR) | 2019 | Death Metal | ✅ `0w1xNkvjKVskWP7GvbiwRB` | [Link](https://label.napalmrecords.com/crypta) | Q106617728 / 3b5bc4eb… |
| 2026 | `band_cypecore` | Cypecore | 🇩🇪 Deutschland (DE) | 2007 | Cyber/Industrial Metal | ✅ `2Ym9WvIrSd6TCZZgqacWWn` | [Link](https://www.cypecore.com/) | Q26690135 / c4d8ff53… |
| 2026 | `band_danko_jones` | Danko Jones | 🇨🇦 Kanada (CA) | 1996 | Hard Rock | ✅ `7CGoviGsNXYmGOBkXk8dtW` | [Link](https://www.dankojones.com/) | Q1164269 / ab4721e4… |
| 2026 | `band_decapitated` | Decapitated | 🇵🇱 Polen (PL) | 1996 | Technical Death Metal | ✅ `17MbhJOaaPHuWnRaWU9xkc` | [Link](https://www.decapitatedband.net/) | Q1181716 / bfef61c6… |
| 2026 | `band_die_apokalyptischen_reiter` | Die Apokalyptischen Reiter | 🇩🇪 Deutschland (DE) | 1995 | Heavy/Folk/Thrash Metal | ✅ `04L8hbMJRQ5vFnLeDgA8xn` | [Link](https://reitermania.de/) | Q703617 / 3f2e771c… |
| 2026 | `band_die_habenichtse` | Die Habenichtse | 🇩🇪 Deutschland (DE) | 2012 | Mittelalter-Folk Rock | ✅ `0O0wxVDoyrDNJSWcP7dPfm` | [Link](https://www.diehabenichtse.de/) | Q123138846 / c18821aa… |
| 2026 | `band_dogma` | Dogma | 🌍 International (–) | 2019 | Heavy Metal / Hard Rock | ✅ `4R6XPuqGShFESRVkCePaxj` | [Link](https://officialdogma.com/) | Q141005840 |
| 2026 | `band_dominum` | Dominum | 🇩🇪 Deutschland (DE) | 2022 | Power Metal | ✅ `4Nm9FxM65RZa6EgFV2z8S9` | [Link](https://label.napalmrecords.com/dominum) | Q131629535 / a0385d31… |
| 2026 | `band_doro` | Doro | 🇩🇪 Deutschland (DE) | 1989 | Heavy Metal | ✅ `5GLeyUhj8B8f5pJxqZllKl` | [Link](https://www.doromusic.de/) | Q77268 / 8f72ef7e… |
| 2026 | `band_drone` | Drone | 🇩🇪 Deutschland (DE) | 2004 | Thrash/Groove Metal | ✅ `5MLMoKV71imiNO9gqkIkAO` | [Link](https://www.droneband.de/) | Q18246139 / 71788d3b… |
| 2026 | `band_emperor` | Emperor | 🇳🇴 Norwegen (NO) | 1991 | Symphonic Black Metal | ✅ `6jPWrSmxOd9mj7Xaj4EP2Y` | [Link](https://www.emperorhorde.com/) | Q264029 / d9951785… |
| 2026 | `band_ensiferum` | Ensiferum | 🇫🇮 Finnland (FI) | 1995 | Folk/Melodic Death Metal | ✅ `0krXCIkthz13P8o0v2tksH` | [Link](https://ensiferum.com/) | Q218178 / 6e64cbfa… |
| 2026 | `band_ernie_fleetenkieker` | Ernie Fleetenkieker | 🇩🇪 Deutschland (DE) | offen | Metal-YouTuber & Autor | 🔎 Suchlink-Fallback | [Link](https://www.krachmuckertv.de/) | – |
| 2026 | `band_feuerschwanz` | Feuerschwanz | 🇩🇪 Deutschland (DE) | 2004 | Folk Metal / Medi Rock | ✅ `2Ct54gNxKnYLnXk9HhviMI` | [Link](https://feuerschwanz.de/) | Q1409688 / 107fe9d9… |
| 2026 | `band_fiddler_s_green` | Fiddler's Green | 🇩🇪 Deutschland (DE) | 1990 | Irish Speed Folk | ✅ `3EDllPZzA7Ipj53OWeArLe` | [Link](https://www.fiddlers.de/en/) | Q315390 / 03eb47c4… |
| 2026 | `band_final_cry` | Final Cry | 🇩🇪 Deutschland (DE) | 1989 | Melodic Death/Thrash | ✅ `3Ycpw5DkTbCk7obJAop429` | [Link](https://www.finalcry.de/) | Q110735829 / 721d98f6… |
| 2026 | `band_finntroll` | Finntroll | 🇫🇮 Finnland (FI) | 1997 | Folk/Black Metal | ✅ `4ZgkHVHmGPXuRy8zd26ZJX` | [Link](https://www.trollhorde.com/) | Q498448 / 14962b84… |
| 2026 | `band_gothminister` | Gothminister | 🇳🇴 Norwegen (NO) | 1999 | Gothic/Industrial Metal | ✅ `2S3xwpueZpPVUDTTv7Wefx` | [Link](https://www.gothminister.com/) | Q1422104 / 07f59ab8… |
| 2026 | `band_grabenschlampen` | Grabenschlampen | 🇩🇪 Deutschland (DE) | offen | Festival-Crew / Autogrammstunde | 🔎 Suchlink-Fallback | offen | – |
| 2026 | `band_hagane` | Hagane | 🇯🇵 Japan (JP) | 2018 | Power Metal | ✅ `0aid1vDJX1Ao4fgm3lUREs` | [Link](https://www.hagane-official.com/) | Q116819508 / 945329a8… |
| 2026 | `band_haggefugg` | Haggefugg | 🇩🇪 Deutschland (DE) | 2015 | Mittelalter-Rock | ✅ `01rLaRjqHxcXjDVHz79Wqb` | [Link](https://haggefugg.de/) | Q67171178 / 2177cb32… |
| 2026 | `band_harakiri_for_the_sky` | Harakiri For The Sky | 🇦🇹 Österreich (AT) | 2011 | Post-Black Metal | ✅ `58KBq6qkQnfWYRqCjffQQq` | [Link](https://www.artofpropaganda.com/) | Q23954870 / 75210e6c… |
| 2026 | `band_heavysaurus` | Heavysaurus | 🇩🇪 Deutschland (DE) | 2017 | Heavy Metal (Dino-Rock) | ✅ `6uyCfgv8FWIc2mifriVXqw` | [Link](https://www.heavysaurus.de/) | Q58988948 / 430a7a48… |
| 2026 | `band_helloween` | Helloween | 🇩🇪 Deutschland (DE) | 1984 | Power Metal | ✅ `4pQN0GB0fNEEOfQCaWotsY` | [Link](https://www.helloween.org/) | Q158895 / 765774a0… |
| 2026 | `band_hiraes` | Hiraes | 🇩🇪 Deutschland (DE) | 2020 | Melodic Death Metal | ✅ `1Djkm24RzECe7M6KuxKZzt` | [Link](https://www.hiraes.com/) | Q124444773 / 80ccbf0d… |
| 2026 | `band_haematom` | Hämatom | 🇩🇪 Deutschland (DE) | 2004 | Groove Metal / NDH | ✅ `6vg9BW5gHSjidGbypXQku2` | [Link](https://haematom.de/) | Q1642053 / f10ad2fb… |
| 2026 | `band_knorkator` | Knorkator | 🇩🇪 Deutschland (DE) | 1994 | Comedy Metal / Crossover | ✅ `5iFI4j0w7RbSJmkbI6rqzi` | [Link](https://knorkator.de/) | Q696919 / b76e48bd… |
| 2026 | `band_kreator` | Kreator | 🇩🇪 Deutschland (DE) | 1982 | Thrash Metal | ✅ `3BM0EaYmkKWuPmmHFUTQHv` | [Link](https://www.kreator-terrorzone.de/) | Q151890 / 39822e8d… |
| 2026 | `band_majestica` | Majestica | 🇸🇪 Schweden (SE) | 2019 | Symphonic Power Metal | ✅ `52lkxAYfC9ypaPJ2EB22ki` | [Link](https://majesticametal.com/) | Q182151 / 1d7c1c75… |
| 2026 | `band_mittel_alta` | Mittel Alta | 🇩🇪 Deutschland (DE) | 2023 | Mittelalter-Rap / Rap-Rock | ✅ `2QjjVXLHTBPbpM18ftwvYV` | [Link](https://www.mittel-alta.de/) | 048799a7… |
| 2026 | `band_motorjesus` | Motorjesus | 🇩🇪 Deutschland (DE) | 1992 | Heavy Rock / Hard Rock | ✅ `5ZD2aRanslnMOZ7EO9Onde` | [Link](https://www.motorjesus.net/) | Q1949837 / 6a633a47… |
| 2026 | `band_necrotted` | Necrotted | 🇩🇪 Deutschland (DE) | 2008 | Death Metal / Deathcore | ✅ `7khBSLZWST1HqSjWpEFlXl` | [Link](https://necrotted.com/) | Q1973828 / 8ec82549… |
| 2026 | `band_p_o_d` | P.O.D. | 🇺🇸 USA (US) | 1992 | Nu Metal / Alt Rock | ✅ `6KO6G41BBLTDNYOLefWTMU` | [Link](https://payableondeath.com/) | Q494743 / 57e79d57… |
| 2026 | `band_paradise_lost` | Paradise Lost | 🇬🇧 Großbritannien (GB) | 1988 | Gothic/Doom Metal | ✅ `0gIo6kGl4KsCeIbqtZVHYp` | [Link](https://paradiselost.co.uk/) | Q750593 / 10bf95b6… |
| 2026 | `band_pinhead` | Pinhead | 🇩🇪 Deutschland (DE) | 2023 | Progressive / Modern Metal | ✅ `76q4fvgSOJRQtGMFwePTlJ` | [Link](https://www.pinheadmusic.com/) | 975f5570… |
| 2026 | `band_rauhbein` | Rauhbein | 🇩🇪 Deutschland (DE) | 2021 | Deutschrock / Folk | ✅ `0neCOkQjYXJMLW7cvOw6fe` | [Link](https://www.rauhbein.de/) | Q115716010 / c08cc067… |
| 2026 | `band_rodeo_5000` | Rodeo 5000 | 🇩🇪 Deutschland (DE) | 2021 | Country/Folk Rock | ✅ `0MviJln4MNm80NJZqTzkio` | offen | bc4eb634… |
| 2026 | `band_sagenbringer` | Sagenbringer | 🇩🇪 Deutschland (DE) | 2021 | Folk/Pagan Metal | ✅ `66ezn48mPS89ukz6Fo3nqx` | [Link](https://www.sagenbringer.com/) | Q141900392 / b823970e… |
| 2026 | `band_saint_city_orchestra` | Saint City Orchestra | 🇨🇭 Schweiz (CH) | 2013 | Irish Folk Punk | ✅ `76O3cqwlJRuvMLP07lD2I2` | [Link](https://www.saintcityorchestra.com/) | Q59680154 / 4e23d82c… |
| 2026 | `band_soen` | Soen | 🇸🇪 Schweden (SE) | 2004 | Progressive Metal | ✅ `38uWD5h115pdz278q4rwZW` | [Link](https://www.soenmusic.com/) | Q3963929 / 7a42f70d… |
| 2026 | `band_soulbound` | Soulbound | 🇩🇪 Deutschland (DE) | 2009 | Industrial/Gothic Metal | ✅ `77iKiudWCr75l34XsQAVpl` | [Link](https://www.soulbound.de/) | Q15848009 / df05c2af… |
| 2026 | `band_stahlmann` | Stahlmann | 🇩🇪 Deutschland (DE) | 2008 | Neue Deutsche Härte | ✅ `3Qjik3uEhfbT1iZJUZNBBz` | [Link](https://www.stahlmann-band.de/) | Q502142 / f2df5e26… |
| 2026 | `band_steve_n_seagulls` | Steve 'N' Seagulls | 🇫🇮 Finnland (FI) | 2011 | Country/Bluegrass Metal | ✅ `77A9XsX4SDJlhB23yyUwQt` | [Link](https://stevenseagulls.com/) | Q20253020 / c463f1c4… |
| 2026 | `band_subway_to_sally` | Subway To Sally | 🇩🇪 Deutschland (DE) | 1992 | Mittelalter-Rock / Folk | ✅ `544X9aDcwFDSon8HevRcqg` | [Link](https://subwaytosally.com/) | Q655629 / 5533fa1c… |
| 2026 | `band_tailgunner` | Tailgunner | 🇬🇧 Großbritannien (GB) | 2022 | Heavy Metal (NWOTHM) | ✅ `6Wl6VXLasmiON3BDiha6e1` | [Link](https://tailgunnerhq.myshopify.com/) | Q131747689 / 1a166725… |
| 2026 | `band_the_haunted` | The Haunted | 🇸🇪 Schweden (SE) | 1996 | Thrash/Melodic Death Metal | ✅ `2WLmgv66Uq4vt2i36vwkAq` | [Link](https://thehaunted.shop/) | Q1339989 / 4a60824c… |
| 2026 | `band_tungsten` | Tungsten | 🇸🇪 Schweden (SE) | 2016 | Symphonic Power Metal | ✅ `529eA6ZaD8bWorDonM2wnm` | [Link](https://tungstenofficial.net/) | Q102231325 / 2ca1d059… |
| 2026 | `band_walls_of_jericho` | Walls Of Jericho | 🇺🇸 USA (US) | 1998 | Metalcore / Hardcore | ✅ `60cGRl68qyCBMqZi3tiHEU` | [Link](https://wallsofjerichohc.com/) | Q610980 / a342964d… |
| 2026 | `band_warmen` | Warmen | 🇫🇮 Finnland (FI) | 2000 | Power/Melodic Death Metal | ✅ `28pvPjZ2n9xUBEHnMgupmh` | [Link](https://warmen-band.com/) | Q1357140 / 6b3a7975… |
| 2027 | `band_accept` | Accept | 🇩🇪 Deutschland (DE) | 1976 | Heavy Metal | ✅ `3JDIAtVrJdQ7GFOX26LYpv` | [Link](https://www.acceptworldwide.com/) | Q25507 / 41f4d85a… |
| 2027 | `band_alestorm` | Alestorm | 🇬🇧 Großbritannien (GB) | 2004 | Pirate Metal | ✅ `3OpqU68JpZlzvjAJj3B2Da` | [Link](https://www.alestorm.net/) | Q758934 / c0252a1b… |
| 2027 | `band_all_for_metal` | All For Metal | 🇩🇪 Deutschland (DE) | 2022 | Heavy Metal | ✅ `7pwIx2j4SX0cLAgPrIkv27` | [Link](https://www.allformetal.com/) | Q134100448 / 727c7f52… |
| 2027 | `band_amon_amarth` | Amon Amarth | 🇸🇪 Schweden (SE) | 1992 | Melodic Death Metal | ✅ `3pulcT2wt7FEG10lQlqDJL` | [Link](https://amonamarth.com/) | Q192863 / 5b687684… |
| 2027 | `band_angelus_apatrida` | Angelus Apatrida | 🇪🇸 Spanien (ES) | 2000 | Thrash Metal | ✅ `3bnPBquC93vbHmamojAf59` | [Link](https://www.angelusapatrida.com/) | Q537582 / 46507379… |
| 2027 | `band_arch_enemy` | Arch Enemy | 🇸🇪 Schweden (SE) | 1995 | Melodic Death Metal | ✅ `0DCw6lHkzh9t7f8Hb4Z0Sx` | [Link](https://archenemy.net/) | Q163989 / e631bb92… |
| 2027 | `band_beast_in_black` | Beast In Black | 🇫🇮 Finnland (FI) | 2015 | Power Metal | ✅ `0rEuaTPLMhlViNCJrg3NEH` | [Link](https://beastinblack.com/) | Q39279457 / bba23ba3… |
| 2027 | `band_bruce_dickinson` | Bruce Dickinson | 🇬🇧 Großbritannien (GB) | 1989 | Heavy Metal | ✅ `7Iffw1nP3NjCWkRIx3Ily9` | [Link](https://www.brucedickinsonhq.com/) | Q190151 / 50698127… |
| 2027 | `band_burning_witches` | Burning Witches | 🇨🇭 Schweiz (CH) | 2015 | Heavy Metal | ✅ `0eNuNAhL4dW2nvKbSe2mS8` | [Link](https://www.burningwitches.ch/) | Q59490005 / 35aaf2e1… |
| 2027 | `band_coppelius` | Coppelius | 🇩🇪 Deutschland (DE) | 1997 | Kammer-Core | ✅ `6Jg19FkSE124yxi2J2wdP4` | [Link](https://coppeliushilft.de/) | Q880464 / 30c526fb… |
| 2027 | `band_dartagnan` | Dartagnan | 🇩🇪 Deutschland (DE) | 2015 | Musketier-Rock / Folk Rock | ✅ `7Lj8CmxeAuJ2c2I6YxA6AJ` | [Link](https://www.dartagnan.de/) | Q25393044 / 4266e965… |
| 2027 | `band_dropkick_murphys` | Dropkick Murphys | 🇺🇸 USA (US) | 1996 | Celtic Punk | ✅ `7w9jdhcgHNdiPeNPUoFSlx` | [Link](https://www.dropkickmurphys.com/) | Q938630 / e8374874… |
| 2027 | `band_dust_bolt` | Dust Bolt | 🇩🇪 Deutschland (DE) | 2007 | Thrash Metal | ✅ `4YTVF2l3v9pGQz1QbUfg2q` | [Link](https://dustbolt.com/) | Q1267669 / a59755a8… |
| 2027 | `band_eisbrecher` | Eisbrecher | 🇩🇪 Deutschland (DE) | 2003 | Neue Deutsche Härte | ✅ `6ul6vL8Hg5jTulDi0Ac8ao` | [Link](https://www.eis-brecher.com/) | Q704541 / 36e348fe… |
| 2027 | `band_eluveitie` | Eluveitie | 🇨🇭 Schweiz (CH) | 2002 | Folk Metal / Melodic Death Metal | ✅ `5X0N2k3qMnI8kSrGJT3kfT` | [Link](https://www.eluveitie.ch/) | Q75788 / 8000598a… |
| 2027 | `band_elvenking` | Elvenking | 🇮🇹 Italien (IT) | 1997 | Folk Power Metal | ✅ `09b5OcuIELTdD7FfzQzcdB` | [Link](https://www.elvenking.net/) | Q852573 / 3d6bbeb7… |
| 2027 | `band_emil_bulls` | Emil Bulls | 🇩🇪 Deutschland (DE) | 1995 | Alternative Metal | ✅ `1scIUjz7Jbq1mOph50OLQO` | [Link](https://www.emilbulls.de/) | Q278508 / f114b6c4… |
| 2027 | `band_equilibrium` | Equilibrium | 🇩🇪 Deutschland (DE) | 2001 | Epic Folk Metal | ✅ `5KvkOKroKLz202ioXfGWR2` | [Link](https://www.equilibrium-metal.net/) | Q326074 / 43dc147b… |
| 2027 | `band_fear_factory` | Fear Factory | 🇺🇸 USA (US) | 1989 | Industrial Metal | ✅ `74Hj7BmnUXyx2udrIEIKwX` | [Link](https://fearfactory.com/) | Q128010 / c17f08f4… |
| 2027 | `band_grave_digger` | Grave Digger | 🇩🇪 Deutschland (DE) | 1980 | Heavy Metal | ✅ `6mfghV4I1CD17FOhDKq7cJ` | [Link](https://www.grave-digger.de/) | Q571672 / ed114045… |
| 2027 | `band_gutalax` | Gutalax | 🇨🇿 Tschechien (CZ) | 2009 | Goregrind | ✅ `5CmgfDQq0YVKMP6zpjYhPR` | [Link](https://www.gutalax.cz/) | Q28727769 / 8f0762e1… |
| 2027 | `band_gwar` | Gwar | 🇺🇸 USA (US) | 1984 | Shock Rock / Thrash Metal | ✅ `3dnH7fdVm2X07MK6Fkbhbt` | [Link](https://gwar.net/) | Q507863 / f7ccd53a… |
| 2027 | `band_h_blockx` | H-Blockx | 🇩🇪 Deutschland (DE) | 1990 | Crossover / Rap Rock | ✅ `1V3Nl0Y3EZwqP38KHws6vB` | [Link](https://h-blockx.com/) | Q116345 / 36b7da58… |
| 2027 | `band_h_ndgemeng` | Håndgemeng | 🇳🇴 Norwegen (NO) | 2017 | Stoner Rock / Sludge Metal | ✅ `1lWoCfgK39pYMw54c6d72O` | [Link](https://www.handgemeng.com/) | cf848daf… |
| 2027 | `band_igel_vs_shark` | Igel vs. Shark | 🇦🇹 Österreich (AT) | 2009 | Hard Rock | ✅ `4BkehOX0i6cUuwj6zlCpuc` | [Link](https://www.igelvsshark.com/) | 1d1bb6fc… |
| 2027 | `band_jayler` | Jayler | 🇬🇧 Großbritannien (GB) | 2022 | Hard Rock | ✅ `2cqlQm5f8HXjQ7LCMVsZ7f` | offen | Q141274091 / aa379228… |
| 2027 | `band_jinjer` | Jinjer | 🇺🇦 Ukraine (UA) | 2009 | Technical Death Metal | ✅ `7o6cOczXTB8ioTAAJTbESf` | [Link](https://jinjer-metal.com/) | Q12071385 / 51b37017… |
| 2027 | `band_katerfahrt` | Katerfahrt | 🇩🇪 Deutschland (DE) | 2020 | Pirate Folk | ✅ `4WsOnJW1h3znXnbMGQ2mpP` | [Link](https://katerfahrt.de/) | 993cf01a… |
| 2027 | `band_korpiklaani` | Korpiklaani | 🇫🇮 Finnland (FI) | 2003 | Folk Metal | ✅ `521Yl3LUvD7G9dMRO4fpCy` | [Link](https://korpiklaani.com/) | Q111337 / 50eec634… |
| 2027 | `band_lord_of_the_lost` | Lord Of The Lost | 🇩🇪 Deutschland (DE) | 2009 | Dark Rock / Gothic Metal | ✅ `28eLrVsohdXynlnIzQ2VvI` | [Link](https://lordofthelost.de/) | Q443851 / 8cf95123… |
| 2027 | `band_marduk` | Marduk | 🇸🇪 Schweden (SE) | 1990 | Black Metal | ✅ `2lxB5NTcQXj7GGRR4xAVaH` | [Link](https://marduk.nu/) | Q683775 / b7dc7c76… |
| 2027 | `band_metal_church` | Metal Church | 🇺🇸 USA (US) | 1980 | Heavy Metal / Thrash Metal | ✅ `0exvkfkATkqWOJgugTjJhP` | [Link](https://www.metalchurchofficial.com/) | Q212448 / 09830e79… |
| 2027 | `band_mixed_up_everything` | Mixed Up Everything | 🇦🇺 Australien (AU) | 2016 | Hard Rock | ✅ `7uM7TitLoEPZkLO30NcPqq` | [Link](https://www.mixedupeverything.com/) | Q96741422 / 050713f8… |
| 2027 | `band_motoerizer` | Motörizer | 🇩🇪 Deutschland (DE) | 2012 | Heavy Metal / Hard Rock | ✅ `2bpbFW9TBWvBeKWAKuv94c` | [Link](https://motorizer.de/) | – |
| 2027 | `band_myrath` | Myrath | 🇹🇳 Tunesien (TN) | 2001 | Progressive Power Metal | ✅ `72500XOYPw5e7OgFWuW2Gl` | [Link](https://www.myrath.com/) | Q60042 / a0c61019… |
| 2027 | `band_neaera` | Neaera | 🇩🇪 Deutschland (DE) | 2003 | Melodic Death Metal | ✅ `66Xc7Y6aW9W5RS2r8HY6P2` | [Link](https://neaera.com/) | Q679550 / 6ac3eac8… |
| 2027 | `band_nestor` | Nestor | 🇸🇪 Schweden (SE) | 1989 | AOR / Hard Rock | ✅ `0aO5KX4PsGlEqDM8rsH0ld` | [Link](https://www.nestortheband.com/) | Q125343224 / efd439ec… |
| 2027 | `band_orbit_culture` | Orbit Culture | 🇸🇪 Schweden (SE) | 2013 | Melodic Death Metal | ✅ `7k29FbDq69ju2fe6zTskxY` | [Link](https://www.orbitculture.com/) | Q107599967 / c4f8b170… |
| 2027 | `band_orden_ogan` | Orden Ogan | 🇩🇪 Deutschland (DE) | 1996 | Power Metal | ✅ `3t5X2CVDf5mrlIx1SdvWYM` | [Link](https://ordenogan.de/) | Q824241 / af7d515d… |
| 2027 | `band_our_promise` | Our Promise | 🇩🇪 Deutschland (DE) | 2020 | Metalcore | ✅ `4ISeDymLgZtEyx5Dy4BaqD` | [Link](https://our-promise.com/) | af673044… |
| 2027 | `band_schattenmann` | Schattenmann | 🇩🇪 Deutschland (DE) | 2016 | Neue Deutsche Härte | ✅ `5zT9s2gWiwEEK15GiE49jq` | [Link](https://www.schattenmann.net/) | Q65952885 / 285fe452… |
| 2027 | `band_sety_ursails` | Setyøursails | 🇩🇪 Deutschland (DE) | 2017 | Metalcore | ✅ `01AynfThIqLCNevTuPSoYk` | [Link](https://set-your-sails.myshopify.com/) | Q116206890 / e1f54827… |
| 2027 | `band_sk_ld` | Skáld | 🇫🇷 Frankreich (FR) | 2018 | Neofolk / Nordic Folk | ✅ `3uliAYf4KyTkBpVf3BiWVv` | [Link](https://skaldmusic.com/) | Q65158644 / e4b3876d… |
| 2027 | `band_storm_seeker` | Storm Seeker | 🇩🇪 Deutschland (DE) | 2013 | Pirate Folk Metal | ✅ `4zAK8a87dIdPw6xRYvsr4c` | [Link](https://www.storm-seeker.com/) | Q105047423 / 8c58feff… |
| 2027 | `band_tankard` | Tankard | 🇩🇪 Deutschland (DE) | 1982 | Thrash Metal | ✅ `0lKpKsvjBKLUeyVIAPHUy1` | [Link](https://tankard.store/) | Q318311 / 619ce797… |
| 2027 | `band_the_sisters_of_mercy` | The Sisters Of Mercy | 🇬🇧 Großbritannien (GB) | 1980 | Gothic Rock | ✅ `4HxBVyHaUa60eCSsJWxwWR` | [Link](https://www.thesistersofmercy.com/) | Q751814 / 553d8166… |
| 2027 | `band_third_class_party` | Third Class Party | 🇩🇪 Deutschland (DE) | 2026 | Celtic Folk Punk | 🔎 Suchlink-Fallback | [Link](https://thirdclassparty.de/) | 237d9360… |
| 2027 | `band_turbobier` | Turbobier | 🇦🇹 Österreich (AT) | 2014 | Punk Rock | ✅ `0dvqsPZ5Dss68MvOry9BPt` | [Link](https://www.turbobier.at/) | Q19901196 / 250ace3f… |
| 2027 | `band_vanaheim` | Vanaheim | 🇳🇱 Niederlande (NL) | 2015 | Epic Folk Metal | ✅ `0EwL1mEhMTG9sylwYdOTU7` | [Link](https://www.vanaheim.nl/) | 9b4ba1b5… |
| 2027 | `band_vulvarine` | Vulvarine | 🇦🇹 Österreich (AT) | 2019 | Hard Rock | ✅ `16MG8AG1y22HDmY8IoI5lY` | [Link](https://vulvarine.band/) | Q133861363 / 5f970ac3… |
