package top.qianze.campus.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 3D 地图 style 的回归测试。
 *
 * ## 为什么用字符串断言而不是解析 JSON
 * `org.json` 是 Android 平台类，在 JVM 单测里是空壳（所有方法抛
 * `"not mocked"`）。这与 `CampusMapData` 当初被重构成纯函数是同一个原因。
 * 所以这里直接对 [CampusMapStyle.build] 产出的 JSON **字符串**做包含/顺序断言 ——
 * 不依赖任何 Android 类，在 JVM 上稳定可跑。
 *
 * ## 守什么
 * MapLibre 不会因为少图层或顺序错而报错，只会**静默渲染成别的东西**：
 * - 少了 `building-contact-shadow` → 建筑像悬浮在空中
 * - `buildings-3d` 排到 `building-roofs` 之后 → 屋顶被楼体盖住
 * - `light` 缺失 → fill-extrusion 没立体感，整张图变平
 */
class CampusMapStyleTest {

    private fun minimalLayers(): Map<String, String> = mapOf(
        "campus" to """{"type":"FeatureCollection","features":[]}""",
        "green" to """{"type":"FeatureCollection","features":[]}""",
        "water" to """{"type":"FeatureCollection","features":[]}""",
        "surfaces" to """{"type":"FeatureCollection","features":[]}""",
        "roads" to """{"type":"FeatureCollection","features":[]}""",
        "buildings" to """{"type":"FeatureCollection","features":[]}""",
        "roofs" to """{"type":"FeatureCollection","features":[]}""",
    )

    private fun style(dark: Boolean = false): String =
        CampusMapStyle.build(dark = dark, layers = minimalLayers())

    @Test
    fun `style has version 8 and light`() {
        val s = style()
        assertTrue(s.contains("\"version\":8"))
        // 光照是 3D 立体感的来源
        assertTrue(s.contains("\"light\""))
        assertTrue(s.contains("\"anchor\":\"viewport\""))
        assertTrue(s.contains("\"intensity\":0.5"))
    }

    @Test
    fun `all seven geojson sources are registered`() {
        val s = style()
        listOf("campus", "green", "water", "surfaces", "roads", "buildings", "roofs")
            .forEach { assertTrue("缺少数据源 $it", s.contains("\"$it\":{\"type\":\"geojson\"")) }
        // buildings/roofs 必须 promoteId，否则 feature-state 选中高亮无法工作
        assertEquals(2, Regex("\"promoteId\":\"id\"").findAll(s).count())
    }

    @Test
    fun `layer order matches the reference`() {
        val s = style()
        // 完整顺序（`KaiyuanMap.tsx:120-206`）
        val expected = listOf(
            "bg",
            "campus-ground",
            "campus-outline",
            "paved-areas",
            "green-areas",
            "sport-outline",
            "water-areas",
            "shoreline",
            "roads-path-casing", "roads-path",
            "roads-campus-casing", "roads-campus",
            "roads-major-casing", "roads-major",
            "bridge-decks",
            "building-contact-shadow",
            "building-selected-halo",
            "building-selected-outline",
            "buildings-3d",
            "building-roofs",
        )
        // 逐个按出现位置递增来验证顺序（不做 JSON 解析）
        var lastIdx = -1
        for (id in expected) {
            val idx = s.indexOf("\"id\":\"$id\"")
            assertTrue("图层 $id 不存在", idx >= 0)
            assertTrue("图层 $id 顺序错误（应在 $lastIdx 之后，实际 $idx）", idx > lastIdx)
            lastIdx = idx
        }
    }

    @Test
    fun `buildings and roofs are fill-extrusion with vertical gradient`() {
        val s = style()
        // 两个 fill-extrusion 图层
        assertEquals(2, Regex("\"type\":\"fill-extrusion\"").findAll(s).count())
        // 都要有垂直渐变（3D 立体感）
        assertEquals(2, Regex("\"fill-extrusion-vertical-gradient\":true").findAll(s).count())
        // 屋顶必须有 base
        assertTrue(s.contains("\"fill-extrusion-base\""))
    }

    @Test
    fun `roads use double casing for all three kinds`() {
        val s = style()
        listOf("path", "campus", "major").forEach { kind ->
            assertTrue("缺少 roads-$kind-casing", s.contains("\"id\":\"roads-$kind-casing\""))
            assertTrue("缺少 roads-$kind", s.contains("\"id\":\"roads-$kind\""))
        }
    }

    @Test
    fun `sport track and pitch use the reference colors`() {
        val s = style()
        // `KaiyuanMap.tsx:139-146`：跑道红 #e2aba0、球场绿 #b2dec4
        assertTrue("跑道色应为 #e2aba0", s.contains("#e2aba0"))
        assertTrue("球场色应为 #b2dec4", s.contains("#b2dec4"))
    }

    @Test
    fun `water color matches the reference`() {
        assertTrue(style().contains("\"fill-color\":\"#9bd1f7\""))
    }

    @Test
    fun `dark theme changes background and light intensity`() {
        val light = style(dark = false)
        val dark = style(dark = true)
        assertTrue(light.contains("\"background-color\":\"#f2f4f8\""))
        assertTrue(dark.contains("\"background-color\":\"#10131b\""))
        // 深色下光照强度降到 0.42（参考站 0.5 → 0.42）
        assertTrue(light.contains("\"intensity\":0.5"))
        assertTrue(dark.contains("\"intensity\":0.42"))
    }

    @Test
    fun `missing source is skipped instead of crashing`() {
        // 只给 campus，其余全缺 —— 不能抛异常（真实场景：旧版 asset 没有 roofs）
        val s = CampusMapStyle.build(
            dark = false,
            layers = mapOf("campus" to """{"type":"FeatureCollection","features":[]}"""),
        )
        assertTrue(s.contains("\"campus\":{\"type\":\"geojson\""))
        assertEquals(false, s.contains("\"roofs\":{\"type\":\"geojson\""))
        // 图层定义仍然全部存在（只是引用不到数据，MapLibre 当作空 source）
        assertTrue(s.contains("\"id\":\"building-roofs\""))
        assertTrue(s.contains("\"id\":\"bg\""))
    }

    @Test
    fun `view mode cameras match the reference`() {
        // `KaiyuanMap.tsx:16-20`
        assertEquals(26.0, CampusMapStyle.CAMERA_25D.pitch, 0.001)
        assertEquals(0.0, CampusMapStyle.CAMERA_25D.bearing, 0.001)
        assertEquals(50.0, CampusMapStyle.CAMERA_3D.pitch, 0.001)
        assertEquals(-16.0, CampusMapStyle.CAMERA_3D.bearing, 0.001)
        assertEquals(0.0, CampusMapStyle.CAMERA_2D.pitch, 0.001)
        assertEquals(0.0, CampusMapStyle.CAMERA_2D.bearing, 0.001)
    }

    @Test
    fun `selected halo and outline start hidden via none sentinel`() {
        val s = style()
        // 两个选中态图层初始 filter 都是 `id == "__none__"`（= 无选中）
        assertEquals(2, Regex("\"__none__\"").findAll(s).count())
        assertTrue(s.contains("#635be2"))   // 选中楼体主色
        assertTrue(s.contains("#8a83f5"))   // 选中屋顶主色
    }
}
