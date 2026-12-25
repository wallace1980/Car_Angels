package com.carangels.app.web

import com.carangels.app.data.Car
import com.carangels.app.data.DocumentKind
import java.text.Normalizer

/** Decides which files of a website are technical material for one car. */
class FileChoice(car: Car) {
    private val names = words("${car.make} ${car.model}").filter { it.length > 1 }
    private val year = car.year?.toString()

    /**
     * True for a file that is surely technical. Its own title and file name decide. The title of the page also counts
     * for videos and linked pictures, which often have a meaningless name. It does not count for a PDF, because a page
     * called "Manuals" can link to anything.
     */
    fun isWanted(file: FoundFile): Boolean {
        val own = score(ownText(file))
        return own > 0 || (own == 0 && file.linked && file.kind != DocumentKind.PDF && score(file.page) > 0)
    }

    fun isUnwanted(file: FoundFile): Boolean = score(ownText(file)) < 0

    /** Files that name this car come first, then the most technical ones. */
    val bestFirst: Comparator<FoundFile> = compareByDescending(::closeness).thenByDescending { score(ownText(it)) }

    fun closeness(file: FoundFile): Int {
        val text = words("${ownText(file)} ${file.page}")
        return names.count { it in text } * 2 + if (year != null && year in text) 1 else 0
    }

    private fun ownText(file: FoundFile) = "${file.title} ${file.url.substringAfterLast('/')}"

    companion object {
        private val TECHNICAL = (
            "manual handbook workshop repair service servicing maintenance technical wiring diagram schematic electrical engine " +
                "gearbox transmission carburettor carburetor carb brake brakes parts torque specification specifications specs data " +
                "tuning overhaul rebuild restoration lubrication ignition suspension steering cooling fuel bulletin adjustment " +
                "manuel atelier reparation entretien notice revue technique schema electrique moteur boite freins pieces reglage " +
                "vidange couples graissage werkstatthandbuch reparatur wartung betriebsanleitung handbuch schaltplan motor getriebe " +
                "bremsen teile vergaser zundung elektrik fahrwerk kupplung anleitung technik technische daten " +
                "officina manutenzione riparazione impianto motore freni cambio frizione carburatore schema elettrico ricambi tecnica " +
                "taller mantenimiento reparacion frenos embrague carburador esquema electrico despiece piezas recambios tecnico"
            ).split(" ").toSet()
        private val OTHER = (
            "brochure newsletter magazine membership member minutes agenda invoice privacy terms cookies menu calendar event events " +
                "insurance advertising press flyer sponsor registration booking entry gdpr adhesion statuts tarif " +
                "conditions satzung datenschutz programme program results logo icon banner button header avatar portrait " +
                "socio socios soci iscrizione boletin rivista mitglied mitglieder"
            ).split(" ").toSet()

        /** Above zero for technical words, below for other paperwork. */
        fun score(text: String): Int {
            val words = words(text)
            return words.count { it in TECHNICAL } * 2 - words.count { it in OTHER } * 3
        }

        private fun words(text: String): List<String> =
            Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
                .split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

        const val INSTRUCTIONS = "You sort files for a car owner. You answer only with numbers separated by commas, or NONE."

        fun question(car: Car, batch: List<FoundFile>): String = buildString {
            appendLine("Which of these PDF files are probably technical, repair, maintenance or parts documents for a ${car.identity.ifEmpty { "car" }}?")
            appendLine("Leave out club paperwork, adverts and documents about other subjects.")
            batch.forEachIndexed { index, file -> appendLine("${index + 1}. ${file.title.take(80)} (on the page: ${file.page.take(60)})") }
        }

        /** Zero-based positions from an answer such as "1, 3". */
        fun numbers(answer: String, count: Int): List<Int> =
            Regex("\\d+").findAll(answer).mapNotNull { it.value.toIntOrNull() }.filter { it in 1..count }.map { it - 1 }.distinct().toList()
    }
}
