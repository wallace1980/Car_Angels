package com.carangels.app.data

import com.carangels.app.ui.loadProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaTextTest {
    @Test fun `a moment of a video and its page belong together`() {
        assertEquals(83, VideoReader.second(VideoReader.page(83)))
        assertEquals("1:23", VideoReader.clock(VideoReader.page(83)))
        assertEquals("0:00", VideoReader.clock(1))
    }

    @Test fun `long videos are looked at in larger steps`() {
        assertEquals(3, VideoReader.step(20))
        assertEquals(60, VideoReader.step(3_600))
    }

    @Test fun `a new picture or a new label is a new moment, noise is not`() {
        val before = IntArray(144) { 120 }
        assertFalse(VideoReader.showsNew(before, IntArray(144) { 120 + it % 5 }))
        assertTrue("Another picture", VideoReader.showsNew(before, IntArray(144) { 135 }))
        assertTrue("A label", VideoReader.showsNew(before, IntArray(144) { if (it in 20..24) 90 else 120 }))
    }

    @Test fun `sound gets a correct header`() {
        val wav = VideoReader.wav(ShortArray(16_000) { it.toShort() })
        assertEquals(44 + 32_000, wav.size)
        assertEquals("RIFF", String(wav, 0, 4))
        assertEquals("WAVE", String(wav, 8, 4))
    }

    @Test fun `what the assistant sees and hears is kept with the page`() {
        val text = StudyText.add("FIG 12", "A **brake caliper**\nwith two bolts.", "Now turn it left.")
        assertEquals("FIG 12\nWhat the picture shows: A brake caliper with two bolts.\nWhat is said: Now turn it left.", text)
        assertTrue(StudyText.isStudied(text))
        assertTrue("A picture without a result is not looked at again", StudyText.isStudied(StudyText.add("", "", "")))
        assertFalse(StudyText.isStudied("FIG 12"))
    }

    @Test fun `silence is not a sentence`() {
        assertEquals("", StudyText.spoken("NOTHING"))
        assertEquals("", StudyText.spoken("There is no speech in the recording."))
        assertEquals("Turn the nut left.", StudyText.spoken("\"Turn the nut left.\""))
    }

    @Test fun `the bar always moves and never reaches the end alone`() {
        val steps = (0..60).map { loadProgress(it * 1_000L, 10_000) }
        assertEquals(0f, steps.first())
        assertTrue(steps.zipWithNext().all { (a, b) -> b > a })
        assertTrue(steps.last() < 1f && steps[10] in 0.8f..0.95f)
    }
}
