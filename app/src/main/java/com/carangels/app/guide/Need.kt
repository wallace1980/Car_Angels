package com.carangels.app.guide

import androidx.annotation.StringRes
import com.carangels.app.R
import com.carangels.app.data.PageSearch
import com.carangels.app.data.SpecField
import com.carangels.app.notes.NoteRow
import com.carangels.app.notes.NoteText
import java.text.Normalizer

/**
 * A value without which a job cannot be done right. The card always has a row for each of them. When no page gives it,
 * the row sends the owner to the manual, so nobody starts without knowing that a torque is missing.
 *
 * @param words what the manual calls it. Alternatives are separated by `|`. [PageSearch] knows many words of the trade in
 *   all languages. One that begins with `~` must be there as it is, apart from accents.
 * @param spec the detail of the car that already answers it
 */
enum class Need(@StringRes val label: Int, private val words: String, private val kind: Kind, val spec: SpecField? = null) {
    OIL_GRADE(R.string.need_oil_grade, "engine oil|oil grade", Kind.OIL, SpecField.ENGINE_OIL),
    OIL_QUANTITY(R.string.need_oil_quantity, "engine oil|oil filter|sump capacity|oil capacity|~with filter|~incl. filter|~avec filtre|~con filtro|~mit filter|~filterwechsel|~capacité d'huile|~contenance|~capacidad de aceite|~capacità olio|~ölfüllmenge|~füllmenge", Kind.VOLUME),
    DRAIN_PLUG(R.string.need_drain_plug, "sump plug|oil drain plug|~drain plug|~bouchon de vidange|~bouchon du carter|~tapón de vaciado|~tapón del cárter|~tappo di scarico|~tappo coppa|~ablassschraube", Kind.TORQUE),
    PLUG_TYPE(R.string.need_plug_type, "spark plug", Kind.PLUG, SpecField.SPARK_PLUGS),
    PLUG_GAP(R.string.need_plug_gap, "spark plug gap|plug gap|electrode gap|~écartement des électrodes|~separación de electrodos|~distanza elettrodi|~distanza degli elettrodi|~elektrodenabstand", Kind.LENGTH),
    PLUG_TORQUE(R.string.need_plug_torque, "spark plug", Kind.TORQUE),
    COOLANT_QUANTITY(R.string.need_coolant_quantity, "coolant|cooling system|~circuit de refroidissement|~circuito de refrigeración|~circuito di raffreddamento|~kühlsystem", Kind.VOLUME),
    COOLANT_TYPE(R.string.need_coolant_type, "coolant|antifreeze", Kind.COOLANT, SpecField.COOLANT),
    BRAKE_FLUID_TYPE(R.string.need_brake_fluid_type, "brake fluid|hydraulic fluid", Kind.BRAKE_FLUID, SpecField.BRAKE_FLUID),
    BLEED_NIPPLE(R.string.need_bleed_nipple, "bleed nipple|bleed screw|~vis de purge|~purgador|~vite di spurgo|~entlüfter|~entlüftungsschraube|~entlüftungsnippel", Kind.TORQUE),
    GEARBOX_OIL_GRADE(R.string.need_gear_oil_grade, "gearbox|transmission", Kind.OIL, SpecField.GEARBOX_OIL),
    GEARBOX_OIL_QUANTITY(R.string.need_gear_oil_quantity, "gearbox|transmission", Kind.VOLUME),
    GEARBOX_PLUGS(R.string.need_gear_plugs, "gearbox plug|transmission plug|~bouchon de niveau|~bouchon de remplissage|~tapón de llenado|~tappo di riempimento|~einfüllschraube|~kontrollschraube", Kind.TORQUE),
    AXLE_OIL_GRADE(R.string.need_gear_oil_grade, "axle|differential|final drive|~pont arrière|~différentiel|~diferencial|~differenziale|~hinterachse|~achsantrieb", Kind.OIL),
    AXLE_OIL_QUANTITY(R.string.need_gear_oil_quantity, "axle|differential|final drive|~pont arrière|~différentiel|~diferencial|~differenziale|~hinterachse|~achsantrieb", Kind.VOLUME),
    AXLE_PLUGS(R.string.need_gear_plugs, "axle plug|differential plug|final drive plug|~bouchon du pont|~bouchon de remplissage|~tapón del diferencial|~tappo del differenziale|~einfüllschraube", Kind.TORQUE),
    TENSIONER(R.string.need_tensioner, "tensioner|~tendeur|~galet tendeur|~tensor|~tenditore|~spannrolle|~riemenspanner", Kind.TORQUE),
    CRANK_BOLT(R.string.need_crank_bolt, "crankshaft pulley|crankshaft bolt|~poulie de vilebrequin|~vis de vilebrequin|~polea del cigüeñal|~puleggia dell'albero motore|~kurbelwellenschraube|~kurbelwellenrad", Kind.TORQUE),
    BELT_TENSION(R.string.need_belt_tension, "belt tension|belt deflection|belt", Kind.LENGTH),
    INLET_GAP(R.string.need_inlet_gap, "inlet valve|intake valve|inlet|intake|~admission|~admisión|~aspirazione|~einlass|~einlaß", Kind.LENGTH),
    EXHAUST_GAP(R.string.need_exhaust_gap, "exhaust valve|exhaust|~échappement|~escape|~scarico|~auslass|~auslaß", Kind.LENGTH),
    POINTS_GAP(R.string.need_points_gap, "contact points|points gap|contact breaker|dwell|~vis platinées|~rupteur|~platinos|~puntine|~unterbrecher|~schließwinkel", Kind.LENGTH),
    IGNITION_TIMING(R.string.need_ignition_timing, "ignition timing|ignition advance|~avance à l'allumage|~calage de l'allumage|~avance del encendido|~puesta a punto del encendido|~anticipo|~zündzeitpunkt|~frühzündung", Kind.ANGLE),
    PAD_LIMIT(R.string.need_pad_limit, "brake pad|pad lining|~plaquette|~pastilla|~pastigli|~belag", Kind.LENGTH),
    DISC_LIMIT(R.string.need_disc_limit, "disc thickness|brake disc|~épaisseur du disque|~espesor del disco|~spessore del disco|~scheibendicke|~bremsscheibe", Kind.LENGTH),
    LINING_LIMIT(R.string.need_lining_limit, "brake lining|brake shoe|~garniture|~forro|~zapata|~guarnizion|~ceppi|~ganasc|~bremsbacke|~trommelbelag", Kind.LENGTH),
    DRUM_LIMIT(R.string.need_drum_limit, "brake drum", Kind.LENGTH),
    WHEEL_NUTS(R.string.need_wheel_nuts, "wheel nut|wheel bolt", Kind.TORQUE),
    CALIPER_BOLTS(R.string.need_caliper_bolts, "caliper", Kind.TORQUE),
    PRESSURE_FRONT(R.string.need_pressure_front, "front", Kind.PRESSURE),
    PRESSURE_REAR(R.string.need_pressure_rear, "rear", Kind.PRESSURE),
    IDLE_SPEED(R.string.need_idle_speed, "idle speed|idling|~ralenti|~ralentí|~minimo|~leerlauf", Kind.SPEED),
    FLOAT_LEVEL(R.string.need_float_level, "float level|float height|float|~flotteur|~flotador|~galleggiante|~schwimmer", Kind.LENGTH),
    HUB_NUT(R.string.need_hub_nut, "hub nut|axle nut|~écrou de moyeu|~tuerca del buje|~dado del mozzo|~achsmutter|~nabenmutter|~radlagermutter", Kind.TORQUE),
    END_FLOAT(R.string.need_end_float, "end float|bearing play|hub bearing|~jeu axial|~juego axial|~gioco assiale|~axialspiel|~radlagerspiel", Kind.LENGTH),
    PEDAL_PLAY(R.string.need_pedal_play, "clutch pedal|clutch play|~garde d'embrayage|~garde à la pédale|~juego del embrague|~gioco della frizione|~kupplungsspiel", Kind.LENGTH),
    NOTCHES(R.string.need_notches, "hand brake|parking brake|~handbrake|~frein à main|~frein de stationnement|~freno de mano|~freno de estacionamiento|~freno a mano|~handbremse|~feststellbremse", Kind.NOTCHES),
    PUMP_BOLTS(R.string.need_pump_bolts, "water pump|~pompe à eau|~bomba de agua|~pompa acqua|~pompa dell'acqua|~wasserpumpe", Kind.TORQUE),
    OPENING_TEMPERATURE(R.string.need_opening_temperature, "thermostat|~termostat", Kind.TEMPERATURE),
    HOUSING_BOLTS(R.string.need_housing_bolts, "thermostat|water outlet|~termostat", Kind.TORQUE),
    DISC_RUNOUT(R.string.need_disc_runout, "disc runout|disc run-out|~run-out|~runout|~voile|~alabeo|~svergolamento|~seitenschlag|~scheibenschlag", Kind.LENGTH),
    BRAKE_UNION(R.string.need_brake_union, "brake pipe|brake union|union|~raccord|~racor|~raccordo|~überwurfmutter", Kind.TORQUE),
    DAMPER_BOLTS(R.string.need_damper_bolts, "damper|shock absorber", Kind.TORQUE),
    CHARGE_VOLTAGE(R.string.need_charge_voltage, "alternator|charging|regulator|~alternateur|~dynamo|~alternador|~alternatore|~lichtmaschine|~ladespannung", Kind.VOLTAGE),
    STARTER_BOLTS(R.string.need_starter_bolts, "starter|~démarreur|~motor de arranque|~motorino d'avviamento|~anlasser", Kind.TORQUE),
    PRESSURE_PLATE(R.string.need_pressure_plate, "pressure plate|clutch cover|~mécanisme d'embrayage|~plato de presión|~spingidisco|~druckplatte", Kind.TORQUE),
    BELL_HOUSING(R.string.need_bell_housing, "bell housing|gearbox engine|~cloche|~campana|~campana del cambio|~getriebeglocke|~getriebe an motor", Kind.TORQUE),
    FUEL_PRESSURE(R.string.need_fuel_pressure, "fuel pressure|fuel pump", Kind.PRESSURE),
    HEAD_BOLTS(R.string.need_head_bolts, "cylinder head|~vis de culasse|~tornillos de culata|~viti testata|~viti della testata|~zylinderkopfschraube|~head bolt|~head nut", Kind.TORQUE),
    ;

    /** @param inText grades and types have no unit, so they are looked for in the lines of a page */
    private enum class Kind(val pattern: Regex, val inText: Boolean = false) {
        TORQUE(Regex("(?!)")),
        LENGTH(Regex("""\d\s?(?:mm|cm|in|inch(?:es)?)$""", RegexOption.IGNORE_CASE)),
        VOLUME(Regex("""\d\s?(?:lit(?:re|er|ro)s?|litri|ml|cl|l)$""", RegexOption.IGNORE_CASE)),
        PRESSURE(Regex("""\d\s?(?:bar|psi|kPa)$""", RegexOption.IGNORE_CASE)),
        SPEED(Regex("""\d\s?(?:rpm|tr/min|U/min)$""", RegexOption.IGNORE_CASE)),
        ANGLE(Regex("""\d\s?°$""")),
        TEMPERATURE(Regex("""\d\s?°\s?[CF]$""")),
        VOLTAGE(Regex("""\d\s?V$""")),
        OIL(Regex("""(?<![\p{L}\d])(?:SAE\s?\d{2,3}(?:W(?:[-/]\d{2})?)?|\d{1,2}W\s?[-/]?\s?\d{2,3}|ATF(?: [A-Z]+)?|(?:hypoid )?EP\s?\d{2})(?![\p{L}\d])""", RegexOption.IGNORE_CASE), inText = true),
        COOLANT(Regex("""(?<![\p{L}\d])(?:G ?1[1-3]|G ?48|OAT|HOAT|IAT|\d{2}\s?%)(?![\p{L}\d])"""), inText = true),
        BRAKE_FLUID(Regex("""(?<![\p{L}\d])(?:DOT\s?\d(?:\.\d)?|LHM|LHS)(?![\p{L}\d])""", RegexOption.IGNORE_CASE), inText = true),
        PLUG(Regex("""(?<!\p{L})(?:NGK|Champion|Bosch|Beru|Denso|KLG|Lodge|Motorcraft|AC|Marelli)\s(?=[A-Z0-9-]*\d)[A-Z0-9-]{2,12}(?![\p{L}\d])"""), inText = true),
        NOTCHES(Regex("""\d{1,2}(?:\s?(?:-|–|to|à|a|bis)\s?\d{1,2})?\s(?:notch(?:es)?|clicks?|crans?|clics?|dientes|muescas|scatti|denti|Rasten|Zähne)(?!\p{L})""", RegexOption.IGNORE_CASE), inText = true),
    }

    private val names by lazy { words.split('|').filterNot { it.startsWith('~') }.map(PageSearch::forQuestion) }
    private val phrases by lazy { words.split('|').filter { it.startsWith('~') }.map { plain(it.drop(1)) } }

    private fun isNamedIn(text: String) = names.any { !it.isEmpty && it.matches(text) == it.size } || plain(text).let { said -> phrases.any { it in said } }

    private fun fits(value: String): Boolean = value.split(" / ").any { if (kind == Kind.TORQUE) NoteRow("", it).torque != null else kind.pattern.containsMatchIn(it.trim()) }

    /**
     * Where the pages give it.
     *
     * @param rows the values printed on each page, in the order of [pages]
     * @return the rows of the first page that has it, at most two, such as the values of two versions of the engine
     */
    fun find(pages: List<String>, rows: List<List<NoteRow>>): List<Pair<NoteRow, Int>> {
        for (index in pages.indices) {
            val found = if (kind.inText) {
                pages[index].lines().filter(::isNamedIn).mapNotNull { line -> kind.pattern.find(line)?.let { NoteRow("", it.value.trim()) } }
            } else {
                rows[index].filter { fits(it.value) && isNamedIn(it.name) }
            }
            if (found.isNotEmpty()) return found.distinct().take(2).map { it to index }
        }
        return emptyList()
    }

    companion object {
        private val ACCENT = Regex("\\p{Mn}+")

        private fun plain(text: String) = Normalizer.normalize(text.lowercase().replace('’', '\''), Normalizer.Form.NFD).replace(ACCENT, "")

        private val OF = mapOf(
            "ENGINE_OIL" to listOf(OIL_GRADE, OIL_QUANTITY, DRAIN_PLUG),
            "SPARK_PLUGS" to listOf(PLUG_TYPE, PLUG_GAP, PLUG_TORQUE),
            "COOLANT" to listOf(COOLANT_QUANTITY, COOLANT_TYPE),
            "BRAKE_FLUID" to listOf(BRAKE_FLUID_TYPE, BLEED_NIPPLE),
            "GEARBOX_OIL" to listOf(GEARBOX_OIL_GRADE, GEARBOX_OIL_QUANTITY, GEARBOX_PLUGS),
            "AXLE_OIL" to listOf(AXLE_OIL_GRADE, AXLE_OIL_QUANTITY, AXLE_PLUGS),
            "TIMING_BELT" to listOf(TENSIONER, CRANK_BOLT, BELT_TENSION),
            "VALVES" to listOf(INLET_GAP, EXHAUST_GAP),
            "IGNITION" to listOf(POINTS_GAP, IGNITION_TIMING),
            "DRIVE_BELTS" to listOf(BELT_TENSION),
            "BRAKES" to listOf(PAD_LIMIT, DISC_LIMIT, WHEEL_NUTS),
            "BRAKE_PADS" to listOf(CALIPER_BOLTS, PAD_LIMIT, WHEEL_NUTS),
            "BRAKE_SHOES" to listOf(LINING_LIMIT, DRUM_LIMIT, WHEEL_NUTS),
            "TYRES" to listOf(PRESSURE_FRONT, PRESSURE_REAR, WHEEL_NUTS),
            "CARBURETTOR" to listOf(IDLE_SPEED, FLOAT_LEVEL),
            "HAND_BRAKE" to listOf(NOTCHES),
            "WHEEL_BEARINGS" to listOf(HUB_NUT, END_FLOAT, WHEEL_NUTS),
            "CLUTCH" to listOf(PEDAL_PLAY),
            "STEERING" to listOf(WHEEL_NUTS),
            "WATER_PUMP" to listOf(PUMP_BOLTS, COOLANT_QUANTITY),
            "THERMOSTAT" to listOf(OPENING_TEMPERATURE, HOUSING_BOLTS),
            "BRAKE_DISCS" to listOf(DISC_LIMIT, DISC_RUNOUT, CALIPER_BOLTS, WHEEL_NUTS),
            "BRAKE_CYLINDERS" to listOf(BRAKE_FLUID_TYPE, BLEED_NIPPLE, BRAKE_UNION),
            "DAMPERS" to listOf(DAMPER_BOLTS, WHEEL_NUTS),
            "ALTERNATOR" to listOf(CHARGE_VOLTAGE, BELT_TENSION),
            "STARTER" to listOf(STARTER_BOLTS),
            "CLUTCH_PLATE" to listOf(PRESSURE_PLATE, BELL_HOUSING, GEARBOX_OIL_QUANTITY),
            "FUEL_PUMP" to listOf(FUEL_PRESSURE),
            "HEAD_GASKET" to listOf(HEAD_BOLTS, COOLANT_QUANTITY),
        )

        /** "SAE 20W-50" and "DOT 4" are no tools. */
        fun isFluid(text: String) = listOf(Kind.OIL, Kind.COOLANT, Kind.BRAKE_FLUID).any { it.pattern.containsMatchIn(text) } || NoteText.MEASURE.findAll(text).any { Kind.VOLUME.pattern.containsMatchIn(it.value) }

        /** What the job of a [Procedure] cannot do without. */
        fun of(procedure: Procedure): List<Need> = OF[procedure.key].orEmpty()
    }
}
