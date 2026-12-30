package com.carangels.app.bills

import com.carangels.app.data.CarArea
import com.carangels.app.data.DistanceUnit
import com.carangels.app.data.FaultLevel
import com.carangels.app.data.InspectionFault
import com.carangels.app.data.ServiceItem
import com.carangels.app.data.TextLine
import com.carangels.app.data.WorkKind
import com.carangels.app.ui.car.OutServiceViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BillTextTest {
    private val today = LocalDate.of(2026, 12, 30)

    private fun read(text: String, unit: DistanceUnit = DistanceUnit.KM, country: String? = null) = BillText.read(text.trimIndent().replace(" | ", com.carangels.app.data.PageLayout.CELL), unit, country, today)

    private val ReadBill.kinds get() = work.map { it.kind to it.area }

    @Test fun `a French bill`() {
        val bill = read(
            """
            GARAGE DU LAC SARL
            12 rue des Tilleuls, 74000 Annecy
            Tél : 04 50 00 00 00
            Facture n° 2024-118 | Date : 14/05/2024
            Véhicule : MG MGB | Immat : AB-123-CD
            Kilométrage : 128 450 km
            1re mise en circulation : 12/06/2002
            Désignation | Qté | P.U. HT | Total HT
            Vidange huile moteur | 1 | 89,00 | 89,00
            Remplacement plaquettes de frein avant | 1 | 112,50 | 112,50
            Main d'œuvre : remplacement pompe à eau | 3,5 | 75,00 | 262,50
            Prévoir remplacement des pneus arrière
            Total HT | 464,00
            TVA 20 % | 92,80
            Total TTC | 556,80 €
            """,
            country = "FR",
        )
        assertEquals(LocalDate.of(2024, 5, 14), bill.date)
        assertEquals(128_450, bill.km)
        assertEquals(55_680L, bill.totalCents)
        assertEquals("EUR", bill.currency)
        assertEquals("GARAGE DU LAC SARL", bill.garage)
        assertEquals(listOf(WorkKind.SERVICED to CarArea.FLUIDS, WorkKind.REPLACED to CarArea.BRAKES, WorkKind.REPLACED to CarArea.ENGINE, WorkKind.ADVISED to CarArea.TYRES), bill.kinds)
        assertTrue(bill.work.toString(), bill.work.none { '€' in it.text || "112" in it.text })
    }

    @Test fun `a British bill in miles`() {
        val bill = read(
            """
            Smith & Sons Classic Motors Ltd
            Invoice 5521 | Invoice date: 3 March 2025
            Vehicle: Jaguar E-Type | Mileage: 54,210
            Replaced front brake discs | £180.00
            Repaired exhaust manifold crack | £95.00
            Checked battery and charging
            Advisory: track rod end will need replacing soon
            Sub-total | £275.00
            VAT | £55.00
            Total due | £330.00
            """,
            unit = DistanceUnit.MILES, country = "GB",
        )
        assertEquals(LocalDate.of(2025, 3, 3), bill.date)
        assertEquals(DistanceUnit.MILES.toKm(54_210), bill.km)
        assertEquals(33_000L, bill.totalCents)
        assertEquals("GBP", bill.currency)
        assertEquals(listOf(WorkKind.REPLACED to CarArea.BRAKES, WorkKind.REPAIRED to CarArea.ENGINE, WorkKind.CHECKED to CarArea.ELECTRICS, WorkKind.ADVISED to CarArea.CHASSIS), bill.kinds)
    }

    @Test fun `German, Italian and Spanish bills`() {
        val german = read("Autohaus Berger GmbH\nRechnung | Datum 07.11.2025\nKilometerstand: 98.200 km\nÖlwechsel mit Filter | 120,00\nStoßdämpfer hinten erneuert | 340,00\nGesamtbetrag | 547,40 EUR")
        assertEquals(LocalDate.of(2025, 11, 7), german.date)
        assertEquals(98_200, german.km)
        assertEquals(54_740L, german.totalCents)
        assertEquals(listOf(CarArea.FLUIDS, CarArea.CHASSIS), german.work.map { it.area })
        val italian = read("Officina Rossi S.r.l.\nFattura del 9 aprile 2024\nChilometri: 61.300\nSostituzione cinghia distribuzione | 410,00\nTotale documento | € 1.250,00")
        assertEquals(LocalDate.of(2024, 4, 9), italian.date)
        assertEquals(61_300, italian.km)
        assertEquals(125_000L, italian.totalCents)
        assertEquals(listOf(WorkKind.REPLACED to CarArea.ENGINE), italian.kinds)
        val spanish = read("Taller Gómez S.L.\nFecha: 21/02/2025\nKilómetros: 45.900\nCambio de batería | 130,00\nTotal a pagar | 157,30 €")
        assertEquals(LocalDate.of(2025, 2, 21), spanish.date)
        assertEquals(45_900, spanish.km)
        assertEquals(15_730L, spanish.totalCents)
        assertEquals(listOf(WorkKind.REPLACED to CarArea.ELECTRICS), spanish.kinds)
    }

    @Test fun `only the United States write the month first`() {
        assertEquals(LocalDate.of(2025, 3, 4), read("Invoice date 03/04/2025", country = "US").date)
        assertEquals(LocalDate.of(2025, 4, 3), read("Invoice date 03/04/2025", country = "GB").date)
        assertNull("The first registration is not the day of the work", read("Date de 1ère mise en circulation 12/06/2002").date)
        assertNull("A day to come", read("Date 01/02/2031").date)
    }

    @Test fun `the owner's words are split into jobs`() {
        val work = BillText.work("Replaced: front pads, brake discs and brake fluid. They also welded the left sill.", isBill = false)
        assertEquals(listOf(WorkKind.REPLACED, WorkKind.REPLACED, WorkKind.REPLACED, WorkKind.REPAIRED), work.map { it.kind })
        assertEquals(CarArea.BODYWORK, work.last().area)
    }

    @Test fun `parts and prices of one row belong together`() {
        val lines = listOf(TextLine("120,00", 600, 102, 700, 122), TextLine("Vidange", 10, 100, 200, 120), TextLine("Batterie", 10, 140, 200, 160))
        assertEquals("Vidange${com.carangels.app.data.PageLayout.CELL}120,00\nBatterie", BillText.rows(lines))
    }

    @Test fun `numbers of the car never reach the model`() {
        val clean = BillText.withoutNumbers("VIN SAJJGAFD3AR012345\nMoteur 9A123456 vidange", listOf("9A123456", ""))
        assertFalse("SAJJGAFD3AR012345" in clean || "9A123456" in clean)
        assertTrue("vidange" in clean)
    }

    @Test fun `the model cannot add work that the bill does not have`() {
        val source = "Remplacement plaquettes de frein avant\nVidange huile moteur\nPrévoir remplacement pneus"
        val said = BillText.readAnswer("REPLACED: Plaquettes de frein avant\n- SERVICED: Vidange huile moteur\nREPLACED: Turbo compresseur\nNONE\nREPLACED: Remplacement pneus", source)
        assertEquals(listOf("Plaquettes de frein avant", "Vidange huile moteur", "Remplacement pneus"), said.map { it.text })
        val merged = BillText.merge(said, BillText.work(source, isBill = true))
        assertEquals(merged.toString(), 3, merged.size)
        assertEquals("The word of the bill wins", WorkKind.REPLACED, BillText.merge(listOf(WorkLine(WorkKind.SERVICED, CarArea.BRAKES, "Replaced front discs")), emptyList()).single().kind)
        assertEquals("Advice of the bill stays advice", WorkKind.ADVISED, merged.single { it.area == CarArea.TYRES }.kind)
    }

    @Test fun `work settles the services, faults and advice it is about`() {
        fun line(kind: WorkKind, text: String) = WorkLine(kind, CarArea.GENERAL, text)
        val timetable = listOf("Oil change", "Brake check", "Timing belt").mapIndexed { index, title -> ServiceItem(id = index + 1L, carId = "c", title = title) }
        val work = listOf(line(WorkKind.SERVICED, "Vidange huile moteur"), line(WorkKind.REPLACED, "Plaquettes de frein avant"), line(WorkKind.ADVISED, "Courroie de distribution à remplacer"))
        val follows = Follows.services(work, timetable)
        assertEquals(setOf(1L), follows.sure)
        assertEquals("New pads are not a look at the whole system, and advice is no work", setOf(2L), follows.possible)
        val faults = listOf(InspectionFault(7, 1, "Front brake pads worn below the limit", FaultLevel.MAJOR), InspectionFault(8, 1, "Horn does not work", FaultLevel.MINOR))
        val fixed = Follows.faults(work, faults)
        assertTrue(7L in fixed.sure + fixed.possible)
        assertFalse(8L in fixed.sure + fixed.possible)
    }

    @Test fun `amounts are read in every way of writing`() {
        assertEquals(125_050L, OutServiceViewModel.cents("1 250,50"))
        assertEquals(125_050L, OutServiceViewModel.cents("1,250.50"))
        assertEquals(125_000L, OutServiceViewModel.cents("1.250"))
        assertEquals(125_050L, OutServiceViewModel.cents("1250.5"))
        assertEquals(5L, OutServiceViewModel.cents(",05"))
        assertNull(OutServiceViewModel.cents(""))
        assertNull(OutServiceViewModel.cents("12a"))
    }

    @Test fun `a capital o inside a word is a reading mistake`() {
        assertEquals("will need replacing soon", BillText.clean("will need replacing sOon"))
        assertEquals("Oil change, McOwen", BillText.clean("Oil change, McOwen"))
    }

    @Test fun `the owner can tell the day and the odometer`() {
        val today = LocalDate.of(2026, 12, 30)
        assertEquals(LocalDate.of(2026, 5, 12) to 83847, BillText.told("vidange boite, remplace amortisseurs avant, 12/05/2026, 52100 mi, a prevoir pneus arriere", DistanceUnit.MILES, "GB", today))
        assertEquals(LocalDate.of(2025, 3, 3) to 84000, BillText.told("New clutch on 3 March 2025 at 84,000 km. Next service in 5,000 km", DistanceUnit.KM, "GB", today))
        assertEquals(null to null, BillText.told("New clutch and a pilot bearing", DistanceUnit.KM, "GB", today))
    }

    @Test fun `two parts of one job stay together`() {
        assertEquals(listOf("Replaced front brake discs and pads"), BillText.work("Replaced front brake discs and pads", isBill = false).map { it.text })
        assertEquals(2, BillText.work("Replaced front pads and spark plugs", isBill = false).size)
    }
}
