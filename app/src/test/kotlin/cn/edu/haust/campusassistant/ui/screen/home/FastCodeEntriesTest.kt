package cn.edu.haust.campusassistant.ui.screen.home

import org.junit.Assert.*
import org.junit.Test

class FastCodeEntriesTest {
    @Test
    fun eightEntriesMatchReferenceCopyColorsAndDeepLinkOrder() {
        // apps/web/src/components/FastCodeModal.tsx at 2127f30.
        val expected = listOf(
            FastCodeEntry("tb-id", "淘宝 / 菜鸟身份码", "驿站扫码免开屏直达", "淘", 0xFFFF5000L,
                listOf(
                    "taobao://m.taobao.com/tbopen/index.html?h5Url=https%3A%2F%2Fpages-fast.m.taobao.com%2Fwow%2Fz%2Funiapp%2F1011717%2Flast-mile-fe%2Fend-collect-platform%2Fidentity-code%3Fx-ssr%3Dtrue",
                    "tbopen://m.taobao.com/tbopen/index.html?h5Url=https%3A%2F%2Fpages-fast.m.taobao.com%2Fwow%2Fz%2Funiapp%2F1011717%2Flast-mile-fe%2Fend-collect-platform%2Fidentity-code%3Fx-ssr%3Dtrue",
                    "https://pages-fast.m.taobao.com/wow/z/uniapp/1011717/last-mile-fe/end-collect-platform/identity-code?x-ssr=true",
                )),
            FastCodeEntry("pdd-id", "拼多多身份码", "多多驿站一键亮码", "拼", 0xFFE02E24L,
                listOf(
                    "pinduoduo://com.xunmeng.pinduoduo/mdkd/package?tab=ID_CODE&entry_source=11&refer_page_name=login&refer_page_sn=10169",
                    "pinduoduo://com.xunmeng.pinduoduo/mdkd/package?tab=ID_CODE&entry_source=11",
                    "pinduoduo://com.xunmeng.pinduoduo/mdkd/package",
                    "https://m.pinduoduo.net/mdkd/package?entry_source=18&extra_params=from_wx_jump%3D1&p_channel=0",
                )),
            FastCodeEntry("tb-orders", "淘宝待收货", "物流与取件码", "淘", 0xFFFF5000L,
                listOf(
                    "taobao://m.taobao.com/tbopen/index.html?action=ali.open.nav&h5Url=https%3A%2F%2Fh5.m.taobao.com%2Fawp%2Fmtb%2Folist.htm%3FtabCode%3DwaitConfirm",
                    "tbopen://m.taobao.com/tbopen/index.html?action=ali.open.nav&h5Url=https%3A%2F%2Fh5.m.taobao.com%2Fawp%2Fmtb%2Folist.htm%3FtabCode%3DwaitConfirm",
                    "https://h5.m.taobao.com/awp/mtb/olist.htm?tabCode=waitConfirm",
                )),
            FastCodeEntry("pdd-orders", "拼多多待收货", "订单与包裹", "拼", 0xFFE02E24L,
                listOf(
                    "pinduoduo://com.xunmeng.pinduoduo/orders.html?status=wait_receive",
                    "pinduoduo://com.xunmeng.pinduoduo/orders.html",
                    "https://mobile.yangkeduo.com/orders.html",
                )),
            FastCodeEntry("jd-orders", "京东订单", "快递与签收", "京", 0xFFE1251BL,
                listOf(
                    "openjd://virtual?params=%7B%22category%22%3A%22jump%22%2C%22des%22%3A%22orderlist%22%7D",
                    "openapp.jdmobile://",
                    "https://order.jd.com/center/list.action",
                )),
            FastCodeEntry("dy-orders", "抖音订单", "主版 / 极速版", "抖", 0xFF111827L,
                listOf(
                    "snssdk1128://ecom_order_list",
                    "snssdk2329://ecom_order_list",
                )),
            FastCodeEntry("ks-orders", "快手订单", "主版 / 极速版", "快", 0xFFFF4906L,
                listOf(
                    "kwai://webview?url=https%3A%2F%2Fapp.kwaixiaodian.com%2Fpage%2Fkwaishop-trade-order-list-app%3FlayoutType%3D4%26hyId%3DkwaishopOrder",
                    "ksnebula://webview?url=https%3A%2F%2Fapp.kwaixiaodian.com%2Fpage%2Fkwaishop-trade-order-list-app%3FlayoutType%3D4%26hyId%3DkwaishopOrder",
                    "https://app.kwaixiaodian.com/page/kwaishop-trade-order-list-app?layoutType=4&hyId=kwaishopOrder",
                )),
            FastCodeEntry("dw-orders", "得物订单", "买家待收货", "得", 0xFF00C2C7L,
                listOf(
                    "dewuapp://m.dewu.com/router/order/buyer/orderList?tabId=0",
                    "https://m.dewu.com/",
                )),
        )
        assertEquals(expected.take(2), FastCodeEntries.IDENTITY_CODES)
        assertEquals(expected.drop(2), FastCodeEntries.ORDER_ENTRIES)
        assertEquals(expected, FastCodeEntries.ALL)
    }

    @Test
    fun launchContinuesOnRejectedUrlsAndStopsOnFirstSuccess() {
        val entry = FastCodeEntries.IDENTITY_CODES[1]
        val called = mutableListOf<String>()
        assertTrue(FastCodeEntries.launch(entry) { url ->
            called += url
            when (called.size) {
                1 -> error("no Activity can handle this scheme")
                2 -> false
                else -> true
            }
        })
        assertEquals(entry.urls.take(3), called)
    }

    @Test
    fun launchTriesEveryFallbackBeforeReportingTheExactFailureCopy() {
        val entry = FastCodeEntries.IDENTITY_CODES.first()
        val called = mutableListOf<String>()
        assertFalse(FastCodeEntries.launch(entry) { called += it; false })
        assertEquals(entry.urls, called)
        assertEquals("未检测到对应 App，无法打开「淘宝 / 菜鸟身份码」", FastCodeEntries.notFoundToast(entry))
        assertEquals("当前环境暂不支持唤起外部应用", FastCodeEntries.NO_EXTERNAL_TOAST)
    }
}
