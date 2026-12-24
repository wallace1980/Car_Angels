package com.carangels.app.ai

import com.carangels.app.ai.Accelerator.CPU
import com.carangels.app.ai.Accelerator.GPU
import com.carangels.app.ai.Accelerator.NPU
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class InferencePlannerTest {
    private val gb = 1L shl 30
    private val s25 = DeviceProfile(
        chip = "SM8750", totalMemory = 12 * gb, freeMemory = 6 * gb, freeStorage = 100 * gb,
        cpuCores = 8, cpuThreads = 6, hasGpu = true, hasNpu = true,
    )
    private val emulator = s25.copy(chip = "ranchu", hasGpu = false, hasNpu = false)

    private fun plan(
        model: String,
        device: DeviceProfile = s25,
        bytes: Long = gb,
        choice: Accelerator? = null,
        skipped: Set<Accelerator> = emptySet(),
    ) = InferencePlanner.plan(model, bytes, device, choice, skipped)

    private fun assertRefused(block: () -> Unit) {
        assertThrows(ModelNotUsableException::class.java) { block() }
    }

    @Test fun `a general model prefers the GPU and falls back to the CPU`() =
        assertEquals(listOf(GPU, CPU), plan("gemma-4-E2B-it.litertlm"))

    @Test fun `a model compiled for this chip runs on the NPU`() =
        assertEquals(listOf(NPU), plan("Gemma3-1B-IT_q4_ekv1280_sm8750.litertlm"))

    @Test fun `a model compiled for another chip is refused`() =
        assertRefused { plan("Gemma3-1B-IT_q4_ekv1280_sm8650.litertlm") }

    @Test fun `an emulator uses the CPU`() =
        assertEquals(listOf(CPU), plan("gemma-4-E2B-it.litertlm", emulator))

    @Test fun `a manual choice is respected or refused, never replaced`() {
        assertEquals(listOf(CPU), plan("gemma-4-E2B-it.litertlm", choice = CPU))
        assertRefused { plan("gemma-4-E2B-it.litertlm", choice = NPU) }
    }

    @Test fun `automatic avoids an accelerator that crashed, but the owner can retry it`() {
        assertEquals(listOf(CPU), plan("gemma-4-E2B-it.litertlm", skipped = setOf(GPU)))
        assertEquals(listOf(GPU), plan("gemma-4-E2B-it.litertlm", choice = GPU, skipped = setOf(GPU)))
        assertRefused { plan("Gemma3-1B-IT_sm8750.litertlm", skipped = setOf(NPU)) }
    }

    @Test fun `a model that cannot fit in memory is refused`() =
        assertRefused { plan("huge.litertlm", bytes = 10 * gb) }

    @Test fun `AI threads use fast cores and leave two free`() {
        assertEquals(6, DeviceProbe.threadsForAi(List(6) { 3_530_000L } + List(2) { 4_470_000L }))
        assertEquals(4, DeviceProbe.threadsForAi(List(4) { 1_800_000L } + List(4) { 3_200_000L }))
        assertEquals(1, DeviceProbe.threadsForAi(listOf(0L, 0L)))
    }
}
