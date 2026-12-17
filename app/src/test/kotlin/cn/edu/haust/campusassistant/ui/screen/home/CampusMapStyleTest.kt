package cn.edu.haust.campusassistant.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 3D 地图 style 的回归测试（v0.3.4）。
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
 * - v0.3.4 新增的 `sports-*-pads/lines`、`roads-major-centerline`、`elevated-3d`
 *   顺序错位 → 球场标线被绿地盖住、天桥被楼体遮挡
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
        assertTrue(s.contains("#fffaf0"))
        assertTrue(style(dark = true).contains("#dce8ff"))
    }

    @Test
    fun `all ten geojson sources are registered`() {
        val s = style()
        listOf(
            "campus", "green", "water", "surfaces", "roads",
            "sportsPads", "sportsLines", "elevated", "buildings", "roofs",
        ).forEach { assertTrue("缺少数据源 $it", s.contains("\"$it\":{\"type\":\"geojson\"")) }
        // buildings/roofs 必须 promoteId，否则 feature-state 选中高亮无法工作
        assertEquals(2, Regex("\"promoteId\":\"id\"").findAll(s).count())
    }

    @Test
    fun `layer order matches the reference v0_3_4`() {
        val s = style()
        // 完整顺序（`KaiyuanMap.tsx:191-322` 的 layers 数组）
        val expected = listOf(
            "bg",
            "campus-ground",
            "campus-outline",
            "paved-areas",
            "sports-track-pads",
            "green-areas",
            "sports-court-pads",
            "sport-outline",
            "sports-track-lanes",
            "sports-pitch-lines",
            "sports-court-lines",
            "water-areas",
            "shoreline",
            "roads-path-casing", "roads-path",
            "roads-campus-casing", "roads-campus",
            "roads-major-casing", "roads-major",
            "roads-major-centerline",
            "bridge-decks",
            "building-contact-shadow",
            "building-selected-halo",
            "building-selected-outline",
            "buildings-hit",
            "buildings-3d",
            "building-roofs",
            "elevated-3d",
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
    fun `buildings and roofs and elevated are fill-extrusion with vertical gradient`() {
        val s = style()
        // 4 个 fill-extrusion 图层（上游 KaiyuanMap.tsx：buildings-hit + buildings-3d / building-roofs / elevated-3d）
        assertEquals(4, Regex("\"type\":\"fill-extrusion\"").findAll(s).count())
        // buildings-hit 常驻且默认隐藏（GLB 就绪后由模型层切到 visible）。
        assertTrue(s.contains("\"id\":\"buildings-hit\""))
        assertTrue(Regex("\"id\":\"buildings-hit\",\"type\":\"fill-extrusion\",[^}]*\"visibility\":\"none\"").containsMatchIn(s))
        // 都要有垂直渐变（3D 立体感）
        assertEquals(3, Regex("\"fill-extrusion-vertical-gradient\":true").findAll(s).count())
        // 屋顶与 elevated 必须有 base
        assertEquals(2, Regex("\"fill-extrusion-base\"").findAll(s).count())
    }

    @Test
    fun `buildings 3d excludes gongjiao corridor`() {
        val s = style()
        // 公教连廊改由 elevated-3d 以 base=4.2/height=8.6 渲染，buildings-3d 必须排除它
        assertTrue(s.contains("\"filter\":[\"!=\",[\"get\",\"id\"],\"gongjiao-corridor\"]"))
    }

    @Test
    fun `roads use double casing and major centerline dashed`() {
        val s = style()
        listOf("path", "campus", "major").forEach { kind ->
            assertTrue("缺少 roads-$kind-casing", s.contains("\"id\":\"roads-$kind-casing\""))
            assertTrue("缺少 roads-$kind", s.contains("\"id\":\"roads-$kind\""))
        }
        assertTrue(s.contains("\"line-dasharray\":[4,4]"))
    }

    @Test
    fun `sport track and pitch use the v0_3_4 colors`() {
        val s = style()
        // `KaiyuanMap.tsx:174-183`：跑道红 #df9f92、球场绿 #9ed8b8
        assertTrue("跑道色应为 #df9f92", s.contains("#df9f92"))
        assertTrue("球场色应为 #9ed8b8", s.contains("#9ed8b8"))
        assertTrue("球场底面应为 #76b4d0", s.contains("#76b4d0"))
        // 深色
        val d = style(dark = true)
        assertTrue(d.contains("#3d2f3a"))
        assertTrue(d.contains("#1b474d"))
        assertTrue(d.contains("#1a4952"))
    }

    @Test
    fun `sports layers have reference minzoom values`() {
        val s = style()
        assertTrue(s.contains("\"id\":\"sports-track-lanes\""))
        assertTrue(s.contains("\"minzoom\":14.5"))
        assertTrue(s.contains("\"id\":\"sports-pitch-lines\""))
        assertTrue(s.contains("\"minzoom\":14.6"))
        assertTrue(s.contains("\"id\":\"sports-court-lines\""))
        assertTrue(s.contains("\"minzoom\":15.0"))
    }

    @Test
    fun `water color matches the reference v0_3_4`() {
        assertTrue(style().contains("\"fill-color\":\"#96cef7\""))
        assertTrue(style(dark = true).contains("\"fill-color\":\"#113357\""))
    }

    @Test
    fun `dark theme changes background and light intensity`() {
        val light = style(dark = false)
        val dark = style(dark = true)
        assertTrue(light.contains("\"background-color\":\"#edf2f7\""))
        assertTrue(dark.contains("\"background-color\":\"#111b28\""))
        // 深色下光照强度降到 0.45（参考站 0.5 → 0.45）
        assertTrue(light.contains("\"intensity\":0.5"))
        assertTrue(dark.contains("\"intensity\":0.45"))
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
    fun `details layers are registered even without details`() {
        // 不传 details 时 sportsPads/sportsLines/elevated 仍注册为空集合（source 存在，图层存在）
        val s = style()
        assertTrue(s.contains("\"sportsPads\":{\"type\":\"geojson\""))
        assertTrue(s.contains("\"sportsLines\":{\"type\":\"geojson\""))
        assertTrue(s.contains("\"elevated\":{\"type\":\"geojson\""))
        assertTrue(s.contains("\"id\":\"elevated-3d\""))
    }

    @Test
    fun `details payload is embedded into style sources`() {
        val details = CampusMapDetails(
            sportsPadsJson = """{"type":"FeatureCollection","features":[{"x":1}]}""",
            sportsLinesJson = """{"type":"FeatureCollection","features":[{"x":2}]}""",
            elevatedJson = """{"type":"FeatureCollection","features":[{"x":3}]}""",
            roadLabels = emptyList(),
        )
        val s = CampusMapStyle.build(dark = false, layers = minimalLayers(), details = details)
        assertTrue(s.contains("\"sportsPads\":{\"type\":\"geojson\",\"data\":{\"type\":\"FeatureCollection\",\"features\":[{\"x\":1}]}}"))
        assertTrue(s.contains("\"sportsLines\":{\"type\":\"geojson\",\"data\":{\"type\":\"FeatureCollection\",\"features\":[{\"x\":2}]}}"))
        assertTrue(s.contains("\"elevated\":{\"type\":\"geojson\",\"data\":{\"type\":\"FeatureCollection\",\"features\":[{\"x\":3}]}}"))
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

    @Test
    fun `elevated colors cover overpass bridge and corridor kinds`() {
        val s = style()
        listOf("overpass-deck", "overpass-rail", "overpass-pier", "overpass-stair",
            "bridge-deck", "bridge-rail", "corridor").forEach {
            assertTrue("缺少 elevated kind $it", s.contains("\"$it\""))
        }
    }

    @Test
    fun `gpt palette only for kaiyuan fine 3d uses upstream colors and hides bridge decks`() {
        val gpt = CampusMapStyle.build(dark = false, layers = minimalLayers(), gptPalette = true)
        assertTrue(gpt.contains("\"background-color\":\"#dbe6de\""))
        assertTrue(gpt.contains("\"fill-color\":\"#cde0cb\""))
        assertTrue(gpt.contains("\"line-color\":\"#b2c8b4\""))
        assertTrue(gpt.contains("\"fill-color\":\"#55aacb\""))
        assertTrue(gpt.contains("\"line-color\":\"#b7d0cb\""))
        assertTrue(gpt.contains("\"visibility\":\"none\""))
        assertTrue(gpt.contains("#e7e3da"))
        assertTrue(gpt.contains("#e2e5de"))
        assertTrue(gpt.contains("#c6d1c8"))
        assertTrue(gpt.contains("#dfe2db"))
        assertTrue(gpt.contains("\"fill-opacity\":0.16"))
        // 浅色 GPT casing 为 #c6d1c8，宽 = base 1.1 + 0.6 = 1.7（近端 2.8+1.2=4）
        assertTrue(gpt.contains("\"line-color\":\"#c6d1c8\",\"line-width\":[\"interpolate\",[\"linear\"],[\"zoom\"],14,1.7,18,4]"))
        val plain = CampusMapStyle.build(dark = false, layers = minimalLayers(), gptPalette = false)
        assertTrue(plain.contains("\"background-color\":\"#edf2f7\""))
        // 默认 casing 1.2 与 base 1.0/2.6 相加
        assertTrue(plain.contains("\"line-width\":[\"interpolate\",[\"linear\"],[\"zoom\"],14,2.2,18,5]"))
        assertTrue(!plain.contains("\"layout\":{\"visibility\":\"none\"},\"paint\":{\"fill-color\":\"#ece4d5\""))
    }

    @Test
    fun `gpt dark kaiyuan palette uses dark palette values`() {
        val s = CampusMapStyle.build(dark = true, layers = minimalLayers(), gptPalette = true)
        assertTrue(s.contains("\"background-color\":\"#172a32\""))
        assertTrue(s.contains("#174969"))
        assertTrue(s.contains("#34535c"))
        assertTrue(s.contains("#2c414a"))
        assertTrue(s.contains("#324852"))
        assertTrue(s.contains("#3f5662"))
        assertTrue(s.contains("#254444"))
        assertTrue(s.contains("#31464f"))
        assertTrue(s.contains("#3b535e"))
        assertTrue(s.contains("\"line-color\":\"#23363f\",\"line-width\":[\"interpolate\",[\"linear\"],[\"zoom\"],14,1.7,18,4]"))
    }
}
