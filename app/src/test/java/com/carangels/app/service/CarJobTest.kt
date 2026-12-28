package com.carangels.app.service

import com.carangels.app.guide.Procedures
import com.carangels.app.notes.NoteText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class CarJobTest {
    /** The texts of the app in one language, by name. */
    private fun texts(folder: String): Map<String, String> {
        val strings = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/$folder/strings.xml")).getElementsByTagName("string")
        return (0 until strings.length).associate { strings.item(it).attributes.getNamedItem("name").nodeValue to strings.item(it).textContent.replace("\\'", "'") }
    }

    private val languages = listOf("values", "values-fr", "values-es", "values-it", "values-de").associateWith(::texts)

    @Test fun `every essential service is recognised by its own name in every language`() {
        for ((language, texts) in languages) for (job in CarJob.entries) {
            val name = texts.getValue("job_${job.name.lowercase()}")
            assertEquals("$language: $name", job, CarJob.of(name))
            assertNotNull("$language: no procedure for $name", Procedures.of(name))
            assertEquals("$language: $name", Procedures.of(languages.getValue("values").getValue("job_${job.name.lowercase()}"))!!.name, Procedures.of(name)!!.name)
        }
    }

    @Test fun `names from manuals are recognised`() {
        for ((title, job) in mapOf(
            "Drain and refill crankcase oil" to CarJob.ENGINE_OIL, "Drain and refill the engine sump" to CarJob.ENGINE_OIL, "Drain engine and refill" to CarJob.ENGINE_OIL, "Drain engine cooling system" to CarJob.COOLANT, "Fit new air cleaner element" to CarJob.AIR_FILTER, "Renew petrol filter" to CarJob.FUEL_FILTER, "Change oil in rear axle" to CarJob.AXLE_OIL,
            "Transmission oil: change" to CarJob.GEARBOX_OIL, "Replace sparking plugs" to CarJob.SPARK_PLUGS, "Vidange de la boîte" to CarJob.GEARBOX_OIL, "Vidange moteur" to CarJob.ENGINE_OIL,
            "Zahnriemen erneuern" to CarJob.TIMING_BELT, "Sustituir el filtro del aire" to CarJob.AIR_FILTER, "Sostituire filtro benzina" to CarJob.FUEL_FILTER, "Check fan belt tension" to CarJob.DRIVE_BELTS,
        )) assertEquals(title, job, CarJob.of(title))
    }

    @Test fun `looking at a part is not renewing it`() {
        for (title in listOf("Check engine oil level", "Clean the air filter", "Contrôler le niveau d'huile moteur", "Ölstand prüfen", "Check brake fluid level", "Comprobar el nivel de refrigerante"))
            assertNull(title, CarJob.of(title))
        assertFalse(ServiceText.key("Check the engine oil level") == ServiceText.key("Change the engine oil"))
        assertEquals(ServiceText.key("Engine oil change"), ServiceText.key("Change the engine oil and filter"))
    }

    @Test fun `power steering and brake oil are not engine oil`() {
        for (title in listOf("Change the oil in the steering box", "Change the overdrive oil", "Remplacer l'huile de direction")) assertFalse(title, CarJob.ENGINE_OIL.isNamedIn(title))
    }

    @Test fun `a chart with letters gives changes and checks`() {
        val page = """
            Maintenance schedule   I = Inspect   R = Replace
            Miles x 1000 | 6 | 12 | 18 | 24
            Engine oil and filter | R | R | R | R
            Air cleaner element | I | R | I | R
            Fuel filter |  |  |  | R
            Brake pads | I | I | I | I
        """.trimIndent()
        val tasks = ScheduleReader.read(page)
        fun of(name: String, kind: ServiceText.Kind) = tasks.find { name in it.title.lowercase() && it.kind == kind }
        assertEquals(9_656.0, of("engine oil", ServiceText.Kind.CHANGE)!!.everyKm!!.toDouble(), 5.0)
        assertEquals(19_312.0, of("air cleaner", ServiceText.Kind.CHANGE)!!.everyKm!!.toDouble(), 5.0)
        assertEquals(38_624.0, of("fuel filter", ServiceText.Kind.CHANGE)!!.everyKm!!.toDouble(), 5.0)
        assertNull(of("brake pads", ServiceText.Kind.CHANGE))
        assertEquals(9_656.0, of("brake pads", ServiceText.Kind.CHECK)!!.everyKm!!.toDouble(), 5.0)
    }

    @Test fun `an interval in running text is found by the name of the job`() {
        val text = "AIR CLEANER. The paper element cannot be cleaned.\nIt must be renewed every 12,000 miles, or sooner in dusty areas.\nThe fuel filter is changed every 24 months."
        assertEquals(19_312.0, ScheduleReader.intervalFor(CarJob.AIR_FILTER, text)!!.km!!.toDouble(), 5.0)
        assertEquals(24, ScheduleReader.intervalFor(CarJob.FUEL_FILTER, text)!!.months)
        assertNull(ScheduleReader.intervalFor(CarJob.COOLANT, text))
    }

    @Test fun `the filters and the oil always have a usual interval`() {
        for (job in listOf(CarJob.ENGINE_OIL, CarJob.AIR_FILTER, CarJob.FUEL_FILTER, CarJob.SPARK_PLUGS, CarJob.COOLANT, CarJob.BRAKE_FLUID)) for (year in listOf(1965, 1999, null))
            assertNotNull("$job $year", job.usualFor(year))
        assertNull("Comes with the engine oil", CarJob.OIL_FILTER.usualFor(1965))
        assertNull("No contact points", CarJob.IGNITION.usualFor(1999))
    }

    @Test fun `procedures are complete and hold no value that differs between cars`() {
        val torque = Regex("""\d\s?(?:N·?m|lb|psi|bar|lit|l(?!\p{L}))""", RegexOption.IGNORE_CASE)
        for (procedure in Procedures.all + Procedures.GENERAL + Procedures.GENERAL_CARE) {
            assertTrue(procedure.name, procedure.stages.size in 5..11 && procedure.tools.size >= 3 && procedure.safety.isNotEmpty() && procedure.checks.size >= 2)
            for (stage in procedure.stages) assertTrue("${procedure.name}: $stage", stage.length in 80..560)
            assertNull(procedure.name, torque.find(procedure.wording.text)?.value)
            // The sizes of tools are the only measures.
            assertTrue(procedure.name, NoteText.MEASURE.findAll(procedure.wording.text).all { it.value.trim().endsWith("mm") })
        }
    }

    @Test fun `a job gets the procedure that fits it`() {
        for ((question, name) in mapOf(
            "How do I replace the front brake pads?" to "Replace the brake pads", "Check the brake pads" to "Inspect the brakes", "Comment purger les freins ?" to "Change the brake fluid and bleed the brakes",
            "Remplacer les plaquettes de frein" to "Replace the brake pads", "Bremsbeläge wechseln" to "Replace the brake pads", "Grease the wheel bearings" to "Grease and adjust the wheel bearings",
            "Adjust the carburettor" to "Clean and adjust the carburettor", "Handbremse einstellen" to "Adjust the hand brake", "Adjust the clutch pedal" to "Check and adjust the clutch",
        )) assertEquals(question, name, Procedures.of(question)?.name)
        for ((question, key) in mapOf(
            "Replace the clutch" to "CLUTCH_PLATE", "Replace brake discs and pads" to "BRAKE_DISCS", "How do I replace the water pump" to "WATER_PUMP", "Fit new shock absorbers" to "DAMPERS",
            "Rebuild the brake caliper" to "BRAKE_CYLINDERS", "Replace the brake pads without removing the caliper" to "BRAKE_PADS", "Replace the timing belt and the water pump" to "TIMING_BELT",
            "Replace the alternator belt" to "DRIVE_BELTS", "Comment remplacer la courroie d'alternateur ?" to "DRIVE_BELTS", "Wie baue ich den Anlasser aus? Anlasser ausbauen" to "STARTER",
            "Adjust the clutch" to "CLUTCH", "Come sostituire la pompa della benzina" to "FUEL_PUMP", "Replace the fuel pump filter" to "FUEL_FILTER", "Check the brake discs" to "BRAKES",
            "Remplacer les durites de radiateur" to "THERMOSTAT", "Cambiar la junta de la culata" to "HEAD_GASKET",
        )) assertEquals(question, key, Procedures.of(question)?.key)
        for (question in listOf("Replace the clutch cable", "Replace the radiator", "Check the water pump", "Repair the window regulator", "Replace the brake drums")) assertNull(question, Procedures.of(question))
        for (question in listOf("Replace the radiator", "Repair the window regulator", "Kühler ausbauen", "Window regulator")) assertEquals(question, Procedures.GENERAL, Procedures.general(question))
        for (question in listOf("Check the water pump", "Lubricate the door hinges", "Nettoyer les phares")) assertEquals(question, Procedures.GENERAL_CARE, Procedures.general(question))
    }

    @Test fun `essential services come first in the timetable`() {
        val titles = listOf("Oil the door hinges", "Check the battery", "Replace the air filter", "Check the engine oil level", "Change the engine oil and filter")
        val plan = titles.map { Due(com.carangels.app.data.ServiceWithRecords(com.carangels.app.data.ServiceItem(carId = "c", title = it), emptyList(), null), DueState.OK, 0f, null, null, null) }
        assertEquals(listOf("Change the engine oil and filter", "Replace the air filter", "Check the battery", "Oil the door hinges", "Check the engine oil level"), ServicePlan.byImportance(plan).map { it.service.item.title })
    }
}
