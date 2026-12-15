package cn.edu.haust.campusassistant.ui.screen.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.edu.haust.campusassistant.core.design.component.CCGlassIconButton
import cn.edu.haust.campusassistant.core.design.component.clickablePressable
import cn.edu.haust.campusassistant.core.design.icon.CCIcons
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCRadius

/**
 * 取件快码弹窗 —— 逐段翻译参考端 `apps/web/src/components/FastCodeModal.tsx`
 * + `app.css:4405-4536` 的 `.fc-*` + `profile-system.css:1636-1695` 的 `.pf-dialog*`。
 *
 * 结构：
 * ```
 * 遮罩 rgba(10,14,24,.56)
 *  └ 面板 max-width 396dp / padding 18·16·16 / 圆角 24 / 白底（深色 #16171b）
 *     ├ 头部：取件快码 / 免开屏一键亮身份码 · 直达各平台待收货 + 关闭
 *     ├ 身份码 2 枚（1 列）：[徽标 38×38 圆角12 实底accent] 标题 + 副文案
 *     └ 订单 6 枚（3 列）：[徽标 28×28 圆角9] 标题 + 副文案
 * ```
 *
 * 打开行为：`onOpenExternal` 返回 Boolean（true = 系统受理了这次 Intent）。
 * 每个条目的多个候选 URL 依次尝试，第一个返回 true 即成功并关闭；
 * 全部失败 toast「未检测到对应 App，无法打开「${title}」」。
 *
 * @param open 是否显示
 * @param onClose 关闭
 * @param onOpenExternal 打开外部 URL；返回 true 表示成功。null = 环境不支持，直接 toast
 * @param onToast 提示文案
 * @param onTrack 埋点（打开时上报 `open_fastcode`；批次 6 接 DAU）
 */
@Composable
fun FastCodeModal(
    open: Boolean,
    onClose: () -> Unit,
    onOpenExternal: ((String) -> Boolean)?,
    onToast: (String) -> Unit,
    onTrack: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (!open) return
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val latestOnClose by rememberUpdatedState(onClose)
    val latestOnOpen by rememberUpdatedState(onOpenExternal)
    val latestToast by rememberUpdatedState(onToast)
    val latestOnTrack by rememberUpdatedState(onTrack)

    // `FastCodeModal.tsx:128-136`：打开时上报一次 open_fastcode
    LaunchedEffect(open) {
        if (open) latestOnTrack("open_fastcode")
    }

    val cardBg = if (dark) CCDarkColor.FcDialogCard else CCColor.Card
    val titleColor = if (dark) CCDarkColor.FcDialogText else CCColor.FcDialogText
    val subColor = if (dark) CCDarkColor.FcDialogMuted else CCColor.FcDialogMuted
    val divider = if (dark) CCDarkColor.FcDialogDivider else CCColor.FcDialogDivider

    fun launch(entry: FastCodeEntry) {
        haptics.light()
        val opener = latestOnOpen
        if (opener == null) {
            latestToast(FastCodeEntries.NO_EXTERNAL_TOAST)
            return
        }
        // `FastCodeModal.tsx:146-153`：逐条 URL 尝试，首个成功即关闭
        val ok = FastCodeEntries.launch(entry) { url -> opener(url) }
        if (ok) {
            latestOnClose()
        } else {
            latestToast(FastCodeEntries.notFoundToast(entry))
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // 遮罩：`rgba(10,14,24,.56)`，点击空白关闭
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(CCColor.FcScrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClose,
                ),
            contentAlignment = Alignment.Center,
        ) {
            // 面板：`.pf-dialog` + `.fc-dialog`
            Column(
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .fillMaxWidth()
                    .widthIn(max = 396.dp)
                    .shadow(
                        elevation = 18.dp,
                        shape = RoundedCornerShape(CCRadius.Dialog),
                        ambientColor = Color(0x47101C38),
                        spotColor = Color(0x47101C38),
                    )
                    .clip(RoundedCornerShape(CCRadius.Dialog))
                    .background(cardBg)
                    .border(1.dp, divider, RoundedCornerShape(CCRadius.Dialog))
                    // 阻止点击面板冒泡到遮罩关闭
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                // ── 头部 ─────────────────────────────────────────────
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "取件快码",
                            color = titleColor,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.17).sp,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "免开屏一键亮身份码 · 直达各平台待收货",
                            color = subColor,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                        )
                    }
                    CCGlassIconButton(
                        icon = CCIcons.Close,
                        contentDescription = "关闭取件快码",
                        onClick = onClose,
                    )
                }

                // ── 身份码 2 枚（1 列）────────────────────────────────
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    FastCodeEntries.IDENTITY_CODES.forEach { entry ->
                        HeroCodeButton(entry = entry, dark = dark, onClick = { launch(entry) })
                    }
                }
                Spacer(Modifier.height(12.dp))

                // ── 订单 6 枚（3 列 × 2 行）──────────────────────────
                val rows = FastCodeEntries.ORDER_ENTRIES.chunked(3)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rows.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            row.forEach { entry ->
                                OrderCodeButton(
                                    entry = entry,
                                    dark = dark,
                                    modifier = Modifier.weight(1f),
                                    onClick = { launch(entry) },
                                )
                            }
                            // 不足 3 列时补空占位，保持列宽
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

/** `.fc-hero-btn`：`background: color-mix(accent 10%, white 82%)` + `accent 22%` 描边。 */
@Composable
private fun HeroCodeButton(
    entry: FastCodeEntry,
    dark: Boolean,
    onClick: () -> Unit,
) {
    val accent = Color(entry.accentHex)
    // 浅色：`color-mix(accent 10%, rgba(255,255,255,.82))` → 约白底叠 10% accent
    // 深色：`color-mix(accent 18%, rgba(28,30,40,.88))`
    val bg = if (dark) {
        accent.copy(alpha = 0.18f).compositeOver(Color(0xE01C1E28))
    } else {
        accent.copy(alpha = 0.10f).compositeOver(Color(0xD1FFFFFF))
    }
    val border = if (dark) accent.copy(alpha = 0.32f).compositeOver(Color(0x14FFFFFF))
    else accent.copy(alpha = 0.22f).compositeOver(Color(0x140F172A))
    val titleColor = if (dark) CCDarkColor.FcHeroTitle else CCColor.FcDialogText
    val subColor = if (dark) CCDarkColor.FcDialogMuted else CCColor.FcDialogMuted

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(18.dp))
            .clickablePressable(targetScale = 0.96f, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // `.fc-badge { 38×38; radius 12; 实底 accent; 17sp/800 白字 }`
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = entry.badge,
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = entry.title,
                color = titleColor,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = entry.sub,
                color = subColor,
                fontSize = 11.5.sp,
                maxLines = 1,
            )
        }
    }
}

/** `.fc-order-btn`：`rgba(15,23,42,.04)` 底 + `rgba(15,23,42,.06)` 描边，13 圆角 16。 */
@Composable
private fun OrderCodeButton(
    entry: FastCodeEntry,
    dark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val accent = Color(entry.accentHex)
    val bg = if (dark) CCDarkColor.FcOrderBg else CCColor.FcOrderBg
    val border = if (dark) CCDarkColor.FcOrderBorder else CCColor.FcOrderBorder
    val titleColor = if (dark) CCDarkColor.FcOrderTitle else CCColor.FcDialogText
    val subColor = if (dark) CCDarkColor.FcDialogMuted else CCColor.FcDialogMuted

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(16.dp))
            .clickablePressable(targetScale = 0.96f, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 11.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // `.fc-mini-badge { 28×28; radius 9; 13sp/750 白字; 实底 accent }`
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(accent),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = entry.badge,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            text = entry.title,
            color = titleColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 14.4.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        Text(
            text = entry.sub,
            color = subColor,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}
