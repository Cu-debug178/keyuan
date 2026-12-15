package cn.edu.haust.campusassistant.feature.notices

data class CollegeSource(
    val id: String,
    val shortName: String,
    val fullName: String,
    val group: String,
    val host: String,
    val listUrl: String,
)

/**
 * 河南科技大学 30 个学院 / 学部 / 书院通知公告声明式注册表。
 * 与 `harmony/ref-kexiaomiao/apps/web/src/college-notices.ts` 保持完全一致。
 */
object NoticeRegistry {
    const val MAX_SUBSCRIBED_COLLEGES = 5
    const val NOTICE_MAX_ITEMS = 300

    val COLLEGE_GROUPS: List<String> = listOf("工科", "农生", "理科", "医学", "经管文", "特色与书院")

    val COLLEGES: List<CollegeSource> = listOf(
        // 工科（8）
        CollegeSource("jd", "机电学院", "机电工程学院", "工科", "jd.haust.edu.cn", "https://jd.haust.edu.cn/xwtz/tzgg.htm"),
        CollegeSource("cl", "材料学院", "材料科学与工程学院", "工科", "cl.haust.edu.cn", "https://cl.haust.edu.cn/index/tzgg.htm"),
        CollegeSource("cd", "车辆学院", "车辆与交通工程学院", "工科", "cd.haust.edu.cn", "https://cd.haust.edu.cn/tzgg.htm"),
        CollegeSource("ng", "农装学院", "农业装备工程学院", "工科", "ng.haust.edu.cn", "https://ng.haust.edu.cn/xin_list.jsp?urltype=tree.TreeTempUrl&wbtreeid=1037"),
        CollegeSource("dx", "信息学院", "信息工程学院", "工科", "dx.haust.edu.cn", "https://dx.haust.edu.cn/index/tzgg.htm"),
        CollegeSource("rj", "软件学院", "软件学院", "工科", "rj.haust.edu.cn", "https://rj.haust.edu.cn/list.jsp?urltype=tree.TreeTempUrl&wbtreeid=1014"),
        CollegeSource("tmgc", "土建学院", "土木建筑学院", "工科", "tmgc.haust.edu.cn", "https://tmgc.haust.edu.cn/tzgg.htm"),
        CollegeSource("hgzy", "化工学院", "化学化工学院", "工科", "hgzy.haust.edu.cn", "https://hgzy.haust.edu.cn/tzgg.htm"),
        // 农生（4）
        CollegeSource("spsw", "食品学院", "食品与生物工程学院", "农生", "spsw.haust.edu.cn", "https://spsw.haust.edu.cn/index/tzgg.htm"),
        CollegeSource("nx", "农学院", "农学院", "农生", "nx.haust.edu.cn", "https://nx.haust.edu.cn/index/tzgg.htm"),
        CollegeSource("dk", "动科学院", "动物科技学院", "农生", "dk.haust.edu.cn", "https://dk.haust.edu.cn/index/tzgg.htm"),
        CollegeSource("lx", "园艺学院", "园艺与植物保护学院", "农生", "lx.haust.edu.cn", "https://lx.haust.edu.cn/xwdt/tzgg.htm"),
        // 理科（2）
        CollegeSource("math", "数统学院", "数学与统计学院", "理科", "math.haust.edu.cn", "https://math.haust.edu.cn/index/tzgg.htm"),
        CollegeSource("wl", "物理学院", "物理工程学院", "理科", "wl.haust.edu.cn", "https://wl.haust.edu.cn/index/tzgg.htm"),
        // 医学（4）
        CollegeSource("yxb", "医学部", "医学部（洛阳医学院）", "医学", "yxb.haust.edu.cn", "https://yxb.haust.edu.cn/index/tzgg.htm"),
        CollegeSource("yx", "基础医学院", "基础医学与法医学院", "医学", "yx.haust.edu.cn", "https://yx.haust.edu.cn/index/tzgg.htm"),
        CollegeSource("yg", "医技学院", "医学技术与工程学院", "医学", "yg.haust.edu.cn", "https://yg.haust.edu.cn/index/tzgg1.htm"),
        CollegeSource("hl", "护理学院", "护理学院", "医学", "hl.haust.edu.cn", "https://hl.haust.edu.cn/index/ggtz.htm"),
        // 经管文（7）
        CollegeSource("sxy", "商学院", "商学院", "经管文", "sxy.haust.edu.cn", "https://sxy.haust.edu.cn/index/tzgg.htm"),
        CollegeSource("zs", "马院", "马克思主义学院", "经管文", "zs.haust.edu.cn", "https://zs.haust.edu.cn/xygk/xytz.htm"),
        CollegeSource("rw", "人文学院", "人文学院", "经管文", "rw.haust.edu.cn", "https://rw.haust.edu.cn/tzgg/tzgg.htm"),
        CollegeSource("fx", "法学院", "法学院", "经管文", "fx.haust.edu.cn", "https://fx.haust.edu.cn/index/tzgg.htm"),
        CollegeSource("wy", "外国语学院", "外国语学院", "经管文", "wy.haust.edu.cn", "https://wy.haust.edu.cn/index/tzgg.htm"),
        CollegeSource("yssj", "艺设学院", "艺术与设计学院", "经管文", "yssj.haust.edu.cn", "https://yssj.haust.edu.cn/xwysj/tzgg.htm"),
        CollegeSource("ty", "体育学院", "体育学院", "经管文", "ty.haust.edu.cn", "https://ty.haust.edu.cn/index/tzgg.htm"),
        // 特色与书院（5）
        CollegeSource("yy", "应工学院", "应用工程学院", "特色与书院", "yy.haust.edu.cn", "https://yy.haust.edu.cn/index/tzgg.htm"),
        CollegeSource("mdlgxy", "莫动学院", "莫动理工学院", "特色与书院", "mdlgxy.haust.edu.cn", "https://mdlgxy.haust.edu.cn/zxtz.htm"),
        CollegeSource("gjxy", "国际学院", "国际教育学院", "特色与书院", "gjxy.haust.edu.cn", "https://gjxy.haust.edu.cn/zxtz.htm"),
        CollegeSource("lzsy", "丽正书院", "丽正书院", "特色与书院", "lzsy.haust.edu.cn", "https://lzsy.haust.edu.cn/index/tzgg.htm"),
        CollegeSource("hlsy", "河洛书院", "河洛书院", "特色与书院", "hlsy.haust.edu.cn", "https://hlsy.haust.edu.cn/index/tzgg.htm"),
    )

    private val byId = COLLEGES.associateBy { it.id }

    fun getById(id: String): CollegeSource? = byId[id]

    fun subscribedSources(ids: Collection<String>): List<CollegeSource> =
        ids.mapNotNull { byId[it.trim()] }.distinctBy { it.id }.take(MAX_SUBSCRIBED_COLLEGES)
}
