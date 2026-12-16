package cn.edu.haust.campusassistant.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.design.component.CCShimmerBox
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCRadius
import cn.edu.haust.campusassistant.core.design.token.CCShadow
import cn.edu.haust.campusassistant.core.design.token.CCSpace
import cn.edu.haust.campusassistant.ui.state.EmptyReason
import cn.edu.haust.campusassistant.ui.state.ErrorReason

@Composable
fun LoadingSkeleton() {
    val dark = LocalIsDark.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(CCSpace.CardGap),
    ) {
        CCShimmerBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(152.dp),
            shape = RoundedCornerShape(CCRadius.Card),
        )
        Spacer(Modifier.height(4.dp))
        repeat(5) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(76.dp)
                    .clip(RoundedCornerShape(CCRadius.Card))
                    .background(if (dark) CCDarkColor.Card else CCColor.Card),
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    CCShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.45f)
                            .height(16.dp),
                        shape = RoundedCornerShape(4.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    CCShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.7f)
                            .height(12.dp),
                        shape = RoundedCornerShape(4.dp),
                    )
                }
            }
        }
    }
}

/**
 * 空状态 —— 契约 §5.1：**必须说明是哪种空**，不能只说「暂无数据」。
 */
@Composable
fun EmptyState(reason: EmptyReason) {
    val (title, desc) = when (reason) {
        EmptyReason.NO_DATA -> "还没有站点数据" to "数据源可能在同步中，稍后下拉刷新看看"
        EmptyReason.FILTERED_OUT -> "当前筛选下没有站点" to "试试切回「全部」，或者放宽筛选条件"
        EmptyReason.NOT_CONNECTED -> "该运营商暂未接入" to "这台设备所在的平台还没有数据源，接入后会出现在这里"
    }
    CenteredMessage(icon = "○", title = title, desc = desc)
}

/**
 * 错误态 —— 契约 §5.1 / §5.2：必须区分原因，不能一句「加载失败」了事。
 */
@Composable
fun ErrorState(reason: ErrorReason) {
    val (title, desc) = when (reason) {
        ErrorReason.NETWORK -> "网络连不上" to "检查一下网络再重试；已缓存的数据会先显示"
        ErrorReason.UNAUTHORIZED -> "设备凭证失效" to "需要重新注册设备，请重启 App"
        ErrorReason.FORBIDDEN -> "没有访问权限" to "这个账号看不到该数据，换个筛选试试"
        ErrorReason.NOT_FOUND -> "内容不存在" to "站点可能已下线"
        ErrorReason.RATE_LIMITED -> "请求太频繁" to "稍等几秒再试"
        ErrorReason.SERVER -> "服务端暂时出错" to "已保留旧数据；过一会儿再刷新"
        ErrorReason.UNKNOWN -> "加载失败" to "原因未知，请稍后重试"
    }
    CenteredMessage(icon = "!", title = title, desc = desc)
}

@Composable
private fun CenteredMessage(icon: String, title: String, desc: String) {
    val dark = LocalIsDark.current
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 40.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .then(
                        if (dark) Modifier else Modifier.shadow(
                            elevation = CCShadow.CardElevation,
                            shape = RoundedCornerShape(CCRadius.Card),
                            ambientColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                            spotColor = CCShadow.VioletGrey.copy(alpha = CCShadow.CardAlpha),
                        )
                    )
                    .clip(RoundedCornerShape(CCRadius.Card))
                    .background(if (dark) CCDarkColor.Card else CCColor.Card),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = icon,
                    fontSize = 22.sp,
                    color = if (dark) CCDarkColor.Grey else CCColor.Grey,
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = title,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (dark) CCDarkColor.Ink else CCColor.Ink,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = desc,
                fontSize = 13.sp,
                color = if (dark) CCDarkColor.Grey else CCColor.Grey,
                textAlign = TextAlign.Center,
                lineHeight = 19.sp,
            )
        }
    }
}
