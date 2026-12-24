package com.carangels.app.ai

class ModelNotUsableException(message: String) : Exception(message)

/** Decides which accelerators to try for a model, best first. */
object InferencePlanner {
    /** No model may use more than 6 GB, whatever the phone. */
    const val MAX_MODEL_MEMORY = 6_000_000_000L

    // NPU models are compiled for one chip, and the publisher puts that chip in the file name.
    private val CHIP_IN_NAME = Regex("""(?:sm|qcs|mt)\d{4}""", RegexOption.IGNORE_CASE)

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
        if (modelBytes > minOf((device.totalMemory * 0.6).toLong(), MAX_MODEL_MEMORY)) {
            throw ModelNotUsableException("this model is too large for the phone's memory")
        }

        val target = targetChip(modelName)
        val possible = when {
            target == null -> buildList {
                if (device.hasGpu) add(Accelerator.GPU)
                add(Accelerator.CPU)
            }
            target == device.chip.uppercase() && device.hasNpu -> listOf(Accelerator.NPU)
            else -> throw ModelNotUsableException("this model only runs on the $target NPU, and this phone has ${device.chip}")
        }

        if (choice != null) {
            if (choice in possible) return listOf(choice)
            throw ModelNotUsableException(
                if (choice == Accelerator.NPU) "the NPU needs a model built for ${device.chip}"
                else "this model cannot run on the $choice",
            )
        }
        return (possible - skipped).ifEmpty {
            throw ModelNotUsableException("it closed the app last time. Choose the ${possible.first()} above to retry")
        }
    }
}
