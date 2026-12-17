package cn.edu.haust.campusassistant.feature.hekehui

import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 河科汇纯函数与解析回归 —— 对齐参考端 v0.3.5 `apps/web/src/lib/hekehui.ts`。
 * 只增不减；每个断言对应一个已经核对过的参考实现细节。
 */
class HekehuiPureTest {

    @Test
    fun documentRedirectsOnlyRequestAllowedHttpsHost() {
        val requested = mutableListOf<String>()
        val client = OkHttpClient.Builder().followRedirects(false).addInterceptor { chain ->
            val request = chain.request()
            requested += request.url.toString()
            val builder = Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .message("fixture").body("document".toResponseBody())
            when (request.url.encodedPath) {
                "/source" -> builder.code(302).header("Location", "/files/lecture.pdf").build()
                "/blocked" -> builder.code(301).header("Location", "http://files.luoyangcampus.cn/out.pdf").build()
                else -> builder.code(200).build()
            }
        }.build()
        val base = "https://files.luoyangcampus.cn"
        executeHekehuiDocument(client, Request.Builder().url("$base/source").build()).use {
            assertEquals("$base/files/lecture.pdf", it.request.url.toString())
        }
        assertThrows(IllegalArgumentException::class.java) {
            executeHekehuiDocument(client, Request.Builder().url("$base/blocked").build())
        }
        assertEquals(listOf("$base/source", "$base/files/lecture.pdf", "$base/blocked"), requested)
    }

    @Test
    fun documentFormatUsesPdfAndDocxContentTypesWithResourceFallback() {
        val docx = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        assertEquals("讲义.docx" to docx, hekehuiDocumentFormat("docx", "application/octet-stream", "讲义.pdf"))
        assertEquals("讲义.pdf" to "application/pdf", hekehuiDocumentFormat("docx", "application/pdf", "讲义.docx"))
        assertEquals("河科汇资料.docx" to docx, hekehuiDocumentFormat("", docx, ".bin"))
    }

    // ── formatBytes ───────────────────────────────────────────────────
    @Test
    fun `formatBytes matches reference boundaries`() {
        assertEquals("未知大小", HekehuiPure.formatBytes(0))
        assertEquals("未知大小", HekehuiPure.formatBytes(-5))
        assertEquals("1 B", HekehuiPure.formatBytes(1))
        assertEquals("1023 B", HekehuiPure.formatBytes(1023))
        assertEquals("1.0 KB", HekehuiPure.formatBytes(1024))
        assertEquals("1.5 KB", HekehuiPure.formatBytes(1536))
        assertEquals("1.00 MB", HekehuiPure.formatBytes(1048576))
        assertEquals("4.82 MB", HekehuiPure.formatBytes(5050507))
        assertEquals("2.15 MB", HekehuiPure.formatBytes(2250659))
    }

    // ── GPA 换算 ──────────────────────────────────────────────────────
    @Test
    fun `scoreToGpa5 is 60 to 1_0 and 100 to 5_0 with failed scores 0`() {
        assertEquals(0.0, HekehuiPure.scoreToGpa5(Double.NaN), 0.0)
        assertEquals(0.0, HekehuiPure.scoreToGpa5(59.0), 0.0)
        assertEquals(1.0, HekehuiPure.scoreToGpa5(60.0), 0.0001)
        assertEquals(1.5, HekehuiPure.scoreToGpa5(65.0), 0.0001)
        assertEquals(3.6, HekehuiPure.scoreToGpa5(86.0), 0.0001)
        assertEquals(4.0, HekehuiPure.scoreToGpa5(90.0), 0.0001)
        assertEquals(5.0, HekehuiPure.scoreToGpa5(100.0), 0.0001)
        assertEquals(5.0, HekehuiPure.scoreToGpa5(120.0), 0.0001)
    }

    @Test
    fun `scoreToGpa4 follows the ten-step ladder`() {
        assertEquals(0.0, HekehuiPure.scoreToGpa4(59.0), 0.0)
        assertEquals(1.0, HekehuiPure.scoreToGpa4(60.0), 0.0)
        assertEquals(1.0, HekehuiPure.scoreToGpa4(63.0), 0.0)
        assertEquals(1.5, HekehuiPure.scoreToGpa4(64.0), 0.0)
        assertEquals(2.0, HekehuiPure.scoreToGpa4(68.0), 0.0)
        assertEquals(2.3, HekehuiPure.scoreToGpa4(72.0), 0.0)
        assertEquals(2.7, HekehuiPure.scoreToGpa4(75.0), 0.0)
        assertEquals(3.0, HekehuiPure.scoreToGpa4(78.0), 0.0)
        assertEquals(3.3, HekehuiPure.scoreToGpa4(82.0), 0.0)
        assertEquals(3.7, HekehuiPure.scoreToGpa4(85.0), 0.0)
        assertEquals(4.0, HekehuiPure.scoreToGpa4(90.0), 0.0)
        assertEquals(4.0, HekehuiPure.scoreToGpa4(100.0), 0.0)
    }

    @Test
    fun `summarizeGpa weights by credits and skips non-positive credits`() {
        val empty = HekehuiPure.summarizeGpa(emptyList())
        assertEquals(0.0, empty.totalCredits, 0.0)
        assertEquals(0.0, empty.avgScore, 0.0)
        assertEquals(0.0, empty.gpa5, 0.0)
        assertEquals(0.0, empty.gpa4, 0.0)

        val zero = HekehuiPure.summarizeGpa(listOf(GpaCourseEntry("x", "零学分", 0.0, 90.0)))
        assertEquals(0.0, zero.totalCredits, 0.0)

        // 默认 3 门：高数A 5.5/86、大学英语 3.5/84、程序设计基础 3.0/91
        val s = HekehuiPure.summarizeGpa(HekehuiPure.DEFAULT_GPA_COURSES)
        assertEquals(12.0, s.totalCredits, 0.0001)
        // avgScore = (86*5.5 + 84*3.5 + 91*3.0) / 12 = (473+294+273)/12 = 86.6667
        assertEquals(86.6667, s.avgScore, 0.001)
        // gpa5 = (3.6*5.5 + 3.4*3.5 + 4.1*3.0) / 12 = (19.8+11.9+12.3)/12 = 3.6667
        assertEquals(3.6667, s.gpa5, 0.001)
        // gpa4 = (3.7*5.5 + 3.3*3.5 + 4.0*3.0) / 12 = (20.35+11.55+12)/12 = 3.6583
        assertEquals(3.6583, s.gpa4, 0.001)
    }

    // ── 收藏 / 过滤 ───────────────────────────────────────────────────
    @Test
    fun `toggleFavorite adds removes and keeps order`() {
        val list = listOf("a", "b")
        assertEquals(listOf("a", "b", "c"), HekehuiPure.toggleFavorite(list, "c"))
        assertEquals(listOf("b"), HekehuiPure.toggleFavorite(list, "a"))
        assertEquals(listOf("a", "c"), HekehuiPure.toggleFavorite(listOf("a", "b", "b", "c"), "b"))
        // 去重在 writeFavorites 里；toggle 只在新增时 distinct
        assertEquals(listOf("a"), HekehuiPure.toggleFavorite(list, "b"))
    }

    @Test
    fun `filterResources matches title course discipline summary case-insensitively`() {
        val items = listOf(
            ResourceItem(id = "1", title = "工程制图讲义", discipline = "机械与车辆", course = "工程制图", summary = "截交线"),
            ResourceItem(id = "2", title = "CET6 Vocabulary", discipline = "外语与四六级", course = "大学英语六级", summary = "学术词汇"),
            ResourceItem(id = "3", title = "高等数学题库", discipline = "高等数学与理化", course = "高等数学A", summary = "极限"),
        )
        assertEquals(3, HekehuiPure.filterResources(items, "", "全部", emptySet()).size)
        assertEquals(1, HekehuiPure.filterResources(items, "cet6", "全部", emptySet()).size)
        assertEquals(1, HekehuiPure.filterResources(items, "截交线", "全部", emptySet()).size)
        assertEquals(1, HekehuiPure.filterResources(items, "外语", "全部", emptySet()).size)
        assertEquals(1, HekehuiPure.filterResources(items, "极限", "全部", emptySet()).size)
        assertEquals(1, HekehuiPure.filterResources(items, "", "机械与车辆", setOf("2")).size)
        assertEquals(1, HekehuiPure.filterResources(items, "", "收藏", setOf("2")).size)
        assertEquals(2, HekehuiPure.filterResources(items, "", "全部", setOf("1", "3")).count { it.id in setOf("1", "3") })
    }

    @Test
    fun `disciplineCounts groups by discipline`() {
        val items = listOf(
            ResourceItem(id = "1", discipline = "外语与四六级"),
            ResourceItem(id = "2", discipline = "外语与四六级"),
            ResourceItem(id = "3", discipline = "机械与车辆"),
        )
        val counts = HekehuiPure.disciplineCounts(items)
        assertEquals(2, counts["外语与四六级"])
        assertEquals(1, counts["机械与车辆"])
        assertEquals(0, counts["计算机与软件"] ?: 0)
    }

    // ── 文档 URL 白名单 / 校验 / 同步判定 ────────────────────────────
    @Test
    fun `document url whitelist allows only files luoyangcampus cn over https`() {
        assertTrue(HekehuiPure.isAllowedDocumentUrl("https://files.luoyangcampus.cn/uploads/a.pdf"))
        assertTrue(HekehuiPure.isAllowedDocumentUrl("HTTPS://FILES.LUOYANGCAmpus.cn/x.docx"))
        assertFalse(HekehuiPure.isAllowedDocumentUrl("http://files.luoyangcampus.cn/a.pdf"))
        assertFalse(HekehuiPure.isAllowedDocumentUrl("https://evil.com/files.luoyangcampus.cn/a.pdf"))
        assertFalse(HekehuiPure.isAllowedDocumentUrl("https://files.luoyangcampus.cn.evil.com/a.pdf"))
        assertFalse(HekehuiPure.isAllowedDocumentUrl("https://other.luoyangcampus.cn/a.pdf"))
        assertFalse(HekehuiPure.isAllowedDocumentUrl("https://files.luoyangcampus.cn@evil.com/a.pdf"))
        assertFalse(HekehuiPure.isAllowedDocumentUrl("https://files.luoyangcampus.cn:8443/a.pdf"))
        assertFalse(HekehuiPure.isAllowedDocumentUrl("file:///sdcard/document.pdf"))
        assertFalse(HekehuiPure.isAllowedDocumentUrl(null))
        assertFalse(HekehuiPure.isAllowedDocumentUrl(""))
    }

    @Test
    fun `gpa input validation matches reference ranges`() {
        assertEquals("请输入有效学分（0.5 ~ 20）", HekehuiPure.validateGpaInput(0.0, 85.0))
        assertEquals("请输入有效学分（0.5 ~ 20）", HekehuiPure.validateGpaInput(-1.0, 85.0))
        assertEquals("请输入有效学分（0.5 ~ 20）", HekehuiPure.validateGpaInput(20.1, 85.0))
        assertEquals("请输入有效学分（0.5 ~ 20）", HekehuiPure.validateGpaInput(Double.NaN, 85.0))
        assertEquals("请输入有效百分制成绩（0 ~ 100）", HekehuiPure.validateGpaInput(3.0, -1.0))
        assertEquals("请输入有效百分制成绩（0 ~ 100）", HekehuiPure.validateGpaInput(3.0, 101.0))
        assertNull(HekehuiPure.validateGpaInput(3.0, 85.0))
        assertEquals("课程 4", HekehuiPure.resolveCourseName("   ", 3))
        assertEquals("线性代数", HekehuiPure.resolveCourseName(" 线性代数 ", 3))
    }

    @Test
    fun `sync decisions respect 5 minute cooldown and etag rules`() {
        val cooldown = HekehuiConstants.CATALOG_SYNC_COOLDOWN_MS
        assertTrue(HekehuiPure.shouldAutoSync(0L, 1000L))
        assertFalse(HekehuiPure.shouldAutoSync(1000L, 1000L + cooldown - 1))
        assertTrue(HekehuiPure.shouldAutoSync(1000L, 1000L + cooldown))
        assertFalse(HekehuiPure.shouldSendIfNoneMatch(force = true, etag = "abc"))
        assertFalse(HekehuiPure.shouldSendIfNoneMatch(force = false, etag = null))
        assertFalse(HekehuiPure.shouldSendIfNoneMatch(force = false, etag = "  "))
        assertTrue(HekehuiPure.shouldSendIfNoneMatch(force = false, etag = "\"etag\""))
        assertEquals("2026-12-15", HekehuiPure.dateOnly("2026-12-15T01:40:00+08:00"))
    }

    // ── catalog 解析（真实内置 6766 B） ───────────────────────────────
    private val bundled: String by lazy {
        val candidates = listOf(
            "../../app/src/main/assets/hekehui/catalog.json",
            "src/main/assets/hekehui/catalog.json",
            "../app/src/main/assets/hekehui/catalog.json",
            "app/src/main/assets/hekehui/catalog.json",
        )
        val file = candidates.map { java.io.File(it) }.firstOrNull { it.isFile }
            ?: error("找不到内置 catalog.json，检查工作目录：${java.io.File(".").absolutePath}")
        file.readText()
    }

    @Test
    fun `bundled catalog parses with 3 resources and 4 ai news`() {
        val catalog = HekehuiParser.parseCatalog(bundled)
        assertNotNull(catalog)
        assertEquals(1, catalog!!.schemaVersion)
        assertEquals("2026-12-15T01:40:00+08:00", catalog.updatedAt)
        assertTrue(catalog.featured.isEmpty())
        assertTrue(catalog.announcements.isEmpty())
        assertTrue(catalog.jobs.isEmpty())
        assertEquals(3, catalog.resources.size)
        assertEquals(4, catalog.aiNews.size)
        val mech = catalog.resources.first { it.id == "res-mech-01" }
        assertEquals("机械与车辆", mech.discipline)
        assertEquals("pdf", mech.fileType)
        assertEquals(5050507L, mech.fileSizeBytes)
        assertTrue(HekehuiPure.isAllowedDocumentUrl(mech.r2Url))
        val lang = catalog.resources.first { it.id == "res-lang-01" }
        assertEquals("docx", lang.fileType)
        assertEquals(3, catalog.aiNews.first().keyPoints.size)
    }

    @Test
    fun `unknown fields are ignored and malformed catalog is rejected`() {
        val raw = """{
          "schemaVersion": 1, "updatedAt": "x", "unknownTop": 123,
          "featured": [], "announcements": [], "resources": [
            {"id":"r1","title":"t","discipline":"计算机与软件","course":"c","materialType":"m",
             "fileType":"pdf","fileSizeBytes":10,"year":"2026","summary":"s","r2Url":"https://files.luoyangcampus.cn/x.pdf",
             "publishedAt":"2026-01-01","extraField":"ignored"}
          ], "jobs": [], "aiNews": []
        }"""
        val c = HekehuiParser.parseCatalog(raw)
        assertNotNull(c)
        assertEquals(1, c!!.resources.size)
        assertEquals("r1", c.resources[0].id)

        assertNull(HekehuiParser.parseCatalog("not json"))
        assertNull(HekehuiParser.parseCatalog("""{"schemaVersion":1,"updatedAt":"x","featured":[]}"""))
        assertNull(HekehuiParser.parseCatalog(null))
        assertNull(HekehuiParser.parseCatalog("[]"))
    }

    // ── DOCX 提取 ────────────────────────────────────────────────────
    private fun buildDocx(documentXml: String): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("word/document.xml"))
            zip.write(documentXml.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("[Content_Types].xml"))
            zip.write("<Types/>".toByteArray())
            zip.closeEntry()
        }
        return out.toByteArray()
    }

    @Test
    fun `docx extract reads paragraphs and strips xml tags`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p><w:r><w:t>第一段</w:t></w:r></w:p>
                <w:p><w:r><w:t>第二段</w:t><w:t xml:space="preserve"> 含&amp;符号</w:t></w:r></w:p>
                <w:p></w:p>
              </w:body>
            </w:document>
        """.trimIndent()
        val paras = DocxPreviewParser.extractParagraphs(buildDocx(xml))
        assertEquals(listOf("第一段", "第二段 含&符号"), paras)
        assertEquals(listOf("第一段", "第二段 含&符号"), DocxPreviewParser.parseParagraphs(xml))
    }

    @Test
    fun `docx preserves heading three inline styles and table cells in reading order`() {
        val xml = """
            <w:document xmlns:w="urn:word">
              <w:body>
                <w:p>
                  <w:pPr><w:pStyle w:val="Heading3"/></w:pPr>
                  <w:r><w:t>普通 </w:t></w:r>
                  <w:r><w:rPr><w:i/></w:rPr><w:t>斜体</w:t></w:r>
                  <w:r><w:rPr><w:i w:val="off"/><w:b/></w:rPr><w:t> 粗体</w:t></w:r>
                </w:p>
                <w:tbl><w:tr>
                  <w:tc><w:p><w:r><w:t>A</w:t></w:r></w:p></w:tc>
                  <w:tc><w:p><w:r><w:t>B1</w:t><w:br/><w:t>B2</w:t></w:r></w:p></w:tc>
                </w:tr></w:tbl>
                <w:p><w:r><w:t>&lt;script&gt;</w:t></w:r></w:p>
              </w:body>
            </w:document>
        """.trimIndent()
        val blocks = DocxPreviewParser.extractBlocks(buildDocx(xml))
        assertEquals(listOf(
            DocxPreviewParser.DocxBlockKind.Heading3,
            DocxPreviewParser.DocxBlockKind.TableRow,
            DocxPreviewParser.DocxBlockKind.Body,
        ), blocks.map { it.kind })
        assertEquals(listOf(false, true, false), blocks[0].runs.map { it.italic })
        assertEquals(listOf(false, false, true), blocks[0].runs.map { it.bold })
        assertEquals("A\tB1\nB2", blocks[1].text)
        assertEquals(2, blocks[1].cells.size)
        assertEquals("<script>", blocks[2].text)
    }

    @Test
    fun `docx extract handles invalid zip and empty document`() {
        assertNull(DocxPreviewParser.readDocumentXml("not a zip".toByteArray()))
        assertTrue(DocxPreviewParser.extractParagraphs("not a zip".toByteArray()).isEmpty())
        val empty = buildDocx("<w:document xmlns:w=\"x\"><w:body><w:p/></w:body></w:document>")
        assertTrue(DocxPreviewParser.extractParagraphs(empty).isEmpty())
        assertEquals("文档内容为空", DocxPreviewParser.EMPTY_DOC_TEXT)
    }

    // ── 仓库缓存 / 同步 ───────────────────────────────────────────────
    private class MemoryStorage : HekehuiRepository.Storage {
        val map = HashMap<String, String>()
        override fun load(key: String): String? = map[key]
        override fun save(key: String, value: String) { map[key] = value }
    }

    private fun repo(
        storage: MemoryStorage = MemoryStorage(),
        client: HekehuiCatalogClient = HekehuiCatalogClient(),
        now: () -> Long = { 1_000L },
    ) = HekehuiRepository(
        storage = storage,
        bundledCatalogJson = { bundled },
        client = client,
        nowMillis = now,
        isoNow = { "2026-12-15T10:00:00Z" },
    )

    @Test
    fun `catalog loads bundled fallback and writes favorites and gpa`() {
        val storage = MemoryStorage()
        val r = repo(storage)
        val loaded = r.loadCatalog()
        assertEquals(3, loaded.catalog.resources.size)
        assertFalse(loaded.hasLocalCache)

        assertEquals(listOf("res-mech-01", "res-lang-01"), r.writeFavorites(listOf("res-mech-01", "res-lang-01", "res-mech-01")))
        assertEquals(listOf("res-mech-01", "res-lang-01"), r.readFavorites())

        // 缺省 → 默认 3 门
        assertEquals(3, r.readGpaCourses().size)
        val custom = listOf(GpaCourseEntry("c1", "线性代数", 3.0, 92.0))
        r.writeGpaCourses(custom)
        assertEquals(custom, r.readGpaCourses())
        // 损坏 JSON → 回退默认 3 门
        storage.map[HekehuiConstants.KEY_GPA_COURSES] = "{bad"
        assertEquals(3, r.readGpaCourses().size)
    }

    @Test
    fun `catalog cache shape invalid falls back to bundled`() {
        val storage = MemoryStorage()
        storage.map[HekehuiConstants.KEY_CATALOG_DATA] = """{"schemaVersion":1}"""
        val r = repo(storage)
        val loaded = r.loadCatalog()
        assertEquals(3, loaded.catalog.resources.size)
        assertFalse(loaded.hasLocalCache)
    }

    @Test
    fun `sync offline fallback keeps cached catalog and status 0`() {
        val storage = MemoryStorage()
        // 不可达端点：用本地 client 指向一个必然失败的短超时 client
        val failing = HekehuiCatalogClient(
            http = okhttp3.OkHttpClient.Builder()
                .connectTimeout(1, java.util.concurrent.TimeUnit.MILLISECONDS)
                .readTimeout(1, java.util.concurrent.TimeUnit.MILLISECONDS)
                .build(),
        )
        val r = repo(storage, failing)
        val result = r.sync(force = false)
        assertEquals(CatalogSyncResult.Source.OFFLINE_FALLBACK, result.source)
        assertEquals(3, result.catalog.resources.size)
        assertEquals(3, r.loadCatalog().catalog.resources.size)
    }
}
