package cn.edu.haust.campusassistant.ui.screen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.datastore.GlassMode
import cn.edu.haust.campusassistant.core.datastore.ThemeMode
import cn.edu.haust.campusassistant.core.design.component.CCPrimaryButton
import cn.edu.haust.campusassistant.core.design.component.CCSecondaryButton
import cn.edu.haust.campusassistant.core.design.component.CCSegmented
import cn.edu.haust.campusassistant.core.design.component.clickableNoRipple
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCSpace
import cn.edu.haust.campusassistant.feature.notices.CollegeSource
import cn.edu.haust.campusassistant.feature.notices.NoticeRegistry

/** 新手引导五步文案 —— 逐字对齐参考端 `Onboarding.tsx:24-30`（实际 5 步）。 */
private val ONBOARDING_STEPS = listOf(
    "你好，科小喵" to "河科大开元校区校园助手，先挑一个顺眼的外观。",
    "开元校区，一图尽览" to "纯离线 2.5D 校园地图，点点下方胶囊查快递、澡堂与实时充电桩。",
    "课表与学习通，一屏掌握" to "切换「日 / 周」看课表，左滑示例旧课体验一键收纳。",
    "订阅你的学院通知" to "选好所属学院，全校与学院重要通知第一时间送达。",
    "开启有条不紊的校园生活" to "绑定校园账号同步真实数据，也可以先用示例数据逛逛。",
)

/** 引导第 4 步默认展示的 8 个快捷学院（`Onboarding.tsx:329` 的 `QUICK_COLLEGES`）。 */
private val QUICK_COLLEGES = listOf("jd", "cl", "dx", "rj", "tmgc", "sxy", "yxb", "wy")

private val ONBOARDING_FEATURES = listOf(
    Triple("电费与校园卡", "空调 / 宿舍双电费与校园卡余额一屏直查。", CCIcons.Card),
    Triple("离线地图 + 高德直连", "98 栋建筑与生活设施离线可查，一键拉起高德 App 步行导航。", CCIcons.Map),
    Triple("凭据本机加密", "Android Keystore 加密保存凭据，数据不经过第三方服务器。", CCIcons.Storage),
    Triple("河科大生存指北", "内置免梯子校园百科入口，宿舍/水电/选课/体测随时翻阅。", CCIcons.Book),
)

/**
 * 新手引导 —— 1:1 移植参考端 `components/Onboarding.tsx`（535 行）。
 *
 * ## 结构（`onboarding-oobe.css`）
 * ```
 * 顶部：猫徽章 + 「科小喵」｜进度条（第 N / 5 步 + 3dp 轨道）｜「跳过」（回看为「关闭」）
 * 中部：标题 + 描述 + 当前步插图（主题三选一 / 地图胶囊演示 / 日周课表 + 左滑沙盒 / 学院选择 / 4 特性卡 + 摘要）
 * 底部：「上一步」+ 主按钮（末步「立即绑定校园账号」）/ 次按钮（末步「先用示例数据逛逛」）
 * ```
 *
 * ## 与参考端的已知差异（如实登记）
 * - 本端没有示例数据层（demo bundle），「先用示例数据逛逛」等价于「暂不进校园账号，直接进入应用」；
 *   按钮文案保留参考原文，但行为只关闭引导，不伪造课表/电费。
 * - 左滑忽略旧课沙盒只演示手势与状态（忽略/确认忽略/再试一次），不改真实课表。
 */
@Composable
fun OnboardingScreen(
    replayMode: Boolean,
    theme: ThemeMode,
    subscribedColleges: List<String>,
    onChangeTheme: (ThemeMode) -> Unit,
    onChangeColleges: (List<String>) -> Unit,
    onBindAccount: () -> Unit,
    onStartDemo: () -> Unit,
    onSkip: () -> Unit,
    onStepChange: (Int) -> Unit = {},
) {
    val dark = LocalIsDark.current
    // DS-17：画布渐变（`onboarding-oobe.css:793` linear-gradient(180deg, ground-top 0%, ground 44%)）
    val (bgTop, bgRest) = cn.edu.haust.campusassistant.core.design.theme.GlassVisuals.canvasGradient(dark)
    val bg = bgRest
    val tint = if (dark) CCDarkColor.IrisTint else CCColor.IrisTint
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val brand = if (dark) CCDarkColor.Iris else CCColor.Iris
    val card = if (dark) CCDarkColor.Card else CCColor.Card
    val hairline = if (dark) CCDarkColor.Hairline else CCColor.Hairline

    var step by remember { mutableIntStateOf(0) }
    val total = ONBOARDING_STEPS.size
    val current = step.coerceIn(0, total - 1)
    val isLast = current == total - 1
    val density = LocalDensity.current

    fun go(next: Int) {
        val clamped = next.coerceIn(0, total - 1)
        if (clamped == step) return
        step = clamped
        onStepChange(clamped)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to bgTop,
                        cn.edu.haust.campusassistant.core.design.theme.GlassVisuals.CANVAS_GRADIENT_STOP to bgRest,
                        1f to bgRest,
                    ),
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            // ── 顶部（`.oobe-top`）─────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(tint),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(CCIcons.Cat, contentDescription = null, tint = brand, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("科小喵", color = ink, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "第 ${current + 1} / $total 步",
                        color = grey,
                        fontSize = 12.sp,
                    )
                    Spacer(Modifier.height(5.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(hairline),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((current + 1).toFloat() / total)
                                .height(3.dp)
                                .clip(RoundedCornerShape(CCRadius.Full))
                                .background(brand),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(width = 44.dp, height = 44.dp)
                        .clickableNoRipple(onClick = onSkip),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Text(
                        if (replayMode) "关闭" else "跳过",
                        color = grey,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            // ── 中部（`.oobe-body`）：左右滑动切换 ────────────────────────
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        var dragX = 0f
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (dragX < -48f * density.density / density.density * 1f && !isLast) {
                                    go(current + 1)
                                } else if (dragX > 48f && current > 0) {
                                    go(current - 1)
                                }
                                dragX = 0f
                            },
                            onHorizontalDrag = { _, amount -> dragX += amount },
                        )
                    }
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 20.dp),
            ) {
                AnimatedContent(
                    targetState = current,
                    transitionSpec = {
                        val forward = targetState > initialState
                        val enter = slideInHorizontally(tween(280, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0.75f, 0.2f, 1f))) {
                            if (forward) 20 else -20
                        } + fadeIn(tween(280))
                        val exit = slideOutHorizontally(tween(220)) { if (forward) -20 else 20 } + fadeOut(tween(220))
                        enter togetherWith exit
                    },
                    label = "onboarding-step",
                ) { index ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        // 标题区（`.oobe-intro`）
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (index == 0 || index == total - 1) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(CCRadius.Full))
                                        .background(tint),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        if (index == total - 1) CCIcons.Check else CCIcons.Cat,
                                        contentDescription = null,
                                        tint = brand,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                            }
                            Text(
                                text = ONBOARDING_STEPS[index].first,
                                color = ink,
                                fontSize = 27.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 34.sp,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = if (index == total - 1 && replayMode) {
                                    "你的偏好已就绪，可以返回主页或切换账号。"
                                } else {
                                    ONBOARDING_STEPS[index].second
                                },
                                color = grey,
                                fontSize = 14.5.sp,
                                lineHeight = 21.sp,
                            )
                        }

                        when (index) {
                            0 -> ThemePicker(theme = theme, onChange = onChangeTheme, dark = dark)
                            1 -> MiniMapShowcase(dark = dark)
                            2 -> StudyShowcase(dark = dark)
                            3 -> CollegePickerStep(
                                ids = subscribedColleges,
                                onChange = onChangeColleges,
                                dark = dark,
                            )
                            else -> {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    ONBOARDING_FEATURES.forEach { (title, desc, icon) ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(CCRadius.Tile))
                                                .background(card)
                                                .padding(horizontal = 14.dp, vertical = 13.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(RoundedCornerShape(CCRadius.Thumb))
                                                    .background(tint),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(icon, contentDescription = null, tint = brand, modifier = Modifier.size(18.dp))
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(title, color = ink, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                                                Spacer(Modifier.height(2.dp))
                                                Text(desc, color = grey, fontSize = 12.5.sp, lineHeight = 17.sp)
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(tint)
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                    ) {
                                        Text(
                                            text = buildString {
                                                append(ThemeMode.entries.firstOrNull { it == theme }?.label ?: ThemeMode.SYSTEM.label)
                                                append(" · ")
                                                val colleges = NoticeRegistry.subscribedSources(subscribedColleges)
                                                append(if (colleges.isEmpty()) "暂未订阅学院" else colleges.joinToString("、") { it.fullName })
                                            },
                                            color = brand,
                                            fontSize = 12.5.sp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ── 底部（`.oobe-footer`）─────────────────────────────────────
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (current > 0) {
                        Box(
                            modifier = Modifier
                                .height(44.dp)
                                .clip(RoundedCornerShape(CCRadius.Full))
                                .clickableNoRipple { go(current - 1) }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(CCIcons.Left, contentDescription = null, tint = grey, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("上一步", color = grey, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    CCPrimaryButton(
                        text = if (isLast) {
                            if (replayMode) "去登录 / 切换账号" else "立即绑定校园账号"
                        } else {
                            "下一步"
                        },
                        onClick = {
                            if (isLast) onBindAccount() else go(current + 1)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (isLast) {
                    CCSecondaryButton(
                        text = if (replayMode) "返回主页" else "先用示例数据逛逛",
                        onClick = onStartDemo,
                    )
                }
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════
//  各步插图
// ══════════════════════════════════════════════════════════════════════════

@Composable
private fun ThemePicker(theme: ThemeMode, onChange: (ThemeMode) -> Unit, dark: Boolean) {
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val card = if (dark) CCDarkColor.Card else CCColor.Card
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ThemeMode.entries.forEach { mode ->
            val selected = theme == mode
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(CCRadius.Tile))
                    .background(card)
                    .border(
                        1.dp,
                        if (selected) (if (dark) CCDarkColor.Iris else CCColor.Iris) else Color.Transparent,
                        RoundedCornerShape(CCRadius.Tile),
                    )
                    .clickableNoRipple { onChange(mode) }
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 44.dp, height = 72.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(
                            when (mode) {
                                ThemeMode.LIGHT -> Color(0xFFF4F6FA)
                                ThemeMode.DARK -> Color(0xFF101014)
                                ThemeMode.SYSTEM -> Color(0xFF9AA2B2)
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier.padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        repeat(4) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(
                                        when (mode) {
                                            ThemeMode.LIGHT -> Color(0xFFE0E5EE)
                                            ThemeMode.DARK -> Color(0xFF2A2A33)
                                            ThemeMode.SYSTEM -> Color(0xFFE8ECF3)
                                        },
                                    ),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = when (mode) {
                            ThemeMode.LIGHT -> CCIcons.Sun
                            ThemeMode.DARK -> CCIcons.Moon
                            ThemeMode.SYSTEM -> CCIcons.Monitor
                        },
                        contentDescription = null,
                        tint = if (selected) (if (dark) CCDarkColor.Iris else CCColor.Iris) else grey,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        mode.label,
                        color = if (selected) ink else grey,
                        fontSize = 12.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniMapShowcase(dark: Boolean) {
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val card = if (dark) CCDarkColor.Card else CCColor.Card
    var active by remember { mutableStateOf(0) }
    val demos = listOf(
        Triple("快递", "乾园商业街快递点", "圆通 · 中通 · 韵达 · 京东 · 顺丰"),
        Triple("澡堂", "乾园浴池 / 嘉园浴池", "营业 10:00–21:00 · 可自带吹风机"),
        Triple("充电桩", "开元实时充电桩", "嘉园 · 菁园 · 乾园空闲桩数实时同步"),
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CCRadius.Card))
            .background(card)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(156.dp)
                .clip(RoundedCornerShape(CCRadius.Picture))
                .background(Color(0xFFEEF2F6)),
        ) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(46.dp)
                    .background(Color(0xFFD3EBD8)),
            )
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(54.dp)
                    .clip(RoundedCornerShape(CCRadius.Full))
                    .background(Color(0xFF9BD1F7)),
            )
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 16.dp, start = 18.dp)
                    .fillMaxWidth(0.55f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(CCRadius.Full))
                    .background(Color.White),
            )
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xCCFFFFFF))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(CCIcons.Pin, contentDescription = null, tint = if (dark) CCDarkColor.Iris else CCColor.Iris, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(5.dp))
                Column {
                    Text(demos[active].second, color = ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(demos[active].third, color = grey, fontSize = 10.5.sp, maxLines = 1)
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            demos.forEachIndexed { idx, item ->
                val selected = idx == active
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(CCRadius.Full))
                        .background(if (selected) (if (dark) CCDarkColor.IrisTint else CCColor.IrisTint) else Color.Transparent)
                        .border(
                            1.dp,
                            if (selected) (if (dark) CCDarkColor.Iris else CCColor.Iris) else (if (dark) CCDarkColor.Hairline else CCColor.Hairline),
                            RoundedCornerShape(CCRadius.Full),
                        )
                        .clickableNoRipple { active = idx }
                        .padding(vertical = 7.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        item.first,
                        color = if (selected) (if (dark) CCDarkColor.Iris else CCColor.Iris) else grey,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        Text(
            "底部上滑即可 120fps 拉出全屏首页卡片，支持实时 GPS 与高德 App 直连导航",
            color = grey,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
        )
    }
}

@Composable
private fun StudyShowcase(dark: Boolean) {
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val card = if (dark) CCDarkColor.Card else CCColor.Card
    var view by remember { mutableStateOf("日") }
    var phase by remember { mutableStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CCRadius.Card))
            .background(card)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(CCIcons.Calendar, contentDescription = null, tint = grey, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("课程表", color = ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.weight(1f))
            CCSegmented(
                options = listOf("日" to "日", "周" to "周"),
                selected = view,
                onSelect = { view = it },
                modifier = Modifier.width(120.dp),
                size = cn.edu.haust.campusassistant.core.design.component.CCSegmentSize.Sm,
            )
        }
        if (view == "日") {
            listOf(
                Triple("08:00", "高等数学", "公教 1-203"),
                Triple("10:15", "大学英语", "公教 2-305"),
                Triple("14:30", "程序设计", "实验楼 402"),
            ).forEachIndexed { idx, item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(item.first, color = grey, fontSize = 12.sp, modifier = Modifier.width(48.dp))
                    Box(
                        Modifier
                            .size(7.dp)
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(if (idx == 0) (if (dark) CCDarkColor.Iris else CCColor.Iris) else grey),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(item.second, color = ink, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                        Text(item.third, color = grey, fontSize = 11.5.sp)
                    }
                    if (idx == 0) {
                        Spacer(Modifier.weight(1f))
                        Text(
                            "上课中",
                            color = if (dark) CCDarkColor.Iris else CCColor.Iris,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        } else {
            val week = listOf(
                "周一" to listOf("高数", "", "英语"),
                "周二" to listOf("高数", "英语", "程序设计"),
                "周三" to listOf("", "线代", "体育"),
                "周四" to listOf("英语", "高数", ""),
                "周五" to listOf("线代", "", "程序设计"),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                week.forEach { (day, courses) ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(day, color = grey, fontSize = 10.5.sp)
                        courses.forEach { c ->
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(22.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (c.isEmpty()) Color.Transparent else (if (dark) CCDarkColor.Chip else CCColor.Chip)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (c.isNotEmpty()) Text(c, color = ink, fontSize = 9.5.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
        // 左滑忽略沙盒（只演示手势与三态，不改真实课表）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(if (dark) CCDarkColor.Chip else CCColor.Chip)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("2025-2026-1", color = grey, fontSize = 10.5.sp)
                Text("大学英语（上）", color = ink, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(CCRadius.Full))
                    .background(if (phase == 2) (if (dark) CCDarkColor.Iris else CCColor.Iris) else Color.Transparent)
                    .border(1.dp, if (dark) CCDarkColor.Outline else CCColor.Outline, RoundedCornerShape(CCRadius.Full))
                    .clickableNoRipple { if (phase < 2) phase += 1 },
            ) {
                Text(
                    text = when (phase) {
                        0 -> "忽略 ›"
                        1 -> "确认忽略"
                        else -> "已忽略"
                    },
                    color = if (phase == 2) Color.White else grey,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
        Text(
            text = when (phase) {
                0 -> "← 向左滑动试试忽略"
                1 -> "点「忽略」继续"
                else -> "太棒了！你已掌握快速忽略旧学期课程"
            },
            color = if (phase == 2) (if (dark) CCDarkColor.Iris else CCColor.Iris) else grey,
            fontSize = 11.5.sp,
        )
    }
}

@Composable
private fun CollegePickerStep(
    ids: List<String>,
    onChange: (List<String>) -> Unit,
    dark: Boolean,
) {
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val card = if (dark) CCDarkColor.Card else CCColor.Card
    val accent = if (dark) CCDarkColor.Iris else CCColor.Iris
    var search by remember { mutableStateOf("") }
    var showAll by remember { mutableStateOf(false) }
    val query = search.trim().lowercase()
    val matching: List<CollegeSource> = NoticeRegistry.COLLEGES.filter { c ->
        if (query.isNotEmpty()) {
            listOf(c.id, c.shortName, c.fullName, c.group).any { it.lowercase().contains(query) }
        } else {
            showAll || c.id in ids || c.id in QUICK_COLLEGES
        }
    }
    val full = ids.size >= NoticeRegistry.MAX_SUBSCRIBED_COLLEGES

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CCRadius.Card))
            .background(card)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .clip(RoundedCornerShape(CCRadius.Full))
                .background(if (dark) CCDarkColor.Chip else CCColor.Chip)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(CCIcons.Search, contentDescription = null, tint = grey, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = search,
                onValueChange = { search = it },
                singleLine = true,
                textStyle = TextStyle(color = ink, fontSize = 13.sp),
                cursorBrush = SolidColor(accent),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    if (search.isEmpty()) Text("搜索学院名称", color = grey, fontSize = 13.sp)
                    inner()
                },
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (query.isEmpty()) {
                Text(
                    if (showAll) "收起学院" else "查看全部学院",
                    color = accent,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickableNoRipple { showAll = !showAll },
                )
            }
            Spacer(Modifier.weight(1f))
            Text("已选 ${ids.size} / ${NoticeRegistry.MAX_SUBSCRIBED_COLLEGES}", color = grey, fontSize = 12.sp)
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            matching.chunked(2).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    line.forEach { college ->
                        val selected = college.id in ids
                        val enabled = selected || !full
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(CCRadius.Full))
                                .background(if (selected) (if (dark) CCDarkColor.IrisTint else CCColor.IrisTint) else Color.Transparent)
                                .border(
                                    1.dp,
                                    if (selected) accent else (if (dark) CCDarkColor.Hairline else CCColor.Hairline),
                                    RoundedCornerShape(CCRadius.Full),
                                )
                                .then(if (enabled) Modifier.clickableNoRipple {
                                    onChange(if (selected) ids - college.id else ids + college.id)
                                } else Modifier)
                                .padding(horizontal = 9.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (selected) {
                                Icon(CCIcons.Check, contentDescription = null, tint = accent, modifier = Modifier.size(12.dp))
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(
                                college.shortName,
                                color = if (selected) accent else ink.copy(alpha = if (enabled) 1f else 0.45f),
                                fontSize = 12.sp,
                                maxLines = 1,
                            )
                        }
                    }
                    if (line.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            if (matching.isEmpty()) {
                Text("没有匹配的学院，换个关键词试试。", color = grey, fontSize = 12.5.sp)
            }
        }
    }
}
