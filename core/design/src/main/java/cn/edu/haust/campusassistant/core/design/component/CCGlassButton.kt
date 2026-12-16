package cn.edu.haust.campusassistant.core.design.component

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.design.theme.GlassMode
import cn.edu.haust.campusassistant.core.design.theme.GlassPull
import cn.edu.haust.campusassistant.core.design.theme.GlassVisuals
import cn.edu.haust.campusassistant.core.design.theme.LocalBackdropOrigin
import cn.edu.haust.campusassistant.core.design.theme.LocalGlassMode
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.theme.LocalReducedMotion
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * 全站统一液态玻璃按钮 —— 1:1 移植参考端 `AppGlassKit.tsx:31-107` 的 `<AppGlassButton>`。
 *
 * 四态（对照参考 `glass-layer.tsx` + `engine.ts` PULL）：
 * - 静止：玻璃底色 + 圆边反光（`ccGlassLighting`）；
 * - 按下：spring(omega=16, zeta=0.6) 膨胀到 1.08×，触点处亮斑（`LIGHT` / `GLOW`）；
 * - 拖动：按住拖动时按 PULL 参数跟随、橡皮筋阻尼、沿拖动方向拉伸（图标圆钮不拉拽，见 `AppGlassKit.tsx:52`）；
 * - 松手：按 release 弹簧带一次轻微过冲回弹，亮斑淡出。
 *
 * `lite` 模式 / `LocalReducedMotion` 下退回纯按压缩放，不启动拉拽与亮斑帧循环。
 */
enum class CCGlassVariant { Primary, Secondary, Clear, Danger, Icon, FloatingCta }

enum class CCGlassSize { Sm, Md, Lg }

enum class CCIconPosition { Start, End }

/**
 * 拉拽状态（帧循环读写，位移/形变只在 graphicsLayer 绘制阶段读取，避免每帧触发重组）。
 */
@Stable
private class GlassPullState {
    var holding by mutableStateOf(false)
    var pulling by mutableStateOf(false)
    var downLocal by mutableStateOf(Offset.Zero)
    var nowLocal by mutableStateOf(Offset.Zero)
    var x by mutableFloatStateOf(0f)
    var y by mutableFloatStateOf(0f)
    var vx by mutableFloatStateOf(0f)
    var vy by mutableFloatStateOf(0f)
    var sx by mutableFloatStateOf(1f)
    var sy by mutableFloatStateOf(1f)
    var size by mutableStateOf(IntSize.Zero)
    /** px → dp：PULL 常量的 72px / reach 是 CSS px（约等于 dp），需把设备像素换算回 dp。 */
    var density by mutableFloatStateOf(1f)

    fun reset() {
        x = 0f
        y = 0f
        vx = 0f
        vy = 0f
        sx = 1f
        sy = 1f
        holding = false
        pulling = false
    }
}

@Composable
fun CCGlassButton(
    onClick: suspend () -> Unit,
    modifier: Modifier = Modifier,
    variant: CCGlassVariant = CCGlassVariant.Secondary,
    size: CCGlassSize = CCGlassSize.Md,
    enabled: Boolean = true,
    block: Boolean = false,
    icon: ImageVector? = null,
    iconContentDescription: String? = null,
    text: String? = null,
    pending: Boolean = false,
    iconPosition: CCIconPosition = CCIconPosition.Start,
    iconModifier: Modifier = Modifier,
) {
    val dark = LocalIsDark.current
    val glassMode = LocalGlassMode.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val isPending = pending || busy
    val active = enabled && !isPending
    val refraction = glassMode == GlassMode.REFRACTION
    val animateGlass = refraction && !reduced && active
    val pressed by interaction.collectIsPressedAsState()

    val effectiveVariant = if (text == null && icon != null && variant == CCGlassVariant.Secondary) {
        CCGlassVariant.Icon
    } else {
        variant
    }
    val isIcon = effectiveVariant == CCGlassVariant.Icon
    val isFloatingCta = effectiveVariant == CCGlassVariant.FloatingCta
    // 参考 AppGlassKit.tsx:52：`enablePull = pull ?? !isIcon`，图标圆钮不拉拽，其余玻璃按钮可凝胶拉拽。
    val enablePull = refraction && !reduced && active && !isIcon

    val pull = remember { GlassPullState() }
    val pressedOrHeld = animateGlass && (pressed || (enablePull && pull.holding))
    // 参考 SPRINGS.press = { omega: 16, zeta: 0.6 } → Compose stiffness = omega² = 256。
    val glassScale by animateFloatAsState(
        targetValue = if (pressedOrHeld) 1.08f else 1f,
        animationSpec = if (animateGlass) spring(dampingRatio = 0.6f, stiffness = 256f) else tween(0),
        label = "glass-button-press",
    )
    val glow = remember { Animatable(0f) }
    var pressStartedAt by remember { mutableLongStateOf(0L) }
    var pressPoint by remember { mutableStateOf(Offset.Unspecified) }
    // 参考 LIGHT：亮斑固定在按下落点，不跟随拖动。图标钮无 pointerInput 也由交互事件拿到落点。
    LaunchedEffect(interaction) {
        interaction.interactions.collect { event ->
            if (event is androidx.compose.foundation.interaction.PressInteraction.Press) {
                pressPoint = event.pressPosition
            }
        }
    }
    val showGlow = animateGlass && (pressed || (enablePull && pull.holding))
    LaunchedEffect(showGlow, animateGlass) {
        if (!animateGlass) {
            glow.snapTo(0f)
            pressStartedAt = 0L
            return@LaunchedEffect
        }
        if (showGlow) {
            if (pressStartedAt == 0L) pressStartedAt = SystemClock.uptimeMillis()
            glow.animateTo(1f, tween(105))
        } else {
            // 参考 GLOW.hold = 0.2s：短点也要亮够 200ms 再以约 420ms 淡出。
            if (pressStartedAt != 0L) {
                val held = SystemClock.uptimeMillis() - pressStartedAt
                val remain = (200L - held).coerceAtLeast(0L)
                if (remain > 0L) delay(remain)
                pressStartedAt = 0L
            }
            glow.animateTo(0f, tween(420))
        }
    }

    // 帧循环：按住跟手 → 松手回弹。只在 pulling 期间运行，静止时零开销。
    LaunchedEffect(pull.pulling, enablePull) {
        if (!enablePull) {
            pull.reset()
            return@LaunchedEffect
        }
        if (!pull.pulling) return@LaunchedEffect
        // 长按但未拖动时，仍需对按下造成的小幅位移做松手回弹：
        // 按下瞬间 holding=true 且 pulling=true 直到松手，所以进入本循环即已覆盖按住阶段。
        var last = withFrameNanos { it }
        while (pull.pulling) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            last = now
            val d = pull.density.coerceAtLeast(1f)
            val w = pull.size.width / d
            val h = pull.size.height / d
            val holding = pull.holding
            val raw = if (holding) {
                GlassPull.target(pull.downLocal / d, pull.nowLocal / d, w, h)
            } else {
                Offset.Zero
            }
            val limit = GlassPull.limitPx(w, h)
            val targetX = GlassPull.rubberBand(raw.x, limit)
            val targetY = GlassPull.rubberBand(raw.y, limit)
            val omega = if (holding) GlassPull.followOmega(w, h) else GlassPull.releaseOmega()
            val zeta = if (holding) 1f else GlassPull.releaseZeta()
            val (nx, nvx) = GlassPull.stepSpring(pull.x, pull.vx, targetX, omega, zeta, dt)
            val (ny, nvy) = GlassPull.stepSpring(pull.y, pull.vy, targetY, omega, zeta, dt)
            val (nsx, nsy) = GlassPull.stretch(nx, ny, nvx, nvy, w, h)
            pull.x = nx
            pull.vx = nvx
            pull.y = ny
            pull.vy = nvy
            pull.sx = nsx
            pull.sy = nsy
            if (!holding && GlassPull.settled(nx, nvx, 0f) && GlassPull.settled(ny, nvy, 0f)) {
                pull.reset()
            }
        }
    }
    // 启停拉拽时复位，避免残留位移/形变。
    LaunchedEffect(enablePull) {
        if (!enablePull) pull.reset()
    }

    val shape = RoundedCornerShape(9999.dp)

    val height = when {
        isIcon -> 40.dp
        isFloatingCta -> 52.dp
        else -> when (size) {
            CCGlassSize.Sm -> 34.dp
            CCGlassSize.Md -> 42.dp
            CCGlassSize.Lg -> 50.dp
        }
    }
    val hPad = when (size) {
        CCGlassSize.Sm -> 14.dp
        CCGlassSize.Md -> 18.dp
        CCGlassSize.Lg -> 22.dp
    }
    val fontSize = when {
        isFloatingCta -> 15.2.sp
        size == CCGlassSize.Sm -> 13.sp
        size == CCGlassSize.Md -> 14.sp
        else -> 15.sp
    }
    val iconSize = if (isIcon) 19.dp else 16.dp

    val textColor = when (effectiveVariant) {
        CCGlassVariant.Primary, CCGlassVariant.Danger -> Color.White
        CCGlassVariant.FloatingCta -> GlassVisuals.ctaTextColor(dark)
        CCGlassVariant.Clear, CCGlassVariant.Icon, CCGlassVariant.Secondary ->
            if (dark) Color(0xFFF3F5F9) else Color(0xFF141720)
    }
    val clearTint = if (refraction) {
        if (dark) Color(0xAD1E212A) else Color(0xB8FFFFFF)
    } else {
        if (dark) Color(0xEB1E212A) else Color(0xF5FFFFFF)
    }
    val backgroundBrush: Brush? = when (effectiveVariant) {
        CCGlassVariant.Primary -> {
            val c = if (dark) Color(0xFF6C79FF) else Color(0xFF5560F5)
            Brush.verticalGradient(listOf(c, c))
        }
        CCGlassVariant.Danger -> {
            val c = if (dark) Color(0xFFFF6269) else Color(0xFFE5484D)
            Brush.verticalGradient(listOf(c, c))
        }
        CCGlassVariant.FloatingCta ->
            Brush.verticalGradient(GlassVisuals.ctaGradient(dark))
        CCGlassVariant.Secondary -> {
            val c = if (dark) Color(0x14FFFFFF) else Color(0x2994A3B8)
            Brush.verticalGradient(listOf(c, c))
        }
        CCGlassVariant.Clear, CCGlassVariant.Icon -> null
    }
    val borderColor = when (effectiveVariant) {
        CCGlassVariant.Primary -> Color(0x29FFFFFF)
        CCGlassVariant.Danger -> Color(0x24FFFFFF)
        CCGlassVariant.FloatingCta -> GlassVisuals.ctaBorder
        CCGlassVariant.Secondary -> if (dark) Color(0x11FFFFFF) else Color(0x0E0F172A)
        CCGlassVariant.Clear, CCGlassVariant.Icon ->
            if (dark) Color(0x21FFFFFF) else Color(0x170F172A)
    }
    val isGlass = effectiveVariant == CCGlassVariant.Clear || isIcon
    val shadowColor = when (effectiveVariant) {
        CCGlassVariant.Primary, CCGlassVariant.Danger -> Color(0x385560F5)
        CCGlassVariant.FloatingCta -> if (dark) Color(0x73000000) else Color(0x47181E38)
        CCGlassVariant.Clear, CCGlassVariant.Icon -> if (dark) Color(0x73000000) else Color(0x14181E38)
        CCGlassVariant.Secondary -> Color.Transparent
    }
    val hasShadow = active && (
        effectiveVariant == CCGlassVariant.Primary ||
            effectiveVariant == CCGlassVariant.Danger ||
            isFloatingCta ||
            isGlass
        )
    val lightingStrength = when (effectiveVariant) {
        CCGlassVariant.Clear, CCGlassVariant.Icon -> 1f
        CCGlassVariant.FloatingCta -> 0.9f
        CCGlassVariant.Primary, CCGlassVariant.Danger -> 0.75f
        CCGlassVariant.Secondary -> 0.65f
    }

    val sizeModifier = when {
        isIcon -> Modifier.size(40.dp)
        block -> Modifier.fillMaxWidth().height(height)
        else -> Modifier.height(height)
    }

    val surfaceModifier = if (isGlass) {
        Modifier.ccLiquidBackdrop(
            shape = shape,
            tint = clearTint,
            blurRadius = 18.dp,
            cornerRadius = if (isIcon) 20.dp else 999.dp,
            dark = dark,
            refraction = refraction,
            saturate = 1.65f,
            sourceWindowOrigin = LocalBackdropOrigin.current,
        )
    } else {
        Modifier.background(backgroundBrush!!)
    }

    val baseModifier = modifier
        .then(sizeModifier)
        .graphicsLayer { alpha = if (active) 1f else 0.56f }
        .then(
            if (refraction) {
                Modifier.graphicsLayer {
                    scaleX = glassScale * pull.sx
                    scaleY = glassScale * pull.sy
                    translationX = pull.x * pull.density
                    translationY = pull.y * pull.density
                }
            } else {
                Modifier.pressScale(
                    interaction = interaction,
                    animate = active,
                    targetScale = 0.968f,
                    durationMs = 170,
                    easing = CCMotion.SpringEasing,
                )
            },
        )
        .then(
            if (hasShadow) {
                Modifier.shadow(
                    elevation = if (isFloatingCta) 12.dp else if (isGlass) 8.dp else 6.dp,
                    shape = shape,
                    ambientColor = shadowColor,
                    spotColor = shadowColor,
                )
            } else {
                Modifier
            },
        )
        .clip(shape)
        .then(surfaceModifier)
        .then(
            if (refraction) {
                Modifier.ccGlassLighting(
                    shape = shape,
                    dark = dark,
                    strength = lightingStrength,
                    pressPosition = { pressPoint },
                    pressAmount = { if (animateGlass) glow.value else 0f },
                )
            } else Modifier,
        )
        .border(1.dp, if (refraction && isGlass) Color.Transparent else borderColor, shape)
        .clickable(
            enabled = active,
            interactionSource = interaction,
            indication = null,
            role = Role.Button,
        ) {
            haptics.light()
            scope.launch {
                busy = true
                try {
                    onClick()
                } finally {
                    busy = false
                }
            }
        }
        // 位于 clickable 内侧：拖动超过 touchSlop 后消费事件，clickable 自动取消（点击与拖动互不误触发）；
        // 轻点不消费，交给 clickable 正常触发 onClick 与无障碍语义。
        .onSizeChanged { pull.size = it; pull.density = density.density }
        .pointerInput(enablePull) {
            if (!enablePull) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                pull.downLocal = down.position
                pull.nowLocal = down.position
                pull.holding = true
                pull.pulling = true
                var dragging = false
                val slop = viewConfiguration.touchSlop
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            if (dragging) change.consume()
                            break
                        }
                        pull.nowLocal = change.position
                        if (!dragging) {
                            val dx = change.position.x - down.position.x
                            val dy = change.position.y - down.position.y
                            if (dx * dx + dy * dy > slop * slop) dragging = true
                        }
                        if (dragging) change.consume()
                    }
                } finally {
                    pull.holding = false
                }
            }
        }
        .padding(horizontal = if (isIcon) 0.dp else hPad)

    Box(
        modifier = baseModifier,
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null && iconPosition == CCIconPosition.Start) {
                Icon(
                    imageVector = icon,
                    contentDescription = iconContentDescription,
                    tint = textColor,
                    modifier = iconModifier.size(iconSize),
                )
                if (text != null) Spacer(Modifier.width(7.dp))
            }
            if (text != null) {
                Text(
                    text = text,
                    color = textColor,
                    fontSize = fontSize,
                    fontWeight = FontWeight(if (isFloatingCta) 640 else 600),
                    maxLines = 1,
                )
            }
            if (icon != null && iconPosition == CCIconPosition.End) {
                if (text != null) Spacer(Modifier.width(7.dp))
                Icon(
                    imageVector = icon,
                    contentDescription = iconContentDescription,
                    tint = textColor,
                    modifier = iconModifier.size(iconSize),
                )
            }
        }
    }
}

/** 40dp 玻璃圆形图标钮 —— `AppHeader` 返回 / 刷新 / 动作统一用它（DS-08）。 */
@Composable
fun CCGlassIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    iconModifier: Modifier = Modifier,
) {
    CCGlassButton(
        onClick = { onClick() },
        modifier = modifier,
        variant = CCGlassVariant.Icon,
        enabled = enabled,
        icon = icon,
        iconContentDescription = contentDescription,
        iconModifier = iconModifier,
    )
}
