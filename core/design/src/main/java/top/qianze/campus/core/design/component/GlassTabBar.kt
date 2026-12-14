package top.qianze.campus.core.design.component

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.qianze.campus.core.design.theme.GlassVisuals
import top.qianze.campus.core.design.theme.LocalGlassMode
import top.qianze.campus.core.design.theme.LocalIsDark
import top.qianze.campus.core.design.token.CCColor
import top.qianze.campus.core.design.token.CCDarkColor
import top.qianze.campus.core.design.token.CCGlass
import top.qianze.campus.core.design.token.CCMotion
import top.qianze.campus.core.design.token.CCRadius

/**
 * 玻璃胶囊底栏 —— 1:1 移植 kexiaomiao 的 `.mobile-nav`（`app.css:1233-1350`）。
 *
 * ## 参数来源（app.css 实测，不是 GLASS-TABBAR-SPEC.md）
 * ```
 * left/right      16px，max-width 440px，bottom safe+8px
 * padding         5px
 * border-radius   9999px（胶囊）
 * background      rgba(255,255,255,0.72)
 * backdrop-filter blur(26px) saturate(190%)
 * border          1px solid rgba(255,255,255,0.78)
 * box-shadow      0 12px 32px rgba(24,30,56,.13)
 *                 inset 0 1.5px 1px rgba(255,255,255,.96)
 *                 inset 0 -1px 1px rgba(15,23,42,.05)
 * 滑块            top/left 5px，宽 (100%-10px)/4，渐变白→#ECEEFC，
 *                 描边 rgba(79,70,229,.12)，位移 340ms cubic-bezier(.28,1.08,.42,1)
 * 按钮            高 48px，图标盒 26×22，字号 10.5px，
 *                 未选中 #646b7d / 选中 #4f46e5 + 字重 650
 * ```
 *
 * ⚠️ CONTRACT §7.2 里的 344×62 / 0.40 白 / blur 4px 是**小程序端**实测值。
 * 最终裁决（2026-12-13）以 kexiaomiao 为视觉真源，故采用上面这组。
 *
 * ## Android 上的玻璃实现（契约 §7.3 降级）
 * CSS 的 `backdrop-filter` 在 Compose 里**没有等价物**：它模糊的是控件背后的
 * 页面内容，而 `Modifier.blur()` 只能模糊控件自身绘制的内容。要真正抓取背景，
 * 得用 `RenderEffect` 在 View 层做离屏缓冲，成本远超骨架阶段价值。
 *
 * 所以这里用**三层叠加**近似（与小程序端一致的降级思路）：
 *   1. 72% 白底        → 透出画布灰，读出「浮在页面上」的层次
 *   2. 顶部 1.5dp 内高光 → 玻璃边缘折光
 *   3. 1dp 半透明白描边  → 玻璃轮廓
 * 在 #F2F4F8 冷珍珠底上，这三层已经能稳定读出玻璃胶囊。
 *
 * ## 滑块
 * kexiaomiao 的选中指示是一个**在按钮下层滑动的白色胶囊**，不是给每个按钮上色。
 * 这里用 offset 动画复现：位移曲线保留 340ms + 轻微回弹（bezier(.28,1.08,.42,1)
 * 的第二控制点 y > 1）。Compose 的 `tween` 不直接支持 overshoot，所以用
 * spring(dampingRatio, stiffness) 近似「快出、微弹」的观感。
 */
@Composable
fun GlassTabBar(
    items: List<TabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = LocalIsDark.current
    val glassMode = LocalGlassMode.current
    val shape = RoundedCornerShape(CCRadius.Full)

    // 底栏可用宽度 = min(屏幕宽 - 2×16dp, 440dp)
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val barWidth = minOf(screenWidth - CCGlass.SideMargin * 2, CCGlass.MaxWidth)
    // 滑块宽 = (宽 - 2×padding) / 项数
    val innerWidth = barWidth - CCGlass.Padding * 2
    val slotWidth = innerWidth / items.size.coerceAtLeast(1)

    val indicatorOffset by animateDpAsState(
        targetValue = slotWidth * selectedIndex.coerceIn(0, items.lastIndex),
        animationSpec = tween(durationMillis = CCMotion.PILL_MS),
        label = "tab-indicator",
    )

    val bg = GlassVisuals.tabBarBackground(glassMode, dark)
    val borderColor = GlassVisuals.tabBarBorder(glassMode, dark)
    val shadowColor = if (dark) CCDarkColor.BackdropNavShadow else CCGlass.ShadowColor
    val refraction = GlassVisuals.drawsGlow(glassMode)

    Box(
        modifier = modifier
            .width(barWidth)
            .shadow(
                elevation = CCGlass.ShadowElevation,
                shape = shape,
                ambientColor = shadowColor,
                spotColor = shadowColor,
            )
            .clip(shape)
            .background(bg)
            .border(width = 1.dp, color = borderColor, shape = shape)
            .padding(CCGlass.Padding),
    ) {
        // ---- 折射档：底栏下层叠一层模糊光晕（glassMode 生效路径之一）----
        // 放在最底层，不遮挡滑块与按钮的可点击区域；lite 档整段不渲染。
        if (refraction) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .blur(10.dp)
                    .clip(shape)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                if (dark) CCDarkColor.TabPillTop else CCGlass.InnerHighlight,
                                Color.Transparent,
                            ),
                        ),
                    ),
            )
        }

        // ---- 选中滑块（在按钮下层）----
        val indicatorBrush = when {
            !GlassVisuals.tabIndicatorIsGradient(glassMode) ->
                // lite 档：实心白（或深色实心），不加渐变折射
                androidx.compose.ui.graphics.SolidColor(if (dark) CCDarkColor.TabPillTop else Color(0xFFF8F9FE))
            dark -> Brush.verticalGradient(
                listOf(CCDarkColor.TabPillTop, CCDarkColor.TabPillBottom),
            )
            else -> Brush.verticalGradient(
                listOf(CCColor.TabPillTop, CCColor.TabPillBottom),
            )
        }
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(slotWidth)
                .height(CCGlass.ButtonHeight)
                .clip(shape)
                .background(indicatorBrush)
                .border(
                    width = 1.dp,
                    color = if (dark) CCDarkColor.TabPillBorder else CCColor.TabPillBorder,
                    shape = shape,
                ),
        )

        // ---- 顶部内高光：inset 0 1.5px 1px rgba(255,255,255,.96)（仅折射档）----
        if (GlassVisuals.drawsInnerHighlight(glassMode)) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .height(1.5.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color.Transparent, CCGlass.InnerHighlight, Color.Transparent),
                        ),
                    ),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, item ->
                TabBarItem(
                    item = item,
                    selected = index == selectedIndex,
                    dark = dark,
                    onClick = { onSelect(index) },
                    modifier = Modifier.width(slotWidth),
                )
            }
        }
    }
}

data class TabItem(
    val label: String,
    val icon: ImageVector,
)

@Composable
private fun TabBarItem(
    item: TabItem,
    selected: Boolean,
    dark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // app.css：未选中 #646b7d，选中 #4f46e5 + font-weight 650
    val tint = when {
        selected && dark -> CCDarkColor.Ink
        selected -> CCColor.TabActive
        dark -> CCDarkColor.Grey
        else -> CCColor.TabInactive
    }
    val interaction = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .height(CCGlass.ButtonHeight)
            .clip(RoundedCornerShape(CCRadius.Full))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.size(CCGlass.IconBoxWidth, CCGlass.IconBoxHeight),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = item.label,
                tint = tint,
                modifier = Modifier.size(21.dp),
            )
        }
        Text(
            text = item.label,
            color = tint,
            fontSize = 10.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
