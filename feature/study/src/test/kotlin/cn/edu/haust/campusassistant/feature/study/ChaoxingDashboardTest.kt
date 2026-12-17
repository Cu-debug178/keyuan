package cn.edu.haust.campusassistant.feature.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import cn.edu.haust.campusassistant.core.datastore.CHAOXING_MANUAL_DONE_TTL_MS
import cn.edu.haust.campusassistant.core.datastore.ChaoxingDownloadRecord
import cn.edu.haust.campusassistant.core.datastore.UserPreferences
import cn.edu.haust.campusassistant.core.datastore.decodeChaoxingDownloadHistory
import cn.edu.haust.campusassistant.core.datastore.decodeChaoxingManualDone
import cn.edu.haust.campusassistant.core.datastore.encodeChaoxingDownloadHistory
import cn.edu.haust.campusassistant.core.datastore.encodeChaoxingManualDone
import cn.edu.haust.campusassistant.core.datastore.migrateLegacyChaoxingManualDone
import cn.edu.haust.campusassistant.core.datastore.normalizeChaoxingDownloadHistory
import cn.edu.haust.campusassistant.core.datastore.pruneChaoxingManualDone

class ChaoxingDashboardTest {

    private val course = ChaoxingCourse(
        courseId = "100",
        clazzId = "300",
        courseName = "操作系统",
        fullCourseName = "操作系统A",
        cpi = "99",
        teacherName = "李老师",
        enc = "ENC1",
        pEnc = "PENC1",
    )


    @Test
    fun todoAggregationCompletesTruncatedNamesBeforeFiltering() {
        val work = ChaoxingWork("作业一", "100", "w1", "300", "", "未提交", true, false, "操作…", "剩余1小时")
        val activity = ChaoxingActivity(
            activeId = "a1",
            activeType = "2",
            title = "签到",
            type = "签到",
            status = "进行中",
            courseName = "操作系...",
            courseId = "100",
            clazzId = "300",
            ongoing = true,
            finished = false,
            url = "",
        )
        val state = StudyUiState(
            chaoxing = ChaoxingDashboardData(loggedIn = true, works = listOf(work)),
            chaoxingActivities = ChaoxingActivitiesResult(activities = listOf(activity)),
            chaoxingExtraCourses = listOf(course),
        )
        val prefs = UserPreferences(chaoxingHideNonTaskActivities = false)
        val todos = dashboardAllTodos(state, prefs)
        assertEquals(listOf("work", "activity"), todos.map { it.kind })
        assertTrue(todos.all { it.courseId == "100" && it.course == "操作系统A" })
        assertEquals(listOf("work"), dashboardAllTodos(state, prefs.copy(chaoxingHideNonTaskActivities = true)).map { it.kind })
        assertTrue(dashboardAllTodos(state, prefs.copy(ignoredChaoxingCourses = setOf("操作系统A"))).isEmpty())
    }

    @Test
    fun protectedOrExpiredSessionDoesNotAutoLoadDashboardSections() {
        val state = StudyUiState(chaoxing = ChaoxingDashboardData(loggedIn = true))
        assertTrue(state.canLoadChaoxing(examSafeMode = false))
        assertFalse(state.canLoadChaoxing(examSafeMode = true))
        assertFalse(state.copy(chaoxingAuthRequired = true).canLoadChaoxing(examSafeMode = false))
        assertTrue(state.copy(chaoxingCoursesLoading = true).chaoxingRefreshing())
    }

    // ── D2：activelist 解析 ──────────────────────────────────────────────────

    @Test
    fun parseActivityListJsonReadsNestedListsMapsTypesAndSanitizesUrls() {
        val json = """
            {"result":true,"data":{"activeList":[
              {"id":"a1","activeType":2,"nameOne":"第一次签到","status":1,"endTimeStamp":"1765770000000","url":"https://mobilelearn.chaoxing.com/widget/sign/pcSign?activeId=a1"},
              {"activeId":"a2","activeType":42,"name":"随堂测验 1","status":2,"url":"https://mobilelearn.chaoxing.com/v2/apis/active/student/activelist?x=1"},
              {"id":"a3","activeType":"5","title":"主题讨论","status":0,"url":"javascript:alert(1)"}
            ]}}
        """.trimIndent()
        val list = ChaoxingParser.parseActivityListJson(json, course)
        assertEquals(3, list.size)

        val first = list[0]
        assertEquals("a1", first.activeId)
        assertEquals("签到", first.type)
        assertTrue(first.ongoing)
        assertFalse(first.finished)
        assertEquals("进行中", first.status)
        assertEquals("1765770000000", first.endTime)
        assertEquals("操作系统", first.courseName)
        assertTrue(first.url.contains("widget/sign"))

        val second = list[1]
        assertEquals("随堂测验", second.type)
        assertTrue(second.finished)
        assertEquals("已结束", second.status)
        // API 路径不允许作为活动打开地址 → 回退到交互活动页
        assertEquals(ChaoxingParser.activityPageUrl(course), second.url)

        val third = list[2]
        assertEquals("主题讨论", third.type)
        assertEquals("未开始", third.status)
        assertEquals(ChaoxingParser.activityPageUrl(course), third.url)

        // 支持 data.list 与 data.data 两种包装
        val wrapped = ChaoxingParser.parseActivityListJson(
            """{"data":{"list":[{"id":"b1","name":"活动 B","status":1}]}}""",
            course,
        )
        assertEquals(1, wrapped.size)
        assertEquals("活动 B", wrapped[0].title)
        assertEquals("课堂活动", wrapped[0].type)
    }

    @Test
    fun parseActivityListJsonRejectsInvalidPayloads() {
        var threw = false
        try {
            ChaoxingParser.parseActivityListJson("""{"result":false,"data":[]}""", course)
        } catch (_: ChaoxingParseException) {
            threw = true
        }
        assertTrue(threw)

        threw = false
        try {
            ChaoxingParser.parseActivityListJson("""{"data":{"activeList":[{"id":"x"}]}}""", course)
        } catch (_: ChaoxingParseException) {
            threw = true
        }
        assertTrue(threw)

        threw = false
        try {
            ChaoxingParser.parseActivityListJson("""{"msg":"请先登录"}""", course)
        } catch (_: ChaoxingAuthException) {
            threw = true
        }
        assertTrue(threw)
    }

    // ── D2：study-data 进度解析 ──────────────────────────────────────────────

    @Test
    fun parseProgressPageReadsCountsOrPencAndJobCounts() {
        val countsPage = """
            <html><body>
              <div>任务点完成数： 12 个 / 20</div>
              <script>var x=1;</script>
            </body></html>
        """.trimIndent()
        val counts = ChaoxingParser.parseProgressPage(countsPage)
        assertEquals(12 to 20, counts.counts)
        assertEquals("", counts.pEnc)

        val pencPage = """
            <html><body>
              <form><input type="hidden" name="pEnc" value="ABC%2F123"></form>
            </body></html>
        """.trimIndent()
        val penc = ChaoxingParser.parseProgressPage(pencPage)
        assertNull(penc.counts)
        assertEquals("ABC%2F123", penc.pEnc)

        // 没有 input，走脚本赋值兜底
        val scriptPenc = ChaoxingParser.parseProgressPage("<script>pEnc = 'XYZ789'</script>")
        assertEquals("XYZ789", scriptPenc.pEnc)

        // 完整中文「已完成 3/4」
        assertEquals(3 to 4, ChaoxingParser.parseProgressPage("<p>已完成 3/4</p>").counts)

        // 登录墙
        var auth = false
        try {
            ChaoxingParser.parseProgressPage("<div>请先登录</div>")
        } catch (_: ChaoxingAuthException) {
            auth = true
        }
        assertTrue(auth)

        // job JSON：仅 status 真且 data 存在时有效
        assertEquals(7 to 10, ChaoxingParser.parseJobCounts("""{"status":true,"data":{"job":7,"publishJobNum":10}}"""))
        assertNull(ChaoxingParser.parseJobCounts("""{"status":false,"data":{"job":7,"publishJobNum":10}}"""))
        assertNull(ChaoxingParser.parseJobCounts("""{"status":true}"""))

        // percent 计算与非法计数
        val progress = ChaoxingParser.normalizeProgress(course, "https://stat2-ans.chaoxing.com/x", 7 to 10)
        assertEquals(70, progress.percent)
        assertEquals("李老师", progress.teacherName)
        val empty = ChaoxingParser.normalizeProgress(course, "https://stat2-ans.chaoxing.com/x", 0 to 0)
        assertNull(empty.percent)
        var invalid = false
        try {
            ChaoxingParser.normalizeProgress(course, "https://stat2-ans.chaoxing.com/x", 5 to 3)
        } catch (_: ChaoxingParseException) {
            invalid = true
        }
        assertTrue(invalid)
    }

    @Test
    fun progressUrlsCarryCourseAndEncParameters() {
        val index = ChaoxingParser.progressIndexUrl(course)
        assertTrue(index.startsWith("https://stat2-ans.chaoxing.com/study-data/index?"))
        assertTrue(index.contains("courseid=100"))
        assertTrue(index.contains("clazzid=300"))
        assertTrue(index.contains("cpi=99"))
        assertTrue(index.contains("stuenc=ENC1"))

        val job = ChaoxingParser.progressJobUrl(course, "PENC1")
        assertTrue(job.contains("/stat2/study-data/job?"))
        assertTrue(job.contains("pEnc=PENC1"))

        val listUrl = ChaoxingParser.activityListUrl(course)
        assertTrue(listUrl.startsWith("https://mobilelearn.chaoxing.com/v2/apis/active/student/activelist?"))
        assertTrue(listUrl.contains("classId=300"))
        assertTrue(listUrl.contains("showNotStartedActive=0"))

        val matUrl = ChaoxingParser.courseMaterialsUrl(course, "42", "ENC1")
        assertTrue(matUrl.startsWith("https://mooc2-ans.chaoxing.com/mooc2-ans/coursedata/stu-datalist?"))
        assertTrue(matUrl.contains("dataId=42"))
        assertTrue(matUrl.contains("enc=ENC1"))

        val dl = ChaoxingParser.courseMaterialDownloadUrl(course, "42")
        assertTrue(dl.startsWith("https://mooc1.chaoxing.com/coursedata/downloadData?"))
        assertTrue(dl.contains("dataId=42"))
        assertTrue(dl.contains("classId=300"))
    }

    // ── D2：stu-datalist 资料解析 ────────────────────────────────────────────

    @Test
    fun parseMaterialsPageHandlesRowContainersAndFolders() {
        val html = """
            <html><body>
            <div class="dataBody">
              <div class="dataBody_td" dataid="1001" data-name="第一章 课件.pdf">
                <a class="dataName" href="https://mooc2-ans.chaoxing.com/file/preview?dataId=1001">第一章 课件.pdf</a>
                <span>1.2 MB</span><span>2026-11-20 10:30</span>
                <a onclick="toOpen('1001')">查看</a>
              </div>
              <div class="dataBody_td" dataid="2002" data-type="afolder" data-enc="FENC" data-name="实验资料">
                <a class="folderName" onclick="openFolder('2002','afolder')">实验资料</a>
              </div>
              <div class="dataBody_td" objectid="abcdef0123456789abcdef" data-name="视频.mp4">
                <a class="dataName">视频.mp4</a>
              </div>
            </div>
            </body></html>
        """.trimIndent()
        val page = ChaoxingParser.parseMaterialsPage(html, course)
        assertTrue(page.recognized)
        assertEquals(3, page.items.size)

        // 排序：文件夹优先
        val folder = page.items[0]
        assertEquals("folder", folder.kind)
        assertEquals("实验资料", folder.name)
        assertEquals("2002", folder.dataId)
        assertEquals("FENC", folder.folderEnc)
        assertTrue(folder.downloadUrl.isEmpty())

        val file = page.items.first { it.name == "第一章 课件.pdf" }
        assertEquals("file", file.kind)
        assertEquals("pdf", file.ext)
        assertEquals("1.2 MB", file.sizeText)
        assertEquals("2026-11-20 10:30", file.dateText)
        assertTrue(file.downloadUrl.startsWith("https://mooc1.chaoxing.com/coursedata/downloadData?"))
        assertTrue(file.previewUrl.contains("file/preview"))

        val objFile = page.items.first { it.name == "视频.mp4" }
        assertEquals("abcdef0123456789abcdef", objFile.objectId)
        assertEquals("abcdef0123456789abcdef", objFile.dataId)
    }

    @Test
    fun parseMaterialsPageHandlesActionScanChannelAndJsonAndLogin() {
        // 通道 2：没有任何 row 容器，只有 toOpen/downloadData 交互元素
        val html = """
            <html><body>
              <div class="list">
                <a href="javascript:void(0)" onclick="toOpen('3303','folder','enc123')" title="第三章 习题">第三章 习题</a>
                <li onclick="downloadData('4404','file')">第四章 讲义.pptx</li>
              </div>
            </body></html>
        """.trimIndent()
        val page = ChaoxingParser.parseMaterialsPage(html, course)
        assertTrue(page.recognized)
        assertEquals(2, page.items.size)
        val folder = page.items.first { it.name == "第三章 习题" }
        assertEquals("folder", folder.kind)
        assertEquals("3303", folder.dataId)
        val file = page.items.first { it.name == "第四章 讲义.pptx" }
        assertEquals("file", file.kind)
        assertEquals("pptx", file.ext)
        assertEquals("4404", file.dataId)

        // JSON 直返
        val json = """{"data":{"list":[{"id":"5005","name":"实验指导.docx","type":"file","fileSize":"88KB"}]}}"""
        val jsonPage = ChaoxingParser.parseMaterialsPage(json, course)
        assertTrue(jsonPage.recognized)
        assertEquals(1, jsonPage.items.size)
        assertEquals("docx", jsonPage.items[0].ext)
        assertEquals("5005", jsonPage.items[0].dataId)

        // 登录墙（且没有资料页标记）
        var auth = false
        try {
            ChaoxingParser.parseMaterialsPage("<html><body>请先登录，登录学习通</body></html>", course)
        } catch (_: ChaoxingAuthException) {
            auth = true
        }
        assertTrue(auth)
    }

    // ── D12：考试合并 + 表格页解析 ───────────────────────────────────────────

    @Test
    fun mergeExamsDeduplicatesByExamIdOrTitleAndKeepsRicherFields() {
        val primary = listOf(
            ChaoxingExam(
                title = "期中考试",
                courseId = "100",
                examId = "E1",
                classId = "",
                url = ChaoxingParser.EXAM_URL,
                status = "进行中",
                finished = false,
                expired = false,
                course = "",
                timeLeft = "剩余2天",
            ),
            ChaoxingExam(
                title = "只有标题的考试",
                courseId = "101",
                examId = "",
                classId = "",
                url = ChaoxingParser.EXAM_URL,
                status = "进行中",
                finished = false,
                expired = false,
                course = "",
                timeLeft = "",
            ),
        )
        val secondary = listOf(
            ChaoxingExam(
                title = "期中考试（表格）",
                courseId = "",
                examId = "E1",
                classId = "300",
                url = "https://mooc1.chaoxing.com/exam-ans/exam/test/reVersionTestStartNew?examId=E1",
                status = "未开始",
                finished = false,
                expired = false,
                course = "操作系统",
                timeLeft = "2026-12-20 09:00",
            ),
            ChaoxingExam(
                title = "只在表格的考试",
                courseId = "102",
                examId = "E2",
                classId = "301",
                url = "https://mooc1.chaoxing.com/exam-ans/exam/test/reVersionTestStartNew?examId=E2",
                status = "已结束",
                finished = false,
                expired = true,
                course = "编译原理",
                timeLeft = "2026-12-01 09:00",
            ),
            ChaoxingExam(
                title = "只有标题的考试",
                courseId = "101",
                examId = "E9",
                classId = "302",
                url = "https://mooc1.chaoxing.com/exam-ans/exam/test/reVersionTestStartNew?examId=E9",
                status = "进行中",
                finished = false,
                expired = false,
                course = "数据结构",
                timeLeft = "",
            ),
        )
        val merged = ChaoxingParser.mergeExams(primary, secondary)
        // E1 合并；主项无 examId（key=title）与副项 E9（key=examId）不会互并，各留一条
        assertEquals(4, merged.size)
        val e1 = merged.first { it.examId == "E1" }
        assertEquals("期中考试", e1.title)
        assertEquals("操作系统", e1.course)
        assertEquals("300", e1.classId)
        // 主列表 url 还是默认 EXAM_URL → 采用副项的真实考试链接
        assertTrue(e1.url.contains("examId=E1"))
        // 副项独有的考试被补进来
        assertTrue(merged.any { it.examId == "E2" && it.expired })
        // 主项没有 examId 时按 title 去重（副项标题不同 → 不合并）
        assertTrue(merged.any { it.title == "只有标题的考试" && it.courseId == "101" })
        assertTrue(merged.any { it.examId == "E9" })
    }

    @Test
    fun parseExamTableHtmlReadsNineColumnsAndReferParams() {
        val html = """
            <html><body>
            <table class="dataTable">
              <tr class="dataTr">
                <td>1</td>
                <td>数据结构期末考试</td>
                <td>2026-12-20 09:00~11:00</td>
                <td>闭卷</td>
                <td>未开始</td>
                <td>未提交</td>
                <td>120分钟</td>
                <td>60</td>
                <td onclick="go('/exam-ans/exam/test/reVersionTestStartNew?examId=E100&amp;courseId=100&amp;classId=300&amp;refer=%2Fexam-ans%2Fexam%2Ftest%2Fexamcode%3FexamId%3DE100%26courseId%3D100%26classId%3D300')">进入</td>
              </tr>
              <tr class="dataTr">
                <td>2</td>
                <td>操作系统补考</td>
                <td>2026-12-01 09:00~11:00</td>
                <td>闭卷</td>
                <td>已结束</td>
                <td>已完成</td>
                <td>120分钟</td>
                <td>30</td>
                <td onclick="go('/exam-ans/exam/test/reVersionTestStartNew?examId=E101')">进入</td>
              </tr>
            </table>
            </body></html>
        """.trimIndent()
        val page = ChaoxingParser.parseExamTableHtml(html)
        assertFalse(page.loginRequired)
        assertTrue(page.recognized)
        assertEquals(2, page.items.size)

        val first = page.items[0]
        assertEquals("数据结构期末考试", first.title)
        assertEquals("E100", first.examId)
        assertEquals("100", first.courseId)
        assertEquals("300", first.classId)
        assertEquals("未提交", first.status)
        assertEquals("2026-12-20 09:00~11:00", first.timeLeft)
        assertFalse(first.finished)
        assertFalse(first.expired)
        assertTrue(first.url.contains("examId=E100"))

        val second = page.items[1]
        assertTrue(second.finished)
        assertTrue(second.expired)
        assertEquals("已完成", second.status)

        // 登录页
        assertTrue(ChaoxingParser.parseExamTableHtml("<html><body><form>请先登录<input type='password'></form></body></html>").loginRequired)
    }

    // ── D14：180 天 TTL 剪枝 ─────────────────────────────────────────────────

    @Test
    fun manualDonePrunesEntriesOlderThan180DaysAndKeepsRecentOnes() {
        val now = 1_800_000_000_000L
        val recent = now - 10L * 24 * 3600 * 1000
        val edge = now - CHAOXING_MANUAL_DONE_TTL_MS
        val stale = now - CHAOXING_MANUAL_DONE_TTL_MS - 1
        val pruned = pruneChaoxingManualDone(
            mapOf(
                "work:100:1" to recent,
                "work:100:2" to edge,
                "work:100:3" to stale,
                "work:100:4" to 0L,
                " " to recent,
                "work:100:5" to -5L,
            ),
            now = now,
        )
        assertEquals(setOf("work:100:1", "work:100:2"), pruned.keys)

        // JSON 编解码往返 + 剪枝
        val encoded = encodeChaoxingManualDone(mapOf("exam:1:E1" to recent, "work:1:old" to stale), now = now)
        val decoded = decodeChaoxingManualDone(encoded, now = now)
        assertEquals(mapOf("exam:1:E1" to recent), decoded)
        assertEquals(emptyMap<String, Long>(), decodeChaoxingManualDone("{bad", now = now))

        // 旧格式 Set<String> 迁移：统一记为 now，仍受 TTL 保护
        val migrated = migrateLegacyChaoxingManualDone(setOf("work:1:1", "activity:1:a1", ""), now = now)
        assertEquals(setOf("work:1:1", "activity:1:a1"), migrated.keys)
        assertEquals(now, migrated["work:1:1"])
    }

    @Test
    fun downloadHistoryNormalizesDedupesSortsAndCaps() {
        val now = 1_800_000_000_000L
        val records = listOf(
            ChaoxingDownloadRecord(id = "", fileName = "a.pdf", uri = "content://a", savedAt = now - 100),
            ChaoxingDownloadRecord(id = "", fileName = "a.pdf", uri = "content://a", savedAt = now - 50),
            ChaoxingDownloadRecord(id = "x", fileName = "b.pdf", uri = "content://b", savedAt = now - 10, size = -3),
            ChaoxingDownloadRecord(id = "", fileName = "", uri = "content://c", savedAt = now),
            ChaoxingDownloadRecord(id = "", fileName = "c.pdf", uri = "", savedAt = now),
        )
        val normalized = normalizeChaoxingDownloadHistory(records)
        assertEquals(2, normalized.size)
        assertEquals("content://b", normalized[0].uri)
        assertEquals(0L, normalized[0].size)
        assertEquals(now - 100, normalized[1].savedAt)
        assertEquals("content://a:${now - 100}", normalized[1].id)

        // 超过 50 条时截断
        val many = (1..60).map {
            ChaoxingDownloadRecord(id = "id$it", fileName = "f$it.pdf", uri = "content://$it", savedAt = now + it)
        }
        val capped = normalizeChaoxingDownloadHistory(many)
        assertEquals(50, capped.size)
        assertEquals("content://60", capped.first().uri)
        assertEquals("content://11", capped.last().uri)

        // JSON 往返
        val decoded = decodeChaoxingDownloadHistory(encodeChaoxingDownloadHistory(normalized))
        assertEquals(2, decoded.size)
        assertEquals("b.pdf", decoded[0].fileName)
        assertEquals(emptyList<ChaoxingDownloadRecord>(), decodeChaoxingDownloadHistory("not-json"))
    }

    // ── 倒计时 / 时间 / 进行中考试 / 活动转待办 ─────────────────────────────

    @Test
    fun formatCountdownCoversAllReferenceBranches() {
        assertNull(ChaoxingRules.formatCountdown(null, ""))
        val fallback = ChaoxingRules.formatCountdown(null, "剩余5天")!!
        assertEquals("5天", fallback.main)
        assertEquals("normal", fallback.level)

        val zero = ChaoxingRules.formatCountdown(0)!!
        assertEquals("即将", zero.main)
        assertEquals("截止", zero.unit)
        assertEquals("urgent", zero.level)

        val mins = ChaoxingRules.formatCountdown(45)!!
        assertEquals("45", mins.main)
        assertEquals("分钟", mins.unit)
        assertEquals("剩 45 分钟", mins.short)

        val hour = ChaoxingRules.formatCountdown(120)!!
        assertEquals("2", hour.main)
        assertEquals("小时", hour.unit)
        assertEquals("剩 2 小时", hour.short)
        assertEquals("urgent", hour.level)

        val hourPlus = ChaoxingRules.formatCountdown(150)!!
        assertEquals("小时+", hourPlus.unit)
        assertEquals("剩 2h 30m", hourPlus.short)

        val soon = ChaoxingRules.formatCountdown(2 * 1440 + 180)!!
        assertEquals("2", soon.main)
        assertEquals("天后", soon.unit)
        assertEquals("2 天 3h", soon.short)
        assertEquals("soon", soon.level)

        val normal = ChaoxingRules.formatCountdown(10 * 1440)!!
        assertEquals("10 天后", normal.short)
        assertEquals("normal", normal.level)
    }

    @Test
    fun formatFileSizeAndSavedTime() {
        assertEquals("", ChaoxingRules.formatFileSize(0))
        assertEquals("512 B", ChaoxingRules.formatFileSize(512))
        assertEquals("1.5 KB", ChaoxingRules.formatFileSize(1536))
        assertEquals("2.00 MB", ChaoxingRules.formatFileSize(2L * 1024 * 1024))

        val now = 1_800_000_000_000L
        assertEquals("刚刚", ChaoxingRules.formatSavedTime(now - 10_000, now))
        assertEquals("5 分钟前", ChaoxingRules.formatSavedTime(now - 5 * 60_000, now))
        assertEquals("3 小时前", ChaoxingRules.formatSavedTime(now - 3 * 3600_000, now))
        assertTrue(Regex("\\d{1,2}/\\d{1,2}").matches(ChaoxingRules.formatSavedTime(now - 3 * 86400_000, now)))
    }

    @Test
    fun isExamInProgressRespectsShortWindowAndStatusRules() {
        fun exam(status: String, timeLeft: String, finished: Boolean = false, expired: Boolean = false) = ChaoxingExam(
            title = "t",
            courseId = "c",
            examId = "e",
            classId = "k",
            url = "",
            status = status,
            finished = finished,
            expired = expired,
            course = "",
            timeLeft = timeLeft,
        )
        val start = java.time.LocalDateTime.of(2026, 12, 20, 9, 0)
            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val end = start + 2 * 3600_000L

        // 开考前 30 分钟到结束之间为真
        assertTrue(ChaoxingRules.isExamInProgress(exam("未开始", "2026-12-20 09:00~11:00"), start - 10 * 60_000L))
        assertTrue(ChaoxingRules.isExamInProgress(exam("进行中", "2026-12-20 09:00~11:00"), start + 3600_000L))
        assertFalse(ChaoxingRules.isExamInProgress(exam("未开始", "2026-12-20 09:00~11:00"), start - 2 * 3600_000L))
        assertFalse(ChaoxingRules.isExamInProgress(exam("进行中", "2026-12-20 09:00~11:00"), end + 60_000L))
        // 已经完成/过期永不触发
        assertFalse(ChaoxingRules.isExamInProgress(exam("进行中", "2026-12-20 09:00~11:00", finished = true), start))
        assertFalse(ChaoxingRules.isExamInProgress(exam("进行中", "2026-12-20 09:00~11:00", expired = true), start))

        // 开放窗口 > 6h 且距截止 > 3h → 不算（长周期测评）
        val longEnd = start + 8 * 3600_000L
        assertFalse(ChaoxingRules.isExamInProgress(exam("进行中", "2026-12-20 09:00~17:00"), start + 60_000L))
        // 距开考 ≤30 分钟（无日期窗口）
        assertTrue(ChaoxingRules.isExamInProgress(exam("未开始", "距开考 20分钟"), start))
        assertFalse(ChaoxingRules.isExamInProgress(exam("未开始", "距开考 2小时"), start))
        // 状态含进行中且剩余 ≤180 分钟
        assertTrue(ChaoxingRules.isExamInProgress(exam("进行中", "剩余90分钟"), start))
        assertFalse(ChaoxingRules.isExamInProgress(exam("进行中", "剩余200分钟"), start))
        // 未开始文案不触发
        assertFalse(ChaoxingRules.isExamInProgress(exam("未开始", "剩余90分钟"), start))
    }

    @Test
    fun activityToTodoParsesEndTimeAndUrgency() {
        val now = 1_800_000_000_000L
        val ongoing = ChaoxingActivity(
            activeId = "a1",
            activeType = "42",
            title = "随堂测验",
            type = "随堂测验",
            status = "进行中",
            courseName = "操作系统",
            courseId = "100",
            clazzId = "300",
            ongoing = true,
            finished = false,
            endTime = ((now + 30 * 60_000L) / 1000L).toString(), // 10 位秒
            url = "https://mobilelearn.chaoxing.com/widget/x",
        )
        val todo = ChaoxingRules.activityToTodo(ongoing, now)!!
        assertEquals("activity:100:a1", todo.key)
        assertEquals("activity", todo.kind)
        assertEquals(30, todo.minutesLeft)
        assertTrue(todo.urgent)

        // 13 位毫秒
        val msTodo = ChaoxingRules.activityToTodo(ongoing.copy(endTime = (now + 3 * 3600_000L).toString()), now)!!
        assertEquals(180, msTodo.minutesLeft)

        // 字符串日期时间
        val dateTodo = ChaoxingRules.activityToTodo(ongoing.copy(endTime = "2026-12-20 09:00"), now / 1000 * 0)
            ?: error("expected todo")
        assertNotNull(dateTodo)

        // 已结束活动不生成待办
        assertNull(ChaoxingRules.activityToTodo(ongoing.copy(ongoing = false, finished = true), now))
        // 无结束时间 → minutes = null（显示「进行中」而非编造）
        assertNull(ChaoxingRules.activityToTodo(ongoing.copy(endTime = ""), now)!!.minutesLeft)
    }

    // ── 过滤、非任务活动、课程匹配 ───────────────────────────────────────────

    @Test
    fun nonTaskActivityAndUrlSanitizeRules() {
        assertTrue(ChaoxingParser.isNonTaskActivity("2", ""))
        assertTrue(ChaoxingParser.isNonTaskActivity("45", ""))
        assertFalse(ChaoxingParser.isNonTaskActivity("42", ""))
        assertFalse(ChaoxingParser.isNonTaskActivity("35", ""))
        assertTrue(ChaoxingParser.isNonTaskActivity("", "签到"))
        assertFalse(ChaoxingParser.isNonTaskActivity("", "随堂测验"))

        assertEquals("https://mobilelearn.chaoxing.com/widget/sign/x", ChaoxingParser.sanitizeActivityUrl("/widget/sign/x", course))
        assertEquals(
            ChaoxingParser.activityPageUrl(course),
            ChaoxingParser.sanitizeActivityUrl("https://evil.example.com/x", course),
        )
        assertEquals(
            ChaoxingParser.activityPageUrl(course),
            ChaoxingParser.sanitizeActivityUrl("https://mobilelearn.chaoxing.com/v2/apis/active/student/activelist?a=1", course),
        )
    }

    @Test
    fun filterByIgnoredCoursesUsesNormalizedNameAndPrefix() {
        val works = listOf(
            ChaoxingWork("作业一", "100", "w1", "300", "", "未交", true, false, "《操作系统》", "剩余1天"),
            ChaoxingWork("作业二", "101", "w2", "301", "", "未交", true, false, "编译原理...", "剩余1天"),
            ChaoxingWork("作业三", "102", "w3", "302", "", "未交", true, false, "高等数学", "剩余1天"),
        )
        val filtered = ChaoxingParser.filterWorksByIgnoredCourses(works, listOf("操作系统", "编译原理"))
        assertEquals(listOf("作业三"), filtered.map { it.title })

        // 前缀匹配：忽略项「编译原理...」与「编译原理」互通
        val filteredByPrefix = ChaoxingParser.filterWorksByIgnoredCourses(works, listOf("编译原理..."))
        assertEquals(listOf("作业一", "作业三"), filteredByPrefix.map { it.title })
    }

    @Test
    fun matchCourseToTimetableStripsTermDecorations() {
        val timetable = listOf("高等数学A", "数据结构与算法", "大学英语")
        assertTrue(ChaoxingParser.matchCourseToTimetable("【2026-2027-1】数据结构与算法（第3学期）", timetable))
        assertTrue(ChaoxingParser.matchCourseToTimetable("高等数学A 2026级", timetable))
        assertTrue(ChaoxingParser.matchCourseToTimetable("大学英语", timetable))
        assertFalse(ChaoxingParser.matchCourseToTimetable("马克思主义基本原理", timetable))
        assertFalse(ChaoxingParser.matchCourseToTimetable("高", timetable))
    }

    // ── 待办聚合与副标题（D8/D10） ───────────────────────────────────────────

    @Test
    fun dashboardAllTodosMergesWorksExamsAndOngoingActivities() {
        val now = 1_800_000_000_000L
        val state = StudyUiState(
            chaoxing = ChaoxingDashboardData(
                loggedIn = true,
                works = listOf(
                    ChaoxingWork("实验报告", "100", "w1", "300", "https://mooc1-api.chaoxing.com/work", "待提交", true, false, "操作系统", "剩余2小时"),
                    ChaoxingWork("已交作业", "100", "w2", "300", "", "已提交", false, false, "操作系统", ""),
                ),
                exams = listOf(
                    ChaoxingExam("期末考试", "100", "e1", "300", "https://mooc1.chaoxing.com/exam", "进行中", false, false, "操作系统", "剩余1天"),
                ),
                courses = listOf(course),
                fetchedAt = now,
            ),
            chaoxingActivities = ChaoxingActivitiesResult(
                loggedIn = true,
                courses = listOf(course),
                activities = listOf(
                    ChaoxingActivity(
                        activeId = "a1",
                        activeType = "42",
                        title = "随堂测验",
                        type = "随堂测验",
                        status = "进行中",
                        courseName = "操作系统",
                        courseId = "100",
                        clazzId = "300",
                        ongoing = true,
                        finished = false,
                        endTime = ((now + 10 * 60_000L) / 1000).toString(),
                        url = "https://mobilelearn.chaoxing.com/widget/x",
                    ),
                    ChaoxingActivity(
                        activeId = "a2",
                        activeType = "2",
                        title = "签到",
                        type = "签到",
                        status = "进行中",
                        courseName = "操作系统",
                        courseId = "100",
                        clazzId = "300",
                        ongoing = true,
                        finished = false,
                        endTime = "",
                        url = "https://mobilelearn.chaoxing.com/widget/sign",
                    ),
                    ChaoxingActivity(
                        activeId = "a3",
                        activeType = "42",
                        title = "已结束测验",
                        type = "随堂测验",
                        status = "已结束",
                        courseName = "操作系统",
                        courseId = "100",
                        clazzId = "300",
                        ongoing = false,
                        finished = true,
                        endTime = "",
                        url = "",
                    ),
                ),
                fetchedAt = now,
            ),
        )
        val prefs = cn.edu.haust.campusassistant.core.datastore.UserPreferences(
            manualDoneTodos = mapOf("work:100:w1" to now),
        )
        val all = dashboardAllTodos(state, prefs, now)
        // hideNonTaskActivities 默认 true → 签到（activeType=2）不进入待办聚合；
        // 剩余 3 项：已手动完成的作业 + 考试 + 进行中随堂测验（已结束活动不进来）
        assertEquals(3, all.size)
        // 按剩余分钟升序：活动 10 分钟 → 作业 120 分钟 → 考试 1440 分钟
        assertEquals("随堂测验", all[0].title)
        assertEquals("实验报告", all[1].title)
        assertEquals("期末考试", all[2].title)
        assertTrue(all[0].urgent)

        // 关闭「隐藏非任务活动」后签到也进来，且无结束时间 → minutes = null 排最后
        val showAll = dashboardAllTodos(state, prefs.copy(chaoxingHideNonTaskActivities = false), now)
        assertEquals(4, showAll.size)
        assertEquals("签到", showAll[3].title)
        assertNull(showAll[3].minutesLeft)

        val subtitle = chaoxingSubtitle(state, prefs, now)
        assertEquals("2 项待办", subtitle)

        val ignoredPrefs = prefs.copy(ignoredChaoxingCourses = setOf("操作系统"))
        assertEquals("0 项待办", chaoxingSubtitle(state, ignoredPrefs, now))

        // 未登录文案
        assertEquals(
            "连接学习通后自动汇总待办作业与考试",
            chaoxingSubtitle(StudyUiState(), cn.edu.haust.campusassistant.core.datastore.UserPreferences(), now),
        )
    }

    @Test
    fun sanitizeSubDirStripsPathSeparatorsAndDots() {
        assertEquals("操作系统", sanitizeSubDir("操作系统"))
        assertEquals("abc.d", sanitizeSubDir("a/b\\c:?.d.."))
        assertEquals("", sanitizeSubDir("   "))
        assertTrue(sanitizeSubDir("x".repeat(80)).length <= 48)
    }

    @Test
    fun workExpiredPrefixIgnoreAndCourseListDeduplicationMatchReference() {
        // isWorkExpired 三个边界（offline-unit-test.mjs:1815-1817）
        val base = ChaoxingWork("作业", "1", "w1", "2", "", "未交", true, false, "操作系统", "")
        assertFalse(ChaoxingParser.isWorkExpired(base.copy(leftTime = "12月1日截止提交")))
        assertFalse(ChaoxingParser.isWorkExpired(base.copy(status = "待提交", leftTime = "0")))
        assertTrue(ChaoxingParser.isWorkExpired(base.copy(status = "待提交", leftTime = "剩余0分钟")))

        // 《…》与省略号前缀互匹配
        val works = listOf(
            base.copy(workId = "w1", course = "《数据结构与算法》"),
            base.copy(workId = "w2", course = "大学物理"),
        )
        assertEquals(
            listOf("w2"),
            ChaoxingParser.filterWorksByIgnoredCourses(works, listOf("数据结构与算法...")).map { it.workId },
        )

        // parseCourseListJson 去重、跳过异常节点、容错空输入
        val json = """
            {"channelList":[
              {"cataid":"100000002","content":{"cpi":"1","clazz":{"data":[{"id":"300"}]},"course":{"data":[{"id":"100","name":"操作系统","teacherfactor":"李老师"}]}}},
              {"cataid":"100000002","content":{"cpi":"1","clazz":{"data":[{"id":"300"}]},"course":{"data":[{"id":"100","name":"操作系统重复"}]}}},
              {"cataid":"100000009","content":{"cpi":"2","clazz":{"data":[{"id":"400"}]},"course":{"data":[{"id":"200","name":"应忽略栏目"}]}}},
              {"cataid":"100000002","content":"bad"}
            ]}
        """.trimIndent()
        val courses = ChaoxingParser.parseCourseListJson(json)
        assertEquals(1, courses.size)
        assertEquals("操作系统", courses.single().courseName)
        assertTrue(ChaoxingParser.parseCourseListJson("").isEmpty())
        assertTrue(ChaoxingParser.parseCourseListJson("{not-json").isEmpty())
    }

    @Test
    fun resolveDashboardOutcomePreservesCacheOnDualFailureAndClassifiesErrors() {
        val cached = ChaoxingDashboardData(
            loggedIn = true,
            works = listOf(ChaoxingWork("缓存作业", "100", "w1", "300", "", "待提交", true, false, "操作系统", "剩余2小时")),
            exams = listOf(ChaoxingExam("缓存考试", "100", "e1", "300", "", "未开始", false, false, "操作系统", "2026-12-20 09:00~11:00")),
            courses = listOf(course),
            fetchedAt = 1_000L,
        )
        // P0-4：双路网络失败 → 严禁覆盖持久化快照，保留旧待办并标 stale + network + retryable
        val dualNet = ChaoxingParser.resolveDashboardOutcome(
            works = emptyList(),
            exams = emptyList(),
            courses = emptyList(),
            workOk = false,
            workHttpOk = false,
            workRecognized = false,
            examsOk = false,
            examAnyHttpOk = false,
            examAnyUnrecognized = false,
            cached = cached,
            now = 2_000L,
        )
        assertFalse(dualNet.shouldPersist)
        assertTrue(dualNet.data.stale)
        assertEquals("network", dualNet.data.error)
        assertEquals("retryable", dualNet.data.recovery?.state)
        assertEquals(1, dualNet.data.works.size)
        assertEquals(1, dualNet.data.exams.size)
        assertEquals(1, dualNet.data.courses.size)

        // 单路网络失败（仅考试成功，作业 HTTP 异常）→ error="network" 并用缓存补回 works 与 courses
        val partialNet = ChaoxingParser.resolveDashboardOutcome(
            works = emptyList(),
            exams = cached.exams,
            courses = emptyList(),
            workOk = false,
            workHttpOk = false,
            workRecognized = false,
            examsOk = true,
            examAnyHttpOk = true,
            examAnyUnrecognized = false,
            cached = cached,
            now = 3_000L,
        )
        assertTrue(partialNet.shouldPersist)
        assertTrue(partialNet.data.stale)
        assertEquals("network", partialNet.data.error)
        assertEquals("works", partialNet.data.failedSection)
        assertEquals(1, partialNet.data.works.size)
        assertEquals(1, partialNet.data.courses.size)
    }

    @Test
    fun shouldBlockChaoxingSilentReloginDetectsExamSafeActiveExamAndManualDone() {
        val start = java.time.LocalDateTime.of(2026, 12, 20, 9, 0)
            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val activeExam = ChaoxingExam("期末考", "100", "e1", "300", "", "进行中", false, false, "操作系统", "2026-12-20 09:00~11:00")
        val dash = ChaoxingDashboardData(loggedIn = true, exams = listOf(activeExam), fetchedAt = start)

        assertEquals(
            ChaoxingRules.ExamReloginBlock.EXAM_SAFE,
            ChaoxingRules.shouldBlockChaoxingSilentRelogin(examSafeMode = true, dash = dash, now = start + 60_000L),
        )
        assertEquals(
            ChaoxingRules.ExamReloginBlock.ACTIVE_EXAM,
            ChaoxingRules.shouldBlockChaoxingSilentRelogin(examSafeMode = false, dash = dash, now = start + 60_000L),
        )
        // 已手动标记完成的考试不再触发进行中考试阻断
        val doneKey = ChaoxingParser.examKey(activeExam)
        assertNull(
            ChaoxingRules.shouldBlockChaoxingSilentRelogin(
                examSafeMode = false,
                dash = dash,
                now = start + 60_000L,
                manualDone = mapOf(doneKey to start),
            ),
        )
    }

    @Test
    fun v036ChaoxingExamExpiryCountdownAndParserFixes() {
        val now = java.time.LocalDateTime.of(2026, 12, 16, 16, 45)
            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val pastExam = ChaoxingExam(
            title = "2022-2023-1试题(A)",
            courseId = "c1",
            examId = "old-1",
            classId = "cl1",
            url = "https://mooc1.chaoxing.com/exam/1",
            status = "进行中",
            finished = false,
            expired = false,
            course = "程序设计",
            timeLeft = "2026-01-05 16:38 至 2026-01-06 23:38",
        )
        val activeExam = ChaoxingExam(
            title = "《C语言程序设计》模拟试卷",
            courseId = "c1",
            examId = "cur-1",
            classId = "cl1",
            url = "https://mooc1.chaoxing.com/exam/2",
            status = "进行中",
            finished = false,
            expired = false,
            course = "C语言",
            timeLeft = "2026-12-13 08:45 至 2026-12-18 08:45",
        )
        assertTrue(ChaoxingRules.isExamExpired(pastExam, now))
        assertFalse(ChaoxingRules.isExamExpired(activeExam, now))
        val todos = ChaoxingParser.buildTodos(emptyList(), listOf(pastExam, activeExam), now = now)
        assertEquals(1, todos.size)
        assertEquals(activeExam.title, todos[0].title)
        assertEquals(40 * 60, todos[0].minutesLeft)

        // 开考前倒计时格式 + 超长 fallback 截断
        val soonStart = ChaoxingRules.formatCountdown(null, "2026-12-16 17:15 至 2026-12-16 19:00", now)!!
        assertEquals("分后开考", soonStart.unit)
        assertEquals("30", soonStart.main)
        val laterStart = ChaoxingRules.formatCountdown(null, "2026-12-25 09:00 至 2026-12-25 11:00", now)!!
        assertEquals("12/25", laterStart.main)
        assertEquals("开考", laterStart.unit)
        val longText = ChaoxingRules.formatCountdown(null, "这是一个非常长非常长的无期限描述状态", now)!!
        assertEquals(10, longText.short.length)
        assertTrue(longText.short.endsWith("…"))

        // 考试表 6 列与单列空行过滤 + 空 ul.ks_list 识别为已识别
        val emptyTableHtml = """<html><body><table class="dataTable"><tr class="dataTr"><td>暂无相关考试记录</td></tr></table></body></html>"""
        val emptyTableRes = ChaoxingParser.parseExamTableHtml(emptyTableHtml)
        assertTrue(emptyTableRes.recognized)
        assertTrue(emptyTableRes.items.isEmpty())

        val sixColTableHtml = """
            <html><body><table class="dataTable"><tr class="dataTr">
              <td>1</td><td>期末模拟考</td><td>2026-12-18 09:00~11:00</td><td></td>
              <td>进行中</td><td>未答</td><td><a onclick="go('/exam/x?examId=e9&courseId=c9')">进入</a></td>
            </tr></table></body></html>
        """.trimIndent()
        val sixColRes = ChaoxingParser.parseExamTableHtml(sixColTableHtml)
        assertTrue(sixColRes.recognized)
        assertEquals(1, sixColRes.items.size)
        assertEquals("期末模拟考", sixColRes.items[0].title)

        val emptyListHtml = """<html><body><ul class="ks_list"><li class="no-data">空空如也</li></ul></body></html>"""
        val emptyListRes = ChaoxingParser.parseExamListHtml(emptyListHtml)
        assertTrue(emptyListRes.recognized)
        assertTrue(emptyListRes.items.isEmpty())
    }

    @Test
    fun errorBannerIncludesFormattedCachedTimeOnlyWhenTimestampIsValid() {
        val cached = 1_766_000_000_000L
        val formatted = java.text.SimpleDateFormat("yyyy/M/d HH:mm:ss", java.util.Locale.CHINA)
            .format(java.util.Date(cached))
        assertEquals("作业网络请求失败，显示 $formatted 的缓存", chaoxingErrorBannerText("作业", "网络请求失败", cached, hasCachedData = true))
        assertEquals("考试列表未能识别，当前显示上次缓存", chaoxingErrorBannerText("考试", "列表未能识别", 0L, hasCachedData = true))
        assertEquals("学习通待办网络请求失败，请稍后重试", chaoxingErrorBannerText("学习通待办", "网络请求失败", 0L, hasCachedData = false))
    }

}