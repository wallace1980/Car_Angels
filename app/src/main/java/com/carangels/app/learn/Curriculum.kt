package com.carangels.app.learn

import androidx.annotation.StringRes
import com.carangels.app.R
import com.carangels.app.data.Asked
import com.carangels.app.data.Car
import com.carangels.app.data.PageSearch
import com.carangels.app.data.TrainedTopic
import com.carangels.app.guide.Procedures

/**
 * One thing a mechanic has to know.
 *
 * @param key names it in the database
 * @param name in English, because most repair pages are
 * @param settings words for the pages with its values
 * @param label its name for the owner, or null for a job of the library, which has its own
 */
data class Topic(val key: String, val name: String, val settings: String = "", @StringRes val label: Int? = null)

/** What a training goes through: the jobs of the library, and the trade behind them. */
object Curriculum {
    private val TRADE = listOf(
        Topic("NO_START", "Diagnose an engine that does not start", "spark fuel starter battery", R.string.topic_no_start),
        Topic("OVERHEATING", "Diagnose an engine that overheats", "coolant thermostat radiator pump", R.string.topic_overheating),
        Topic("COMPRESSION", "Test the engine compression and the leak down", "compression cylinder gauge", R.string.topic_compression),
        Topic("OIL_PRESSURE", "Diagnose low engine oil pressure and oil leaks", "oil pressure pump bearing seal", R.string.topic_oil_pressure),
        Topic("VACUUM_LEAK", "Find a vacuum leak at the engine intake", "intake manifold gasket hose idle", R.string.topic_vacuum_leak),
        Topic("INJECTION", "Check the fuel injection pressure and the injectors", "fuel pressure injector regulator", R.string.topic_injection),
        Topic("CHARGING", "Test the charging system and a battery that drains", "alternator voltage battery", R.string.topic_charging),
        Topic("EARTH_FAULT", "Find an electrical fault and a bad earth with a multimeter", "wiring voltage drop fuse ground", R.string.topic_earth_fault),
        Topic("GEARS", "Diagnose gears that grind or jump out of the gearbox", "gearbox synchroniser selector", R.string.topic_gears),
        Topic("AUTOMATIC", "Service an automatic gearbox and check its fluid", "transmission fluid filter level", R.string.topic_automatic),
        Topic("CLUTCH_FAULT", "Diagnose a clutch that slips or drags", "clutch release hydraulic cable", R.string.topic_clutch_fault),
        Topic("DIFFERENTIAL", "Diagnose noise from the differential and the rear axle", "differential backlash bearing", R.string.topic_differential),
        Topic("PROPSHAFT", "Check the propeller shaft and the universal joints", "driveshaft universal joint vibration", R.string.topic_propshaft),
        Topic("TRACTION", "Understand traction, tyres and a limited slip differential", "traction wheel tyre differential", R.string.topic_traction),
        Topic("BRAKE_FAULT", "Diagnose brakes that pull, judder or bind", "brake caliper disc hose", R.string.topic_brake_fault),
        Topic("BRAKE_SERVO", "Check the brake servo and the master cylinder", "brake servo master cylinder", R.string.topic_brake_servo),
        Topic("WHEEL_ALIGNMENT", "Check the wheel alignment and the steering play", "steering toe camber", R.string.topic_wheel_alignment),
        Topic("BUSHES", "Replace worn suspension bushes and ball joints", "suspension bush ball joint", R.string.topic_bushes),
        Topic("EXHAUST", "Repair the exhaust system and its mountings", "exhaust gasket manifold", R.string.topic_exhaust),
        Topic("SEIZED_BOLTS", "Free a seized or broken bolt and repair the thread", "bolt thread stud", R.string.topic_seized_bolts),
        Topic("TORQUE_WRENCH", "Tighten bolts in order with a torque wrench", "torque bolt sequence", R.string.topic_torque_wrench),
        Topic("SEALING", "Fit gaskets and oil seals so they do not leak", "gasket seal surface", R.string.topic_sealing),
        Topic("STORAGE", "Store a classic car and put it back on the road", "battery fuel tyres fluids", R.string.topic_storage),
        Topic("RUST", "Find and treat rust on the body and the chassis", "rust body chassis underseal", R.string.topic_rust),
        Topic("ROUGH_IDLE", "Diagnose a rough idle and a misfire", "ignition carburettor vacuum idle", R.string.topic_rough_idle),
        Topic("HOSES", "Check the coolant and fuel hoses for age", "hose clip coolant fuel", R.string.topic_hoses),
    )

    /** Library and trade by turns, so a single training already touches both. */
    val topics: List<Topic> = run {
        val jobs = Procedures.all.map { Topic(it.key, it.name, it.settings) }
        val longest = maxOf(jobs.size, TRADE.size)
        (0 until longest).flatMap { listOfNotNull(jobs.getOrNull(it), TRADE.getOrNull(it)) }
    }

    private val byKey = topics.associateBy { it.key }
    private val searches = TRADE.map { it to PageSearch.forQuestion(it.name) }

    fun of(key: String): Topic? = byKey[key]

    /** The subject of a question in any language, or an empty key. */
    fun keyOf(question: String): String {
        Procedures.of(question)?.let { return it.key }
        return searches.map { (topic, search) -> topic to search.matches(question).toDouble() / search.size }
            .maxBy { it.second }.takeIf { it.second >= 0.6 }?.first?.key.orEmpty()
    }

    /**
     * The order for the next training: what the owner asked about and the documents do not explain, then what the owner
     * asked about, then the rest. Subjects this model went through less often always come first within each group.
     *
     * @param asked the owner's last questions, latest first
     */
    fun plan(known: List<TrainedTopic>, asked: List<Asked>): List<Topic> {
        val rounds = known.associate { it.topic to it.rounds }
        fun interest(topic: Topic): Int {
            val questions = asked.filter { it.topic == topic.key }
            return when {
                questions.any { !it.answered } -> 2
                questions.isNotEmpty() -> 1
                else -> 0
            }
        }
        // One more round for each step of interest, so a favourite subject cannot keep the others out for ever.
        return topics.withIndex().sortedWith(compareBy({ (rounds[it.value.key] ?: 0) - interest(it.value) }, { it.index })).map { it.value }
    }

    /** What to look for. The first round is about any car, and later ones ask about faults, tips and the owner's cars. */
    class Lookup(val query: String, val car: Car?)

    fun lookup(topic: Topic, round: Int, cars: List<Car>): Lookup {
        val known = cars.filter { it.make.isNotBlank() && it.model.isNotBlank() }
        val angle = ANGLES[round % ANGLES.size]
        // Every second round is for one of the cars. Only its make, model and year leave the phone.
        val car = if (round % 2 == 1 && known.isNotEmpty()) known[round / 2 % known.size] else null
        return Lookup("${car?.identity ?: "classic car"} ${topic.name} $angle".trim(), car)
    }

    private val ANGLES = listOf("procedure mechanic", "how to", "common mistakes", "symptoms and causes", "tips from mechanics", "inspection")
}
