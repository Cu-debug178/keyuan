package cn.edu.haust.campusassistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UpdateCacheClearTest {
    @Test
    fun clearUpdateCacheFilesOnlyDeletesRegularFilesAndKeepsDirectory() {
        val dir = File(System.getProperty("java.io.tmpdir"), "kxm-update-cache-" + System.nanoTime()).apply { mkdirs() }
        val a = File(dir, "a.apk").apply { writeText("a") }
        val b = File(dir, "b.part").apply { writeText("b") }
        val sub = File(dir, "sub").apply { mkdirs() }
        assertEquals(2, clearUpdateCacheFiles(dir))
        assertFalse(a.exists())
        assertFalse(b.exists())
        assertTrue(sub.isDirectory)
        assertTrue(dir.exists())
        dir.deleteRecursively()
    }
}