package top.qianze.campus.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.qianze.campus.core.design.component.CCCard
import top.qianze.campus.core.design.component.CCCardPadding
import top.qianze.campus.core.design.component.CCFloatingAction
import top.qianze.campus.core.design.component.CCHairline
import top.qianze.campus.core.design.component.CCIconButton
import top.qianze.campus.core.design.component.CCListRow
import top.qianze.campus.core.design.component.CCPageHeader
import top.qianze.campus.core.design.component.CCPill
import top.qianze.campus.core.design.component.CCPillTone
import top.qianze.campus.core.design.component.CCPrimaryButton
import top.qianze.campus.core.design.component.CCSecondaryButton
import top.qianze.campus.core.design.component.CCSectionRow
import top.qianze.campus.core.design.component.CCSegmentSize
import top.qianze.campus.core.design.component.CCSegmented
import top.qianze.campus.core.design.component.CCStatusLine
import top.qianze.campus.core.design.component.CCTextButton
import top.qianze.campus.core.design.icon.CCIcons
import top.qianze.campus.core.design.theme.LocalIsDark
import top.qianze.campus.core.design.token.CCColor
import top.qianze.campus.core.design.token.CCDarkColor
import top.qianze.campus.core.design.token.CCFontSize
import top.qianze.campus.core.design.token.CCRadius
import top.qianze.campus.core.design.token.CCShadow
import top.qianze.campus.core.design.token.CCSpace

/**
 * **设计系统预览页** —— 把 `CCComponents.kt` 的所有基础组件排在一屏，
 * 用于和 `harmony/ref-kexiaomiao/docs/gallery/` 下的 8 张截图并排比对。
 *
 * ## 为什么需要这一页
 * CONTRACT §13.5.3 第 5 条：「每批完成后截图对比。没有截图对比的完成不算完成。」
 * 逐个打开真实页面去比对太慢，而且真实页面混了业务数据，
 * 会干扰「这个圆角对不对」的判断。这一页只放组件、不放业务，
 * 一屏看完所有色值/圆角/字重/阴影。
 *
 * ## 分组（与 CCComponents 的 4 个分区一一对应）
 * 1. 排版（hero / screen title / item title / body / note / micro）
 * 2. 卡片（普通卡 / 可点卡 / tile 卡 / 列表卡）
 * 3. 胶囊与分段（Tag / Accent / Iris / 未读徽标 / 分段控件三档）
 * 4. 按钮（主 / 次 / 文字 / 图标 / 悬浮）
 * 5. 图标全表（39 个）
 * 6. 状态行与空状态
 *
 * 路由：`preview`（在 `CampusChargeApp` 里注册，不在底栏）
 */
@Composable
fun DesignSystemPreviewScreen(onBack: () -> Unit) {
    val dark = LocalIsDark.current
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    var segValue by remember { mutableStateOf("日") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = CCSpace.Side, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(CCSpace.CardGap),
    ) {
        CCPageHeader(
            title = "设计系统",
            subtitle = "Iris Keepsake · 1:1 移植自 kexiaomiao",
            onBack = onBack,
        )

        // ── 1. 排版 ─────────────────────────────────────────────────────
        CCSectionRow(title = "排版 Typography")
        CCCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(CCCardPadding.TitleLed),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TypeRow("Hero Figure 58/700", "26.5", 58.sp, FontWeight.Bold, ink, letterSpacing = (-1.5).sp)
                TypeRow("Screen Title 31/700", "今天在科大", 31.sp, FontWeight.Bold, ink)
                TypeRow("Side Figure 21/700", "¥86.40", 21.sp, FontWeight.Bold, ink)
                TypeRow("Item Title 16.5/600", "菁园12号楼", 16.5.sp, FontWeight.SemiBold, ink)
                TypeRow("Row Label 16.5/400", "我的收藏", 16.5.sp, FontWeight.Normal, ink)
                TypeRow("Section Label 15/600", "校园服务", 15.sp, FontWeight.SemiBold, grey)
                TypeRow("Card Body 15/400", "数据源可能在同步中，稍后下拉刷新看看", 15.sp, FontWeight.Normal, ink)
                TypeRow("Note 13/400", "更新于 11/25 09:10", 13.sp, FontWeight.Normal, grey)
                TypeRow("Micro 11/500", "周一 周二 周三", 11.sp, FontWeight.Medium, grey)
            }
        }

        // ── 2. 色板 ─────────────────────────────────────────────────────
        CCSectionRow(title = "色板 Palette")
        CCCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(CCCardPadding.TitleLed),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SwatchRow(
                    listOf(
                        "iris" to CCColor.Iris,
                        "iris-top" to CCColor.IrisTop,
                        "iris-pale" to CCColor.IrisPale,
                        "wash-top" to CCColor.WashTop,
                        "wash-bottom" to CCColor.WashBottom,
                    )
                )
                SwatchRow(
                    listOf(
                        "ground" to CCColor.Ground,
                        "card" to CCColor.Card,
                        "chip" to CCColor.Chip,
                        "hairline" to CCColor.Hairline,
                        "outline" to CCColor.Outline,
                    )
                )
                SwatchRow(
                    listOf(
                        "ink" to CCColor.Ink,
                        "body" to CCColor.Body,
                        "grey" to CCColor.Grey,
                        "faint" to CCColor.Faint,
                        "slate" to CCColor.Slate,
                    )
                )
                SwatchRow(
                    listOf(
                        "apricot" to CCColor.HueApricot,
                        "rose" to CCColor.HueRose,
                        "blue" to CCColor.HueBlue,
                        "teal" to CCColor.HueTeal,
                        "neutral" to CCColor.HueNeutral,
                    )
                )
                // 业务状态色（唯一不属于 kexiaomiao 的一组）
                SwatchRow(
                    listOf(
                        "空闲" to CCColor.Available,
                        "充电" to CCColor.Charging,
                        "故障" to CCColor.Fault,
                        "离线" to CCColor.Offline,
                        "未知" to CCColor.Unknown,
                    )
                )
            }
        }

        // ── 3. 卡片 ─────────────────────────────────────────────────────
        CCSectionRow(title = "卡片 Cards")
        CCCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(CCCardPadding.TitleLed)) {
                Text("普通卡 · 20dp 圆角 · 紫灰柔光", color = ink, fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text("无边框，投影 rgba(58,46,92,.07)", color = grey, fontSize = 13.sp)
            }
        }
        CCCard(modifier = Modifier.fillMaxWidth(), onClick = {}) {
            Row(
                modifier = Modifier.padding(CCCardPadding.TitleLed),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(CCRadius.Thumb))
                        .background(CCColor.HueTealTint),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(CCIcons.Bolt, null, tint = CCColor.HueTeal, modifier = Modifier.size(18.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("可点卡 · tile 形态", color = ink, fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold)
                    Text("图标 36dp 圆角 10，标题 12.5 grey，数值 26/700", color = grey, fontSize = 12.5.sp)
                }
                Icon(CCIcons.Arrow, null, tint = if (dark) CCDarkColor.Faint else CCColor.Faint, modifier = Modifier.size(14.dp))
            }
        }

        // tile 网格（两列，对应 `.tiles { grid-template-columns: repeat(2, 1fr); gap: 12px }`）
        Row(horizontalArrangement = Arrangement.spacedBy(CCSpace.CardGap)) {
            TileSample("充电桩 · 开元", "17", "/ 40 空闲", CCColor.HueTealTint, CCColor.HueTeal, CCIcons.Bolt, 0.425f, Modifier.weight(1f))
            TileSample("校园卡余额", "¥86.40", "", CCColor.HueApricotTint, CCColor.HueApricot, CCIcons.Card, null, Modifier.weight(1f))
        }

        // 列表卡
        CCCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                CCListRow("我的收藏", icon = CCIcons.Heart, iconTint = CCColor.HueRose, value = "2", onClick = {})
                CCHairline()
                CCListRow("提醒设置", icon = CCIcons.Bell, iconTint = CCColor.HueApricot, value = "未开启", onClick = {})
                CCHairline()
                CCListRow("关于", icon = CCIcons.Info, iconTint = CCColor.HueBlue, onClick = {})
            }
        }

        // ── 4. 胶囊 ─────────────────────────────────────────────────────
        CCSectionRow(title = "胶囊 Pills & Segments")
        CCCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(CCCardPadding.TitleLed),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CCPill("标签胶囊")
                    CCPill("3 条未读", tone = CCPillTone.Accent, accent = CCColor.HueRose)
                    CCPill("学院", tone = CCPillTone.Iris, leadingDot = true)
                }
                CCSegmented(
                    options = listOf("日" to "日", "周" to "周"),
                    selected = segValue,
                    onSelect = { segValue = it },
                    size = CCSegmentSize.Md,
                )
                Text("sm / md / lg 三档", color = grey, fontSize = 11.sp)
                CCSegmented(
                    options = listOf("5 天" to "5 天", "日" to "日", "周" to "周"),
                    selected = segValue,
                    onSelect = { segValue = it },
                    size = CCSegmentSize.Sm,
                )
            }
        }

        // ── 5. 按钮 ─────────────────────────────────────────────────────
        CCSectionRow(title = "按钮 Buttons")
        CCCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(CCCardPadding.TitleLed),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CCPrimaryButton("保存订阅", onClick = {})
                CCSecondaryButton("取消", onClick = {})
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CCIconButton(CCIcons.Refresh, "刷新", onClick = {})
                    CCIconButton(CCIcons.Search, "搜索", onClick = {})
                    CCIconButton(CCIcons.Sparkles, "AI", onClick = {}, iris = true)
                    CCTextButton("今天", onClick = {})
                    Spacer(Modifier.weight(1f))
                    CCFloatingAction(CCIcons.Bolt, "充电", onClick = {})
                }
            }
        }

        // ── 6. 图标全表 ─────────────────────────────────────────────────
        CCSectionRow(title = "图标 Icons · ${top.qianze.campus.core.design.icon.CC_ICON_NAMES.size} 个")
        CCCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(CCCardPadding.TitleLed),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                top.qianze.campus.core.design.icon.CC_ICON_NAMES.chunked(6).forEach { chunk ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        chunk.forEach { name ->
                            Column(
                                modifier = Modifier.width(52.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(
                                    imageVector = CCIcons.byName(name),
                                    contentDescription = name,
                                    tint = ink,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = name,
                                    color = grey,
                                    fontSize = 9.sp,
                                    maxLines = 1,
                                )
                            }
                        }
                        // 补齐空位，保证每行 6 个对齐
                        repeat(6 - chunk.size) { Spacer(Modifier.width(52.dp)) }
                    }
                }
            }
        }

        // ── 7. 状态行 ───────────────────────────────────────────────────
        CCStatusLine("上次同步于 11/25 09:10 · 数据可能过期")
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun TypeRow(
    label: String,
    sample: String,
    size: androidx.compose.ui.unit.TextUnit,
    weight: FontWeight,
    color: Color,
    letterSpacing: androidx.compose.ui.unit.TextUnit = 0.sp,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = sample,
            color = color,
            fontSize = size,
            fontWeight = weight,
            letterSpacing = letterSpacing,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
        Text(
            text = label,
            color = CCColor.Grey,
            fontSize = 9.sp,
            maxLines = 1,
            // 右端固定宽度，避免长标签把样例挤成换行
            modifier = Modifier.width(96.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
}

@Composable
private fun SwatchRow(items: List<Pair<String, Color>>) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items.forEach { (name, color) ->
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .clip(RoundedCornerShape(CCRadius.Thumb))
                        .background(color)
                        // 白色/近白色色块在白卡里没有边界，加一条 --ik-outline 描边才看得见
                        .border(
                            width = 1.dp,
                            color = CCColor.Outline,
                            shape = RoundedCornerShape(CCRadius.Thumb),
                        ),
                )
                Spacer(Modifier.height(3.dp))
                Text(text = name, color = CCColor.Grey, fontSize = 9.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun TileSample(
    label: String,
    value: String,
    unit: String,
    iconBg: Color,
    iconTint: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    progress: Float?,
    modifier: Modifier = Modifier,
) {
    val dark = LocalIsDark.current
    CCCard(modifier = modifier) {
        Column(modifier = Modifier.padding(15.dp)) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(CCRadius.Thumb))
                    .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = iconTint, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text(label, color = if (dark) CCDarkColor.Grey else CCColor.Grey, fontSize = 12.5.sp)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = value,
                    color = if (dark) CCDarkColor.Ink else CCColor.Ink,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                )
                if (unit.isNotEmpty()) {
                    Text(
                        text = " $unit",
                        color = if (dark) CCDarkColor.Grey else CCColor.Grey,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
            }
            if (progress != null) {
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(CCRadius.Full))
                        .background(if (dark) CCDarkColor.Chip else CCColor.Chip),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(6.dp)
                            .clip(RoundedCornerShape(CCRadius.Full))
                            .background(CCColor.HueTeal),
                    )
                }
            }
        }
    }
}
