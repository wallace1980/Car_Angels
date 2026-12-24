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
