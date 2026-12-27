package com.carangels.app.ai

import com.carangels.app.ai.Accelerator.CPU
import com.carangels.app.ai.Accelerator.GPU
import com.carangels.app.ai.Accelerator.NPU
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class InferencePlannerTest {
    private val gb = 1L shl 30
    private val s25 = DeviceProfile(
        chip = "SM8750", totalMemory = 12 * gb, freeMemory = 6 * gb, freeStorage = 100 * gb,
        cpuCores = 8, cpuThreads = 6, hasGpu = true, hasNpu = true,
    )
    private val emulator = s25.copy(chip = "ranchu", hasGpu = false, hasNpu = false)

    private fun plan(
        model: String = "gemma-4-E2B-it.litertlm",
        device: DeviceProfile = s25,
        bytes: Long = gb,
        skipped: Set<Accelerator> = emptySet(),
        speeds: Map<Accelerator, Speed> = emptyMap(),
        context: Int = 4096,
    ) = InferencePlanner.plan(model, bytes, device, skipped, speeds, context)

    private fun assertRefused(block: () -> Unit) {
        assertThrows(ModelNotUsableException::class.java) { block() }
    }

    @Test fun `a general model prefers the GPU and falls back to the CPU`() =
        assertEquals(listOf(GPU, CPU), plan().accelerators)

    @Test fun `a model compiled for this chip runs on the NPU`() =
        assertEquals(listOf(NPU), plan("Gemma3-1B-IT_q4_ekv1280_sm8750.litertlm").accelerators)

    @Test fun `a model compiled for another chip is refused`() =
        assertRefused { plan("Gemma3-1B-IT_q4_ekv1280_sm8650.litertlm") }

    @Test fun `an emulator uses the CPU`() = assertEquals(listOf(CPU), plan(device = emulator).accelerators)

    @Test fun `an accelerator that crashed is avoided`() {
        assertEquals(listOf(CPU), plan(skipped = setOf(GPU)).accelerators)
        assertRefused { plan("Gemma3-1B-IT_sm8750.litertlm", skipped = setOf(NPU)) }
        assertRefused { plan(skipped = setOf(GPU, CPU)) }
    }

    @Test fun `measured speed decides between GPU and CPU`() {
        val quick = Speed(readMs = 200, writeMs = 5_000)
        val slow = Speed(readMs = 9_000, writeMs = 40_000)
        assertEquals("A fast GPU needs no comparison", GPU, plan(speeds = mapOf(GPU to quick)).accelerators.first())
        assertEquals("A slow GPU is compared with the CPU once", CPU, plan(speeds = mapOf(GPU to slow)).accelerators.first())
        assertEquals(CPU, plan(speeds = mapOf(GPU to slow, CPU to quick)).accelerators.first())
        assertEquals(GPU, plan(speeds = mapOf(GPU to quick, CPU to slow)).accelerators.first())
        assertTrue("The other one stays as a way out", plan(speeds = mapOf(GPU to slow, CPU to quick)).accelerators.last() == GPU)
    }

    @Test fun `a hot or saving phone uses fewer cores`() {
        assertEquals(6, plan().threads)
        assertEquals(3, plan(device = s25.copy(hot = true)).threads)
        assertEquals(3, plan(device = s25.copy(savingPower = true)).threads)
        assertEquals(1, plan(device = s25.copy(hot = true, cpuThreads = 1)).threads)
    }

    @Test fun `only a phone and a model with room get the large memory`() {
        assertEquals(8192, plan(context = 32768).context)
        assertEquals(4096, plan(context = 32768, device = s25.copy(totalMemory = 8 * gb)).context)
        assertEquals(4096, plan().context)
        assertEquals(1280, plan(context = 1280).context)
    }

    @Test fun `a model that cannot fit in memory is refused`() = assertRefused { plan(bytes = 10 * gb) }

    @Test fun `AI threads use fast cores and leave two free`() {
        assertEquals(6, DeviceProbe.threadsForAi(List(6) { 3_530_000L } + List(2) { 4_470_000L }))
        assertEquals(4, DeviceProbe.threadsForAi(List(4) { 1_800_000L } + List(4) { 3_200_000L }))
        assertEquals(1, DeviceProbe.threadsForAi(listOf(0L, 0L)))
    }
}
