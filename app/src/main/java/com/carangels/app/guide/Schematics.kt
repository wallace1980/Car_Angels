package com.carangels.app.guide

import android.content.Context
import com.carangels.app.AppLanguage

/**
 * A principle drawing for one step of a job, made for this app. It shows how the parts lie, which one is meant and which
 * way it moves. `assets/schematics/drawings.txt` holds all of them, with one line for each shape, 320 units wide.
 */
class Schematic(val key: String, val height: Float, val shapes: List<Shape>) {
    sealed interface Shape

    /** @param path in the form of SVG */
    class Figure(val style: Style, val path: String) : Shape
    class Arrow(val x: Float, val y: Float, val toX: Float, val toY: Float) : Shape

    /** An arrow around a point, from one angle to another. Angles grow clockwise. */
    class Turn(val x: Float, val y: Float, val radius: Float, val from: Float, val to: Float) : Shape

    /** @param at the part it belongs to, or null when the number itself is the place */
    class Number(val text: String, val x: Float, val y: Float, val at: Pair<Float, Float>?) : Shape

    /** Areas are filled, and the last four are lines. */
    enum class Style { PART, METAL, FOCUS, DARK, WHITE, FLUID, LINE, THICK, THIN, DASH }

    companion object {
        const val WIDTH = 320f

        fun read(file: String): Map<String, Schematic> {
            val found = linkedMapOf<String, Schematic>()
            var shapes = mutableListOf<Shape>()
            for (line in file.lines().filter { it.isNotBlank() }) {
                val word = line.substringBefore(' ')
                val rest = line.substringAfter(' ').trim()
                if (word[0] == '@') {
                    shapes = mutableListOf()
                    found[word.drop(1)] = Schematic(word.drop(1), rest.toFloat(), shapes)
                    continue
                }
                val n by lazy { rest.split(' ').map(String::toFloat) }
                shapes += when (word) {
                    "arrow" -> Arrow(n[0], n[1], n[2], n[3])
                    "turn" -> Turn(n[0], n[1], n[2], n[3], n[4])
                    "num", "mark" -> Number(rest.substringBefore(' '), n[1], n[2], if (n.size > 3) n[3] to n[4] else null)
                    else -> Figure(Style.valueOf(word.uppercase()), path(rest))
                }
            }
            return found
        }

        /** Circles and rectangles with round corners as paths. */
        private fun path(shape: String): String {
            val n = shape.split(' ').drop(1)
            return when {
                shape.startsWith("circle") -> n.map(String::toFloat).let { (x, y, r) -> "M${x - r},$y A$r,$r 0 1 1 ${x + r},$y A$r,$r 0 1 1 ${x - r},$y Z" }
                shape.startsWith("rect") -> n.map(String::toFloat).let {
                    val (x, y, w, h) = it
                    val r = it.getOrElse(4) { 0f }
                    if (r == 0f) "M$x,$y H${x + w} V${y + h} H$x Z"
                    else "M${x + r},$y H${x + w - r} A$r,$r 0 0 1 ${x + w},${y + r} V${y + h - r} A$r,$r 0 0 1 ${x + w - r},${y + h} H${x + r} A$r,$r 0 0 1 $x,${y + h - r} V${y + r} A$r,$r 0 0 1 ${x + r},$y Z"
                }
                else -> shape
            }
        }
    }
}

/**
 * The words below a [Schematic].
 *
 * @param legend what each number shows
 * @param notes what is true for the whole drawing
 */
class SchematicWords(val title: String, val legend: List<Pair<String, String>>, val notes: List<String>) {
    companion object {
        /** A line with `@` begins a drawing and has its title. The others begin with a number, or with `-` for a note. */
        fun read(file: String): Map<String, SchematicWords> {
            val found = linkedMapOf<String, Pair<String, MutableList<Pair<String, String>>>>()
            for (line in file.lines().filter { it.isNotBlank() }) {
                val word = line.substringBefore(' ')
                val rest = line.substringAfter(' ').trim()
                if (word[0] == '@') found[word.drop(1)] = rest to mutableListOf() else found.values.last().second += word to rest
            }
            return found.mapValues { (_, it) -> SchematicWords(it.first, it.second.filter { line -> line.first != "-" }, it.second.filter { line -> line.first == "-" }.map { line -> line.second }) }
        }
    }
}

class StepSchematic(val drawing: Schematic, val words: SchematicWords)

/** Finds the principle drawings for the steps of a job card. */
class Schematics(private val app: Context, private val texts: ProcedureTexts) {
    private val drawings by lazy { Schematic.read(asset("schematics/drawings.txt")) }
    private val words = HashMap<AppLanguage, Map<String, SchematicWords>>()

    /** By the number of the step, from 0. Empty for a card whose steps are not from the library. */
    fun of(card: JobCard): Map<Int, StepSchematic> {
        val (procedure, language) = texts.find(card.steps) ?: return emptyMap()
        val all = synchronized(words) { words.getOrPut(language) { SchematicWords.read(asset("schematics/${language.tag}.txt")) } }
        return places(procedure.key).mapValues { (_, key) -> StepSchematic(drawings.getValue(key), all.getValue(key)) }
    }

    private fun asset(name: String) = app.assets.open(name).bufferedReader().use { it.readText() }

    companion object {
        /** `PROCEDURE stage DRAWING, stage DRAWING` */
        private val PLACES = """
            ENGINE_OIL 0 STANDS, 1 DRAIN_PLUG, 4 OIL_FILTER, 6 DIPSTICK
            AIR_FILTER 1 AIR_FILTER
            FUEL_FILTER 5 FUEL_FILTER
            SPARK_PLUGS 5 SPARK_PLUG
            COOLANT 1 COOLING
            BRAKE_FLUID 1 STANDS, 2 BLEED_ORDER, 4 BLEEDING
            GEARBOX_OIL 0 STANDS, 1 GEARBOX_LEVEL
            AXLE_OIL 0 STANDS, 1 AXLE_LEVEL
            TIMING_BELT 1 TIMING_BELT
            VALVES 3 VALVE_GAP
            IGNITION 3 POINTS_GAP, 5 TIMING_MARKS
            DRIVE_BELTS 1 BELT_TENSION
            BRAKES 1 STANDS, 2 DISC_BRAKE, 4 DRUM_BRAKE, 7 WHEEL_NUTS
            BRAKE_PADS 0 STANDS, 2 DISC_BRAKE, 9 WHEEL_NUTS
            BRAKE_SHOES 0 STANDS, 2 DRUM_BRAKE, 8 WHEEL_NUTS
            TYRES 1 TYRE_WEAR, 5 WHEEL_NUTS
            CHASSIS_GREASE 1 STANDS, 3 GREASE_NIPPLE
            BATTERY 1 BATTERY
            CARBURETTOR 2 CARBURETTOR
            STEERING 2 WHEEL_PLAY
            CLUTCH 0 PEDAL_PLAY
            HAND_BRAKE 1 STANDS, 2 HAND_BRAKE
            WHEEL_BEARINGS 0 STANDS, 5 WHEEL_BEARING
            WATER_PUMP 5 WATER_PUMP
            THERMOSTAT 3 THERMOSTAT
            BRAKE_DISCS 0 STANDS, 6 DISC_RUNOUT, 8 WHEEL_NUTS
            BRAKE_CYLINDERS 0 STANDS, 5 WHEEL_CYLINDER
            DAMPERS 0 STANDS, 2 DAMPER
            ALTERNATOR 5 BELT_TENSION
            STARTER 1 STARTER
            CLUTCH_PLATE 6 CLUTCH
            FUEL_PUMP 3 FUEL_PUMP
            HEAD_GASKET 7 HEAD_BOLTS
            GENERAL 8 BOLT_ORDER
        """.trimIndent().lines().associate { line ->
            line.substringBefore(' ') to line.substringAfter(' ').split(", ").associate { it.substringBefore(' ').toInt() to it.substringAfter(' ') }
        }

        /** Which drawing belongs to which stage of a procedure. */
        fun places(procedure: String): Map<Int, String> = PLACES[procedure].orEmpty()
    }
}
