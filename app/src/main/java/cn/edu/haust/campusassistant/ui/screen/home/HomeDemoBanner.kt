package cn.edu.haust.campusassistant.ui.screen.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.design.component.clickablePressable
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCThemeColor

@Composable
internal fun HomeDemoBanner(showTip: Boolean, login: () -> Unit) {
    val dark = LocalIsDark.current
    val haptics = LocalHaptics.current
    val density = LocalDensity.current
    val round = RoundedCornerShape(14.dp)
    val cardBg = if (dark) CCDarkColor.Card else CCColor.Card
    val hairline = if (dark) CCDarkColor.Hairline else CCColor.Hairline
    val iris = CCThemeColor.iris
    val bannerBg = iris.copy(alpha = 0.10f).compositeOver(cardBg)
    val bannerBorder = iris.copy(alpha = 0.26f).compositeOver(hairline)
    val ink = if (dark) CCDarkColor.Ink else CCColor.Ink
    val ground = if (dark) CCDarkColor.Ground else CCColor.Ground
    val slideOffsetPx = with(density) { 6.dp.roundToPx() }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(bannerBg, round)
                .border(1.dp, bannerBorder, round)
                .padding(start = 14.dp, top = 10.dp, end = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "当前为演示模式，绑定校园账号后查看实时数据",
                modifier = Modifier.weight(1f),
                fontSize = 12.sp,
                lineHeight = 17.4.sp,
                fontWeight = FontWeight.Medium,
                color = ink,
            )
            Text(
                text = "去登录",
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(iris)
                    .clickablePressable {
                        haptics.light()
                        login()
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                color = if (dark) CCDarkColor.BrandInk else Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        AnimatedVisibility(
            visible = showTip,
            enter = fadeIn(tween(220)) + slideInVertically(tween(220)) { slideOffsetPx },
            exit = fadeOut(tween(160)),
            modifier = Modifier.align(Alignment.End),
        ) {
            Box(modifier = Modifier.widthIn(max = 280.dp)) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-24).dp, y = (-5).dp)
                        .size(10.dp)
                        .rotate(45f)
                        .background(ink),
                )
                Box(
                    modifier = Modifier
                        .shadow(
                            elevation = 8.dp,
                            shape = RoundedCornerShape(12.dp),
                            ambientColor = Color(0x2E000000),
                            spotColor = Color(0x2E000000),
                        )
                        .clip(RoundedCornerShape(12.dp))
                        .background(ink)
                        .padding(horizontal = 13.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = "点这里随时登录你的校园账号，当前可先用示例数据体验全部卡片",
                        fontSize = 12.sp,
                        lineHeight = 17.4.sp,
                        color = ground,
                    )
                }
            }
        }
    }
}
