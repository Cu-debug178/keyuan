package cn.edu.haust.campusassistant.core.design.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.GlassVisuals
import cn.edu.haust.campusassistant.core.design.theme.LocalGlassMode
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.theme.LocalModalBlur
import cn.edu.haust.campusassistant.core.design.theme.LocalReducedMotion
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import kotlinx.coroutines.launch

/**
 * 开关 —— 逐项对应参考端 `AppGlassKit.tsx` 的 `<AppSwitch>`（`app-glass-kit.css:271-309`）。
 *
 * ```
 * .ag-switch { width: 50px; height: 30px; border-radius: 999px; padding: 2px;
 *              background: var(--ag-switch-off); border: 1px solid rgba(255,255,255,.08) }
 * .ag-switch.is-on { background: var(--ag-switch-on);
 *                    box-shadow: inset 0 1px 0 rgba(255,255,255,.24), 0 0 14px rgba(91,120,199,.34) }
 * .ag-switch-thumb { 24×24 白圆，on 时 translateX(20px)，240ms spring }
 * .ag-switch:disabled { opacity: .42 }
 * ```
 *
 * ## DS-13 修正
 * - 轨道色改回 `--ag-switch-off/on`（此前是 `#34343D / #D9DCE5`，与参考端不符）；
 * - 补无障碍语义 `Role.Switch` + `stateDescription` + `contentDescription = label`；
 * - `label` 参数此前完全没被使用，现在真正落到语义上；
 * - 切换时触发 `haptic('light')`。
 */
@Composable
fun CCSwitch(
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val density = LocalDensity.current
    val animDuration = CCMotion.duration(220, reduced)
    val thumbOffsetDp by animateFloatAsState(
        targetValue = if (checked) 20f else 0f,
        animationSpec = tween(durationMillis = CCMotion.duration(240, reduced), easing = CCMotion.SpringEasing),
        label = "switch-thumb",
    )
    val thumbOffsetPx = with(density) { thumbOffsetDp.dp.toPx() }
    val trackTarget = GlassVisuals.switchTrack(checked, dark)
    val trackColor by animateColorAsState(
        targetValue = trackTarget,
        animationSpec = tween(durationMillis = animDuration, easing = CCMotion.SpringEasing),
        label = "switch-track",
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (checked && enabled) 1f else 0f,
        animationSpec = tween(durationMillis = animDuration),
        label = "switch-glow",
    )
    val glow = GlassVisuals.switchGlow(checked = true, dark = dark)
    val highlight = GlassVisuals.switchInnerHighlight(checked)
    val shape = RoundedCornerShape(CCRadius.Full)
    val thumbShape = RoundedCornerShape(CCRadius.Full)

    Box(
        modifier = modifier
            .graphicsLayer { alpha = if (enabled) 1f else 0.42f }
            .width(50.dp)
            .height(30.dp)
            .then(
                if (glow != null && glowAlpha > 0.01f) {
                    val glowTint = glow.copy(alpha = glow.alpha * glowAlpha)
                    Modifier.shadow(
                        elevation = 5.dp * glowAlpha,
                        shape = shape,
                        ambientColor = glowTint,
                        spotColor = glowTint,
                    )
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .background(trackColor)
            .border(1.dp, Color(0x14FFFFFF), shape)
            .semantics {
                role = Role.Switch
                contentDescription = label
                stateDescription = if (checked) "已开启" else "已关闭"
            }
            .clickableNoRipple(enabled = enabled, role = Role.Switch) {
                haptics.light()
                onChange(!checked)
            }
            .padding(2.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (highlight != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(1.dp)
                    .padding(horizontal = 8.dp)
                    .background(highlight),
            )
        }
        Box(
            modifier = Modifier
                .graphicsLayer { translationX = thumbOffsetPx }
                .size(24.dp)
                .shadow(
                    elevation = 2.dp,
                    shape = thumbShape,
                    ambientColor = Color(0x47000000),
                    spotColor = Color(0x47000000),
                )
                .clip(thumbShape)
                .background(Color.White),
        )
    }
}

/** 选择项（对应参考端 `AppActionOption`）。 */
data class CCActionOption<T>(
    val value: T,
    val label: String,
    val description: String? = null,
)

/**
 * 统一底部选择抽屉 —— 对应参考端 `AppActionSheet`（`app-glass-kit.css:454-600`，DS-16）。
 *
 * ```
 * 遮罩  rgba(0,0,0,.46) + backdrop-filter blur(8px)
 * 抽屉  28px 圆角、rgba(255,255,255,.92)、border rgba(15,23,42,.08)、
 *       box-shadow 0 24px 60px rgba(15,23,42,.28)、backdrop-filter blur(28px) saturate(180%)
 * 深色  rgba(24,26,33,.92)、border rgba(255,255,255,.12)、shadow 0 24px 60px rgba(0,0,0,.65)
 * 抓手  36×4、rgba(148,163,184,.38)
 * 选项  padding 13/14、16px 圆角、gap 6px；
 *       选中 background var(--ag-primary-soft) / border rgba(85,96,245,.25) / 文字 var(--ag-primary)
 *       勾 18px
 * ```
 */
@Composable
fun <T> CCActionSheet(
    open: Boolean,
    title: String,
    options: List<CCActionOption<T>>,
    value: T,
    onSelect: (T) -> Unit,
    onClose: () -> Unit,
    subtitle: String? = null,
) {
    if (!open) return
    val dark = LocalIsDark.current
    val glassMode = LocalGlassMode.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val modalBlur = LocalModalBlur.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val ink = if (dark) Color(0xFFF3F5F9) else Color(0xFF141720)
    val grey = if (dark) Color(0xFF8E95A5) else Color(0xFF646C7E)
    val card = GlassVisuals.sheetBackground(glassMode, dark)
    val primary = if (dark) Color(0xFF6C79FF) else Color(0xFF5560F5)
    val primarySoft = if (dark) Color(0x2E6C79FF) else Color(0x245560F5)
    val primaryBorder = if (dark) Color(0x406C79FF) else Color(0x405560F5)
    val refraction = GlassVisuals.drawsGlow(glassMode)
    val sheetShape = RoundedCornerShape(28.dp)

    val progress = remember { Animatable(if (reduced) 1f else 0f) }
    var closing by remember { mutableStateOf(false) }

    DisposableEffect(modalBlur) {
        modalBlur?.acquire()
        onDispose { modalBlur?.release() }
    }

    LaunchedEffect(reduced) {
        if (reduced) {
            progress.snapTo(1f)
        } else {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 260, easing = CCMotion.SpringEasing),
            )
        }
    }

    fun triggerClose(afterSelected: (() -> Unit)? = null) {
        if (closing) return
        closing = true
        if (reduced) {
            afterSelected?.invoke()
            onClose()
        } else {
            scope.launch {
                afterSelected?.invoke()
                progress.animateTo(0f, animationSpec = tween(durationMillis = 160))
                onClose()
            }
        }
    }

    Dialog(
        onDismissRequest = { triggerClose() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val p = progress.value
        val sheetOffsetPx = with(density) { (28.dp * (1f - p)).toPx() }
        val sheetScale = 0.98f + 0.02f * p

        Box(
            Modifier
                .fillMaxSize()
                .background(GlassVisuals.sheetScrim.copy(alpha = GlassVisuals.sheetScrim.alpha * p))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    haptics.light()
                    triggerClose()
                }
                .navigationBarsPadding(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(
                    modifier = Modifier.graphicsLayer {
                        alpha = p
                        translationY = sheetOffsetPx
                        scaleX = sheetScale
                        scaleY = sheetScale
                    },
                ) {
                    if (refraction && !reduced) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .blur(16.dp)
                                .clip(sheetShape)
                                .background(GlassVisuals.sheetBlurTint(dark)),
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 460.dp)
                            .shadow(
                                elevation = if (refraction) 24.dp else 12.dp,
                                shape = sheetShape,
                                ambientColor = if (dark) Color(0xB3000000) else Color(0x47181E38),
                                spotColor = if (dark) Color(0xB3000000) else Color(0x47181E38),
                            )
                            .clip(sheetShape)
                            .background(card)
                            .border(
                                1.dp,
                                if (dark) Color(0x1FFFFFFF) else Color(0x140F172A),
                                sheetShape,
                            )
                            // 消费内部点击，防止点击抽屉空白区域误关闭
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {}
                            .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 14.dp),
                    ) {
                        Box(
                            Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(bottom = 10.dp)
                                .size(width = 36.dp, height = 4.dp)
                                .clip(RoundedCornerShape(CCRadius.Full))
                                .background(Color(0x6194A3B8)),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 4.dp, end = 4.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(title, color = ink, fontSize = 16.5.sp, fontWeight = FontWeight.Bold)
                                if (!subtitle.isNullOrBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(subtitle, color = grey, fontSize = 12.5.sp, lineHeight = 17.sp)
                                }
                            }
                            CCGlassIconButton(
                                icon = CCIcons.Close,
                                contentDescription = "关闭",
                                onClick = { triggerClose() },
                            )
                        }
                        Column(
                            modifier = Modifier
                                .heightIn(max = 420.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            options.forEach { option ->
                                val active = option.value == value
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(if (active) primarySoft else Color.Transparent)
                                        .border(
                                            1.dp,
                                            if (active) primaryBorder else Color.Transparent,
                                            RoundedCornerShape(16.dp),
                                        )
                                        .clickablePressable {
                                            haptics.light()
                                            triggerClose { onSelect(option.value) }
                                        }
                                        .padding(horizontal = 14.dp, vertical = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = option.label,
                                            color = if (active) primary else ink,
                                            fontSize = 14.7.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        if (!option.description.isNullOrBlank()) {
                                            Spacer(Modifier.height(2.dp))
                                            Text(option.description, color = grey, fontSize = 12.sp, lineHeight = 16.sp)
                                        }
                                    }
                                    if (active) {
                                        Icon(
                                            imageVector = CCIcons.Check,
                                            contentDescription = null,
                                            tint = primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 底部悬浮液态玻璃主 CTA —— 统一委托 [CCGlassButton] (`FloatingCta` 变体)。
 */
@Composable
fun CCFloatingCta(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    pending: Boolean = false,
) {
    CCGlassButton(
        onClick = { onClick() },
        modifier = modifier,
        variant = CCGlassVariant.FloatingCta,
        enabled = enabled,
        block = true,
        icon = icon,
        text = label,
        pending = pending,
    )
}

/**
 * `.pf-ios-icon[data-tone]` 9 套渐变色调（`profile-system.css:304-335`）。
 */
enum class CCIosIconTone(val topHex: Long, val bottomHex: Long, val iconHex: Long) {
    Blue(0xFF3898FF, 0xFF007AFF, 0xFF007AFF),
    Green(0xFF3CD070, 0xFF28B956, 0xFF30B956),
    Amber(0xFFFFB340, 0xFFFF9500, 0xFFFF9500),
    Violet(0xFF8B7BFF, 0xFF5856D6, 0xFF5856D6),
    Teal(0xFF32D2C8, 0xFF00A89D, 0xFF00A89D),
    Sky(0xFF5AC8FA, 0xFF0EA5E9, 0xFF0EA5E9),
    Pink(0xFFFF5F87, 0xFFFF2D55, 0xFFFF2D55),
    Red(0xFFFF5A5F, 0xFFFF3B30, 0xFFFF3B30),
    Neutral(0xFF6B7280, 0xFF4B5563, 0xFF687082),
    ;

    fun iconTint(dark: Boolean): Color = when (this) {
        Neutral -> if (dark) Color(0xD1F3F4F8) else Color(0xD1151822)
        Red -> if (dark) Color(0xFFFF6B81) else Color(0xFFD9364E)
        else -> Color(iconHex)
    }
}

/** iOS 30×30 圆角 8dp 渐变方标（`profile-system.css:286-312`）。 */
@Composable
fun CCIosIconBadge(
    icon: ImageVector,
    tone: CCIosIconTone,
    modifier: Modifier = Modifier,
    iconModifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .size(30.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(tone.topHex), Color(tone.bottomHex))))
            .drawWithContent {
                drawContent()
                val stroke = 0.5.dp.toPx()
                drawLine(
                    color = Color(0x47FFFFFF),
                    start = Offset(2.dp.toPx(), stroke * 0.5f),
                    end = Offset(size.width - 2.dp.toPx(), stroke * 0.5f),
                    strokeWidth = stroke,
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = iconModifier.size(17.dp),
        )
    }
}

/**
 * 设置行（iOS Inset Grouped 风格）—— 对应 `profile-system.css:249-392` 的 `.pf-row`。
 */
@Composable
fun CCSettingRow(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    value: String? = null,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    tone: CCSettingTone = CCSettingTone.Neutral,
    dot: Boolean = false,
    badge: Boolean = false,
    syncing: Boolean = false,
    enabled: Boolean = true,
    iosTone: CCIosIconTone? = null,
    trailingIcon: ImageVector = CCIcons.Arrow,
    onClick: (() -> Unit)? = null,
) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val faint = if (dark) CCDarkColor.Faint else CCColor.Faint
    val danger = if (dark) Color(0xFFFF6B81) else Color(0xFFD9364E)
    val titleColor = if (tone == CCSettingTone.Red) danger else ink
    val interactive = onClick != null && enabled && !syncing
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressedBg by animateColorAsState(
        targetValue = if (pressed && interactive) {
            if (dark) Color(0x0FFFFFFF) else Color(0x0B0F172A)
        } else {
            Color.Transparent
        },
        animationSpec = tween(CCMotion.duration(140, reduced)),
        label = "pf-row-bg",
    )

    val syncSpinAngle = if (syncing && !reduced) {
        val transition = rememberInfiniteTransition(label = "row-sync")
        val deg by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing)),
            label = "row-sync-deg",
        )
        deg
    } else {
        0f
    }
    val shownIcon = if (syncing) CCIcons.Sync else icon
    val spinMod = if (syncing && !reduced) Modifier.graphicsLayer { rotationZ = syncSpinAngle } else Modifier

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .background(pressedBg)
            .then(
                if (interactive) {
                    Modifier
                        .pressScale(
                            interaction = interaction,
                            animate = true,
                            targetScale = 0.988f,
                            durationMs = 150,
                        )
                        .clickableNoRipple(
                            enabled = true,
                            interactionSource = interaction,
                        ) {
                            haptics.light()
                            onClick?.invoke()
                        }
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (shownIcon != null) {
            if (iosTone != null) {
                CCIosIconBadge(
                    icon = shownIcon,
                    tone = iosTone,
                    iconModifier = spinMod,
                )
                Spacer(Modifier.width(13.dp))
            } else {
                Box(modifier = Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = shownIcon,
                        contentDescription = null,
                        tint = iconTint ?: grey,
                        modifier = spinMod.size(19.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (enabled) titleColor else titleColor.copy(alpha = 0.45f),
                fontSize = 15.4.sp,
                fontWeight = FontWeight(580),
                lineHeight = 21.sp,
            )
            if (!description.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = description,
                    color = grey.copy(alpha = if (enabled) 1f else 0.5f),
                    fontSize = 12.8.sp,
                    lineHeight = 17.5.sp,
                )
            }
        }
        if (!value.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (dot) {
                    Box(
                        Modifier
                            .padding(end = 5.dp)
                            .size(6.dp)
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(if (dark) Color(0xFF4ADE80) else Color(0xFF16A34A)),
                    )
                }
                if (badge) {
                    Text(
                        text = value,
                        color = if (dark) CCDarkColor.Iris else CCColor.Iris,
                        fontSize = 11.8.sp,
                        fontWeight = FontWeight(650),
                        modifier = Modifier
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(if (dark) CCDarkColor.IrisTint else Color(0x1C5548D9))
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                    )
                } else {
                    Text(
                        text = value,
                        color = grey.copy(alpha = if (enabled) 1f else 0.5f),
                        fontSize = 12.8.sp,
                        maxLines = 2,
                    )
                }
            }
        }
        if (onClick != null) {
            Spacer(Modifier.width(5.dp))
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                tint = faint,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

/** 设置行语义色（`.pf-row[data-tone]`）。 */
enum class CCSettingTone { Neutral, Red }

/** 行间分隔线（`.pf-row + .pf-row::before`，0.5dp，起点随图标变化）。 */
@Composable
fun CCSettingDivider(
    hasIcon: Boolean = false,
    iosIcon: Boolean = false,
) {
    val dark = LocalIsDark.current
    val startPad = when {
        iosIcon -> 59.dp
        hasIcon -> 52.dp
        else -> 16.dp
    }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = startPad)
            .height(0.5.dp)
            .background(if (dark) Color(0x14FFFFFF) else Color(0x0F0F172A)),
    )
}

/** 分组标签（`.pf-group-label`：11.8sp/600 Grey，左右 16px）。 */
@Composable
fun CCSettingGroupLabel(text: String) {
    val dark = LocalIsDark.current
    Text(
        text = text,
        color = if (dark) CCDarkColor.Grey else CCColor.Grey,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp),
    )
}
