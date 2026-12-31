package com.carangels.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelCatalogTest {
    @Test fun `every model stays under 6 GB of memory`() =
        ModelCatalog.models.forEach { assertTrue(it.name, maxOf(it.memory, it.bytes) < InferencePlanner.MAX_MODEL_MEMORY) }

    @Test fun `every model can be downloaded and checked`() = ModelCatalog.models.forEach {
        assertTrue(it.name, it.url(it.tested).startsWith("https://huggingface.co/litert-community/"))
        assertTrue(it.name, Regex("[0-9a-f]{64}").matches(it.sha256))
        assertTrue(it.name, Regex("[0-9a-f]{40}").matches(it.revision))
    }

    @Test fun `there are ten different models and one comes from Mistral`() {
        assertEquals(10, ModelCatalog.models.size)
        assertEquals(10, ModelCatalog.models.map { it.sha256 }.toSet().size)
        assertTrue(ModelCatalog.models.any { "Mistral" in it.maker })
    }

    @Test fun `the suggested model is the best one that fits`() {
        assertEquals("Gemma 4 E4B", ModelCatalog.best(11_400_000_000)?.name)
        val small = checkNotNull(ModelCatalog.best(5_600_000_000))
        assertTrue(small.name, small.phoneMemory <= 6)
        assertTrue(ModelCatalog.models.none { it.phoneMemory <= 6 && it.quality > small.quality })
        assertEquals(null, ModelCatalog.best(900_000_000))
    }
}
