package com.carangels.app.web

import com.carangels.app.data.PageSearch
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageImagesTest {
    private fun find(html: String, question: String = "How do I replace the front brake pads?") =
        PageImages.of(Jsoup.parse(html, "https://a.org/jobs/brakes.html"), PageSearch.forQuestion(question))

    @Test fun `the drawing of the job comes before a photo and the rest is left out`() {
        val found = find(
            """
            <header><img src="/brake-header.jpg" alt="Brake pads"></header>
            <img src="/logo.png" alt="Brake shop logo">
            <p>We took the brakes apart.</p>
            <img src="photo1.jpg" alt="Old brake pads">
            <figure><img data-src="/img/caliper-exploded.jpg"><figcaption>Exploded view of the brake caliper</figcaption></figure>
            <img src="cat.jpg" alt="Our cat">
            <img src="small-brake.jpg" alt="brake" width="60">
            """,
        )
        assertEquals(listOf("https://a.org/img/caliper-exploded.jpg", "https://a.org/jobs/photo1.jpg"), found.map { it.url })
        assertEquals("Exploded view of the brake caliper", found.first().caption)
    }

    @Test fun `the large version behind a link is used`() {
        val found = find("""<a href="/full/brake-pads.jpg"><img src="/s/brake-pads-300.jpg" alt="Brake pads"></a>""")
        assertEquals("https://a.org/full/brake-pads.jpg", found.single().url)
    }

    @Test fun `a file name becomes a readable caption`() =
        assertEquals("brake pads diagram", find("""<img src="/up/brake%20pads_diagram.jpg">""").single().caption)

    @Test fun `the best size of a set is used`() {
        val found = find("""<img src="/a.jpg" alt="Brake pads" srcset="/a-600.jpg 600w, /a-1600.jpg 1600w, /a-4000.jpg 4000w">""")
        assertEquals("https://a.org/a-1600.jpg", found.single().url)
    }

    @Test fun `drawings without a fitting word nearby are not shown`() =
        assertTrue(find("""<p>The radio of the car.</p><img src="wiring-diagram.png" alt="Diagram">""").isEmpty())
}
