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

    @Test fun `sorting by download starts with the smallest`() =
        assertEquals("Qwen 3 0.6B", ModelCatalog.models.sortedWith(ModelOrder.SIZE.comparator).first().name)
}
