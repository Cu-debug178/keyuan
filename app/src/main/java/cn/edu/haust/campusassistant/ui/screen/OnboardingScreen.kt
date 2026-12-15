package cn.edu.haust.campusassistant.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.datastore.ThemeMode
import cn.edu.haust.campusassistant.core.design.component.clickableNoRipple
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.feature.notices.NoticeRegistry
import kotlinx.coroutines.delay

private data class OobeColors(
    val ink: Color,
    val muted: Color,
    val brand: Color,
    val ground: Color,
    val surface: Color,
    val border: Color,
    val tint: Color,
)

@Composable
private fun oobeColors() = if (LocalIsDark.current) {
    OobeColors(CCDarkColor.Ink, CCDarkColor.Grey, CCDarkColor.Iris, CCDarkColor.Ground,
        CCDarkColor.Card, CCDarkColor.Hairline, CCDarkColor.IrisTint)
} else {
    OobeColors(CCColor.Ink, CCColor.Grey, CCColor.Iris, CCColor.Ground,
        CCColor.Card, CCColor.Hairline, CCColor.IrisTint)
}

private const val QQ_GROUP = "1091433495"

/** Four-step setup, following Onboarding.tsx and onboarding-oobe.css at 2127f30. */
@Composable
fun OnboardingScreen(
    step: Int,
    replayMode: Boolean,
    theme: ThemeMode,
    campus: String,
    subscribedColleges: List<String>,
    onChangeTheme: (ThemeMode) -> Unit,
    onChangeCampus: (String) -> Unit,
    onChangeColleges: (List<String>) -> Unit,
    onBindAccount: () -> Unit,
    onStartDemo: () -> Unit,
    onSkip: () -> Unit,
    onStepChange: (Int) -> Unit,
) {
    val current = onboardingStep(step)
    val colors = oobeColors()
    val haptics = LocalHaptics.current
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val cols = NoticeRegistry.COLLEGES
    val validIds = remember(cols) { cols.map { it.id }.toSet() }
    val selected = onboardingColleges(subscribedColleges, validIds)
    var collegeQuery by rememberSaveable { mutableStateOf("") }
    var groupCopied by remember { mutableStateOf(false) }
    val nextStep by rememberUpdatedState<(Int) -> Unit> { position ->
        val clamped = onboardingStep(position)
        if (clamped != current) {
            haptics.light()
            onStepChange(clamped)
        }
    }

    LaunchedEffect(groupCopied) {
        if (groupCopied) { delay(2400L); groupCopied = false }
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().drawWithCache {
            val wash = Brush.radialGradient(listOf(colors.tint, Color.Transparent),
                center = Offset(size.width / 2f, size.height * .12f), radius = size.height * .56f)
            onDrawBehind { drawRect(colors.ground); drawRect(wash) }
        }.systemBarsPadding().semantics { contentDescription = "欢迎使用科小喵" },
    ) {
        val gutter = (maxWidth * .05f).coerceIn(16.dp, 32.dp)
        val width = minOf(maxWidth, 500.dp + gutter * 2)
        val titleSize = (maxWidth.value * .062f).coerceIn(24f, 30f).sp
        val headerGap = (maxWidth * .05f).coerceIn(14.dp, 28.dp)
        Column(Modifier.align(Alignment.TopCenter).width(width).fillMaxHeight()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = gutter, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(headerGap),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(32.dp).background(colors.tint, RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) {
                        Icon(CCIcons.Cat, null, Modifier.size(17.dp), tint = colors.brand)
                    }
                    Text("科小喵", fontSize = 14.sp, color = colors.ink, fontWeight = FontWeight.Bold)
                }
                Column(
                    Modifier.weight(1f).semantics { contentDescription = "第 " + (current + 1) + " 步，共 4 步" },
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(Modifier.fillMaxWidth().height(3.dp).background(colors.border, CircleShape)) {
                        Box(Modifier.fillMaxWidth((current + 1f) / ONBOARDING_STEPS.size).height(3.dp).background(colors.brand, CircleShape))
                    }
                    Text((current + 1).toString() + " / " + ONBOARDING_STEPS.size, color = colors.muted, fontSize = 12.sp)
                }
                Box(
                    Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                        .clickableNoRipple(onClick = onSkip), contentAlignment = Alignment.CenterEnd,
                ) {
                    Text(if (replayMode) "关闭" else "跳过", fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold, color = colors.muted)
                }
            }

            AnimatedContent(
                targetState = current,
                modifier = Modifier.weight(1f).fillMaxWidth()
                    .pointerInput(current, density) {
                        var dx = 0f
                        var dy = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { dx = 0f; dy = 0f },
                            onHorizontalDrag = { change, horizontal ->
                                dx += horizontal
                                dy += change.position.y - change.previousPosition.y
                            },
                            onDragEnd = { nextStep(onboardingSwipe(current, dx / density, dy / density)) },
                        )
                    },
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) },
                label = "setup-step",
            ) { shown ->
                BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = gutter)) {
                    val stageHeight = maxHeight
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = stageHeight)
                            .padding(top = 8.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    ) {
                        val (title, description) = ONBOARDING_STEPS[shown]
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(title, color = colors.ink, fontSize = titleSize,
                                lineHeight = (titleSize.value * 1.2f).sp, fontWeight = FontWeight.ExtraBold)
                            Text(description, color = colors.muted, fontSize = 14.sp, lineHeight = 22.sp)
                        }
                        when (shown) {
                            0 -> OnboardingAppearance(theme, campus,
                                { if (theme != it) { haptics.light(); onChangeTheme(it) } },
                                { if (campus.ifBlank { "kaiyuan" } != it) { haptics.light(); onChangeCampus(it) } },
                                colors)
                            1 -> OnboardingFeatures(colors, trust = false)
                            2 -> OnboardingColleges(
                                query = collegeQuery,
                                updateQuery = { collegeQuery = it },
                                selected = selected,
                                choose = { id ->
                                    val next = toggleOnboardingCollege(selected, id, validIds)
                                    if (next != selected) { haptics.light(); onChangeColleges(next) }
                                },
                                clear = { onChangeColleges(emptyList()) },
                                colors = colors,
                            )
                            3 -> OnboardingFeatures(colors, trust = true, copied = groupCopied, copyGroup = {
                                haptics.light()
                                val clipboard = context.getSystemService(ClipboardManager::class.java)
                                if (clipboard != null) {
                                    clipboard.setPrimaryClip(ClipData.newPlainText("科小喵 QQ 交流群", QQ_GROUP))
                                    groupCopied = true
                                }
                            })
                        }
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(horizontal = gutter).padding(top = 12.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (current > 0) OobeButton("上一步", { nextStep(current - 1) }, colors, primary = false, Modifier.width(88.dp))
                if (current < ONBOARDING_STEPS.lastIndex) {
                    OobeButton("下一步", { nextStep(current + 1) }, colors, primary = true, Modifier.weight(1f))
                } else if (replayMode) {
                    OobeButton("进入新版科小喵", onSkip, colors, primary = true, Modifier.weight(1f))
                } else {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OobeButton("绑定校园账号", onBindAccount, colors, primary = true, Modifier.fillMaxWidth(), height = 44.dp)
                        OobeButton("先用示例数据逛逛", onStartDemo, colors, primary = false, Modifier.fillMaxWidth(), height = 44.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun OobePanel(
    colors: OobeColors,
    radius: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Column(Modifier.fillMaxWidth().background(colors.surface, shape).border(1.dp, colors.border, shape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

@Composable
private fun OnboardingAppearance(
    theme: ThemeMode,
    campus: String,
    chooseTheme: (ThemeMode) -> Unit,
    chooseCampus: (String) -> Unit,
    colors: OobeColors,
) {
    val themes = listOf(
        Triple(ThemeMode.LIGHT, "浅色", CCIcons.Sun),
        Triple(ThemeMode.DARK, "深色", CCIcons.Moon),
        Triple(ThemeMode.SYSTEM, "跟随系统", CCIcons.Monitor),
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OobePanel(colors) {
            Text("外观主题", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.ink)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((mode, label, icon) in themes) {
                    val chosen = mode == theme
                    val fg = if (chosen) colors.brand else colors.ink
                    Column(
                        oobeChoice(Modifier.weight(1f), chosen, true, 14.dp, colors) { chooseTheme(mode) }
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(icon, null, Modifier.size(18.dp), tint = fg)
                        Text(label, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        }
        OobePanel(colors) {
            Text("常驻校区（首页 3D 地图默认定位）", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.ink)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (option in ONBOARDING_CAMPUSES) {
                    val chosen = option.id == campus.ifBlank { "kaiyuan" }
                    val fg = if (chosen) colors.brand else colors.ink
                    Column(
                        oobeChoice(Modifier.weight(1f), chosen, true, 15.dp, colors) { chooseCampus(option.id) }
                            .padding(horizontal = 12.dp, vertical = 13.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(CCIcons.Map, null, Modifier.size(16.dp), tint = fg)
                            Text(option.label, color = fg, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(option.subtitle, color = colors.muted, fontSize = 11.5.sp, lineHeight = 16.sp)
                    }
                }
            }
        }
    }
}

private fun oobeChoice(
    modifier: Modifier,
    picked: Boolean,
    enabled: Boolean,
    radius: Dp,
    colors: OobeColors,
    click: () -> Unit,
): Modifier {
    val shape = RoundedCornerShape(radius)
    return modifier
        .clip(shape)
        .background(if (picked) lerp(colors.surface, colors.brand, .12f) else colors.ground)
        .border(1.5.dp, if (picked) colors.brand else colors.border, shape)
        .semantics { selected = picked; role = Role.Button }
        .clickableNoRipple(enabled = enabled, onClick = click)
}

@Composable
private fun OnboardingColleges(
    query: String,
    updateQuery: (String) -> Unit,
    selected: List<String>,
    choose: (String) -> Unit,
    clear: () -> Unit,
    colors: OobeColors,
) {
    val entries = remember(query) { filterOnboardingColleges(NoticeRegistry.COLLEGES, query) }
    OobePanel(colors) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("已选 " + selected.size + " / " + ONBOARDING_COLLEGE_LIMIT + " 个学院",
                color = colors.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (selected.isNotEmpty()) Text("清空", Modifier.clickableNoRipple(onClick = clear).padding(4.dp),
                color = colors.brand, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        val box = RoundedCornerShape(12.dp)
        BasicTextField(
            value = query, onValueChange = updateQuery, singleLine = true,
            modifier = Modifier.fillMaxWidth().height(38.dp).semantics { contentDescription = "搜索学院" },
            textStyle = TextStyle(color = colors.ink, fontSize = 13.sp),
            cursorBrush = SolidColor(colors.brand),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            decorationBox = { field ->
                Row(Modifier.fillMaxSize().background(colors.ground, box).border(1.dp, colors.border, box)
                    .padding(horizontal = 11.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(CCIcons.Search, null, Modifier.size(15.dp), tint = colors.muted)
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text("搜索学院名称（可跳过，稍后随时修改）…",
                            color = colors.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        field()
                    }
                }
            },
        )
        FlowRow(
            Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState()).padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (entry in entries) {
                val picked = entry.id in selected
                val enabled = picked || selected.size < ONBOARDING_COLLEGE_LIMIT
                Text(
                    entry.shortName,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (picked) colors.brand else colors.ground)
                        .border(1.dp, if (picked) colors.brand else colors.border, CircleShape)
                        .semantics { this.selected = picked; role = Role.Button }
                        .clickableNoRipple(enabled = enabled) { choose(entry.id) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    fontSize = 12.5.sp, fontWeight = FontWeight.Medium, lineHeight = 17.sp,
                    color = if (picked) Color.White else colors.ink.copy(alpha = if (enabled) 1f else .4f),
                )
            }
        }
    }
}

private enum class OobeTone(val light: Long, val dark: Long, val glow: Long) {
    Indigo(0xFF4F46E5, 0xFFA5B4FC, 0xFF818CF8),
    Teal(0xFF0D9488, 0xFF5EEAD4, 0xFF2DD4BF),
    Sky(0xFF0284C7, 0xFF7DD3FC, 0xFF38BDF8),
    Amber(0xFFD97706, 0xFFFCD34D, 0xFFFBBF24),
}

@Composable
private fun OnboardingFeatures(colors: OobeColors, trust: Boolean, copied: Boolean = false, copyGroup: () -> Unit = {}) {
    val descriptions = if (trust) ONBOARDING_TRUST else CORE_CARDS
    val icons = if (trust) listOf(CCIcons.Storage, CCIcons.Card, CCIcons.Sparkles)
        else listOf(CCIcons.Map, CCIcons.Bolt, CCIcons.Book, CCIcons.Bell)
    val tones = if (trust) List(3) { OobeTone.Indigo } else OobeTone.entries
    val shape = RoundedCornerShape(18.dp)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        descriptions.forEachIndexed { index, item ->
            Row(Modifier.fillMaxWidth().background(colors.surface, shape).border(1.dp, colors.border, shape).padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                OobeFeatureIcon(icons[index], tones[index])
                OobeFeatureCopy(item, colors)
            }
        }
        if (trust) {
            val amber = Color(0xFFF59E0B)
            Column(
                Modifier.fillMaxWidth().background(lerp(colors.surface, amber, .08f), shape)
                    .border(1.dp, lerp(colors.border, amber, .24f), shape).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OobeFeatureIcon(CCIcons.Heart, OobeTone.Amber)
                    OobeFeatureCopy(OnboardingFeature("致谢所有赞助支持与社区贡献者",
                        "感谢每一位赞赏支持科小喵的同学，也欢迎加入交流群反馈建议与新需求。"), colors)
                }
                OobeButton(
                    if (copied) "已复制 QQ 群号 " + QQ_GROUP else "一键复制 QQ 交流群：" + QQ_GROUP,
                    copyGroup, colors, primary = false, Modifier.fillMaxWidth(), height = 36.dp, icon = CCIcons.Copy,
                )
            }
        }
    }
}

@Composable
private fun OobeFeatureIcon(icon: ImageVector, tone: OobeTone) {
    val dark = LocalIsDark.current
    val color = Color(if (dark) tone.dark else tone.light)
    val tint = Color(if (dark) tone.glow else tone.light).copy(alpha = if (dark) .20f else .14f)
    Box(Modifier.size(38.dp).background(tint, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(19.dp), tint = color)
    }
}

@Composable
private fun OobeFeatureCopy(item: OnboardingFeature, colors: OobeColors) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(item.title, fontSize = 14.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, color = colors.ink)
        Text(item.description, fontSize = 12.5.sp, lineHeight = 19.sp, color = colors.muted)
    }
}

@Composable
private fun OobeButton(
    label: String,
    click: () -> Unit,
    colors: OobeColors,
    primary: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 46.dp,
    icon: ImageVector? = null,
) {
    val fg = if (primary) Color.White else colors.muted
    Row(
        modifier.height(height).clip(CircleShape)
            .background(if (primary) colors.brand else colors.surface)
            .border(1.dp, if (primary) colors.brand else colors.border, CircleShape)
            .semantics { role = Role.Button }.clickableNoRipple(onClick = click).padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, null, Modifier.size(15.dp), tint = fg) }
        Text(label, color = fg, fontSize = if (icon == null) 14.5.sp else 13.sp,
            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
