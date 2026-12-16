package cn.edu.haust.campusassistant.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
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
import cn.edu.haust.campusassistant.core.design.component.pressScale
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.GlassVisuals
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.theme.LocalReducedMotion
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import cn.edu.haust.campusassistant.core.design.token.CCShadow
import cn.edu.haust.campusassistant.feature.notices.NoticeRegistry
import kotlinx.coroutines.delay

private data class OobeColors(
    val dark: Boolean,
    val ink: Color,
    val muted: Color,
    val brand: Color,
    val brandInk: Color,
    val ground: Color,
    val surface: Color,
    val border: Color,
    val tint: Color,
)

@Composable
private fun oobeColors(): OobeColors {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val anim = tween<Color>(CCMotion.duration(240, reduced), easing = CCMotion.SpringEasing)
    val ground by animateColorAsState(if (dark) CCDarkColor.Ground else CCColor.Ground, anim, label = "oobe-ground")
    val surface by animateColorAsState(if (dark) CCDarkColor.Card else CCColor.Card, anim, label = "oobe-surface")
    val border by animateColorAsState(if (dark) CCDarkColor.Hairline else CCColor.Hairline, anim, label = "oobe-border")
    val tint by animateColorAsState(if (dark) CCDarkColor.IrisTint else CCColor.IrisTint, anim, label = "oobe-tint")
    val brand by animateColorAsState(if (dark) CCDarkColor.Iris else CCColor.Iris, anim, label = "oobe-brand")
    val ink by animateColorAsState(if (dark) CCDarkColor.Ink else CCColor.Ink, anim, label = "oobe-ink")
    val muted by animateColorAsState(if (dark) CCDarkColor.Grey else CCColor.Grey, anim, label = "oobe-muted")
    val brandInk = if (dark) CCDarkColor.BrandInk else Color.White
    return OobeColors(dark, ink, muted, brand, brandInk, ground, surface, border, tint)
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
    val reduced = LocalReducedMotion.current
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

    val progressFraction by animateFloatAsState(
        targetValue = (current + 1f) / ONBOARDING_STEPS.size,
        animationSpec = tween(durationMillis = CCMotion.duration(300, reduced), easing = CCMotion.SpringEasing),
        label = "oobe-progress",
    )
    val stepSlideXPx = with(LocalDensity.current) { 20.dp.toPx().toInt() }
    val stepRiseYPx = with(LocalDensity.current) { 8.dp.toPx().toInt() }

    BoxWithConstraints(
        Modifier.fillMaxSize().drawBehind {
            drawRect(colors.ground)
            val wash = Brush.radialGradient(
                listOf(colors.tint, Color.Transparent),
                center = Offset(size.width / 2f, size.height * .12f),
                radius = size.height * .56f,
            )
            drawRect(wash)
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
                    Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(colors.border)) {
                        Box(Modifier.fillMaxWidth(progressFraction).height(3.dp).clip(CircleShape).background(colors.brand))
                    }
                    Text((current + 1).toString() + " / " + ONBOARDING_STEPS.size, color = colors.muted, fontSize = 12.sp)
                }
                val skipInteraction = remember { MutableInteractionSource() }
                Box(
                    Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                        .pressScale(skipInteraction, targetScale = 0.94f)
                        .clickableNoRipple(interactionSource = skipInteraction) {
                            haptics.light()
                            onSkip()
                        },
                    contentAlignment = Alignment.CenterEnd,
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
                transitionSpec = {
                    if (reduced) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        val forward = targetState > initialState
                        val enterAnim = tween<androidx.compose.ui.unit.IntOffset>(260, easing = CCMotion.SpringEasing)
                        val fadeAnim = tween<Float>(220, easing = CCMotion.SpringEasing)
                        (slideInHorizontally(enterAnim) { if (forward) stepSlideXPx else -stepSlideXPx } +
                            slideInVertically(enterAnim) { stepRiseYPx } +
                            fadeIn(fadeAnim)) togetherWith
                            (slideOutHorizontally(tween(180)) { if (forward) -stepSlideXPx else stepSlideXPx } +
                                fadeOut(tween(150)))
                    }
                },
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
                                clear = { haptics.light(); onChangeColleges(emptyList()) },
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

            Column(Modifier.fillMaxWidth().background(colors.ground)) {
                Box(Modifier.fillMaxWidth().height(0.5.dp).background(colors.border))
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = gutter).padding(top = 12.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (current > 0) OobeButton("上一步", { nextStep(current - 1) }, colors, primary = false, Modifier.width(88.dp))
                    if (current < ONBOARDING_STEPS.lastIndex) {
                        OobeButton("下一步", { nextStep(current + 1) }, colors, primary = true, Modifier.weight(1f))
                    } else if (replayMode) {
                        OobeButton("进入新版科小喵", { haptics.light(); onSkip() }, colors, primary = true, Modifier.weight(1f))
                    } else {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OobeButton("绑定校园账号", { haptics.light(); onBindAccount() }, colors, primary = true, Modifier.fillMaxWidth(), height = 44.dp)
                            OobeButton("先用示例数据逛逛", { haptics.light(); onStartDemo() }, colors, primary = false, Modifier.fillMaxWidth(), height = 44.dp)
                        }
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
    val shadowMod = if (colors.dark) {
        Modifier
    } else {
        Modifier.shadow(
            elevation = CCShadow.CardElevation,
            shape = shape,
            ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
            spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
        )
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(shadowMod)
            .clip(shape)
            .background(colors.surface)
            .then(if (colors.dark) Modifier.border(0.8.dp, colors.border, shape) else Modifier)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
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
            Text("外观主题", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = colors.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((mode, label, icon) in themes) {
                    val chosen = mode == theme
                    val fg by animateColorAsState(
                        targetValue = if (chosen) colors.brand else colors.ink,
                        animationSpec = tween(160),
                        label = "oobe-theme-fg",
                    )
                    OobeChoiceBox(
                        modifier = Modifier.weight(1f),
                        picked = chosen,
                        enabled = true,
                        radius = 14.dp,
                        colors = colors,
                        onClick = { chooseTheme(mode) },
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(icon, null, Modifier.size(18.dp), tint = fg)
                            Text(label, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }
        }
        OobePanel(colors) {
            Text("常驻校区（首页 3D 地图默认定位）", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = colors.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (option in ONBOARDING_CAMPUSES) {
                    val chosen = option.id == campus.ifBlank { "kaiyuan" }
                    val fg by animateColorAsState(
                        targetValue = if (chosen) colors.brand else colors.ink,
                        animationSpec = tween(160),
                        label = "oobe-campus-fg",
                    )
                    OobeChoiceBox(
                        modifier = Modifier.weight(1f),
                        picked = chosen,
                        enabled = true,
                        radius = 15.dp,
                        colors = colors,
                        onClick = { chooseCampus(option.id) },
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 13.dp),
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
}

@Composable
private fun OobeChoiceBox(
    modifier: Modifier,
    picked: Boolean,
    enabled: Boolean,
    radius: Dp,
    colors: OobeColors,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val reduced = LocalReducedMotion.current
    val shape = RoundedCornerShape(radius)
    val interaction = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = if (picked) lerp(colors.surface, colors.brand, .12f) else colors.ground,
        animationSpec = tween(CCMotion.duration(160, reduced)),
        label = "choice-bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (picked) colors.brand else colors.border,
        animationSpec = tween(CCMotion.duration(160, reduced)),
        label = "choice-border",
    )
    Box(
        modifier = modifier
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .pressScale(interaction = interaction, animate = enabled, targetScale = 0.97f, durationMs = 150)
            .clip(shape)
            .background(bg)
            .border(1.5.dp, borderColor, shape)
            .semantics { selected = picked; role = Role.Button }
            .clickableNoRipple(enabled = enabled, role = Role.Button, interactionSource = interaction, onClick = onClick),
        content = content,
    )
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
    val reduced = LocalReducedMotion.current
    val entries = remember(query) { filterOnboardingColleges(NoticeRegistry.COLLEGES, query) }
    var searchFocused by remember { mutableStateOf(false) }
    val searchBorder by animateColorAsState(
        targetValue = if (searchFocused) colors.brand else colors.border,
        animationSpec = tween(CCMotion.duration(180, reduced)),
        label = "college-search-border",
    )
    OobePanel(colors) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("已选 " + selected.size + " / " + ONBOARDING_COLLEGE_LIMIT + " 个学院",
                color = colors.muted, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            if (selected.isNotEmpty()) {
                Text("清空", Modifier.clickableNoRipple(onClick = clear).padding(4.dp),
                    color = colors.brand, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        val box = RoundedCornerShape(12.dp)
        BasicTextField(
            value = query,
            onValueChange = updateQuery,
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .onFocusChanged { searchFocused = it.isFocused }
                .semantics { contentDescription = "搜索学院" },
            textStyle = TextStyle(color = colors.ink, fontSize = 13.sp),
            cursorBrush = SolidColor(colors.brand),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            decorationBox = { field ->
                Row(
                    Modifier
                        .fillMaxSize()
                        .background(colors.ground, box)
                        .border(if (searchFocused) 1.5.dp else 1.dp, searchBorder, box)
                        .padding(horizontal = 11.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(CCIcons.Search, null, Modifier.size(15.dp), tint = if (searchFocused) colors.brand else colors.muted)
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
                val chipInteraction = remember(entry.id) { MutableInteractionSource() }
                val chipBg by animateColorAsState(
                    targetValue = if (picked) colors.brand else colors.ground,
                    animationSpec = tween(CCMotion.duration(160, reduced)),
                    label = "chip-bg",
                )
                val chipBorder by animateColorAsState(
                    targetValue = if (picked) colors.brand else colors.border,
                    animationSpec = tween(CCMotion.duration(160, reduced)),
                    label = "chip-border",
                )
                val chipFg by animateColorAsState(
                    targetValue = if (picked) colors.brandInk else colors.ink,
                    animationSpec = tween(CCMotion.duration(160, reduced)),
                    label = "chip-fg",
                )
                Text(
                    entry.shortName,
                    modifier = Modifier
                        .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
                        .pressScale(interaction = chipInteraction, animate = enabled, targetScale = 0.97f, durationMs = 150)
                        .clip(CircleShape)
                        .background(chipBg)
                        .border(1.dp, chipBorder, CircleShape)
                        .semantics { this.selected = picked; role = Role.Button }
                        .clickableNoRipple(enabled = enabled, role = Role.Button, interactionSource = chipInteraction) { choose(entry.id) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    fontSize = 12.5.sp, fontWeight = FontWeight.Medium, lineHeight = 17.sp,
                    color = chipFg,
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
    val shadowMod = if (colors.dark) {
        Modifier
    } else {
        Modifier.shadow(
            elevation = CCShadow.CardElevation,
            shape = shape,
            ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
            spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        descriptions.forEachIndexed { index, item ->
            Row(
                Modifier.fillMaxWidth().then(shadowMod).clip(shape).background(colors.surface)
                    .then(if (colors.dark) Modifier.border(0.8.dp, colors.border, shape) else Modifier)
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                OobeFeatureIcon(icons[index], tones[index])
                OobeFeatureCopy(item, colors)
            }
        }
        if (trust) {
            val amber = Color(0xFFF59E0B)
            Column(
                Modifier.fillMaxWidth().clip(shape).background(lerp(colors.surface, amber, .08f))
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
    val fg = if (primary) colors.brandInk else colors.muted
    val interaction = remember { MutableInteractionSource() }
    val shadowMod = if (primary) {
        Modifier.shadow(
            elevation = CCShadow.IrisElevation,
            shape = CircleShape,
            ambientColor = GlassVisuals.irisShadowColor(colors.dark),
            spotColor = GlassVisuals.irisShadowColor(colors.dark),
        )
    } else {
        Modifier
    }
    Row(
        modifier
            .height(height)
            .pressScale(interaction = interaction, targetScale = 0.97f, durationMs = 160)
            .then(shadowMod)
            .clip(CircleShape)
            .background(if (primary) colors.brand else colors.surface)
            .border(1.dp, if (primary) colors.brand else colors.border, CircleShape)
            .semantics { role = Role.Button }
            .clickableNoRipple(role = Role.Button, interactionSource = interaction, onClick = click)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, null, Modifier.size(15.dp), tint = fg) }
        Text(label, color = fg, fontSize = if (icon == null) 14.5.sp else 13.sp,
            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
