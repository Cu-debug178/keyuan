package cn.edu.haust.campusassistant.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos

/**
 * 程序化地图细节层（`CampusMapDetails.kt` ↔ `map-details.ts`）的回归测试。
 *
 * 这些几何是**程序化生成**的：跑道线、球场标线、天桥、桥梁、连廊。
 * 它们出错时 MapLibre 不会报错，只是地图上少几根线或天桥悬在半空 ——
 * 所以必须用纯函数单测锁住「生成了什么 kind、有多少条、有没有 base/height」。
 */
class CampusMapDetailsTest {

    private val originLng = 112.41
    private val originLat = 34.60
    private val degLonM = 111320.0 * cos(Math.toRadians(originLat))
    private val degLatM = 110540.0

    /** 以 (originLng, originLat) 为左下角，生成宽 w 米、高 h 米的矩形环（WGS84 闭合）。 */
    private fun rect(id: String, kind: String, w: Double, h: Double): RawPolygonFeature {
        val dLng = w / degLonM
        val dLat = h / degLatM
        val ring = listOf(
            originLng to originLat,
            (originLng + dLng) to originLat,
            (originLng + dLng) to (originLat + dLat),
            originLng to (originLat + dLat),
            originLng to originLat,
        )
        return RawPolygonFeature(id = id, kind = kind, ring = ring)
    }

    private fun countKind(json: String, kind: String): Int =
        Regex("\"kind\":\"$kind\"").findAll(json).count()

    // ── 足球场 + 跑道 ────────────────────────────────────────────────────

    @Test
    fun `soccer pitch produces four track lanes and pitch lines`() {
        val geo = CampusRawGeo(greens = listOf(rect("w-pitch", "pitch", 100.0, 130.0)))
        val details = CampusMapDetailBuilder.build(CampusLayers.CAMPUS_KAIYUAN, geo)
        // 4 道同心跑道
        assertEquals(4, countKind(details.sportsLinesJson, "track-lane"))
        // 边线 + 中线 + 中圈 + 禁区/小禁区/罚球弧
        assertTrue(countKind(details.sportsLinesJson, "pitch-line") >= 9)
        // 开元这个操场没有 trackPad（只有西苑 w-370032529 才有）
        assertEquals(0, countKind(details.sportsPadsJson, "track-pad"))
    }

    @Test
    fun `xiyuan south yard track adds a track pad`() {
        val geo = CampusRawGeo(greens = listOf(rect("w-370032529", "pitch", 100.0, 130.0)))
        val details = CampusMapDetailBuilder.build(CampusLayers.CAMPUS_XIYUAN, geo)
        assertEquals(1, countKind(details.sportsPadsJson, "track-pad"))
    }

    // ── 球场群 ──────────────────────────────────────────────────────────

    @Test
    fun `court cluster produces pads and court lines`() {
        val geo = CampusRawGeo(greens = listOf(rect("w-court", "pitch", 40.0, 60.0)))
        val details = CampusMapDetailBuilder.build(CampusLayers.CAMPUS_KAIYUAN, geo)
        // 40×60 的场地按 14.5×27 篮球场排布：旋转后 3 列 × 1 行
        assertEquals(3, countKind(details.sportsPadsJson, "court-pad"))
        assertTrue(countKind(details.sportsLinesJson, "court-line") >= 12)
    }

    @Test
    fun `tennis court id switches to smaller court size`() {
        val geo = CampusRawGeo(greens = listOf(rect("w-1572173721", "pitch", 40.0, 60.0)))
        val details = CampusMapDetailBuilder.build(CampusLayers.CAMPUS_KAIYUAN, geo)
        // 10.2×21 网球场：可用 36×56，cols=floor(39.2/13.4)=2, rows=floor(59.2/24.2)=2 → 4 块
        assertEquals(4, countKind(details.sportsPadsJson, "court-pad"))
    }

    @Test
    fun `small green plots produce no sports geometry`() {
        val geo = CampusRawGeo(greens = listOf(rect("w-park", "park", 40.0, 60.0)))
        val details = CampusMapDetailBuilder.build(CampusLayers.CAMPUS_KAIYUAN, geo)
        // kind=park 直接跳过
        assertEquals("{\"type\":\"FeatureCollection\",\"features\":[]}", details.sportsPadsJson)
        assertEquals("{\"type\":\"FeatureCollection\",\"features\":[]}", details.sportsLinesJson)
    }

    // ── 西苑天桥 ────────────────────────────────────────────────────────

    @Test
    fun `xiyuan overpass builds deck rails piers and four stairs`() {
        // 主桥 w-1033172216 提供轴线；4 条阶梯各分 4 级
        val deck = RawLine(
            id = "w-1033172216", kind = "path", bridge = true,
            points = listOf(112.366441 to 34.664824, 112.366218 to 34.664295),
        )
        val stairs = (17..20).map { n ->
            RawLine(
                id = "w-10331722$n", kind = "path", bridge = false,
                points = listOf(112.36630 to 34.66450, 112.36615 to 34.66410),
            )
        }
        val details = CampusMapDetailBuilder.build(
            CampusLayers.CAMPUS_XIYUAN,
            CampusRawGeo(roads = listOf(deck) + stairs),
        )
        assertEquals(1, countKind(details.elevatedJson, "overpass-deck"))
        assertEquals(2, countKind(details.elevatedJson, "overpass-rail"))
        assertEquals(3, countKind(details.elevatedJson, "overpass-pier"))
        // 4 条阶梯 × 4 级
        assertEquals(16, countKind(details.elevatedJson, "overpass-stair"))
        // 桥面 base 4.6 / height 5.5
        assertTrue(details.elevatedJson.contains("\"base\":4.6,\"height\":5.5"))
    }

    @Test
    fun `xiyuan overpass falls back to default deck line when road missing`() {
        val details = CampusMapDetailBuilder.build(
            CampusLayers.CAMPUS_XIYUAN,
            CampusRawGeo(roads = emptyList()),
        )
        // 没有实测道路时仍按内置兜底轴线生成桥面
        assertEquals(1, countKind(details.elevatedJson, "overpass-deck"))
    }

    // ── 开元桥梁与连廊 ──────────────────────────────────────────────────

    @Test
    fun `kaiyuan bridge roads generate decks and rails`() {
        val road = RawLine(
            id = "w-bridge", kind = "campus", bridge = true,
            points = listOf(112.4150 to 34.6030, 112.4165 to 34.6030), // 约 136m
        )
        val details = CampusMapDetailBuilder.build(
            CampusLayers.CAMPUS_KAIYUAN,
            CampusRawGeo(roads = listOf(road)),
        )
        assertEquals(1, countKind(details.elevatedJson, "bridge-deck"))
        assertEquals(2, countKind(details.elevatedJson, "bridge-rail"))
        // 非 path 桥面宽 9.2
        assertTrue(details.elevatedJson.contains("\"kind\":\"bridge-deck\",\"base\":1.2,\"height\":2.2"))
    }

    @Test
    fun `kaiyuan short bridge segments under six meters are skipped`() {
        val road = RawLine(
            id = "w-tiny", kind = "path", bridge = true,
            points = listOf(112.4150 to 34.6030, 112.41502 to 34.6030), // 约 1.8m
        )
        val details = CampusMapDetailBuilder.build(
            CampusLayers.CAMPUS_KAIYUAN,
            CampusRawGeo(roads = listOf(road)),
        )
        assertEquals(0, countKind(details.elevatedJson, "bridge-deck"))
    }

    @Test
    fun `kaiyuan corridor is rendered as elevated corridor`() {
        val corridor = listOf(
            112.4140 to 34.6020,
            112.4142 to 34.6020,
            112.4142 to 34.6022,
            112.4140 to 34.6022,
            112.4140 to 34.6020,
        )
        val details = CampusMapDetailBuilder.build(
            CampusLayers.CAMPUS_KAIYUAN,
            CampusRawGeo(corridor = corridor),
        )
        assertEquals(1, countKind(details.elevatedJson, "corridor"))
        assertTrue(details.elevatedJson.contains("\"kind\":\"corridor\",\"base\":4.2,\"height\":8.6"))
    }

    // ── 路名 ────────────────────────────────────────────────────────────

    @Test
    fun `road labels cover eight roads per campus with major flags`() {
        val ky = CampusMapDetailBuilder.roadLabels(CampusLayers.CAMPUS_KAIYUAN)
        val xy = CampusMapDetailBuilder.roadLabels(CampusLayers.CAMPUS_XIYUAN)
        assertEquals(8, ky.size)
        assertEquals(8, xy.size)
        assertEquals(4, ky.count { it.major })
        assertEquals(3, xy.count { it.major })
        assertTrue(ky.any { it.name == "开元大道" && it.major })
        assertTrue(ky.any { it.name == "博学路" && !it.major })
        assertTrue(xy.any { it.name == "西苑路" && it.major })
        assertTrue(xy.any { it.name == "玉兰路" && !it.major })
        // id 唯一
        assertEquals(ky.size, ky.map { it.id }.toSet().size)
        assertEquals(xy.size, xy.map { it.id }.toSet().size)
    }

    @Test
    fun `unknown campus falls back to kaiyuan labels`() {
        assertEquals(
            CampusMapDetailBuilder.roadLabels(CampusLayers.CAMPUS_KAIYUAN),
            CampusMapDetailBuilder.roadLabels("nope"),
        )
    }
}
