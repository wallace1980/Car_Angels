package com.carangels.app.voice

import android.Manifest
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.carangels.app.CarAngelsApp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VoiceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val container get() = (instrumentation.targetContext.applicationContext as CarAngelsApp).container
    private lateinit var usualService: String

    /** Without the phone's own recognition, so that the test service is asked. */
    private val listener by lazy { Listener(instrumentation.targetContext.applicationContext, container.language, hasOnDevice = { false }) }

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes().decodeToString().trim() }

    private fun main(action: () -> Unit) = instrumentation.runOnMainSync(action)

    private fun waitFor(seconds: Int, condition: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + seconds * 1_000
        while (!condition()) {
            assertTrue("It took longer than $seconds seconds", SystemClock.uptimeMillis() < end)
            SystemClock.sleep(30)
        }
    }

    @Before fun useTheTestService() {
        listOf(instrumentation.targetContext, instrumentation.context).forEach {
            instrumentation.uiAutomation.grantRuntimePermission(it.packageName, Manifest.permission.RECORD_AUDIO)
        }
        usualService = shell("settings get secure $SERVICE")
        shell("settings put secure $SERVICE ${instrumentation.context.packageName}/${SpokenQuestionService::class.java.name}")
    }

    @After fun restore() {
        shell(if (usualService == "null") "settings delete secure $SERVICE" else "settings put secure $SERVICE $usualService")
        main { container.speaker.stop(); listener.cancel() }
    }

    @Test fun aSpokenQuestionBecomesText() {
        var heard: String? = null
        val seen = mutableSetOf<String>()
        main { listener.start(online = true, names = listOf("Scarlett"), onText = { heard = it }, onProblem = { heard = "problem $it" }) }
        waitFor(15) { listener.hearing.value?.let { seen += it.text }; heard != null }
        assertEquals(SpokenQuestionService.QUESTION, heard)
        assertTrue("Words appear while speaking: $seen", seen.size > 3)
        assertNull(listener.hearing.value)
    }

    @Test fun finishingEarlyUsesWhatWasSaid() {
        var heard: String? = null
        main { listener.start(online = true, names = emptyList(), onText = { heard = it }, onProblem = { heard = "problem $it" }) }
        waitFor(15) { listener.hearing.value?.text.orEmpty().isNotEmpty() }
        main { listener.finish() }
        waitFor(5) { heard != null }
        assertEquals(SpokenQuestionService.QUESTION, heard)
    }

    @Test fun cancellingForgetsWhatWasSaid() {
        var heard: String? = null
        main { listener.start(online = true, names = emptyList(), onText = { heard = it }, onProblem = { heard = "problem $it" }) }
        waitFor(15) { listener.hearing.value?.text.orEmpty().isNotEmpty() }
        main { listener.cancel() }
        SystemClock.sleep(3_500)
        assertNull(heard)
        assertNull(listener.hearing.value)
    }

    @Test fun theOwnerIsAskedBeforeTheVoiceLeavesThePhone() {
        var problem: ListenProblem? = null
        main { listener.start(online = false, names = emptyList(), onText = {}, onProblem = { problem = it }) }
        assertEquals(ListenProblem.NeedsOnline, problem)
        assertNull(listener.hearing.value)
    }

    @Test fun aServiceThatDoesNotAnswerDoesNotLeaveTheMicrophoneOn() {
        shell("settings put secure $SERVICE ${instrumentation.context.packageName}/no.such.Service")
        var problem: ListenProblem? = null
        main { listener.start(online = true, names = emptyList(), onText = {}, onProblem = { problem = it }) }
        waitFor(15) { problem != null }
        assertNull(listener.hearing.value)
    }

    /** The answer is written sentence by sentence, and the voice must read each one exactly until the end. */
    @Test fun anAnswerIsReadWhileItIsWritten() {
        main {
            container.speaker.start(Speaker.NEW)
            container.speaker.add("**Loosen** the bleed screw [1].")
        }
        assertEquals(Speaker.NEW, container.speaker.reading.value)
        SystemClock.sleep(4_000)
        assertEquals("Still open, because more can follow", Speaker.NEW, container.speaker.reading.value)
        val start = SystemClock.uptimeMillis()
        main {
            container.speaker.add("Tighten it to 11 Nm.")
            container.speaker.rename(7)
            container.speaker.finish()
        }
        assertEquals(7L, container.speaker.reading.value)
        waitFor(20) { container.speaker.reading.value == null }
        assertNull(container.speaker.problem.value)
        assertTrue("A sentence was really spoken", SystemClock.uptimeMillis() - start > 800)
    }

    @Test fun stoppingEndsTheReadingAtOnce() {
        main { container.speaker.read(3, "This is a long answer about the brakes. ".repeat(20)) }
        SystemClock.sleep(1_500)
        assertEquals(3L, container.speaker.reading.value)
        main { container.speaker.stop() }
        assertNull(container.speaker.reading.value)
    }

    private companion object {
        const val SERVICE = "voice_recognition_service"
    }
}
