package cn.edu.haust.campusassistant.core.design.component

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import cn.edu.haust.campusassistant.core.design.token.CCFontSize

/**
 * 排版 —— 逐条翻译 `DESIGN.md §3 Hierarchy`。
 *
 * ## 为什么要一个 helper，而不是直接写 Text(fontSize=…)
 * DESIGN.md 里有两条**中文专属规则**，散落在各处时必然有人漏掉：
 * 1. 「No negative tracking on Chinese titles」—— 中文标题不加负字距。
 *    英文 Screen Title 是 −0.5pt，中文必须归零，否则字会挤在一起。
 * 2. 「Chinese paragraphs and suggestion text get line height 1.5」——
 *    中文段落行高必须 1.5，不是英文的 1.3–1.35。
 *
 * 所以这里给每个层级提供两个版本：`Xxx`（英文口径）与 `XxxZh`（中文口径）。
 * 中文界面**一律用 Zh 版本**。
 *
 * ## 层级表（DESIGN.md §3）
 * | Role | Size | Weight | Notes |
 * |---|---|---|---|
 * | Hero Figure | 58 | 700 | White, −1.5, 仅汇总卡 |
 * | Screen Title | 31 | 700 | Ink, −0.5 |
 * | Side Figure | 21 | 700 | |
 * | Suggestion | 19（中文 17） | 600 | Slate |
 * | Group Head | 18 | 700 | Ink |
 * | Item Title | 16.5–17 | 600 | Ink |
 * | Row Label | 16.5 | 400 | Ink |
 * | Row Value | 16 | 400 | Grey |
 * | Card Body | 15 | 400 | Body, +2.5 leading |
 * | Section Label | 15 | 600 | Grey |
 * | Subtitle | 14 | 400 | Grey；在标题上方时 13.5/600 |
 * | Note | 12.5–13 | 400 | Grey |
 * | Micro | 11–11.5 | 500–600 | Faint |
 */
object CCTextStyle {

    /** Hero Figure：58pt/700/−1.5，行高 1.0（DESIGN.md front matter） */
    fun hero(): TextStyle = TextStyle(
        fontSize = CCFontSize.Hero,
        fontWeight = FontWeight.Bold,
        lineHeight = 58.sp,
        letterSpacing = (-1.5).sp,
    )

    /** Screen Title：31pt/700/−0.5，行高 1.15 */
    fun screenTitle(): TextStyle = TextStyle(
        fontSize = CCFontSize.ScreenTitle,
        fontWeight = FontWeight.Bold,
        lineHeight = 36.sp,          // 31 * 1.15
        letterSpacing = (-0.5).sp,
    )

    /** Screen Title 中文版：字距归零（DESIGN.md §3 Font Family） */
    fun screenTitleZh(): TextStyle = screenTitle().copy(letterSpacing = 0.sp)

    /** Side Figure：21pt/700/1.15 */
    fun sideFigure(): TextStyle = TextStyle(
        fontSize = CCFontSize.SideFigure,
        fontWeight = FontWeight.Bold,
        lineHeight = 24.sp,
    )

    /** Suggestion：19pt/600，中文 17pt，行高 1.5（中文） */
    fun suggestion(zh: Boolean = true): TextStyle = TextStyle(
        fontSize = if (zh) 17.sp else CCFontSize.Suggestion,
        fontWeight = FontWeight.SemiBold,
        lineHeight = if (zh) 26.sp else 25.sp,
    )

    /** Group Head：18pt/700 */
    fun groupHead(): TextStyle = TextStyle(
        fontSize = CCFontSize.GroupHead,
        fontWeight = FontWeight.Bold,
        lineHeight = 23.sp,
    )

    /** Item Title：16.5pt/600，中文行高 1.5 */
    fun itemTitle(zh: Boolean = true): TextStyle = TextStyle(
        fontSize = CCFontSize.ItemTitle,
        fontWeight = FontWeight.SemiBold,
        lineHeight = if (zh) 25.sp else 21.sp,
    )

    /** Row Label：16.5pt/400 */
    fun rowLabel(): TextStyle = TextStyle(
        fontSize = CCFontSize.RowLabel,
        fontWeight = FontWeight.Normal,
        lineHeight = 22.sp,
    )

    /** Row Value：16pt/400 Grey */
    fun rowValue(): TextStyle = TextStyle(
        fontSize = CCFontSize.RowValue,
        fontWeight = FontWeight.Normal,
        lineHeight = 22.sp,
    )

    /** Card Body：15pt/400，+2.5pt leading → 行高 1.5（中文） */
    fun cardBody(zh: Boolean = true): TextStyle = TextStyle(
        fontSize = CCFontSize.CardBody,
        fontWeight = FontWeight.Normal,
        lineHeight = if (zh) 23.sp else 20.sp,
    )

    /** Reading Body：16pt/400，+3pt leading */
    fun readingBody(zh: Boolean = true): TextStyle = TextStyle(
        fontSize = CCFontSize.ReadingBody,
        fontWeight = FontWeight.Normal,
        lineHeight = if (zh) 27.sp else 24.sp,
    )

    /** Section Label：15pt/600 Grey */
    fun sectionLabel(): TextStyle = TextStyle(
        fontSize = CCFontSize.SectionLabel,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 20.sp,
    )

    /** Subtitle（标题下方）：14pt/400 Grey */
    fun subtitle(): TextStyle = TextStyle(
        fontSize = CCFontSize.Subtitle,
        fontWeight = FontWeight.Normal,
        lineHeight = 19.sp,
    )

    /** Subtitle（标题上方，kexiaomiao 的 `.top-eyebrow`）：13.5pt/600 Grey */
    fun subtitleAbove(): TextStyle = TextStyle(
        fontSize = CCFontSize.SubtitleAbove,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 18.sp,
    )

    /** Note：13pt/400 Grey */
    fun note(): TextStyle = TextStyle(
        fontSize = CCFontSize.Note,
        fontWeight = FontWeight.Normal,
        lineHeight = 18.sp,
    )

    /** Micro：11pt/500–600 Faint */
    fun micro(semibold: Boolean = false): TextStyle = TextStyle(
        fontSize = CCFontSize.Micro,
        fontWeight = if (semibold) FontWeight.SemiBold else FontWeight.Medium,
        lineHeight = 14.sp,
    )

    // ── 组件专用（app.css 实测） ──

    /** `.tile-value strong`：26px/700/−0.5 */
    fun tileMetric(): TextStyle = TextStyle(
        fontSize = CCFontSize.TileMetric,
        fontWeight = FontWeight.Bold,
        lineHeight = 31.sp,
        letterSpacing = (-0.5).sp,
    )

    /** `.focus-course b`：21px/700/1.28 */
    fun focusTitle(): TextStyle = TextStyle(
        fontSize = CCFontSize.FocusTitle,
        fontWeight = FontWeight.Bold,
        lineHeight = 27.sp,
    )

    /** 数字列用等宽数字（DESIGN.md §3「tabular where values stack in a right-aligned column」） */
    fun tabular(style: TextStyle): TextStyle = style.copy(
        fontFeatureSettings = "tnum",
    )
}
