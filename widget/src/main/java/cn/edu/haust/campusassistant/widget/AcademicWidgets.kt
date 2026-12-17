package cn.edu.haust.campusassistant.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Color as AndroidColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.color.ColorProvider
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import cn.edu.haust.campusassistant.core.database.openSnapshots
import cn.edu.haust.campusassistant.core.datastore.AppPrefs
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.feature.study.BellSchedule
import cn.edu.haust.campusassistant.feature.study.ChaoxingParser
import cn.edu.haust.campusassistant.feature.study.PushSchedule
import cn.edu.haust.campusassistant.feature.study.StudyRepository
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.roundToInt

enum class AcademicWidgetKind(val title: String, val route: String, internal val receiver: Class<*>) {
    TODAY("今日课表", PushSchedule.ROUTE_SCHEDULE, TodayScheduleWidgetReceiver::class.java),
    WEEK("整周课表", PushSchedule.ROUTE_SCHEDULE, WeekScheduleWidgetReceiver::class.java),
    STATUS("校园状态", PushSchedule.ROUTE_HOME, CampusStatusWidgetReceiver::class.java),
}

data class AcademicWidgetAppearance(
    val glass: Boolean = true,
    val opacity: Int = 86,
    val showWeekend: Boolean = false,
)

object AcademicWidgets {
    private fun preferences(context: Context) =
        context.getSharedPreferences("academic_widget_appearance", Context.MODE_PRIVATE)

    fun readAppearance(context: Context): AcademicWidgetAppearance {
        val prefs = preferences(context)
        return AcademicWidgetAppearance(
            glass = prefs.getBoolean("glass", true),
            opacity = prefs.getInt("opacity", 86),
            showWeekend = prefs.getBoolean("show_weekend", false),
        )
    }

    suspend fun setAppearance(context: Context, value: AcademicWidgetAppearance) {
        preferences(context).edit()
            .putBoolean("glass", value.glass)
            .putInt("opacity", value.opacity.coerceIn(35, 100))
            .putBoolean("show_weekend", value.showWeekend)
            .apply()
        refreshAll(context)
    }

    fun canPin(context: Context): Boolean = AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported

    fun requestPin(context: Context, kind: AcademicWidgetKind): Boolean =
        canPin(context) && AppWidgetManager.getInstance(context)
            .requestPinAppWidget(ComponentName(context, kind.receiver), null, null)

    suspend fun status(context: Context, today: LocalDate): CampusWidgetStatus = withContext(Dispatchers.IO) {
        val db = openSnapshots(context)
        val prefs = AppPrefs(context).preferences.first()
        val exams = db.load(StudyRepository.KEY_EXAMS)?.let(StudyRepository::decodeExams)
        val nextExam = exams?.exams.orEmpty()
            .filter { it.name.isNotBlank() }
            .mapNotNull { exam ->
                BellSchedule.daysUntilExam("${exam.date} ${exam.time}", today)
                    ?.takeIf { it >= 0 }?.let { exam.name to it }
            }.minByOrNull { it.second }
        val chaoxing = db.load(StudyRepository.KEY_CHAOXING)?.let(StudyRepository::decodeChaoxing)
        val todoCount = chaoxing?.takeIf { it.loggedIn }?.let {
            ChaoxingParser.buildTodos(it.works, it.exams, prefs.ignoredChaoxingCourses)
                .count { todo -> todo.key !in prefs.manualDoneTodos }
        }
        val dorm = db.load("school:dorm_power")?.let {
            runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull()
        }
        CampusWidgetStatus(
            nextExam,
            todoCount,
            dorm?.get("remaining")?.jsonPrimitive?.doubleOrNull,
            dorm?.get("title")?.jsonPrimitive?.contentOrNull.orEmpty(),
        )
    }

    suspend fun schedule(context: Context, today: LocalDate): CampusWidgetSnapshot = withContext(Dispatchers.IO) {
        val db = openSnapshots(context)
        val prefs = AppPrefs(context).preferences.first()
        CampusWidgetStateBuilder.build(
            stationsJson = null,
            coursesJson = db.load(StudyRepository.KEY_COURSES),
            anchorWeek = prefs.weekAnchorWeek,
            anchorMondayIso = prefs.weekAnchorMonday,
            today = today,
        )
    }

    suspend fun refreshAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val glanceManager = GlanceAppWidgetManager(context)
        AcademicWidgetKind.entries.forEach { kind ->
            val widget = AcademicWidget(kind)
            manager.getAppWidgetIds(ComponentName(context, kind.receiver)).forEach { appWidgetId ->
                widget.update(context, glanceManager.getGlanceIdBy(appWidgetId))
            }
        }
    }
}

data class CampusWidgetStatus(
    val exam: Pair<String, Int>?,
    val todoCount: Int?,
    val dormBalance: Double?,
    val dormLabel: String,
)

internal class AcademicWidget(private val kind: AcademicWidgetKind) : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val today = LocalDate.now()
        val appearance = AcademicWidgets.readAppearance(context)
        val dark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val (width, height) = when (kind) {
            AcademicWidgetKind.TODAY -> 360 to 180
            AcademicWidgetKind.WEEK -> 320 to 320
            AcademicWidgetKind.STATUS -> 220 to 220
        }
        val backdrop = widgetBackdrop(width, height, dark, appearance)
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName)
        launch.putExtra("haust_push_route", kind.route)

        val status = if (kind == AcademicWidgetKind.STATUS) AcademicWidgets.status(context, today) else null
        val schedule = if (status == null) AcademicWidgets.schedule(context, today) else null

        provideContent {
            Column(
                GlanceModifier.fillMaxSize()
                    .background(ImageProvider(backdrop), ContentScale.FillBounds)
                    .padding(10.dp)
                    .clickable(actionStartActivity(launch)),
            ) {
                when (kind) {
                    AcademicWidgetKind.TODAY -> TodaySchedule(requireNotNull(schedule), today.dayOfWeek.value)
                    AcademicWidgetKind.WEEK -> WeekSchedule(requireNotNull(schedule), today.dayOfWeek.value, appearance)
                    AcademicWidgetKind.STATUS -> CampusStatus(requireNotNull(status))
                }
            }
        }
    }
}

private fun widgetBackdrop(width: Int, height: Int, dark: Boolean, appearance: AcademicWidgetAppearance): Bitmap {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val alpha = (255f * appearance.opacity / 100f).roundToInt()
    val surface = Paint(Paint.ANTI_ALIAS_FLAG)
    if (appearance.glass) {
        val top = if (dark) AndroidColor.argb(alpha, 30, 38, 56) else AndroidColor.argb(alpha, 252, 253, 255)
        val bottom = if (dark) AndroidColor.argb((alpha - 24).coerceAtLeast(85), 19, 25, 39)
            else AndroidColor.argb((alpha - 20).coerceAtLeast(95), 238, 243, 252)
        surface.shader = LinearGradient(0f, 0f, 0f, height.toFloat(), top, bottom, Shader.TileMode.CLAMP)
    } else {
        surface.color = if (dark) AndroidColor.argb(alpha, 24, 30, 44) else AndroidColor.argb(alpha, 255, 255, 255)
    }
    canvas.drawRoundRect(RectF(1.5f, 1.5f, width - 1.5f, height - 1.5f), 22f, 22f, surface)

    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f
        color = AndroidColor.argb(if (dark) 58 else 150, 255, 255, 255)
    }
    canvas.drawRoundRect(RectF(2f, 2f, width - 2f, height - 2f), 21.5f, 21.5f, border)
    return bitmap
}

private val ink = dayNight(CCColor.Ink, CCDarkColor.Ink)
private val grey = dayNight(CCColor.Grey, CCDarkColor.Grey)
private val accent = dayNight(CCColor.Iris, CCDarkColor.Iris)
private data class WidgetCourseColors(val card: ColorProvider, val label: ColorProvider)

private val courseColors = listOf(
    WidgetCourseColors(dayNight(Color(0xFFE9EDFF), Color(0xFF273059)), dayNight(Color(0xFF5560F5), Color(0xFF8E97FF))),
    WidgetCourseColors(dayNight(Color(0xFFE3F5EE), Color(0xFF1D3E37)), dayNight(Color(0xFF1F9D75), Color(0xFF5AD4AA))),
    WidgetCourseColors(dayNight(Color(0xFFFFEFE3), Color(0xFF473124)), dayNight(Color(0xFFE07A2F), Color(0xFFFFAC6B))),
    WidgetCourseColors(dayNight(Color(0xFFF2E9FF), Color(0xFF352854)), dayNight(Color(0xFF8B5CF6), Color(0xFFB899FF))),
    WidgetCourseColors(dayNight(Color(0xFFE3F2FD), Color(0xFF1E364F)), dayNight(Color(0xFF2B83D9), Color(0xFF6BB7FF))),
    WidgetCourseColors(dayNight(Color(0xFFFDE8EF), Color(0xFF472536)), dayNight(Color(0xFFD94B7A), Color(0xFFFF82AB))),
)

private fun courseColors(name: String): WidgetCourseColors =
    courseColors[(kotlin.math.abs(name.hashCode().toLong()) % courseColors.size).toInt()]
private val weekdays = listOf("一", "二", "三", "四", "五", "六", "日")

private fun dayNight(light: Color, dark: Color) = ColorProvider(day = light, night = dark)

@Composable
private fun TodaySchedule(snapshot: CampusWidgetSnapshot, weekday: Int) {
    val rows = snapshot.courses.filter { it.weekday == weekday }.sortedBy { it.startPeriod }
    val header = snapshot.currentWeek?.let { "第 ${it} 周 · ${rows.size} 节" } ?: "科小喵"
    WidgetHeader("今日课表 · 周${weekdays[weekday - 1]}", header)
    if (rows.isEmpty()) {
        // CampusWidgetStore.java:275-278：无课且全表为空时引导同步，否则提示今日无课。
        val (title, text) = if (snapshot.courses.isEmpty()) {
            "打开科小喵同步课表" to "登录后桌面小组件会自动刷新本周课程"
        } else {
            "今日无课 · 好好休息" to "点击卡片查看整周课表与待办"
        }
        WidgetLine(title)
        WidgetLine(text, 10, grey)
    }
    rows.take(3).forEach { item ->
        val colors = courseColors(item.courseName)
        Spacer(GlanceModifier.height(2.dp))
        Column(GlanceModifier.fillMaxWidth().background(colors.card).cornerRadius(11.dp).padding(4.dp)) {
            Row(GlanceModifier.fillMaxWidth()) {
                Column(GlanceModifier.defaultWeight()) { WidgetLine(item.courseName) }
                WidgetLine("${item.startTime}-${item.endTime}", 10, colors.label)
            }
            WidgetLine(item.room.ifBlank { "第 ${item.startPeriod}-${item.endPeriod} 节" }, 10, grey)
        }
    }
    if (rows.size > 3) WidgetLine("还有 ${rows.size - 3} 节课，点此查看全部", 10, grey)
}

@Composable
private fun WeekSchedule(snapshot: CampusWidgetSnapshot, weekday: Int, appearance: AcademicWidgetAppearance) {
    WidgetHeader(snapshot.currentWeek?.let { "第 ${it} 周课表" } ?: "本周课表", "周${weekdays[weekday - 1]} · ${snapshot.courses.size} 门")
    if (snapshot.currentWeek == null) {
        WidgetLine(snapshot.classTitle, color = grey)
        return
    }
    val days = if (appearance.showWeekend || snapshot.courses.any { it.weekday >= 6 }) 1..7 else 1..5
    Row(GlanceModifier.fillMaxWidth()) {
        Spacer(GlanceModifier.width(24.dp))
        days.forEach { day ->
            Column(GlanceModifier.defaultWeight().padding(2.dp)) {
                WidgetLine("周${weekdays[day - 1]}", 10, if (day == weekday) accent else grey)
            }
        }
    }
    // The final block also represents the late periods displayed by the reference widget.
    (0..4).forEach { block ->
        val from = block * 2 + 1
        val to = if (block == 4) Int.MAX_VALUE else from + 1
        Row(GlanceModifier.fillMaxWidth()) {
            Column(GlanceModifier.width(24.dp).padding(vertical = 4.dp)) {
                WidgetLine(if (block == 4) "9\n10" else "$from\n${from + 1}", 9, grey)
            }
            days.forEach { day ->
                val session = snapshot.courses.firstOrNull {
                    it.weekday == day && it.startPeriod <= to && it.endPeriod >= from
                }
                Column(GlanceModifier.defaultWeight().height(32.dp).padding(1.dp)) {
                    if (session != null) {
                        val colors = courseColors(session.courseName)
                        Column(GlanceModifier.fillMaxSize().background(colors.card).cornerRadius(11.dp).padding(2.dp)) {
                            WidgetLine(session.courseName, 9)
                            if (session.room.isNotBlank()) WidgetLine(session.room, 8, colors.label)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CampusStatus(snapshot: CampusWidgetStatus) {
    WidgetHeader("校园状态", "科小喵")
    val exam = snapshot.exam
    val examBadge = when {
        exam == null -> "安心"
        exam.second == 0 -> "今天"
        else -> "${exam.second}天"
    }
    // 对齐上游 widget_campus_status.xml 静态标签「最近考试 / 学习通待办」。
    WidgetHeader("最近考试", examBadge)
    WidgetLine(exam?.first ?: "近期暂无考试", 10, grey)
    Spacer(GlanceModifier.height(3.dp))
    WidgetHeader("学习通待办", snapshot.todoCount?.let { "${it} 项" } ?: "未同步")
    WidgetLine(when (snapshot.todoCount) {
        null -> "打开同步学习通"
        0 -> "全部已完成"
        else -> "有未完成作业/考试"
    }, 10, grey)
    Spacer(GlanceModifier.height(3.dp))
    WidgetHeader("宿舍电费", snapshot.dormBalance?.let { String.format(Locale.getDefault(), "%.1f 度", it) } ?: "未查询")
    WidgetLine(snapshot.dormLabel.ifBlank { "在我的页绑定寝室" }, 10, grey)
}

@Composable
private fun WidgetHeader(title: String, detail: String? = null) {
    Row(GlanceModifier.fillMaxWidth().padding(bottom = 2.dp)) {
        Column(GlanceModifier.defaultWeight()) {
            Text(title, style = TextStyle(fontSize = 13.sp, color = ink, fontWeight = FontWeight.Bold), maxLines = 1)
        }
        if (detail != null) WidgetLine(detail, 10, accent)
    }
}

@Composable
private fun WidgetLine(text: String, size: Int = 12, color: ColorProvider = ink) {
    Text(text, style = TextStyle(fontSize = size.sp, color = color), maxLines = 1)
}

class TodayScheduleWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AcademicWidget(AcademicWidgetKind.TODAY)
}

class WeekScheduleWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AcademicWidget(AcademicWidgetKind.WEEK)
}

class CampusStatusWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AcademicWidget(AcademicWidgetKind.STATUS)
}
