package com.carangels.app.state

import com.carangels.app.data.CarArea
import com.carangels.app.data.FaultLevel
import com.carangels.app.data.Inspection
import com.carangels.app.data.InspectionFault
import com.carangels.app.data.InspectionResult
import com.carangels.app.data.InspectionWithFaults
import com.carangels.app.data.OutService
import com.carangels.app.data.OutServiceItem
import com.carangels.app.data.OutServiceWithItems
import com.carangels.app.data.PointLevel
import com.carangels.app.data.ServiceItem
import com.carangels.app.data.ServiceRecord
import com.carangels.app.data.ServiceWithRecords
import com.carangels.app.data.StatePoint
import com.carangels.app.data.WorkKind
import com.carangels.app.service.ServicePlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CarConditionTest {
    private val today = LocalDate.of(2026, 12, 30)

    private fun service(id: Long, title: String, last: LocalDate?) = ServiceWithRecords(
        ServiceItem(id = id, carId = "c", title = title, everyMonths = 12), document = null, records = listOfNotNull(last?.let { ServiceRecord(id = id, itemId = id, doneOn = it) }),
    )

    private fun plan(vararg services: ServiceWithRecords) = ServicePlan.of(services.toList(), 50_000, null, today)

    private fun work(on: LocalDate, vararg items: OutServiceItem) = OutServiceWithItems(OutService(1, "c", "Bill", on, createdAt = 0), items.toList(), emptyList(), emptyList())

    private fun CarCondition.level(area: CarArea) = areas.first { it.area == area }.level

    @Test fun `an empty car is not in order, but not known`() {
        val state = CarCondition.of(emptyList(), emptyList(), null, emptyList(), emptyList(), today)
        assertEquals(PointLevel.UNKNOWN, state.level)
        assertTrue(state.areas.size == CarArea.entries.size - 1 && state.areas.all { it.level == PointLevel.UNKNOWN })
    }

    @Test fun `services decide about their section`() {
        val state = CarCondition.of(plan(service(1, "Oil change", today.minusMonths(3)), service(2, "Brake check", today.minusMonths(20)), service(3, "Timing belt", today.minusMonths(30))), emptyList(), null, emptyList(), emptyList(), today)
        assertEquals(PointLevel.GOOD, state.level(CarArea.FLUIDS))
        assertEquals(PointLevel.ACT, state.level(CarArea.BRAKES))
        assertEquals("A belt that breaks destroys the engine", PointLevel.URGENT, state.level(CarArea.ENGINE))
        assertEquals(PointLevel.URGENT, state.level)
        assertEquals(PointLevel.URGENT, state.open.first().level)
    }

    @Test fun `faults of the inspection count until they are repaired`() {
        fun inspection(fixed: Boolean) = listOf(InspectionWithFaults(Inspection(id = 1, carId = "c", inspectedOn = today.minusMonths(1), result = InspectionResult.PASSED), listOf(InspectionFault(5, 1, "Brake hose cracked", FaultLevel.DANGEROUS, fixed))))
        assertEquals(PointLevel.URGENT, CarCondition.of(emptyList(), inspection(false), today.plusYears(1), emptyList(), emptyList(), today).level(CarArea.BRAKES))
        val repaired = CarCondition.of(emptyList(), inspection(true), today.plusYears(1), emptyList(), emptyList(), today)
        assertEquals(PointLevel.UNKNOWN, repaired.level(CarArea.BRAKES))
        assertEquals(PointLevel.GOOD, repaired.level(CarArea.GENERAL))
        assertEquals(PointLevel.ACT, CarCondition.of(emptyList(), inspection(true), today.minusDays(1), emptyList(), emptyList(), today).level(CarArea.GENERAL))
    }

    @Test fun `work of a garage is good for some years, and its advice stays open`() {
        val pads = OutServiceItem(1, 1, 0, WorkKind.REPLACED, CarArea.BRAKES, "Front pads")
        val tyres = OutServiceItem(2, 1, 1, WorkKind.ADVISED, CarArea.TYRES, "Rear tyres worn")
        val paint = OutServiceItem(3, 1, 2, WorkKind.ADVISED, CarArea.BODYWORK, "Paint of the bonnet")
        val fresh = CarCondition.of(emptyList(), emptyList(), null, listOf(work(today.minusYears(1), pads, tyres, paint)), emptyList(), today)
        assertEquals(listOf(PointLevel.GOOD, PointLevel.ACT, PointLevel.WATCH), listOf(CarArea.BRAKES, CarArea.TYRES, CarArea.BODYWORK).map { fresh.level(it) })
        val old = CarCondition.of(emptyList(), emptyList(), null, listOf(work(today.minusYears(6), pads, tyres.copy(settled = true))), emptyList(), today)
        assertEquals(PointLevel.UNKNOWN, old.level)
    }

    @Test fun `the owner corrects, removes and adds points`() {
        val plan = plan(service(2, "Brake check", today.minusMonths(20)))
        val before = CarCondition.of(plan, emptyList(), null, emptyList(), emptyList(), today)
        val key = before.points.single().key
        fun own(level: PointLevel, replaces: String?, hidden: Boolean = false) = StatePoint(9, "c", CarArea.BRAKES, level, "Checked myself", today, replaces, hidden)
        val corrected = CarCondition.of(plan, emptyList(), null, emptyList(), listOf(own(PointLevel.GOOD, key)), today)
        assertEquals(PointLevel.GOOD, corrected.level(CarArea.BRAKES))
        assertNotEquals("A summary written before is out of date", before.basis, corrected.basis)
        assertTrue(CarCondition.of(plan, emptyList(), null, emptyList(), listOf(own(PointLevel.GOOD, key, hidden = true)), today).points.isEmpty())
        assertEquals(PointLevel.URGENT, CarCondition.of(plan, emptyList(), null, emptyList(), listOf(own(PointLevel.URGENT, null)), today).level)
        // Once the service is done, the correction of the old situation no longer counts.
        val done = CarCondition.of(plan(service(2, "Brake check", today.minusDays(3))), emptyList(), null, emptyList(), listOf(own(PointLevel.URGENT, key)), today)
        assertEquals(PointLevel.GOOD, done.level(CarArea.BRAKES))
        assertNull(done.points.single().own)
    }

    @Test fun `words of five languages find their section`() {
        val expected = mapOf(
            CarArea.BRAKES to listOf("Rear brake caliper", "Étrier arrière", "Pastillas delanteras", "Pinza freno", "Bremsschlauch vorn"),
            CarArea.ELECTRICS to listOf("Alternator", "Démarreur", "Batería", "Motorino d'avviamento", "Lichtmaschine"),
            CarArea.CHASSIS to listOf("Shock absorbers", "Rotule de direction", "Amortiguadores", "Ammortizzatori", "Radlager"),
            CarArea.BODYWORK to listOf("Welded the sill", "Peinture capot", "Pintura puerta", "Verniciatura cofano", "Rost am Schweller"),
            CarArea.INTERIOR to listOf("Seat belt", "Sellerie", "Tapicería", "Tappezzeria", "Sitzpolster"),
            CarArea.EXTERIOR to listOf("Windscreen", "Pare-brise", "Faro derecho", "Parabrezza", "Scheinwerfer"),
            CarArea.GEARBOX to listOf("Clutch kit", "Embrayage", "Embrague", "Frizione", "Kupplung"),
            CarArea.TYRES to listOf("Four tyres", "Pneus avant", "Neumáticos", "Gomme invernali", "Winterreifen"),
        )
        val wrong = expected.flatMap { (area, texts) -> texts.filter { CarAreas.of(it) != area }.map { "$it: ${CarAreas.of(it)} instead of $area" } }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
        assertEquals(CarArea.GENERAL, CarAreas.of("Thank you for your visit"))
    }

    @Test fun `the model only explains and never judges`() {
        assertEquals("A worn bracket lets the exhaust move, so the pipe can crack or come loose.", StateWriter.explanation("- A worn bracket lets the exhaust move, so the pipe can crack or come loose. Replace it in 2 weeks."))
        for (text in listOf("[URGENT] Replace the spark plugs before you drive the car.", "The rest of the components are in good condition.", "Replace the oil every 3000 miles to protect the engine.", "Es besteht keine Gefahr, solange das Auto steht.", "Ok.", ""))
            assertEquals(null, StateWriter.explanation(text))
    }
}
