package com.carangels.app.ai

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ModelFilesTest {
    @get:Rule val temporary = TemporaryFolder()
    private lateinit var folder: File
    private lateinit var cache: File

    @Before fun folders() {
        folder = temporary.newFolder("models")
        cache = temporary.newFolder("cache")
    }

    private fun files(app: Int = 6) = ModelFiles(folder, cache, app)

    private fun ModelFiles.download(text: String): String {
        partial(NAME).writeText(text)
        return ModelFiles.checksum(partial(NAME)).also { assertTrue(install(NAME, it)) }
    }

    /** A model from before the app kept notes, last changed yesterday. */
    private fun old() = File(folder, NAME).apply { writeText("old"); setLastModified(System.currentTimeMillis() - 86_400_000) }

    @Test fun `a file nobody noted counts as working and gets its checksum`() {
        val model = old()
        assertTrue(files().isProven(model))
        assertEquals(ModelFiles.checksum(model), files().sha256(model))
        assertFalse(files().reject(model))
        assertEquals("old", model.readText())
    }

    @Test fun `the version before stays until the new one has started`() {
        val model = old()
        val files = files()
        files.download("newer")
        assertEquals("newer", model.readText())
        assertEquals(8, files.storage(model))
        assertFalse(files.isProven(model))
        files.accept(model)
        assertEquals(5, files.storage(model))
        assertTrue(files().isProven(model))
    }

    @Test fun `a new version that does not start is replaced by the one before`() {
        val model = old()
        val before = files().sha256(model)
        val files = files()
        val sha256 = files.download("broken")
        assertTrue(files.reject(model))
        assertEquals("old", model.readText())
        assertEquals(before, files.sha256(model))
        assertTrue(files.isRejected(sha256))
        assertEquals(listOf(model), files.list())
    }

    @Test fun `the next version of the app tries again, and so does the owner`() {
        old()
        val sha256 = files().run { download("broken").also { reject(file(NAME)) } }
        assertTrue(files(6).isRejected(sha256))
        assertFalse(files(7).isRejected(sha256))
        files().forgetRejections()
        assertFalse(files().isRejected(sha256))
    }

    @Test fun `a model that closed the app is rejected at the next start`() {
        val model = old()
        files().run { download("crashes"); beginStart(model) } // And the app is gone.
        val next = files()
        assertTrue(next.recover())
        assertEquals("old", model.readText())
        assertFalse(next.recover())
    }

    @Test fun `a crash of a model that worked before does not remove it`() {
        val model = old()
        files().beginStart(model)
        assertFalse(files().recover())
        assertTrue(model.exists())
    }

    @Test fun `two updates without a start keep the last one that worked`() {
        val model = old()
        val files = files()
        files.download("second")
        files.download("third")
        assertEquals("third", model.readText())
        assertTrue(files.reject(model))
        assertEquals("old", model.readText())
    }

    @Test fun `a file copied in from a computer is not mistaken for the noted one`() {
        val model = old()
        files().download("newer")
        model.writeText("from a computer")
        assertEquals(ModelFiles.checksum(model), files().sha256(model))
    }

    @Test fun `deleting frees everything that belongs to the model`() {
        old()
        val files = files()
        files.download("newer")
        File(cache, "${NAME}_1_3.xnnpack_cache").writeText("prepared")
        File(cache, "other.litertlm_1_3.xnnpack_cache").writeText("prepared")
        files.delete(NAME)
        assertEquals(listOf("versions.properties"), folder.list()?.toList())
        assertEquals(listOf("other.litertlm_1_3.xnnpack_cache"), cache.list()?.toList())
        File(cache, "garage.db.lck").writeText("")
        files.cleanCache()
        assertEquals(listOf("garage.db.lck"), cache.list()?.toList())
    }

    @Test fun `weights prepared for one version are never used for another`() {
        val model = old()
        val files = files()
        val prepared = File(cache, "${NAME}_1_3.xnnpack_cache")
        prepared.writeText("from old")
        files.download("newer")
        assertFalse(prepared.exists())
        prepared.writeText("from newer")
        files.reject(model)
        assertFalse(prepared.exists())
    }

    @Test fun `the app start frees weights that no longer match their file`() {
        val model = old()
        val right = File(cache, "${NAME}_${model.lastModified() / 1000}_3.xnnpack_cache").apply { writeText("") }
        val wrong = File(cache, "${NAME}_1_3.xnnpack_cache").apply { writeText("") }
        files().cleanCache()
        assertTrue(right.exists())
        assertFalse(wrong.exists())
    }

    private companion object {
        const val NAME = "model.litertlm"
    }
}
