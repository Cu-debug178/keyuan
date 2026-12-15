package cn.edu.haust.campusassistant.core.design.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCShadow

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
    val haptics = LocalHaptics.current
    val interaction = remember { MutableInteractionSource() }
    val offset by animateFloatAsState(
        targetValue = if (checked) 20f else 0f,
        animationSpec = tween(durationMillis = 240, easing = androidx.compose.animation.core.CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
        label = "switch-thumb",
    )
    val track = GlassVisuals.switchTrack(checked, dark)
    val glow = GlassVisuals.switchGlow(checked, dark)
    val highlight = GlassVisuals.switchInnerHighlight(checked)
    val shape = RoundedCornerShape(CCRadius.Full)

    Box(
        modifier = modifier
            .width(50.dp)
            .height(30.dp)
            .clip(shape)
            .background(track.copy(alpha = if (enabled) track.alpha else track.alpha * 0.42f))
            .then(
                if (glow != null && enabled) {
                    Modifier.shadow(
                        elevation = 4.dp,
                        shape = shape,
                        ambientColor = glow,
                        spotColor = glow,
                    )
                } else {
                    Modifier
                },
            )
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
        // `inset 0 1px 0 rgba(255,255,255,.24)`（仅选中态）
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
                .padding(start = offset.dp)
                .size(24.dp)
                .clip(RoundedCornerShape(CCRadius.Full))
                .background(Color.White)
                .shadow(
                    elevation = 2.dp,
                    shape = RoundedCornerShape(CCRadius.Full),
                    ambientColor = Color(0x47000000),
                    spotColor = Color(0x47000000),
                ),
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
    val haptics = LocalHaptics.current
    val ink = if (dark) Color(0xFFF3F5F9) else Color(0xFF141720)
    val grey = if (dark) Color(0xFF8E95A5) else Color(0xFF646C7E)
    val card = GlassVisuals.sheetBackground(glassMode, dark)
    val primary = if (dark) Color(0xFF6C79FF) else Color(0xFF5560F5)
    val primarySoft = if (dark) Color(0x2E6C79FF) else Color(0x245560F5)
    val primaryBorder = if (dark) Color(0x406C79FF) else Color(0x405560F5)
    val refraction = GlassVisuals.drawsGlow(glassMode)
    val sheetShape = RoundedCornerShape(28.dp)

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // 遮罩：rgba(0,0,0,.46) + blur(8px) 的近似（整屏薄雾）
        Box(
            Modifier
                .fillMaxSize()
                .background(GlassVisuals.sheetScrim)
                .clickableNoRipple(enabled = true) {
                    haptics.light()
                    onClose()
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box {
                    // 折射档：抽屉背后叠一层模糊光晕（sheet 的「液态折射」近似），lite 档不画
                    if (refraction) {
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
                            .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 14.dp),
                    ) {
                        Box(
                            Modifier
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
                            CCIconButton(
                                icon = CCIcons.Close,
                                contentDescription = "关闭",
                                onClick = onClose,
                                modifier = Modifier.size(34.dp),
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
                                            onSelect(option.value)
                                            onClose()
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
 * 底部悬浮液态玻璃主 CTA（对应参考端 `FloatingGlassCta` / `.ag-btn-floatingCta`，
 * `app-glass-kit.css:136-150`，DS-16）。
 *
 * ```
 * height 52px; border-radius 999px; font-size .95rem; font-weight 640;
 * background: var(--ag-cta-bg);
 *   light: linear-gradient(180deg, rgba(88,108,224,.88), rgba(66,84,196,.92))
 *   dark:  linear-gradient(180deg, rgba(72,92,146,.64), rgba(46,60,102,.72))
 * color: var(--ag-cta-text); border: 1px solid rgba(255,255,255,.22);
 * box-shadow: inset 0 1px 0 rgba(255,255,255,.34), 0 12px 32px rgba(15,23,42,.28);
 * backdrop-filter: blur(22px) saturate(175%)
 * ```
 *
 * Android 没有 backdrop-filter，用「半透明渐变 + 顶部 22dp blur 高光 + 内高光描边」
 * 近似 `blur(22px)` 的湿润质感；lite 档保留同色渐变但去掉模糊层。
 */
@Composable
fun CCFloatingCta(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    val dark = LocalIsDark.current
    val glassMode = LocalGlassMode.current
    val haptics = LocalHaptics.current
    val shape = RoundedCornerShape(CCRadius.Full)
    val refraction = GlassVisuals.ctaGlows(glassMode)
    val gradient = GlassVisuals.ctaGradient(dark)
    val textColor = GlassVisuals.ctaTextColor(dark)
    val shadowColor = if (dark) Color(0x73000000) else Color(0x47181E38)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .shadow(
                elevation = if (enabled) 12.dp else 0.dp,
                shape = shape,
                ambientColor = shadowColor,
                spotColor = shadowColor,
            )
            .clip(shape)
            .background(Brush.verticalGradient(gradient), alpha = if (enabled) 1f else 0.56f)
            .border(1.dp, GlassVisuals.ctaBorder, shape)
            .clickableNoRipple(enabled = enabled, onClick = {
                haptics.light()
                onClick()
            }),
        contentAlignment = Alignment.Center,
    ) {
        // `inset 0 1px 0 rgba(255,255,255,.34)` 顶部内高光（始终保留）
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(1.dp)
                .padding(horizontal = 14.dp)
                .background(GlassVisuals.ctaInnerHighlight),
        )
        // 折射档：顶部叠一层 blur 高光（近似 backdrop-filter: blur(22px) saturate(175%)）
        if (refraction) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(22.dp)
                    .padding(horizontal = 28.dp)
                    .blur(10.dp)
                    .background(Color(0x33FFFFFF), shape),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = textColor, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
            }
            Text(
                text = label,
                color = textColor.copy(alpha = if (enabled) 1f else 0.6f),
                fontSize = 15.2.sp,
                fontWeight = FontWeight(640),
            )
        }
    }
}

/**
 * 设置行（iOS Inset Grouped 风格）—— 对应 `profile-system.css:249-392` 的 `.pf-row`。
 *
 * ```
 * min-height 52px; padding 11px 16px; gap 13px;
 * 标题 15.4sp/580 Ink；描述与值 12.8sp Grey；chevron 14dp Faint；
 * 行间 0.5px 分隔线，带图标时从 52px 起。
 * ```
 *
 * @param iconTint  图标着色（对应 `.pf-icon[data-tone]`；null = 不画图标）
 * @param value    右侧尾随文字
 * @param dot      值前的在线小圆点（`.pf-online-dot`）
 * @param badge    值胶囊化（`.pf-pill-badge`）
 * @param syncing  显示旋转刷新图标并禁用点击
 */
@Composable
fun CCSettingRow(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    value: String? = null,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    iconTint: Color? = null,
    tone: CCSettingTone = CCSettingTone.Neutral,
    dot: Boolean = false,
    badge: Boolean = false,
    syncing: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val faint = if (dark) CCDarkColor.Faint else CCColor.Faint
    val danger = if (dark) Color(0xFFFF6B81) else Color(0xFFD9364E)
    val titleColor = if (tone == CCSettingTone.Red) danger else ink
    val interactive = onClick != null && enabled && !syncing

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .then(if (interactive) Modifier.clickablePressable(onClick = onClick!!) else Modifier)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(modifier = Modifier.width(30.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (syncing) CCIcons.Sync else icon,
                    contentDescription = null,
                    tint = iconTint ?: grey,
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(Modifier.width(9.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (enabled) titleColor else titleColor.copy(alpha = 0.45f),
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 21.sp,
            )
            if (!description.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = description,
                    color = grey.copy(alpha = if (enabled) 1f else 0.5f),
                    fontSize = 12.8.sp,
                    lineHeight = 17.sp,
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
                        fontWeight = FontWeight.SemiBold,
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
                imageVector = CCIcons.Arrow,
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
fun CCSettingDivider(hasIcon: Boolean = false) {
    val dark = LocalIsDark.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = if (hasIcon) 55.dp else 16.dp)
            .height(0.6.dp)
            .background(if (dark) Color(0x12FFFFFF) else Color(0x0F0F172A)),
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
