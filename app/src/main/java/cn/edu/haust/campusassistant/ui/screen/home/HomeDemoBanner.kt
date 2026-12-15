package cn.edu.haust.campusassistant.ui.screen.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.design.component.clickableNoRipple
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCThemeColor

@Composable
internal fun HomeDemoBanner(showTip: Boolean, login: () -> Unit) {
    val dark = LocalIsDark.current
    val round = RoundedCornerShape(14.dp)
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth().background(CCThemeColor.irisTint, round).border(1.dp, CCThemeColor.iris.copy(alpha = .16f), round)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("当前为演示模式，绑定校园账号后查看实时数据", Modifier.weight(1f),
                fontSize = 12.sp, lineHeight = 17.sp, color = if (dark) CCDarkColor.Slate else CCColor.Slate)
            Text("去登录",
                Modifier.clip(RoundedCornerShape(28.dp)).background(CCThemeColor.iris)
                    .clickableNoRipple(onClick = login).padding(horizontal = 12.dp, vertical = 6.dp),
                color = androidx.compose.ui.graphics.Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        if (showTip) Text("点这里随时登录你的校园账号，当前可先用示例数据体验全部卡片",
            Modifier.align(Alignment.End).background(if (dark) CCDarkColor.Chip else CCColor.Chip, round)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            fontSize = 11.sp, color = if (dark) CCDarkColor.Grey else CCColor.Grey)
    }
}
