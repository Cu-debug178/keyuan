package cn.edu.haust.campusassistant.feature.hekehui

import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * DOCX 纯文本段落提取 —— Android 无 mammoth 依赖，用 `ZipInputStream` 解压
 * `word/document.xml` 后按 `<w:p>` / `<w:t>` 抽取纯文本段落。
 *
 * 安全：不拼接、不执行任何 HTML/脚本；只输出纯文本段落。
 * 与参考端 `mammoth.convertToHtml` + `sanitizeDocxHtml` 的差异（无表格样式/图片）会在验收报告登记。
 */
object DocxPreviewParser {

    private val PARAGRAPH = Regex(
        "<(?:[A-Za-z0-9]+:)?p\\b[^>]*>(.*?)</(?:[A-Za-z0-9]+:)?p>",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )
    private val TEXT_RUN = Regex(
        "<(?:[A-Za-z0-9]+:)?t\\b[^>]*?(?:/>|>(.*?)</(?:[A-Za-z0-9]+:)?t>)",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )
    private val TAB = Regex("<(?:[A-Za-z0-9]+:)?tab\\b[^>]*/?>", RegexOption.IGNORE_CASE)
    private val BREAK = Regex("<(?:[A-Za-z0-9]+:)?(?:br|cr)\\b[^>]*/?>", RegexOption.IGNORE_CASE)
    private val ANY_TAG = Regex("<[^>]+>", RegexOption.DOT_MATCHES_ALL)
    private val ENTITY = Regex("&(#x[0-9a-fA-F]+|#[0-9]+|amp|lt|gt|quot|apos);")

    /** 从 DOCX 字节提取段落；空文档返回空列表。 */
    fun extractParagraphs(bytes: ByteArray): List<String> {
        val xml = readDocumentXml(bytes) ?: return emptyList()
        return parseParagraphs(xml)
    }

    /** 从任意输入流读入（供 Repository/UI 复用）。 */
    fun extractParagraphs(input: InputStream): List<String> = extractParagraphs(input.readBytes())

    /** 读取 zip 中的 `word/document.xml`；不是合法 zip / 缺失该条目返回 null。 */
    fun readDocumentXml(bytes: ByteArray): ByteArray? {
        return runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (entry.name.equals("word/document.xml", ignoreCase = true)) {
                        return@use zip.readBytes()
                    }
                    entry = zip.nextEntry
                }
                null
            }
        }.getOrNull()
    }

    /** 解析 word/document.xml 字节 → 段落列表。 */
    fun parseParagraphs(xml: ByteArray): List<String> =
        parseParagraphs(xml.toString(Charsets.UTF_8))

    /** 解析 word/document.xml 文本 → 段落列表（`<w:p>` → 一段，`<w:t>` → 文字）。 */
    fun parseParagraphs(xml: String): List<String> {
        val paragraphs = ArrayList<String>()
        PARAGRAPH.findAll(xml).forEach { m ->
            val inner = m.groupValues[1]
            val builder = StringBuilder()
            // 先按顺序收集 <w:t> 文本，同时保留 tab/br 信息；顺序对纯文本阅读影响很小。
            TEXT_RUN.findAll(inner).forEach { t -> builder.append(decodeEntities(t.groupValues[1])) }
            var text = builder.toString()
            text = TAB.replace(text, " ")
            text = BREAK.replace(text, "\n")
            text = ANY_TAG.replace(text, "")
            text = decodeEntities(text).trim()
            if (text.isNotEmpty()) paragraphs.add(text)
        }
        // 没有 <w:p> 包裹（极少数畸形文档）：退化为整篇文本
        if (paragraphs.isEmpty()) {
            val runs = StringBuilder()
            TEXT_RUN.findAll(xml).forEach { t -> runs.append(decodeEntities(t.groupValues[1])) }
            val text = decodeEntities(ANY_TAG.replace(runs.toString(), "")).trim()
            if (text.isNotEmpty()) paragraphs.add(text)
        }
        return paragraphs
    }

    private fun decodeEntities(raw: String): String = ENTITY.replace(raw) { m ->
        when (val key = m.groupValues[1]) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos" -> "'"
            else -> {
                if (key.startsWith("#x", ignoreCase = true)) {
                    key.substring(2).toIntOrNull(16)?.let { code -> String(Character.toChars(code)) } ?: m.value
                } else if (key.startsWith("#")) {
                    key.substring(1).toIntOrNull()?.let { code -> String(Character.toChars(code)) } ?: m.value
                } else {
                    m.value
                }
            }
        }
    }

    private val P_STYLE = Regex(
        "<(?:[A-Za-z0-9]+:)?pStyle\\b[^>]*w:val=[\"']([^\"']+)[\"']",
        RegexOption.IGNORE_CASE,
    )
    private val NUM_PR = Regex("<(?:[A-Za-z0-9]+:)?numPr\\b", RegexOption.IGNORE_CASE)
    private val BOLD_TAG = Regex("<(?:[A-Za-z0-9]+:)?b\\b([^>]*)>", RegexOption.IGNORE_CASE)

    enum class DocxBlockKind { Heading1, Heading2, Bullet, Body }

    data class DocxBlock(
        val kind: DocxBlockKind,
        val text: String,
        val bold: Boolean = false,
    )

    /** 从 DOCX 字节提取带结构类型的段落块（供 UI 分级排版使用）。 */
    fun extractBlocks(bytes: ByteArray): List<DocxBlock> {
        val xml = readDocumentXml(bytes) ?: return emptyList()
        return parseBlocks(xml.toString(Charsets.UTF_8))
    }

    /** 解析 `word/document.xml` → 结构化段落块（标题 / 列表 / 粗体 / 正文）。 */
    fun parseBlocks(xml: String): List<DocxBlock> {
        val blocks = ArrayList<DocxBlock>()
        PARAGRAPH.findAll(xml).forEach { m ->
            val inner = m.groupValues[1]
            val text = extractInnerText(inner)
            if (text.isEmpty()) return@forEach
            val style = P_STYLE.find(inner)?.groupValues?.getOrNull(1).orEmpty()
            val isHeading1 = style.equals("Title", ignoreCase = true) ||
                style.equals("Heading1", ignoreCase = true) ||
                style == "1"
            val isHeading2 = !isHeading1 && (
                style.startsWith("Heading", ignoreCase = true) ||
                    style.equals("Subtitle", ignoreCase = true) ||
                    style == "2" ||
                    style == "3"
                )
            val isBullet = NUM_PR.containsMatchIn(inner)
            val hasBold = BOLD_TAG.findAll(inner).any { bm ->
                val attrs = bm.groupValues[1]
                !attrs.contains("0") && !attrs.contains("false", ignoreCase = true)
            }
            val kind = when {
                isHeading1 -> DocxBlockKind.Heading1
                isHeading2 -> DocxBlockKind.Heading2
                isBullet -> DocxBlockKind.Bullet
                else -> DocxBlockKind.Body
            }
            blocks.add(DocxBlock(kind = kind, text = text, bold = hasBold))
        }
        if (blocks.isEmpty()) {
            val runs = StringBuilder()
            TEXT_RUN.findAll(xml).forEach { t -> runs.append(decodeEntities(t.groupValues[1])) }
            val text = decodeEntities(ANY_TAG.replace(runs.toString(), "")).trim()
            if (text.isNotEmpty()) blocks.add(DocxBlock(DocxBlockKind.Body, text))
        }
        return blocks
    }

    private fun extractInnerText(inner: String): String {
        val builder = StringBuilder()
        TEXT_RUN.findAll(inner).forEach { t -> builder.append(decodeEntities(t.groupValues[1])) }
        var text = builder.toString()
        text = TAB.replace(text, " ")
        text = BREAK.replace(text, "\n")
        text = ANY_TAG.replace(text, "")
        return decodeEntities(text).trim()
    }

    /** 预览区空文档文案（对齐参考端 `文档内容为空`）。 */
    const val EMPTY_DOC_TEXT = "文档内容为空"
}
