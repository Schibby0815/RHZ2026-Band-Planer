# Migration-Mapping 2026er Alt-IDs zu stabilen Event-IDs (Phase 01b.3)

Dieses Dokument enthält die vollständige, deterministische Mapping-Tabelle für alle **96 tatsächlichen 2026er Alt-Events** aus `rockharz2026Bands` (56 Konzerte + 40 Autogrammstunden) sowie die Dokumentation des festen Identitätsbestands (`Legacy2026IdentitySeed.kt`) und der Behandlung historischer ID-Konflikte.

---

## 1. Fester Identitätsbestand (`Legacy2026IdentitySeed.kt`)

Sämtliche 58 Künstleridentitäten und 96 Event-Zuordnungen sind im produktiven Seed `Legacy2026IdentitySeed.kt` explizit festgelegt und gegen nachträgliche Mutationen geschützt (`Collections.unmodifiableList` / `Collections.unmodifiableMap`).

- **Anzahl Künstleridentitäten:** Genau 58 (`band_heavysaurus` bis `band_ernie_fleetenkieker`)
- **Anzahl Event-Identitäten:** Genau 96 (`evt_rhz_2026_band_heavysaurus_live_1` bis `evt_rhz_2026_band_danko_jones_sig_1`)
- **Interne Quellschlüssel:** Feste Zuordnung `src_rhz_2026_<band_id>`
- **Slot-Indizes:** Durchgängig fester Index `1`

---

## 2. Historische ID-Konflikte (Alt-IDs 21 und 24)

Der historische Vergleich früherer App-Releases hat folgenden Ziel-Konflikt für Nutzerfavoriten nachgewiesen:

- **Frühere Versionen:** Alt-ID `21` = Hämatom, Alt-ID `24` = Dominum
- **Neuere 2026er Versionen:** Alt-ID `21` = Dominum (`evt_rhz_2026_band_dominum_live_1`), Alt-ID `24` = Hämatom (`evt_rhz_2026_band_haematom_live_1`)

### Behandlung bei unbekannter Herkunft (`migrateLegacyUserFavorites`):
1. **Keine automatische Zuordnung:** Alt-IDs `21` und `24` werden bei unklarer Herkunft nicht automatisch auf ein Ziel-Event gemappt.
2. **Konfliktrückgabe:** IDs `21` und `24` werden in `conflictingIds` zurückgegeben und bleiben als unmigrierte Alt-IDs erhalten.
3. **Kandidaten-Bereitstellung:** In `conflictCandidates` werden beide möglichen Ziel-Events bereitgestellt:
   - ID `"21"` -> `["evt_rhz_2026_band_dominum_live_1", "evt_rhz_2026_band_haematom_live_1"]`
   - ID `"24"` -> `["evt_rhz_2026_band_haematom_live_1", "evt_rhz_2026_band_dominum_live_1"]`
4. **Unbeeinträchtigte Migration:** Andere eindeutige Favoriten (z. B. `"1"`, `"sig_1"`) werden weiterhin gewohnt migriert.

> [!IMPORTANT]
> Der historische Versionsvergleich für App-Releases vor 2026 ist noch offen und unvollständig. Die tatsächliche SharedPreferences-Migration in Phase 02 darf erst freigegeben werden, wenn dieser Vergleich abgeschlossen ist oder nicht eindeutig belegbare Zuordnungen zur manuellen Nutzerklärung markiert werden.

---

## 3. Konzerte (56 Alt-IDs: `"1"` bis `"56"`)

| Alt-ID | Bisheriger Name | Event-Typ | Bisheriger Termin | Neue Band-ID | Neue Event-ID | Festival-ID |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `"1"` | Heavysaurus | BAND | Mittwoch, 15:30 - 16:15 | `band_heavysaurus` | `evt_rhz_2026_band_heavysaurus_live_1` | `rhz-2026` |
| `"2"` | Soulbound | BAND | Mittwoch, 16:20 - 17:05 | `band_soulbound` | `evt_rhz_2026_band_soulbound_live_1` | `rhz-2026` |
| `"3"` | Harakiri For The Sky | BAND | Mittwoch, 17:10 - 17:55 | `band_harakiri_for_the_sky` | `evt_rhz_2026_band_harakiri_for_the_sky_live_1` | `rhz-2026` |
| `"4"` | The Haunted | BAND | Mittwoch, 18:00 - 18:45 | `band_the_haunted` | `evt_rhz_2026_band_the_haunted_live_1` | `rhz-2026` |
| `"5"` | Ensiferum | BAND | Mittwoch, 18:50 - 19:40 | `band_ensiferum` | `evt_rhz_2026_band_ensiferum_live_1` | `rhz-2026` |
| `"6"` | Paradise Lost | BAND | Mittwoch, 19:45 - 20:45 | `band_paradise_lost` | `evt_rhz_2026_band_paradise_lost_live_1` | `rhz-2026` |
| `"7"` | Black Label Society | BAND | Mittwoch, 20:50 - 21:55 | `band_black_label_society` | `evt_rhz_2026_band_black_label_society_live_1` | `rhz-2026` |
| `"8"` | Helloween | BAND | Mittwoch, 22:00 - 00:00 | `band_helloween` | `evt_rhz_2026_band_helloween_live_1` | `rhz-2026` |
| `"9"` | Steve 'N' Seagulls | BAND | Donnerstag, 00:10 - 01:10 | `band_steve_n_seagulls` | `evt_rhz_2026_band_steve_n_seagulls_live_1` | `rhz-2026` |
| `"10"` | Final Cry | BAND | Donnerstag, 11:50 - 12:20 | `band_final_cry` | `evt_rhz_2026_band_final_cry_live_1` | `rhz-2026` |
| `"11"` | Die Habenichtse | BAND | Donnerstag, 12:25 - 13:00 | `band_die_habenichtse` | `evt_rhz_2026_band_die_habenichtse_live_1` | `rhz-2026` |
| `"12"` | Mittel Alta | BAND | Donnerstag, 13:05 - 13:45 | `band_mittel_alta` | `evt_rhz_2026_band_mittel_alta_live_1` | `rhz-2026` |
| `"13"` | Hagane | BAND | Donnerstag, 13:50 - 14:25 | `band_hagane` | `evt_rhz_2026_band_hagane_live_1` | `rhz-2026` |
| `"14"` | Stahlmann | BAND | Donnerstag, 14:30 - 15:10 | `band_stahlmann` | `evt_rhz_2026_band_stahlmann_live_1` | `rhz-2026` |
| `"15"` | Sagenbringer | BAND | Donnerstag, 15:15 - 16:00 | `band_sagenbringer` | `evt_rhz_2026_band_sagenbringer_live_1` | `rhz-2026` |
| `"16"` | Dogma | BAND | Donnerstag, 16:05 - 16:50 | `band_dogma` | `evt_rhz_2026_band_dogma_live_1` | `rhz-2026` |
| `"17"` | Warmen | BAND | Donnerstag, 16:55 - 17:45 | `band_warmen` | `evt_rhz_2026_band_warmen_live_1` | `rhz-2026` |
| `"18"` | Decapitated | BAND | Donnerstag, 17:50 - 18:40 | `band_decapitated` | `evt_rhz_2026_band_decapitated_live_1` | `rhz-2026` |
| `"19"` | Betontod | BAND | Donnerstag, 18:45 - 19:35 | `band_betontod` | `evt_rhz_2026_band_betontod_live_1` | `rhz-2026` |
| `"20"` | Agnostic Front | BAND | Donnerstag, 19:40 - 20:30 | `band_agnostic_front` | `evt_rhz_2026_band_agnostic_front_live_1` | `rhz-2026` |
| `"21"` | Dominum (Konflikt-ID) | BAND | Donnerstag, 20:35 - 21:35 | `band_dominum` | `evt_rhz_2026_band_dominum_live_1` | `rhz-2026` |
| `"22"` | Avatar | BAND | Donnerstag, 21:40 - 22:40 | `band_avatar` | `evt_rhz_2026_band_avatar_live_1` | `rhz-2026` |
| `"23"` | Alice Cooper | BAND | Donnerstag, 22:45 - 00:00 | `band_alice_cooper` | `evt_rhz_2026_band_alice_cooper_live_1` | `rhz-2026` |
| `"24"` | Hämatom (Konflikt-ID) | BAND | Freitag, 00:05 - 01:00 | `band_haematom` | `evt_rhz_2026_band_haematom_live_1` | `rhz-2026` |
| `"25"` | Rodeo 5000 | BAND | Freitag, 11:20 - 11:50 | `band_rodeo_5000` | `evt_rhz_2026_band_rodeo_5000_live_1` | `rhz-2026` |
| `"26"` | Haggefugg | BAND | Freitag, 11:55 - 12:25 | `band_haggefugg` | `evt_rhz_2026_band_haggefugg_live_1` | `rhz-2026` |
| `"27"` | Motorjesus | BAND | Freitag, 12:30 - 13:00 | `band_motorjesus` | `evt_rhz_2026_band_motorjesus_live_1` | `rhz-2026` |
| `"28"` | Cypecore | BAND | Freitag, 13:05 - 13:40 | `band_cypecore` | `evt_rhz_2026_band_cypecore_live_1` | `rhz-2026` |
| `"29"` | Hiraes | BAND | Freitag, 13:45 - 14:30 | `band_hiraes` | `evt_rhz_2026_band_hiraes_live_1` | `rhz-2026` |
| `"30"` | Gothminister | BAND | Freitag, 14:35 - 15:20 | `band_gothminister` | `evt_rhz_2026_band_gothminister_live_1` | `rhz-2026` |
| `"31"` | Rauhbein | BAND | Freitag, 15:25 - 16:10 | `band_rauhbein` | `evt_rhz_2026_band_rauhbein_live_1` | `rhz-2026` |
| `"32"` | Walls Of Jericho | BAND | Freitag, 16:15 - 17:00 | `band_walls_of_jericho` | `evt_rhz_2026_band_walls_of_jericho_live_1` | `rhz-2026` |
| `"33"` | Fiddler's Green | BAND | Freitag, 17:05 - 17:50 | `band_fiddler_s_green` | `evt_rhz_2026_band_fiddler_s_green_live_1` | `rhz-2026` |
| `"34"` | Die Apokalyptischen Reiter | BAND | Freitag, 17:55 - 18:40 | `band_die_apokalyptischen_reiter` | `evt_rhz_2026_band_die_apokalyptischen_reiter_live_1` | `rhz-2026` |
| `"35"` | Biohazard | BAND | Freitag, 18:45 - 19:30 | `band_biohazard` | `evt_rhz_2026_band_biohazard_live_1` | `rhz-2026` |
| `"36"` | P.O.D. | BAND | Freitag, 19:35 - 20:35 | `band_p_o_d` | `evt_rhz_2026_band_p_o_d_live_1` | `rhz-2026` |
| `"37"` | Subway To Sally | BAND | Freitag, 20:40 - 21:40 | `band_subway_to_sally` | `evt_rhz_2026_band_subway_to_sally_live_1` | `rhz-2026` |
| `"38"` | Airbourne | BAND | Freitag, 21:45 - 22:45 | `band_airbourne` | `evt_rhz_2026_band_airbourne_live_1` | `rhz-2026` |
| `"39"` | Kreator | BAND | Samstag, 22:50 - 00:20 | `band_kreator` | `evt_rhz_2026_band_kreator_live_1` | `rhz-2026` |
| `"40"` | Pinhead | BAND | Samstag, 11:20 - 11:50 | `band_pinhead` | `evt_rhz_2026_band_pinhead_live_1` | `rhz-2026` |
| `"41"` | Drone | BAND | Samstag, 11:55 - 12:25 | `band_drone` | `evt_rhz_2026_band_drone_live_1` | `rhz-2026` |
| `"42"` | Tailgunner | BAND | Samstag, 12:30 - 13:10 | `band_tailgunner` | `evt_rhz_2026_band_tailgunner_live_1` | `rhz-2026` |
| `"43"` | Necrotted | BAND | Samstag, 13:15 - 13:55 | `band_necrotted` | `evt_rhz_2026_band_necrotted_live_1` | `rhz-2026` |
| `"44"` | Tungsten | BAND | Samstag, 14:00 - 14:40 | `band_tungsten` | `evt_rhz_2026_band_tungsten_live_1` | `rhz-2026` |
| `"45"` | Crypta | BAND | Samstag, 14:45 - 15:25 | `band_crypta` | `evt_rhz_2026_band_crypta_live_1` | `rhz-2026` |
| `"46"` | Artillery | BAND | Samstag, 15:30 - 16:10 | `band_artillery` | `evt_rhz_2026_band_artillery_live_1` | `rhz-2026` |
| `"47"` | Majestica | BAND | Samstag, 16:15 - 17:00 | `band_majestica` | `evt_rhz_2026_band_majestica_live_1` | `rhz-2026` |
| `"48"` | Annisokay | BAND | Samstag, 17:05 - 17:50 | `band_annisokay` | `evt_rhz_2026_band_annisokay_live_1` | `rhz-2026` |
| `"49"` | Finntroll | BAND | Samstag, 17:55 - 18:40 | `band_finntroll` | `evt_rhz_2026_band_finntroll_live_1` | `rhz-2026` |
| `"50"` | Danko Jones | BAND | Samstag, 18:45 - 19:30 | `band_danko_jones` | `evt_rhz_2026_band_danko_jones_live_1` | `rhz-2026` |
| `"51"` | Doro | BAND | Samstag, 19:35 - 20:35 | `band_doro` | `evt_rhz_2026_band_doro_live_1` | `rhz-2026` |
| `"52"` | Knorkator | BAND | Samstag, 20:40 - 21:40 | `band_knorkator` | `evt_rhz_2026_band_knorkator_live_1` | `rhz-2026` |
| `"53"` | Emperor | BAND | Samstag, 21:45 - 22:45 | `band_emperor` | `evt_rhz_2026_band_emperor_live_1` | `rhz-2026` |
| `"54"` | Feuerschwanz | BAND | Samstag, 22:45 - 00:15 | `band_feuerschwanz` | `evt_rhz_2026_band_feuerschwanz_live_1` | `rhz-2026` |
| `"55"` | Soen | BAND | Sonntag, 00:30 - 01:30 | `band_soen` | `evt_rhz_2026_band_soen_live_1` | `rhz-2026` |
| `"56"` | Saint City Orchestra | BAND | Samstag, 00:30 - 01:30 | `band_saint_city_orchestra` | `evt_rhz_2026_band_saint_city_orchestra_live_1` | `rhz-2026` |

---

## 4. Autogrammstunden (40 Alt-IDs: `"sig_1"` bis `"sig_40"`)

| Alt-ID | Bisheriger Name | Event-Typ | Bisheriger Termin | Neue Band-ID | Neue Event-ID | Festival-ID |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `"sig_1"` | Grabenschlampen (Signing) | SIGNING | Mittwoch, 15:30 - 16:00 | `band_grabenschlampen` | `evt_rhz_2026_band_grabenschlampen_sig_1` | `rhz-2026` |
| `"sig_2"` | Heavysaurus (Signing) | SIGNING | Mittwoch, 17:00 - 17:30 | `band_heavysaurus` | `evt_rhz_2026_band_heavysaurus_sig_1` | `rhz-2026` |
| `"sig_3"` | Soulbound (Signing) | SIGNING | Mittwoch, 18:00 - 18:30 | `band_soulbound` | `evt_rhz_2026_band_soulbound_sig_1` | `rhz-2026` |
| `"sig_4"` | The Haunted (Signing) | SIGNING | Mittwoch, 21:20 - 21:50 | `band_the_haunted` | `evt_rhz_2026_band_the_haunted_sig_1` | `rhz-2026` |
| `"sig_5"` | Steve 'N' Seagulls (Signing) | SIGNING | Mittwoch, 22:00 - 22:30 | `band_steve_n_seagulls` | `evt_rhz_2026_band_steve_n_seagulls_sig_1` | `rhz-2026` |
| `"sig_6"` | Final Cry (Signing) | SIGNING | Donnerstag, 13:00 - 13:30 | `band_final_cry` | `evt_rhz_2026_band_final_cry_sig_1` | `rhz-2026` |
| `"sig_7"` | Ernie Fleetenkieker (Signing) | SIGNING | Donnerstag, 13:30 - 14:00 | `band_ernie_fleetenkieker` | `evt_rhz_2026_band_ernie_fleetenkieker_sig_1` | `rhz-2026` |
| `"sig_8"` | Die Habenichtse (Signing) | SIGNING | Donnerstag, 14:00 - 14:30 | `band_die_habenichtse` | `evt_rhz_2026_band_die_habenichtse_sig_1` | `rhz-2026` |
| `"sig_9"` | Betontod (Signing) | SIGNING | Donnerstag, 14:30 - 15:00 | `band_betontod` | `evt_rhz_2026_band_betontod_sig_1` | `rhz-2026` |
| `"sig_10"` | Warmen (Signing) | SIGNING | Donnerstag, 15:00 - 15:30 | `band_warmen` | `evt_rhz_2026_band_warmen_sig_1` | `rhz-2026` |
| `"sig_11"` | Agnostic Front (Signing) | SIGNING | Donnerstag, 15:30 - 16:00 | `band_agnostic_front` | `evt_rhz_2026_band_agnostic_front_sig_1` | `rhz-2026` |
| `"sig_12"` | Hagane (Signing) | SIGNING | Donnerstag, 16:00 - 16:30 | `band_hagane` | `evt_rhz_2026_band_hagane_sig_1` | `rhz-2026` |
| `"sig_13"` | Sagenbringer (Signing) | SIGNING | Donnerstag, 16:30 - 17:00 | `band_sagenbringer` | `evt_rhz_2026_band_sagenbringer_sig_1` | `rhz-2026` |
| `"sig_14"` | Mittel Alta (Signing) | SIGNING | Donnerstag, 17:00 - 17:30 | `band_mittel_alta` | `evt_rhz_2026_band_mittel_alta_sig_1` | `rhz-2026` |
| `"sig_15"` | Stahlmann (Signing) | SIGNING | Donnerstag, 17:30 - 18:00 | `band_stahlmann` | `evt_rhz_2026_band_stahlmann_sig_1` | `rhz-2026` |
| `"sig_16"` | Hämatom (Signing) | SIGNING | Donnerstag, 19:00 - 19:30 | `band_haematom` | `evt_rhz_2026_band_haematom_sig_1` | `rhz-2026` |
| `"sig_17"` | Dominum (Signing) | SIGNING | Donnerstag, 18:00 - 18:30 | `band_dominum` | `evt_rhz_2026_band_dominum_sig_1` | `rhz-2026` |
| `"sig_18"` | Cypecore (Signing) | SIGNING | Freitag, 11:30 - 12:00 | `band_cypecore` | `evt_rhz_2026_band_cypecore_sig_1` | `rhz-2026` |
| `"sig_19"` | Gothminister (Signing) | SIGNING | Freitag, 12:15 - 12:45 | `band_gothminister` | `evt_rhz_2026_band_gothminister_sig_1` | `rhz-2026` |
| `"sig_20"` | Rodeo 5000 (Signing) | SIGNING | Freitag, 13:00 - 13:30 | `band_rodeo_5000` | `evt_rhz_2026_band_rodeo_5000_sig_1` | `rhz-2026` |
| `"sig_21"` | Motorjesus (Signing) | SIGNING | Freitag, 13:40 - 14:10 | `band_motorjesus` | `evt_rhz_2026_band_motorjesus_sig_1` | `rhz-2026` |
| `"sig_22"` | Fiddler's Green (Signing) | SIGNING | Freitag, 14:20 - 14:50 | `band_fiddler_s_green` | `evt_rhz_2026_band_fiddler_s_green_sig_1` | `rhz-2026` |
| `"sig_23"` | Hiraes (Signing) | SIGNING | Freitag, 15:00 - 15:30 | `band_hiraes` | `evt_rhz_2026_band_hiraes_sig_1` | `rhz-2026` |
| `"sig_24"` | HaggeFugg (Signing) | SIGNING | Freitag, 15:35 - 16:05 | `band_haggefugg` | `evt_rhz_2026_band_haggefugg_sig_1` | `rhz-2026` |
| `"sig_25"` | P.O.D. (Signing) | SIGNING | Freitag, 16:10 - 16:40 | `band_p_o_d` | `evt_rhz_2026_band_p_o_d_sig_1` | `rhz-2026` |
| `"sig_26"` | Rauhbein (Signing) | SIGNING | Freitag, 17:00 - 17:30 | `band_rauhbein` | `evt_rhz_2026_band_rauhbein_sig_1` | `rhz-2026` |
| `"sig_27"` | Subway To Sally (Signing) | SIGNING | Freitag, 17:40 - 18:10 | `band_subway_to_sally` | `evt_rhz_2026_band_subway_to_sally_sig_1` | `rhz-2026` |
| `"sig_28"` | Walls Of Jericho (Signing) | SIGNING | Freitag, 19:20 - 19:50 | `band_walls_of_jericho` | `evt_rhz_2026_band_walls_of_jericho_sig_1` | `rhz-2026` |
| `"sig_29"` | Die Apokalyptischen Reiter (Signing) | SIGNING | Freitag, 20:15 - 20:45 | `band_die_apokalyptischen_reiter` | `evt_rhz_2026_band_die_apokalyptischen_reiter_sig_1` | `rhz-2026` |
| `"sig_30"` | Tungsten (Signing) | SIGNING | Samstag, 12:00 - 12:30 | `band_tungsten` | `evt_rhz_2026_band_tungsten_sig_1` | `rhz-2026` |
| `"sig_31"` | Pinhead (Signing) | SIGNING | Samstag, 12:30 - 13:00 | `band_pinhead` | `evt_rhz_2026_band_pinhead_sig_1` | `rhz-2026` |
| `"sig_32"` | Annisokay (Signing) | SIGNING | Samstag, 13:10 - 13:40 | `band_annisokay` | `evt_rhz_2026_band_annisokay_sig_1` | `rhz-2026` |
| `"sig_33"` | Artillery (Signing) | SIGNING | Samstag, 13:45 - 14:15 | `band_artillery` | `evt_rhz_2026_band_artillery_sig_1` | `rhz-2026` |
| `"sig_34"` | Necrotted (Signing) | SIGNING | Samstag, 15:00 - 15:30 | `band_necrotted` | `evt_rhz_2026_band_necrotted_sig_1` | `rhz-2026` |
| `"sig_35"` | Crypta (Signing) | SIGNING | Samstag, 16:25 - 16:55 | `band_crypta` | `evt_rhz_2026_band_crypta_sig_1` | `rhz-2026` |
| `"sig_36"` | Knorkator (Signing) | SIGNING | Samstag, 18:00 - 18:30 | `band_knorkator` | `evt_rhz_2026_band_knorkator_sig_1` | `rhz-2026` |
| `"sig_37"` | Feuerschwanz (Signing) | SIGNING | Samstag, 18:50 - 19:20 | `band_feuerschwanz` | `evt_rhz_2026_band_feuerschwanz_sig_1` | `rhz-2026` |
| `"sig_38"` | Drone (Signing) | SIGNING | Samstag, 20:00 - 20:30 | `band_drone` | `evt_rhz_2026_band_drone_sig_1` | `rhz-2026` |
| `"sig_39"` | Finntroll (Signing) | SIGNING | Samstag, 20:30 - 21:00 | `band_finntroll` | `evt_rhz_2026_band_finntroll_sig_1` | `rhz-2026` |
| `"sig_40"` | Danko Jones (Signing) | SIGNING | Samstag, 21:00 - 21:30 | `band_danko_jones` | `evt_rhz_2026_band_danko_jones_sig_1` | `rhz-2026` |
