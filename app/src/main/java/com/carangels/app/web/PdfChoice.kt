package com.carangels.app.web

import com.carangels.app.data.Car
import java.text.Normalizer

/** @param page the title of the web page that links to the PDF */
data class PdfLink(val url: String, val title: String, val page: String)

/** Decides which PDFs of a website are technical documents for one car. */
class PdfChoice(car: Car) {
    private val names = words("${car.make} ${car.model}").filter { it.length > 1 }
    private val year = car.year?.toString()

    /** The page title only counts for the car's name: a page called "Manuals" can link to anything. */
    fun isWanted(pdf: PdfLink): Boolean = score(ownText(pdf)) > 0

    fun isUnwanted(pdf: PdfLink): Boolean = score(ownText(pdf)) < 0

    /** Documents that name this car come first, in case the garage fills up. */
    fun closeness(pdf: PdfLink): Int {
        val text = words("${ownText(pdf)} ${pdf.page}")
        return names.count { it in text } * 2 + if (year != null && year in text) 1 else 0
    }

    private fun ownText(pdf: PdfLink) = "${pdf.title} ${pdf.url.substringAfterLast('/')}"

    companion object {
        private val TECHNICAL = (
            "manual handbook workshop repair service servicing maintenance technical wiring diagram schematic electrical engine " +
                "gearbox transmission carburettor carburetor carb brake brakes parts torque specification specifications specs data " +
                "tuning overhaul rebuild restoration lubrication ignition suspension steering cooling fuel bulletin adjustment " +
                "manuel atelier reparation entretien notice revue technique schema electrique moteur boite freins pieces reglage " +
                "vidange couples graissage werkstatthandbuch reparatur wartung betriebsanleitung handbuch schaltplan motor getriebe " +
                "bremsen teile officina manutenzione riparazione impianto motore freni taller mantenimiento reparacion"
            ).split(" ").toSet()
        private val OTHER = (
            "brochure newsletter magazine membership member minutes agenda invoice privacy terms cookies menu calendar event events " +
                "insurance advertising press flyer sponsor registration booking entry gdpr adhesion statuts tarif " +
                "conditions satzung datenschutz programme program results"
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

        fun question(car: Car, batch: List<PdfLink>): String = buildString {
            appendLine("Which of these PDF files are probably technical, repair, maintenance or parts documents for a ${car.identity.ifEmpty { "car" }}?")
            appendLine("Leave out club paperwork, adverts and documents about other subjects.")
            batch.forEachIndexed { index, pdf -> appendLine("${index + 1}. ${pdf.title.take(80)} (on the page: ${pdf.page.take(60)})") }
        }

        /** Zero-based positions from an answer such as "1, 3". */
        fun numbers(answer: String, count: Int): List<Int> =
            Regex("\\d+").findAll(answer).mapNotNull { it.value.toIntOrNull() }.filter { it in 1..count }.map { it - 1 }.distinct().toList()
    }
}
