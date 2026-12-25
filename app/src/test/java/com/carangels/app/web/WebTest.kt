package com.carangels.app.web

import com.carangels.app.data.Car
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI

class WebTest {
    @Test fun `robots rules for every program are followed`() {
        val robots = Robots.parse(
            """
            User-agent: BadBot
            Disallow: /

            User-agent: Other
            User-agent: *   # everyone
            Crawl-delay: 1
            Disallow: /private/
            Allow: /private/manuals/
            Disallow: /*.zip$
            Disallow:
            """.trimIndent(),
        )
        assertTrue(robots.allows("/manuals/"))
        assertFalse(robots.allows("/private/list.html"))
        assertTrue(robots.allows("/private/manuals/brakes.pdf"))
        assertFalse(robots.allows("/files/all.zip"))
        assertTrue(robots.allows("/files/all.zip?view"))
        assertFalse(Robots.parse("User-agent: *\nDisallow: /").allows("/"))
        assertTrue(Robots.parse("").allows("/"))
    }

    @Test fun `typed addresses are completed or refused`() {
        assertEquals("https://www.example.com/manuals", WebFetcher.address(" www.example.com/manuals "))
        assertEquals("http://example.com", WebFetcher.address("http://example.com"))
        assertNull(WebFetcher.address("jaguar manuals"))
        assertNull(WebFetcher.address("jaguar"))
        assertNull(WebFetcher.address("file:///sdcard/a.b"))
        assertNull(WebFetcher.address("javascript://a.b"))
    }

    @Test fun `technical documents are told from other paperwork`() {
        val choice = PdfChoice(Car(id = "1", name = "S", make = "Jaguar", model = "E-Type", year = 1967, createdAt = 0))
        fun pdf(title: String, file: String = "x.pdf", page: String = "") = PdfLink("https://a.org/$file", title, page)
        assertTrue(choice.isWanted(pdf("Workshop Manual")))
        assertTrue(choice.isWanted(pdf("Réparation des freins")))
        assertTrue(choice.isWanted(pdf("Document 12", "wiring_diagram.pdf")))
        assertTrue(choice.isUnwanted(pdf("Club newsletter, May")))
        assertFalse(choice.isWanted(pdf("Letter", page = "Workshop manuals")))
        assertTrue(choice.closeness(pdf("Jaguar 1967 parts")) > choice.closeness(pdf("Triumph parts")))
        assertEquals(listOf(0, 2), PdfChoice.numbers("1, 3 and 9", 3))
        assertEquals(emptyList<Int>(), PdfChoice.numbers("NONE", 3))
    }

    @Test fun `a scan stays on the website and names its documents`() {
        val start = URI("https://www.club.org/manuals")
        assertTrue(SiteScanner.sameSite(start, URI("http://club.org/a")))
        assertTrue(SiteScanner.sameSite(start, URI("https://files.club.org/a")))
        assertFalse(SiteScanner.sameSite(start, URI("https://otherclub.org/a")))
        assertEquals("Brake overhaul", SiteScanner.titleOf(" Brake  overhaul ", "https://a.org/12.pdf"))
        assertEquals("brake overhaul", SiteScanner.titleOf("Download PDF", "https://a.org/brake_overhaul.pdf"))
    }

    @Test fun `search results leave out advertisements and repeated websites`() {
        val page = Jsoup.parse(
            """
            <div class="result result--ad"><a class="result__a" href="https://ad.example/">Buy</a></div>
            <div class="result"><a class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fa.org%2Foil%2F&amp;rut=1">Oil</a></div>
            <div class="result"><a class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fa.org%2Fgas%2F&amp;rut=1">Gas</a></div>
            <div class="result"><a class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fb.org%2Fm.pdf&amp;rut=1">File</a></div>
            <div class="result"><a class="result__a" href="https://c.org/x">Plain</a></div>
            """,
        )
        assertEquals(listOf(WebHit("Oil", "https://a.org/oil/"), WebHit("Plain", "https://c.org/x")), WebResearch.duckDuckGoHits(page))
    }
}
