package cn.edu.haust.campusassistant.ui.screen.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 对齐原仓 kaiyuan-3d-models.ts:15-26,174-180 的分包/pitch 可见性规则。 */
class KaiyuanModelTest {
    @Test fun `evening is dark only and outdoor is dark or mid zoom`() {
        assertTrue(KaiyuanModel.EVENING.visible(18.0, dark = true))
        assertFalse(KaiyuanModel.EVENING.visible(18.0, dark = false))
        assertTrue(KaiyuanModel.OUTDOOR.visible(15.0, dark = true))
        assertFalse(KaiyuanModel.OUTDOOR.visible(15.7, dark = false))
        assertTrue(KaiyuanModel.OUTDOOR.visible(15.8, dark = false))
    }

    @Test fun `mid and close LOD thresholds match upstream`() {
        assertFalse(KaiyuanModel.CLOSEUP.visible(15.79, dark = false))
        assertTrue(KaiyuanModel.CLOSEUP.visible(15.8, dark = false))
        assertFalse(KaiyuanModel.JIA.visible(16.29, dark = false))
        assertTrue(KaiyuanModel.JIA.visible(16.3, dark = false))
        assertTrue(KaiyuanModel.JING.visible(16.3, dark = false))
        assertTrue(KaiyuanModel.QIAN.visible(16.3, dark = false))
    }

    @Test fun `overview packages stay visible at all zooms`() {
        for (model in listOf(KaiyuanModel.WATER, KaiyuanModel.BUILDINGS, KaiyuanModel.LANDMARKS,
            KaiyuanModel.SPORTS, KaiyuanModel.SQUARE, KaiyuanModel.FACADES, KaiyuanModel.LANDSCAPE)) {
            assertTrue(model.name, model.visible(10.0, dark = false))
        }
    }
}