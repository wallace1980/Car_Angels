package com.carangels.app.ai

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import java.io.File

enum class Accelerator { NPU, GPU, CPU }

/** What this phone can offer the LLM. */
data class DeviceProfile(
    val chip: String,
    val totalMemory: Long,
    val freeMemory: Long,
    val freeStorage: Long,
    val cpuCores: Int,
    val cpuThreads: Int,
    val hasGpu: Boolean,
    val hasNpu: Boolean,
    /** Android already slows the phone down to cool it. */
    val hot: Boolean = false,
    val savingPower: Boolean = false,
)

class DeviceProbe(private val context: Context) {
    val nativeLibraryDir: String = context.applicationInfo.nativeLibraryDir

    // The GPU backend needs OpenCL. Loading it is the only check that works across vendors.
    private val hasOpenCl by lazy { runCatching { System.loadLibrary("OpenCL") }.isSuccess }

    fun profile(): DeviceProfile {
        val memory = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(memory)
        val power = context.getSystemService(PowerManager::class.java)
        val cores = Runtime.getRuntime().availableProcessors()
        return DeviceProfile(
            chip = Build.SOC_MODEL,
            totalMemory = memory.totalMem,
            freeMemory = memory.availMem,
            freeStorage = context.filesDir.usableSpace,
            cpuCores = cores,
            cpuThreads = threadsForAi((0 until cores).map(::maxFrequency)),
            hasGpu = hasOpenCl,
            hasNpu = Build.SOC_MODEL.uppercase() in NPU_CHIPS &&
                File(nativeLibraryDir, "libLiteRtDispatch_Qualcomm.so").exists(),
            hot = power.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE,
            savingPower = power.isPowerSaveMode,
        )
    }

    private fun maxFrequency(core: Int): Long =
        runCatching {
            File("/sys/devices/system/cpu/cpu$core/cpufreq/cpuinfo_max_freq").readText().trim().toLong()
        }.getOrDefault(0)

    companion object {
        /** Snapdragon 8 Gen 2, 8 Gen 3, 8 Elite (Galaxy S25) and 8 Elite Gen 5: the NPU libraries we ship. */
        private val NPU_CHIPS = setOf("SM8550", "SM8650", "SM8750", "SM8850")

        /**
         * Uses the fast cores only, since slow ones hold the others back, and leaves two free for the interface.
         * An unknown frequency (0) counts as fast.
         */
        fun threadsForAi(maxFrequencies: List<Long>): Int {
            val top = maxFrequencies.max()
            val fast = maxFrequencies.count { it == 0L || it >= top * 0.6 }
            return minOf(fast, maxFrequencies.size - 2).coerceIn(1, 6)
        }
    }
}
