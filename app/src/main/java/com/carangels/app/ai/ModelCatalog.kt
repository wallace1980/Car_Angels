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
 * @param context how much text the file can keep in mind at once, in tokens
 * @param senses true when it also understands pictures and speech, which lets the assistant watch videos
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
    val context: Int = 4096,
    val senses: Boolean = false,
) {
    /** Whether it knows enough about cars to explain a fault. Smaller ones mix up parts and causes. */
    val explains get() = quality >= 3

    /** @param totalMemory of the phone. It reports a little less than the size on the box. */
    fun fits(totalMemory: Long) = totalMemory > phoneMemory * 0.85 * 1_000_000_000

    val tested get() = ModelVersion(sha256, bytes, revision, published = null)

    fun url(version: ModelVersion) = "https://huggingface.co/$PUBLISHER/$repository/resolve/${version.revision}/$fileName"

    companion object {
        const val PUBLISHER = "litert-community"
    }
}

/** Chosen for phones: every model here peaks below 6 GB of memory. Figures are from the model cards, December 2026. */
object ModelCatalog {
    /** The one with the best answers that a phone with this memory can load, or null. */
    fun best(totalMemory: Long): CatalogModel? = models.filter { it.fits(totalMemory) }.maxByOrNull { it.quality }

    val models = listOf(
        CatalogModel(
            name = "Gemma 4 E4B", maker = "Google", license = "Apache 2.0", summary = R.string.model_gemma4_e4b,
            repository = "gemma-4-E4B-it-litert-lm", revision = "b36a48015f01c40eb6f973fc4dd3b7e67d1f734e",
            fileName = "gemma-4-E4B-it.litertlm", bytes = 3_486_040_064,
            sha256 = "5fe10535721076d52470ace26f54952b1648fbbaf5e56f707e5432a74dc5bd1d",
            memory = 3_300_000_000, phoneMemory = 8, quality = 5, context = 32_768, senses = true,
        ),
        CatalogModel(
            name = "Gemma 4 E2B", maker = "Google", license = "Apache 2.0", summary = R.string.model_gemma4_e2b,
            repository = "gemma-4-E2B-it-litert-lm", revision = "c6a1202a829ddd234650c1adaebfa7215c935c8b",
            fileName = "gemma-4-E2B-it.litertlm", bytes = 2_481_831_936,
            sha256 = "3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415",
            memory = 1_700_000_000, phoneMemory = 6, quality = 4, context = 32_768, senses = true,
        ),
        CatalogModel(
            name = "Ministral 3 3B", maker = "Mistral AI", license = "Apache 2.0", summary = R.string.model_ministral3_3b,
            repository = "Ministral-3-3B-Instruct-2512", revision = "0213a89c4ada121767dbcd19c2e7b3c1a9853e27",
            fileName = "Ministral-3-3B-Instruct-2512_q4_gpu_composite_v0200.litertlm", bytes = 2_343_600_128,
            sha256 = "eeac8a676fb8905205de14c8693e3038f8ab3d9f536822bda1c57d0402e8706f",
            memory = 3_700_000_000, phoneMemory = 8, quality = 4,
        ),
        CatalogModel(
            name = "Phi-4 mini", maker = "Microsoft", license = "MIT", summary = R.string.model_phi4_mini,
            repository = "Phi-4-mini-instruct", revision = "56afc01737f19f1b3fc9713be1f9cc859e4684b6",
            fileName = "Phi-4-mini-instruct_multi-prefill-seq_q8_ekv4096.litertlm", bytes = 3_910_090_752,
            sha256 = "7764d4deb53800578307be33039476b38a6c370fff71bedb3c0552563e23ab02",
            memory = 5_300_000_000, phoneMemory = 12, quality = 4,
        ),
        CatalogModel(
            name = "Granite 4.2 3B", maker = "IBM", license = "Apache 2.0", summary = R.string.model_granite42_3b,
            repository = "granite-4.2-3b", revision = "926ad2ac0ced125cfe2af824974fed86f86272f3",
            fileName = "granite-4.2-3b_int4_gpu_composite_v0200.litertlm", bytes = 2_203_041_792,
            sha256 = "62e42907b1b496a3e35a07e8d5a0c27cacda7816d280ae6a0f3baa68072f9dc5",
            memory = 3_700_000_000, phoneMemory = 8, quality = 3,
        ),
        CatalogModel(
            name = "SmolLM3 3B", maker = "Hugging Face", license = "Apache 2.0", summary = R.string.model_smollm3_3b,
            repository = "SmolLM3-3B", revision = "be256c0e93b57a24e72eb2852693f23bcf01b2cc",
            fileName = "SmolLM3-3B.litertlm", bytes = 3_125_231_616,
            sha256 = "f3c9cee57342b8d7e9507126c754f74263ce8394afc5658cd79585ba89453244",
            memory = 4_400_000_000, phoneMemory = 8, quality = 3,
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
