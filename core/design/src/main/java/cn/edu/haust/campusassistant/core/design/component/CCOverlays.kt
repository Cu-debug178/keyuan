package cn.edu.haust.campusassistant.core.design.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.GlassMode
import cn.edu.haust.campusassistant.core.design.theme.GlassOptics
import cn.edu.haust.campusassistant.core.design.theme.GlassVisuals
import cn.edu.haust.campusassistant.core.design.theme.LocalBackdropOrigin
import cn.edu.haust.campusassistant.core.design.theme.LocalGlassMode
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.theme.LocalModalBlur
import cn.edu.haust.campusassistant.core.design.theme.LocalReducedMotion
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCGlass
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import kotlinx.coroutines.launch

/**
 * 统一底部弹窗容器 —— 1:1 对齐参考端 `Modal.tsx` 与 `app.css:725-735, 1352-1353`。
 *
 * - 遮罩 `rgba(6, 10, 20, .48)` + 触发宿主背景实时模糊（`LocalModalBlur`）
 * - 移动端底部停靠：圆角 `26/26/20/20dp`、顶部右置玻璃关闭按钮
 * - 进场 `rise 300ms spring`（上浮 14dp + 缩放 0.985→1），退场 `sink 180ms`
 */
@Composable
fun CCModal(
    title: String? = null,
    subtitle: String? = null,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    maxHeightFraction: Float = 0.86f,
    showCloseButton: Boolean = true,
    headerExtra: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.(requestDismiss: () -> Unit) -> Unit,
) {
    val dark = LocalIsDark.current
    val glassMode = LocalGlassMode.current
    val refraction = glassMode == GlassMode.REFRACTION
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val modalBlur = LocalModalBlur.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val maxHeightDp = (LocalConfiguration.current.screenHeightDp * maxHeightFraction).dp
    val shape = RoundedCornerShape(
        topStart = 26.dp,
        topEnd = 26.dp,
        bottomStart = 20.dp,
        bottomEnd = 20.dp,
    )
    val cardBg = if (dark) CCDarkColor.Card else CCColor.Card
    val borderColor = if (dark) Color(0x14FFFFFF) else CCColor.Hairline
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val shadowColor = if (dark) Color(0xB3000000) else Color(0x4D000000)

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
                animationSpec = tween(durationMillis = 300, easing = CCMotion.SpringEasing),
            )
        }
    }

    fun triggerClose() {
        if (closing) return
        closing = true
        if (reduced) {
            onClose()
        } else {
            scope.launch {
                progress.animateTo(0f, animationSpec = tween(durationMillis = 180))
                onClose()
            }
        }
    }

    Dialog(
        onDismissRequest = ::triggerClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val p = progress.value
        val translateYPx = with(density) { (14.dp * (1f - p)).toPx() }
        val scale = 0.985f + 0.015f * p
        val backdropColor = Color(0x7A060A14).copy(alpha = 0.48f * p)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backdropColor)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    haptics.light()
                    triggerClose()
                }
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .widthIn(max = 440.dp)
                    .heightIn(max = maxHeightDp)
                    .graphicsLayer {
                        alpha = p
                        translationY = translateYPx
                        scaleX = scale
                        scaleY = scale
                    }
                    .shadow(
                        elevation = 24.dp,
                        shape = shape,
                        ambientColor = shadowColor,
                        spotColor = shadowColor,
                    )
                    .clip(shape)
                    // 原仓 GlassDialog/GlassCard：折射档使用玻璃 pane（tint=.6~.85），lite 档保留纯色卡。
                    .then(
                        if (refraction) Modifier.ccLiquidBackdrop(
                            shape = shape,
                            tint = cardBg,
                            blurRadius = CCGlass.BlurRadiusDp,
                            cornerRadius = 26.dp,
                            dark = dark,
                            refraction = true,
                            saturate = CCGlass.Saturate,
                            sourceWindowOrigin = LocalBackdropOrigin.current,
                            dispersion = GlassOptics.Dialog.dispersion,
                            bendCurve = GlassOptics.Dialog.bendCurve,
                            frostEdge = GlassOptics.Dialog.frostEdge,
                            frostMix = GlassOptics.Dialog.blurMix,
                        ) else Modifier.background(cardBg),
                    )
                    .ccGlassLighting(shape = shape, dark = dark, strength = 1f)
                    .border(1.dp, borderColor, shape)
                    // 消费内部点击，避免点在卡片空白处误触发外部遮罩关闭
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {}
                    .padding(horizontal = 20.dp, vertical = 20.dp),
            ) {
                if (title != null || showCloseButton || headerExtra != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            if (title != null) {
                                Text(
                                    text = title,
                                    color = ink,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = 25.sp,
                                )
                            }
                            if (!subtitle.isNullOrBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = subtitle,
                                    color = grey,
                                    fontSize = 12.5.sp,
                                    lineHeight = 17.sp,
                                )
                            }
                        }
                        headerExtra?.invoke()
                        if (showCloseButton) {
                            CCGlassIconButton(
                                icon = CCIcons.Close,
                                contentDescription = "关闭",
                                onClick = ::triggerClose,
                            )
                        }
                    }
                }
                content(::triggerClose)
            }
        }
    }
}

/**
 * 统一居中确认弹窗 —— 1:1 对齐参考端 `.pf-dialog-scrim` + `.pf-dialog`（`profile-system.css:1636-1684`）。
 *
 * - 遮罩 `pf-dialog-fade 180ms` + 宿主模糊
 * - 内容 `pf-dialog-pop 220ms spring`（`scale 0.94 + translateY 8dp -> 1, 0`）
 */
@Composable
fun CCDialog(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    dismissOnScrim: Boolean = true,
    contentPaddingHorizontal: Dp = 20.dp,
    contentPaddingTop: Dp = 22.dp,
    contentPaddingBottom: Dp = 18.dp,
    content: @Composable ColumnScope.(requestDismiss: () -> Unit) -> Unit,
) {
    val dark = LocalIsDark.current
    val glassMode = LocalGlassMode.current
    val refraction = glassMode == GlassMode.REFRACTION
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val modalBlur = LocalModalBlur.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val cardBg = if (dark) Color(0xFF16171B) else Color.White
    val divider = if (dark) Color(0x1AFFFFFF) else Color(0x140F172A)
    val shadowColor = Color(0x470A0E1C)
    val shape = RoundedCornerShape(24.dp)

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
                animationSpec = tween(durationMillis = 220, easing = CCMotion.SpringEasing),
            )
        }
    }

    fun triggerClose() {
        if (closing) return
        closing = true
        if (reduced) {
            onClose()
        } else {
            scope.launch {
                progress.animateTo(0f, animationSpec = tween(durationMillis = 150))
                onClose()
            }
        }
    }

    Dialog(
        onDismissRequest = ::triggerClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val p = progress.value
        val scale = 0.94f + 0.06f * p
        val translateYPx = with(density) { (8.dp * (1f - p)).toPx() }
        val scrimColor = Color(0xFF0A0E18).copy(alpha = 0.56f * p)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scrimColor)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = dismissOnScrim,
                ) {
                    haptics.light()
                    triggerClose()
                }
                .navigationBarsPadding()
                .imePadding()
                .padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .widthIn(max = 360.dp)
                    .graphicsLayer {
                        alpha = p
                        scaleX = scale
                        scaleY = scale
                        translationY = translateYPx
                    }
                    .shadow(
                        elevation = 22.dp,
                        shape = shape,
                        ambientColor = shadowColor,
                        spotColor = shadowColor,
                    )
                    .clip(shape)
                    // 原仓 glass-dialog.tsx:87-107：折射档 GlassCard 光学（tint .6, blur 10.25, frostMix .89）。
                    .then(
                        if (refraction) Modifier.ccLiquidBackdrop(
                            shape = shape,
                            tint = cardBg,
                            blurRadius = CCGlass.BlurRadiusDp,
                            cornerRadius = 24.dp,
                            dark = dark,
                            refraction = true,
                            saturate = CCGlass.Saturate,
                            sourceWindowOrigin = LocalBackdropOrigin.current,
                            dispersion = GlassOptics.Dialog.dispersion,
                            bendCurve = GlassOptics.Dialog.bendCurve,
                            frostEdge = GlassOptics.Dialog.frostEdge,
                            frostMix = GlassOptics.Dialog.blurMix,
                        ) else Modifier.background(cardBg),
                    )
                    .ccGlassLighting(shape = shape, dark = dark, strength = 1f)
                    .border(1.dp, divider, shape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {}
                    .padding(
                        start = contentPaddingHorizontal,
                        end = contentPaddingHorizontal,
                        top = contentPaddingTop,
                        bottom = contentPaddingBottom,
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                content(::triggerClose)
            }
        }
    }
}

/**
 * 全站悬浮轻提示胶囊 —— 1:1 对齐 `.toast`（`app.css:736, 1221, 1354`）。
 */
@Composable
fun CCToastHost(
    message: String?,
    modifier: Modifier = Modifier,
    bottomClearance: Dp = 90.dp,
) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val density = LocalDensity.current
    val visible = !message.isNullOrBlank()
    val slideOffsetPx = with(density) { 10.dp.toPx().toInt() }
    val bg = if (dark) Color(0xFFF3F5F9) else Color(0xFF141720)
    val fg = if (dark) Color(0xFF141720) else Color.White
    val shape = RoundedCornerShape(999.dp)

    Box(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = bottomClearance),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = if (reduced) {
                fadeIn(tween(0))
            } else {
                fadeIn(tween(240, easing = CCMotion.SpringEasing)) +
                    slideInVertically(tween(240, easing = CCMotion.SpringEasing)) { slideOffsetPx } +
                    scaleIn(tween(240, easing = CCMotion.SpringEasing), initialScale = 0.95f)
            },
            exit = if (reduced) {
                fadeOut(tween(0))
            } else {
                fadeOut(tween(160)) +
                    scaleOut(tween(160), targetScale = 0.96f)
            },
        ) {
            Box(
                modifier = Modifier
                    .shadow(
                        elevation = 10.dp,
                        shape = shape,
                        ambientColor = Color(0x3D000000),
                        spotColor = Color(0x3D000000),
                    )
                    .clip(shape)
                    .background(bg)
                    .padding(horizontal = 20.dp, vertical = 11.dp),
            ) {
                Text(
                    text = message.orEmpty(),
                    color = fg,
                    fontSize = 13.sp,
                    fontWeight = FontWeight(560),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
