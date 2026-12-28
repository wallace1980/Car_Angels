package com.carangels.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageSearchTest {
    private fun page(number: Int, text: String, picture: Boolean = false) =
        DocumentPage(number.toLong(), "doc", "car", number, text, picture)

    private val manual = listOf(
        page(1, "Contents. Engine, brakes, electrical, body."),
        page(2, "Engine oil. Drain the engine oil while warm. Fit a new oil filter. Capacity 8.5 litres."),
        page(3, "Front brakes. Withdraw the pads from the caliper. Check the disc for wear."),
        page(4, "Fig. 12 Front brake caliper and pads, exploded view", picture = true),
        page(6, "The old radiator."),
        page(5, "Régler le carburateur. Vérifier le joint de la pompe à essence."),
    )

    private fun find(question: String) = PageSearch.forQuestion(question).rank(manual).map { it.number }

    @Test fun `the page about the subject comes first`() = assertEquals(2, find("How do I change the engine oil?").first())

    @Test fun `both the text and the drawing of a job are found`() =
        assertEquals(setOf(3, 4), find("replacing front brake pads").toSet())

    @Test fun `a French question finds an English page and the reverse`() {
        assertEquals(2, find("Comment faire la vidange de l'huile moteur ?").first())
        assertEquals(listOf(5), find("carburettor gasket"))
    }

    @Test fun `questions in Spanish, Italian and German find the same pages`() {
        for (question in listOf("¿Cómo cambio el aceite del motor?", "Cambio dell'olio motore", "Wie mache ich den Ölwechsel?", "Öl ablassen")) {
            assertEquals(question, 2, find(question).first())
        }
        for (question in listOf("pastillas de freno delanteras", "pastiglie dei freni", "Bremsbeläge wechseln")) {
            assertTrue(question, 3 in find(question))
        }
        // A German compound word is found by its longest known part.
        assertEquals(listOf(5), find("Vergaserdichtung"))
    }

    @Test fun `short words only match whole words`() {
        assertTrue("Öl is not the start of 'old'", "ol" in PageSearch.forQuestion("Öl").conceptQueries.flatMap { it.split(" OR ") })
        assertTrue("Rad is not a radiator", find("Rad").isEmpty())
    }

    @Test fun `bleeding the brakes is known in every language`() {
        for (question in listOf("Comment purger les freins ?", "Cómo purgar los frenos", "Come spurgare i freni", "Bremsen entlüften")) {
            assertTrue(question, "bleed*" in PageSearch.forQuestion(question).conceptQueries.flatMap { it.split(" OR ") })
        }
    }

    @Test fun `bolts, front and rear are known in every language`() {
        for (question in listOf("Quel couple pour les vis du frein avant", "Par de los tornillos delanteros", "Coppia delle viti anteriori", "Drehmoment der Schrauben vorn")) {
            val query = PageSearch.forQuestion(question).conceptQueries.flatMap { it.split(" OR ") }
            assertTrue(question, "bolt*" in query && "front*" in query)
        }
    }

    @Test fun `accents and word endings do not matter`() = assertEquals(listOf(5), find("reglage carburateurs"))

    @Test fun `unrelated questions find nothing`() {
        assertTrue(find("convertible roof hydraulics").isEmpty())
        assertTrue(PageSearch.forQuestion("Which car do I own?").isEmpty)
    }

    @Test fun `the excerpt is cut around the subject`() {
        val text = "Body panels and paint. ".repeat(100) + "Set the valve clearance to 0.10 mm. " + "Interior trim. ".repeat(100)
        val excerpt = PageSearch.forQuestion("valve clearance").excerpt(text, length = 300)
        assertTrue("0.10 mm" in excerpt)
        assertTrue(excerpt.length <= 300)
    }
}
