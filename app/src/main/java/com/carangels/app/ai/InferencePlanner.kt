package com.carangels.app.ai

import androidx.annotation.StringRes
import com.carangels.app.R
import com.carangels.app.UserException

class ModelNotUsableException(log: String, @StringRes text: Int, vararg details: Any) : UserException(log, text, *details)

/**
 * How a model will run.
 *
 * @param accelerators to try, best first
 * @param threads for the part that runs on the CPU
 * @param context how much text the model keeps in mind, in tokens
 */
data class RunPlan(val accelerators: List<Accelerator>, val threads: Int, val context: Int)

/**
 * How fast a model really was on this phone.
 *
 * @param readMs to read 1,000 characters
 * @param writeMs to write 1,000 characters
 */
data class Speed(val readMs: Int, val writeMs: Int) {
    /** For a usual question, with several pages of a manual to read, in seconds. */
    val usualAnswer get() = (readMs * 8L + writeMs * 1.2f) / 1000f

    /** One slow answer, for example in a hot phone, should not decide alone. */
    fun with(next: Speed) = Speed((readMs * 2 + next.readMs) / 3, (writeMs * 2 + next.writeMs) / 3)
}

/** Decides alone how a model runs best on this phone. The owner has nothing to set. */
object InferencePlanner {
    /** No model may use more than 6 GB, whatever the phone. */
    const val MAX_MODEL_MEMORY = 6_000_000_000L
    const val SMALL_CONTEXT = 4096
    const val LARGE_CONTEXT = 8192

    /** From this amount of memory a phone has room for the large context. "12 GB" phones report a little over 11. */
    private const val ROOMY_PHONE = 10_000_000_000L

    /** When a usual answer takes longer than this, the next start tries the CPU once, to compare. */
    private const val SLOW_ANSWER = 90f

    // NPU models are compiled for one chip, and the publisher puts that chip in the file name.
    private val CHIP_IN_NAME = Regex("""(?:sm|qcs|mt)\d{4}""", RegexOption.IGNORE_CASE)

    /** The largest model file this phone can run, in bytes. */
    fun largestModel(device: DeviceProfile): Long = minOf((device.totalMemory * 0.6).toLong(), MAX_MODEL_MEMORY)

    fun targetChip(modelName: String): String? = CHIP_IN_NAME.find(modelName)?.value?.uppercase()

    /**
     * The NPU uses the least energy but only runs models compiled for its chip. Any other model goes to the GPU, which
     * reads long manual pages many times faster than the CPU. The CPU always works, and takes over when the GPU is
     * missing, crashed before, or turned out to be slower on this phone.
     *
     * @param skipped accelerators that crashed the app before
     * @param speeds measured during earlier answers of this model
     * @param modelContext the most text the model file allows, in tokens
     */
    fun plan(
        modelName: String,
        modelBytes: Long,
        device: DeviceProfile,
        skipped: Set<Accelerator> = emptySet(),
        speeds: Map<Accelerator, Speed> = emptyMap(),
        modelContext: Int = SMALL_CONTEXT,
    ): RunPlan {
        // Weights stay in memory while the model runs, next to Android and its working buffers.
        if (modelBytes > largestModel(device)) {
            throw ModelNotUsableException("Too large for the memory", R.string.problem_model_memory)
        }

        val target = targetChip(modelName)
        val possible = when {
            target == null -> buildList {
                if (device.hasGpu) add(Accelerator.GPU)
                add(Accelerator.CPU)
            }
            target == device.chip.uppercase() && device.hasNpu -> listOf(Accelerator.NPU)
            else -> throw ModelNotUsableException("Built for $target", R.string.problem_model_chip, target, device.chip)
        }
        val usable = (possible - skipped).ifEmpty {
            throw ModelNotUsableException("Crashed last time", R.string.problem_model_crashed, possible.first().name)
        }
        // Fewer cores make less heat. A phone that has to cool down would slow all of them.
        val threads = if (device.hot || device.savingPower) (device.cpuThreads / 2).coerceAtLeast(1) else device.cpuThreads
        val roomy = device.totalMemory >= ROOMY_PHONE && modelContext >= LARGE_CONTEXT
        return RunPlan(fastestFirst(usable, speeds), threads, if (roomy) LARGE_CONTEXT else minOf(modelContext, SMALL_CONTEXT))
    }

    private fun fastestFirst(usable: List<Accelerator>, speeds: Map<Accelerator, Speed>): List<Accelerator> {
        val gpu = speeds[Accelerator.GPU]?.usualAnswer ?: return usable
        val cpu = speeds[Accelerator.CPU]?.usualAnswer
        val cpuFirst = if (cpu == null) gpu > SLOW_ANSWER else cpu < gpu
        return if (cpuFirst) usable.sortedByDescending { it == Accelerator.CPU } else usable
    }
}
