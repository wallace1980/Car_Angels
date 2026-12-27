package com.carangels.app.service

import com.carangels.app.AppLanguage
import com.carangels.app.ai.LlmEngine
import com.carangels.app.ai.answer
import com.carangels.app.data.Car
import com.carangels.app.data.GarageRepository
import com.carangels.app.data.SpecField
import com.carangels.app.data.SpecGroup
import com.carangels.app.web.WebResearch
import java.io.IOException
import java.net.URI

/**
 * A technical detail the assistant found.
 *
 * @param field null for the short description of the engine at the top of the form
 */
data class FoundSpec(val field: SpecField?, val value: String, val source: String, val fromWeb: Boolean)

class FoundSpecs(val specs: List<FoundSpec>, val webFailed: Throwable? = null)

/**
 * Fills in the technical details of a car from its documents and, when the owner allows it, from the web. The model only
 * copies: a value that is not printed on the page is dropped. Only the make, model and year leave the phone.
 */
class SpecFinder(private val garage: GarageRepository, private val web: WebResearch, private val llm: LlmEngine, private val language: () -> AppLanguage) {
    /**
     * @param wanted the fields that are still empty
     * @param progress called with the number of the part and how many there are
     */
    suspend fun find(car: Car, wanted: Set<SpecField>, needsEngine: Boolean, useWeb: Boolean, progress: (SpecGroup, Int, Int) -> Unit): FoundSpecs {
        val groups = SpecGroup.entries.mapNotNull { group -> SpecText.fields(group).filter { it in wanted }.takeIf { it.isNotEmpty() }?.let { group to it } }
        val found = mutableListOf<FoundSpec>()
        var failure: Throwable? = null
        groups.forEachIndexed { index, (group, fields) ->
            progress(group, index + 1, groups.size)
            val engine = needsEngine && group == SpecGroup.ENGINE
            val pages = garage.findPages(car.id, SpecText.words(group), forText = 3, extraPictures = 0, excerpt = PAGE_TEXT)
            if (pages.isNotEmpty()) {
                val sources = pages.map { "${it.document.title}, ${it.page.number}" to it.excerpt }
                found += ask(car, fields, engine, sources).map { (field, value, source) -> FoundSpec(field, value, source, fromWeb = false) }
            }
            val missing = fields.filter { field -> found.none { it.field == field } }
            val engineMissing = engine && found.none { it.field == null }
            if (useWeb && failure == null && (missing.isNotEmpty() || engineMissing)) {
                try {
                    val sources = web.read("${car.identity} ${SpecText.search(group)} specifications", SpecText.words(group), pages = 3, excerpt = PAGE_TEXT)
                        .filter { ServiceText.names(car.model, "${it.title} ${it.url} ${it.excerpt}") }
                        .map { "${it.title} (${URI(it.url).host})" to it.excerpt }
                    if (sources.isNotEmpty()) found += ask(car, missing, engineMissing, sources).map { (field, value, source) -> FoundSpec(field, value, source, fromWeb = true) }
                } catch (e: IOException) {
                    failure = e
                }
            }
        }
        return FoundSpecs(found, failure)
    }

    private suspend fun ask(car: Car, fields: List<SpecField>, engine: Boolean, sources: List<Pair<String, String>>): List<Triple<SpecField?, String, String>> {
        val answer = llm.answer(SpecText.INSTRUCTIONS, SpecText.question(car, fields, engine, sources.map { it.second }, language()), limit = 500)
        return SpecText.parse(answer, fields, engine, sources)
    }

    private companion object {
        const val PAGE_TEXT = 1500
    }
}

object SpecText {
    private const val ENGINE = "ENGINE"
    const val INSTRUCTIONS = "You copy technical data of cars from texts into a form. You never add a value that is not in the text."

    /** What the assistant may fill in. Paint, trim and dates belong to one single car, and no book knows them. */
    fun fields(group: SpecGroup): List<SpecField> = SpecField.entries.filter {
        it.group == group && !it.identifies && it !in setOf(SpecField.BUILD_DATE, SpecField.MARKET, SpecField.STEERING_SIDE, SpecField.PAINT_CODE, SpecField.TRIM_CODE)
    }

    /** What to look for in the documents. */
    fun words(group: SpecGroup): String = when (group) {
        SpecGroup.IDENTITY -> "body style coupe convertible saloon"
        SpecGroup.ENGINE -> "engine displacement capacity cc power bhp fuel carburettor ignition"
        SpecGroup.DRIVETRAIN -> "gearbox speeds final drive ratio axle"
        SpecGroup.CHASSIS -> "brakes disc drum suspension wheels tyres"
        SpecGroup.ELECTRICAL -> "battery voltage alternator generator"
        SpecGroup.SERVICE -> "oil capacity filter coolant brake fluid spark plugs"
        SpecGroup.FINISH -> "paint colour"
    }

    fun search(group: SpecGroup): String = when (group) {
        SpecGroup.IDENTITY -> "body"
        SpecGroup.ENGINE -> "engine"
        SpecGroup.DRIVETRAIN -> "gearbox final drive"
        SpecGroup.CHASSIS -> "brakes suspension tyres"
        SpecGroup.ELECTRICAL -> "battery alternator electrical"
        SpecGroup.SERVICE -> "oil capacity spark plugs fluids"
        SpecGroup.FINISH -> "colours"
    }

    fun question(car: Car, fields: List<SpecField>, engine: Boolean, texts: List<String>, language: AppLanguage): String = buildString {
        texts.forEachIndexed { index, text ->
            appendLine("Text ${index + 1}:")
            appendLine(text)
            appendLine()
        }
        appendLine("Fill in this form for a ${car.identity.ifEmpty { "car" }}${if (car.engine.isNotBlank()) " with the engine ${car.engine}" else ""}. Write one line for each field the texts answer, like this:")
        appendLine("FIELD | value | number of the text")
        appendLine("The fields are:")
        if (engine) appendLine("$ENGINE: size and type of the engine, such as 4.2 L straight six")
        fields.forEach { appendLine("${it.name}: ${it.name.lowercase().replace('_', ' ')}${HINTS[it]?.let { hint -> ", such as $hint" } ?: ""}") }
        append("Copy every number and unit exactly. Words in ${language.englishName}, at most eight for each value. Leave out a field when the texts do not give it for this car.")
    }

    private val HINTS = mapOf(
        SpecField.BODY_STYLE to "coupé", SpecField.ENGINE_CODE to "7E", SpecField.DISPLACEMENT to "4,235 cc", SpecField.POWER to "265 bhp at 5,400 rpm",
        SpecField.FUEL to "petrol 98 octane", SpecField.FUEL_SYSTEM to "three SU carburettors", SpecField.IGNITION to "contact points",
        SpecField.GEARBOX to "4-speed manual", SpecField.DRIVEN_WHEELS to "rear", SpecField.FINAL_DRIVE to "3.54:1", SpecField.FRONT_BRAKES to "discs 280 mm",
        SpecField.TYRES to "185 R 15", SpecField.VOLTAGE to "12 V negative earth", SpecField.CHARGING to "alternator 45 A", SpecField.ENGINE_OIL to "20W-50, 8.5 litres",
        SpecField.SPARK_PLUGS to "Champion N11Y", SpecField.COOLANT to "18 litres",
    )

    /** Keeps only values whose numbers, or for words at least one word, are printed in the text they are said to come from. */
    fun parse(answer: String, fields: List<SpecField>, engine: Boolean, sources: List<Pair<String, String>>): List<Triple<SpecField?, String, String>> =
        answer.lines().mapNotNull { line ->
            val cells = line.trim().trim('|', '-', '*', ' ').split('|').map { it.replace("**", "").trim() }
            if (cells.size < 2) return@mapNotNull null
            val name = cells[0].uppercase().replace(Regex("[^A-Z]+"), "_").trim('_')
            val field = if (name == ENGINE) null.also { if (!engine) return@mapNotNull null } else fields.find { it.name == name } ?: return@mapNotNull null
            val value = cells[1].trim('"', '.', ' ').take(MAX_VALUE)
            if (value.none(Char::isLetterOrDigit) || EMPTY.containsMatchIn(value)) return@mapNotNull null
            val named = cells.getOrNull(2)?.let { Regex("\\d+").find(it) }?.value?.toIntOrNull()?.let { sources.getOrNull(it - 1) }
            // Small models mix up the number of the text, so the others count too.
            val source = (listOfNotNull(named) + sources).find { isPrinted(value, it.second) } ?: return@mapNotNull null
            Triple(field, value, source.first)
        }.distinctBy { it.first }

    private fun isPrinted(value: String, text: String): Boolean {
        val numbers = numbers(value)
        val printed = numbers(text).toSet()
        if (numbers.isNotEmpty()) return numbers.all { it in printed }
        val lower = text.lowercase()
        // The value can be a translation, so a word counts from its first letters: "disc" for "disques".
        return value.lowercase().split(Regex("[^\\p{L}]+")).any { it.length >= 4 && it.take(4) in lower }
    }

    /** "4,235" and "4235" are the same number, "3.54" and "3,54" too. */
    private fun numbers(text: String): List<String> = Regex("""\d+(?:[.,\u00a0\u202f]\d+)*""").findAll(text).map { match ->
        val parts = match.value.split(Regex("[.,\u00a0\u202f]"))
        if (parts.size > 1 && parts.drop(1).all { it.length == 3 }) parts.joinToString("") else parts.joinToString(".").trimStart('0')
    }.toList()

    private val EMPTY = Regex("""^(?:n/?a|none|unknown|not (?:given|specified|mentioned|stated).*|-+)$""", RegexOption.IGNORE_CASE)
    private const val MAX_VALUE = 80
}
