package cn.edu.haust.campusassistant.core.design.token

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.design.theme.LocalIsDark

/**
 * 设计令牌 —— **唯一真源**：`harmony/ref-kexiaomiao/apps/web/src/styles/tokens.css`
 *
 * ## 裁决依据（CONTRACT §13.5，2026-12-13 负责人确认）
 * 「kexiaomiao 除充电桩外的一切，功能、界面、交互都要完全一模一样，只把语言换成原生。」
 * 因此本文件的每一行都是 tokens.css 的**逐项翻译**，不是设计。
 * 任何数值改动都必须先改 tokens.css，再改这里；不得在页面里写死十六进制。
 *
 * ## 三个数值来源，冲突时的优先顺序
 * 1. `tokens.css` —— 颜色、圆角、间距、动效曲线（**最高**）
 * 2. `app.css` —— 组件级实测值（底栏 72% 白、blur 26、图标 1.9 描边…）
 * 3. `DESIGN.md` —— 字号阶梯与语义说明（字号 tokens.css 没有，只有 DESIGN.md 有）
 *
 * ## 允许的唯一偏离
 * `Available/Charging/Fault/Offline/Unknown` 五个业务状态色不属于 kexiaomiao，
 * 是充电桩业务语义，按 CONTRACT §3.0.1 统一保留。
 *
 * ## 与 CONTRACT §3.0 / §7.2 的已知差异
 * §3.0 与 §7.2 的数值来自小程序实测（`0.40` 白 / `blur 4px` / `344×62`）。
 * 最终裁决把视觉真源切到 kexiaomiao，故本文件采用 tokens.css + app.css 的真实值。
 */
object CCColor {
    // ── 1. 品牌与唯一主动作色（Tier 1: Iris / Indigo） ─────────────────────
    /** `--ik-iris` #5548d9 —— 全屏唯一的饱和动作色 */
    val Iris = Color(0xFF5548D9)
    /** `--ik-iris-top` #675ce4 —— 主按钮渐变上端 */
    val IrisTop = Color(0xFF675CE4)
    /** `--ik-iris-pale` #a99cf0 —— 卡片脚注的小闪光、白卡上的进度填充 */
    val IrisPale = Color(0xFFA99CF0)
    /** `--ik-iris-tint` rgba(85,72,217,0.10) —— 选中态浅底 */
    val IrisTint = Color(0x1A5548D9)

    // ── 2. 顶部唯一焦点卡渐变（Tier 2: Restrained Indigo Wash） ────────────
    /** `--ik-wash-top` #524fd0 —— `linear-gradient(170deg, wash-top, wash-bottom)` */
    val WashTop = Color(0xFF524FD0)
    val WashBottom = Color(0xFF6F6CE0)

    // ── 3. 底面、卡片与分隔线（Cool Pearl Ground & Pure White Cards） ─────
    /** `--ik-ground` #f2f4f8 画布 */
    val Ground = Color(0xFFF2F4F8)
    /** `--ik-ground-top` #f5f6fa 画布顶部渐变起点 */
    val GroundTop = Color(0xFFF5F6FA)
    /** `--ik-page` #fdfcfd 阅读/书写页（正文直接落在页面上） */
    val Page = Color(0xFFFDFCFD)
    /** `--ik-card` #ffffff */
    val Card = Color(0xFFFFFFFF)
    /** `--ik-chip` #eceaf0 卡内小控件底、进度轨道 */
    val Chip = Color(0xFFECEAF0)
    /** `--ik-chip-ground` #e4e2ea 画布上的小圆底 */
    val ChipGround = Color(0xFFE4E2EA)
    /** `--ik-hairline` #e9e7ec 卡内 1pt 分隔线 */
    val Hairline = Color(0xFFE9E7EC)
    /** `--ik-outline` #dddae3 空状态描边、未完成圆圈 */
    val Outline = Color(0xFFDDDAE3)

    // ── 4. 文字层级 ───────────────────────────────────────────────────────
    /** `--ik-ink` #111114 标题、卡标题、行标签 */
    val Ink = Color(0xFF111114)
    /** `--ik-body` #1f1f24 正文段落 */
    val Body = Color(0xFF1F1F24)
    /** `--ik-grey` #8a8a92 元信息、计数、区块标签、时间 */
    val Grey = Color(0xFF8A8A92)
    /** `--ik-faint` #b9b8c0 箭头、轴标签、未激活页点 */
    val Faint = Color(0xFFB9B8C0)
    /** `--ik-slate` #47465e 建议卡上的文字 */
    val Slate = Color(0xFF47465E)

    // ── 5. 内容柔色（Tier 3: Soft Content Hues） ──────────────────────────
    val HueApricot = Color(0xFFF0A23A)
    val HueRose = Color(0xFFEC6F78)
    val HueBlue = Color(0xFF5C82C0)
    val HueIris = Color(0xFF5548D9)
    val HueTeal = Color(0xFF3FAFB8)
    val HueNeutral = Color(0xFF8E8E96)

    /** 充电桩 tile 图标底：`.tile-icon.hue-teal` rgba(63,175,184,0.14) */
    val HueTealTint = Color(0x243FAFB8)
    /** 校园卡 tile 图标底：`.tile-icon.hue-apricot` rgba(240,162,58,0.15) */
    val HueApricotTint = Color(0x26F0A23A)
    /** `.tile-icon.hue-blue` rgba(92,130,192,0.14) */
    val HueBlueTint = Color(0x245C82C0)
    /**
     * 充电桩 tile 图标底 —— **按 `gallery/06-campus-services.png`**。
     *
     * ⚠️ 与参考站源码 HEAD 不一致：`Home.tsx:1503` 现在是 `<span className="tile-icon hue-teal">`，
     * 而 gallery 截图（2026-11-25, commit `496d40d`, Android v0.2.3）里这枚图标和充电桩
     * 进度条都是**靛蓝**。CONTRACT §13.5.2 规定第 2 批的验收标准是「与 gallery/ 截图并排
     * 对比，色值一致」，故按截图取值；两版差异已登记在变更报告 D-04。
     */
    val HueIrisPale = Color(0xFFEEECFB)
    /** 上一条的图标前景色 */
    val HueIrisIcon = Color(0xFF5548D9)
    /**
     * 充电桩 tile 进度条 —— gallery 截图为**绿色**。
     *
     * 复用 CONTRACT §3.0.1 的 `AVAILABLE` 语义色（空闲 = 绿），语义正确：
     * 这条进度条表示的就是「有空位的比例」。参考站 HEAD 用的是 `--ik-hue-teal`，
     * 与截图不一致；按 CONTRACT §13.5.2 以截图为准。
     */
    val ChargerBarGreen = Color(0xFF34C759)
    /** 电费卡「电量偏低」胶囊底：`.power-flag { background: rgba(236,111,120,.14) }` */
    val HueRoseTint = Color(0x24EC6F78)
    /** 电费卡「电量偏低」胶囊文字：`.power-flag { color: #c84752 }` —— 比 HueRose 深一档 */
    val HueRoseText = Color(0xFFC84752)

    // ── 6. 渐变圆盘（DESIGN.md §2 Swatch pairs，用于分类/日期标记） ────────
    /** Day #4A96E2 → #B5DAF7 */
    val SwatchDayTop = Color(0xFF4A96E2)
    val SwatchDayBottom = Color(0xFFB5DAF7)
    /** Dusk #7A58B0 → #FFB45E */
    val SwatchDuskTop = Color(0xFF7A58B0)
    val SwatchDuskBottom = Color(0xFFFFB45E)
    /** Sea #2F7FB8 → #9BD0EC */
    val SwatchSeaTop = Color(0xFF2F7FB8)
    val SwatchSeaBottom = Color(0xFF9BD0EC)
    /** Night #1B1F5A → #7C5FAE */
    val SwatchNightTop = Color(0xFF1B1F5A)
    val SwatchNightBottom = Color(0xFF7C5FAE)
    /** Slate #39475C → #A9B8C4 */
    val SwatchSlateTop = Color(0xFF39475C)
    val SwatchSlateBottom = Color(0xFFA9B8C4)
    /** Dawn #9FB0E6 → #FFC9A6 */
    val SwatchDawnTop = Color(0xFF9FB0E6)
    val SwatchDawnBottom = Color(0xFFFFC9A6)
    /** Rose #F3B6C6 → #FBE2C6 */
    val SwatchRoseTop = Color(0xFFF3B6C6)
    val SwatchRoseBottom = Color(0xFFFBE2C6)
    /** Mist #C6D4D2 → #EEEDE6 */
    val SwatchMistTop = Color(0xFFC6D4D2)
    val SwatchMistBottom = Color(0xFFEEEDE6)

    // ── 7. 光晕（Halo，仅限 App 主动建议卡） ──────────────────────────────
    val HaloPink = Color(0xFFF9D5E5)
    val HaloLilac = Color(0xFFDCD5FB)
    val HaloIce = Color(0xFFD6E8FB)
    /** 建议卡填充：`#EEF3FD → #ECE7FD → #F8E6F2`（左上到右下） */
    val HaloFillStart = Color(0xFFEEF3FD)
    val HaloFillMid = Color(0xFFECE7FD)
    val HaloFillEnd = Color(0xFFF8E6F2)

    // ── 8. 图表光谱（左→右，DESIGN.md §2） ───────────────────────────────
    val ChartSpectrum = listOf(
        Color(0xFF5548D9), Color(0xFF8C78DB), Color(0xFFF5A8C2),
        Color(0xFF7DBDF2), Color(0xFFF7B061), Color(0xFFEB7A94), Color(0xFF8C78DB),
    )

    // ── 9. 组件级组合色（app.css 实测，不是 tokens.css 变量） ──────────────
    /** 底栏选中态文字：`.mobile-nav button.active { color: #4f46e5 }`（app.css:1348） */
    val TabActive = Color(0xFF4F46E5)
    /** 底栏未选中：`.mobile-nav button { color: #646b7d }`（app.css:1332） */
    val TabInactive = Color(0xFF646B7D)
    /** 底栏滑块渐变：rgba(255,255,255,.94) → rgba(236,238,252,.82) */
    val TabPillTop = Color(0xF0FFFFFF)
    val TabPillBottom = Color(0xD1ECEEFC)
    /** 滑块描边 rgba(79,70,229,0.12) */
    val TabPillBorder = Color(0x1F4F46E5)
    /** 通知未读圆点 `.notice-item-dot { background: #2549e5 }`（app.css:608-616） */
    val NoticeDot = Color(0xFF2549E5)

    /** 焦点卡内标签胶囊 rgba(255,255,255,0.20) */
    val FocusTagBg = Color(0x33FFFFFF)
    /** 焦点卡内嵌块 rgba(0,0,0,0.14) */
    val FocusInnerBg = Color(0x24000000)
    /** 焦点卡「进行中」小绿点 #8cf5be（只表示「正在进行」，不是 AVAILABLE 语义绿） */
    val FocusLiveDot = Color(0xFF8CF5BE)
    /** 焦点卡左上径向高光 rgba(255,255,255,0.14) */
    val FocusHighlight = Color(0x24FFFFFF)
    /** 焦点卡右下同心环：默认 .11 / 第三道 .08 / 第四道 .05 */
    val FocusRing1 = Color(0x1CFFFFFF)
    val FocusRing3 = Color(0x14FFFFFF)
    val FocusRing4 = Color(0x0DFFFFFF)

    /** 分段控件轨道：`.lg-lite-seg` rgba(15,23,42,0.06) */
    val SegTrack = Color(0x0F0F172A)
    /** 分段控件选中项投影 0 2px 8px rgba(15,23,42,.08) */
    val SegActiveShadow = Color(0x140F172A)
    /** 分段控件边框 `--line` */
    val SegBorder = Color(0xFFE9E7EC)

    /** AI 顶栏圆钮的内描边 `inset 0 0 0 1px rgba(255,255,255,0.22)` */
    val IrisInnerKeyline = Color(0x38FFFFFF)

    // ── 玫瑰浅底胶囊上的深色文字（app.css 多处硬编码 #c84752） ──────────
    /** `.exam-card.urgent .exam-card-count { color:#c84752 }`、`.power-flag`、`.home-notices-pill.unread` */
    val RoseInk = Color(0xFFC84752)
    /** 玫瑰浅底的 14% 版本：`rgba(236,111,120,0.14)` */
    val RoseTint = Color(0x24EC6F78)
    /** 玫瑰浅底的 13% 版本（考试数字块）：`rgba(236,111,120,0.13)` */
    val RoseTintSoft = Color(0x21EC6F78)

    /** 悬浮胶囊的白底（`.home-poi-capsule`）与描边 rgba(15,23,42,0.08) */
    val CapsuleBg = Color(0xFFFFFFFF)
    val CapsuleBorder = Color(0x141F2A3A)

    // ── 课程分类色（`app.css:296-301` 的 `--c-*`，决定课表左色条） ────────
    val CatMath = Color(0xFF5C82C0)
    val CatMech = Color(0xFF3FAFB8)
    val CatElec = Color(0xFF4A96E2)
    val CatPolit = Color(0xFF8677D8)
    val CatSport = Color(0xFFF0A23A)
    val CatLab = Color(0xFFEC6F78)

    // ── 9.1 首页地图态底部浮层（app.css 组件实测值，非 tokens.css 变量） ──
    // 这些值只服务于 Home.tsx 852-1069 的「选中建筑浮卡 + 三枚变形胶囊」，
    // 每个条目都标注了 app.css 的行号；改数值时先改 app.css，再改这里。
    /** `.fp-apricot` 底色 rgba(240,162,58,0.18)（app.css:3517） */
    val PoiApricotBg = Color(0x2EF0A23A)
    /** `.fp-apricot` 文字色 #c97a16（app.css:3517） */
    val PoiApricotFg = Color(0xFFC97A16)
    /** `.fp-cyan` 底色 rgba(6,182,212,0.16)（app.css:3518） */
    val PoiCyanBg = Color(0x2906B6D4)
    /** `.fp-cyan` 文字色 #0891b2（app.css:3518） */
    val PoiCyanFg = Color(0xFF0891B2)
    /** `.fp-teal` 底色 rgba(63,175,184,0.16)（app.css:3516） */
    val PoiTealBg = Color(0x293FAFB8)
    /** `.fp-teal` 文字色 #1f8e97（app.css:3516） */
    val PoiTealFg = Color(0xFF1F8E97)
    /** `.fp-badge-teal` 文字色 #167b84（app.css:3533） */
    val PoiBadgeTealFg = Color(0xFF167B84)
    /** 移动端胶囊玻璃底 rgba(255,255,255,0.82)（app.css:3684） */
    val DockCapsuleBg = Color(0xD1FFFFFF)
    /** 胶囊描边 rgba(255,255,255,0.88)（app.css:3685） */
    val DockCapsuleBorder = Color(0xE0FFFFFF)
    /** 胶囊投影 0 8px 22px rgba(24,30,56,0.14)（app.css:3689） */
    val DockCapsuleShadow = Color(0x24181E38)
    /** 胶囊展开投影 0 10px 28px rgba(24,30,56,0.20)（app.css:3300） */
    val DockCapsuleOpenShadow = Color(0x33181E38)
    /** 选中建筑浮卡投影 0 10px 30px rgba(24,30,56,0.16)（app.css:3248） */
    val SelectedFloatShadow = Color(0x29181E38)

    // ── 9b. 首页顶部悬浮栏（app.css:3007-3225、3505-3532 实测值） ───────────
    // 这些是组件级组合色，不属于 tokens.css 的全局变量，所以单独登记，
    // 避免在 HomeTopBar.kt 里写死十六进制。

    /** `.home-date-pill / .home-left-pill / .home-morph-search` 的浅色底分别 .95 / .96 / .96 白 */
    val TopBarDateBg = Color(0xF2FFFFFF)
    val TopBarPillBg = Color(0xF5FFFFFF)
    /** `.home-left-pill { border: 1px solid rgba(15,23,42,.07) }` */
    val TopBarPillBorder = Color(0x120F172A)
    /** `.home-left-pill { box-shadow: 0 5px 18px rgba(24,30,56,.14), 0 1px 3px rgba(24,30,56,.06) }` */
    val TopBarPillShadow = Color(0x24181E38)
    val TopBarPillShadowSoft = Color(0x0F181E38)
    /** `.home-morph-search.is-open { box-shadow: 0 6px 22px rgba(24,30,56,.16) }` */
    val TopBarMorphOpenShadow = Color(0x29181E38)
    /** `.home-top-search-results { box-shadow: 0 12px 32px rgba(24,30,56,.18) }` */
    val TopBarResultsShadow = Color(0x2E181E38)
    /** `.home-left-pill.is-live { border-color: rgba(85,72,217,.24) }` */
    val TopBarLiveBorder = Color(0x3D5548D9)

    // ── 学习 Dashboard（`pages/Dashboard.tsx` + `app.css:1595-2520` 实测值） ──
    // 全部来自参考端 CSS，逐项登记；页面里不再写裸十六进制。
    /** `.dash-hero` urgent 渐变起点 `--warn-from` 系（app.css:1953 用 #d95d67→#ec6f78） */
    val HeroUrgentFrom = Color(0xFFD95D67)
    /** `.dash-hero` clear 渐变（app.css:1957 `#2d9aa3→#3fafb8`） */
    val HeroClearFrom = Color(0xFF2D9AA3)
    val HeroClearTo = Color(0xFF3FAFB8)
    /** 三个 hero 投影：正常 rgba(59,91,219,.24) / urgent rgba(234,88,12,.26) / clear rgba(16,185,129,.22) */
    val HeroShadowNormal = Color(0x3D3B5BDB)
    val HeroShadowUrgent = Color(0x42EA580C)
    val HeroShadowClear = Color(0x3810B981)

    /** `.dash-swipe` 左滑底 `#fbc3a7`、隐藏按钮文字 `#762912`、二次确认 `#ae2434` */
    val SwipeActionBg = Color(0xFFFBC3A7)
    val SwipeActionFg = Color(0xFF762912)
    val SwipeConfirmBg = Color(0xFFAE2434)

    /** `.is-exam-safe` banner：mint 12% 底 / 30% 边 / 按钮 #059669 */
    val ExamSafeBg = Color(0x1F10B981)
    val ExamSafeBorder = Color(0x4D10B981)
    val ExamSafeBtn = Color(0xFF059669)
    /** `.is-exam-warn` banner：apricot 13% 底 / 32% 边 / 按钮 #d97706 */
    val ExamWarnBg = Color(0x21F59E0B)
    val ExamWarnBorder = Color(0x52F59E0B)
    val ExamWarnBtn = Color(0xFFD97706)

    /** `.dash-undo-toast button`：rgba(129,140,248,.24) 底 + #a5b4fc 字 */
    val UndoBtnBg = Color(0x3D818CF8)
    val UndoBtnFg = Color(0xFFA5B4FC)


    /** `.fp-rose { background: rgba(236,111,120,.16); color: #d64550 }` */
    val FpRoseBg = Color(0x29EC6F78)
    val FpRoseFg = Color(0xFFD64550)
    /** `.fp-indigo { background: rgba(85,72,217,.14); color: var(--ik-iris) }` */
    val FpIndigoBg = Color(0x245548D9)
    /** `.fp-apricot { background: rgba(240,162,58,.18); color: #c97a16 }` */
    val FpApricotBg = Color(0x2EF0A23A)
    val FpApricotFg = Color(0xFFC97A16)
    /** `.fp-cyan { background: rgba(6,182,212,.16); color: #0891b2 }` */
    val FpCyanBg = Color(0x2906B6D4)
    val FpCyanFg = Color(0xFF0891B2)
    /** `.fp-teal { background: rgba(63,175,184,.16); color: #1f8e97 }` */
    val FpTealBg = Color(0x293FAFB8)
    val FpTealFg = Color(0xFF1F8E97)
    /** `.fp-badge-rose { background: #e5484d; color: #fff }` */
    val FpBadgeRose = Color(0xFFE5484D)
    /** `.fp-badge-apricot { background: rgba(240,162,58,.2); color: #b56b0e }` */
    val FpBadgeApricotBg = Color(0x33F0A23A)
    val FpBadgeApricotFg = Color(0xFFB56B0E)
    /** `.iconbtn.is-locating svg { color: #2563eb }` */
    val LocateTint = Color(0xFF2563EB)
    /** v0.3.5 `.home-notices-dot { background: #e11d48 }` —— 首页右上铃铛未读红点 */
    val NoticesDot = Color(0xFFE11D48)
    /** `.home-notices-dot { box-shadow: 0 2px 6px rgba(225,29,72,.36) }` */
    val NoticesDotShadow = Color(0x5CE11D48)

    // ── v0.3.5 河科汇资料库（`.hk-type-pill` / `.hk-tag-pill`，app.css:4664-4690）──
    /** `.hk-type-pill.is-pdf { background: rgba(79,70,229,.14); color: #4f46e5 }` */
    val HkPdfBg = Color(0x244F46E5)
    val HkPdfFg = Color(0xFF4F46E5)
    /** `.hk-type-pill.is-docx { background: rgba(2,132,199,.14); color: #0284c7 }` */
    val HkDocxBg = Color(0x240284C7)
    val HkDocxFg = Color(0xFF0284C7)
    /** `.hk-type-pill.is-ai { background: rgba(16,185,129,.14); color: #059669 }` */
    val HkAiBg = Color(0x2410B981)
    val HkAiFg = Color(0xFF059669)
    /** `.hk-tag-pill { background: var(--pill, rgba(148,163,184,.14)) }` */
    val HkPillBg = Color(0x2494A3B8)
    /** `.pf-dialog-scrim { background: rgba(10,14,24,.56) }` */
    val HkScrim = Color(0x8F0A0E18)

    // ── v0.3.5 取件快码（FastCodeModal.tsx 内联 `--fc-accent` 与 pf-dialog 变量）──
    /** 淘宝 / 菜鸟身份码 `--fc-accent: #ff5000` */
    val FcTaobao = Color(0xFFFF5000)
    /** 拼多多 `--fc-accent: #e02e24` */
    val FcPdd = Color(0xFFE02E24)
    /** 京东 `--fc-accent: #e1251b` */
    val FcJd = Color(0xFFE1251B)
    /** 抖音 `--fc-accent: #111827` */
    val FcDouyin = Color(0xFF111827)
    /** 快手 `--fc-accent: #ff4906` */
    val FcKuaishou = Color(0xFFFF4906)
    /** 得物 `--fc-accent: #00c2c7` */
    val FcDewu = Color(0xFF00C2C7)
    /** `.pf-dialog { --pf-card: #ffffff; --pf-text: #151822; --pf-secondary: #687082 }` */
    val FcDialogText = Color(0xFF151822)
    val FcDialogMuted = Color(0xFF687082)
    /** `.pf-dialog { --pf-divider: rgba(15,23,42,0.08) }` */
    val FcDialogDivider = Color(0x140F172A)
    /** `.fc-order-btn { background: rgba(15,23,42,0.04); border: 1px solid rgba(15,23,42,0.06) }` */
    val FcOrderBg = Color(0x0A0F172A)
    val FcOrderBorder = Color(0x0F0F172A)
    /** `.pf-dialog-scrim` 复用（别名） */
    val DialogScrim = HkScrim
    /** `.pf-dialog-scrim { background: rgba(10,14,24,.56) }` */
    val FcScrim = HkScrim

    // ── 9c. 首页考试倒计时卡（`app.css` galeery 版 834-869；对应 gallery/01-home.png） ──
    // ⚠️ HEAD 的 `app.css:1379-1414` 已把 `.exam-card` 简化为纯白卡（去掉 ::before 左条、
    //    去掉 urgent 的浅粉渐变）。CONTRACT §13.5.2 第 2 批的验收基准是 gallery/01-home.png，
    //    且负责人明确要求「浅粉底 + 左侧红条 + 右侧红字大数字」，故按截图那一版登记令牌。
    /** `.exam-card.urgent { background: linear-gradient(135deg, #fff6f5 0%, #ffffff 70%) }` */
    val ExamUrgentGradientStart = Color(0xFFFFF6F5)
    /** `.exam-card.urgent { border-color: #f8d4cf }` */
    val ExamUrgentBorder = Color(0xFFF8D4CF)
    /** `.exam-card.urgent::before { background: #e5484d }`（左 4px 竖条） */
    val ExamUrgentBar = Color(0xFFE5484D)
    /** `.exam-card.urgent .exam-card-tag { background: #ffe5e3; color: #cf2e33 }` */
    val ExamUrgentTagBg = Color(0xFFFFE5E3)
    val ExamUrgentTagFg = Color(0xFFCF2E33)
    /** `.exam-card.urgent .exam-card-count { background: #ffe5e3; color: #cf2e33 }` */
    val ExamUrgentCountBg = Color(0xFFFFE5E3)

    // ── 9d. 电费 / 空调卡（`1f4291d:app.css:198-215` 的低电量态；对应 gallery/06-campus-services.png） ──
    // ⚠️ HEAD 的 `app.css:170-185` 已把 `.power` 简化为白卡（去掉 64sp 白字、::after 玻璃圆斑、
    //    .power.low 的橙红渐变）。CONTRACT §13.5.2 第 2 批的验收基准是 gallery 截图，
    //    负责人要求逐项照搬，故按 1f4291d 那一版登记：
    //       .power        { color:#fff; background: linear-gradient(140deg, var(--power-from), var(--power-to)) }
    //       .power.low    { background: linear-gradient(140deg, var(--warn-from),   var(--warn-to))   }
    //       .power-main strong { font-size:64px; letter-spacing:-2px }
    //       .power-main em     { font-size:18px; opacity:.9 }
    //       .power-flag  { background: rgba(0,0,0,.2); color: inherit }
    // 本端不需要 power-from/to（白卡态）与 power::after，因为 gallery 里空调卡始终是
    // 「有读数 → low」的红渐变，从未展示无读数白卡。
    /** `.power.low { background: linear-gradient(140deg, var(--warn-from), var(--warn-to)) }` 起点 */
    val WarnFrom = Color(0xFFE15A47)
    /** `.power.low` 终点 */
    val WarnTo = Color(0xFFF5865F)
    /** `.power.low { box-shadow: 0 10px 28px color-mix(in srgb, var(--warn-from) 28%, transparent) }` */
    val WarnTint = Color(0xFFE15A47)
    /** `.power-flag { background: rgba(0,0,0,.2) }` */
    val FpBadgeInk = Color(0x33000000)

    // ── 10. 状态语义色（CONTRACT §3.0.1，业务语义，不随明暗变化） ─────────
    // 硬规则：绿只表示「有空位」。不得用作公告底色或装饰强调条。
    /** AVAILABLE 空闲 */
    val Available = Color(0xFF34C759)
    val AvailableBg = Color(0x1F34C759)   // rgba(52,199,89,0.12)
    val AvailableText = Color(0xFF248A3D)

    /** CHARGING 充电中 */
    val Charging = Color(0xFFFF9500)
    val ChargingBg = Color(0x1FFF9500)
    val ChargingText = Color(0xFFC93400)

    /** FAULT 故障 */
    val Fault = Color(0xFFFF3B30)
    val FaultBg = Color(0x1FFF3B30)
    val FaultText = Color(0xFFD70015)

    /** OFFLINE 离线 —— 唯一用 gray，禁止 #C7C7CC / #E5E5EA */
    val Offline = Color(0xFF8E8E93)
    val OfflineBg = Color(0x248E8E93)     // rgba(142,142,147,0.14)

    /** UNKNOWN 未知 */
    val Unknown = Color(0xFFAEAEB2)
    val UnknownBg = Color(0x24AEAEB2)

    // ── 11. 向后兼容别名（旧调用点仍可编译，值已全部切到 tokens.css） ──────
    val Label = Ink
    val Label2 = Grey
    val Label3 = Grey
    val Label4 = Faint
    val Bg = Ground
    val SubCard = Chip
    val SurfaceHigh = ChipGround
    val HairlineSoft = Hairline
    val FocusGradientTop = WashTop
    val FocusGradientBottom = WashBottom
    /** 焦点卡投影 rgba(82,79,208,0.28)：`--ik-shadow-wash` */
    val FocusShadow = Color(0x47524FD0)
}

/**
 * 深色令牌 —— 逐项翻译 tokens.css 的 `[data-theme="dark"]` 块。
 *
 * 状态色在深色下**保持不变**（业务语义不随明暗变化）。
 */
object CCDarkColor {
    val Iris = Color(0xFF8F85FF)
    val IrisTop = Color(0xFF9E95FF)
    val IrisPale = Color(0xFFB6AEF8)
    val IrisTint = Color(0x298F85FF)     // rgba(143,133,255,0.16)

    val WashTop = Color(0xFF373789)
    val WashBottom = Color(0xFF534DA8)

    val Ground = Color(0xFF0E0D12)
    val GroundTop = Color(0xFF121118)
    val Page = Color(0xFF0E0D12)
    val Card = Color(0xFF1C1B22)
    val Chip = Color(0xFF272630)
    val ChipGround = Color(0xFF23222B)
    val Hairline = Color(0x14FFFFFF)     // rgba(255,255,255,0.08)
    val Outline = Color(0x24FFFFFF)      // rgba(255,255,255,0.14)

    val Ink = Color(0xFFF4F3F7)
    val Body = Color(0xFFD8D7E0)
    val Grey = Color(0xFFA3A2AC)
    val Faint = Color(0xFF686774)
    val Slate = Color(0xFFC9C7DB)

    val HueApricot = Color(0xFFF2B45A)
    val HueRose = Color(0xFFF2838C)
    val HueBlue = Color(0xFF7AA0DB)
    val HueIris = Color(0xFF9E95FF)
    val HueTeal = Color(0xFF58C4CC)
    val HueNeutral = Color(0xFF9897A4)

    /** 深色玫瑰浅底：`rgba(242,131,140,.18)`（`.home-notices-pill.unread` 等深色覆写） */
    val HueRoseTint = Color(0x2EF2838C)

    // ── 深色考试倒计时卡（`[data-theme=dark] .exam-card.urgent`） ───────────
    /** `linear-gradient(135deg, #271b1f 0%, var(--card) 75%)` */
    val ExamUrgentGradientStart = Color(0xFF271B1F)
    /** `border-color: #4b2d33` */
    val ExamUrgentBorder = Color(0xFF4B2D33)
    /** `::before { background: #e5484d }` —— 明暗同值 */
    val ExamUrgentBar = Color(0xFFE5484D)
    /** `.exam-card-tag { background: rgba(255,118,118,.18); color: #ff8a8a }` */
    val ExamUrgentTagBg = Color(0x2EFF7676)
    val ExamUrgentTagFg = Color(0xFFFF8A8A)
    /** `.exam-card-count { background: rgba(255,118,118,.16) }` */
    val ExamUrgentCountBg = Color(0x29FF7676)

    /** 深色底栏玻璃底：`[data-theme="dark"] .mobile-nav { background: rgba(24,25,34,0.74) }` */
    val BackdropNav = Color(0xBD181922)
    /** 深色底栏描边 rgba(255,255,255,0.14) */
    val BackdropNavBorder = Color(0x24FFFFFF)
    /** 深色底栏投影 0 14px 36px rgba(0,0,0,0.52) */
    val BackdropNavShadow = Color(0x85000000)
    /** 深色滑块渐变 rgba(255,255,255,0.17) → rgba(255,255,255,0.08) */
    val TabPillTop = Color(0x2BFFFFFF)
    val TabPillBottom = Color(0x14FFFFFF)
    /** 深色滑块描边 rgba(255,255,255,0.16) */
    val TabPillBorder = Color(0x29FFFFFF)

    /** 深色分段轨道 rgba(255,255,255,0.08) */
    val SegTrack = Color(0x14FFFFFF)

    // ── 首页地图态底部浮层（app.css:3692-3698 的深色覆盖） ──
    /** 深色胶囊底 rgba(28,28,36,0.78)（app.css:3693） */
    val DockCapsuleBg = Color(0xC71C1C24)
    /** 深色胶囊描边 rgba(255,255,255,0.18)（app.css:3694） */
    val DockCapsuleBorder = Color(0x2EFFFFFF)
    /** 深色胶囊投影 0 8px 24px rgba(0,0,0,0.45)（app.css:3696） */
    val DockCapsuleShadow = Color(0x73000000)

    /** 深色胶囊白底：`[data-theme="dark"] .home-poi-capsule { background: rgba(28,27,34,0.96) }` */
    val CapsuleBg = Color(0xF51C1B22)
    /** 深色胶囊描边 rgba(255,255,255,0.12) */
    val CapsuleBorder = Color(0x1FFFFFFF)

    // 深色课程分类色（tokens.css `[data-theme="dark"]` 的 `--c-*`）
    val CatMath = Color(0xFF8AA8E6)
    val CatMech = Color(0xFF58C4CC)
    val CatElec = Color(0xFF6EB3F0)
    val CatPolit = Color(0xFFB5A6F5)
    val CatSport = Color(0xFFF2B45A)
    val CatLab = Color(0xFFF2838C)

    /** 深色 onPrimary / onSecondary：tokens.css `--brand-ink: #0f1018` */
    val BrandInk = Color(0xFF0F1018)

    // ── 状态语义色的深色文字档（DS-03）──────────────────────────────────
    // 参考端 `.cc-status-pill` / `.cc-kpi-card` 在深色下直接用填充色当文字色
    // （#34C759 / #FF9500 / #FF3B30），而不是浅色档的 #248A3D / #C93400 / #D70015
    // —— 后者在 #1C1B22 上对比度不足 2:1。
    val AvailableText = Color(0xFF34C759)
    val ChargingText = Color(0xFFFF9500)
    val FaultText = Color(0xFFFF3B30)
    val OfflineText = Color(0xFF8E8E93)

    // ── 学习通 Dashboard Hero 深色渐变（tokens.css dark `--warn-from/to`、`--power-from/to`）──
    val HeroUrgentFrom = Color(0xFF8C3B44)
    val HeroUrgentTo = Color(0xFFB34D57)
    val HeroClearFrom = Color(0xFF1B5E66)
    val HeroClearTo = Color(0xFF267C85)

    /** 深色状态浅底：同样是 12% 叠加，在深色卡上会自然变暗 */
    val AvailableBg = Color(0x2934C759)
    val ChargingBg = Color(0x29FF9500)
    val FaultBg = Color(0x29FF3B30)

    // ── 首页顶部悬浮栏的深色覆写（app.css:3059-3062、3135-3140、3171-3173） ──
    /** `[data-theme="dark"] .home-date-pill { background: rgba(28,27,34,.94) }` */
    val TopBarDatePillBg = Color(0xF01C1B22)
    /** `[data-theme="dark"] .home-left-pill / .home-morph-search { background: rgba(28,27,34,.95) }` */
    val TopBarPillBg = Color(0xF21C1B22)
    /** `[data-theme="dark"] .home-left-pill { border-color: rgba(255,255,255,.12) }` */
    val TopBarPillBorder = Color(0x1FFFFFFF)
    /** `[data-theme="dark"] .home-left-pill { box-shadow: 0 5px 18px rgba(0,0,0,.44) }` */
    val TopBarPillShadow = Color(0x70000000)
    /** 深色 `--ik-shadow-control: 0 2px 10px rgba(0,0,0,.32)` */
    val TopBarMorphOpenShadow = Color(0x52000000)

    // ── v0.3.5 河科汇资料库深色覆写（app.css:4670-4680）────────────────────
    val HkPdfBg = Color(0x33818CF8)      // rgba(129,140,248,.2)
    val HkPdfFg = Color(0xFFA5B4FC)
    val HkDocxBg = Color(0x3338BDF8)     // rgba(56,189,248,.2)
    val HkDocxFg = Color(0xFF7DD3FC)
    val HkAiBg = Color(0x3334D399)       // rgba(52,211,153,.2)
    val HkAiFg = Color(0xFF6EE7B7)

    // ── v0.3.5 取件快码深色覆写（`[data-theme=dark] .pf-dialog` / `.fc-order-btn`）──
    /** `--pf-card: #16171b` */
    val FcDialogCard = Color(0xFF16171B)
    /** `--pf-text: #f3f4f8` */
    val FcDialogText = Color(0xFFF3F4F8)
    /** `--pf-secondary: #989dad` */
    val FcDialogMuted = Color(0xFF989DAD)
    /** `--pf-divider: rgba(255,255,255,0.1)` */
    val FcDialogDivider = Color(0x1AFFFFFF)
    /** `.fc-order-btn { background: rgba(255,255,255,0.06); border: rgba(255,255,255,0.09) }` */
    val FcOrderBg = Color(0x0FFFFFFF)
    val FcOrderBorder = Color(0x17FFFFFF)
    /** `.fc-hero-copy strong` 深色 `#f4f6fc` / `.fc-order-btn strong` `#eef2ff` */
    val FcHeroTitle = Color(0xFFF4F6FC)
    val FcOrderTitle = Color(0xFFEEF2FF)
}

/**
 * 语义色的明暗自动切换（DS-03）—— 供页面直接读取，避免每处手写
 * `if (dark) CCDarkColor.X else CCColor.X` 时漏掉一路。
 *
 * 只收录「必须随明暗切换」的颜色。业务状态**填充色**（`CCColor.Available` 等）
 * 不在这里：契约 §3.0.1 规定状态色不随明暗变化。
 */
object CCThemeColor {
    /** 品牌主色：浅色 #5548d9 / 深色 #8f85ff（深色下在 #1c1b22 上对比度 > 4.5:1） */
    val iris: Color @Composable get() =
        if (LocalIsDark.current) CCDarkColor.Iris else CCColor.Iris

    /** 品牌浅底：浅色 rgba(85,72,217,.1) / 深色 rgba(143,133,255,.16) */
    val irisTint: Color @Composable get() =
        if (LocalIsDark.current) CCDarkColor.IrisTint else CCColor.IrisTint

    /** 卡片 / 次级容器底 */
    val chip: Color @Composable get() =
        if (LocalIsDark.current) CCDarkColor.Chip else CCColor.Chip

    val card: Color @Composable get() =
        if (LocalIsDark.current) CCDarkColor.Card else CCColor.Card

    val slate: Color @Composable get() =
        if (LocalIsDark.current) CCDarkColor.Slate else CCColor.Slate

    val hairline: Color @Composable get() =
        if (LocalIsDark.current) CCDarkColor.Hairline else CCColor.Hairline

    /**
     * 警示浅底（充电中橙）：浅色 12% / 深色 16%。
     * 深色下浅底必须更亮一点才能在 #1c1b22 上被看出来。
     */
    val chargingBg: Color @Composable get() =
        if (LocalIsDark.current) CCDarkColor.ChargingBg else CCColor.ChargingBg

    /** 警示文字：浅色 #C93400（深红，用于白底）/ 深色 #FF9500（亮橙，用于深底） */
    val chargingText: Color @Composable get() =
        if (LocalIsDark.current) CCDarkColor.ChargingText else CCColor.ChargingText

    /** 空闲浅底 */
    val availableBg: Color @Composable get() =
        if (LocalIsDark.current) CCDarkColor.AvailableBg else CCColor.AvailableBg

    /** 空闲文字：浅色 #248A3D / 深色 #34C759 */
    val availableText: Color @Composable get() =
        if (LocalIsDark.current) CCDarkColor.AvailableText else CCColor.AvailableText

    /** 故障浅底 / 文字 */
    val faultBg: Color @Composable get() =
        if (LocalIsDark.current) CCDarkColor.FaultBg else CCColor.FaultBg

    val faultText: Color @Composable get() =
        if (LocalIsDark.current) CCDarkColor.FaultText else CCColor.FaultText

    val offlineBg: Color @Composable get() =
        if (LocalIsDark.current) Color(0x298E8E93) else CCColor.OfflineBg

    val offlineText: Color @Composable get() =
        if (LocalIsDark.current) CCDarkColor.OfflineText else CCColor.Offline

    /** 内容柔色：青 / 蓝 / 玫瑰（深色各有一档更亮的版本） */
    val hueTeal: Color @Composable get() =
        if (LocalIsDark.current) CCDarkColor.HueTeal else CCColor.HueTeal

    val hueTealTint: Color @Composable get() =
        if (LocalIsDark.current) Color(0x2958C4CC) else CCColor.HueTealTint

    val hueBlue: Color @Composable get() =
        if (LocalIsDark.current) CCDarkColor.HueBlue else CCColor.HueBlue

    val hueBlueTint: Color @Composable get() =
        if (LocalIsDark.current) Color(0x297AA0DB) else CCColor.HueBlueTint

    val roseInk: Color @Composable get() =
        if (LocalIsDark.current) CCDarkColor.HueRose else CCColor.RoseInk

    /** 玫瑰柔底（`rgba(236,111,120,.13)`，深色 `rgba(242,131,140,.18)`） */
    val roseTintSoft: Color @Composable get() =
        if (LocalIsDark.current) CCDarkColor.HueRoseTint else CCColor.RoseTintSoft

    /** 柔色 apricot（深色 #f2b45a） */
    val hueApricot: Color @Composable get() =
        if (LocalIsDark.current) CCDarkColor.HueApricot else CCColor.HueApricot

    /** 考试安全模式按钮（浅色 #059669 / 深色亮绿 #34d399） */
    val examSafeBtn: Color @Composable get() =
        if (LocalIsDark.current) Color(0xFF34D399) else CCColor.ExamSafeBtn

    /** 考试紧急红底（浅色 #FFE5E3 / 深色 rgba(255,118,118,.16)） */
    val examUrgentCountBg: Color @Composable get() =
        if (LocalIsDark.current) CCDarkColor.ExamUrgentCountBg else CCColor.ExamUrgentCountBg

    val examUrgentTagFg: Color @Composable get() =
        if (LocalIsDark.current) CCDarkColor.ExamUrgentTagFg else CCColor.ExamUrgentTagFg
}

/**
 * 阴影 —— DESIGN.md §6「紫灰柔光阴影」。
 *
 * ## 为什么不是中性黑
 * kexiaomiao 的阴影色相统一带紫（rgba(58,46,92,·)），是设计语言的一部分：
 * 中性黑会把画面压成「网页默认投影」，失去冷珍珠底上的柔光感。
 *
 * ## Compose 的近似方式
 * `Modifier.shadow` 不支持 CSS 多层阴影，只能取「主层偏移+模糊」作为 elevation，
 * 把两层 alpha 合并成一个投影色。所以这里是**渲染近似值**，不是逐字等价：
 *
 * | 语义 | CSS 原文（DESIGN.md §6） | Compose |
 * |---|---|---|
 * | card | rgba(58,46,92,.07) 0 6 28 + rgba(58,46,92,.03) 0 1 4 | elev 6dp, alpha .10 |
 * | control | rgba(58,46,92,.10) 0 3 14 | elev 3dp, alpha .10 |
 * | wash | rgba(161,131,180,.30) 0 8 28 | elev 8dp, 保留色相 |
 * | iris | rgba(94,85,214,.42) 0 8 28 | elev 8dp, 保留色相 |
 * | halo | rgba(140,123,224,.22) 0 8 32 | elev 8dp, 保留色相 |
 * | sheet | rgba(90,62,140,.14) 0 −6 44 | elev 6dp（Y 负向 Compose 不支持） |
 *
 * 注：DESIGN.md §6 末句「SwiftUI shadow(radius:) 取 CSS blur 的一半」——
 * Compose 的 `elevation` 语义接近 blur/2，所以上表的 elev 取的就是 CSS blur 的一半。
 */
object CCShadow {
    /** rgba(58,46,92,·) 的紫灰色相 */
    val VioletGrey = Color(0xFF3A2E5C)

    val CardElevation = 6.dp
    val CardAlpha = 0.10f

    val ControlElevation = 3.dp
    val ControlAlpha = 0.10f

    val TabElevation = 6.dp
    val TabAlpha = 0.15f

    /**
     * 焦点卡彩色投影 `--ik-shadow-wash: 0 8px 28px rgba(82,79,208,.28)`。
     *
     * DS-10 修正：此前登记成 rgba(161,131,180,.30)（`.power::after` 的玻璃圆斑色），
     * 与 tokens.css 的 wash 投影不符。0.28 × 255 ≈ 71 → alpha `0x47`。
     */
    val WashElevation = 8.dp
    val WashColor = Color(0x47524FD0)
    /** 深色 `--ik-shadow-wash: 0 8px 24px rgba(0,0,0,.36)`（0.36×255≈92） */
    val WashDarkColor = Color(0x5C000000)
    /** 兼容旧名 */
    val IrisElevation = 8.dp
    /** `--ik-shadow-iris` rgba(85,72,217,0.34) → 0x57 = 87/255 */
    val IrisColor = Color(0x575548D9)
    /** 深色 `--ik-shadow-iris: 0 4px 16px rgba(94,85,214,0.42)` */
    val IrisFloatColor = Color(0x6B5E55D6)

    val SheetElevation = 6.dp
    /** rgba(90,62,140,0.14) */
    val SheetColor = Color(0x245A3E8C)

    /** 地图态胶囊收起投影 0 6px 20px（app.css:3279）；Compose 取 blur/2 */
    val DockCapsuleElevation = 6.dp
    /** 胶囊展开投影 0 10px 28px（app.css:3300） */
    val DockCapsuleOpenElevation = 10.dp
    /** 选中建筑浮卡投影 0 10px 30px（app.css:3248） */
    val SelectedFloatElevation = 10.dp

    /** Halo rgba(140,123,224,.22) */
    val HaloElevation = 8.dp
    val HaloColor = Color(0x388C7BE0)
}

/**
 * 圆角刻度 —— tokens.css §8（Continuous / Squircle Scale）。
 *
 * 注：DESIGN.md 前言的 `thumb: 9px` 与 tokens.css 的 `--ik-radius-thumb: 10px`
 * 不一致，**以 tokens.css 为准**（它是运行时的唯一真源）。
 */
object CCRadius {
    /** `--ik-radius-thumb` 10px 缩略图、小图标底、控件 */
    val Thumb = 10.dp
    /** `--ik-radius-picture` 13px 图片 */
    val Picture = 13.dp
    /** `--ik-radius-tile` 18px 服务 tile */
    val Tile = 18.dp
    /** `--ik-radius-card` 20px 常规卡、焦点卡 */
    val Card = 20.dp
    /** `--ik-radius-suggestion` 22px 建议卡 */
    val Suggestion = 22.dp
    /** `--ik-radius-sheet` 34px 底部抽屉 */
    val Sheet = 34.dp
    /** `--ik-radius-full` 胶囊 */
    val Full = 9999.dp

    /**
     * `.exam-card-count { border-radius: 16px }`（gallery 版 `app.css:863`）。
     *
     * 组件级实测值，不属于 tokens.css 的 8 档圆角刻度；登记在这里是为了
     * 让 `HomeExamCard` 不写裸 `16.dp`。改值前先回到 app.css 核对。
     */
    val ExamCount = 16.dp

    /**
     * `.pf-dialog { border-radius: 24px }`（profile-system.css:1671）。
     * 组件级实测值，不属于 tokens.css 的 8 档圆角刻度。
     */
    val Dialog = 24.dp

    // 向后兼容别名
    val Sm = Thumb
    val Control = Thumb
    val Ios = Picture
    val LargeCard = Card
    val Xl = Card
    val TabBarGlass = Full
}

/** 间距与控件尺寸 —— tokens.css §9 */
object CCSpace {
    /** `--ik-space-side` 16px 页面左右边距 */
    val Side = 16.dp
    /** `--ik-space-gap` 12px 卡片间距 */
    val CardGap = 12.dp
    /** `--ik-space-pad` 14px 卡片内边距 */
    val CardPad = 14.dp
    /** `--ik-control-size` 38px 圆形图标按钮 */
    val Control = 38.dp
    /** `--ik-float-size` 56px 悬浮按钮 */
    val Float = 56.dp
    /** 区块之间的呼吸间距（app.css `.home { gap: var(--ik-space-gap) }` 用 12） */
    val Section = 12.dp
    /** 标题块 → 第一张卡：DESIGN.md §5「14–16pt」 */
    val TitleToCard = 16.dp
    /** 分组标签上 18 / 下 8（DESIGN.md §4 Section Label） */
    val SectionLabelTop = 18.dp
    val SectionLabelBottom = 8.dp

    // ── 首页地图态底部浮层（app.css:3228-3470、3614-3633 实测） ──
    /** `.home-map-dock` 左右 14px（app.css:3230-3231） */
    val DockSide = 14.dp
    /** `.home-map-dock` 与底栏的间距 14px（app.css:3232） */
    val DockBottomOffset = 14.dp
    /** `.home-map-dock` 竖排 gap 10px（app.css:3236、3614） */
    val DockGap = 10.dp
    /** `.home-poi-dock` 竖排 gap 8px（app.css:3266）；展开态归零（:3270） */
    val PoiDockGap = 8.dp
    /** `.home-poi-capsule` 收起 42dp（app.css:3617）；移动端 40dp（:3275） */
    val PoiCapsuleHeight = 42.dp
    /** `.home-poi-capsule.is-open` 展开 48dp（app.css:3621）；移动端 46dp（:3298） */
    val PoiCapsuleOpenHeight = 48.dp
    /** `.home-poi-capsule` 展开态最小宽度 100%（app.css:3296） */
    val PoiCapsuleMinWidth = 112.dp
    /**
     * 带徽标的胶囊收起宽度增量。
     *
     * CSS 的宽度是 `max-content`，`.fp-badge` 19dp + 触发区 gap 5dp 会让
     * 「充电桩」胶囊比 112dp 的 min-width 多出约 8dp（app.css:3519-3530、3314）。
     * Compose 没有 max-content 动画，用「112 + 8」作为收起宽度。
     */
    val PoiCapsuleBadgeExtra = 8.dp
    /** `.cm-selected-card` padding 15 / 16（app.css:2847-2852） */
    val SelectedCardHPad = 16.dp
    val SelectedCardVPad = 15.dp
    /** `.cm-selected-card` gap 10px（app.css:2850） */
    val SelectedCardGap = 10.dp
    /** `.cm-class-chip` padding 4 / 9（app.css:2876） */
    val ClassChipHPad = 9.dp
    val ClassChipVPad = 4.dp
    /** `.cm-hero-actions` gap 8px（app.css:2621-2626） */
    val HeroActionGap = 8.dp
    /** `.softbtn` min-height 42px、padding 9 / 16（app.css:82-85） */
    val SoftButtonHeight = 42.dp
    val SoftButtonHPad = 16.dp
    /** `.fp-icon` 24dp 圆（app.css:3505-3512） */
    val PoiIconSize = 24.dp
    /** `.hpc-trigger` padding 0 / 11（app.css:3309-3315）；桌面端 0 / 14（:3623） */
    val PoiTriggerHPad = 11.dp
    /** `.hpc-trigger` gap 5px（app.css:3314） */
    val PoiTriggerGap = 5.dp
    /** `.hpc-options` padding 0 6 0 8（app.css:3335） */
    val PoiOptionsStart = 8.dp
    val PoiOptionsEnd = 6.dp
    /** `.hpc-chip` 34dp 高、0 / 11 padding（app.css:3357-3370） */
    val PoiChipHeight = 34.dp
    val PoiChipHPad = 11.dp
    /** `.hpc-scroll` gap 6px（app.css:3351） */
    val PoiChipGap = 6.dp
    /** `.hmd-back` / `.hmd-close` 34dp 圆（app.css:3383-3393、3761-3771） */
    val DockRoundButton = 34.dp
    /** `.home-dock-sheet-btn` 38dp 高、padding 0 / 18（app.css:3398-3399） */
    val DockSheetButtonHeight = 38.dp
    val DockSheetButtonHPad = 18.dp
    /** `.home-sheet-handle-btn` 20dp 高、`.home-sheet-handle` 38×4（app.css:3459-3470） */
    val SheetHandleButtonHeight = 20.dp
    val SheetHandleWidth = 38.dp
    val SheetHandleHeight = 4.dp
}

/**
 * 字号阶梯 —— 来源 `DESIGN.md §3 Hierarchy`。
 *
 * tokens.css 只有颜色/圆角/间距，**字号只存在于 DESIGN.md**，所以这一节的真源是 DESIGN.md。
 * 行高与字距同样逐条照抄（如 Screen Title 31pt/700/−0.5）。
 *
 * ⚠️ 中文注意：DESIGN.md §3 明确「中文标题不加负字距；中文段落与建议文本行高 1.5」。
 * 因此下面每个条目都给了 `letterSpacing` 与 `lineHeight`，中文场景请用 `chinese = true`
 * 的辅助函数（见 `CCTextStyle`）。
 */
object CCFontSize {
    /** Hero Figure 58pt 700 白 −1.5（仅焦点卡/汇总卡，一屏一个） */
    val Hero = 58.sp
    /** Screen Title 31pt 700 Ink −0.5 */
    val ScreenTitle = 31.sp
    /** Side Figure 21pt 700 白/Ink */
    val SideFigure = 21.sp
    /** Suggestion 19pt 600 Slate（中文 17pt） */
    val Suggestion = 19.sp
    /** Group Head 18pt 700 Ink */
    val GroupHead = 18.sp
    /** Item Title 16.5–17pt 600 Ink */
    val ItemTitle = 16.5.sp
    /** Row Label 16.5pt 400 Ink */
    val RowLabel = 16.5.sp
    /** Row Value 16pt 400 Grey */
    val RowValue = 16.sp
    /** Reading Body 16pt 400 Body，+3pt leading */
    val ReadingBody = 16.sp
    /** Card Body 15pt 400 Body，+2.5pt leading */
    val CardBody = 15.sp
    /** Section Label 15pt 600 Grey */
    val SectionLabel = 15.sp
    /** Subtitle 14pt 400 Grey / 13.5pt 600（在标题上方时） */
    val Subtitle = 14.sp
    val SubtitleAbove = 13.5.sp
    /** Note 12.5–13pt 400 Grey */
    val Note = 13.sp
    val NoteSmall = 12.5.sp
    /** Micro 11–11.5pt 500–600 Faint */
    val Micro = 11.sp
    val MicroSmall = 11.5.sp

    // ── 组件实测值（app.css） ──
    /** `app.css:30` 全局 `small { font-size: 12px }` —— `.tile-value small` / `.notice-copy small` / `.power-flag` */
    val SmallText = 12.sp
    /** `.power-title` 14.5px/600（`app.css:188`） */
    val PowerTitle = 14.5.sp
    /** `.power-seg button` 12.5px/600（`app.css:229`） */
    val PowerSeg = 12.5.sp
    /** `.power-state b` 17px/1.4（`app.css:1367` 补丁块） */
    val PowerStateTitle = 17.sp
    /** `.tile-value strong` 26px/700/−0.5 */
    val TileMetric = 26.sp
    /** `.tile-label` 12.5px grey */
    val TileLabel = 12.5.sp
    /** `.mobile-nav button` 10.5px */
    val TabLabel = 10.5.sp
    /** `.focus-course b` 21px/700/1.28 */
    val FocusTitle = 21.sp
    /** `.focus-tag` 12.5px/600 */
    val FocusTag = 12.5.sp
    /** `.focus-time` 13.5px/500 */
    val FocusTime = 13.5.sp
    /** `.lg-lite-seg-md button` 0.84rem ≈ 13.4px */
    val SegMd = 13.4.sp
    /** `.lg-lite-seg-sm button` 0.78rem ≈ 12.5px */
    val SegSm = 12.5.sp
    /** `.lg-lite-seg-lg button` 0.9rem ≈ 14.4px */
    val SegLg = 14.4.sp

    // ── 首页顶部悬浮栏（app.css:3049、3057、3196、3544） ──
    /** `.home-date-pill b` 14px/700 */
    val TopBarDate = 14.sp
    /** `.home-search-row b` 14.5px */
    val TopBarSearchRow = 14.5.sp

    // ── 首页地图态底部浮层（Home.tsx:864-1063） ──
    /** `.pill` 11px（app.css:75、2831） */
    val DockPill = 11.sp
    /** `.cm-selected-head h3` 17px（app.css:2859-2862） */
    val SelectedTitle = 17.sp
    /** `.cm-focus-hint` 12px/550（app.css:2863-2869） */
    val SelectedFocusHint = 12.sp
    /** `.cm-selected-desc` 13px（app.css:2841-2846） */
    val SelectedDesc = 13.sp
    /** `.cm-class-chip` 11.5px/550（app.css:2875-2882） */
    val ClassChip = 11.5.sp
    /** `.softbtn` 13px/600（app.css:82-85） */
    val SoftButton = 13.sp
    /** `.hpc-label` 12.5px/650（app.css:3324-3328、3623） */
    val PoiLabel = 12.5.sp
    /** `.fp-badge` 11px/700（app.css:3519-3530） */
    val PoiBadge = 11.sp
    /** `.hpc-chip` 12.5px/600（app.css:3357-3370） */
    val PoiChip = 12.5.sp
    /** `.hpc-chip em` 11px/700（app.css:3371-3376） */
    val PoiChipBadge = 11.sp
    /** `.home-dock-sheet-btn` 12.5px/650（app.css:3395-3412） */
    val DockSheetButton = 12.5.sp

    // ── 首页抽屉卡片（Home.tsx:1237-1349） ──
    /** `.exam-card-copy b` 17px/1.35（gallery 版 app.css:859） */
    val HomeExamTitle = 17.sp
    /** `.exam-card-count strong` 32px/700/−1（gallery 版 app.css:868） */
    val HomeExamCount = 32.sp
    /** `.home-notices-title b` 15.5px/600（app.css:1439） */
    val HomeNoticeHeading = 15.5.sp
    /** `.home-notice-body b` 14.5px/600（app.css:1456） */
    val HomeNoticeTitle = 14.5.sp
    /** `.badge` 10px/700（app.css:318） */
    val HomeBadge = 10.sp

    // ── 向后兼容别名 ──
    val Metric = Hero
    val H1 = ScreenTitle
    val H2 = SideFigure
    val H3 = ItemTitle
    val Body = CardBody
    val Sm = Note
    val Xs = Micro
}

/**
 * 动效 —— tokens.css §10。
 *   spring cubic-bezier(0.22, 1, 0.36, 1)
 *   press  cubic-bezier(0.2, 0.9, 0.3, 1)
 *
 * 另含 DESIGN.md §6「Motion: gentle springs, 250–350ms；卡片淡入上浮 8pt；
 * 悬浮圆钮按压缩到 0.94」与 app.css 的底栏滑块 340ms。
 */
object CCMotion {
    const val SPRING_X1 = 0.22f
    const val SPRING_Y1 = 1f
    const val SPRING_X2 = 0.36f
    const val SPRING_Y2 = 1f

    const val PRESS_X1 = 0.2f
    const val PRESS_Y1 = 0.9f
    const val PRESS_X2 = 0.3f
    const val PRESS_Y2 = 1f

    /** `--ik-spring`: cubic-bezier(0.22, 1, 0.36, 1) */
    val SpringEasing: Easing = CubicBezierEasing(SPRING_X1, SPRING_Y1, SPRING_X2, SPRING_Y2)
    /** `--press`: cubic-bezier(0.2, 0.9, 0.3, 1) */
    val PressEasing: Easing = CubicBezierEasing(PRESS_X1, PRESS_Y1, PRESS_X2, PRESS_Y2)
    /** 课表/周次抽屉过冲缓动 cubic-bezier(0.25, 1.45, 0.4, 1) */
    val ScheduleSpringEasing: Easing = CubicBezierEasing(0.25f, 1.45f, 0.4f, 1f)

    fun duration(ms: Int, reduced: Boolean): Int = if (reduced) REDUCED_MS else ms

    /** DESIGN.md §6：悬浮圆钮按压缩到 0.94；卡片/按钮 0.97 */
    const val TAP_SCALE = 0.97f
    /** `.schedule-clickable:active { transform: scale(0.99) }`（app.css:1815-1817） */
    const val SCHEDULE_PRESS_SCALE = 0.99f
    /** 全局 `button:active { transform: scale(.975) }`（app.css:22） */
    const val BUTTON_PRESS_SCALE = 0.975f
    const val FLOAT_PRESS_SCALE = 0.94f
    /** `.iconbtn:active` / `.mobile-nav button:active`：scale(.93) */
    const val CONTROL_PRESS_SCALE = 0.93f

    /** DESIGN.md §6「250–350ms」取中值 */
    const val FAST_MS = 180
    const val BASE_MS = 280
    const val SLOW_MS = 420
    /** 底栏滑块位移 340ms（app.css `.mobile-nav-pill`） */
    const val PILL_MS = 340
    /** 全屏抽屉升降 340ms（`.home-sheet-wrap { transition: transform 340ms var(--ik-spring) }`，app.css:3438） */
    const val SHEET_MS = 340
    /** 首页顶栏会 push 上移 320ms（`.home-map-topbar { transition: transform 320ms }`） */
    const val RESET_MS = 320
    /** 搜索圆钮变形 340ms（`.home-morph-search { transition: width 340ms var(--ik-spring) }`） */
    const val MORPH_MS = 340
    /** 搜索输入框淡入 200ms（`.home-morph-input { transition: opacity 200ms ease 70ms }`） */
    const val INPUT_FADE_MS = 200
    /** 关闭钮淡入 160ms（`.home-morph-close { transition: opacity 160ms ease 80ms }`） */
    const val CLOSE_FADE_MS = 160
    /** 关闭钮缩放 220ms（`.home-morph-close { transition: transform 220ms var(--ik-spring) 60ms }`） */
    const val CLOSE_SCALE_MS = 220
    /** 顶栏淡出 220ms（`.home-map-topbar { transition: opacity 220ms ease }`） */
    const val TOPBAR_FADE_MS = 220
    /** 焦点卡小绿点 pulse 1.6s */
    const val LIVE_DOT_MS = 1600
    /** 卡片入场「淡入上浮 8pt」 */
    const val CARD_RISE_DP = 8

    /** 减少动态效果时的替代时长 */
    const val REDUCED_MS = 0
}

/**
 * 液态玻璃参数 —— **真源是 `app.css` 的 `.mobile-nav`**，不是 GLASS-TABBAR-SPEC.md。
 *
 * ```
 * left/right      16px，max-width 440px，bottom safe+8px
 * padding         5px
 * border-radius   9999px
 * background      rgba(255,255,255,0.72)
 * backdrop-filter blur(26px) saturate(190%)
 * border          1px solid rgba(255,255,255,0.78)
 * box-shadow      0 12px 32px rgba(24,30,56,.13), 0 1px 2px rgba(24,30,56,.05),
 *                 inset 0 1.5px 1px rgba(255,255,255,.96), inset 0 -1px 1px rgba(15,23,42,.05)
 * 按钮高度        48px，字号 10.5px，图标盒 26×22px
 * 滑块            top/left 5px，宽 (100%-10px)/4，圆角 9999px，
 *                 渐变 rgba(255,255,255,.94)→rgba(236,238,252,.82)，
 *                 描边 rgba(79,70,229,.12)
 * ```
 *
 * ⚠️ CONTRACT §7.2 里写的 344×62 / 0.40 / blur 4px 是**小程序端**实测值。
 * 最终裁决（2026-12-13）以 kexiaomiao 为视觉真源，故 Android 采用下面这组。
 */
object CCGlass {
    /** 底栏左右外边距 16px */
    val SideMargin = 16.dp
    /** 底栏最大宽度 440px */
    val MaxWidth = 440.dp
    /** 距底部 safe-area + 8px */
    val BottomMargin = 8.dp
    /** padding: 5px */
    val Padding = 5.dp
    /** 按钮高度 48px */
    val ButtonHeight = 48.dp
    /** 图标盒 26 × 22px */
    val IconBoxWidth = 26.dp
    val IconBoxHeight = 22.dp
    /** 背景 rgba(255,255,255,0.80)（v0.3.5 app.css:1247） */
    val Background = Color(0xCCFFFFFF)
    /** 描边 rgba(255,255,255,0.78) */
    val Border = Color(0xC7FFFFFF)
    /** backdrop-filter blur(14px)（v0.3.5 app.css:1248） */
    val BlurRadiusDp = 14.dp
    /** saturate(150%)（v0.3.5 app.css:1249） */
    const val Saturate = 1.50f
    /** 外投影 0 12px 32px rgba(24,30,56,.13) */
    val ShadowColor = Color(0x21181E38)
    val ShadowElevation = 12.dp
    /** 顶部内高光 inset 0 1.5px 1px rgba(255,255,255,.96) */
    val InnerHighlight = Color(0xF5FFFFFF)

    // 向后兼容别名
    val TabBarWidth = MaxWidth
    val TabBarHeight = 58.dp       // 48 + 5*2
    val TabBarBackground = Background
    val TabBarBorder = Border
}

/**
 * 触摸目标 —— DESIGN.md §8「control circles 38pt drawn / 44pt hit; rows ≥46pt」。
 *
 * 这是**无障碍要求**，不是视觉参数：视觉可以是 38dp，命中区必须 ≥44dp。
 */
object CCTouch {
    val MinHit = 44.dp
    val RowMinHeight = 46.dp
    val ListRow = 52.dp
    val TwoLineRow = 62.dp
    val FactRow = 48.dp
}
