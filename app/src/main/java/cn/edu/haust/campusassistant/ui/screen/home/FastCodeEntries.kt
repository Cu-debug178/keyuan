package cn.edu.haust.campusassistant.ui.screen.home

/**
 * 取件快码条目 —— 逐字翻译参考端 `apps/web/src/components/FastCodeModal.tsx:7-115`。
 *
 * 纯数据 + 纯函数，无 Android 依赖，便于 JVM 单测直接断言「URL 顺序 / 条数 / scheme」。
 * 打开动作由 UI 层 [FastCodeModal] 依次调用 `onOpenExternal`，任一成功即停止。
 */
data class FastCodeEntry(
    val id: String,
    val title: String,
    val sub: String,
    val badge: String,
    /** 徽标底色（浅色令牌；深色下同一色值也用于徽标底） */
    val accentHex: Long,
    val urls: List<String>,
)

object FastCodeEntries {

    /** 顶部 2 枚身份码（`FastCodeModal.tsx:16-42`）。 */
    val IDENTITY_CODES: List<FastCodeEntry> = listOf(
        FastCodeEntry(
            id = "tb-id",
            title = "淘宝 / 菜鸟身份码",
            sub = "驿站扫码免开屏直达",
            badge = "淘",
            accentHex = 0xFFFF5000,
            urls = listOf(
                "taobao://m.taobao.com/tbopen/index.html?h5Url=https%3A%2F%2Fpages-fast.m.taobao.com%2Fwow%2Fz%2Funiapp%2F1011717%2Flast-mile-fe%2Fend-collect-platform%2Fidentity-code%3Fx-ssr%3Dtrue",
                "tbopen://m.taobao.com/tbopen/index.html?h5Url=https%3A%2F%2Fpages-fast.m.taobao.com%2Fwow%2Fz%2Funiapp%2F1011717%2Flast-mile-fe%2Fend-collect-platform%2Fidentity-code%3Fx-ssr%3Dtrue",
                "https://pages-fast.m.taobao.com/wow/z/uniapp/1011717/last-mile-fe/end-collect-platform/identity-code?x-ssr=true",
            ),
        ),
        FastCodeEntry(
            id = "pdd-id",
            title = "拼多多身份码",
            sub = "多多驿站一键亮码",
            badge = "拼",
            accentHex = 0xFFE02E24,
            urls = listOf(
                "pinduoduo://com.xunmeng.pinduoduo/mdkd/package?tab=ID_CODE&entry_source=11&refer_page_name=login&refer_page_sn=10169",
                "pinduoduo://com.xunmeng.pinduoduo/mdkd/package?tab=ID_CODE&entry_source=11",
                "pinduoduo://com.xunmeng.pinduoduo/mdkd/package",
                "https://m.pinduoduo.net/mdkd/package?entry_source=18&extra_params=from_wx_jump%3D1&p_channel=0",
            ),
        ),
    )

    /** 下方 6 枚订单直达（`FastCodeModal.tsx:44-115`）。 */
    val ORDER_ENTRIES: List<FastCodeEntry> = listOf(
        FastCodeEntry(
            id = "tb-orders",
            title = "淘宝待收货",
            sub = "物流与取件码",
            badge = "淘",
            accentHex = 0xFFFF5000,
            urls = listOf(
                "taobao://m.taobao.com/tbopen/index.html?action=ali.open.nav&h5Url=https%3A%2F%2Fh5.m.taobao.com%2Fawp%2Fmtb%2Folist.htm%3FtabCode%3DwaitConfirm",
                "tbopen://m.taobao.com/tbopen/index.html?action=ali.open.nav&h5Url=https%3A%2F%2Fh5.m.taobao.com%2Fawp%2Fmtb%2Folist.htm%3FtabCode%3DwaitConfirm",
                "https://h5.m.taobao.com/awp/mtb/olist.htm?tabCode=waitConfirm",
            ),
        ),
        FastCodeEntry(
            id = "pdd-orders",
            title = "拼多多待收货",
            sub = "订单与包裹",
            badge = "拼",
            accentHex = 0xFFE02E24,
            urls = listOf(
                "pinduoduo://com.xunmeng.pinduoduo/orders.html?status=wait_receive",
                "pinduoduo://com.xunmeng.pinduoduo/orders.html",
                "https://mobile.yangkeduo.com/orders.html",
            ),
        ),
        FastCodeEntry(
            id = "jd-orders",
            title = "京东订单",
            sub = "快递与签收",
            badge = "京",
            accentHex = 0xFFE1251B,
            urls = listOf(
                "openjd://virtual?params=%7B%22category%22%3A%22jump%22%2C%22des%22%3A%22orderlist%22%7D",
                "openapp.jdmobile://",
                "https://order.jd.com/center/list.action",
            ),
        ),
        FastCodeEntry(
            id = "dy-orders",
            title = "抖音订单",
            sub = "主版 / 极速版",
            badge = "抖",
            accentHex = 0xFF111827,
            urls = listOf(
                "snssdk1128://ecom_order_list",
                "snssdk2329://ecom_order_list",
            ),
        ),
        FastCodeEntry(
            id = "ks-orders",
            title = "快手订单",
            sub = "主版 / 极速版",
            badge = "快",
            accentHex = 0xFFFF4906,
            urls = listOf(
                "kwai://webview?url=https%3A%2F%2Fapp.kwaixiaodian.com%2Fpage%2Fkwaishop-trade-order-list-app%3FlayoutType%3D4%26hyId%3DkwaishopOrder",
                "ksnebula://webview?url=https%3A%2F%2Fapp.kwaixiaodian.com%2Fpage%2Fkwaishop-trade-order-list-app%3FlayoutType%3D4%26hyId%3DkwaishopOrder",
                "https://app.kwaixiaodian.com/page/kwaishop-trade-order-list-app?layoutType=4&hyId=kwaishopOrder",
            ),
        ),
        FastCodeEntry(
            id = "dw-orders",
            title = "得物订单",
            sub = "买家待收货",
            badge = "得",
            accentHex = 0xFF00C2C7,
            urls = listOf(
                "dewuapp://m.dewu.com/router/order/buyer/orderList?tabId=0",
                "https://m.dewu.com/",
            ),
        ),
    )

    /** 全部条目（身份码在前、订单在后），供回归测试遍历。 */
    val ALL: List<FastCodeEntry> = IDENTITY_CODES + ORDER_ENTRIES

    /**
     * 逐条尝试打开（`FastCodeModal.tsx:140-154`）：
     * 依次调用 [tryOpen]，首个返回 true 的 URL 即成功；全部失败返回 false。
     * 抽成纯函数便于 JVM 断言「失败继续 / 成功即停」。
     */
    fun launch(
        entry: FastCodeEntry,
        tryOpen: (String) -> Boolean,
    ): Boolean {
        for (url in entry.urls) {
            if (runCatching { tryOpen(url) }.getOrDefault(false)) return true
        }
        return false
    }

    /** 全部失败时的 toast 文案（`FastCodeModal.tsx:153`）。 */
    fun notFoundToast(entry: FastCodeEntry): String =
        "未检测到对应 App，无法打开「${entry.title}」"

    /** 无外部打开能力时的 toast（`FastCodeModal.tsx:143`）。 */
    const val NO_EXTERNAL_TOAST = "当前环境暂不支持唤起外部应用"
}
