package cn.edu.haust.campusassistant.ui.screen

import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SponsorsStoreTest {

    private class MemoryCacheStorage(var raw: String? = null) : SponsorsStore.CacheStorage {
        override fun load(): String? = raw
        override fun save(rawJson: String) {
            raw = rawJson
        }
    }

    @Test
    fun `normalizeManifest filters hidden blank nonpositive and sorts descending preserving ties`() {
        val raw = """
            {
              "schemaVersion": 2,
              "published": false,
              "updatedAt": "2026-12-15T12:00:00Z",
              "title": "   ",
              "subtitle": "",
              "entries": [
                { "name": "隐藏同学", "amount": 50, "hidden": true },
                { "name": "   ", "amount": 20 },
                { "name": "零元", "amount": 0 },
                { "name": "负数", "amount": -3.5 },
                { "name": "非数字", "amount": "abc" },
                { "name": "同额乙", "amount": 10.0, "date": "2026-12-02" },
                { "name": "第一名", "amount": 18.886, "date": "2026-12-03", "note": "感谢" },
                { "name": "同额甲", "amount": 10, "note": "加油" },
                { "name": "末位", "amount": 1.234 }
              ]
            }
        """.trimIndent()

        val normalized = SponsorsStore.normalizeManifest(raw)
        assertNotNull(normalized)
        normalized!!
        assertEquals(2, normalized.schemaVersion)
        assertFalse(normalized.published)
        assertEquals("2026-12-15T12:00:00Z", normalized.updatedAt)
        assertEquals(SponsorsStore.DEFAULT_TITLE, normalized.title)
        assertEquals(SponsorsStore.DEFAULT_SUBTITLE, normalized.subtitle)
        assertEquals(4, normalized.entries.size)
        assertEquals(
            listOf("第一名", "同额乙", "同额甲", "末位"),
            normalized.entries.map { it.name },
        )
        assertEquals(18.89, normalized.entries[0].amount, 0.0001)
        assertEquals(10.0, normalized.entries[1].amount, 0.0001)
        assertEquals("2026-12-02", normalized.entries[1].date)
        assertEquals(10.0, normalized.entries[2].amount, 0.0001)
        assertEquals("加油", normalized.entries[2].note)
        assertEquals(1.23, normalized.entries[3].amount, 0.0001)

        assertNull(SponsorsStore.normalizeManifest("[]"))
        assertNull(SponsorsStore.normalizeManifest("{}"))
        assertNull(SponsorsStore.normalizeManifest("not-json"))
    }

    @Test
    fun `readCached and writeCached roundtrip normalized manifest and reject corruption`() {
        val storage = MemoryCacheStorage()
        assertNull(SponsorsStore.readCached(storage))

        val manifest = SponsorsManifest(
            schemaVersion = 1,
            published = true,
            updatedAt = "2026-12-15T10:00:00Z",
            title = "致谢榜",
            subtitle = "谢谢投喂",
            entries = listOf(
                SponsorEntry("甲同学", 12.5, date = "2026-12-10", note = "支持"),
                SponsorEntry("乙同学", 5.0),
            ),
        )
        SponsorsStore.writeCached(manifest, storage)
        assertEquals(manifest, SponsorsStore.readCached(storage))

        storage.raw = "{invalid-json"
        assertNull(SponsorsStore.readCached(storage))
    }

    @Test
    fun `fetchRemote overwrites cache on success and falls back to cache or bundled on failure`() = runBlocking {
        val storage = MemoryCacheStorage()
        val remoteJson = """
            {
              "schemaVersion": 1,
              "published": true,
              "updatedAt": "2026-12-15T15:00:00Z",
              "title": "最新投喂",
              "subtitle": "感谢",
              "entries": [
                { "name": "远端第一", "amount": 20, "date": "2026-12-15", "note": "继续冲" }
              ]
            }
        """.trimIndent()

        val okRes = SponsorsStore.fetchRemote(
            repo = "owner/repo",
            storage = storage,
            fetcher = { urls -> remoteJson to urls.first() },
        )
        assertTrue(okRes.ok)
        assertFalse(okRes.fromCache)
        assertTrue(okRes.sourceUrl?.contains("owner/repo") == true)
        assertEquals(listOf("远端第一"), okRes.manifest.entries.map { it.name })
        assertEquals(listOf("远端第一"), SponsorsStore.readCached(storage)?.entries?.map { it.name })

        val cachedFallback = SponsorsStore.fetchRemote(
            repo = "owner/repo",
            storage = storage,
            fetcher = { throw IOException("timeout") },
        )
        assertFalse(cachedFallback.ok)
        assertTrue(cachedFallback.fromCache)
        assertEquals(listOf("远端第一"), cachedFallback.manifest.entries.map { it.name })

        val emptyStorage = MemoryCacheStorage()
        val bundledFallback = SponsorsStore.fetchRemote(
            repo = "owner/repo",
            storage = emptyStorage,
            fetcher = { throw IOException("offline") },
        )
        assertFalse(bundledFallback.ok)
        assertFalse(bundledFallback.fromCache)
        assertEquals(SponsorsStore.BUNDLED_MANIFEST, bundledFallback.manifest)
    }

    @Test
    fun `fetchRemote skips network when repo unconfigured`() = runBlocking {
        val storage = MemoryCacheStorage()
        var called = false
        val unconfigured = SponsorsStore.fetchRemote(
            repo = "YOUR_GITHUB_USER/kexiaomiao",
            storage = storage,
            fetcher = {
                called = true
                "{}" to "unused"
            },
        )
        assertFalse(called)
        assertFalse(unconfigured.ok)
        assertFalse(unconfigured.fromCache)
        assertEquals("未配置云端仓库", unconfigured.error)
        assertEquals(SponsorsStore.BUNDLED_MANIFEST, unconfigured.manifest)

        val invalid = SponsorsStore.fetchRemote(
            repo = "bad repo name",
            storage = storage,
            fetcher = {
                called = true
                "{}" to "unused"
            },
        )
        assertFalse(called)
        assertEquals("未配置云端仓库", invalid.error)
    }

    @Test
    fun `buildSponsorsUrls emits mirrors then raw then jsdelivr without duplicates`() {
        val urls = SponsorsStore.buildSponsorsUrls(
            repo = "asweopqvcbmbko-cmyk/kexiaomiao",
            branch = "main",
            cacheBuster = 123456L,
        )
        val raw = "https://raw.githubusercontent.com/asweopqvcbmbko-cmyk/kexiaomiao/main/sponsors.json?t=123456"
        val expectedMirrors = UpdateCenter.GITHUB_MIRROR_PREFIXES.map { it + raw }
        val expected = expectedMirrors + raw +
            "https://cdn.jsdelivr.net/gh/asweopqvcbmbko-cmyk/kexiaomiao@main/sponsors.json"
        assertEquals(expected, urls)
        assertEquals(urls.distinct().size, urls.size)
    }

    @Test
    fun `bundled manifest matches reference 8 entries sorted descending`() {
        val bundled = SponsorsStore.BUNDLED_MANIFEST
        assertTrue(bundled.published)
        assertEquals(8, bundled.entries.size)
        assertEquals(
            listOf("匿名同学", "落", "雨与卡布奇诺", ": )", "匿名同学", "匿名同学", "匿名同学", "安逸沦也"),
            bundled.entries.map { it.name },
        )
        assertEquals(listOf(10.0, 10.0, 10.0, 10.0, 5.0, 5.0, 4.0, 1.0), bundled.entries.map { it.amount })
    }
}
