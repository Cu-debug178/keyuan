package cn.edu.haust.campusassistant.core.common

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 外部链接白名单回归（对齐参考端 `SchoolBrowserPlugin.java:2320-2343`，v0.3.5 新增）。 */
class ExternalUrlPolicyTest {

    @Test
    fun `all 15 v0_3_5 external schemes are allowed case-insensitively`() {
        val urls = listOf(
            "http://example.com", "HTTPS://example.com/path",
            "androidamap://route?sourceApplication=campus",
            "baidumap://map/direction",
            "geo:34.6,112.4",
            "taobao://m.taobao.com/tbopen/index.html",
            "TBOPEN://m.taobao.com/tbopen/index.html",
            "pinduoduo://com.xunmeng.pinduoduo/mdkd/package",
            "openjd://virtual?params=%7B%7D",
            "openapp.JDMobile://virtual?params=1",
            "snssdk1128://ecom_order_list",
            "snssdk2329://ecom_order_list",
            "kwai://webview?url=x",
            "ksnebula://webview?url=x",
            "dewuapp://m.dewu.com/router/order/buyer/orderList?tabId=0",
        )
        urls.forEach { assertTrue("应放行: $it", ExternalUrlPolicy.isAllowedExternalUrl(it)) }
    }

    @Test
    fun `dangerous or unknown schemes are rejected`() {
        val blocked = listOf(
            "javascript:alert(1)",
            "file:///etc/passwd",
            "intent://scan/#Intent;scheme=zxing;end",
            "content://com.example/data",
            "weixin://scanqrcode",
            "weixin://dl/business/?appid=wx123",
            "",
            "   ",
        )
        blocked.forEach { assertFalse("应拒绝: $it", ExternalUrlPolicy.isAllowedExternalUrl(it)) }
        assertFalse(ExternalUrlPolicy.isAllowedExternalUrl(null))
    }

    @Test
    fun `wechat mini program deep link requires exact 16-char appid`() {
        assertTrue(ExternalUrlPolicy.isAllowedOpenExternal("weixin://dl/business/?appid=wx1234567890abcdef"))
        assertTrue(ExternalUrlPolicy.isAllowedMiniProgram("weixin://dl/business/?appid=wx1234567890abcdef"))

        val bad = listOf(
            "weixin://dl/business/?appid=wx1234567890abcde", // 15 位
            "weixin://dl/business/?appid=wx1234567890abcdefg", // 17 位
            "weixin://dl/business/?appid=wx1234567890abcde-", // 非法字符
            "weixin://dl/business/?appid=ab1234567890abcdef", // 非 wx 前缀
            "weixin://dl/business/?appid=wx1234567890abcdef&extra=1",
            "weixin://scanqrcode",
            null,
        )
        bad.forEach { assertFalse("应拒绝: $it", ExternalUrlPolicy.isAllowedOpenExternal(it)) }
    }

    @Test
    fun `openExternal accepts allowed schemes and valid mini program only`() {
        assertTrue(ExternalUrlPolicy.isAllowedOpenExternal("https://github.com/a/b"))
        assertTrue(ExternalUrlPolicy.isAllowedOpenExternal("taobao://m.taobao.com/tbopen/index.html"))
        assertFalse(ExternalUrlPolicy.isAllowedOpenExternal("weixin://scanqrcode"))
        assertFalse(ExternalUrlPolicy.isAllowedOpenExternal(null))
    }
}
