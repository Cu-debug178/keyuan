package cn.edu.haust.campusassistant.feature.notices

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jsoup.Jsoup
import cn.edu.haust.campusassistant.core.database.Snapshots
import cn.edu.haust.campusassistant.core.network.CampusHttpClient
import cn.edu.haust.campusassistant.core.network.CampusCardPage

/**
 * 校园卡余额视图（对应 `card.ts:51-66` 的 `fetchCard` 返回值 + `adapters.ts:703-706` 的 `cardView`）。
 *
 * @property balance 余额字符串（如「86.40」）；null = 没读到（不编造 0）
 * @property fetchedAt ISO 时间戳或毫秒；UI 显示「上次同步 HH:mm」
 * @property stale 本次刷新失败、展示的是本地缓存（契约 §5 的叠加态）
 */
data class CardInfo(
    val balance: String? = null,
    val fetchedAt: Long = 0L,
    val stale: Boolean = false,
)

data class CardUiState(
    val info: CardInfo? = null,
    val busy: Boolean = false,
    val error: String? = null,
    /** 需要登录科大 VPN（`CardFetchResult.Auth`）。 */
    val authRequired: Boolean = false,
    /** 本机缓存是否可用（离线打开卡片页时非空）。 */
    val hasCache: Boolean = false,
)

/** 校园卡抓取结果（对应 `card.ts:51-66` 的三种失败码）。 */
sealed class CardFetchResult {
    data class Success(val info: CardInfo) : CardFetchResult()
    /** `NO_SESSION`：登录失效。 */
    data object Auth : CardFetchResult()
    /** `CARD_DATA_UNAVAILABLE`：页面加载成功但没有有效余额。 */
    data class Unavailable(val message: String) : CardFetchResult()
    /** 网络失败（超时 / DNS / 5xx）。 */
    data class Network(val message: String) : CardFetchResult()
}

/**
 * 校园卡余额解析（对齐 `card.ts:10-66` 的 `EXTRACT_JS` 正则与判定）。
 *
 * 当调用方提供渲染器时从 DOM 读余额。静态 HTML 回退也使用同一组匹配规则。
 */
object CardParser {
    /** `card.ts:8` 的 `URL_INDEX`。 */
    const val URL_INDEX = "https://i-haust-edu-cn-s.haust.edu.cn/main.html#/Index"

    /** `card.ts:15-18` 的两条正则（校园卡余额优先，其次裸余额）。 */
    private val BALANCE_PATTERNS = listOf(
        Regex("校园卡[\\s\\S]{0,30}?余额[：:\\s]*([\\d]+(?:\\.[\\d]+)?)\\s*元"),
        Regex("余额[：:\\s]*([\\d]+(?:\\.[\\d]+)?)\\s*元"),
    )

    /** `card.ts:36-38` 的登录判定。 */
    fun isLoginUrl(url: String): Boolean =
        Regex("loginExt|cas(?:-haust-edu-cn-s)?\\.haust\\.edu\\.cn|vpn\\.haust\\.edu\\.cn|auth\\.htm|passport", RegexOption.IGNORE_CASE)
            .containsMatchIn(url)

    /** `card.ts:13` 的登录特征：正文或 URL 命中即视为未登录。 */
    fun isLoginHtml(url: String, text: String): Boolean =
        isLoginUrl(url) || Regex("统一身份认证|统一认证|用户登录|忘记密码").containsMatchIn(text)

    /**
     * 从 HTML 里抽余额。
     *
     * @return 解析结果；`balance == null` 表示页面打开了但没有余额（`CARD_DATA_UNAVAILABLE`）。
     */
    fun parse(html: String, finalUrl: String): CardFetchResult {
        val doc = Jsoup.parse(html, finalUrl)
        val text = doc.body()?.text().orEmpty()
        if (isLoginHtml(finalUrl, text)) return CardFetchResult.Auth
        val context = Regex("校园卡").find(text)?.let { m ->
            text.substring(m.range.first, minOf(text.length, m.range.first + 60)).replace(Regex("\\s+"), " ").trim()
        }.orEmpty()
        val balance = BALANCE_PATTERNS.firstNotNullOfOrNull { re -> re.find(text)?.groupValues?.get(1) }
        if (balance == null) {
            return CardFetchResult.Unavailable(
                if (context.isBlank()) "校园卡页面未返回有效余额" else "校园卡页面未返回有效余额（$context）",
            )
        }
        return CardFetchResult.Success(
            CardInfo(balance = balance, fetchedAt = System.currentTimeMillis(), stale = false),
        )
    }
}

/**
 * 校园卡仓库（对应 `App.tsx:1001-1004` 的 `data.card()` + `cardView`）。
 *
 * - 缓存落 Room [Snapshots]（键 `card`），离线打开卡片页显示上次余额并标 stale；
 * - 认证失效时不覆盖缓存，UI 提示登录科大 VPN；
 * - 只读：**不发起任何支付 / 圈存请求**（`Subs.tsx:296` 的 footer 说明）。
 */
class CardRepository(
    private val http: CampusHttpClient,
    private val snapshots: Snapshots,
    private val webFetcher: (suspend () -> CampusCardPage)? = null,
) {
    private val session = Mutex()
    private val _state = MutableStateFlow(CardUiState())
    val state: StateFlow<CardUiState> = _state.asStateFlow()

    suspend fun loadCached() = withContext(Dispatchers.IO) {
        val cached = snapshots.load(KEY_CARD)?.let(::decode) ?: return@withContext
        _state.update { it.copy(info = cached, hasCache = true) }
    }

    suspend fun refresh() = session.withLock { withContext(Dispatchers.IO) {
        val previous = _state.value.info ?: snapshots.load(KEY_CARD)?.let(::decode)
        _state.update { it.copy(busy = true, error = null, authRequired = false) }
        val result = try {
            when (val page = webFetcher?.invoke()) {
                is CampusCardPage.Balance -> CardFetchResult.Success(CardInfo(page.value, System.currentTimeMillis()))
                CampusCardPage.LoginRequired -> CardFetchResult.Auth
                CampusCardPage.Unavailable -> CardFetchResult.Unavailable("校园卡页面未返回有效余额")
                null -> {
                    val response = http.get(CardParser.URL_INDEX, timeoutMs = 12_000L)
                    if (response.status !in 200..299) {
                        CardFetchResult.Network("校园卡页面加载失败（HTTP ${response.status}）")
                    } else {
                        CardParser.parse(response.body, response.finalUrl)
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            _state.update { it.copy(busy = false) }
            throw cancelled
        } catch (_: Exception) {
            CardFetchResult.Network("校园卡页面加载失败，请检查网络后重试")
        }

        when (result) {
            is CardFetchResult.Success -> {
                snapshots.save(KEY_CARD, encode(result.info))
                _state.update {
                    it.copy(info = result.info, busy = false, error = null, authRequired = false, hasCache = true)
                }
            }
            CardFetchResult.Auth -> _state.update {
                it.copy(
                    busy = false,
                    authRequired = true,
                    info = previous?.copy(stale = previous.balance != null),
                    error = "校园卡登录已失效，请先完成统一身份认证",
                )
            }
            is CardFetchResult.Unavailable -> _state.update {
                it.copy(
                    busy = false,
                    info = previous?.copy(stale = previous.balance != null),
                    error = result.message,
                )
            }
            is CardFetchResult.Network -> _state.update {
                it.copy(
                    busy = false,
                    info = previous?.copy(stale = previous.balance != null),
                    error = result.message,
                )
            }
        }
    } }

    suspend fun clearCache() = session.withLock {
        withContext(Dispatchers.IO) {
            snapshots.remove(KEY_CARD)
            _state.value = CardUiState()
        }
    }

    private fun encode(info: CardInfo): String =
        """{"balance":${info.balance?.let { "\"$it\"" } ?: "null"},"fetchedAt":${info.fetchedAt}}"""

    private fun decode(raw: String): CardInfo? = runCatching {
        val obj = Json.parseToJsonElement(raw).jsonObject
        val balance = obj["balance"]?.jsonPrimitive?.contentOrNull?.takeIf { it != "null" }
        val at = obj["fetchedAt"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
        CardInfo(balance = balance, fetchedAt = at, stale = false)
    }.getOrNull()

    companion object {
        const val KEY_CARD = "card"
    }
}

/** 余额展示（`Subs.tsx:280-294`）：有余额 `¥86.40`，无余额「暂无数据」。 */
fun cardBalanceText(info: CardInfo?): String =
    info?.balance?.takeIf { it.isNotBlank() }?.let { "¥$it" } ?: "暂无数据"

/** 上次同步文案（`Subs.tsx:279-280` 的 `HH:mm`）。 */
fun cardSyncText(info: CardInfo?): String {
    if (info == null || info.balance.isNullOrBlank()) return "点右上角刷新重试 · 学校卡片服务偶尔返回「-元」"
    val at = info.fetchedAt
    if (at <= 0L) return "上次同步 —"
    val time = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).toLocalTime()
    return "上次同步 %02d:%02d".format(time.hour, time.minute)
}

/** 余额卡的小标题（`Subs.tsx:290`）：有余额「账户余额」，否则「还没有读到余额」。 */
fun cardBalanceEyebrow(info: CardInfo?): String =
    if (info?.balance.isNullOrBlank()) "还没有读到余额" else "账户余额"
