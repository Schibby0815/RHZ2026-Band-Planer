# Vorbereitung der Bild- und Logorecherche (Phase 09B – Schritt 5 / Update Phase 09D)

Stand der Metadaten-Abfrage: **2026-12-11 (UTC)** | **Phase-09D-Update: 2026-12-12**
**Status:** In Phase 09B wurden keine Bilder eingebunden (`images: []`, `logoUrl: null`). In **Phase 09D (`1.4.0-alpha.13` / `versionCode = 27`)** wurde nun die vollständige technische Grundlage inkl. `mediaVerification` (`RHZ-MEDIA-APPROVAL-V1`), Offline-Speicher (`BandImageOfflineStore`), Lizenzdialog und **13 einzeln geprüften Pilotfotos** (`docs/band_research/pilot_band_images.json`) umgesetzt (`8` gebündelt in `main/assets`, `11` in `archiveTest/assets`, `12` im signierten Paket `#9` `v9_band_images`; `band_rauhbein` wegen bloßem `{{Attribution}}` bewusst zurückgestellt; weiterhin `0` Logos). Alle übrigen Bands bleiben bis zur späteren Vollimport-Phase ohne Bild. Details siehe `docs/BILDINTEGRATION_ARCHITEKTUR.md`.

## 1. Rechtliche Grundsätze für die spätere Integration

1. **Creative-Commons-Fotos (Wikimedia Commons):** Nutzung nur bei vollständig geprüfter Lizenz (`CC BY`, `CC BY-SA`, `CC0` / Public Domain). Erforderlich sind stets: Urheberangabe (`author`), exakte Lizenzbezeichnung inkl. Version (`spdxId` / `licenseName`), Lizenz-URL (`license.url`) und Link zur Dateibeschreibungsseite (`sourceUrl`). Bei `CC BY-SA` gilt Share-Alike für Bearbeitungen (z. B. Beschnitt/Thumbnails).
2. **Bandlogos (Marken- & Urheberrecht):** Auch wenn einzelne Logos auf Wikimedia Commons als einfache Schriftzüge (`PD-textlogo` / unterhalb der Schöpfungshöhe) geführt werden, können sie markenrechtlich geschützt sein. Komplexe Bandlogos unterliegen zusätzlich dem Urheberrecht und erfordern eine ausdrückliche Freigabe durch Band, Management oder Label (Pressekit/EPK).
3. **Offizielle Pressekits (EPK) & Label-Presseseiten:** Für Bands ohne freie Wikimedia-Fotos (sowie einheitliche Promo-Porträts) sind ausschließlich offizielle Pressemappen der Band oder des Plattenlabels (z. B. Nuclear Blast, Napalm Records, Century Media, Reaper Entertainment, AFM Records, Arising Empire, Metal Blade, NoCut) nach expliziter Klärung der App-Nutzungsrechte (redaktionelle Berichterstattung vs. dauerhafte Einbindung in Open-Source-/App-Assets) zu verwenden.
4. **Kein Hotlinking ungeklärter Fremdserver:** Externe Bild-URLs dürfen erst nach Rechteklärung und über das bestehende `MediaValidator`- & Lizenzmodell (`BandImage` + `LicenseInfo`) eingebunden werden.

## 2. Abdeckungsstatistik der recherchierten Bildquellen

- **Bands gesamt:** 167
- **Bands mit Wikimedia-Commons-Kandidaten (P18 Foto / P154 Logo):** **134 / 167** (80,2 %, insgesamt **178** erfasste Mediendateien)
- **Bands ohne freien Wikimedia-Commons-Kandidaten (Pressekit / Label-Anfrage erforderlich):** **33 / 167** (19,8 %)

### Lizenzverteilung der 178 Wikimedia-Commons-Kandidaten

| Lizenz (Commons `LicenseShortName`) | Anzahl Dateien | Bewertung für spätere Integration |
| --- | ---: | --- |
| CC BY-SA 4.0 | 71 | Geeignet mit Pflicht-Namensnennung & Lizenzlink (bei SA: Share-Alike beachten) |
| Attribution | 33 | Einzelfallprüfung vor Nutzung zwingend erforderlich |
| CC BY-SA 3.0 | 29 | Geeignet mit Pflicht-Namensnennung & Lizenzlink (bei SA: Share-Alike beachten) |
| Public domain | 28 | Gemeinfrei / CC0 (bei Logos trotzdem Markenrecht prüfen!) |
| CC BY 2.0 | 4 | Geeignet mit Pflicht-Namensnennung & Lizenzlink (bei SA: Share-Alike beachten) |
| CC BY 4.0 | 4 | Geeignet mit Pflicht-Namensnennung & Lizenzlink (bei SA: Share-Alike beachten) |
| CC BY 3.0 | 3 | Geeignet mit Pflicht-Namensnennung & Lizenzlink (bei SA: Share-Alike beachten) |
| CC BY-SA 3.0 de | 2 | Geeignet mit Pflicht-Namensnennung & Lizenzlink (bei SA: Share-Alike beachten) |
| CC BY-SA 2.5 | 2 | Geeignet mit Pflicht-Namensnennung & Lizenzlink (bei SA: Share-Alike beachten) |
| CC BY-SA 2.0 | 1 | Geeignet mit Pflicht-Namensnennung & Lizenzlink (bei SA: Share-Alike beachten) |
| FAL | 1 | Einzelfallprüfung vor Nutzung zwingend erforderlich |

## 3. Wikimedia-Commons-Kandidaten mit Lizenz- und Urheberangaben (134 Bands)

| Jahr | Band | Typ | Commons-Datei | Lizenz | Urheber / Credit | Namensnennung |
| :---: | --- | :---: | --- | --- | --- | :---: |
| 2025 | Abbath performs Immortal | Foto (P18) | [King Ov Hell et Abbath.jpg](https://commons.wikimedia.org/wiki/File:King_Ov_Hell_et_Abbath.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Blodning | Ja |
| 2025 | Aephanemer | Foto (P18) | [Aephanemer.jpg](https://commons.wikimedia.org/wiki/File:Aephanemer.jpg) | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0) | Stéphane Gallay | Ja |
| 2025 | Any Given Day | Foto (P18) | [Any Given Day - Reload Festival 2024 18.jpg](https://commons.wikimedia.org/wiki/File:Any_Given_Day_-_Reload_Festival_2024_18.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Frank Schwichtenberg | Ja |
| 2025 | Apocalyptica | Foto (P18) | [Hellfest2017Apocalyptica 01.jpg](https://commons.wikimedia.org/wiki/File:Hellfest2017Apocalyptica_01.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Selbymay | Ja |
| 2025 | Asenblut | Foto (P18) | [Asenblut Rockharz 2022 22.jpg](https://commons.wikimedia.org/wiki/File:Asenblut_Rockharz_2022_22.jpg) | Attribution | S. Bollmann | Prüfen |
| 2025 | ASP | Foto (P18) | [Alexander "Asp" Spreng, Sänger der Band ASP (19.12.2004](https://commons.wikimedia.org/wiki/File:Alexander_%22Asp%22_Spreng,_S%C3%A4nger_der_Band_ASP_(19.12.2004).jpg) | Public domain | Fidepus at German Wikipedia (Original text: Gruftfrosch) | Nein/Prüfen |
| 2025 | ASP | Foto (P18) | [ASP Rockharz 2016 19.jpg](https://commons.wikimedia.org/wiki/File:ASP_Rockharz_2016_19.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | S. Bollmann | Ja |
| 2025 | ASP | Logo (P154) | [Asp logo.svg](https://commons.wikimedia.org/wiki/File:Asp_logo.svg) | Public domain | ireas | Nein/Prüfen |
| 2025 | Avatarium | Foto (P18) | [Avatarium Rockharz 2018 27.jpg](https://commons.wikimedia.org/wiki/File:Avatarium_Rockharz_2018_27.jpg) | Attribution | S. Bollmann | Prüfen |
| 2025 | Bokassa | Foto (P18) | [Bokassa - Reload Festival 2024 11.jpg](https://commons.wikimedia.org/wiki/File:Bokassa_-_Reload_Festival_2024_11.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Frank Schwichtenberg | Ja |
| 2025 | Clawfinger | Foto (P18) | [HF2024Clawfinger 6.jpg](https://commons.wikimedia.org/wiki/File:HF2024Clawfinger_6.jpg) | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0) | Selbymay | Ja |
| 2025 | Combichrist | Foto (P18) | [Combichrist-05.jpg](https://commons.wikimedia.org/wiki/File:Combichrist-05.jpg) | [CC BY-SA 3.0](http://creativecommons.org/licenses/by-sa/3.0/) | MarkMarekMark Marek Copyright: Mark Marek ©2007 URL: Gallery of Combichrist with Andy LaPl | Ja |
| 2025 | Cradle of Filth | Foto (P18) | [Cradle Of Filth With Full Force 2018 21.jpg](https://commons.wikimedia.org/wiki/File:Cradle_Of_Filth_With_Full_Force_2018_21.jpg) | Attribution | S. Bollmann | Prüfen |
| 2025 | Cradle of Filth | Foto (P18) | [Cradle of Filth - 28.10.2022 - Rock City, Nottingham.jp](https://commons.wikimedia.org/wiki/File:Cradle_of_Filth_-_28.10.2022_-_Rock_City,_Nottingham.jpg) | [CC BY 2.0](https://creativecommons.org/licenses/by/2.0) | aliina s. | Ja |
| 2025 | Dark Tranquillity | Foto (P18) | [Dark Tranquillity – Hamburg Metal Dayz 2014 01.jpg](https://commons.wikimedia.org/wiki/File:Dark_Tranquillity_%E2%80%93_Hamburg_Metal_Dayz_2014_01.jpg) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) | Frank Schwichtenberg | Ja |
| 2025 | Dark Tranquillity | Logo (P154) | [Dark Tranquillity Logo.png](https://commons.wikimedia.org/wiki/File:Dark_Tranquillity_Logo.png) | Public domain | The original uploader was Kallerna at Finnish Wikipedia. | Nein/Prüfen |
| 2025 | Deserted Fear | Foto (P18) | [Deserted Fear Metal Frenzy 2018 26.jpg](https://commons.wikimedia.org/wiki/File:Deserted_Fear_Metal_Frenzy_2018_26.jpg) | Attribution | S. Bollmann | Prüfen |
| 2025 | Die Kassierer | Foto (P18) | [Die Kassierer - Rock am Ring 2022-6649.jpg](https://commons.wikimedia.org/wiki/File:Die_Kassierer_-_Rock_am_Ring_2022-6649.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Foto: Andreas Lawen, Fotandi | Ja |
| 2025 | Draconian | Foto (P18) | [Draconian Live, 2023.jpg](https://commons.wikimedia.org/wiki/File:Draconian_Live,_2023.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | DiskoDieter | Ja |
| 2025 | Draconian | Logo (P154) | [UAGV-Draconian logo.png](https://commons.wikimedia.org/wiki/File:UAGV-Draconian_logo.png) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Vmv2705 | Ja |
| 2025 | Dragonforce | Foto (P18) | [Dragonforce - Elbriot 2019 07.jpg](https://commons.wikimedia.org/wiki/File:Dragonforce_-_Elbriot_2019_07.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Frank Schwichtenberg | Ja |
| 2025 | Excrementory Grindfuckers | Foto (P18) | [Excrementory Grindfuckers SN2007 01.JPG](https://commons.wikimedia.org/wiki/File:Excrementory_Grindfuckers_SN2007_01.JPG) | [CC BY-SA 3.0](http://creativecommons.org/licenses/by-sa/3.0/) | Cecil | Ja |
| 2025 | Frog Leap | Foto (P18) | [Hannah Boulton Leo Moracchioli.jpg](https://commons.wikimedia.org/wiki/File:Hannah_Boulton_Leo_Moracchioli.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Rémih | Ja |
| 2025 | Frozen Crown | Foto (P18) | [Frozen Crown (1) (54310650398).jpg](https://commons.wikimedia.org/wiki/File:Frozen_Crown_(1)_(54310650398).jpg) | Public domain | Dario De Marco | Nein/Prüfen |
| 2025 | Gloryhammer | Foto (P18) | [20160806 Wacken Wacken Open Air Gloryhammer 0136.jpg](https://commons.wikimedia.org/wiki/File:20160806_Wacken_Wacken_Open_Air_Gloryhammer_0136.jpg) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) | © Markus Felix / PushingPixels (contact me) | Ja |
| 2025 | Grand Magus | Foto (P18) | [Grand Magus – Headbangers Open Air 2014 01.jpg](https://commons.wikimedia.org/wiki/File:Grand_Magus_%E2%80%93_Headbangers_Open_Air_2014_01.jpg) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) | Frank Schwichtenberg | Ja |
| 2025 | Green Lung | Foto (P18) | [Green Lung - Reload Festival 2024 26.jpg](https://commons.wikimedia.org/wiki/File:Green_Lung_-_Reload_Festival_2024_26.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Frank Schwichtenberg | Ja |
| 2025 | Green Lung | Foto (P18) | [Green Lung Rockharz 2025 17.jpg](https://commons.wikimedia.org/wiki/File:Green_Lung_Rockharz_2025_17.jpg) | Attribution | S. Bollmann@S._Bollmann | Prüfen |
| 2025 | Harpyie | Foto (P18) | [Harpyie - Wacken Open Air 2015-3065.jpg](https://commons.wikimedia.org/wiki/File:Harpyie_-_Wacken_Open_Air_2015-3065.jpg) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) | Andreas Lawen, Fotandi | Ja |
| 2025 | Heaven Shall Burn | Foto (P18) | [Heaven Shall Burn - 2017217160947 2017-08-05 Wacken - S](https://commons.wikimedia.org/wiki/File:Heaven_Shall_Burn_-_2017217160947_2017-08-05_Wacken_-_Sven_-_1D_X_MK_II_-_1025_-_AK8I1653.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Sven Mandel | Ja |
| 2025 | Heaven Shall Burn | Foto (P18) | [Heaven Shall Burn 2012 RdelS 027.jpg](https://commons.wikimedia.org/wiki/File:Heaven_Shall_Burn_2012_RdelS_027.jpg) | [FAL](http://artlibre.org/licence/lal/en) | Stefan Krause, Germany | Ja |
| 2025 | In Extremo | Foto (P18) | [In Extremo - Hammaburg Fest 2018 01.jpg](https://commons.wikimedia.org/wiki/File:In_Extremo_-_Hammaburg_Fest_2018_01.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Frank Schwichtenberg | Ja |
| 2025 | Insomnium | Foto (P18) | [Insomnium John Smith 2019 (5).jpg](https://commons.wikimedia.org/wiki/File:Insomnium_John_Smith_2019_(5).jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | WanderingTrad | Ja |
| 2025 | Insomnium | Logo (P154) | [Insomnium logo.svg](https://commons.wikimedia.org/wiki/File:Insomnium_logo.svg) | Public domain | ™/®Insomnium | Nein/Prüfen |
| 2025 | J.B.O. | Foto (P18) | [Jbo-esf-2005.jpg](https://commons.wikimedia.org/wiki/File:Jbo-esf-2005.jpg) | Public domain | Thenktor on de.wikipedia.org | Nein/Prüfen |
| 2025 | King Diamond | Foto (P18) | [King Diamond live 2006 Moscow 02.jpg](https://commons.wikimedia.org/wiki/File:King_Diamond_live_2006_Moscow_02.jpg) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) | Андрей Плугин | Ja |
| 2025 | Memoriam | Foto (P18) | [Memoriam - Wacken Open Air 2017 03.jpg](https://commons.wikimedia.org/wiki/File:Memoriam_-_Wacken_Open_Air_2017_03.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Frank Schwichtenberg | Ja |
| 2025 | Mono Inc. | Foto (P18) | [Mono Inc. - Dark End Festival - 29.04.2012.jpg](https://commons.wikimedia.org/wiki/File:Mono_Inc._-_Dark_End_Festival_-_29.04.2012.jpg) | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0) | Exoport | Ja |
| 2025 | Mr. Hurley & die Pulveraffen | Foto (P18) | [20150829 Wuppertal Feuertal Mr Hurley und die Pulveraff](https://commons.wikimedia.org/wiki/File:20150829_Wuppertal_Feuertal_Mr_Hurley_und_die_Pulveraffen_0247.jpg) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) | © Markus Felix (talk to me) | Ja |
| 2025 | Nachtblut | Foto (P18) | [20170706 Ballenstedt RockHarz Nachtblut 0075 Nachtblut.](https://commons.wikimedia.org/wiki/File:20170706_Ballenstedt_RockHarz_Nachtblut_0075_Nachtblut.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | © Markus Felix / PushingPixels (contact me) | Ja |
| 2025 | Overkill | Foto (P18) | [Overkill, Summer Dying Loud 2024 24.jpg](https://commons.wikimedia.org/wiki/File:Overkill,_Summer_Dying_Loud_2024_24.jpg) | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0) | Wojciech Pędzich | Ja |
| 2025 | Overkill | Logo (P154) | [Overkill logo.svg](https://commons.wikimedia.org/wiki/File:Overkill_logo.svg) | Public domain | Overkill | Nein/Prüfen |
| 2025 | Powerwolf | Foto (P18) | [Powerwolf à Colmar en 2018.jpg](https://commons.wikimedia.org/wiki/File:Powerwolf_%C3%A0_Colmar_en_2018.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Tilly antoine | Ja |
| 2025 | Powerwolf | Logo (P154) | [Powerwolf wordmark.svg](https://commons.wikimedia.org/wiki/File:Powerwolf_wordmark.svg) | Public domain | Powerwolf / MisterHorsus / Szegewar | Nein/Prüfen |
| 2025 | Powerwolf | Logo (P154) | [Powerwolf Christogram.svg](https://commons.wikimedia.org/wiki/File:Powerwolf_Christogram.svg) | Public domain | Powerwolf / MisterHorsus / Szegewar | Nein/Prüfen |
| 2025 | Primal Fear | Foto (P18) | [Primal Fear Rockharz 2018 33 (cropped).jpg](https://commons.wikimedia.org/wiki/File:Primal_Fear_Rockharz_2018_33_(cropped).jpg) | Attribution | S. Bollmann | Prüfen |
| 2025 | Pro-Pain | Foto (P18) | [Pro-Pain - 2018193191156 2018-07-12 G.O.N.D - 1D X MK I](https://commons.wikimedia.org/wiki/File:Pro-Pain_-_2018193191156_2018-07-12_G.O.N.D_-_1D_X_MK_II_-_1053_-_AK8I7849.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Sven Mandel | Ja |
| 2025 | Rhapsody of Fire | Foto (P18) | [Rhapsody Buenos Aires 2010.JPG](https://commons.wikimedia.org/wiki/File:Rhapsody_Buenos_Aires_2010.JPG) | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0) | G f - X for www.zonametal.com.ar | Ja |
| 2025 | Saxon | Foto (P18) | [Saxon.jpg](https://commons.wikimedia.org/wiki/File:Saxon.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Birgit Fostervold | Ja |
| 2025 | Sodom | Foto (P18) | [Sodom Rockharz 2018 19.jpg](https://commons.wikimedia.org/wiki/File:Sodom_Rockharz_2018_19.jpg) | Attribution | S. Bollmann | Prüfen |
| 2025 | Solstafir | Foto (P18) | [20140607 Gelsenkirchen RockHard 0091.jpg](https://commons.wikimedia.org/wiki/File:20140607_Gelsenkirchen_RockHard_0091.jpg) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) | © Markus Felix (talk to me) | Ja |
| 2025 | Solstafir | Foto (P18) | [Hellfest2018Solstafir 01.jpg](https://commons.wikimedia.org/wiki/File:Hellfest2018Solstafir_01.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Selbymay | Ja |
| 2025 | Soulfly | Foto (P18) | [Soulfly @ 70000 tons of metal 2015 14.jpg](https://commons.wikimedia.org/wiki/File:Soulfly_@_70000_tons_of_metal_2015_14.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Grywnn | Ja |
| 2025 | Soulfly | Logo (P154) | [Soulfly.svg](https://commons.wikimedia.org/wiki/File:Soulfly.svg) | Public domain | Unknown authorUnknown author | Nein/Prüfen |
| 2025 | The Gems | Foto (P18) | [The Gems - Reload Festival 2024 02.jpg](https://commons.wikimedia.org/wiki/File:The_Gems_-_Reload_Festival_2024_02.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Frank Schwichtenberg | Ja |
| 2025 | The New Roses | Foto (P18) | [The New Roses - Reload Festival 2017 01.jpg](https://commons.wikimedia.org/wiki/File:The_New_Roses_-_Reload_Festival_2017_01.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Frank Schwichtenberg | Ja |
| 2025 | Týr | Foto (P18) | [Tyr in Hamburg 0224.JPG](https://commons.wikimedia.org/wiki/File:Tyr_in_Hamburg_0224.JPG) | [CC BY-SA 3.0](http://creativecommons.org/licenses/by-sa/3.0/) | Arne List | Ja |
| 2025 | Týr | Logo (P154) | [Tyr-logo.svg](https://commons.wikimedia.org/wiki/File:Tyr-logo.svg) | Public domain | fabian159753 | Nein/Prüfen |
| 2025 | Vader | Foto (P18) | [Vader 2011 in Rostock.jpg](https://commons.wikimedia.org/wiki/File:Vader_2011_in_Rostock.jpg) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) | Jonas Rogowski | Ja |
| 2025 | Versengold | Foto (P18) | [VERSENGOLD-1.jpg](https://commons.wikimedia.org/wiki/File:VERSENGOLD-1.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | K. MENNENGA | Ja |
| 2025 | Visions of Atlantis | Foto (P18) | [Vision of Atlantis - Wacken Open Air 2018-0485.jpg](https://commons.wikimedia.org/wiki/File:Vision_of_Atlantis_-_Wacken_Open_Air_2018-0485.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Andreas Lawen, Fotandi | Ja |
| 2025 | Visions of Atlantis | Logo (P154) | [Visions of Atlantis.jpg](https://commons.wikimedia.org/wiki/File:Visions_of_Atlantis.jpg) | [CC BY-SA 3.0](http://creativecommons.org/licenses/by-sa/3.0/) | Visions of Atlantis | Ja |
| 2026 | Agnostic Front | Foto (P18) | [Agnostic Front – Reload Festival 2016 03.jpg](https://commons.wikimedia.org/wiki/File:Agnostic_Front_%E2%80%93_Reload_Festival_2016_03.jpg) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) | Frank Schwichtenberg | Ja |
| 2026 | Agnostic Front | Foto (P18) | [Agnostic Front Metal Frenzy 2024 20.jpg](https://commons.wikimedia.org/wiki/File:Agnostic_Front_Metal_Frenzy_2024_20.jpg) | Attribution | S. Bollmann | Prüfen |
| 2026 | Airbourne | Foto (P18) | [Airbourne - 2017155171702 2017-06-04 Rock am Ring - Sve](https://commons.wikimedia.org/wiki/File:Airbourne_-_2017155171702_2017-06-04_Rock_am_Ring_-_Sven_-_1D_X_II_-_0662_-_AK8I9956.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Sven Mandel | Ja |
| 2026 | Airbourne | Logo (P154) | [Airbourne - Logo.svg](https://commons.wikimedia.org/wiki/File:Airbourne_-_Logo.svg) | Public domain | Roadrunner Records/Airbourne | Nein/Prüfen |
| 2026 | Alice Cooper | Foto (P18) | [Alice Cooper 2011.jpg](https://commons.wikimedia.org/wiki/File:Alice_Cooper_2011.jpg) | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0) | Ross Halfin | Ja |
| 2026 | Alice Cooper | Foto (P18) | [Alice Cooper-6443.jpg](https://commons.wikimedia.org/wiki/File:Alice_Cooper-6443.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Harald Krichel | Ja |
| 2026 | Alice Cooper | Foto (P18) | [Alice Cooper performing in San Antonio, Texas 2015.jpg](https://commons.wikimedia.org/wiki/File:Alice_Cooper_performing_in_San_Antonio,_Texas_2015.jpg) | [CC BY 2.0](https://creativecommons.org/licenses/by/2.0) | Ralph Arvesen | Ja |
| 2026 | Annisokay | Foto (P18) | [Annisokay.jpg](https://commons.wikimedia.org/wiki/File:Annisokay.jpg) | [CC BY-SA 3.0 de](https://creativecommons.org/licenses/by-sa/3.0/de/deed.en) | Annisokay | Ja |
| 2026 | Artillery | Foto (P18) | [Metalmania 2008 Artillery 01.jpg](https://commons.wikimedia.org/wiki/File:Metalmania_2008_Artillery_01.jpg) | [CC BY-SA 2.5](https://creativecommons.org/licenses/by-sa/2.5) | commons: Lilly_M pl.wiki: Lilly_M real name: Małgorzata Miłaszewska | Ja |
| 2026 | Artillery | Foto (P18) | [Artillery Rockharz 2026 14.jpg](https://commons.wikimedia.org/wiki/File:Artillery_Rockharz_2026_14.jpg) | Attribution | S. Bollmann@S._Bollmann | Prüfen |
| 2026 | Avatar | Foto (P18) | [Avatar – Wacken Open Air 2015 02.jpg](https://commons.wikimedia.org/wiki/File:Avatar_%E2%80%93_Wacken_Open_Air_2015_02.jpg) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) | Frank Schwichtenberg | Ja |
| 2026 | Avatar | Foto (P18) | [Avatar - Rock am Ring 2018-5867.jpg](https://commons.wikimedia.org/wiki/File:Avatar_-_Rock_am_Ring_2018-5867.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Andreas Lawen, Fotandi | Ja |
| 2026 | Avatar | Logo (P154) | [Avatar (Swedish band) logo.png](https://commons.wikimedia.org/wiki/File:Avatar_(Swedish_band)_logo.png) | Public domain | Avatar (Swedish Band) | Nein/Prüfen |
| 2026 | Betontod | Foto (P18) | [Betontod Rockharz 2026 24.jpg](https://commons.wikimedia.org/wiki/File:Betontod_Rockharz_2026_24.jpg) | Attribution | S. Bollmann@S._Bollmann | Prüfen |
| 2026 | Biohazard | Foto (P18) | [Biohazard-band.jpg](https://commons.wikimedia.org/wiki/File:Biohazard-band.jpg) | [CC BY 2.0](https://creativecommons.org/licenses/by/2.0) | Hunter Desportes | Ja |
| 2026 | Black Label Society | Foto (P18) | [Black Label Society – Tons of Rock 2026-1.jpg](https://commons.wikimedia.org/wiki/File:Black_Label_Society_%E2%80%93_Tons_of_Rock_2026-1.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Birgit Fostervold | Ja |
| 2026 | Crypta | Foto (P18) | [Crypta - Wacken Open Air 2022 30.jpg](https://commons.wikimedia.org/wiki/File:Crypta_-_Wacken_Open_Air_2022_30.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Frank Schwichtenberg | Ja |
| 2026 | Cypecore | Foto (P18) | [Cypecore - Hafen Rock 2017 01.jpg](https://commons.wikimedia.org/wiki/File:Cypecore_-_Hafen_Rock_2017_01.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Frank Schwichtenberg | Ja |
| 2026 | Danko Jones | Foto (P18) | [Danko Jones-02.jpg](https://commons.wikimedia.org/wiki/File:Danko_Jones-02.jpg) | [CC BY 2.0](https://creativecommons.org/licenses/by/2.0) | https://www.flickr.com/photos/alterna2/ Alterna2 | Ja |
| 2026 | Danko Jones | Foto (P18) | [Danko Jones - Rock am Ring 2022-5604.jpg](https://commons.wikimedia.org/wiki/File:Danko_Jones_-_Rock_am_Ring_2022-5604.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Foto: Andreas Lawen, Fotandi | Ja |
| 2026 | Danko Jones | Foto (P18) | [58 - Danko Jones - X 20220412 Copyright Daniel Berbig.j](https://commons.wikimedia.org/wiki/File:58_-_Danko_Jones_-_X_20220412_Copyright_Daniel_Berbig.jpg) | Attribution | Daniel Berbig | Prüfen |
| 2026 | Decapitated | Foto (P18) | [Hellfest2017Decapitated 03.jpg](https://commons.wikimedia.org/wiki/File:Hellfest2017Decapitated_03.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Selbymay | Ja |
| 2026 | Die Apokalyptischen Reiter | Foto (P18) | [Die Apokalyptischen Reiter - Hammaburg Fest 2018 02.jpg](https://commons.wikimedia.org/wiki/File:Die_Apokalyptischen_Reiter_-_Hammaburg_Fest_2018_02.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Frank Schwichtenberg | Ja |
| 2026 | Dogma | Foto (P18) | [Dogma Rockharz 2026 32.jpg](https://commons.wikimedia.org/wiki/File:Dogma_Rockharz_2026_32.jpg) | Attribution | S. Bollmann@S._Bollmann | Prüfen |
| 2026 | Dominum | Foto (P18) | [Dominum Rockharz 2024 15.jpg](https://commons.wikimedia.org/wiki/File:Dominum_Rockharz_2024_15.jpg) | Attribution | S. Bollmann | Prüfen |
| 2026 | Doro | Foto (P18) | [Doro Helmond2006.jpg](https://commons.wikimedia.org/wiki/File:Doro_Helmond2006.jpg) | [CC BY-SA 3.0](http://creativecommons.org/licenses/by-sa/3.0/) | User:Yoshi | Ja |
| 2026 | Doro | Foto (P18) | [Doro Pesch – Wacken Open Air 2014 04.jpg](https://commons.wikimedia.org/wiki/File:Doro_Pesch_%E2%80%93_Wacken_Open_Air_2014_04.jpg) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) | P. Schwichtenberg | Ja |
| 2026 | Drone | Foto (P18) | [Hexentanz2015 drone wp.png](https://commons.wikimedia.org/wiki/File:Hexentanz2015_drone_wp.png) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Exoport | Ja |
| 2026 | Emperor | Foto (P18) | [Emperor at Midgardsblot 2024.jpg](https://commons.wikimedia.org/wiki/File:Emperor_at_Midgardsblot_2024.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Birgit Fostervold | Ja |
| 2026 | Ensiferum | Foto (P18) | [Ensiferum Rockharz 2026 17.jpg](https://commons.wikimedia.org/wiki/File:Ensiferum_Rockharz_2026_17.jpg) | Attribution | S. Bollmann@S._Bollmann | Prüfen |
| 2026 | Feuerschwanz | Foto (P18) | [2024 Wacken Open Air - Feuerschwanz 01 (cropped).jpg](https://commons.wikimedia.org/wiki/File:2024_Wacken_Open_Air_-_Feuerschwanz_01_(cropped).jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Frank Schwichtenberg | Ja |
| 2026 | Fiddler's Green | Foto (P18) | [Fiddler's Green - Reload Festival 2024 10.jpg](https://commons.wikimedia.org/wiki/File:Fiddler%27s_Green_-_Reload_Festival_2024_10.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Frank Schwichtenberg | Ja |
| 2026 | Final Cry | Logo (P154) | [Final Cry Logo.png](https://commons.wikimedia.org/wiki/File:Final_Cry_Logo.png) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Samhl | Ja |
| 2026 | Finntroll | Foto (P18) | [Finntroll.jpg](https://commons.wikimedia.org/wiki/File:Finntroll.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Birgit Fostervold | Ja |
| 2026 | Gothminister | Foto (P18) | [Gothminister Nocturnal Culture Night 13 2018 20.jpg](https://commons.wikimedia.org/wiki/File:Gothminister_Nocturnal_Culture_Night_13_2018_20.jpg) | Attribution | S. Bollmann | Prüfen |
| 2026 | Hagane | Foto (P18) | [HAGANE at EPICFEST2026 Denmark 1.jpg](https://commons.wikimedia.org/wiki/File:HAGANE_at_EPICFEST2026_Denmark_1.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Misa Tsuzaki / 津崎 光咲 | Ja |
| 2026 | Haggefugg | Foto (P18) | [Haggefugg TawH 2022.jpg](https://commons.wikimedia.org/wiki/File:Haggefugg_TawH_2022.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Biosera | Ja |
| 2026 | Haggefugg | Logo (P154) | [Haggefugg Logo.jpg](https://commons.wikimedia.org/wiki/File:Haggefugg_Logo.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Biosera | Ja |
| 2026 | Harakiri For The Sky | Foto (P18) | [Harakiri for the Sky Full Force 2019 23.jpg](https://commons.wikimedia.org/wiki/File:Harakiri_for_the_Sky_Full_Force_2019_23.jpg) | Attribution | S. Bollmann | Prüfen |
| 2026 | Heavysaurus | Foto (P18) | [Heavysaurus - Reload Festival 2024 21.jpg](https://commons.wikimedia.org/wiki/File:Heavysaurus_-_Reload_Festival_2024_21.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Frank Schwichtenberg | Ja |
| 2026 | Helloween | Foto (P18) | [Helloween Rockharz 2026 35.jpg](https://commons.wikimedia.org/wiki/File:Helloween_Rockharz_2026_35.jpg) | Attribution | S. Bollmann@S._Bollmann | Prüfen |
| 2026 | Hiraes | Foto (P18) | [Hiraes Metal Frenzy 2022 25.jpg](https://commons.wikimedia.org/wiki/File:Hiraes_Metal_Frenzy_2022_25.jpg) | Attribution | S. Bollmann | Prüfen |
| 2026 | Hämatom | Foto (P18) | [Hämatom Rockharz 2016 28.jpg](https://commons.wikimedia.org/wiki/File:H%C3%A4matom_Rockharz_2016_28.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | S. Bollmann | Ja |
| 2026 | Knorkator | Foto (P18) | [Pressefoto knorkator 2011.jpg](https://commons.wikimedia.org/wiki/File:Pressefoto_knorkator_2011.jpg) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) | Sandra Wildemann | Ja |
| 2026 | Knorkator | Logo (P154) | [Knorkator Logo.svg](https://commons.wikimedia.org/wiki/File:Knorkator_Logo.svg) | Public domain | Knorkator | Nein/Prüfen |
| 2026 | Kreator | Foto (P18) | [2018 RiP - Kreator - by 2eight - 8SC9101.jpg](https://commons.wikimedia.org/wiki/File:2018_RiP_-_Kreator_-_by_2eight_-_8SC9101.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Stefan Brending (2eight) | Ja |
| 2026 | Majestica | Foto (P18) | [Reinxeed.JPG](https://commons.wikimedia.org/wiki/File:Reinxeed.JPG) | Public domain | Vandroy01 | Nein/Prüfen |
| 2026 | Motorjesus | Foto (P18) | [Motorjesus – Hamburg Metal Dayz 2014 02.jpg](https://commons.wikimedia.org/wiki/File:Motorjesus_%E2%80%93_Hamburg_Metal_Dayz_2014_02.jpg) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) | Frank Schwichtenberg | Ja |
| 2026 | Necrotted | Foto (P18) | [Necrotted Rockharz 2026 23.jpg](https://commons.wikimedia.org/wiki/File:Necrotted_Rockharz_2026_23.jpg) | Attribution | S. Bollmann@S._Bollmann | Prüfen |
| 2026 | P.O.D. | Foto (P18) | [POD2ByPhilKonstantin.jpg](https://commons.wikimedia.org/wiki/File:POD2ByPhilKonstantin.jpg) | Public domain | Phil Konstantin | Nein/Prüfen |
| 2026 | Paradise Lost | Foto (P18) | [Paradise Lost - Reload Festival 2024 11.jpg](https://commons.wikimedia.org/wiki/File:Paradise_Lost_-_Reload_Festival_2024_11.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Frank Schwichtenberg | Ja |
| 2026 | Paradise Lost | Logo (P154) | [Paradise-lost-logo.svg](https://commons.wikimedia.org/wiki/File:Paradise-lost-logo.svg) | Public domain | paradise lost | Nein/Prüfen |
| 2026 | Rauhbein | Foto (P18) | [Rauhbein Wave-Gotik-Treffen 2023 10.jpg](https://commons.wikimedia.org/wiki/File:Rauhbein_Wave-Gotik-Treffen_2023_10.jpg) | Attribution | S. Bollmann | Prüfen |
| 2026 | Soen | Foto (P18) | [Soen in Oslo 2026 -02.jpg](https://commons.wikimedia.org/wiki/File:Soen_in_Oslo_2026_-02.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Birgit Fostervold | Ja |
| 2026 | Soulbound | Foto (P18) | [Soulbound Rockharz 2026 19.jpg](https://commons.wikimedia.org/wiki/File:Soulbound_Rockharz_2026_19.jpg) | Attribution | S. Bollmann@S._Bollmann | Prüfen |
| 2026 | Stahlmann | Foto (P18) | [Stahlmann Rockharz 2026 15.jpg](https://commons.wikimedia.org/wiki/File:Stahlmann_Rockharz_2026_15.jpg) | Attribution | S. Bollmann@S._Bollmann | Prüfen |
| 2026 | Steve 'N' Seagulls | Foto (P18) | [Steve N´Seagulls - Wacken Open Air 2015-2952.jpg](https://commons.wikimedia.org/wiki/File:Steve_N%C2%B4Seagulls_-_Wacken_Open_Air_2015-2952.jpg) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) | Andreas Lawen, Fotandi | Ja |
| 2026 | Subway To Sally | Foto (P18) | [Subway to Sally Metal Frenzy 2024 28.jpg](https://commons.wikimedia.org/wiki/File:Subway_to_Sally_Metal_Frenzy_2024_28.jpg) | Attribution | S. Bollmann | Prüfen |
| 2026 | Tailgunner | Foto (P18) | [Tailgunner.band.jpg](https://commons.wikimedia.org/wiki/File:Tailgunner.band.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Metal121 | Ja |
| 2026 | The Haunted | Foto (P18) | [The Haunted Rockharz 2026 20.jpg](https://commons.wikimedia.org/wiki/File:The_Haunted_Rockharz_2026_20.jpg) | Attribution | S. Bollmann@S._Bollmann | Prüfen |
| 2026 | Walls Of Jericho | Foto (P18) | [Walls of Jericho - Reload Festival 2024 03.jpg](https://commons.wikimedia.org/wiki/File:Walls_of_Jericho_-_Reload_Festival_2024_03.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Frank Schwichtenberg | Ja |
| 2026 | Warmen | Foto (P18) | [Warmen Rockharz 2026 25.jpg](https://commons.wikimedia.org/wiki/File:Warmen_Rockharz_2026_25.jpg) | Attribution | S. Bollmann@S._Bollmann | Prüfen |
| 2027 | Accept | Foto (P18) | [Accept - Elbriot 2022 52.jpg](https://commons.wikimedia.org/wiki/File:Accept_-_Elbriot_2022_52.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Frank Schwichtenberg | Ja |
| 2027 | Accept | Logo (P154) | [Accept logo.svg](https://commons.wikimedia.org/wiki/File:Accept_logo.svg) | Public domain | Steven Caldwell | Nein/Prüfen |
| 2027 | Alestorm | Foto (P18) | [Alestorm Landscape 2017.jpg](https://commons.wikimedia.org/wiki/File:Alestorm_Landscape_2017.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Elliot Vernon | Ja |
| 2027 | Alestorm | Logo (P154) | [Alestorm Logo 2011.png](https://commons.wikimedia.org/wiki/File:Alestorm_Logo_2011.png) | Public domain | Alestorm / MisterHorsus (Vector) | Nein/Prüfen |
| 2027 | All For Metal | Foto (P18) | [All For Metal Rockharz 2023 59.jpg](https://commons.wikimedia.org/wiki/File:All_For_Metal_Rockharz_2023_59.jpg) | Attribution | S. Bollmann | Prüfen |
| 2027 | Amon Amarth | Foto (P18) | [Amon Amarth - Tuska 2011 - 10.JPG](https://commons.wikimedia.org/wiki/File:Amon_Amarth_-_Tuska_2011_-_10.JPG) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) | Cecil | Ja |
| 2027 | Amon Amarth | Logo (P154) | [Amonamarth logo.svg](https://commons.wikimedia.org/wiki/File:Amonamarth_logo.svg) | Public domain | Amon Amarth | Nein/Prüfen |
| 2027 | Angelus Apatrida | Foto (P18) | [AngelusApatridaColiseum.jpg](https://commons.wikimedia.org/wiki/File:AngelusApatridaColiseum.jpg) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) | Sandra Romero | Ja |
| 2027 | Arch Enemy | Foto (P18) | [Arch Enemy - Elbriot 2018 05.jpg](https://commons.wikimedia.org/wiki/File:Arch_Enemy_-_Elbriot_2018_05.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Frank Schwichtenberg | Ja |
| 2027 | Beast In Black | Foto (P18) | [Beast in Black Rockharz 2022 47.jpg](https://commons.wikimedia.org/wiki/File:Beast_in_Black_Rockharz_2022_47.jpg) | Attribution | S. Bollmann | Prüfen |
| 2027 | Bruce Dickinson | Foto (P18) | [Bruce Dickinson – Iron Maiden – Tons of Rock 2026 05.jp](https://commons.wikimedia.org/wiki/File:Bruce_Dickinson_%E2%80%93_Iron_Maiden_%E2%80%93_Tons_of_Rock_2026_05.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Birgit Fostervold | Ja |
| 2027 | Bruce Dickinson | Foto (P18) | [Bruce dickinson discovery.jpg](https://commons.wikimedia.org/wiki/File:Bruce_dickinson_discovery.jpg) | Public domain | United States Air Force | Nein/Prüfen |
| 2027 | Burning Witches | Foto (P18) | [Burning Witches Rockharz 2019 25.jpg](https://commons.wikimedia.org/wiki/File:Burning_Witches_Rockharz_2019_25.jpg) | Attribution | S. Bollmann | Prüfen |
| 2027 | Coppelius | Foto (P18) | [Coppelius Metal Frenzy 2026 10.jpg](https://commons.wikimedia.org/wiki/File:Coppelius_Metal_Frenzy_2026_10.jpg) | Attribution | S. Bollmann@S._Bollmann | Prüfen |
| 2027 | Dartagnan | Foto (P18) | [D’Artagnan - Wacken Winter Nights 2017 03.jpg](https://commons.wikimedia.org/wiki/File:D%E2%80%99Artagnan_-_Wacken_Winter_Nights_2017_03.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Frank Schwichtenberg | Ja |
| 2027 | Dropkick Murphys | Foto (P18) | [Dropkick Murphys, Leeds Festival 2005 (2).jpg](https://commons.wikimedia.org/wiki/File:Dropkick_Murphys,_Leeds_Festival_2005_(2).jpg) | [CC BY-SA 2.5](https://creativecommons.org/licenses/by-sa/2.5) | User:Responsible? | Ja |
| 2027 | Dust Bolt | Foto (P18) | [Dust Bolt Rockharz 2016 17.jpg](https://commons.wikimedia.org/wiki/File:Dust_Bolt_Rockharz_2016_17.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | S. Bollmann | Ja |
| 2027 | Dust Bolt | Logo (P154) | [Dust Bolt Logo.png](https://commons.wikimedia.org/wiki/File:Dust_Bolt_Logo.png) | Public domain | Dust Bolt | Nein/Prüfen |
| 2027 | Eisbrecher | Foto (P18) | [Eisbrecher Rockharz 2018 25.jpg](https://commons.wikimedia.org/wiki/File:Eisbrecher_Rockharz_2018_25.jpg) | Attribution | S. Bollmann | Prüfen |
| 2027 | Eluveitie | Foto (P18) | [Eluveitie, 3-Majówka 2023, 056.jpg](https://commons.wikimedia.org/wiki/File:Eluveitie,_3-Maj%C3%B3wka_2023,_056.jpg) | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0) | Wojciech Pędzich | Ja |
| 2027 | Elvenking | Foto (P18) | [Elvenking Rockharz 2015 14.jpg](https://commons.wikimedia.org/wiki/File:Elvenking_Rockharz_2015_14.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | S. Bollmann | Ja |
| 2027 | Emil Bulls | Foto (P18) | [Emil Bulls – Reload Festival 2016 03.jpg](https://commons.wikimedia.org/wiki/File:Emil_Bulls_%E2%80%93_Reload_Festival_2016_03.jpg) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) | Frank Schwichtenberg | Ja |
| 2027 | Equilibrium | Foto (P18) | [Hellfest2017Equilibrium 01.jpg](https://commons.wikimedia.org/wiki/File:Hellfest2017Equilibrium_01.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Selbymay | Ja |
| 2027 | Equilibrium | Logo (P154) | [Equilibrium Band Logo 2014 - 1.png](https://commons.wikimedia.org/wiki/File:Equilibrium_Band_Logo_2014_-_1.png) | Public domain | Unknown authorUnknown author | Nein/Prüfen |
| 2027 | Fear Factory | Foto (P18) | [Fear Factory - Elbriot 2016 02 (cropped).jpg](https://commons.wikimedia.org/wiki/File:Fear_Factory_-_Elbriot_2016_02_(cropped).jpg) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) | Frank Schwichtenberg | Ja |
| 2027 | Grave Digger | Foto (P18) | [Grave Diggger - Hamburg Metal Dayz 2017 01 (cropped).jp](https://commons.wikimedia.org/wiki/File:Grave_Diggger_-_Hamburg_Metal_Dayz_2017_01_(cropped).jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Frank Schwichtenberg | Ja |
| 2027 | Gutalax | Foto (P18) | [Gutalax - Reload Festival 2024 23.jpg](https://commons.wikimedia.org/wiki/File:Gutalax_-_Reload_Festival_2024_23.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Frank Schwichtenberg | Ja |
| 2027 | Gwar | Foto (P18) | [GWAR live in Toronto, 2008.jpg](https://commons.wikimedia.org/wiki/File:GWAR_live_in_Toronto,_2008.jpg) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) | Mark Coatsworth | Ja |
| 2027 | Gwar | Foto (P18) | [Gwar (5816407203).jpg](https://commons.wikimedia.org/wiki/File:Gwar_(5816407203).jpg) | [CC BY-SA 2.0](https://creativecommons.org/licenses/by-sa/2.0) | Staffan Vilcans | Ja |
| 2027 | H-Blockx | Foto (P18) | [H-Blockx beim Open Flair 2015 (01 by Maria Horbach).jpg](https://commons.wikimedia.org/wiki/File:H-Blockx_beim_Open_Flair_2015_(01_by_Maria_Horbach).jpg) | [CC BY-SA 3.0 de](https://creativecommons.org/licenses/by-sa/3.0/de/deed.en) | Maria Horbach | Ja |
| 2027 | Jinjer | Foto (P18) | [Jinjermain.jpg](https://commons.wikimedia.org/wiki/File:Jinjermain.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Vova Disorder | Ja |
| 2027 | Korpiklaani | Foto (P18) | [Korpiklaani - Rakuunarock 2013.jpg](https://commons.wikimedia.org/wiki/File:Korpiklaani_-_Rakuunarock_2013.jpg) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) | Tuomas Vitikainen | Ja |
| 2027 | Lord Of The Lost | Foto (P18) | [Lord of the Lost - 2018244222637 2018-09-01 Black Castl](https://commons.wikimedia.org/wiki/File:Lord_of_the_Lost_-_2018244222637_2018-09-01_Black_Castle_Festival_-_1D_X_MK_II_-_1498_-_B70I3534.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Sven Mandel | Ja |
| 2027 | Lord Of The Lost | Foto (P18) | [Unser Lied für Liverpool - Sendung-8125.jpg](https://commons.wikimedia.org/wiki/File:Unser_Lied_f%C3%BCr_Liverpool_-_Sendung-8125.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Raimond Spekking | Ja |
| 2027 | Marduk | Foto (P18) | [Hellfest2017Marduk 03.jpg](https://commons.wikimedia.org/wiki/File:Hellfest2017Marduk_03.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Selbymay | Ja |
| 2027 | Marduk | Logo (P154) | [MardukLogo.png](https://commons.wikimedia.org/wiki/File:MardukLogo.png) | Public domain | Unknown authorUnknown author | Nein/Prüfen |
| 2027 | Metal Church | Foto (P18) | [Metal Church- Wacken Open Air 2016-AL3427.jpg](https://commons.wikimedia.org/wiki/File:Metal_Church-_Wacken_Open_Air_2016-AL3427.jpg) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) | Andreas Lawen, Fotandi | Ja |
| 2027 | Myrath | Foto (P18) | [Myrath en Madrid.jpg](https://commons.wikimedia.org/wiki/File:Myrath_en_Madrid.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Rubén G. Herrera | Ja |
| 2027 | Neaera | Foto (P18) | [Neaera RockTheLake2007 08.JPG](https://commons.wikimedia.org/wiki/File:Neaera_RockTheLake2007_08.JPG) | [CC BY-SA 3.0](http://creativecommons.org/licenses/by-sa/3.0/) | Cecil | Ja |
| 2027 | Orbit Culture | Foto (P18) | [Sabrina Ramdoyal Photography Orbit Culture WP.jpg](https://commons.wikimedia.org/wiki/File:Sabrina_Ramdoyal_Photography_Orbit_Culture_WP.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Sabrinaramdoyal | Ja |
| 2027 | Orbit Culture | Foto (P18) | [Orbit Culture Party.San Metal Open Air 2023 13 (cropped](https://commons.wikimedia.org/wiki/File:Orbit_Culture_Party.San_Metal_Open_Air_2023_13_(cropped).jpg) | Attribution | S. Bollmann | Prüfen |
| 2027 | Orden Ogan | Foto (P18) | [Orden Ogan - Wacken Open Air 2022 09 (cropped).jpg](https://commons.wikimedia.org/wiki/File:Orden_Ogan_-_Wacken_Open_Air_2022_09_(cropped).jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Frank Schwichtenberg | Ja |
| 2027 | Orden Ogan | Foto (P18) | [Orden Ogan - Wacken Open Air 2016-AL8232.jpg](https://commons.wikimedia.org/wiki/File:Orden_Ogan_-_Wacken_Open_Air_2016-AL8232.jpg) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) | Andreas Lawen, Fotandi | Ja |
| 2027 | Orden Ogan | Logo (P154) | [Orden Ogan Logo.png](https://commons.wikimedia.org/wiki/File:Orden_Ogan_Logo.png) | Public domain | Orden Ogan | Nein/Prüfen |
| 2027 | Schattenmann | Foto (P18) | [Schattenmann - 2018244181751 2018-09-01 Black Castle Fe](https://commons.wikimedia.org/wiki/File:Schattenmann_-_2018244181751_2018-09-01_Black_Castle_Festival_-_1D_X_MK_II_-_0185_-_B70I2221.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Sven Mandel | Ja |
| 2027 | Skáld | Foto (P18) | [Skáld-band.jpg](https://commons.wikimedia.org/wiki/File:Sk%C3%A1ld-band.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Valere jelic | Ja |
| 2027 | Storm Seeker | Foto (P18) | [Storm Seeker Rockharz 2024 15 (cropped).jpg](https://commons.wikimedia.org/wiki/File:Storm_Seeker_Rockharz_2024_15_(cropped).jpg) | Attribution | S. Bollmann | Prüfen |
| 2027 | Storm Seeker | Logo (P154) | [Storm Seeker Logo.svg](https://commons.wikimedia.org/wiki/File:Storm_Seeker_Logo.svg) | Public domain | Storm Seeker | Nein/Prüfen |
| 2027 | Tankard | Foto (P18) | [Tankard With Full Force 2018 14.jpg](https://commons.wikimedia.org/wiki/File:Tankard_With_Full_Force_2018_14.jpg) | Attribution | S. Bollmann | Prüfen |
| 2027 | Tankard | Logo (P154) | [Tankard Logo.png](https://commons.wikimedia.org/wiki/File:Tankard_Logo.png) | Public domain | Tankard | Nein/Prüfen |
| 2027 | The Sisters Of Mercy | Foto (P18) | [Sisters of Mercy - 2019213001206 2019-07-31 Wacken - 01](https://commons.wikimedia.org/wiki/File:Sisters_of_Mercy_-_2019213001206_2019-07-31_Wacken_-_0165_-_5DSR2823.jpg) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Sven Mandel | Ja |
| 2027 | The Sisters Of Mercy | Logo (P154) | [Thesistersofmercy-logo.svg](https://commons.wikimedia.org/wiki/File:Thesistersofmercy-logo.svg) | Public domain | Henry Gray; The Sisters of Mercy | Nein/Prüfen |
| 2027 | Turbobier | Foto (P18) | [TURBOBIER-Presse.jpg](https://commons.wikimedia.org/wiki/File:TURBOBIER-Presse.jpg) | [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0) | Dominik Wlazny | Ja |
| 2027 | Turbobier | Logo (P154) | [TURBOBIER Logo.png](https://commons.wikimedia.org/wiki/File:TURBOBIER_Logo.png) | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0) | Catchinator | Ja |

## 4. Bands ohne Wikimedia-Commons-Kandidaten (Pressekit / Label-Quelle erforderlich, 33 Bands)

| Jahr | Band-ID | Band | Primäre Anlaufstelle (HTTPS) | Empfohlene Rechteklärung |
| :---: | --- | --- | --- | --- |
| 2025 | `band_april_art` | April Art | [Offizielle Website](https://www.aprilart.de/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2025 | `band_arctis` | Arctis | [Offizielle Website](https://arctisofficial.com/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2025 | `band_defects` | Defects | [Offizielle Website](https://www.defectsofficial.com/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2025 | `band_deliver_the_galaxy` | Deliver the Galaxy | [Offizielle Website](https://www.deliverthegalaxy.com/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2025 | `band_kupfergold` | Kupfergold | [Offizielle Website](https://www.kupfergoldband.de/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2025 | `band_mister_misery` | Mister Misery | [Offizielle Website](https://mistermisery.com/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2025 | `band_non_est_deus` | Non Est Deus | [Offizielle Website](https://noisebringer.de/index.php/de/projekte/non-est-deus) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2025 | `band_robse` | Robse | [Offizielle Website](https://www.robse-band.com/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2025 | `band_seasons_in_black` | Seasons in Black | [Offizielle Website](https://www.seasonsinblack.com/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2025 | `band_tragedy` | Tragedy | [Offizielle Website](https://www.letsmaketragedyhappen.com/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2025 | `band_velvet_rush` | Velvet Rush | [Offizielle Website](https://www.velvetrush.com/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2025 | `band_warkings` | Warkings | [Offizielle Website](https://www.warkings.rocks/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2026 | `band_die_habenichtse` | Die Habenichtse | [Offizielle Website](https://www.diehabenichtse.de/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2026 | `band_ernie_fleetenkieker` | Ernie Fleetenkieker | [Offizielle Website](https://www.krachmuckertv.de/) | Persönlichkeits-/Crew-Rechte direkt beim Rechteinhaber bzw. ROCKHARZ anfragen |
| 2026 | `band_grabenschlampen` | Grabenschlampen | ROCKHARZ / Band-Management / Label | Persönlichkeits-/Crew-Rechte direkt beim Rechteinhaber bzw. ROCKHARZ anfragen |
| 2026 | `band_mittel_alta` | Mittel Alta | [Offizielle Website](https://www.mittel-alta.de/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2026 | `band_pinhead` | Pinhead | [Offizielle Website](https://www.pinheadmusic.com/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2026 | `band_rodeo_5000` | Rodeo 5000 | ROCKHARZ / Band-Management / Label | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2026 | `band_sagenbringer` | Sagenbringer | [Offizielle Website](https://www.sagenbringer.com/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2026 | `band_saint_city_orchestra` | Saint City Orchestra | [Offizielle Website](https://www.saintcityorchestra.com/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2026 | `band_tungsten` | Tungsten | [Offizielle Website](https://tungstenofficial.net/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2027 | `band_h_ndgemeng` | Håndgemeng | [Offizielle Website](https://www.handgemeng.com/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2027 | `band_igel_vs_shark` | Igel vs. Shark | [Offizielle Website](https://www.igelvsshark.com/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2027 | `band_jayler` | Jayler | ROCKHARZ / Band-Management / Label | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2027 | `band_katerfahrt` | Katerfahrt | [Offizielle Website](https://katerfahrt.de/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2027 | `band_mixed_up_everything` | Mixed Up Everything | [Offizielle Website](https://www.mixedupeverything.com/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2027 | `band_motoerizer` | Motörizer | [Offizielle Website](https://motorizer.de/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2027 | `band_nestor` | Nestor | [Offizielle Website](https://www.nestortheband.com/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2027 | `band_our_promise` | Our Promise | [Offizielle Website](https://our-promise.com/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2027 | `band_sety_ursails` | Setyøursails | [Offizielle Website](https://set-your-sails.myshopify.com/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2027 | `band_third_class_party` | Third Class Party | [Offizielle Website](https://thirdclassparty.de/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2027 | `band_vanaheim` | Vanaheim | [Offizielle Website](https://www.vanaheim.nl/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
| 2027 | `band_vulvarine` | Vulvarine | [Offizielle Website](https://vulvarine.band/) | Pressekit / schriftliche Freigabe (Foto + Logo) |
