package cn.edu.haust.campusassistant.ui.screen

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import cn.edu.haust.campusassistant.BuildConfig
import cn.edu.haust.campusassistant.core.datastore.UserPreferences
import cn.edu.haust.campusassistant.core.design.component.CCGlassButton
import cn.edu.haust.campusassistant.core.design.component.CCGlassSize
import cn.edu.haust.campusassistant.core.design.component.CCGlassVariant
import cn.edu.haust.campusassistant.core.design.component.CCModal
import cn.edu.haust.campusassistant.core.design.component.CCSwitch
import cn.edu.haust.campusassistant.core.design.component.clickableNoRipple
import cn.edu.haust.campusassistant.core.design.component.clickablePressable
import cn.edu.haust.campusassistant.core.design.component.pressScale
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.theme.LocalReducedMotion
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import java.io.File
import java.util.Locale

private fun formatUpdateBytes(bytes: Long): String {
    if (bytes <= 0L) return ""
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    return String.format(Locale.US, "%.1f MB", kb / 1024.0)
}

private fun openUnknownSourcesSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        Uri.parse("package:${context.packageName}"),
    ).apply {
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

/** 更新概览、版本说明、更新偏好和历史日志（1:1 对齐 ImmersiveUpdateView.tsx）。 */
@Composable
fun UpdateScreen(
    onBack: () -> Unit,
    onToast: (String) -> Unit = {},
) {
    val app = campus()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val prefs by app.prefs.preferences.collectAsState(initial = UserPreferences())
    val settings = prefs.updateSettings

    var step by remember { mutableStateOf("overview") }
    var stepDir by remember { mutableIntStateOf(1) }
    var menuOpen by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var phase by remember { mutableStateOf("idle") } // idle | downloading | needs_permission | error
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    var savedApk by remember { mutableStateOf<File?>(null) }
    var downloadTotal by remember { mutableLongStateOf(0L) }
    var downloadBytes by remember { mutableLongStateOf(0L) }
    var speedBytesPerSec by remember { mutableLongStateOf(0L) }
    var statusHint by remember { mutableStateOf("") }
    var errMsg by remember { mutableStateOf("") }
    var available by remember(settings.includeBeta) { mutableStateOf<RemoteRelease?>(null) }
    var history by remember(settings.includeBeta) { mutableStateOf(BUNDLED_CHANGELOG) }
    var historyLoading by remember(settings.includeBeta) { mutableStateOf(false) }
    var historyFromCloud by remember(settings.includeBeta) { mutableStateOf(false) }
    var notesExpanded by remember { mutableStateOf(true) }

    fun openExternal(url: String) {
        cn.edu.haust.campusassistant.util.ExternalLinks.open(context, url)
    }

    fun goStep(target: String, dir: Int) {
        menuOpen = false
        haptics.light()
        stepDir = dir
        step = target
    }

    fun runCheck(silent: Boolean) {
        if (checking) return
        if (!silent) {
            checking = true
            statusHint = ""
            errMsg = ""
        }
        scope.launch {
            try {
                val manifest = app.updates.check(settings.includeBeta)
                val best = manifest.best?.takeUnless { it.versionName == settings.ignoredVersion }
                if (best != null) {
                    available = best
                    if (!silent) statusHint = "发现新版本 v${best.versionName}"
                } else {
                    available = null
                    if (!silent) {
                        statusHint = "当前 v${BuildConfig.VERSION_NAME} 已是最新版本"
                    }
                }
                if (manifest.changelog.isNotEmpty()) {
                    history = manifest.changelog
                    historyFromCloud = true
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (!silent) {
                    statusHint = failure.message ?: "检查更新失败，请检查网络后重试"
                }
            } finally {
                if (!silent) checking = false
            }
        }
    }

    val lastManifest by app.updates.manifest.collectAsState()
    LaunchedEffect(lastManifest, settings.includeBeta, settings.ignoredVersion) {
        val manifest = lastManifest?.takeIf { it.includeBeta == settings.includeBeta } ?: return@LaunchedEffect
        available = manifest.best?.takeUnless { it.versionName == settings.ignoredVersion }
        if (manifest.changelog.isNotEmpty()) {
            history = manifest.changelog
            historyFromCloud = true
        }
    }

    LaunchedEffect(step, settings.includeBeta) {
        if (step == "history" && !historyFromCloud && !historyLoading) {
            historyLoading = true
            try {
                val manifest = app.updates.check(settings.includeBeta)
                if (manifest.changelog.isNotEmpty()) {
                    history = manifest.changelog
                    historyFromCloud = true
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
            } finally {
                historyLoading = false
            }
        }
    }

    BackHandler {
        when {
            menuOpen -> menuOpen = false
            step != "overview" -> goStep("overview", -1)
            else -> onBack()
        }
    }

    fun startDownload(release: RemoteRelease) {
        if (phase == "downloading") return
        haptics.medium()
        errMsg = ""
        downloadBytes = 0L
        downloadTotal = release.size
        speedBytesPerSec = 0L
        phase = "downloading"
        downloadJob = scope.launch {
            var lastAt = System.currentTimeMillis()
            var lastBytes = 0L
            try {
                val apk = savedApk?.takeIf { it.name == release.sha256.trim().lowercase() + ".apk" } ?: app.updates.download(release) { received, total ->
                    val now = System.currentTimeMillis()
                    val dt = (now - lastAt).coerceAtLeast(1L)
                    val rate = if (dt >= 350L || (total > 0L && received >= total)) {
                        val computed = ((received - lastBytes).coerceAtLeast(0L) * 1000L) / dt
                        lastAt = now
                        lastBytes = received
                        computed
                    } else null
                    scope.launch(Dispatchers.Main.immediate) {
                        downloadBytes = received
                        if (total > 0L) downloadTotal = total
                        if (rate != null) speedBytesPerSec = rate
                    }
                }.also { savedApk = it }
                val installed = app.updates.install(context, apk, release)
                if (installed) {
                    phase = "idle"
                    statusHint = "已打开系统安装器"
                } else {
                    phase = "needs_permission"
                    statusHint = "允许此应用安装后，返回点击「我已开启，继续安装」"
                }
            } catch (cancelled: CancellationException) {
                phase = "idle"
                downloadBytes = 0L
                speedBytesPerSec = 0L
                throw cancelled
            } catch (failure: Exception) {
                savedApk = null
                downloadBytes = 0L
                speedBytesPerSec = 0L
                errMsg = failure.message ?: "下载失败，请稍后重试"
                phase = "error"
            } finally {
                downloadJob = null
            }
        }
    }

    fun cancelDownload() {
        haptics.light()
        downloadJob?.cancel()
        downloadJob = null
        phase = "idle"
        downloadBytes = 0L
        speedBytesPerSec = 0L
    }

    fun retryInstall(release: RemoteRelease) {
        val apk = savedApk ?: return
        scope.launch {
            try {
                val ok = app.updates.install(context, apk, release, promptForPermission = false)
                if (ok) {
                    phase = "idle"
                    statusHint = "已打开系统安装器"
                } else {
                    onToast("仍未允许安装未知应用，请先在系统设置中开启权限")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                errMsg = failure.message ?: "调起安装失败"
                phase = "error"
            }
        }
    }

    val topTitle = when (step) {
        "notes" -> "更新说明"
        "settings" -> "自动更新设置"
        "history" -> "历史发布日志"
        else -> "软件更新"
    }
    val hasUpdate = available != null
    val displayVersion = available?.versionName ?: BuildConfig.VERSION_NAME
    val downloading = phase == "downloading"
    val pct = if (downloadTotal > 0L) ((downloadBytes * 100) / downloadTotal).toInt().coerceIn(0, 100) else 0

    // 背景球 & 图标舞台无限动效（遵守 Reduced Motion）
    val infinite = rememberInfiniteTransition(label = "updAmbient")
    val orbADelta by infinite.animateFloat(
        initialValue = -14f,
        targetValue = 14f,
        animationSpec = infiniteRepeatable(tween(10000, easing = EaseInOutSine), RepeatMode.Reverse),
        label = "orbA",
    )
    val orbBDelta by infinite.animateFloat(
        initialValue = 14f,
        targetValue = -14f,
        animationSpec = infiniteRepeatable(tween(12000, easing = EaseInOutSine), RepeatMode.Reverse),
        label = "orbB",
    )
    val ringScaleOuter by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(tween(4200, easing = EaseInOutSine), RepeatMode.Reverse),
        label = "ringOuter",
    )
    val ringAlphaOuter by infinite.animateFloat(
        initialValue = 0.72f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4200, easing = EaseInOutSine), RepeatMode.Reverse),
        label = "ringOuterA",
    )
    val ringScaleInner by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(tween(4200, easing = EaseInOutSine), RepeatMode.Reverse, StartOffset(600)),
        label = "ringInner",
    )
    val iconFloatY by infinite.animateFloat(
        initialValue = 0f,
        targetValue = -7f,
        animationSpec = infiniteRepeatable(tween(3800, easing = EaseInOutSine), RepeatMode.Reverse),
        label = "iconFloat",
    )
    val iconFloatScale by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1.025f,
        animationSpec = infiniteRepeatable(tween(3800, easing = EaseInOutSine), RepeatMode.Reverse),
        label = "iconFloatScale",
    )
    val iconPulseScale by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(1400, easing = EaseInOutSine), RepeatMode.Reverse),
        label = "iconPulse",
    )
    val radarWave1 by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = CCMotion.SpringEasing), RepeatMode.Restart),
        label = "radar1",
    )
    val radarWave2 by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = CCMotion.SpringEasing), RepeatMode.Restart, StartOffset(900)),
        label = "radar2",
    )

    @Composable
    fun PrimaryActionSlot() {
        when (phase) {
            "downloading" -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xAD14162E))
                        .border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(20.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "正在下载并校验安装包…",
                            color = Color(0xD1FFFFFF),
                            fontSize = 12.5.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = if (downloadTotal > 0L) "$pct%" else "下载中",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(Color(0x29FFFFFF)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(fraction = if (downloadTotal > 0L) (pct.coerceAtLeast(5) / 100f) else 0.16f)
                                .clip(RoundedCornerShape(CCRadius.Full))
                                .background(Brush.horizontalGradient(listOf(Color(0xFF9DB8FF), Color.White))),
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val sizeText = if (downloadTotal > 0L) {
                            "${formatUpdateBytes(downloadBytes)} / ${formatUpdateBytes(downloadTotal)}"
                        } else {
                            "正在连接云端镜像…"
                        }
                        val speedSuffix = if (speedBytesPerSec > 0L) " · ${formatUpdateBytes(speedBytesPerSec)}/s" else ""
                        Text(
                            text = sizeText + speedSuffix,
                            color = Color(0xBDFFFFFF),
                            fontSize = 12.sp,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "取消",
                            color = Color(0xFFFFB4C0),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(CCRadius.Full))
                                .clickableNoRipple { cancelDownload() }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            "needs_permission" -> {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    WhitePillCta(
                        text = "去开启安装权限",
                        enabled = true,
                        onClick = {
                            haptics.light()
                            openUnknownSourcesSettings(context)
                        },
                    )
                    GlassPillCta(
                        text = "我已开启，继续安装",
                        onClick = {
                            haptics.light()
                            available?.let { retryInstall(it) }
                        },
                    )
                }
            }
            else -> {
                val rel = available
                val label = when {
                    rel != null && phase == "error" -> "重新下载并安装"
                    rel != null && savedApk != null -> "安装已下载更新"
                    rel != null -> "下载并安装"
                    checking -> "正在检查云端版本…"
                    else -> "立即检查更新"
                }
                WhitePillCta(
                    text = label,
                    enabled = !checking,
                    onClick = {
                        if (rel == null) {
                            haptics.light()
                            runCheck(silent = false)
                        } else {
                            startDownload(rel)
                        }
                    },
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0D102B)),
    ) {
        // 168deg 背景渐变与 3 个漂浮玻璃球
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            drawRect(
                brush = Brush.linearGradient(
                    colorStops = arrayOf(
                        0.00f to Color(0xFF0B0E29),
                        0.46f to Color(0xFF1D1E56),
                        0.74f to Color(0xFF2A246D),
                        1.00f to Color(0xFF101438),
                    ),
                    start = Offset(w * 0.1f, 0f),
                    end = Offset(w * 0.9f, h),
                ),
            )
            val aShift = if (reduced) 0f else orbADelta.dp.toPx()
            val bShift = if (reduced) 0f else orbBDelta.dp.toPx()
            // Orb 3：顶部静态紫光
            val orb3R = 130.dp.toPx()
            val orb3Center = Offset(w * 0.16f + orb3R, -70.dp.toPx() + orb3R)
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to Color(0x577262E8),
                        0.7f to Color.Transparent,
                        1f to Color.Transparent,
                    ),
                    center = orb3Center,
                    radius = orb3R,
                ),
                radius = orb3R,
                center = orb3Center,
            )
            // Orb 1：右中悬浮玻璃球（10s）
            val orb1R = 220.dp.toPx()
            val orb1Center = Offset(w + 130.dp.toPx() - orb1R, h * 0.26f + orb1R + aShift)
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.00f to Color(0x9ED7E4FF),
                        0.42f to Color(0x618278F5),
                        0.76f to Color(0x0A2C2982),
                        1.00f to Color.Transparent,
                    ),
                    center = Offset(orb1Center.x - orb1R * 0.36f, orb1Center.y - orb1R * 0.36f),
                    radius = orb1R * 1.18f,
                ),
                radius = orb1R,
                center = orb1Center,
            )
            drawCircle(
                color = Color(0x28FFFFFF),
                radius = orb1R - 1.dp.toPx(),
                center = orb1Center,
                style = Stroke(width = 1.dp.toPx()),
            )
            // Orb 2：左下悬浮玻璃球（12s）
            val orb2R = 190.dp.toPx()
            val orb2Center = Offset(-140.dp.toPx() + orb2R, h * 0.94f - orb2R + bShift)
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.00f to Color(0x8F9AD2FF),
                        0.48f to Color(0x525C7CE8),
                        0.76f to Color(0x0A1E2678),
                        1.00f to Color.Transparent,
                    ),
                    center = Offset(orb2Center.x + orb2R * 0.28f, orb2Center.y - orb2R * 0.38f),
                    radius = orb2R * 1.18f,
                ),
                radius = orb2R,
                center = orb2Center,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .navigationBarsPadding(),
        ) {
            // ── 顶栏（`.pf-upd-topbar` + 右上角 ⋮ 磨砂菜单）──────────
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val backInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .pressScale(backInteraction, targetScale = 0.9f, durationMs = 200)
                            .clip(CircleShape)
                            .background(Color(0x1FFFFFFF))
                            .border(1.dp, Color(0x29FFFFFF), CircleShape)
                            .clickableNoRipple(interactionSource = backInteraction) {
                                haptics.light()
                                if (step != "overview") goStep("overview", -1) else onBack()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(CCIcons.Left, contentDescription = "返回", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    AnimatedContent(
                        targetState = topTitle,
                        transitionSpec = {
                            val d = CCMotion.duration(200, reduced)
                            (fadeIn(tween(d)) + slideInVertically(tween(d, easing = CCMotion.SpringEasing)) { 8 })
                                .togetherWith(fadeOut(tween(CCMotion.duration(120, reduced))))
                        },
                        modifier = Modifier.weight(1f),
                        label = "updTopTitle",
                    ) { titleText ->
                        Text(
                            text = titleText,
                            color = Color(0xFFF6F7FB),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    val menuInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .pressScale(menuInteraction, targetScale = 0.9f, durationMs = 200)
                            .clip(CircleShape)
                            .background(Color(0x1FFFFFFF))
                            .border(1.dp, Color(0x29FFFFFF), CircleShape)
                            .clickableNoRipple(interactionSource = menuInteraction) {
                                haptics.light()
                                menuOpen = !menuOpen
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(3.5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            repeat(3) {
                                Box(Modifier.size(3.5.dp).clip(CircleShape).background(Color.White))
                            }
                        }
                    }
                }
            }

            // ── 阶段内容区（方向性过渡）─────────────────────────────────
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val forward = stepDir >= 0
                    val enterMs = CCMotion.duration(if (forward) 300 else 260, reduced)
                    val exitMs = CCMotion.duration(180, reduced)
                    val inTrans = fadeIn(tween(enterMs, easing = CCMotion.SpringEasing)) +
                        slideInHorizontally(tween(enterMs, easing = CCMotion.SpringEasing)) { w ->
                            if (reduced) 0 else if (forward) (w * 0.14f).toInt() else -(w * 0.12f).toInt()
                        }
                    val outTrans = fadeOut(tween(exitMs)) +
                        slideOutHorizontally(tween(exitMs)) { w ->
                            if (reduced) 0 else if (forward) -(w * 0.08f).toInt() else (w * 0.08f).toInt()
                        }
                    inTrans.togetherWith(outTrans)
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 6.dp, bottom = 18.dp),
                label = "updStage",
            ) { currentStep ->
                when (currentStep) {
                    "overview" -> {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = maxHeight)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.SpaceBetween,
                            ) {
                            // 品牌与雷达舞台
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier.size(136.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    // 外层呼吸环
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer {
                                                val s = if (reduced) 1f else ringScaleOuter
                                                scaleX = s
                                                scaleY = s
                                                alpha = if (reduced) 0.85f else ringAlphaOuter
                                            }
                                            .clip(CircleShape)
                                            .background(
                                                Brush.radialGradient(
                                                    listOf(Color(0x388B80FF), Color(0x0A8B80FF), Color.Transparent),
                                                ),
                                            )
                                            .border(1.dp, Color(0x24FFFFFF), CircleShape),
                                    )
                                    // 内层呼吸环
                                    Box(
                                        modifier = Modifier
                                            .size(104.dp)
                                            .graphicsLayer {
                                                val s = if (reduced) 1f else ringScaleInner
                                                scaleX = s
                                                scaleY = s
                                                alpha = if (reduced) 0.85f else ringAlphaOuter
                                            }
                                            .clip(CircleShape)
                                            .background(Brush.radialGradient(listOf(Color(0x1FFFFFFF), Color.Transparent)))
                                            .border(1.dp, Color(0x38FFFFFF), CircleShape),
                                    )
                                    // 检查更新时的双路雷达波
                                    if (checking && !reduced) {
                                        listOf(radarWave1, radarWave2).forEach { wave ->
                                            val s = 0.88f + (1.75f - 0.88f) * wave
                                            val a = (0.85f * (1f - wave)).coerceIn(0f, 1f)
                                            Box(
                                                modifier = Modifier
                                                    .size(100.dp)
                                                    .graphicsLayer {
                                                        scaleX = s
                                                        scaleY = s
                                                        alpha = a
                                                    }
                                                    .border(1.5.dp, Color(0xB8B6C6FF), CircleShape),
                                            )
                                        }
                                    }
                                    // 浮动/脉冲图标
                                    Box(
                                        modifier = Modifier.graphicsLayer {
                                            if (!reduced) {
                                                if (checking) {
                                                    scaleX = iconPulseScale
                                                    scaleY = iconPulseScale
                                                } else {
                                                    translationY = iconFloatY.dp.toPx()
                                                    scaleX = iconFloatScale
                                                    scaleY = iconFloatScale
                                                }
                                            }
                                        },
                                    ) {
                                        KexiaomiaoAppIcon(
                                            size = AppLogoSpec.UpdateSize,
                                            radius = AppLogoSpec.UpdateRadius,
                                            shadowElevation = AppLogoSpec.UpdateShadowElevation,
                                            shadowColor = AppLogoSpec.UpdateShadowColor,
                                            ringColor = AppLogoSpec.UpdateRing,
                                            ringWidth = AppLogoSpec.UpdateRingWidth,
                                            contentDescription = null,
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = displayVersion,
                                    color = Color(0xD9FFFFFF),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                )
                                Text("科小喵", color = Color(0xFFF6F7FB), fontSize = 32.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (hasUpdate) {
                                        val rel = available!!
                                        val ch = if (rel.channel == "beta") "Beta 测试版" else "正式版"
                                        val sz = formatUpdateBytes(rel.size)
                                        if (sz.isNotEmpty()) "$ch · $sz" else ch
                                    } else {
                                        "当前 v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
                                    },
                                    color = Color(0xB8FFFFFF),
                                    fontSize = 13.sp,
                                )
                            }

                            Spacer(Modifier.height(18.dp))

                            // 底部磨砂状态卡 + 操作按钮组
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(26.dp))
                                        .background(Color(0x8F161830))
                                        .border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(26.dp))
                                        .padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = if (hasUpdate) "发现新版本" else if (checking) "正在检查云端版本…" else "已是最新版本",
                                            color = Color(0xFFF6F7FB),
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        if (!hasUpdate && !checking && statusHint.isNotEmpty()) {
                                            val isWarn = Regex("失败|异常|超时|无法|检查网络").containsMatchIn(statusHint)
                                            Row(
                                                modifier = Modifier
                                                    .padding(top = 2.dp)
                                                    .clip(RoundedCornerShape(CCRadius.Full))
                                                    .background(if (isWarn) Color(0x29FBBF24) else Color(0x2934D399))
                                                    .border(
                                                        1.dp,
                                                        if (isWarn) Color(0x57FBBF24) else Color(0x5734D399),
                                                        RoundedCornerShape(CCRadius.Full),
                                                    )
                                                    .padding(horizontal = 11.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Icon(
                                                    imageVector = if (isWarn) CCIcons.Warning else CCIcons.Check,
                                                    contentDescription = null,
                                                    tint = if (isWarn) Color(0xFFFDE68A) else Color(0xFF86EFAC),
                                                    modifier = Modifier.size(14.dp),
                                                )
                                                Text(
                                                    text = statusHint,
                                                    color = if (isWarn) Color(0xFFFDE68A) else Color(0xFF86EFAC),
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                            }
                                        } else {
                                            Text(
                                                text = when {
                                                    hasUpdate -> "v${available!!.versionName}"
                                                    checking -> "正在连接云端发布清单…"
                                                    else -> "当前版本 v${BuildConfig.VERSION_NAME}"
                                                },
                                                color = Color(0xBDFFFFFF),
                                                fontSize = 13.5.sp,
                                                style = TextStyle(fontFeatureSettings = "tnum"),
                                            )
                                        }
                                    }
                                    GlassPillCta(
                                        text = if (hasUpdate) "查看更新说明" else "更新通道：${if (settings.includeBeta) "正式版 + Beta" else "仅正式版"}",
                                        onClick = { goStep(if (hasUpdate) "notes" else "settings", 1) },
                                    )
                                }

                                if (errMsg.isNotEmpty()) {
                                    UpdateErrorBanner(errMsg)
                                }

                                PrimaryActionSlot()

                                if (hasUpdate && phase == "idle") {
                                    Text(
                                        "忽略此版本提醒",
                                        color = Color(0xADFFFFFF),
                                        fontSize = 13.sp,
                                        modifier = Modifier
                                            .align(Alignment.CenterHorizontally)
                                            .clickableNoRipple {
                                                haptics.light()
                                                scope.launch {
                                                    app.prefs.setUpdateSettings(
                                                        settings.copy(ignoredVersion = available!!.versionName),
                                                    )
                                                    onToast("已忽略 v${available!!.versionName} 的提醒")
                                                    onBack()
                                                }
                                            }
                                            .padding(horizontal = 14.dp, vertical = 6.dp),
                                    )
                                }
                            }
                            }
                        }
                    }

                    "notes" -> {
                        val arrowRotation by animateFloatAsState(
                            targetValue = if (notesExpanded) 90f else -90f,
                            animationSpec = tween(CCMotion.duration(260, reduced), easing = CCMotion.SpringEasing),
                            label = "notesArrowRot",
                        )
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(26.dp))
                                    .background(Color(0x9E14162E))
                                    .border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(26.dp))
                                    .verticalScroll(rememberScrollState())
                                    .padding(20.dp),
                            ) {
                                Text("软件版本", color = Color(0xFFF6F7FB), fontSize = 16.5.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "v$displayVersion",
                                    color = Color(0xC7FFFFFF),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                )
                                Spacer(Modifier.height(16.dp))
                                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x1FFFFFFF)))
                                Spacer(Modifier.height(16.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickableNoRipple {
                                            haptics.light()
                                            notesExpanded = !notesExpanded
                                        },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "更新说明",
                                        color = Color.White,
                                        fontSize = 16.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(Color(0x1FFFFFFF))
                                            .rotate(arrowRotation),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(CCIcons.Left, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    }
                                }
                                AnimatedVisibility(
                                    visible = notesExpanded,
                                    enter = expandVertically(tween(CCMotion.duration(280, reduced), easing = CCMotion.SpringEasing)) +
                                        fadeIn(tween(CCMotion.duration(220, reduced))),
                                    exit = shrinkVertically(tween(CCMotion.duration(220, reduced))) +
                                        fadeOut(tween(CCMotion.duration(160, reduced))),
                                ) {
                                    val lines = (available?.notes ?: "包含体验优化、性能提升与已知问题修复")
                                        .split('\n')
                                        .map { it.trim().removePrefix("- ").removePrefix("* ").removePrefix("• ") }
                                        .filter { it.isNotBlank() }
                                    Column(
                                        modifier = Modifier.padding(top = 14.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        lines.forEach { line ->
                                            Text(
                                                "• $line",
                                                color = Color(0xE0F4F5FC),
                                                fontSize = 14.sp,
                                                lineHeight = 22.sp,
                                            )
                                        }
                                    }
                                }
                            }
                            if (errMsg.isNotEmpty()) {
                                UpdateErrorBanner(errMsg)
                            }
                            PrimaryActionSlot()
                        }
                    }

                    "settings" -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(26.dp))
                                    .background(Color(0x9E14162E))
                                    .border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(26.dp))
                                    .padding(20.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text("自动检查更新", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
                                        Text("每次打开应用时静默检查云端新版本并弹窗提醒", color = Color(0xB3FFFFFF), fontSize = 12.5.sp)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    CCSwitch(
                                        checked = settings.autoCheck,
                                        onChange = { next ->
                                            haptics.light()
                                            scope.launch { app.prefs.setUpdateSettings(settings.copy(autoCheck = next)) }
                                        },
                                        label = "自动检查更新",
                                    )
                                }
                                Spacer(Modifier.height(16.dp))
                                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x1FFFFFFF)))
                                Spacer(Modifier.height(16.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text("接收 Beta 版更新", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
                                        Text("抢先体验新功能；同版本正式版发布后也会自动提示", color = Color(0xB3FFFFFF), fontSize = 12.5.sp)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    CCSwitch(
                                        checked = settings.includeBeta,
                                        onChange = { next ->
                                            haptics.light()
                                            scope.launch {
                                                app.updates.setChannel(next)
                                                savedApk = null
                                                phase = "idle"
                                                statusHint = ""
                                                try {
                                                    app.updates.check(next)
                                                } catch (cancelled: CancellationException) {
                                                    throw cancelled
                                                } catch (failure: Exception) {
                                                    onToast(failure.message ?: "检查更新失败，请检查网络后重试")
                                                }
                                            }
                                        },
                                        label = "接收 Beta 版更新",
                                    )
                                }
                                Spacer(Modifier.height(16.dp))
                                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x1FFFFFFF)))
                                Spacer(Modifier.height(16.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("当前版本", color = Color(0xBDFFFFFF), fontSize = 14.sp, modifier = Modifier.weight(1f))
                                    Text(
                                        "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(26.dp))
                                    .background(Color(0x9E14162E))
                                    .border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(26.dp))
                                    .verticalScroll(rememberScrollState())
                                    .padding(20.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "${if (settings.includeBeta) "正式版 + Beta 通道" else "正式版发布记录"} · 共 ${history.size} 个版本",
                                        color = Color(0xB8FFFFFF),
                                        fontSize = 12.5.sp,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = when {
                                            historyLoading -> "正在同步云端…"
                                            historyFromCloud -> "云端最新"
                                            else -> "本地快照"
                                        },
                                        color = Color(0xFFA99CF0),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                                history.forEachIndexed { idx, entry ->
                                    val isCurrent = entry.versionName == BuildConfig.VERSION_NAME
                                    val isBeta = entry.channel == "beta" || entry.versionName.contains("beta", ignoreCase = true)
                                    Column(
                                        modifier = Modifier.padding(top = 14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                "v${entry.versionName}",
                                                color = Color.White,
                                                fontSize = 15.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                style = TextStyle(fontFeatureSettings = "tnum"),
                                            )
                                            if (isCurrent) {
                                                Text(
                                                    "当前版本",
                                                    color = Color(0xFFA99CF0),
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(CCRadius.Full))
                                                        .background(Color(0x29A99CF0))
                                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                                )
                                            }
                                            Text(
                                                text = if (isBeta) "Beta" else "正式版",
                                                color = if (isBeta) Color(0xFFFDE68A) else Color(0xCCFFFFFF),
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(CCRadius.Full))
                                                    .background(if (isBeta) Color(0x29FBBF24) else Color(0x1AFFFFFF))
                                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                                            )
                                        }
                                        entry.notes.split('\n').filter { it.isNotBlank() }.forEach { line ->
                                            Text(
                                                "• " + line.trim().removePrefix("- ").removePrefix("* ").removePrefix("• "),
                                                color = Color(0xE0F4F5FC),
                                                fontSize = 13.sp,
                                                lineHeight = 20.sp,
                                            )
                                        }
                                        if (idx < history.lastIndex) {
                                            Spacer(Modifier.height(8.dp))
                                            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x1FFFFFFF)))
                                        }
                                    }
                                }
                            }
                            GlassPillCta(
                                text = "在 GitHub Releases 查看归档",
                                onClick = {
                                    haptics.light()
                                    openExternal("https://github.com/$UPDATE_REPO/releases")
                                },
                            )
                        }
                    }
                }
            }
        }

        // ── 右上角 ⋮ 磨砂弹出菜单（在最顶层渲染）─────────────────────
        if (menuOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickableNoRipple { menuOpen = false },
            )
        }
        AnimatedVisibility(
            visible = menuOpen,
            enter = fadeIn(tween(CCMotion.duration(180, reduced))) +
                scaleIn(
                    initialScale = 0.88f,
                    transformOrigin = TransformOrigin(1f, 0f),
                    animationSpec = tween(CCMotion.duration(220, reduced), easing = CCMotion.SpringEasing),
                ) +
                slideInVertically(tween(CCMotion.duration(220, reduced), easing = CCMotion.SpringEasing)) { -6 },
            exit = fadeOut(tween(CCMotion.duration(140, reduced))) +
                scaleOut(
                    targetScale = 0.9f,
                    transformOrigin = TransformOrigin(1f, 0f),
                    animationSpec = tween(CCMotion.duration(140, reduced)),
                ),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 58.dp, end = 16.dp),
        ) {
            Column(
                modifier = Modifier
                    .width(IntrinsicSize.Max)
                    .widthIn(min = 180.dp)
                    .shadow(16.dp, RoundedCornerShape(18.dp), ambientColor = Color(0x6B000000), spotColor = Color(0x6B000000))
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xD6181A2E))
                    .border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(18.dp))
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                UpdateMenuItem("自动更新设置") { goStep("settings", 1) }
                UpdateMenuItem(if (checking) "正在检查更新…" else "立即检查更新") {
                    menuOpen = false
                    haptics.light()
                    runCheck(silent = false)
                }
                UpdateMenuItem("历史发布日志") { goStep("history", 1) }
            }
        }
    }
}

@Composable
private fun WhitePillCta(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .shadow(
                elevation = if (enabled) 10.dp else 0.dp,
                shape = RoundedCornerShape(CCRadius.Full),
                ambientColor = Color(0x5905081C),
                spotColor = Color(0x5905081C),
            )
            .clip(RoundedCornerShape(CCRadius.Full))
            .background(Color(0xFFF5F6FA).copy(alpha = if (enabled) 1f else 0.65f))
            .clickablePressable(enabled = enabled, targetScale = 0.968f, durationMs = 200, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = Color(0xFF151825),
            fontSize = 15.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun GlassPillCta(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(CCRadius.Full))
            .background(Color(0x24FFFFFF))
            .border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(CCRadius.Full))
            .clickablePressable(targetScale = 0.968f, durationMs = 200, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun UpdateMenuItem(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        color = Color(0xFFF4F5FA),
        fontSize = 14.5.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickablePressable(targetScale = 0.97f, durationMs = 140, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    )
}

@Composable
private fun UpdateErrorBanner(errMsg: String) {
    Text(
        text = errMsg,
        color = Color(0xFFFFD5DC),
        fontSize = 13.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x3DE12D4B))
            .border(1.dp, Color(0x5CFF8296), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

/** 发现新版本模态弹窗 —— 1:1 对齐参考端 `UpdateModal.tsx`。 */
@Composable
internal fun UpdateAvailableModal(
    release: RemoteRelease,
    onIgnore: (String) -> Unit,
    onClose: () -> Unit,
) {
    val app = campus()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val cardBg = if (dark) Color(0x12FFFFFF) else Color(0x0A0F172A)

    var phase by remember { mutableStateOf("idle") }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    var savedApk by remember { mutableStateOf<File?>(null) }
    var downloadedBytes by remember { mutableLongStateOf(0L) }
    var totalBytes by remember { mutableLongStateOf(release.size) }
    var speedBps by remember { mutableLongStateOf(0L) }
    var errMsg by remember { mutableStateOf("") }

    val notes = (release.notes.ifBlank { "包含体验优化与问题修复" })
        .split('\n')
        .map { it.trim().removePrefix("- ").removePrefix("* ").removePrefix("• ") }
        .filter { it.isNotBlank() }

    fun cancelActive() {
        downloadJob?.cancel()
        downloadJob = null
        phase = "idle"
        downloadedBytes = 0L
        speedBps = 0L
    }

    fun startDownload(closeOnInstall: () -> Unit) {
        if (phase == "downloading") return
        haptics.medium()
        errMsg = ""
        phase = "downloading"
        downloadedBytes = 0L
        totalBytes = release.size
        speedBps = 0L
        downloadJob = scope.launch {
            var lastAt = System.currentTimeMillis()
            var lastBytes = 0L
            try {
                val apk = savedApk?.takeIf { it.name == release.sha256.trim().lowercase() + ".apk" } ?: app.updates.download(release) { received, total ->
                    val now = System.currentTimeMillis()
                    val dt = (now - lastAt).coerceAtLeast(1L)
                    val rate = if (dt >= 350L || (total > 0L && received >= total)) {
                        val computed = ((received - lastBytes).coerceAtLeast(0L) * 1000L) / dt
                        lastAt = now
                        lastBytes = received
                        computed
                    } else null
                    scope.launch(Dispatchers.Main.immediate) {
                        downloadedBytes = received
                        if (total > 0L) totalBytes = total
                        if (rate != null) speedBps = rate
                    }
                }.also { savedApk = it }
                val installed = app.updates.install(context, apk, release)
                if (installed) {
                    phase = "idle"
                    closeOnInstall()
                } else {
                    phase = "needs_permission"
                }
            } catch (cancelled: CancellationException) {
                phase = "idle"
                throw cancelled
            } catch (failure: Exception) {
                savedApk = null
                downloadedBytes = 0L
                speedBps = 0L
                errMsg = failure.message ?: "下载失败，请稍后重试"
                phase = "error"
            } finally {
                downloadJob = null
            }
        }
    }

    CCModal(
        title = "发现新版本",
        subtitle = null,
        onClose = {
            cancelActive()
            onClose()
        },
    ) { requestDismiss ->
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val isBeta = release.channel == "beta"
                Text(
                    text = if (isBeta) "Beta 测试版" else "正式版",
                    color = if (isBeta) Color(0xFFF59E0B) else if (dark) CCDarkColor.Iris else CCColor.Iris,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(CCRadius.Full))
                        .background(
                            if (isBeta) Color(0x24F59E0B)
                            else if (dark) CCDarkColor.IrisTint else CCColor.IrisTint,
                        )
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                )
                Text(
                    "v${release.versionName}",
                    color = ink,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
            val sizeLabel = formatUpdateBytes(release.size)
            Text(
                text = if (sizeLabel.isNotEmpty()) "当前 v${BuildConfig.VERSION_NAME} · $sizeLabel" else "当前 v${BuildConfig.VERSION_NAME}",
                color = grey,
                fontSize = 12.5.sp,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(cardBg)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                notes.forEach { line ->
                    Text("• $line", color = ink, fontSize = 13.5.sp, lineHeight = 20.sp)
                }
            }

            if (phase == "downloading") {
                val modalPct = if (totalBytes > 0L) ((downloadedBytes * 100) / totalBytes).toInt().coerceIn(0, 100) else 0
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(cardBg)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "正在下载安装包并校验签名摘要…",
                            color = grey,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = if (totalBytes > 0L) "$modalPct%" else "下载中",
                            color = ink,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(if (dark) Color(0x1FFFFFFF) else Color(0x140F172A)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(fraction = if (totalBytes > 0L) (modalPct.coerceAtLeast(4) / 100f) else 0.16f)
                                .clip(RoundedCornerShape(CCRadius.Full))
                                .background(if (dark) CCDarkColor.Iris else CCColor.Iris),
                        )
                    }
                    if (totalBytes > 0L) {
                        val sp = if (speedBps > 0L) " · ${formatUpdateBytes(speedBps)}/s" else ""
                        Text(
                            text = "${formatUpdateBytes(downloadedBytes)} / ${formatUpdateBytes(totalBytes)}$sp",
                            color = grey,
                            fontSize = 11.5.sp,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                }
            }

            if (phase == "needs_permission") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "安装包已下载并校验通过。首次应用内更新需要在系统设置中允许「科小喵」安装未知应用。",
                        color = grey,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                    CCGlassButton(
                        onClick = { openUnknownSourcesSettings(context) },
                        variant = CCGlassVariant.Primary,
                        size = CCGlassSize.Lg,
                        block = true,
                        text = "去开启安装权限",
                    )
                    CCGlassButton(
                        onClick = {
                            val apk = savedApk ?: return@CCGlassButton
                            try {
                                if (app.updates.install(context, apk, release, promptForPermission = false)) {
                                    requestDismiss()
                                } else {
                                    Toast.makeText(context, "仍未允许安装未知应用，请先在系统设置中开启权限", Toast.LENGTH_SHORT).show()
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                errMsg = failure.message ?: "调起安装失败"
                                phase = "error"
                            }
                        },
                        variant = CCGlassVariant.Secondary,
                        size = CCGlassSize.Md,
                        block = true,
                        text = "我已开启，继续安装",
                    )
                }
            }

            if (errMsg.isNotEmpty()) {
                Text(errMsg, color = if (dark) Color(0xFFFF868D) else Color(0xFFE5484D), fontSize = 12.5.sp)
            }

            if (phase != "needs_permission") {
                if (phase == "downloading") {
                    CCGlassButton(
                        onClick = { cancelActive() },
                        variant = CCGlassVariant.Secondary,
                        size = CCGlassSize.Lg,
                        block = true,
                        text = "取消下载",
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CCGlassButton(
                            onClick = { startDownload(requestDismiss) },
                            variant = CCGlassVariant.Primary,
                            size = CCGlassSize.Lg,
                            block = true,
                            text = if (phase == "error") "重新下载安装" else "立即更新",
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CCGlassButton(
                                onClick = { requestDismiss() },
                                modifier = Modifier.weight(1f),
                                variant = CCGlassVariant.Secondary,
                                size = CCGlassSize.Md,
                                block = true,
                                text = "稍后提醒",
                            )
                            CCGlassButton(
                                onClick = {
                                    onIgnore(release.versionName)
                                    requestDismiss()
                                },
                                modifier = Modifier.weight(1f),
                                variant = CCGlassVariant.Secondary,
                                size = CCGlassSize.Md,
                                block = true,
                                text = "忽略此版本",
                            )
                        }
                    }
                }
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════
//  更新清单（纯解析 + 最小网络）
// ══════════════════════════════════════════════════════════════════════════

/** 与参考端 `update-config.ts` 一致的云端分发仓库与加速前缀。 */
private const val UPDATE_REPO = UpdateCenter.UPDATE_REPO

internal data class RemoteRelease(
    val versionName: String,
    val notes: String,
    val apkUrl: String = "",
    val size: Long = 0L,
    val channel: String = "stable",
    val versionCode: Long = 0L,
    val sha256: String = "",
    val mirrors: List<String> = emptyList(),
    val packageName: String = "",
)

internal data class RemoteManifest(
    val best: RemoteRelease?,
    val changelog: List<ChangelogEntry>,
    val includeBeta: Boolean,
)

internal data class ChangelogEntry(
    val versionName: String,
    val notes: String,
    val channel: String = "stable",
    val versionCode: Long = 0L,
)

/** 离线兜底历史发布日志 —— 取自参考端 `changelog-snapshot.ts` / `update-manifest.json`（stable）。 */
private val BUNDLED_CHANGELOG = listOf(
    ChangelogEntry(
        "0.3.7",
        "1. 开元校区精细 3D 模型上线：全新离线精细化 3D 校园建模（含昼夜双色光照、水面、体育场与 2000+ 校园植被），按需懒加载不拖慢冷启动，支持直接点击建筑屋顶选中定位\n2. 全新 3 款安卓原生矢量桌面小组件：支持「今日课表 4×2」「整周课表 4×4」「校园状态 2×2」，超清矢量渲染不模糊，可自定义磨砂玻璃透明度、常显周末，附一键添加与手动添加引导\n3. 教务、学习通与校园卡稳定性全面加固：新增全局 5 分钟防锁号保护与 60 秒冷却防连撞，修复带 jsessionid 跳转、门户 12 秒假超时、校园卡余额读不出及宿舍电费授权循环，已登录点击教务账号改为弹出账号管理面板\n4. 澎湃焦点通知与电费区分优化：适配 Android 16 超级岛实况进度胶囊与低版本小米兼容提示；首页与绑定页清晰区分「空调电 | 照明电」双表计费\n5. 新增一键脱敏诊断与隐私透明升级：在「我的 → 反馈交流」支持一键复制脱敏诊断报告或直达 GitHub 提交 Issue；同步更新隐私许可与赞赏致谢榜",
        channel = "stable",
        versionCode = 43L,
    ),
    ChangelogEntry(
        "0.3.6",
        "1. 地图纠偏：修正开元嘉园 4/5/7/8 号楼，以及西苑 4 号楼、南九音乐厅、中国轴承陈列馆、10 号楼连体、南院食堂与 1~2 号公寓标注\n" +
            "2. 学习通修复：自动过滤已结束历史考试，优化考试倒计时排版，修复首页待办数与手动完成不同步及偶发「考试列表未能识别」\n" +
            "3. 续登与刷新优化：教务与学习通自动续登冷却缩短至 60 秒，手动刷新或点「立即重试」直接生效\n" +
            "4. 宿舍电费提速：选寝室新增高优先级认证、后台预热与 7 天选项缓存，选寝与切换更流畅",
    ),
    ChangelogEntry(
        "0.3.5",
        "1. 全新「四平台聚合充电桩」与充电灵动岛重磅升级（致谢社区贡献者 QianZe0628）：充电桩升级为底栏独立入口，聚合双新电器、充电桩平台、乐摇摇与大功率快充四平台实时数据；支持按楼栋查看单插口状态与已充时长、实时步行测距与高德/百度导航、站点收藏与后台空闲提醒，并在 Android 16 支持状态栏充电灵动岛实况胶囊（旧版系统自动适配常驻进度通知）\n" +
            "2. 原生集成「河科汇」学习资料库，毫秒级秒开（致谢开源项目 河科汇）：底栏新增独立「资料」入口，原生接入 9 大学科 300+ 份课程讲义、四六级词汇与期末复习资料，支持搜索、星标收藏与内置 PDF / DOCX 在线预览及下载；同步内置「AI 专区」与河科大 5.0 / 4.0 制 GPA 绩点计算器，完美适配浅色与深色模式\n" +
            "3. 新增「取件快码」与全新五栏悬浮底栏：首页地图右侧悬浮胶囊按窄到宽依次排列为「取件 / 快递 / 澡堂 / 空教室 / 充电桩」，点击「取件」可免开屏一键亮淘宝/菜鸟、拼多多身份码并直达各平台待收货页；底部导航升级为「首页 / 学习通 / 资料 / 充电桩 / 我的」，校园通知保留在首页右上角铃铛（带未读红点）与卡片抽屉中\n" +
            "4. 全新 4 步液态玻璃新手引导 & 流畅度优化：重做精简 4 步新手引导，支持直接选择外观主题与开元 / 西苑常驻校区；修复部分按钮偶发二次震动，移除易误触的主页面左右滑切底栏手势，大幅优化长列表增量加载与底栏渲染开销，整体操作更轻快跟手",
    ),
    ChangelogEntry(
        "0.3.4",
        "1. 全新「西苑校区」离线 3D 校园地图上线，支持开元 / 西苑一键切换\n" +
            "2. 安卓原生推送与实时实况通知重磅升级：课前提醒、上课中实时进度条与状态栏实况胶囊、上课自动勿扰、考试倒计时、低电费提醒及每日 12:00 校园新通知汇总\n" +
            "3. 开屏体验与全站液态玻璃组件统一升级\n" +
            "4. 全模块数据查询提速",
    ),
    ChangelogEntry(
        "0.3.3",
        "1. 全新流畅液态玻璃底栏 & 深色模式修复\n" +
            "2. 新增左右滑动切换主页面\n" +
            "3. 地图建筑详情卡位置优化\n" +
            "4. 修复课表「日 / 周」切换动效",
    ),
    ChangelogEntry(
        "0.3.2",
        "1. 全新「空闲教室查询」上线并与 3D 校园地图双向联动\n" +
            "2. 液态玻璃交互与视觉全面升级，新增「液态折射 / 轻量流畅」切换\n" +
            "3. 首页 3D 地图操作布局焕新\n" +
            "4. 全模块数据刷新提速与安全加固\n" +
            "5. 新增「反馈交流」QQ 群入口与赞赏致谢升级",
    ),
    ChangelogEntry(
        "0.3.1",
        "1. 开元校区地图全面校准与流畅度升级\n" +
            "2. 课表楼栋定位新增「百度导航」与「打开课表」\n" +
            "3. 学习通体验与登录优化\n" +
            "4. 应用内直接查看历史发布日志\n" +
            "5. 自动更新与存储空间优化",
    ),
    ChangelogEntry(
        "0.3.0",
        "1. 全新首页融合「开元校区离线 2.5D / 3D 校园地图」\n" +
            "2. 校园生活设施一触即达：快递 / 澡堂 / 充电桩胶囊\n" +
            "3. 左上角动态状态胶囊 + 丝滑上滑全屏卡片\n" +
            "4. 全新轻柔视觉体系与四栏悬浮底栏\n" +
            "5. 内置《河科大生存指北》与新版 5 步互动新手引导",
    ),
    ChangelogEntry("0.2.8", "1. 修复课表跨周日期差一周的问题\n2. 打开课表默认直达本周"),
    ChangelogEntry("0.2.7", "1. 实验课正式入表\n2. 周六周日课程完整显示\n3. 实践与开放实验按周整理"),
    ChangelogEntry("0.2.6", "1. 仪表盘全新清爽改版\n2. 待办支持手动勾选完成\n3. 本学期课程资料直下手机\n4. 新增「考试安全模式」\n5. 校园通知阅读更顺畅"),
    ChangelogEntry("0.2.5", "1. 无感续登更快更稳\n2. 鸿蒙卓易通与全面屏界面精修\n3. 云端实时赞赏致谢榜\n4. 弱网体验更顺滑"),
)

/** 解析云端逐节清单并挑出优于当前版本的最佳发布（与参考端 `pickBestRelease` 同义）。 */
internal fun parseManifest(
    body: String,
    includeBeta: Boolean,
    installedName: String = BuildConfig.VERSION_NAME,
    installedCode: Long = BuildConfig.VERSION_CODE.toLong(),
): RemoteManifest? {
    val root = runCatching { kotlinx.serialization.json.Json.parseToJsonElement(body).jsonObject }.getOrNull()
        ?: return null
    fun obj(key: String) = root[key] as? kotlinx.serialization.json.JsonObject
    fun str(o: kotlinx.serialization.json.JsonObject?, key: String) =
        (o?.get(key) as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull.orEmpty()
    fun release(o: kotlinx.serialization.json.JsonObject?, channel: String): RemoteRelease? {
        if (o == null) return null
        val name = str(o, "versionName")
        if (name.isBlank() || str(o, "apkUrl").isBlank()) return null
        return RemoteRelease(
            versionName = name,
            notes = str(o, "notes"),
            apkUrl = str(o, "apkUrl"),
            channel = channel,
            versionCode = str(o, "versionCode").toLongOrNull() ?: 0L,
            sha256 = str(o, "sha256"),
            mirrors = (o["mirrors"] as? kotlinx.serialization.json.JsonArray).orEmpty()
                .mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull },
            size = str(o, "size").toLongOrNull() ?: 0L,
            packageName = str(o, "applicationId").ifBlank { str(o, "packageName") },
        )
    }
    fun newerRelease(name: String, code: Long): Boolean {
        val comparison = Semver.compare(name, installedName)
        return comparison > 0 || comparison == 0 && code > installedCode
    }

    val stable = release(obj("stable"), "stable")
    val beta = if (includeBeta) release(obj("beta"), "beta") else null
    val best = listOfNotNull(stable, beta).filter {
        newerRelease(it.versionName, it.versionCode)
    }.maxWithOrNull { a, b ->
        val comparison = Semver.compare(a.versionName, b.versionName)
        when {
            comparison != 0 -> comparison
            a.channel != b.channel -> if (a.channel == "stable") 1 else -1
            else -> a.versionCode.compareTo(b.versionCode)
        }
    }

    val allChangelog = (root["changelog"] as? kotlinx.serialization.json.JsonArray).orEmpty().mapNotNull { el ->
        val o = el as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
        val name = str(o, "versionName")
        val notes = str(o, "notes")
        if (name.isBlank() || notes.isBlank()) return@mapNotNull null
        ChangelogEntry(name, notes, str(o, "channel"), str(o, "versionCode").toLongOrNull() ?: 0L)
    }
    val changelog = allChangelog.asSequence()
        .filter { includeBeta || (it.channel != "beta" && !it.versionName.contains("-beta", ignoreCase = true)) }
        .distinctBy { it.versionCode to it.versionName }
        .sortedByDescending { it.versionCode }
        .toList()
    val chosen = best?.let { release ->
        val covered = allChangelog.filter {
            val toTarget = Semver.compare(it.versionName, release.versionName)
            (includeBeta || it.channel != "beta") &&
                newerRelease(it.versionName, it.versionCode) &&
                (toTarget < 0 || toTarget == 0 && it.versionCode <= release.versionCode)
        }.sortedWith { a, b ->
            Semver.compare(b.versionName, a.versionName).takeIf { it != 0 } ?: b.versionCode.compareTo(a.versionCode)
        }
        release.copy(notes = if (covered.size <= 1) {
            release.notes.ifEmpty { covered.firstOrNull()?.notes.orEmpty() }
        } else {
            covered.joinToString("\n") { "【v${it.versionName}】\n${it.notes.trim()}" }
        })
    }
    return RemoteManifest(best = chosen, changelog = changelog, includeBeta = includeBeta)
}
