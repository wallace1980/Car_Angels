package com.carangels.app.service

import androidx.annotation.StringRes
import com.carangels.app.R
import com.carangels.app.notes.StepAction

/** "Oil filter", "oil pump" and "oil seal" are parts, not the oil. */
private const val NOT_A_PART = """(?![ -]?(?:filter|cleaner|pump|cooler|seal|pan|pressure|level|leak))"""

/** An interval a workshop uses when the manual says nothing. Either can be null, not both. */
data class Usual(val km: Int?, val months: Int?)

/**
 * The services no car should miss, most important first. The timetable puts them at the top, and the search looks for
 * each of them by name, because manuals print many of them outside the service chart.
 *
 * @param title the name in the timetable, which this class also recognises
 * @param words the beginnings of its names in the five languages of the app
 * @param pages words for the full-text search. A star stands for any ending.
 * @param isChange something is renewed. "Check the oil level" is not an oil change.
 * @param old the usual interval for cars before [CLASSIC], and for cars of unknown age
 * @param new the usual interval for later cars. Null when they do not have the part.
 * @param everyCar false when some cars do not have the part, so the owner has to confirm it
 */
enum class CarJob(
    @StringRes val title: Int,
    private val words: String,
    val pages: String,
    val isChange: Boolean,
    private val old: Usual?,
    private val new: Usual?,
    val everyCar: Boolean = true,
    private val except: String = "",
) {
    ENGINE_OIL(
        R.string.job_engine_oil,
        """engine oil$NOT_A_PART|motor oil$NOT_A_PART|oil change|oil service|change oil$NOT_A_PART|crank ?case oil|sump oil|lube oil|(?:drain|refill|empty|renew oil in)\p{L}*(?: and \p{L}+)?(?: the)? (?:engine|engine sump|oil sump|sump|crank ?case)(?!\p{L}| (?:coolant|cooling|block|water))|oil (?:and|&|\+) (?:oil )?filter|(?:chang|replac|renew|drain)\p{L}*(?: and \p{L}+)?(?: the)?(?: old)? oil$NOT_A_PART|""" +
            """huile (?:du )?moteur|vidang|changer l['’]huile|huile et (?:le |du )?filtre|aceite (?:del |de )?motor|cambi\p{L}* (?:de |del |el )?aceite|aceite y (?:el )?filtro|""" +
            """olio (?:del )?motore|(?:cambi|sostitu)\p{L}* (?:l['’]|dell['’]|di )?\s?olio|olio e (?:il )?filtro|motor(?:en)?öl(?!-?(?:filter|kühler|pumpe|stand))|öl ?wechsel|öl(?: und (?:öl)?filter)? wechseln|öl und (?:öl)?filter""",
        "oil OR vidange* OR huile* OR aceite* OR olio* OR ol OR motorol* OR olwechsel*",
        isChange = true, old = Usual(5_000, 12), new = Usual(10_000, 12),
        except = """gear ?box|transmission|transaxle|differential|axle|final drive|transfer|overdrive|steering|brake|bo[iî]te|(?<!\p{L})pont(?!\p{L})|différentiel|direction|frein|refroid|(?<!\p{L})caja|diferencial|dirección|puente|(?<!\p{L})ponte(?!\p{L})|""" +
            """del cambio(?! )|del cambio$|olio cambio|cambio automatico|differenziale|sterzo|getriebe|achs|lenk|damper|hydraul""",
    ),
    OIL_FILTER(
        R.string.job_oil_filter,
        """oil[ -]?filter|oil cleaner|oil (?:and|&|\+) (?:oil )?filter|filtres? (?:à|a) (?:air et (?:à )?)?huile|huile et (?:le |du )?filtre|filtro (?:de |del )?aceite|aceite (?:del motor )?y (?:el )?filtro|""" +
            """filtro (?:dell['’]\s?|di )?olio|olio (?:motore )?e (?:il )?filtro|öl-?filter|öl und (?:öl)?filter""",
        "filter* OR filtre* OR filtro* OR olfilter*",
        isChange = true, old = null, new = null, // Changed together with the oil.
        except = """gear ?box|transmission|bo[iî]te|getriebe""",
    ),
    AIR_FILTER(
        R.string.job_air_filter,
        """air[ -]?(?:cleaner|filter)|air intake filter|filtres? (?:à|a) air|filtro (?:de |del )?aire|filtro (?:dell['’]\s?|d['’]|di )?aria|luft-?filter""",
        "air* OR aire OR aria OR luftfilter*",
        isChange = true, old = Usual(15_000, 24), new = Usual(30_000, 36),
        except = """cabin|pollen|habitacle|habitáculo|abitacolo|innenraum""",
    ),
    FUEL_FILTER(
        R.string.job_fuel_filter,
        """(?:fuel|petrol|gasoline|gas|diesel)(?: line| pump| system)?[ -]?(?:filter|strainer)|filtres? (?:à|a) (?:essence|carburant|gazole|gas-?oil)|filtro (?:de |del )?(?:combustible|gasolina|gasóleo|carburante)|""" +
            """filtro (?:della |di )?(?:benzina|gasolio)|(?:kraftstoff|benzin|diesel)-?filter""",
        "fuel* OR petrol* OR gasolin* OR essence* OR carburant* OR combustible* OR benzin* OR kraftstoff*",
        isChange = true, old = Usual(15_000, 24), new = Usual(40_000, 48),
    ),
    SPARK_PLUGS(
        R.string.job_spark_plugs,
        """spark(?:ing)?[ -]?plugs?(?! (?:lead|wire|cable))|bougies?(?! de préchauff)(?!\p{L})|buj[ií]as?(?!\p{L})|candel[ae](?!tt)(?!\p{L})|zündkerze""",
        "spark* OR bougie* OR bujia* OR candel* OR zundkerz*",
        isChange = true, old = Usual(15_000, 24), new = Usual(40_000, 48),
    ),
    COOLANT(
        R.string.job_coolant,
        """coolant|anti-?freeze|cooling system|liquide de refroidissement|antigel|circuit de refroidissement|refrigerante|anticongelante|liquido (?:di )?raffreddamento|antigelo|kühlmittel|kühlflüssigkeit|kühlwasser|frostschutz""",
        "coolant* OR antifreeze* OR cooling OR refroidiss* OR antigel* OR refrigerante* OR anticongelante* OR raffreddament* OR kuhl* OR frostschutz*",
        isChange = true, old = Usual(null, 24), new = Usual(null, 48),
    ),
    BRAKE_FLUID(
        R.string.job_brake_fluid,
        """brake (?:and clutch )?(?:hydraulic )?fluid|hydraulic (?:brake )?fluid|liquides? (?:de |des )?freins?|l[ií]quido (?:de |de los )?frenos?|liquido (?:dei |per |di )?freni|bremsflüssigkeit""",
        "brake* OR hydraulic* OR frein* OR freno* OR freni OR bremsflussigkeit*",
        isChange = true, old = Usual(null, 24), new = Usual(null, 24),
    ),
    GEARBOX_OIL(
        R.string.job_gearbox_oil,
        """(?:gear ?box|transmission|transaxle|overdrive) (?:oil|fluid|lubricant)|(?:oil|fluid|lubricant) (?:in|of|for)(?: the)? (?:gear ?box|transmission|transaxle)|""" +
            """(?:chang|drain|replac|renew|refill)\p{L}*(?: and \p{L}+)?(?: the)? (?:manual |automatic )?(?:gear ?box|transmission|transaxle)|huile (?:de |pour )?(?:la )?bo[iî]te|vidang\p{L}* (?:de |la )*bo[iî]te|""" +
            """aceite (?:de |del )?(?:la )?(?:caja|transmisión|cambio)|olio (?:del )?cambio|getriebeöl""",
        "gearbox* OR transmission* OR transaxle* OR gear OR boite* OR caja* OR cambio* OR getriebe*",
        isChange = true, old = Usual(30_000, 48), new = Usual(60_000, 60),
    ),
    AXLE_OIL(
        R.string.job_axle_oil,
        """(?:axle|differential|final drive|hypoid) (?:oil|lubricant)|(?:oil|lubricant) (?:in|of|for)(?: the)? (?:rear axle|axle|differential|final drive)|(?:chang|drain|replac|renew|refill)\p{L}*(?: and \p{L}+)?(?: the)? (?:rear axle|differential|final drive)|""" +
            """huile (?:de |du |pour )?(?:pont|différentiel)|vidang\p{L}* (?:du |le )?(?:pont|différentiel)|aceite (?:del )?(?:diferencial|puente)|olio (?:del )?(?:differenziale|ponte)|(?:hinterachs|differential|achs)-?(?:getriebe)?öl|öl (?:der |des |im |in der )(?:hinterachs|achs|differential)""",
        "axle* OR differential* OR pont OR diferencial* OR puente* OR differenziale* OR hinterachs* OR achs*",
        isChange = true, old = Usual(30_000, 48), new = Usual(60_000, 60), everyCar = false,
    ),
    TIMING_BELT(
        R.string.job_timing_belt,
        """(?:timing|cam|camshaft|toothed)[ -]?(?:drive )?belts?|courroies? (?:de |crantées? )(?:la )?(?:distribution)?|correas? de (?:la )?distribución|cinghi[ae] (?:di |della )?distribuzione|cinghi[ae] dentat[ae]|zahnriemen|steuerriemen""",
        "belt* OR courroie* OR correa* OR cinghia* OR zahnriemen*",
        isChange = true, old = Usual(40_000, 48), new = Usual(80_000, 60), everyCar = false,
        except = """ventil|alternat|génér""",
    ),
    VALVES(
        R.string.job_valves,
        """valve (?:clearance|lash|adjust)|tappets?|(?:adjust|check|set)\p{L}*(?: the)? valves?|jeu (?:aux|des|de) (?:soupapes|culbuteurs)|(?:régl|contrôl)\p{L}* (?:les |des )?(?:soupapes|culbuteurs)|culbuteurs|""" +
            """(?:holgura|reglaje) de (?:las )?válvulas|taqués?|gioco (?:delle )?valvole|(?:registr|regol)\p{L}* (?:le |delle )?valvole|punterie|ventilspiel|ventile (?:ein|nach)stell""",
        "valve* OR tappet* OR soupape* OR culbuteur* OR valvula* OR taque* OR valvol* OR punterie* OR ventil*",
        isChange = false, old = Usual(10_000, 12), new = null, everyCar = false,
    ),
    IGNITION(
        R.string.job_ignition,
        """contact[ -]?(?:breaker )?points?|breaker points?|distributor|ignition (?:points|timing)|rupteurs?|vis platinées?|allumeur|point d['’]allumage|avance à l['’]allumage|platinos|delco|encendido|puntine|spinterogeno|anticipo|unterbrecher|zündzeitpunkt|zündverteiler""",
        "ignition* OR distributor* OR breaker* OR allumage* OR allumeur* OR rupteur* OR platinos* OR encendido* OR puntine* OR spinterogeno* OR unterbrecher* OR zund*",
        isChange = false, old = Usual(10_000, 12), new = null, everyCar = false,
    ),
    DRIVE_BELTS(
        R.string.job_drive_belts,
        """(?:fan|drive|alternator|generator|v|auxiliary|accessory)[ -]?belts?|belt tension|(?:check|adjust|inspect)\p{L}*(?: the)? belts?|courroies?|correas?|cinghi[ae]|keil(?:rippen)?riemen""",
        "belt* OR courroie* OR correa* OR cinghi* OR keilriemen* OR riemen*",
        isChange = false, old = Usual(10_000, 12), new = Usual(20_000, 12),
        except = """timing|cam(?:shaft)?[ -]?belt|toothed|distribu|dentat|crantée""",
    ),
    BRAKES(
        R.string.job_brakes,
        """brake (?:pad|lining|shoe|disc|drum|system|wear|adjust|hose|line|pipe)|brakes|front brake|rear brake|plaquettes?|freins|garnitures? de frein|pastillas?|frenos|pastiglie|freni|bremsbel[aä]g|bremsen|bremsanlage|bremsscheibe|bremsbacke""",
        "brake* OR frein* OR freno* OR freni OR brems*",
        isChange = false, old = Usual(10_000, 12), new = Usual(15_000, 12),
        except = """fluid|liquid|líquid|flüssigkeit""",
    ),
    TYRES(
        R.string.job_tyres,
        """tyres?(?!\p{L})|tires?(?!\p{L})|rotate(?: the)? wheels|wheel rotation|pneus?(?!\p{L})|pneumatiques|neumáticos?|gomme(?!\p{L})|pneumatici|reifen""",
        "tyre* OR tire OR tires OR pneu* OR neumatico* OR gomme OR reifen*",
        isChange = false, old = Usual(null, 3), new = Usual(null, 3),
    ),
    CHASSIS_GREASE(
        R.string.job_chassis_grease,
        """chassis lub|lubricate(?: the)? (?:chassis|steering|suspension|front)|grease (?:points|nipples|fittings|all|the|front|king|propeller)|graissage|graisse(?:r|urs)|engras|ingrass|abschmier|schmiernippel|fahrgestell""",
        "greas* OR lubricat* OR graiss* OR engras* OR ingrass* OR abschmier* OR schmier*",
        isChange = false, old = Usual(5_000, 6), new = null, everyCar = false,
    ),
    BATTERY(
        R.string.job_battery,
        """batter(?:y|ies)(?!\p{L})|batteries?(?!\p{L})|batería|batteria|electrolyte""",
        "battery OR batteries OR batterie* OR bateria* OR batteria*",
        isChange = false, old = Usual(null, 6), new = Usual(null, 12),
    ),
    ;

    private val pattern = Regex("(?<!\\p{L})(?:$words)", RegexOption.IGNORE_CASE)
    private val exception = if (except.isEmpty()) null else Regex(except, RegexOption.IGNORE_CASE)

    /** All names stand for the same work. Brakes are different: their pads, hoses and drums are looked at one by one. */
    val isOneJob get() = isChange || this in setOf(DRIVE_BELTS, VALVES, BATTERY, CHASSIS_GREASE)

    /** Whether [text] names this job. */
    fun isNamedIn(text: String): Boolean = pattern.containsMatchIn(text) && exception?.containsMatchIn(text) != true

    fun usualFor(year: Int?): Usual? = if (year == null || year < CLASSIC) old else new

    companion object {
        const val CLASSIC = 1985

        private val CHANGE = Regex(
            """(?<!\p{L})(?:chang|replac|renew|drain|refill|new |fit |flush|remplac|vidang|renouvel|purg|rinc|cambi|sustitu|reemplaz|vaci|renov|sostitu|scaric|svuot|rinnov|ersetz|erneuer|austausch|ablass)|wechsel""",
            RegexOption.IGNORE_CASE,
        )
        private val CHECK = Regex(
            """(?<!\p{L})(?:check|inspect|examin|clean|wash|top|level|test|adjust|look|contrôl|vérif|nettoy|niveau|appoint|régl|complét|comprob|revis|limpi|nivel|verific|controll|puli|livell|rabbocc|ispezion|prüf|kontroll|reinig|nachfüll|auffüll|säuber)|(?:öl|flüssigkeits)?stand(?!\p{L})""",
            RegexOption.IGNORE_CASE,
        )

        /** "Check the oil level" or "Clean the air filter", with nothing about renewing it. */
        fun isOnlyCheck(title: String): Boolean = CHECK.containsMatchIn(title) && !CHANGE.containsMatchIn(title)

        fun asksForChange(text: String): Boolean = CHANGE.containsMatchIn(text)

        /** "Air filter": the name of a part without a word that says what to do with it. */
        fun saysNoAction(title: String): Boolean = !CHECK.containsMatchIn(title) && !CHANGE.containsMatchIn(title) && StepAction.of(title) == StepAction.OTHER

        /** Every essential service a title stands for. "Change the oil and the oil filter" is two. */
        fun all(title: String): List<CarJob> = entries.filter { it.isNamedIn(title) && !(it.isChange && isOnlyCheck(title)) }

        /** The most important service a title stands for, or null when it is none of these. */
        fun of(title: String): CarJob? = all(title).firstOrNull()
    }
}
