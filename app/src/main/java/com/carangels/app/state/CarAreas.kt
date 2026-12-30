package com.carangels.app.state

import com.carangels.app.data.CarArea
import com.carangels.app.service.CarJob

/** Finds the section of the car that a text is about, in the five languages of the app. */
object CarAreas {
    /** The most particular words first: a "seat belt" is no drive belt, and the "wiper motor" is not the engine. */
    private val WORDS: List<Pair<CarArea, Regex>> = listOf(
        CarArea.EXTERIOR to """head ?light|head ?lamp|tail ?light|rear light|fog ?l(?:amp|ight)|indicator lamp|turn signal|bulbs?|windscreen|windshield|wipers?|wing mirror|door mirror|rear ?view mirror|mirrors?|window glass|bumper|chrome|grille|number plate|licen[cs]e plate|weather ?strip|""" +
            """phares?|feux?(?!\p{L})|clignotant|ampoules?|pare-brise|essuie-?glace|balais? d|rétroviseur|vitres?|lunette arrière|pare-chocs|calandre|plaque d['’]immat|joints? de (?:porte|vitre|pare-brise)|""" +
            """faros?|luces|bombillas?|intermitente|parabrisas|limpiaparabrisas|espejos?|retrovisor|cristal|luna |parachoques|matrícula|""" +
            """far[oi](?!\p{L})|fanal|lampadin|parabrezza|tergicristall|specch|vetr[oi]|paraurti|calandra|targa|""" +
            """scheinwerfer|rücklicht|blinker|glühlamp|glühbirne|windschutzscheibe|frontscheibe|scheibenwischer|wischerbl|wischermotor|außenspiegel|stoßstange|kühlergrill|kennzeichen""",
        CarArea.INTERIOR to """seats?(?!\p{L})|seat ?belts?|upholster|carpets?|dash ?board|head ?lin(?:er|ing)|door (?:card|trim)|interior|heater|air.?con(?:ditioning)?|(?<!\p{L})a/?c(?!\p{L})|radio|steering wheel|instrument|speedometer|cabin|pollen|""" +
            """sièges?|sellerie|ceintures?|moquette|tapis|tableau de bord|ciel de toit|garniture (?:de porte|intérieure)|intérieur|habitacle|chauffage|climatis|autoradio|volant(?! moteur)|compteur|""" +
            """asientos?|tapicer|cintur[oó]n|alfombr|salpicadero|interior|habitáculo|calefac|aire acondicionado|volante|cuadro de instrumentos|""" +
            """sedil|tappezzer|cintur[ae]|moquette|cruscotto|intern[oi]|abitacolo|riscaldament|climatizz|aria condizionata|autoradio|strument|""" +
            """sitz(?:e?(?!\p{L})|polster|bez[uü]g|heizung)|polster|sicherheitsgurt|teppich|armaturenbrett|dachhimmel|innenraum|innenausstattung|heizung|klima|autoradio|lenkrad|tacho""",
        CarArea.ELECTRICS to """batter|alternator|dynamo(?!meter)|generator|starter|wiring|harness|fuses?(?!\p{L})|relay|electric|sensor|control unit|(?<!\p{L})ecu(?!\p{L})|horn(?!\p{L})|switch(?:es)?(?!\p{L})|""" +
            """alternateur|démarreur|faisceau|fusible|relais|électri|capteur|sonde|calculateur|klaxon|interrupteur|contacteur|""" +
            """batería|alternador|dínamo|motor de arranque|arranque|cableado|relé|eléctric|centralita|claxon|interruptor|""" +
            """alternatore|motorino d['’]avviamento|cablaggio|fusibil|relè|elettric|sensor|centralina|interruttore|""" +
            """lichtmaschine|anlasser|kabelbaum|sicherung(?!s?gurt)|elektr|steuergerät|hupe|schalter(?!s?getriebe)""",
        CarArea.BRAKES to """brak|caliper|pads?(?!\p{L})|(?<!clutch )dis[ck]s(?!\p{L})|disques(?! d['’]embrayage)|discos(?! de embrague)|dischi(?! (?:della )?frizione)|drums?(?!\p{L})|tambours?(?!\p{L})|master cylinder|(?<!\p{L})abs(?!\p{L})|frein|étrier|plaquettes?|maître-cylindre|fren[oi]s?(?!\p{L})|pastillas?|pinzas?(?!\p{L})|pastigli|pinze?(?!\p{L})|brems""",
        CarArea.TYRES to """tyres?(?!\p{L})|tires?(?!\p{L})|wheel balanc|balancing|rims?(?!\p{L})|alloy wheel|pneus?(?!\p{L})|pneumatique|équilibrage|jantes?|neumátic|llantas?|equilibrad|gomme(?!\p{L})|pneumatici|cerchi|equilibratura|convergenza ruote|reifen|felgen?|auswucht""",
        CarArea.CHASSIS to """suspension|dampers?|shock absorb|springs?(?!\p{L})|bush(?:es|ings?)?(?!\p{L})|ball joint|track rod|tie rod|steering|wheel bearing|wheel alignment|alignment|subframe|anti-?roll|wishbone|control arm|(?<!\p{L})strut|""" +
            """amortisseur|ressorts?|silent-?bloc|rotule|direction|biellette|roulements? de roue|parallélisme|géométrie|train (?:avant|arrière)|triangle|berceau|crémaillère|""" +
            """suspensión|amortiguador|muelles?|rótula|dirección|rodamientos? de rueda|alineaci|paralelo|trapecio|cremallera|""" +
            """sospension|ammortizz|moll[ae](?!\p{L})|testin[ae]|sterzo|cuscinett[oi] (?:della )?ruota|convergenza|assetto|braccio|scatola guida|""" +
            """fahrwerk|stoßdämpfer|dämpfer|federn?(?!\p{L})|buchse|traggelenk|spurstange|lenkung|lenkgetriebe|radlager|achsvermessung|spureinstellung|querlenker|hilfsrahmen""",
        CarArea.GEARBOX to """gear ?box|transmission|clutch|differential|(?:rear|front) axle|final drive|prop(?:eller)? ?shaft|drive ?shaft|half ?shaft|cv (?:joint|boot)|(?:cv|constant)[ -]velocity|overdrive|torque converter|""" +
            """bo[iî]te (?:de vitesse|auto|manuelle|de transfert)|embrayage|différentiel|(?<!\p{L})pont(?!\p{L})|arbre de transmission|cardan|soufflets?|""" +
            """caja de cambios|embrague|diferencial|palier|transmisión|semiejes?|fuelle|""" +
            """scatola del cambio|cambio(?! (?:olio|gomme|filtr|past|cand))|frizione|differenziale|semiass|albero di trasmissione|cuffi[ae]|""" +
            """getriebe|kupplung|differential|hinterachse|vorderachse|kardan|antriebswelle|achsmanschette""",
        CarArea.BODYWORK to """rust|corros|body ?work|body ?shell|panel|sills?(?!\p{L})|rocker|floor|weld|paint|respray|dent(?:s|ed)?(?!\p{L})|scratch|polish|doors?(?!\p{L})|bonnet|hood|boot lid|trunk|tailgate|fenders?|wings?(?!\p{L})|under ?body|underseal|soft ?top|convertible top|sun ?roof|hinge|""" +
            """rouille|corrosion|carrosserie|tôle|tôlerie|bas de caisse|plancher|soudure|soudage|peinture|rayure|polissage|portes?(?!\p{L})|portières?|capot|coffre|hayon|ailes?(?!\p{L})|châssis|soubassement|capote|toit|""" +
            """óxido|corrosión|carrocería|chapa|estribo|suelo|soldadura|pintura|abolladura|arañazo|pulid|puertas?(?!\p{L})|capó|maletero|portón|aletas?|bajos|techo|""" +
            """ruggine|corrosione|carrozzeria|lamier|sottoporta|pianale|saldatur|vernic|ammaccatur|graffi|lucidatur|port[ae](?!\p{L})|portier|cofano|bagagliaio|portellone|parafang|sottoscocca|capote|tetto|""" +
            """(?<!\p{L})rost|korrosion|karosserie|blech|schweller|unterboden|schweiß|lackier|lack(?!\p{L})|delle|kratzer|politur|türe?n?(?!\p{L})|motorhaube|kofferraum|heckklappe|kotflügel|verdeck|schiebedach|dach(?!\p{L})""",
        CarArea.FLUIDS to """(?:oil|water|coolant|fluid|fuel) leaks?|fluids?|(?:fluid|oil) levels?|top(?:ped)?[ -]up|washer|fuites?(?! d['’]échap)|niveaux?(?!\p{L})|liquides?|lave-glace|fugas?|niveles|líquidos?|perdit[ae]|livell[oi]|liquid[oi]|undicht|flüssigkeit|ölverlust|(?:hydraulik|servo)öl|scheibenwaschanlage|""" +
            """(?:huile|aceite|olio)(?!\p{L})""",
        CarArea.ENGINE to """engine|motor|moteur|cylinder|culasse|culata|testata|zylinder|piston|kolben|cam ?shaft|crank ?shaft|valves?(?!\p{L})|soupapes?|válvul|valvol|ventil|carburett?|carburateur|carburador|carburator|vergaser|inject|iniett|inyec|einspritz|fuel|petrol|gasoline|essence|carburant|gasolina|combustible|benzin|kraftstoff|""" +
            """exhaust|muffler|silencer|catalytic|manifold|échappement|silencieux|pot catalytique|catalyseur|collecteur|escape(?!\p{L})|silenciador|catalizador|colector|scarico|marmitta|catalizzator|collettor|auspuff|krümmer|katalysator|""" +
            """radiator|radiateur|radiador|kühler|cooling|refroidiss|refrigera|raffredd|kühl|water pump|pompe à eau|bomba de agua|pompa (?:dell['’])?acqua|wasserpumpe|thermostat|termostat|coolant|durites?|manguitos?|manicott|schl[aä]uche?|hoses?(?!\p{L})|""" +
            """belts?(?!\p{L})|courroies?|correas?|cinghi[ae]|riemen|chain|chaîne|cadena|catena|steuerkette|gaskets?|oil seal|joints?(?!\p{L})|juntas?|guarnizion|dichtung|simmerring|spark|bougies?|bujías?|candel|zündkerz|ignition|allumage|encendido|accensione|zünd|turbo|air filter|filtre à air|""" +
            """filtro (?:de |dell['’])?ari?[ae]|luftfilter|""" +
            """culbuteur""",
    ).map { (area, words) -> area to Regex("(?<!\\p{L})(?:$words)", RegexOption.IGNORE_CASE) }

    /** German joins words, so there the word can begin in the middle of another. */
    private val JOINED = listOf(
        CarArea.BRAKES to Regex("brems", RegexOption.IGNORE_CASE), CarArea.TYRES to Regex("reifen", RegexOption.IGNORE_CASE), CarArea.GEARBOX to Regex("getriebe|kupplung", RegexOption.IGNORE_CASE),
        CarArea.CHASSIS to Regex("dämpfer|lager(?!\\p{L})|lenk", RegexOption.IGNORE_CASE), CarArea.BODYWORK to Regex("schweiß|blech|lackier", RegexOption.IGNORE_CASE),
        CarArea.ENGINE to Regex("motor|dichtung|kühler|riemen", RegexOption.IGNORE_CASE), CarArea.FLUIDS to Regex("öl(?!\\p{L})", RegexOption.IGNORE_CASE),
    )

    fun of(job: CarJob): CarArea = when (job) {
        CarJob.ENGINE_OIL, CarJob.OIL_FILTER, CarJob.COOLANT, CarJob.BRAKE_FLUID, CarJob.GEARBOX_OIL, CarJob.AXLE_OIL -> CarArea.FLUIDS
        CarJob.AIR_FILTER, CarJob.FUEL_FILTER, CarJob.SPARK_PLUGS, CarJob.TIMING_BELT, CarJob.VALVES, CarJob.IGNITION, CarJob.DRIVE_BELTS -> CarArea.ENGINE
        CarJob.BRAKES -> CarArea.BRAKES
        CarJob.TYRES -> CarArea.TYRES
        CarJob.CHASSIS_GREASE -> CarArea.CHASSIS
        CarJob.BATTERY -> CarArea.ELECTRICS
    }

    /** The section [text] names, or null when it names none. */
    fun find(text: String): CarArea? = CarJob.of(text)?.let(::of)
        ?: WORDS.firstOrNull { (_, words) -> words.containsMatchIn(text) }?.first
        ?: JOINED.firstOrNull { (_, words) -> words.containsMatchIn(text) }?.first

    /** Every section [text] can mean. Brake fluid belongs to the fluids and to the brakes. */
    fun all(text: String): Set<CarArea> = (WORDS.filter { (_, words) -> words.containsMatchIn(text) }.map { it.first } + CarJob.entries.filter { it.isNamedIn(text) }.map(::of)).toSet().ifEmpty { setOfNotNull(find(text)) }

    fun of(text: String): CarArea = find(text) ?: CarArea.GENERAL
}
