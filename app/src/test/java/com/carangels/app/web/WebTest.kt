package com.carangels.app.web

import com.carangels.app.data.Car
import com.carangels.app.data.DocumentKind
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

    private val choice = FileChoice(Car(id = "1", name = "S", make = "Jaguar", model = "E-Type", year = 1967, createdAt = 0))

    @Test fun `technical documents are told from other paperwork`() {
        fun pdf(title: String, file: String = "x.pdf", page: String = "") = FoundFile("https://a.org/$file", title, page, DocumentKind.PDF)
        for (title in listOf("Workshop Manual", "Réparation des freins", "Manual de taller", "Schema impianto elettrico", "Schaltplan 1967")) {
            assertTrue(title, choice.isWanted(pdf(title)))
        }
        assertTrue(choice.isWanted(pdf("Document 12", "wiring_diagram.pdf")))
        assertTrue(choice.isUnwanted(pdf("Club newsletter, May")))
        assertFalse(choice.isWanted(pdf("Letter", page = "Workshop manuals")))
        assertTrue(choice.closeness(pdf("Jaguar 1967 parts")) > choice.closeness(pdf("Triumph parts")))
        assertEquals("Jaguar 1967 parts", listOf(pdf("Triumph parts"), pdf("Jaguar 1967 parts")).sortedWith(choice.bestFirst).first().title)
        assertEquals(listOf(0, 2), FileChoice.numbers("1, 3 and 9", 3))
        assertEquals(emptyList<Int>(), FileChoice.numbers("NONE", 3))
    }

    @Test fun `pictures and videos are technical by their name or their page`() {
        fun picture(title: String, page: String, linked: Boolean) = FoundFile("https://a.org/12.jpg", title, page, DocumentKind.IMAGE, linked)
        assertTrue(choice.isWanted(picture("Fig 4", page = "Brake overhaul", linked = true)))
        assertFalse(choice.isWanted(picture("Fig 4", page = "Brake overhaul", linked = false)))
        assertTrue(choice.isWanted(picture("Brake caliper", page = "", linked = false)))
        assertFalse(choice.isWanted(picture("Summer meeting", page = "Our club", linked = true)))
        assertFalse(choice.isWanted(picture("Club logo", page = "Workshop manuals", linked = true)))
    }

    @Test fun `a page gives its documents, videos and pictures once`() {
        val page = Jsoup.parse(
            """
            <title>Brakes</title>
            <a href="/files/manual.PDF?v=2#page=3">Workshop manual</a>
            <a href="/files/manual.PDF?v=2">Again</a>
            <a href="/photo/large.jpg"><img src="/photo/small.jpg" alt="Caliper seen from below"></a>
            <figure><video><source src="clip.mp4"></video><figcaption>Bleeding the brakes</figcaption></figure>
            <img src="loading.gif" data-src="disc.webp" alt="Brake disc">
            <img src="icon.png" width="32" alt="Icon">
            <a href="/about.html">About</a><a href="mailto:a@b.org">Mail</a>
            <iframe src="https://www.youtube.com/embed/abc?rel=0"></iframe><iframe src="https://maps.example.org/"></iframe>
            """,
            "https://a.org/tech/",
        )
        assertEquals(
            listOf(
                FoundFile("https://a.org/files/manual.PDF?v=2", "Workshop manual", "Brakes", DocumentKind.PDF),
                FoundFile("https://a.org/photo/large.jpg", "Caliper seen from below", "Brakes", DocumentKind.IMAGE),
                FoundFile("https://a.org/tech/clip.mp4", "Bleeding the brakes", "Brakes", DocumentKind.VIDEO),
                FoundFile("https://a.org/tech/disc.webp", "Brake disc", "Brakes", DocumentKind.IMAGE, linked = false),
            ),
            PageFiles.on(page),
        )
        assertEquals(listOf("https://www.youtube.com/embed/abc"), PageFiles.embeddedVideos(page))
    }

    @Test fun `a scan stays on the website and names its documents`() {
        val start = URI("https://www.club.org/manuals")
        assertTrue(SiteScanner.sameSite(start, URI("http://club.org/a")))
        assertTrue(SiteScanner.sameSite(start, URI("https://files.club.org/a")))
        assertFalse(SiteScanner.sameSite(start, URI("https://otherclub.org/a")))
        assertEquals("Brake overhaul", PageFiles.titleOf(" Brake  overhaul ", "https://a.org/12.pdf"))
        assertEquals("brake overhaul", PageFiles.titleOf("Download PDF", "https://a.org/brake_overhaul.pdf"))
    }

    @Test fun `search results leave out advertisements, encyclopedia pages and repeated websites`() {
        val page = Jsoup.parse(
            """
            <div class="result result--ad"><a class="result__a" href="https://ad.example/">Buy</a></div>
            <div class="result"><a class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fa.org%2Foil%2F&amp;rut=1">Oil</a></div>
            <div class="result"><a class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fwww.a.org%2Fgas%2F&amp;rut=1">Gas</a></div>
            <div class="result"><a class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fb.org%2Fm.pdf&amp;rut=1">File</a></div>
            <div class="result"><a class="result__a" href="https://en.wikipedia.org/wiki/Oil">Oil</a></div>
            <div class="result"><a class="result__a" href="https://c.org/x">Plain</a></div>
            """,
        )
        assertEquals(listOf(WebHit("Oil", "https://a.org/oil/"), WebHit("Plain", "https://c.org/x")), SearchEngine.DUCKDUCKGO.hits(page))
    }

    @Test fun `the second search page is read too`() {
        val page = Jsoup.parse(
            """
            <table><tr class="result-sponsored"><td><a class="result-link" href="https://ad.example/">Buy</a></td></tr>
            <tr><td><a rel="nofollow" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fa.org%2Foil%2F&amp;rut=1" class='result-link'>Oil</a></td></tr></table>
            """,
        )
        assertEquals(listOf(WebHit("Oil", "https://a.org/oil/")), SearchEngine.DUCKDUCKGO_LITE.hits(page))
    }

    @Test fun `the browser search carries the whole question`() {
        assertEquals("https://www.qwant.com/?t=web&q=1967+Jaguar+E-Type+%C3%B6l+%26+filter%3F", BrowserSearch.QWANT.address("1967 Jaguar E-Type öl & filter?"))
        assertTrue(BrowserSearch.GOOGLE.address("oil").endsWith("?q=oil"))
    }
}
