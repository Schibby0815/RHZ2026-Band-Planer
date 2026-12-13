package com.rhz2026bandplaner.generator

import com.rhz2026bandplaner.data.CentralIdRegistry
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FestivalDataPackageValidator
import com.rhz2026bandplaner.data.FestivalThemeCatalog
import com.rhz2026bandplaner.data.Legacy2026IdentitySeed
import com.rhz2026bandplaner.data.RegisteredBandIdentity
import com.rhz2026bandplaner.data.RegisteredEventIdentity
import com.rhz2026bandplaner.data.StableIdGenerator
import com.rhz2026bandplaner.data.ThemePreset
import com.rhz2026bandplaner.data.rockharz2026Bands
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalTime

data class BandResearchData(
    val countryCode: String,
    val country: String,
    val foundedYear: Int?,
    val genre: String,
    val subgenres: List<String> = emptyList(),
    val description: String = "",
    val trivia: String = "",
    val spotifyId: String? = null
)

/**
 * Reproduzierbare Generierungsroutine für den produktiven JSON-Datenbestand.
 * Befindet sich ausschließlich im Test-Quellcode (außerhalb des App-Laufzeitcodes).
 */
object FestivalDataPackageGenerator {

    val OVERRIDDEN_BAND_IDS: Map<String, String> = mapOf(
        "týr" to "band_tyr",
        "tyr" to "band_tyr"
    )

    data class GeneratedPackage(
        val files: Map<String, ByteArray>,
        val checksums: Map<String, String>,
    )

    val BAND_RESEARCH_DATA: Map<String, BandResearchData> = mapOf(
        "angelus apatrida" to BandResearchData("ES", "Spanien", 2000, "Thrash Metal", listOf("Bay Area Thrash", "Speed Metal"), "Spanische Thrash-Metal-Band aus Albacete, bekannt für rasanten, technischen Thrash Metal im Stile der Bay Area.", "Gelten als erfolgreichste Thrash-Metal-Band Spaniens und eroberten mit ihrem selbstbetitelten Album 2021 Platz 1 der spanischen Albumcharts.", null),
        "arch enemy" to BandResearchData("SE", "Schweden", 1995, "Melodic Death Metal", listOf("Extreme Metal", "Heavy Metal"), "Schwedische Melodic-Death-Metal-Supergroup um Gitarrist Michael Amott. Nach dem Ausstieg von Alissa White-Gluz am 23.11.2025 wurde Lauren Hart am 19.02.2026 als neue Frontfrau vorgestellt.", "Gegründet von Ex-Carcass-Gitarrist Michael Amott; erlangten weltweiten Kultstatus mit Hymnen wie 'Nemesis' und 'The Eagle Flies Alone'.", "0DCw6lHkzh9t7f8Hb4Z0Sx"),
        "dropkick murphys" to BandResearchData("US", "USA", 1996, "Celtic Punk", listOf("Folk Punk", "Punk Rock"), "US-amerikanische Celtic-Punk-Legende aus Quincy, Massachusetts, bekannt für mitreißende Shows und irisch geprägte Punk-Hymnen.", "Ihr Hit 'I'm Shipping Up to Boston' wurde durch Martin Scorseses Oscar-gekrönten Film 'The Departed' weltweit berühmt.", null),
        "dust bolt" to BandResearchData("DE", "Deutschland", 2007, "Thrash Metal", listOf("Crossover Thrash"), "Deutsche Thrash-Metal-Band aus Landsberg am Lech, bekannt für feurigen, modernen Thrash Metal mit hoher Energie.", "Gewannen 2011 den Wacken Metal Battle Germany und wurden rasch eine feste Größe auf europäischen Festivalbühnen.", null),
        "gutalax" to BandResearchData("CZ", "Tschechien", 2009, "Goregrind", listOf("Pornogrind", "Grindcore"), "Tschechische Goregrind-Band aus Křemže, bekannt für humorvolle Fäkal-Thematik und legendäre Party-Auftritte.", "Ihre Shows zeichnen sich durch mitsingende Fans in Schutzanzügen sowie Klopapier- und Klobürsten-Schlachten aus.", null),
        "motörizer" to BandResearchData("DE", "Deutschland", 2011, "Heavy Metal / Hard Rock", listOf("Tribute", "Rock 'n' Roll"), "Authentische deutsche Motörhead-Tribute-Band, die den unverwechselbaren Sound und Spirit von Lemmy Kilmister live zelebriert.", "Bringen den unverfälschten Motörhead-Sound mit Klassikern von 'Ace of Spades' bis 'Overkill' originalgetreu auf die Bühne.", null),
        "orbit culture" to BandResearchData("SE", "Schweden", 2013, "Melodic Death Metal", listOf("Groove Metal", "Industrial Metal"), "Schwedische Metal-Band aus Eksjö mit wuchtigen Riffs, tiefen Growls und cineastisch-elektronischen Elementen.", "Frontmann Niklas Karlsson schreibt, produziert, mischt und mastert das Material der Band größtenteils im eigenen Studio.", null),
        "orden ogan" to BandResearchData("DE", "Deutschland", 1996, "Power Metal", listOf("Folk Metal", "Symphonic Metal"), "Deutsche Power-Metal-Institution aus Arnsberg um Sänger/Produzent Sebastian 'Seeb' Levermann.", "Jedes Album erzählt eine eigene düstere Konzeptgeschichte rund um das Maskottchen Alister Vale.", null),
        "our promise" to BandResearchData("DE", "Deutschland", 2020, "Metalcore", listOf("Post-Hardcore", "Modern Metal"), "Deutsche Metalcore-Band aus Stuttgart mit dynamischer Mischung aus harten Breakdowns und eingängigen Refrains.", "Gegründet von erfahrenen Musikern der süddeutschen Hardcore-Szene während des ersten Lockdowns 2020.", null),
        "beast in black" to BandResearchData("FI", "Finnland", 2015, "Power Metal", listOf("Heavy Metal", "Synth Metal"), "Finnische Power-Metal-Band um Gitarrist Anton Kabanen mit sattem 80er-Synthie-Einschlag und dem Ausnahmeorgan von Yannis Papadopoulos.", "Inspiriert vom beliebten Manga 'Berserk', aus dem viele Liedtexte und grafische Motive stammen.", null),
        "bruce dickinson" to BandResearchData("GB", "Großbritannien", 1989, "Heavy Metal", listOf("Hard Rock", "Progressive Metal"), "Legendärer Iron-Maiden-Frontmann auf Solopfaden mit vielseitigem, intelligentem Heavy Metal.", "Bruce Dickinson ist neben der Musik auch ausgebildeter Verkehrsflugzeugkapitän, Florettfechter, Bierbrauer und Romanautor.", null),
        "burning witches" to BandResearchData("CH", "Schweiz", 2015, "Heavy Metal", listOf("Power Metal", "Classic Metal"), "Schweizer All-Female-Heavy-Metal-Band, die den klassischen 80er-Metal im Stile von Judas Priest und W.A.S.P. feiert.", "Wurden von Gitarristin Romana Kalkuhl gegründet und stiegen rasch zu einer der gefragtesten Metal-Bands Europas auf.", null),
        "eisbrecher" to BandResearchData("DE", "Deutschland", 2003, "Neue Deutsche Härte", listOf("Industrial Rock", "Gothic Metal"), "Erfolgreiche deutsche NDH-Band um Frontmann und Mitgründer Alexx Wesselsky mit druckvollem Industrial- und Rock-Sound.", "Alexx Wesselsky gründete Eisbrecher 2003 nach seinem Ausstieg bei Megaherz gemeinsam mit Noel Pix, der die Band im Februar 2024 verließ.", null),
        "equilibrium" to BandResearchData("DE", "Deutschland", 2001, "Epic Folk Metal", listOf("Pagan Metal", "Symphonic Metal"), "Deutsche Epic-Folk-Metal-Band aus Bayern, bekannt für bombastische Orchester-Sätze und mitreißende Melodien.", "Ihr Hit 'Unbesiegt' gilt als einer der zeitlosen Klassiker der deutschsprachigen Pagan-Metal-Szene.", null),
        "h-blockx" to BandResearchData("DE", "Deutschland", 1990, "Crossover / Rap Rock", listOf("Funk Metal", "Alternative Rock"), "Deutsche Crossover-Pioniere aus Münster um Frontmann Henning Wehland, die in den 90er-Jahren Europa im Sturm eroberten.", "Ihr Debütalbum 'Time to Move' verkaufte sich über 750.000 Mal und war über ein Jahr lang in den Charts vertreten.", null),
        "håndgemeng" to BandResearchData("NO", "Norwegen", 2017, "Stoner Rock / Sludge Metal", listOf("Doom Metal", "Hardcore"), "Norwegische Stoner-Sludge-Band aus Oslo mit tief gestimmten Riffs, Skateboard-Flair und roher Energie.", "Die Bandmitglieder wuchsen gemeinsam in der Hardcore- und Skate-Kultur von Oslo auf.", null),
        "metal church" to BandResearchData("US", "USA", 1980, "Heavy Metal / Thrash Metal", listOf("US Power Metal"), "Legendäre US-Metal-Band aus Aberdeen, Washington, die als Pionier des US-Power- und Thrash-Metal gilt.", "Gitarrist Kurdt Vanderhoof gründete die Band 1980; in den Anfangstagen probt zeitweise auch Lars Ulrich in ihrem Umfeld.", null),
        "schattenmann" to BandResearchData("DE", "Deutschland", 2016, "Neue Deutsche Härte", listOf("Dark Rock", "Industrial"), "Nürnberger NDH- und Dark-Rock-Band um Sänger Frank Herzig mit moderner Elektronik und eingängigem Sound.", "Nennen ihren eigenen Stil 'NDH 2.0' und bringen bei ihren Shows auffällige Schwarzlicht-Elemente zum Einsatz.", null),
        "skáld" to BandResearchData("FR", "Frankreich", 2018, "Neofolk / Nordic Folk", listOf("Medieval Folk"), "Französisches Musikprojekt, das die epischen Gesänge der altnordischen Skalden mit traditionellen Instrumenten wiederbelebt.", "Singen ausschließlich auf Altnordisch und nutzen historische Quellen wie die Lieder-Edda als Textgrundlage.", null),
        "third class party" to BandResearchData("DE", "Deutschland", 2021, "Folk Punk", listOf("Party Rock", "Punk"), "Deutsche Folk-Punk-Truppe mit humorvollen Texten, Blasinstrumenten und unverwüstlicher Partylaune.", "Sammelten bei lokalen Contests erste Preise und erspielten sich rasch eine treue Fanbasis.", null),
        "turbobier" to BandResearchData("AT", "Österreich", 2014, "Punk Rock", listOf("Deutschpunk"), "Österreichische Punk-Rock-Band aus Wien um Sänger, Arzt und Bierpartei-Gründer Marco Pogo (Dominik Wlazny).", "Marco Pogo rief in Österreich die reale 'Bierpartei' ins Leben, die bei Wahlen beachtliche Erfolge erzielte.", null),
        "accept" to BandResearchData("DE", "Deutschland", 1976, "Heavy Metal", listOf("Speed Metal", "Teutonic Metal"), "Deutsche Heavy-Metal-Pioniere aus Solingen um Gitarren-Ikonen Wolf Hoffmann ('Balls to the Wall').", "Gelten als Mitbegründer des europäischen Speed- und Teutonic-Heavy-Metal.", null),
        "alestorm" to BandResearchData("GB", "Großbritannien", 2004, "Pirate Metal", listOf("Folk Metal", "Power Metal"), "Schottische Pirate-Metal-Band aus Perth um Sänger Christopher Bowes mit herrlich verrückten Piratengeschichten.", "Starteten unter dem Namen 'Battleheart', bevor sie sich bei Napalm Records in Alestorm umbenannten.", null),
        "all for metal" to BandResearchData("DE", "Deutschland", 2022, "Heavy Metal", listOf("Power Metal", "True Metal"), "Deutsch-italienisches Heavy-Metal-Projekt um Sänger Tim 'Tetzel' Schmidt und Co-Sänger Amerigo Vitiello (seit 2026 als Nachfolger von Antonio Calanna).", "Das 2022 in Deutschland initiierte Projekt feiert den klassischen True Metal der 80er-Jahre im Geiste von Manowar und Judas Priest.", null),
        "elvenking" to BandResearchData("IT", "Italien", 1997, "Folk Power Metal", listOf("Pagan Metal"), "Italienische Folk-Power-Metal-Band aus Sacile mit markanten Geigenmelodien und keltischer Mythologie.", "Verschmelzen seit über 25 Jahren harten Power Metal mit authentischem Folk und Akustik-Passagen.", null),
        "emil bulls" to BandResearchData("DE", "Deutschland", 1995, "Alternative Metal", listOf("Post-Hardcore", "Modern Rock"), "Münchner Alternative-Metal-Band um Sänger Christoph von Freydorf mit emotionalen Melodien und harten Riffs.", "Der Bandname geht auf die Zeichentrickserie 'Freak Brothers' und eine Kneipe zurück.", null),
        "grave digger" to BandResearchData("DE", "Deutschland", 1980, "Heavy Metal", listOf("Power Metal", "Teutonic Metal"), "Deutsche Heavy-Metal-Urgesteine aus Gladbeck um Sänger Chris Boltendahl ('Rebellion').", "Ihre 'Mittelalter-Trilogie' mit dem Klassiker 'Tunes of War' begründete ihren Kultstatus in der Metal-Szene.", null),
        "jayler" to BandResearchData("GB", "Großbritannien", 2022, "Hard Rock", listOf("Blues Rock", "Classic Rock"), "Junge britische Hard-Rock-Band aus den Midlands mit authentischem 70er-Rock-Sound im Stile von Led Zeppelin.", "Sorgten trotz ihres jungen Alters bereits für Aufsehen in der britischen Rockpresse.", null),
        "katerfahrt" to BandResearchData("DE", "Deutschland", 2020, "Pirate Folk", listOf("Folk Rock"), "Deutsche Pirate-Folk-Band mit Akkordeon, Seemannsgarn und mitsingbaren Refrains.", "Bringen feuchtfröhliche Geschichten über Piraten, Kneipen und Meer auf die Bühne.", null),
        "korpiklaani" to BandResearchData("FI", "Finnland", 2003, "Folk Metal", listOf("Pagan Metal", "Humppa Metal"), "Finnische Folk-Metal-Pioniere um Jonne Järvelä, weltbekannt für Stimmungshits wie 'Vodka' und 'Wooden Pints'.", "Hervorgegangen aus der Band Shaman, die ursprünglich komplett in samischer Sprache sang.", null),
        "lord of the lost" to BandResearchData("DE", "Deutschland", 2009, "Dark Rock / Gothic Metal", listOf("Industrial Rock", "Glam Metal"), "Hamburger Dark-Rock-Band um Chris Harms mit wandlungsfähigem Sound zwischen Gothic, Metal und Glam.", "Vertraten Deutschland 2023 beim Eurovision Song Contest in Liverpool mit 'Blood & Glitter'.", null),
        "mixed up everything" to BandResearchData("AU", "Australien", 2016, "Hard Rock", listOf("Grunge", "Alternative Rock"), "Australische Rockband aus vier Brüdern, die durch Straßenmusik-Videos auf YouTube weltbekannt wurden.", "Ihre Straßenauftritte in Melbourne erzielten hunderte Millionen Klicks im Netz.", null),
        "nestor" to BandResearchData("SE", "Schweden", 1989, "AOR / Hard Rock", listOf("80s Rock", "Glam Metal"), "Schwedische Hard-Rock-Band, die sich als Teenager 1989 gründete und 2021 ein gefeiertes 80er-Rock-Album vorlegte.", "Die Schulfreunde fanden nach über drei Jahrzehnten Pause wieder zusammen und landeten direkt einen Hit.", null),
        "storm seeker" to BandResearchData("DE", "Deutschland", 2013, "Pirate Folk Metal", listOf("Folk Rock"), "Deutsche Pirate-Folk-Metal-Band mit Drehleier, Cello, harten Riffs und mitreißendem Gesang.", "Nutzen historische Folk-Instrumente in Kombination mit modernem Metal.", null),
        "the sisters of mercy" to BandResearchData("GB", "Großbritannien", 1980, "Gothic Rock", listOf("Post-Punk", "Dark Wave"), "Britische Gothic-Rock-Pioniere aus Leeds um Sänger Andrew Eldritch und den Schlagzeugcomputer 'Doktor Avalanche'.", "Gilt als eine der einflussreichsten Kult-Bands der Gothic- und Wave-Bewegung.", null),
        "amon amarth" to BandResearchData("SE", "Schweden", 1992, "Melodic Death Metal", listOf("Viking Metal"), "Schwedische Melodic-Death-Metal-Riesen aus Tumba um Sänger Johan Hegg mit mächtigen Wikinger-Hymnen.", "Der Bandname entstammt J.R.R. Tolkiens Legendarium und bedeutet 'Schicksalsberg' auf Sindarin.", null),
        "coppelius" to BandResearchData("DE", "Deutschland", 1997, "Kammer-Core", listOf("Steampunk Rock", "Avantgarde"), "Deutsche Kammer-Core-Band aus Berlin, die seit 1997 mit Cello, Kontrabass, Klarinette und Frack im Steampunk-Stil auftritt.", "Verzichten komplett auf E-Gitarren, erzeugen ihren harten Sound mit verzerrten Holzblasinstrumenten und verorten ihre satirische Bühnen-Lore augenzwinkernd im 19. Jahrhundert.", null),
        "dartagnan" to BandResearchData("DE", "Deutschland", 2015, "Musketier-Rock / Folk Rock", listOf("Deutschrock"), "Deutsche Folk-Rock-Band aus Nürnberg um Ben Metzner mit eingängigen Songs rund um Freundschaft und Freiheit.", "Alle Alben der Band erreichten Spitzenplätze in den deutschen Top-10-Charts.", null),
        "eluveitie" to BandResearchData("CH", "Schweiz", 2002, "Folk Metal / Melodic Death Metal", listOf("Celtic Metal", "Pagan Metal"), "Schweizer Folk-Metal-Band um Chrigel Glanzmann mit Drehleier, Flöten, Mandola und keltischer Mythologie.", "Ihre Texte basieren teilweise auf historischen Inschriften in ausgestorbener gallischer Sprache.", null),
        "fear factory" to BandResearchData("US", "USA", 1989, "Industrial Metal", listOf("Groove Metal", "Cyber Metal"), "US-amerikanische Industrial-Metal-Pioniere aus Los Angeles um Gitarrist Dino Cazares.", "Pioniere beim Wechsel von aggressivem Brüllen zu gutem Klargesang im modernen Metal.", null),
        "gwar" to BandResearchData("US", "USA", 1984, "Shock Rock / Thrash Metal", listOf("Comedy Metal", "Crossover"), "US-Shock-Rock-Band aus Richmond, Virginia, bekannt für groteske Außerirdischen-Kostüme und wilde Kunstblut-Shows.", "Die Musiker treten ausschließlich als außerirdische Monster verkleidet auf und bespritzen das Publikum.", null),
        "igel vs. shark" to BandResearchData("AT", "Österreich", 2009, "Hard Rock", listOf("High Energy Rock", "Garage Rock"), "Österreichisches Power-Trio aus Wien mit roh gedrosseltem High-Energy-Hard-Rock.", "Eröffneten bereits Shows für Rock-Größen wie AC/DC, Airbourne und The Subways.", null),
        "jinjer" to BandResearchData("UA", "Ukraine", 2009, "Technical Death Metal", listOf("Progressive Metalcore", "Groove Metal"), "Ukrainische Metal-Band aus Donezk um Ausnahme-Frontfrau Tatiana Shmayluk mit weltweiter Fangemeinde.", "Tatiana Shmayluk begeistert weltweit mit ihrem spektakulären Wechsel von tiefen Growls zu klarem Gesang.", null),
        "marduk" to BandResearchData("SE", "Schweden", 1990, "Black Metal", listOf("War Metal"), "Schwedische Black-Metal-Band aus Norrköping um Gitarrist Morgan Håkansson.", "Bekannt für kompromissloses Blastbeat-Tempo und extrem düstere Thematik.", null),
        "myrath" to BandResearchData("TN", "Tunesien", 2001, "Progressive Power Metal", listOf("Oriental Metal"), "Tunesische Metal-Band mit einzigartiger Verbindung aus tunesischer Folklore und modernem Progressive Metal.", "Pioniere des 'Blazing Desert Metal' und erste tunesische Metal-Band mit weltweitem Erfolg.", null),
        "neaera" to BandResearchData("DE", "Deutschland", 2003, "Melodic Death Metal", listOf("Metalcore", "Thrash Metal"), "Münsteraner Melodic-Death- und Metalcore-Band mit kompromissloser Härte und sozialkritischen Texten.", "Der Name geht auf die antike griechische Hetäre Neaira zurück.", null),
        "setyøursails" to BandResearchData("DE", "Deutschland", 2017, "Metalcore", listOf("Post-Hardcore"), "Kölner Metalcore-Band um Sängerin Jules Mitch mit rohen Emotionen und mächtigen Breakdowns.", "Ihr Album 'Nightfall' sorgte international für Begeisterung in der Modern-Metalcore-Szene.", null),
        "tankard" to BandResearchData("DE", "Deutschland", 1982, "Thrash Metal", listOf("Alcoholic Metal", "Teutonic Thrash"), "Frankfurter Thrash-Metal-Urgesteine um Frontmann Gerre, Teil der 'Teutonic Big Four'.", "Seit über 40 Jahren ununterbrochen aktiv und weltbekannt für ihren humorvollen 'Beer Metal'.", null),
        "vanaheim" to BandResearchData("NL", "Niederlande", 2015, "Epic Folk Metal", listOf("Pagan Metal"), "Niederländische Epic-Folk-Metal-Band mit keltischer Harfe, Geige und orchestraler Wucht.", "Ihr Debütalbum wurde komplett über eine erfolgreiche Fan-Crowdfunding-Kampagne financed.", null),
        "vulvarine" to BandResearchData("AT", "Österreich", 2019, "Hard Rock", listOf("Vulvarock", "Punk Rock"), "Wiener High-Energy-Rockband, die harten Rock, Punk-Attitüde und empowernde Botschaften vereint.", "Nennen ihren eigenen energiegeladenen Sound selbstbewusst 'Vulvarock'.", null),

        // 2026 Bands Ergänzungen
        "heavysaurus" to BandResearchData("DE", "Deutschland", 2017, "Heavy Metal (Dino-Rock)", listOf("Kinder-Metal"), "Finnisch-deutsche Dino-Heavy-Metal-Band für die ganze Familie mit echten Metal-Riffs und kinderfreundlichen Texten.", "Sämtliche Bandmitglieder treten in tonnenschweren, maulbeweglichen Dinosaurier-Kostümen auf.", null),
        "helloween" to BandResearchData("DE", "Deutschland", 1984, "Power Metal", listOf("Speed Metal"), "Deutsche Power-Metal-Pioniere aus Hamburg, bekannt für Meilensteine wie 'Keeper of the Seven Keys'.", "Begründeten mit den 'Keeper'-Alben das Genre des melodischen European Power Metal.", null),
        "black label society" to BandResearchData("US", "USA", 1998, "Heavy/Groove Metal", listOf("Hard Rock"), "US-amerikanische Heavy-Metal-Band um Gitarrenlegende Zakk Wylde (ex-Ozzy Osbourne).", "Frontmann Zakk Wylde war langjähriger Lead-Gitarrist von Ozzy Osbourne und feiert weltweite Erfolge mit BLS.", null),
        "paradise lost" to BandResearchData("GB", "Großbritannien", 1988, "Gothic/Doom Metal", listOf("Death Doom"), "Britische Gothic-Metal-Pioniere aus Halifax, die das Gothic-Metal-Genre maßgeblich prägten.", "Ihr 1991er Album 'Gothic' gab dem gesamten Genre seinen Namen.", null),
        "ensiferum" to BandResearchData("FI", "Finnland", 1995, "Folk/Melodic Death Metal", listOf("Pagan Metal"), "Finnische Folk-Melodic-Death-Metal-Band aus Helsinki mit epischen Schlachtenhymnen.", "Sänger Petri Lindroos war früher auch Frontmann der Band Norther.", null),
        "agnostic front" to BandResearchData("US", "USA", 1980, "Hardcore Punk", listOf("NYHC"), "US-Hardcore-Punk-Legenden aus New York City um Sänger Roger Miret und Gitarrist Vinnie Stigma.", "Gelten als die Urväter des New York Hardcore (NYHC).", null),
        "decapitated" to BandResearchData("PL", "Polen", 1996, "Technical Death Metal", listOf("Groove Metal"), "Polnische Technical-Death-Metal-Band aus Krosno mit atemberaubender Riff-Präzision.", "Wurden als Teenager gegründet und erlangten weltweite Anerkennung für virtuoses Schlagzeugspiel.", null),
        "avatar" to BandResearchData("SE", "Schweden", 2001, "Melodic Death/Alternative", listOf("Alternative Metal"), "Schwedische Metal-Band aus Göteborg mit spektakulärer Zirkus-Attitüde und düsterem Theatersound.", "Sänger Johannes Eckerström tritt live als düsterer Zirkusdirektor/Clown auf.", null),
        "alice cooper" to BandResearchData("US", "USA", 1964, "Hard Rock / Shock Rock", listOf("Glam Rock"), "US-amerikanische Shock-Rock-Legende, Pionier des theatralischen Rock 'n' Roll.", "Feierte in den 70ern Welterfolge und ist leidenschaftlicher Golfer mit Handicap 2.", null),
        "hämatom" to BandResearchData("DE", "Deutschland", 2004, "Groove Metal / NDH", listOf("Thrash Metal"), "Deutsche Groove-Metal- und NDH-Band aus Oberfranken mit markanten Masken.", "Treten seit ihrer Gründung ausschließlich maskiert auf.", null),
        "kreator" to BandResearchData("DE", "Deutschland", 1982, "Thrash Metal", listOf("Teutonic Thrash"), "Deutsche Thrash-Metal-Legenden aus Essen, Teil der deutschen 'Teutonic Big Four'.", "Frontmann Mille Petrozza prägt die weltweite Thrash-Metal-Szene seit über 40 Jahren.", null),
        "týr" to BandResearchData("FO", "Färöer", 1998, "Progressive Folk Metal", listOf("Viking Metal", "Folk Metal"), "Týr verbindet melodischen Metal mit traditionellen färöischen Liedern und nordischer Mythologie.", "Gegründet 1998 in Kopenhagen um Sänger/Gitarrist Heri Joensen; benannt nach dem altnordischen Rechts- und Kriegsgott Týr.", "6TmGNPW2oDM5uaXBILozGa"),
        "tyr" to BandResearchData("FO", "Färöer", 1998, "Progressive Folk Metal", listOf("Viking Metal", "Folk Metal"), "Týr verbindet melodischen Metal mit traditionellen färöischen Liedern und nordischer Mythologie.", "Gegründet 1998 in Kopenhagen um Sänger/Gitarrist Heri Joensen; benannt nach dem altnordischen Rechts- und Kriegsgott Týr.", "6TmGNPW2oDM5uaXBILozGa")
    )

    fun generatePackageFiles(): GeneratedPackage {
        val registry = Legacy2026IdentitySeed.createCentralIdRegistry()
        val seedMap = Legacy2026IdentitySeed.LEGACY_TO_NEW_EVENT_ID_MAP
        val origBandsMap = rockharz2026Bands.associateBy { it.id }

        // 1. Definiere die 50 offiziell bestätigten Bands für ROCKHARZ 2027
        val raw2027Events = listOf(
            // Mittwoch, 07.07.2027 (9 Bands)
            "2027-07-07" to "Angelus Apatrida",
            "2027-07-07" to "Arch Enemy",
            "2027-07-07" to "Dropkick Murphys",
            "2027-07-07" to "Dust Bolt",
            "2027-07-07" to "Gutalax",
            "2027-07-07" to "Motörizer",
            "2027-07-07" to "Orbit Culture",
            "2027-07-07" to "Orden Ogan",
            "2027-07-07" to "Our Promise",

            // Donnerstag, 08.07.2027 (12 Bands)
            "2027-07-08" to "Beast In Black",
            "2027-07-08" to "Bruce Dickinson",
            "2027-07-08" to "Burning Witches",
            "2027-07-08" to "Eisbrecher",
            "2027-07-08" to "Equilibrium",
            "2027-07-08" to "H-Blockx",
            "2027-07-08" to "Håndgemeng",
            "2027-07-08" to "Metal Church",
            "2027-07-08" to "Schattenmann",
            "2027-07-08" to "Skáld",
            "2027-07-08" to "Third Class Party",
            "2027-07-08" to "Turbobier",

            // Freitag, 09.07.2027 (14 Bands)
            "2027-07-09" to "Accept",
            "2027-07-09" to "Alestorm",
            "2027-07-09" to "All For Metal",
            "2027-07-09" to "Elvenking",
            "2027-07-09" to "Emil Bulls",
            "2027-07-09" to "Grave Digger",
            "2027-07-09" to "Jayler",
            "2027-07-09" to "Katerfahrt",
            "2027-07-09" to "Korpiklaani",
            "2027-07-09" to "Lord Of The Lost",
            "2027-07-09" to "Mixed Up Everything",
            "2027-07-09" to "Nestor",
            "2027-07-09" to "Storm Seeker",
            "2027-07-09" to "The Sisters Of Mercy",

            // Samstag, 10.07.2027 (15 Bands)
            "2027-07-10" to "Amon Amarth",
            "2027-07-10" to "Coppelius",
            "2027-07-10" to "Dartagnan",
            "2027-07-10" to "Eluveitie",
            "2027-07-10" to "Fear Factory",
            "2027-07-10" to "Gwar",
            "2027-07-10" to "Igel vs. Shark",
            "2027-07-10" to "Jinjer",
            "2027-07-10" to "Marduk",
            "2027-07-10" to "Myrath",
            "2027-07-10" to "Neaera",
            "2027-07-10" to "Setyøursails",
            "2027-07-10" to "Tankard",
            "2027-07-10" to "Vanaheim",
            "2027-07-10" to "Vulvarine"
        )

        check(raw2027Events.size == 50) { "Exakt 50 Bestätigungen für 2027 erwartet, aber ${raw2027Events.size} gefunden." }

        // Registriere 2027-Bands und -Events unter Erhaltung wiederkehrender Künstleridentitäten
        val existingBandsByCanonical = registry.getAllBands().associateBy { it.canonicalName.lowercase() }.toMutableMap()

        val events2027Array = JSONArray()
        val bandIds2027 = mutableListOf<String>()
        val eventIds2027 = mutableListOf<String>()

        for ((dayDate, bandName) in raw2027Events) {
            val existingBand = existingBandsByCanonical[bandName.lowercase()]
            val bandId = if (existingBand != null) {
                existingBand.bandId
            } else {
                val newId = OVERRIDDEN_BAND_IDS[bandName.lowercase()] ?: StableIdGenerator.generateBandId(bandName)
                val newRegBand = RegisteredBandIdentity(
                    bandId = newId,
                    canonicalName = bandName,
                    internalSourceKey = "src_rhz_2027_$newId",
                    knownAliases = listOf(bandName),
                    requiresManualReview = false
                )
                existingBandsByCanonical[bandName.lowercase()] = newRegBand
                newId
            }

            if (!bandIds2027.contains(bandId)) {
                bandIds2027.add(bandId)
            }

            val eventId = StableIdGenerator.generateEventId("rhz-2027", bandId, EventType.BAND, 1)
            eventIds2027.add(eventId)

            val eObj = JSONObject()
            eObj.put("eventId", eventId)
            eObj.put("bandId", bandId)
            eObj.put("festivalId", "rhz-2027")
            eObj.put("type", "BAND")
            eObj.put("status", "ANNOUNCED")
            eObj.put("dayDate", dayDate)
            eObj.put("startTime", JSONObject.NULL)
            eObj.put("endTime", JSONObject.NULL)
            eObj.put("stage", JSONObject.NULL)
            eObj.put("sources", JSONArray().apply {
                put(JSONObject().apply {
                    put("sourceId", "src_rhz_2027_daily_split")
                    put("sourceName", "ROCKHARZ Festival - Tagesaufteilung 2027")
                    put("url", "https://www.rockharz-festival.com/tagesaufteilung-und-tagestickets-fuer-das-rockharz-2027")
                })
            })
            events2027Array.put(eObj)
        }

        // 2. Registratur neu aufbauen mit allen 2026- und 2027-Identitäten
        val regEvents2026Map: Map<String, RegisteredEventIdentity> = registry.getAllEvents().associateBy { it.eventId }
        val regBandsMap: Map<String, RegisteredBandIdentity> = existingBandsByCanonical.values.associateBy { it.bandId }

        val regEventsAllMap = regEvents2026Map.toMutableMap()
        for ((idx, spec) in raw2027Events.withIndex()) {
            val bandName = spec.second
            val bandId = existingBandsByCanonical[bandName.lowercase()]!!.bandId
            val eventId = eventIds2027[idx]
            regEventsAllMap[eventId] = RegisteredEventIdentity(
                eventId = eventId,
                festivalId = "rhz-2027",
                bandId = bandId,
                type = EventType.BAND,
                slotIndex = 1
            )
        }

        val updatedRegistry = CentralIdRegistry(
            version = 1,
            initialBands = regBandsMap.values.toList(),
            initialEvents = regEventsAllMap.values.toList()
        )

        // 3. Erstelle 'bands.json' (mit kuratierten Phase-09B-Profilen + verifizierten Bildern aus dem Bildregister)
        val curatedProfiles = loadCuratedBandProfiles()
        val pilotImagesByBand = loadVerifiedBandImagesFromRegistry(setOf("bundled_main_and_archive"))
        val bandsArray = JSONArray()
        for (b in updatedRegistry.getAllBands()) {
            val assignedEventIds = updatedRegistry.getAllEvents().filter { it.bandId == b.bandId }.map { it.eventId }

            val origBandIds = seedMap.entries
                .filter { it.value in assignedEventIds }
                .map { it.key }

            val origBands = origBandIds.mapNotNull { origBandsMap[it] }
            val concertOrigBand = origBands.find { it.type == EventType.BAND } ?: origBands.firstOrNull()

            val curated = curatedProfiles[b.bandId]
            val research = BAND_RESEARCH_DATA[b.canonicalName.lowercase()]

            val bObj = JSONObject()
            bObj.put("bandId", b.bandId)
            bObj.put("name", b.canonicalName)
            bObj.put("alternativeNames", JSONArray(b.knownAliases))

            if (curated != null) {
                applyCuratedProfile(bObj, curated)
            } else {
                val countryEmoji = concertOrigBand?.countryEmoji?.takeIf { it.isNotBlank() }
                val isoCode = research?.countryCode ?: b.countryCode ?: emojiToIsoCountryCode(countryEmoji)
                if (isoCode != null) {
                    bObj.put("countryCode", isoCode)
                }

                val countryName = research?.country ?: concertOrigBand?.countryName?.takeIf { it.isNotBlank() }
                if (countryName != null) bObj.put("country", countryName)

                val foundedYear = research?.foundedYear ?: concertOrigBand?.foundedYear?.toIntOrNull()
                if (foundedYear != null) bObj.put("foundedYear", foundedYear)

                val genre = research?.genre ?: concertOrigBand?.genre?.takeIf { it.isNotBlank() }
                if (genre != null) bObj.put("genre", genre)

                val subgenres = research?.subgenres ?: emptyList()
                bObj.put("subgenres", JSONArray(subgenres))

                val description = research?.description ?: ""
                if (description.isNotBlank()) bObj.put("description", description)

                val trivia = research?.trivia ?: ""
                if (trivia.isNotBlank()) bObj.put("trivia", trivia)

                val spotifyId = research?.spotifyId ?: b.spotifyId
                if (spotifyId != null) {
                    bObj.put("spotifyId", spotifyId)
                    bObj.put("spotifyUrl", "https://open.spotify.com/artist/$spotifyId")
                }

                if (b.musicBrainzId != null) bObj.put("musicBrainzId", b.musicBrainzId)
                if (b.wikidataId != null) bObj.put("wikidataId", b.wikidataId)
                bObj.put("images", JSONArray())

                val bandSources = JSONArray().apply {
                    put(JSONObject().apply {
                        put("sourceId", "src_band_${b.bandId}_official")
                        put("sourceName", "ROCKHARZ Festival - Künstlerverzeichnis")
                        put("url", "https://www.rockharz-festival.com/bands")
                    })
                }
                bObj.put("sources", bandSources)
            }
            pilotImagesByBand[b.bandId]?.let { imgs ->
                val imgArr = JSONArray()
                imgs.forEach { imgArr.put(it) }
                bObj.put("images", imgArr)
            }
            bandsArray.put(bObj)
        }
        val bandsJson = bandsArray.toString(2)

        // 4. Erstelle 2026-Events (Archivjahr)
        val events2026Array = JSONArray()
        for (orig in rockharz2026Bands) {
            val newEventId = seedMap[orig.id]
                ?: throw IllegalStateException("Keine Zuordnung für Original-Event '${orig.id}' in LEGACY_TO_NEW_EVENT_ID_MAP")
            val regEvent = regEventsAllMap[newEventId]
                ?: throw IllegalStateException("Referenziertes Registry-Event '$newEventId' nicht gefunden.")
            val regBand = regBandsMap[regEvent.bandId]
                ?: throw IllegalStateException("Referenzierte Registry-Band '${regEvent.bandId}' nicht gefunden.")

            val start = orig.startTime!!
            val end = orig.endTime!!

            val festivalDate = if (start.toLocalTime().isBefore(LocalTime.of(6, 0))) {
                start.toLocalDate().minusDays(1).toString()
            } else {
                start.toLocalDate().toString()
            }

            val eObj = JSONObject()
            eObj.put("eventId", regEvent.eventId)
            eObj.put("bandId", regBand.bandId)
            eObj.put("festivalId", regEvent.festivalId)
            eObj.put("type", orig.type.name)
            eObj.put("status", "SCHEDULED")
            eObj.put("dayDate", festivalDate)
            eObj.put("startTime", start.toString())
            eObj.put("endTime", end.toString())
            eObj.put("stage", orig.stage)
            eObj.put("sources", JSONArray())
            events2026Array.put(eObj)
        }

        val year2026Obj = JSONObject()
        year2026Obj.put("festivalId", "rhz-2026")
        year2026Obj.put("year", 2026)
        year2026Obj.put("name", "ROCKHARZ 2026")
        year2026Obj.put("startDate", "2026-07-01")
        year2026Obj.put("endDate", "2026-07-04")
        year2026Obj.put("timeZone", "Europe/Berlin")
        year2026Obj.put("programStatus", "ARCHIVED")
        year2026Obj.put("bandIds", JSONArray(registry.getAllBands().map { it.bandId }))
        year2026Obj.put("eventIds", JSONArray(registry.getAllEvents().map { it.eventId }))
        year2026Obj.put("themePresetId", "theme_rockharz_2026")
        year2026Obj.put("dataVersion", 1)
        year2026Obj.put("sources", JSONArray())
        year2026Obj.put("events", events2026Array)

        val festival2026Json = year2026Obj.toString(2)
        val festival2026Bytes = festival2026Json.toByteArray(Charsets.UTF_8)
        val festival2026Sha = FestivalDataPackageValidator.computeSha256(festival2026Bytes)

        val officialSources2027 = JSONArray().apply {
            put(JSONObject().apply {
                put("sourceId", "src_rhz_2027_official_bands")
                put("sourceName", "ROCKHARZ Festival - Offizielle Bands 2027")
                put("url", "https://www.rockharz-festival.com/bands")
            })
            put(JSONObject().apply {
                put("sourceId", "src_rhz_2027_daily_split")
                put("sourceName", "ROCKHARZ Festival - Tagesaufteilung 2027")
                put("url", "https://www.rockharz-festival.com/tagesaufteilung-und-tagestickets-fuer-das-rockharz-2027")
            })
            put(JSONObject().apply {
                put("sourceId", "src_rhz_2027_festival_abc")
                put("sourceName", "ROCKHARZ Festival - Infos ABC")
                put("url", "https://www.rockharz-festival.com/infos/festival-abc")
            })
        }

        // 5. Erstelle 2027-Jahresdatei
        val year2027Obj = JSONObject()
        year2027Obj.put("festivalId", "rhz-2027")
        year2027Obj.put("year", 2027)
        year2027Obj.put("name", "ROCKHARZ 2027")
        year2027Obj.put("startDate", "2027-07-07")
        year2027Obj.put("endDate", "2027-07-10")
        year2027Obj.put("timeZone", "Europe/Berlin")
        year2027Obj.put("programStatus", "PARTIALLY_SCHEDULED")
        year2027Obj.put("bandIds", JSONArray(bandIds2027))
        year2027Obj.put("eventIds", JSONArray(eventIds2027))
        year2027Obj.put("themePresetId", FestivalThemeCatalog.ROCKHARZ_2027.themeId)
        year2027Obj.put("dataVersion", 1)
        year2027Obj.put("publishedAt", "2026-11-19T00:00:00Z")
        year2027Obj.put("sources", officialSources2027)
        year2027Obj.put("events", events2027Array)

        val festival2027Json = year2027Obj.toString(2)
        val festival2027Bytes = festival2027Json.toByteArray(Charsets.UTF_8)
        val festival2027Sha = FestivalDataPackageValidator.computeSha256(festival2027Bytes)

        // 6. Erstelle Manifest
        val manifestObj = JSONObject()
        manifestObj.put("schemaVersion", 1)
        manifestObj.put("latestYear", 2027)

        val yearsArr = JSONArray()
        yearsArr.put(JSONObject().apply {
            put("festivalId", "rhz-2027")
            put("year", 2027)
            put("dataVersion", 1)
            put("dataUrl", "json/festival_2027.json")
            put("checksumSha256", festival2027Sha)
        })
        yearsArr.put(JSONObject().apply {
            put("festivalId", "rhz-2026")
            put("year", 2026)
            put("dataVersion", 1)
            put("dataUrl", "json/festival_2026.json")
            put("checksumSha256", festival2026Sha)
        })

        manifestObj.put("years", yearsArr)
        val manifestJson = manifestObj.toString(2)

        // 7. Themes (Jahresdesigns 2027, 2026 + 4 alternative Presets)
        val themesArr = serializeThemePresets(FestivalThemeCatalog.mainPackagePresets())
        val themesJson = themesArr.toString(2)

        // 8. Changelog
        val changelogArr = JSONArray()
        val changelogJson = changelogArr.toString(2)

        val registryJson = updatedRegistry.toJsonString()

        val filesMap = linkedMapOf(
            "manifest.json" to manifestJson.toByteArray(Charsets.UTF_8),
            "bands.json" to bandsJson.toByteArray(Charsets.UTF_8),
            "themes.json" to themesJson.toByteArray(Charsets.UTF_8),
            "id_registry.json" to registryJson.toByteArray(Charsets.UTF_8),
            "changelog.json" to changelogJson.toByteArray(Charsets.UTF_8),
            "json/festival_2026.json" to festival2026Bytes,
            "json/festival_2027.json" to festival2027Bytes
        )
        loadPilotBandImageFiles(pilotImagesByBand, listOf(File("src/main/assets"), File("app/src/main/assets"))).forEach { (rel, bytes) ->
            filesMap[rel] = bytes
        }

        val checksumsMap = filesMap.mapValues { FestivalDataPackageValidator.computeSha256(it.value) }

        return GeneratedPackage(files = filesMap, checksums = checksumsMap)
    }

    fun serializeThemePresets(presets: List<ThemePreset>): JSONArray {
        val themesArr = JSONArray()
        for (preset in presets) {
            val themeObj = JSONObject()
            themeObj.put("themeId", preset.themeId)
            themeObj.put("name", preset.name)
            if (preset.festivalYearRef != null) {
                themeObj.put("festivalYearRef", preset.festivalYearRef)
            } else {
                themeObj.put("festivalYearRef", JSONObject.NULL)
            }
            themeObj.put("lightColors", JSONObject().apply {
                put("background", preset.lightColors.background)
                put("surface", preset.lightColors.surface)
                put("primaryText", preset.lightColors.primaryText)
                put("secondaryText", preset.lightColors.secondaryText)
                put("accent", preset.lightColors.accent)
                put("warning", preset.lightColors.warning)
                put("error", preset.lightColors.error)
            })
            themeObj.put("darkColors", JSONObject().apply {
                put("background", preset.darkColors.background)
                put("surface", preset.darkColors.surface)
                put("primaryText", preset.darkColors.primaryText)
                put("secondaryText", preset.darkColors.secondaryText)
                put("accent", preset.darkColors.accent)
                put("warning", preset.darkColors.warning)
                put("error", preset.darkColors.error)
            })
            themesArr.put(themeObj)
        }
        return themesArr
    }

    fun loadCuratedBandProfiles(): Map<String, JSONObject> {
        val researchDir = listOf(
            File("docs/band_research"),
            File("../docs/band_research")
        ).find { it.isDirectory }
            ?: throw IllegalStateException("Kuratiertes Bandrecherche-Verzeichnis 'docs/band_research' nicht gefunden.")

        val result = linkedMapOf<String, JSONObject>()
        for (fileName in listOf("band_profiles_2025.json", "band_profiles_2026.json", "band_profiles_2027.json")) {
            val file = File(researchDir, fileName)
            check(file.exists()) { "Erwartete Kandidatendatei '${file.absolutePath}' fehlt." }
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val bandId = obj.getString("bandId")
                check(!result.containsKey(bandId)) { "Doppelte Band-ID '$bandId' in kuratierten Kandidatendateien." }
                result[bandId] = obj
            }
        }
        return result
    }

    /**
     * Lädt ausschließlich rechtlich und visuell freigegebene Bandfotos (`status == "VERIFIED"`)
     * aus dem dauerhaften Bildregister (`docs/band_research/band_image_registry.json`) mit
     * Rückfall auf `pilot_band_images.json`. Ungeprüfte, abgelehnte oder widerrufene Einträge
     * werden strikt ignoriert.
     */
    fun loadVerifiedBandImagesFromRegistry(allowedScopes: Set<String>): Map<String, List<JSONObject>> {
        val researchDir = listOf(
            File("docs/band_research"),
            File("../docs/band_research")
        ).find { it.isDirectory }
            ?: throw IllegalStateException("Kuratiertes Bandrecherche-Verzeichnis 'docs/band_research' nicht gefunden.")

        val registryFile = File(researchDir, "band_image_registry.json")
        if (!registryFile.exists()) {
            return loadPilotBandImages(allowedScopes)
        }
        val root = JSONObject(registryFile.readText(Charsets.UTF_8))
        val bandsArr = root.optJSONArray("bands") ?: return emptyMap()

        val result = linkedMapOf<String, MutableList<JSONObject>>()
        for (i in 0 until bandsArr.length()) {
            val bandObj = bandsArr.getJSONObject(i)
            if (bandObj.optString("status", "") != "VERIFIED") continue
            val bandId = bandObj.getString("bandId")
            val approvedArr = bandObj.optJSONArray("approvedImages") ?: continue
            for (j in 0 until approvedArr.length()) {
                val raw = approvedArr.getJSONObject(j)
                val scope = raw.optString("scope", "")
                if (scope !in allowedScopes) continue
                val mver = raw.optJSONObject("mediaVerification") ?: continue
                if (mver.optString("status", "") != "VERIFIED") continue
                val schemaImg = JSONObject().apply {
                    put("imageId", raw.getString("imageId"))
                    put("imageType", raw.optString("imageType", "PHOTO"))
                    put("url", raw.getString("url"))
                    if (!raw.isNull("title")) put("title", raw.getString("title"))
                    if (!raw.isNull("caption")) put("caption", raw.getString("caption"))
                    if (!raw.isNull("author")) put("author", raw.getString("author"))
                    if (!raw.isNull("sourceUrl")) put("sourceUrl", raw.getString("sourceUrl"))
                    if (!raw.isNull("localAssetPath")) put("localAssetPath", raw.getString("localAssetPath"))
                    if (!raw.isNull("checksum")) put("checksum", raw.getString("checksum"))
                    if (!raw.isNull("mimeType")) put("mimeType", raw.getString("mimeType"))
                    if (!raw.isNull("width")) put("width", raw.getInt("width"))
                    if (!raw.isNull("height")) put("height", raw.getInt("height"))
                    if (!raw.isNull("fileSizeBytes")) put("fileSizeBytes", raw.getLong("fileSizeBytes"))
                    if (!raw.isNull("focalBiasY")) put("focalBiasY", raw.getDouble("focalBiasY"))
                    if (!raw.isNull("license")) put("license", JSONObject(raw.getJSONObject("license").toString()))
                    put("mediaVerification", JSONObject(mver.toString()))
                }
                result.getOrPut(bandId) { mutableListOf() }.add(schemaImg)
            }
        }
        return result
    }

    fun loadPilotBandImages(allowedScopes: Set<String>): Map<String, List<JSONObject>> {
        val researchDir = listOf(
            File("docs/band_research"),
            File("../docs/band_research")
        ).find { it.isDirectory }
            ?: throw IllegalStateException("Kuratiertes Bandrecherche-Verzeichnis 'docs/band_research' nicht gefunden.")

        val pilotFile = File(researchDir, "pilot_band_images.json")
        if (!pilotFile.exists()) return emptyMap()
        val root = JSONObject(pilotFile.readText(Charsets.UTF_8))
        val arr = root.optJSONArray("pilotImages") ?: return emptyMap()

        val result = linkedMapOf<String, MutableList<JSONObject>>()
        for (i in 0 until arr.length()) {
            val raw = arr.getJSONObject(i)
            val scope = raw.optString("scope", "")
            if (scope !in allowedScopes) continue
            val bandId = raw.getString("bandId")
            val schemaImg = JSONObject().apply {
                put("imageId", raw.getString("imageId"))
                put("imageType", raw.optString("imageType", "PHOTO"))
                put("url", raw.getString("url"))
                if (!raw.isNull("title")) put("title", raw.getString("title"))
                if (!raw.isNull("caption")) put("caption", raw.getString("caption"))
                if (!raw.isNull("author")) put("author", raw.getString("author"))
                if (!raw.isNull("sourceUrl")) put("sourceUrl", raw.getString("sourceUrl"))
                if (!raw.isNull("localAssetPath")) put("localAssetPath", raw.getString("localAssetPath"))
                if (!raw.isNull("checksum")) put("checksum", raw.getString("checksum"))
                if (!raw.isNull("mimeType")) put("mimeType", raw.getString("mimeType"))
                if (!raw.isNull("width")) put("width", raw.getInt("width"))
                if (!raw.isNull("height")) put("height", raw.getInt("height"))
                if (!raw.isNull("fileSizeBytes")) put("fileSizeBytes", raw.getLong("fileSizeBytes"))
                if (!raw.isNull("focalBiasY")) put("focalBiasY", raw.getDouble("focalBiasY"))
                if (!raw.isNull("license")) put("license", JSONObject(raw.getJSONObject("license").toString()))
                if (!raw.isNull("mediaVerification")) put("mediaVerification", JSONObject(raw.getJSONObject("mediaVerification").toString()))
            }
            result.getOrPut(bandId) { mutableListOf() }.add(schemaImg)
        }
        return result
    }

    fun loadPilotBandImageFiles(
        pilotImagesByBand: Map<String, List<JSONObject>>,
        candidateAssetRoots: List<File>,
    ): Map<String, ByteArray> {
        val assetRoot = candidateAssetRoots.find { it.isDirectory }
            ?: throw IllegalStateException("Asset-Wurzelverzeichnis für Bandbilder nicht gefunden.")
        val result = linkedMapOf<String, ByteArray>()
        val relPaths = pilotImagesByBand.values
            .flatten()
            .mapNotNull { it.optString("localAssetPath", "").takeIf { p -> p.isNotBlank() } }
            .distinct()
            .sorted()
        for (rel in relPaths) {
            val f = File(assetRoot, rel)
            check(f.isFile) { "Referenzierte Pilot-Bilddatei '${f.absolutePath}' fehlt." }
            result[rel] = f.readBytes()
        }
        return result
    }

    fun applyCuratedProfile(target: JSONObject, curated: JSONObject) {
        if (!curated.isNull("countryCode")) {
            val cc = curated.optString("countryCode", "").trim()
            if (cc.isNotEmpty()) target.put("countryCode", cc)
        }
        if (!curated.isNull("country")) {
            val country = curated.optString("country", "").trim()
            if (country.isNotEmpty()) target.put("country", country)
        }
        if (!curated.isNull("foundedYear")) {
            target.put("foundedYear", curated.getInt("foundedYear"))
        }
        if (!curated.isNull("genre")) {
            val genre = curated.optString("genre", "").trim()
            if (genre.isNotEmpty()) target.put("genre", genre)
        }

        val subgenres = JSONArray()
        val curatedSub = curated.optJSONArray("subgenres")
        if (curatedSub != null) {
            for (i in 0 until curatedSub.length()) {
                val item = curatedSub.optString(i, "").trim()
                if (item.isNotEmpty()) subgenres.put(item)
            }
        }
        target.put("subgenres", subgenres)

        if (!curated.isNull("description")) {
            val desc = curated.optString("description", "").trim()
            if (desc.isNotEmpty()) target.put("description", desc)
        }
        if (!curated.isNull("trivia")) {
            val trivia = curated.optString("trivia", "").trim()
            if (trivia.isNotEmpty()) target.put("trivia", trivia)
        }
        if (!curated.isNull("spotifyId")) {
            val spId = curated.optString("spotifyId", "").trim()
            if (spId.isNotEmpty()) {
                target.put("spotifyId", spId)
                val spUrl = curated.optString("spotifyUrl", "").trim().ifEmpty {
                    "https://open.spotify.com/artist/$spId"
                }
                target.put("spotifyUrl", spUrl)
            }
        }
        if (!curated.isNull("musicBrainzId")) {
            val mbId = curated.optString("musicBrainzId", "").trim()
            if (mbId.isNotEmpty()) target.put("musicBrainzId", mbId)
        }
        if (!curated.isNull("wikidataId")) {
            val wdId = curated.optString("wikidataId", "").trim()
            if (wdId.isNotEmpty()) target.put("wikidataId", wdId)
        }
        target.put("images", JSONArray())

        val sources = JSONArray()
        val curatedSources = curated.optJSONArray("sources")
        if (curatedSources != null) {
            for (i in 0 until curatedSources.length()) {
                val s = curatedSources.getJSONObject(i)
                val sCopy = JSONObject()
                sCopy.put("sourceId", s.getString("sourceId"))
                sCopy.put("sourceName", s.getString("sourceName"))
                if (!s.isNull("url")) sCopy.put("url", s.getString("url"))
                if (!s.isNull("fetchedAt")) sCopy.put("fetchedAt", s.getString("fetchedAt"))
                sources.put(sCopy)
            }
        }
        target.put("sources", sources)
    }

    fun writePackageToAssetsDir(assetsDir: File) {
        val pkg = generatePackageFiles()
        for ((relPath, bytes) in pkg.files) {
            val file = File(assetsDir, relPath)
            file.parentFile?.mkdirs()
            file.writeBytes(bytes)
        }
    }

    private fun emojiToIsoCountryCode(emoji: String?): String? {
        if (emoji.isNullOrBlank()) return null
        return when (emoji) {
            "🇩🇪" -> "DE"
            "🇦🇹" -> "AT"
            "🇸🇪" -> "SE"
            "🇫🇮" -> "FI"
            "🇬🇧" -> "GB"
            "🇺🇸" -> "US"
            "🇮🇹" -> "IT"
            "🇵🇱" -> "PL"
            "🇳🇴" -> "NO"
            "🇦🇺" -> "AU"
            "🇨🇭" -> "CH"
            "🇯🇵" -> "JP"
            "🇨🇦" -> "CA"
            "🇧🇷" -> "BR"
            "🇩🇰" -> "DK"
            "🇫🇴" -> "FO"
            else -> {
                if (emoji.matches(Regex("^[A-Z]{2}$"))) {
                    emoji
                } else {
                    throw IllegalStateException("Nicht auflösbare Länderflagge/Emoji gefunden: '$emoji'")
                }
            }
        }
    }
}
