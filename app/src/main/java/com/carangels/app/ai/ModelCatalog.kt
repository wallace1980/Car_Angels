package com.carangels.app.ai

import androidx.annotation.StringRes
import com.carangels.app.R

/**
 * A free model that can be downloaded in the app.
 *
 * [revision], [bytes] and [sha256] describe the version this app was made with. [ModelUpdates] looks for newer ones.
 *
 * @param repository on huggingface.co/litert-community. All are open to download without an account.
 * @param revision the exact published version, so the size and checksum stay true
 * @param memory the highest use its publisher measured on a phone, on the CPU or GPU, in bytes
 * @param phoneMemory the smallest phone we offer it to, in GB as printed on the box
 * @param quality 1 (basic) to 5 (best), used only to sort
 */
data class CatalogModel(
    val name: String,
    val maker: String,
    val license: String,
    @StringRes val summary: Int,
    val repository: String,
    val revision: String,
    val fileName: String,
    val bytes: Long,
    val sha256: String,
    val memory: Long,
    val phoneMemory: Int,
    val quality: Int,
) {
    val tested get() = ModelVersion(sha256, bytes, revision, published = null)

    fun url(version: ModelVersion) = "https://huggingface.co/$PUBLISHER/$repository/resolve/${version.revision}/$fileName"

    companion object {
        const val PUBLISHER = "litert-community"
    }
}

enum class ModelOrder(@StringRes val label: Int, val comparator: Comparator<CatalogModel>) {
    QUALITY(R.string.models_order_quality, compareByDescending { it.quality }),
    SIZE(R.string.models_order_size, compareBy { it.bytes }),
    MEMORY(R.string.models_order_memory, compareBy { it.memory }),
}

/** Chosen for phones: every model here peaks below 6 GB of memory. Figures are from the model cards, December 2026. */
object ModelCatalog {
    val models = listOf(
        CatalogModel(
            name = "Gemma 4 E4B", maker = "Google", license = "Apache 2.0", summary = R.string.model_gemma4_e4b,
            repository = "gemma-4-E4B-it-litert-lm", revision = "b36a48015f01c40eb6f973fc4dd3b7e67d1f734e",
            fileName = "gemma-4-E4B-it.litertlm", bytes = 3_486_040_064,
            sha256 = "5fe10535721076d52470ace26f54952b1648fbbaf5e56f707e5432a74dc5bd1d",
            memory = 3_300_000_000, phoneMemory = 8, quality = 5,
        ),
        CatalogModel(
            name = "Gemma 4 E2B", maker = "Google", license = "Apache 2.0", summary = R.string.model_gemma4_e2b,
            repository = "gemma-4-E2B-it-litert-lm", revision = "c6a1202a829ddd234650c1adaebfa7215c935c8b",
            fileName = "gemma-4-E2B-it.litertlm", bytes = 2_481_831_936,
            sha256 = "3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415",
            memory = 1_700_000_000, phoneMemory = 6, quality = 4,
        ),
        CatalogModel(
            name = "Qwen 3.5 2B", maker = "Alibaba", license = "Apache 2.0", summary = R.string.model_qwen35_2b,
            repository = "Qwen3.5-2B", revision = "fdb1d1b6e0386a28c8261c1bfba0c82f2cb7e680",
            fileName = "Qwen3.5-2B_int8.litertlm", bytes = 2_119_843_840,
            sha256 = "c2438cb9c050220e667366b4beeca4daac56e693b226420674f53fc40f007c49",
            memory = 4_200_000_000, phoneMemory = 8, quality = 3,
        ),
        CatalogModel(
            name = "Qwen 3 1.7B", maker = "Alibaba", license = "Apache 2.0", summary = R.string.model_qwen3_17b,
            repository = "Qwen3-1.7B", revision = "3e71fdc616e563401dead2e0992fbf39c79390f6",
            fileName = "Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm", bytes = 977_184_032,
            sha256 = "2a72330b504a6596d53a2c00923c57173b10f1b83e6a541213ffec08d1fc5de8",
            memory = 2_500_000_000, phoneMemory = 6, quality = 2,
        ),
        CatalogModel(
            name = "Qwen 2.5 1.5B", maker = "Alibaba", license = "Apache 2.0", summary = R.string.model_qwen25_15b,
            repository = "Qwen2.5-1.5B-Instruct", revision = "60257f9f1d00ca1f24cc5ce3b829b4139be1ca2b",
            fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm", bytes = 1_597_922_856,
            sha256 = "c4a9b7289365ab80fe599b844b77ad253eb3c53fb0e5d963d699146a6f01255e",
            memory = 2_200_000_000, phoneMemory = 6, quality = 2,
        ),
        CatalogModel(
            name = "Qwen 3 0.6B", maker = "Alibaba", license = "Apache 2.0", summary = R.string.model_qwen3_06b,
            repository = "Qwen3-0.6B", revision = "8d42ab5f1db14cad987fac57aeb17d070f9e180d",
            fileName = "Qwen3-0.6B.litertlm", bytes = 613_722_264,
            sha256 = "c5f39b4191926786c3e6668b62af4d6eb15248dfc7a5348252a9b406f33f2108",
            memory = 2_900_000_000, phoneMemory = 6, quality = 1,
        ),
    )

    fun byFile(fileName: String) = models.find { it.fileName == fileName }
}
