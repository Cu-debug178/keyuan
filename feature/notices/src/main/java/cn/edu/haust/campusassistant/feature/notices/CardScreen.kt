package cn.edu.haust.campusassistant.feature.notices

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import cn.edu.haust.campusassistant.core.design.component.CCEmpty
import cn.edu.haust.campusassistant.core.design.component.CCPageHeader
import cn.edu.haust.campusassistant.core.design.component.CCPullToRefresh
import cn.edu.haust.campusassistant.core.design.component.CCSecondaryButton
import cn.edu.haust.campusassistant.core.design.component.SolidCard
import cn.edu.haust.campusassistant.core.design.theme.LocalHaptics
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark
import cn.edu.haust.campusassistant.core.design.theme.LocalReducedMotion
import cn.edu.haust.campusassistant.core.design.token.CCColor
import cn.edu.haust.campusassistant.core.design.token.CCDarkColor
import cn.edu.haust.campusassistant.core.design.token.CCMotion
import cn.edu.haust.campusassistant.core.design.token.CCSpace
import cn.edu.haust.campusassistant.core.design.token.CCThemeColor

/**
 * 校园卡页 —— 逐条翻译 `Subs.tsx:271-299` 的 `CardPage`。
 *
 * ## 只读承诺
 * 本页只展示余额，没有任何支付 / 圈存 / 绑定动作（footer 明写）。
 * 认证失效时显示「登录科大 VPN 后重试」，不静默伪造余额。
 */
@Composable
fun CardScreen(
    repository: CardRepository,
    onBack: () -> Unit,
    onRequestSchoolLogin: () -> Unit,
) {
    val state by repository.state.collectAsState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        repository.loadCached()
        repository.refresh()
    }

    CardContent(
        state = state,
        onBack = onBack,
        onRefresh = { scope.launch { repository.refresh() } },
        onRequestSchoolLogin = onRequestSchoolLogin,
    )
}

/** 校园卡页的纯渲染层（数据与刷新全部注入）—— 生产由 [CardScreen] 接线，debug 预览页复用。 */
@Composable
fun CardContent(
    state: CardUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRequestSchoolLogin: () -> Unit,
) {
    val dark = LocalIsDark.current
    val reduced = LocalReducedMotion.current
    val haptics = LocalHaptics.current
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val brand = CCThemeColor.iris

    Column(modifier = Modifier.fillMaxSize()) {
        // 页头全宽出血，内部自带 16dp 横向内边距（见 CCPageHeader）
        CCPageHeader(
            title = "校园卡",
            subtitle = when {
                state.busy && state.info?.balance == null -> "正在读取余额…"
                state.info?.balance != null -> "余额 ${cardBalanceText(state.info)}"
                else -> "暂无数据"
            },
            subAbove = false,
            onBack = onBack,
            onRefresh = onRefresh,
            refreshBusy = state.busy,
        )

        CCPullToRefresh(
            refreshing = state.busy,
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = CCSpace.Side),
                verticalArrangement = Arrangement.spacedBy(CCSpace.CardGap),
            ) {
                // 认证失效 / 网络失败提示
                if (state.error != null) {
                    SolidCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(state.error.orEmpty(), color = CCThemeColor.chargingText, fontSize = 13.sp)
                            if (state.authRequired) {
                                CCSecondaryButton(
                                    text = "登录科大 VPN 后重试",
                                    fullWidth = false,
                                    onClick = {
                                        haptics.light()
                                        onRequestSchoolLogin()
                                    },
                                )
                            }
                        }
                    }
                }

                SolidCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = cardBalanceEyebrow(state.info),
                            fontSize = 12.sp,
                            color = grey,
                        )
                        Spacer(Modifier.height(10.dp))
                        val loadingBalance = state.busy && state.info?.balance == null
                        val balanceText = cardBalanceText(state.info)
                        Crossfade(
                            targetState = loadingBalance to balanceText,
                            animationSpec = tween(CCMotion.duration(220, reduced), easing = CCMotion.SpringEasing),
                            label = "card-balance-crossfade",
                        ) { (isLoading, display) ->
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(38.dp),
                                        strokeWidth = 2.dp,
                                        color = brand,
                                    )
                                } else {
                                    Text(
                                        text = display,
                                        fontSize = 42.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = brand,
                                        lineHeight = 46.sp,
                                        textAlign = TextAlign.Center,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = cardSyncText(state.info),
                            fontSize = 12.sp,
                            color = grey,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                // 契约 §5：有缓存但刷新失败 → 叠加态提示（非第四态）
                if (state.info?.stale == true) {
                    Text(
                        "当前显示的是上次读到的余额，刚才刷新失败。",
                        fontSize = 12.sp,
                        color = grey,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Text(
                    text = "数据来自 i 科大首页卡片，只读，不发起任何支付",
                    fontSize = 11.sp,
                    color = grey,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 26.dp, bottom = 12.dp),
                )
            }
        }
    }
}

/**
 * 校园卡页的空态（尚未读到任何余额且非加载中时，`Subs.tsx:291-294` 的「暂无数据」已由主卡承载；
 * 这里给「认证失败且无缓存」额外一个明确的说明）。
 */
@Composable
fun CardEmptyHint(authRequired: Boolean, modifier: Modifier = Modifier) {
    CCEmpty(
        title = if (authRequired) "需要登录科大 VPN" else "还没有读到余额",
        sub = if (authRequired) "完成统一身份认证后点右上角刷新。" else "点右上角刷新重试 · 学校卡片服务偶尔返回「-元」",
        modifier = modifier,
    )
}
