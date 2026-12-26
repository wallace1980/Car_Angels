package com.carangels.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModelVersionTest {
    private val model = ModelCatalog.models.first()
    private val newer = ModelVersion("a".repeat(64), 1_000, "b".repeat(40), 1_760_370_803_000)

    @Test fun `reads what Hugging Face answers`() {
        val json = """[{"type":"file","oid":"6dc4","size":613722264,"lfs":{"oid":"c5f39b41","size":613722264,"pointerSize":134},
            "path":"Qwen3-0.6B.litertlm","lastCommit":{"id":"e6687177","title":"replace the tokenizer","date":"2026-10-13T15:53:23.000Z"}}]"""
        assertEquals(ModelVersion("c5f39b41", 613_722_264, "e6687177", 1_791_906_803_000), ModelRegistry.read(json, "Qwen3-0.6B.litertlm"))
        assertNull(ModelRegistry.read("[]", "Qwen3-0.6B.litertlm"))
    }

    @Test fun `survives storage`() {
        assertEquals(newer, ModelVersion.parse(newer.toString()))
        assertEquals(model.tested, ModelVersion.parse(model.tested.toString()))
        assertNull(ModelVersion.parse("damaged"))
        assertNull(ModelVersion.parse(null))
    }

    @Test fun `takes the newest version that works and fits`() {
        assertEquals(newer, model.wanted(newer, 2_000) { false })
        assertEquals(model.tested, model.wanted(null, 2_000) { false })
        assertEquals(model.tested, model.wanted(newer, 2_000) { it == newer.sha256 })
        assertEquals(model.tested, model.wanted(newer, 999) { false })
    }

    @Test fun `downloads exactly the version that was checked`() =
        assertEquals("https://huggingface.co/litert-community/${model.repository}/resolve/${newer.revision}/${model.fileName}", model.url(newer))
}
