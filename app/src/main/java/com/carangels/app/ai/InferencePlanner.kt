package com.carangels.app.ai

import androidx.annotation.StringRes
import com.carangels.app.R
import com.carangels.app.UserException

class ModelNotUsableException(log: String, @StringRes text: Int, vararg details: Any) : UserException(log, text, *details)

/** Decides which accelerators to try for a model, best first. */
object InferencePlanner {
    /** No model may use more than 6 GB, whatever the phone. */
    const val MAX_MODEL_MEMORY = 6_000_000_000L

    // NPU models are compiled for one chip, and the publisher puts that chip in the file name.
    private val CHIP_IN_NAME = Regex("""(?:sm|qcs|mt)\d{4}""", RegexOption.IGNORE_CASE)

    /** The largest model file this phone can run, in bytes. */
    fun largestModel(device: DeviceProfile): Long = minOf((device.totalMemory * 0.6).toLong(), MAX_MODEL_MEMORY)

    fun targetChip(modelName: String): String? = CHIP_IN_NAME.find(modelName)?.value?.uppercase()

    /**
     * @param choice what the user picked, or null for automatic
     * @param skipped accelerators that crashed the app before; automatic mode avoids them
     */
    fun plan(
        modelName: String,
        modelBytes: Long,
        device: DeviceProfile,
        choice: Accelerator?,
        skipped: Set<Accelerator>,
    ): List<Accelerator> {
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

        if (choice != null) {
            if (choice in possible) return listOf(choice)
            throw if (choice == Accelerator.NPU) ModelNotUsableException("Not built for the NPU", R.string.problem_model_npu, device.chip)
            else ModelNotUsableException("Cannot run on $choice", R.string.problem_model_accelerator, choice.name)
        }
        return (possible - skipped).ifEmpty {
            throw ModelNotUsableException("Crashed last time", R.string.problem_model_crashed, possible.first().name)
        }
    }
}
