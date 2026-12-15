package top.qianze.campus.feature.notices

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import top.qianze.campus.core.design.component.CCEmpty
import top.qianze.campus.core.design.component.CCPageHeader
import top.qianze.campus.core.design.component.SolidCard
import top.qianze.campus.core.design.theme.LocalIsDark
import top.qianze.campus.core.design.token.CCColor
import top.qianze.campus.core.design.token.CCDarkColor
import top.qianze.campus.core.design.token.CCThemeColor
import top.qianze.campus.core.design.token.CCSpace

/**
 * 校园卡页 —— 逐条翻译 `Subs.tsx:271-299` 的 `CardPage`。
 *
 * ## 结构
 * ```
 * SubShell（PageHeader：标题「校园卡」、副标题「余额 ¥x」/「暂无数据」、eyebrow「CAMPUS CARD」、刷新、返回）
 *   .card（padding 24、居中）
 *     small「账户余额」/「还没有读到余额」
 *     div（42sp/650/brand）「¥86.40」/「暂无数据」
 *     small「上次同步 11:25」/「点右上角刷新重试 · 学校卡片服务偶尔返回「-元」」
 *   p.footer-note「数据来自 i 科大首页卡片，只读，不发起任何支付」
 * ```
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
    val scope = androidx.compose.runtime.rememberCoroutineScope()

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
    val grey = if (dark) CCDarkColor.Grey else CCColor.Grey
    val brand = CCThemeColor.iris

    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.padding(horizontal = CCSpace.Side, vertical = 12.dp)) {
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
            )
        }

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
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(state.error.orEmpty(), color = CCThemeColor.chargingText, fontSize = 13.sp)
                        if (state.authRequired) {
                            TextButton(onClick = onRequestSchoolLogin) { Text("登录科大 VPN 后重试") }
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
                    if (state.busy && state.info?.balance == null) {
                        CircularProgressIndicator(
                            modifier = Modifier.height(38.dp),
                            strokeWidth = 2.dp,
                            color = brand,
                        )
                    } else {
                        Text(
                            text = cardBalanceText(state.info),
                            fontSize = 42.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (state.info?.balance != null) brand else grey,
                            lineHeight = 46.sp,
                            textAlign = TextAlign.Center,
                        )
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
                )
            }

            Text(
                text = "数据来自 i 科大首页卡片，只读，不发起任何支付",
                fontSize = 11.5.sp,
                color = grey,
                modifier = Modifier.padding(vertical = 10.dp),
            )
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
