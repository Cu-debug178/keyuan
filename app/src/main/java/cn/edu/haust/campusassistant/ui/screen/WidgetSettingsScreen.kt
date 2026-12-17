package cn.edu.haust.campusassistant.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import cn.edu.haust.campusassistant.core.design.component.CCCard
import cn.edu.haust.campusassistant.core.design.component.CCDialog
import cn.edu.haust.campusassistant.core.design.component.CCPageHeader
import cn.edu.haust.campusassistant.core.design.component.CCPrimaryButton
import cn.edu.haust.campusassistant.core.design.component.CCSecondaryButton
import cn.edu.haust.campusassistant.core.design.component.CCSegmented
import cn.edu.haust.campusassistant.core.design.component.CCSegmentSize
import cn.edu.haust.campusassistant.core.design.component.CCSettingGroupLabel
import cn.edu.haust.campusassistant.core.design.component.CCSwitch
import cn.edu.haust.campusassistant.widget.AcademicWidgetAppearance
import cn.edu.haust.campusassistant.widget.AcademicWidgetKind
import cn.edu.haust.campusassistant.widget.AcademicWidgets
import cn.edu.haust.campusassistant.widget.CampusWidgetSnapshot
import cn.edu.haust.campusassistant.widget.CampusWidgetStatus
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun WidgetSettingsScreen(onBack: () -> Unit, onToast: (String) -> Unit) {
    val context = LocalContext.current
    val original = remember(context) { AcademicWidgets.readAppearance(context) }
    var appearance by remember(original) { mutableStateOf(original) }
    var opacityDrag by remember(original) { mutableStateOf(original.opacity.toFloat()) }
    val today = remember { LocalDate.now() }
    var schedule by remember { mutableStateOf<CampusWidgetSnapshot?>(null) }
    var status by remember { mutableStateOf<CampusWidgetStatus?>(null) }
    LaunchedEffect(context, today) {
        schedule = AcademicWidgets.schedule(context, today)
        status = AcademicWidgets.status(context, today)
    }

    var guide by remember { mutableStateOf<AcademicWidgetKind?>(null) }

    LaunchedEffect(appearance) {
        if (appearance != AcademicWidgets.readAppearance(context)) {
            AcademicWidgets.setAppearance(context, appearance)
        }
    }

    Column(Modifier.fillMaxSize()) {
        CCPageHeader(
            title = "桌面小组件",
            subtitle = "随系统深浅色自适应 · 离线刷新",
            onBack = onBack,
            extra = {
                CCSecondaryButton(text = "添加说明", onClick = { guide = AcademicWidgetKind.TODAY })
            },
        )
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CCSettingGroupLabel("外观样式")
            CCCard {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("卡片材质")
                    Text("磨砂玻璃带渐变微光边缘，纯净卡片更通透简洁")
                    CCSegmented(
                        options = listOf(true to "磨砂玻璃", false to "纯净卡片"),
                        selected = appearance.glass,
                        onSelect = { appearance = appearance.copy(glass = it) },
                        modifier = Modifier.fillMaxWidth(),
                        size = CCSegmentSize.Sm,
                    )
                    Text("背景不透明度 · ${opacityDrag.roundToInt()}%")
                    Slider(
                        value = opacityDrag,
                        onValueChange = { opacityDrag = it },
                        valueRange = 35f..100f,
                        steps = 12,
                        onValueChangeFinished = { appearance = appearance.copy(opacity = opacityDrag.roundToInt()) },
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("整周课表常显周末", Modifier.weight(1f))
                        CCSwitch(
                            appearance.showWeekend,
                            { appearance = appearance.copy(showWeekend = it) },
                            "整周课表常显周末",
                        )
                    }
                    Text("关闭时仅周一至周五，周末有课时自动显示")
                }
            }
            CCSettingGroupLabel("桌面小组件阵容（3 款）")
            for (kind in AcademicWidgetKind.entries) {
                CCCard {
                    Column(Modifier.fillMaxWidth().background(widgetContainerBrush(kind)).padding(14.dp)) {
                        WidgetPreview(
                            kind, schedule, status, today.dayOfWeek.value,
                            appearance.copy(opacity = opacityDrag.roundToInt()),
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                val (size, description) = when (kind) {
                                    AcademicWidgetKind.TODAY -> "4×2" to "当天课程、时间与教室一目了然"
                                    AcademicWidgetKind.WEEK -> "4×4" to "完整网格课表，自动高亮今天列"
                                    AcademicWidgetKind.STATUS -> "2×2" to "一屏聚合考试、学习通待办与宿舍电费"
                                }
                                Text("${kind.title}（$size）", fontWeight = FontWeight.SemiBold)
                                Text(description, fontSize = 12.sp)
                            }
                            CCPrimaryButton(
                                text = "添加到桌面",
                                // 行内按钮：上游是紧凑胶囊；默认 fullWidth 会在 Row 中抢占整行把左侧文案压成竖排。
                                fullWidth = false,
                                onClick = {
                                    if (AcademicWidgets.requestPin(context, kind)) {
                                        onToast("已请求添加「${kind.title}」，若桌面未弹出请查看「添加说明」")
                                    } else {
                                        guide = kind
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
    guide?.let { kind ->
        CCDialog(onClose = { guide = null }) { dismiss ->
            Text("添加「${kind.title}」")
            Text("长按桌面空白处，选择「小组件」，找到「科小喵」并将组件拖到桌面。")
            CCSecondaryButton(text = "知道了", onClick = dismiss)
        }
    }
}



private fun widgetContainerBrush(kind: AcademicWidgetKind): Brush {
    val colors = when (kind) {
        AcademicWidgetKind.TODAY -> listOf(Color(0x296673F5), Color(0x1F38BDF8))
        AcademicWidgetKind.WEEK -> listOf(Color(0x248B5CF6), Color(0x1AEC4899))
        AcademicWidgetKind.STATUS -> listOf(Color(0x2410B981), Color(0x1A3B82F6))
    }
    return Brush.linearGradient(colors)
}

@Composable
private fun WidgetPreview(
    kind: AcademicWidgetKind,
    schedule: CampusWidgetSnapshot?,
    status: CampusWidgetStatus?,
    weekday: Int,
    appearance: AcademicWidgetAppearance,
) {
    val dayNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    val opacity = appearance.opacity / 100f
    val ice = Color(0xFFEEF3FC)
    val ink = Color(0xFF1A2233)
    val accent = Color(0xFF5560F5)
    val shape = RoundedCornerShape(18.dp)
    val brush = Brush.verticalGradient(listOf(
        Color.White.copy(alpha = opacity),
        if (appearance.glass) ice.copy(alpha = (opacity - .1f).coerceAtLeast(.32f)) else Color.White.copy(alpha = opacity),
    ))
    Column(
        Modifier.fillMaxWidth().background(brush, shape).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // 上游 WidgetSettingsView.tsx:201,264：`第 ${snapshot?.currentWeek || 1} 周`，未同步也显示第 1 周。
        val meta = "第 ${schedule?.currentWeek?.takeIf { it > 0 } ?: 1} 周"
        when (kind) {
            AcademicWidgetKind.TODAY -> {
                WidgetPreviewLine("今日课表 · ${dayNames[weekday - 1]}", meta, ink, accent)
                // WidgetSettingsView.tsx:206：预览展示当天全部课程。
                val rows = schedule?.courses.orEmpty().filter { it.weekday == weekday }
                if (rows.isEmpty()) {
                    Text("今日无课 · 点击卡片查看整周课表", color = ink, fontSize = 12.sp)
                }
                rows.forEachIndexed { index, item ->
                    WidgetPreviewLine(
                        item.courseName,
                        item.room.ifBlank { "${item.startTime}-${item.endTime}" },
                        ink, Color(0xFF64748B),
                        if (index == 0) Color(0xFFE9EDFF) else Color(0xFFE3F5EE),
                    )
                }
            }
            AcademicWidgetKind.WEEK -> {
                // 上游 WidgetSettingsView.tsx:272：预览列数严格只看 showWeekend。
                val days = if (appearance.showWeekend) 7 else 5
                WidgetPreviewLine("${meta}课表",
                    "周一至${if (days == 7) "周日" else "周五"} · ${schedule?.courses?.size ?: 0} 门", ink, accent)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    dayNames.take(days).forEachIndexed { index, label ->
                        val today = index + 1 == weekday
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val cell = RoundedCornerShape(6.dp)
                            Text(label, Modifier.fillMaxWidth().background(if (today) accent else Color.Transparent, cell),
                                color = if (today) Color.White else ink, fontSize = 10.sp, textAlign = TextAlign.Center)
                            Spacer(Modifier.fillMaxWidth().height(22.dp).background(
                                if (index % 2 == 0) Color(0xFFE9EDFF) else Color(0xFFE3F5EE), cell))
                            Spacer(Modifier.fillMaxWidth().height(18.dp).background(
                                if (index % 2 != 0) Color(0xFFFFEFE3) else Color(0x1F94A3B8), cell))
                        }
                    }
                }
            }
            AcademicWidgetKind.STATUS -> {
                WidgetPreviewLine("校园状态", "科小喵", ink, accent)
                WidgetPreviewLine("最近考试", status?.exam?.let { "${it.second}天" } ?: "安心",
                    ink, Color(0xFFE14B68), Color(0xFFFFECEF))
                WidgetPreviewLine("学习通待办", status?.todoCount?.let { "$it 项" } ?: "未同步",
                    ink, accent, Color(0xFFECEEFF))
                WidgetPreviewLine("宿舍电费", status?.dormBalance?.let { String.format(Locale.ROOT, "%.1f 度", it) } ?: "未查询",
                    ink, Color(0xFF1E9B72), Color(0xFFE4F6EE))
            }
        }
    }
}

@Composable
private fun WidgetPreviewLine(label: String, value: String, ink: Color, accent: Color, background: Color? = null) {
    val row = if (background == null) Modifier else Modifier
        .background(background, RoundedCornerShape(9.dp)).padding(horizontal = 8.dp, vertical = 5.dp)
    Row(row.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, Modifier.weight(1f), color = ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(value, color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
