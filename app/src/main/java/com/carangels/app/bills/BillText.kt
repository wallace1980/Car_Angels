package com.carangels.app.bills

import com.carangels.app.data.CarArea
import com.carangels.app.data.DistanceUnit
import com.carangels.app.data.PageLayout
import com.carangels.app.data.PageSearch
import com.carangels.app.data.TextLine
import com.carangels.app.data.WorkKind
import com.carangels.app.state.CarAreas
import java.time.DateTimeException
import java.time.LocalDate
import java.util.Locale

/** One line of work, as found on a bill or in the words of the owner. */
data class WorkLine(val kind: WorkKind, val area: CarArea, val text: String)

/** What a bill says. Everything can be missing, because bills look different everywhere. The owner checks it all. */
data class ReadBill(
    val date: LocalDate? = null,
    val km: Int? = null,
    val totalCents: Long? = null,
    val currency: String = "",
    val garage: String = "",
    val work: List<WorkLine> = emptyList(),
)

/**
 * Reads the bill of a garage by its words, in the five languages of the app. This works without a model. A model can
 * complete the list of the work, but never the date, the distance or the total: those are only taken as printed.
 */
object BillText {
    private const val MAX_WORK = 40
    private const val MAX_LINE = 120

    /** Puts what stands at the same height on one line, so a part and its price belong together. */
    fun rows(lines: List<TextLine>): String {
        val rows = mutableListOf<MutableList<TextLine>>()
        for (line in lines.sortedBy { (it.top + it.bottom) / 2 }) {
            val row = rows.lastOrNull()?.takeIf { row ->
                val last = row.last()
                minOf(last.bottom, line.bottom) - maxOf(last.top, line.top) > minOf(last.height, line.height) / 2
            }
            if (row == null) rows += mutableListOf(line) else row += line
        }
        return rows.joinToString("\n") { row -> row.sortedBy { it.left }.joinToString(PageLayout.CELL) { it.text.trim() } }
    }

    fun read(text: String, unit: DistanceUnit, country: String?, today: LocalDate = LocalDate.now()): ReadBill {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val garage = garage(lines)
        // "Classic Motors Ltd" is no work on the motor.
        val body = if (garage.isEmpty()) text else lines.filterNot { garage in it }.joinToString("\n")
        return ReadBill(date(lines, country, today), km(lines, unit), total(lines), currency(text), garage, work(body, isBill = true))
    }

    /** The day and the odometer in the owner's own words, such as "oil change, 12/05/2026, 52,100 mi". */
    fun told(text: String, unit: DistanceUnit, country: String?, today: LocalDate = LocalDate.now()): Pair<LocalDate?, Int?> {
        // Each part alone, because "next service in 3,000 miles" says nothing about the rest.
        val parts = text.split(Regex("""[;\n]|[,.]\s""")).map { it.trim() }.filter { it.isNotEmpty() }
        return (date(parts, country, today) ?: date(listOf(text), country, today)) to km(parts, unit)
    }

    // Date

    private val NUMERIC = Regex("""(?<![\d./-])(\d{1,4})\s?([./-])\s?(\d{1,2})\s?\2\s?(\d{2,4})(?![\d/-])""")
    private val MONTHS: Map<String, Int> = listOf(Locale.ENGLISH, Locale.FRENCH, Locale.GERMAN, Locale.ITALIAN, Locale.forLanguageTag("es")).flatMap { locale ->
        java.time.Month.entries.map { it.getDisplayName(java.time.format.TextStyle.FULL, locale).lowercase() to it.value }
    }.toMap()
    private val WRITTEN = Regex("""(?<!\d)(\d{1,2})(?:er|st|nd|rd|th|\.|º|°)?\s+(?:de\s+)?(\p{L}{3,10})\.?,?\s+(?:de\s+|del\s+)?(\d{4})""")
    private val AMERICAN = Regex("""(\p{L}{3,10})\.?\s+(\d{1,2})(?:st|nd|rd|th)?,?\s+(\d{4})""")
    private val DATED = Regex("""(?<!\p{L})(?:date|dated|invoice|bill|facture|datum|rechnung|fecha|factura|data|fattura|le(?=\s\d))(?!\p{L})""", RegexOption.IGNORE_CASE)
    private val OTHER_DATE = Regex("""due|payable|échéance|règlement|fällig|zahlbar|vencimiento|scadenza|registration|mise en circ|1ère|immatric|erstzulass|matriculaci|immatricola|next|prochain|nächst|próxim|prossim|valid|birth""", RegexOption.IGNORE_CASE)

    private fun date(lines: List<String>, country: String?, today: LocalDate): LocalDate? {
        val found = lines.flatMapIndexed { index, line ->
            dates(line, country).filter { !it.isAfter(today) && it.year >= 1950 }.map { date ->
                val before = lines.getOrNull(index - 1).orEmpty()
                val score = when {
                    OTHER_DATE.containsMatchIn(line) -> -1
                    DATED.containsMatchIn(line) -> 2
                    DATED.containsMatchIn(before) && dates(before, country).isEmpty() -> 1
                    else -> 0
                }
                date to score
            }
        }
        val best = found.maxOfOrNull { it.second } ?: return null
        // A date that is only for something else, such as the first registration, is not the day of the work.
        return if (best < 0) null else found.filter { it.second == best }.maxOf { it.first }
    }

    private fun dates(line: String, country: String?): List<LocalDate> {
        fun date(year: Int, month: Int, day: Int): LocalDate? = try {
            LocalDate.of(if (year < 100) 2000 + year else year, month, day)
        } catch (_: DateTimeException) {
            null
        }
        val numeric = NUMERIC.findAll(line).mapNotNull {
            val (one, _, two, three) = it.destructured
            if (one.length == 4) return@mapNotNull date(one.toInt(), two.toInt(), three.toInt())
            if (one.length > 2 || three.length == 3) return@mapNotNull null
            // Only the United States write the month first.
            if (country == "US") date(three.toInt(), one.toInt(), two.toInt()) ?: date(three.toInt(), two.toInt(), one.toInt()) else date(three.toInt(), two.toInt(), one.toInt())
        }
        fun month(name: String) = MONTHS[name.lowercase()] ?: MONTHS.entries.firstOrNull { name.length >= 3 && it.key.startsWith(name.lowercase()) }?.value
        val written = WRITTEN.findAll(line).mapNotNull { month(it.groupValues[2])?.let { month -> date(it.groupValues[3].toInt(), month, it.groupValues[1].toInt()) } } +
            AMERICAN.findAll(line).mapNotNull { month(it.groupValues[1])?.let { month -> date(it.groupValues[3].toInt(), month, it.groupValues[2].toInt()) } }
        return (numeric + written).toList()
    }

    // Distance

    private const val GROUPED = """(\d{1,3}(?:[ .,'’\u00A0\u202F]\d{3})+|\d{3,7})(?![\d,.]*\d)"""
    private val NAMED_KM = Regex("""(?<!\p{L})(kilom[ée]trage|kilom[èe]tres|kilometerstand|km-?stand|laufleistung|kilometraje|kil[óo]metros|chilometr\p{L}*|percorrenza|mileage|odometer|speedo|compteur|km|kms|miles)(?!\p{L})[^\d\n]{0,18}$GROUPED""", RegexOption.IGNORE_CASE)
    private val KM_AFTER = Regex("""(?<![\d.,])$GROUPED\s?(kms?|miles?|mi)(?!\p{L})""", RegexOption.IGNORE_CASE)
    private val NEXT = Regex("""(?<!\p{L})(?:next|prochain|dans|every|tous les|nächst|alle|próxim|cada|prossim|ogni|garanti|warranty|gewähr)""", RegexOption.IGNORE_CASE)

    private fun km(lines: List<String>, unit: DistanceUnit): Int? {
        for (line in lines) {
            if (NEXT.containsMatchIn(line)) continue
            val (number, word) = NAMED_KM.find(line)?.let { it.groupValues[2] to it.groupValues[1] + line.substring(it.range.last + 1).take(7) }
                ?: KM_AFTER.find(line)?.let { it.groupValues[1] to it.groupValues[2] } ?: continue
            val value = number.filter(Char::isDigit).toInt()
            if (value !in 100..2_000_000) continue
            val printed = when {
                Regex("(?<!\\p{L})(?:miles?|mi)(?!\\p{L})", RegexOption.IGNORE_CASE).containsMatchIn(word) -> DistanceUnit.MILES
                Regex("(?<!\\p{L})(?:kms?|kilo|chilo|laufl|percorr)", RegexOption.IGNORE_CASE).containsMatchIn(word) -> DistanceUnit.KM
                else -> unit
            }
            return printed.toKm(value)
        }
        return null
    }

    // Money

    private val AMOUNT = Regex("""(?<![\d.,])(\d{1,3}(?:[ .,'’\u00A0\u202F]\d{3})+|\d+)[.,](\d{2})(?![\d%]|[.,]\d)""")
    private val TO_PAY = Regex("""ttc|net [àa] payer|[àa] payer|to pay|amount due|balance due|grand total|total due|inc(?:l|luding)?\.? vat|gesamtbetrag|rechnungsbetrag|endbetrag|zahlbetrag|brutto|total a pagar|importe total|total factura|totale (?:fattura|documento|da pagare)|da pagare|netto a pagare""", RegexOption.IGNORE_CASE)
    private val TOTAL = Regex("""(?<!\p{L})(?:total|totale|montant|summe|gesamt|importe|importo)(?!\p{L})""", RegexOption.IGNORE_CASE)
    private val PART_OF_TOTAL = Regex("""sous-?total|sub-?total|(?<!\p{L})h\.?t\.?(?!\p{L})|excl|zwischensumme|nettobetrag|(?<!\p{L})netto(?! a pagare)|subtotal|base imponible|imponibile|subtotale|t\.?v\.?a|vat(?!\p{L})|mwst|iva(?!\p{L})|main|labou?r|parts|pièces|arbeit|teile|mano|manodopera""", RegexOption.IGNORE_CASE)

    private fun total(lines: List<String>): Long? {
        fun amounts(line: String) = AMOUNT.findAll(line).map { it.groupValues[1].filter(Char::isDigit).toLong() * 100 + it.groupValues[2].toLong() }.toList()
        // The amount can stand on the line below its name.
        fun best(which: (String) -> Boolean) = lines.indices.filter { which(lines[it]) }.flatMap { index -> amounts(lines[index]).ifEmpty { lines.getOrNull(index + 1)?.let(::amounts).orEmpty() } }.maxOrNull()
        return best { TO_PAY.containsMatchIn(it) } ?: best { TOTAL.containsMatchIn(it) && !PART_OF_TOTAL.containsMatchIn(it) }
    }

    private fun currency(text: String): String = listOf(
        "EUR" to """€|(?<!\p{L})eur(?:os?)?(?!\p{L})""", "GBP" to """£|(?<!\p{L})gbp(?!\p{L})""", "CHF" to """(?<!\p{L})(?:chf|sfr)(?!\p{L})""", "USD" to """\$|(?<!\p{L})usd(?!\p{L})""",
    ).map { (code, sign) -> code to Regex(sign, RegexOption.IGNORE_CASE).findAll(text).count() }.filter { it.second > 0 }.maxByOrNull { it.second }?.first.orEmpty()

    // Garage

    private val COMPANY = Regex(
        """garage|(?<!\p{L})autos?(?!\p{L})|automobil|motors?(?!\p{L})|(?<!\p{L})(?:ltd|limited|llc|inc|sarl|sas|eurl|gmbh|ohg|e\.?k\.?|kg|s\.?r\.?l\.?|s\.?p\.?a\.?|s\.?l\.?|s\.?a\.?)(?!\p{L})|carross|carrozz|karosserie|atelier|workshop|officina|taller|werkstatt|classic|oldtimer|restaurat|mécanique|service cent""",
        RegexOption.IGNORE_CASE,
    )
    private val NO_NAME = Regex("""facture|invoice|rechnung|factura|fattura|client|customer|kunde|vehicle|véhicule|fahrzeug|devis|page|www|@|https?|tel\b|tél|date|datum|fecha|data""", RegexOption.IGNORE_CASE)

    /** The name of the garage stands at the top of its bill. */
    private fun garage(lines: List<String>): String {
        val cells = lines.take(10).flatMap { it.split(PageLayout.CELL) }.map { it.trim() }
        return cells.firstOrNull { COMPANY.containsMatchIn(it) && !NO_NAME.containsMatchIn(it) && it.count(Char::isLetter) >= 4 && it.length <= 60 }.orEmpty()
    }

    // Work

    private val ADVICE = Regex(
        """(?<!\p{L})(?:advis|recommend|suggest|will need|needs? (?:to be |replac|renew|attention)|to be (?:replaced|done|renewed|repaired|checked)|due soon|keep an eye|monitor|""" +
            """à (?:prévoir|remplacer|surveiller|faire|changer|contrôler|réparer|refaire)|prévoir|conseill|recommand|préconis|surveiller|""" +
            """recom(?:end|iend)|aconsej|(?:a|por|para) (?:sustituir|cambiar|reparar|revisar)|hay que|vigilar|conviene|""" +
            """consigli|raccomand|da (?:sostituire|cambiare|controllare|riparare|fare|prevedere)|tenere sotto|""" +
            """empfehl|empfohlen|demnächst|beobacht|muss(?!\p{L})|müssen|sollte|ist fällig|zu (?:ersetzen|erneuern))""",
        RegexOption.IGNORE_CASE,
    )
    private val REPAIR = Regex("""(?<!\p{L})(?:repair|weld|rebuil|rebor|refurb|overhaul|restor|respray|repaint|paint|répar|soud|réfection|rénov|refait|peint|repar|solda|reconstru|pint|ripar|salda|rigener|revisionat|vernic|reparier|instandsetz|schweiß|geschweißt|überhol|lackier)""", RegexOption.IGNORE_CASE)
    private val SERVICE = Regex(
        """(?<!\p{L})(?:oil (?:change|service)|(?:full|annual|minor|major|interim) service|servic|maintenance|clean|adjust|lubricat|greas|bleed|flush|topp?(?:ed)?[ -]up|align|balanc|recharg|tun(?:e|ing)|""" +
            """vidang|entretien|révis|nettoy|régl|graiss|purg|appoint|géométrie|parallélisme|équilibr|mise au point|""" +
            """cambio (?:de )?aceite|mantenimiento|limpi|ajust|engras|purga|alinea|equilibr|puesta a punto|""" +
            """cambio olio|tagliando|manutenzione|puli(?:zia|to|ta)|registr|regola|ingrass|spurg|convergenza|messa a punto|""" +
            """öl ?wechsel|wartung|inspektion|reinig|gereinigt|einstell|eingestellt|schmier|geschmiert|entlüft|vermess|auswucht)""",
        RegexOption.IGNORE_CASE,
    )
    private val REPLACE = Regex(
        """(?<!\p{L})(?:replac|renew|new(?!\p{L})|fitted|fit(?!\p{L})|supplied|chang|swap|exchang|install|remplac|neufs?(?!\p{L})|neuves?(?!\p{L})|échang|pose(?!\p{L})|posé|mont[ée]|fournitur|""" +
            """sustitu|cambi|reemplaz|nuev|montaj|sostitu|nuov|montagg|ersetz|ersatz|erneuer|austausch|ausgetauscht|gewechselt|wechsel|neue?[rsnm]?(?!\p{L})|eingebaut|einbau)""",
        RegexOption.IGNORE_CASE,
    )
    private val CHECK = Regex("""(?<!\p{L})(?:check|inspect|test|road test|diagnos|measur|contrôl|vérif|essai|mesur|comprob|revis|prueba|verific|controll|prova|prüf|geprüft|kontroll|probefahrt|fehlersuche)""", RegexOption.IGNORE_CASE)

    /** @param usual what a text without such a word stands for */
    fun kind(text: String, usual: WorkKind): WorkKind = when {
        ADVICE.containsMatchIn(text) -> WorkKind.ADVISED
        REPAIR.containsMatchIn(text) -> WorkKind.REPAIRED
        // "Oil change" is a service, "changed the pads" a new part.
        SERVICE.find(text)?.range?.first.let { service -> service != null && REPLACE.find(text)?.range?.first.let { it == null || service <= it } } -> WorkKind.SERVICED
        REPLACE.containsMatchIn(text) -> WorkKind.REPLACED
        CHECK.containsMatchIn(text) -> WorkKind.CHECKED
        else -> usual
    }

    /** Lines about the garage, the customer, the car or the money. */
    private val NO_WORK = Regex(
        """www\.|https?:|@|(?<!\p{L})(?:t[ée]l|tel|phone|fax|mobile|siret|siren|rcs|ape|naf|capital|iban|bic|swift|vat|tva|t\.v\.a|mwst|ust|iva|p\.?iva|cif|nif|hrb|steuer|page|seite|pagina|página|bank|banque|payment|paiement|règlement|zahlung|pago|pagamento|""" +
            """client|customer|kunde|cliente|address|adresse|dirección:|indirizzo|facture|invoice|rechnung|factura|fattura|devis|quote|angebot|registration|immatriculation|kennzeichen|matrícula|targa|vin|chassis (?:no|n°|number)|châssis n|fahrgestell|telaio|bastidor|""" +
            """marque|make|modèle|model|modell|modelo|modello|véhicule|vehicle|fahrzeug|vehículo|veicolo|total|totale|summe|gesamt|conditions?|garantie|warranty|garantía|garanzia|gewährleistung|merci|thank you|gracias|grazie|danke|désignation|description|bezeichnung|descripción|descrizione|""" +
            """mileage|odometer|kilom[ée]trage|kilometerstand|km-stand|kilometraje|chilometraggio|recycling|environmental|éco-?participation|entsorgung|opening|horaires|öffnungszeiten)(?!\p{L})""",
        RegexOption.IGNORE_CASE,
    )
    private val LABOUR = Regex("""(?<!\p{L})(?:main[- ]d['’][œo]e?uvre|m\.?o\.?(?!\p{L})|labou?r|mano de obra|manodopera|arbeitslohn|arbeitszeit|forfait|pauschal\p{L}*)\s*(?::|-|–|pour|for|für|para|per)?\s*""", RegexOption.IGNORE_CASE)
    private val VIN = Regex("""(?<![A-Z0-9])(?=[A-Z0-9]*\d)[A-HJ-NPR-Z0-9]{17}(?![A-Z0-9])""", RegexOption.IGNORE_CASE)

    /** "C2N3885", "4 0.25" and "45,00 €" are numbers of the garage, not words about the work. */
    private val EDGE = Regex("""^(?:[-–•*·+]|\d{1,3}(?:[.,]\d{1,2})?\s?(?:x|×|pcs?|stk|st|pièces?|uds?|pz)?\s|(?=\S*\d)[A-Z0-9][A-Z0-9./-]{4,}\s)+""", RegexOption.IGNORE_CASE)
    private val END = Regex("""(?:\s+(?:[€£$]?\d[\d.,'’]*[€£$%]?|€|£|\$|eur|gbp|chf|usd|x|h|hrs?|std|stk|st|pcs?|u|uds?|pz|ea))+$""", RegexOption.IGNORE_CASE)

    /** Numbers that identify the car never go to the model. */
    fun withoutNumbers(text: String, own: List<String>): String =
        own.filter { it.isNotBlank() }.fold(VIN.replace(text, "")) { rest, number -> rest.replace(number.trim(), "", ignoreCase = true) }

    /**
     * The work that [text] names, each line with the section of the car it is about.
     *
     * @param isBill false for the words of the owner, which are only about the work
     */
    fun work(text: String, isBill: Boolean): List<WorkLine> {
        val found = mutableListOf<WorkLine>()
        for (line in text.lines()) {
            if (isBill && (NO_WORK.containsMatchIn(line) || VIN.containsMatchIn(line))) continue
            val words = if (isBill) line.split(PageLayout.CELL).filter { cell -> cell.count(Char::isLetter) >= 4 }.joinToString(" ") else line
            // The heading of a list: "Replaced: pads, discs and brake fluid".
            for (sentence in if (isBill) listOf(words) else words.split(Regex("""(?<=[.;!?])\s+"""))) {
                val clean = clean(sentence)
                val usual = kind(clean, WorkKind.REPLACED)
                for (part in parts(clean)) {
                    val area = CarAreas.find(part) ?: continue
                    if (part.count(Char::isLetter) < 4) continue
                    val item = WorkLine(kind(part, usual), area, part.take(MAX_LINE).replaceFirstChar(Char::uppercase))
                    if (found.none { isSame(it, item) }) found += item
                }
            }
        }
        return found.take(MAX_WORK)
    }

    private val CAPITAL_O = Regex("""(?<=\p{Ll})(?<!Mc|Mac)O(?=\p{Ll})""")

    fun clean(line: String): String {
        var text = LABOUR.replace(line.replace(PageLayout.CELL, " ").replace(Regex("\\s+"), " ").trim(), "").trim()
        text = EDGE.replace("$text ", "").trim()
        // Text recognition often takes a small o for a capital one.
        text = CAPITAL_O.replace(text, "o")
        return END.replace(text, "").trim().trim('-', '–', ':', '|', '.', ',', ';', '*').trim()
    }

    /** "Pads, discs and brake fluid" is three things, when each of them is known alone. */
    private fun parts(sentence: String): List<String> {
        val (head, rest) = Regex("""^([^:,]{3,40}):\s+(.+)$""").find(sentence)?.destructured?.let { (head, rest) -> head to rest } ?: ("" to sentence)
        val parts = rest.split(Regex(""",\s+|;\s+|\s\+\s|\s(?:and|et|y|e|und|&)\s""")).map { it.trim() }.filter { it.isNotEmpty() }
        // "Front brake discs and pads" is one job.
        if (head.isEmpty() && parts.size == 2 && CarAreas.find(parts[0]) == CarAreas.find(parts[1])) return listOf(sentence)
        return if (parts.size > 1 && parts.all { CarAreas.find(it) != null }) parts else if (head.isNotEmpty() && parts.size == 1 && CarAreas.find(rest) != null) listOf(rest) else listOf(sentence)
    }

    fun isSame(one: WorkLine, other: WorkLine): Boolean {
        if ((one.kind == WorkKind.ADVISED) != (other.kind == WorkKind.ADVISED)) return false
        val first = PageSearch.forQuestion(one.text)
        val second = PageSearch.forQuestion(other.text)
        if (first.isEmpty || second.isEmpty) return one.text.equals(other.text, ignoreCase = true)
        return first.matches(other.text) == first.size || second.matches(one.text) == second.size
    }

    // The model

    fun instructions() = "You sort the lines of a garage bill. You never add work that is not in the text."

    /** @param text the bill without the numbers that identify the car */
    fun question(text: String, described: String): String = buildString {
        if (text.isNotBlank()) appendLine("Text of the bill, read by a machine, so letters can be wrong:\n$text\n")
        if (described.isNotBlank()) appendLine("What the owner wrote about it:\n$described\n")
        appendLine("List the work on the car. One line for each part or job, in the words of the text and in its language, without prices and article numbers. Begin each line with one of these words:")
        appendLine("REPLACED: a new part or new fluid")
        appendLine("REPAIRED: a part that was repaired, welded or painted")
        appendLine("SERVICED: cleaning, adjusting, greasing or regular service")
        appendLine("CHECKED: only looked at or tested")
        appendLine("ADVISED: not done yet, the garage says it has to be done")
        append("Leave out the garage, the customer, taxes and totals. When the text names no work, write NONE.")
    }

    private val SORTED = Regex("""^[\s*•#\d.)-]*(${WorkKind.entries.joinToString("|")})\s*[*_]*\s*[:|-]\s*(.+)$""", RegexOption.IGNORE_CASE)

    /** The lines of the model's answer that the text really has. */
    fun readAnswer(answer: String, source: String): List<WorkLine> {
        val all = answer.lines().mapNotNull { line ->
            val (kind, said) = SORTED.find(line)?.destructured ?: return@mapNotNull null
            val text = clean(said.replace("**", ""))
            val search = PageSearch.forQuestion(text)
            // Half of the words is enough, because the model corrects letters that were read wrong.
            if (text.count(Char::isLetter) < 4 || search.isEmpty || search.matches(source) * 2 < search.size + 1) return@mapNotNull null
            if (NO_WORK.containsMatchIn(text) && CarAreas.find(text) == null) return@mapNotNull null
            WorkLine(WorkKind.valueOf(kind.uppercase()), CarAreas.of(text), text.take(MAX_LINE).replaceFirstChar(Char::uppercase))
        }
        return all.fold(emptyList()) { kept, it -> if (kept.any { other -> isSame(other, it) }) kept else kept + it }
    }

    /** Both lists together. The one of the model reads better, the one of the rules is complete. */
    fun merge(model: List<WorkLine>, rules: List<WorkLine>): List<WorkLine> {
        val sorted = model.map { item ->
            // "Advised" decides whether something is done, and "replaced" on the bill is no matter of opinion: its words win.
            val advised = rules.any { it.kind == WorkKind.ADVISED && isSame(it.copy(kind = item.kind), item) }
            item.copy(kind = if (advised) WorkKind.ADVISED else kind(item.text, item.kind))
        }
        return (sorted + rules.filter { rule -> sorted.none { isSame(it, rule) } }).take(MAX_WORK)
    }
}
