package cn.edu.haust.campusassistant.feature.hekehui

import org.w3c.dom.Element
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.StringReader
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/** 从 DOCX 的 word/document.xml 提取 Compose 需要的文字、段落样式和表格。 */
object DocxPreviewParser {
    enum class DocxBlockKind { Heading1, Heading2, Heading3, Bullet, Body, TableRow }

    data class DocxRun(
        val text: String,
        val bold: Boolean = false,
        val italic: Boolean = false,
    )

    data class DocxBlock(
        val kind: DocxBlockKind,
        val runs: List<DocxRun> = emptyList(),
        val cells: List<List<DocxRun>> = emptyList(),
    ) {
        val text: String
            get() = if (kind == DocxBlockKind.TableRow) cells.joinToString("\t") { it.plainText() }
            else runs.plainText()
    }

    fun extractParagraphs(bytes: ByteArray): List<String> =
        readDocumentXml(bytes)?.let(::parseParagraphs).orEmpty()

    fun extractParagraphs(input: InputStream): List<String> = extractParagraphs(input.readBytes())

    fun readDocumentXml(bytes: ByteArray): ByteArray? = runCatching {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (entry.name.equals("word/document.xml", ignoreCase = true)) return@use zip.readBytes()
                entry = zip.nextEntry
            }
            null
        }
    }.getOrNull()

    fun parseParagraphs(xml: ByteArray): List<String> = parseParagraphs(xml.toString(Charsets.UTF_8))

    fun parseParagraphs(xml: String): List<String> {
        val root = parseRoot(xml) ?: return emptyList()
        val nodes = root.getElementsByTagName("*")
        val paragraphs = buildList {
            if (root.name == "p") add(root.inlineRuns().plainText())
            for (index in 0 until nodes.length) {
                val element = nodes.item(index) as Element
                if (element.name == "p") add(element.inlineRuns().plainText())
            }
        }.filter(String::isNotEmpty)
        return paragraphs.ifEmpty { listOf(root.inlineRuns().plainText()).filter(String::isNotEmpty) }
    }

    fun extractBlocks(bytes: ByteArray): List<DocxBlock> =
        readDocumentXml(bytes)?.let { parseBlocks(it.toString(Charsets.UTF_8)) }.orEmpty()

    fun parseBlocks(xml: String): List<DocxBlock> {
        val root = parseRoot(xml) ?: return emptyList()
        return root.blocks().ifEmpty {
            val runs = root.inlineRuns()
            if (runs.plainText().isBlank()) emptyList() else listOf(DocxBlock(DocxBlockKind.Body, runs))
        }
    }

    private fun parseRoot(xml: String): Element? {
        // DOCX 正文没有 DTD，拒绝外部实体和外部文档访问。
        if (xml.contains("<!DOCTYPE", ignoreCase = true)) return null
        return runCatching {
            DocumentBuilderFactory.newInstance().newDocumentBuilder().apply {
                setEntityResolver { _, _ -> InputSource(StringReader("")) }
                setErrorHandler(DefaultHandler())
            }.parse(InputSource(StringReader(xml.removePrefix("\uFEFF")))).documentElement
        }.getOrNull()
    }

    private fun Element.blocks(): List<DocxBlock> = when (name) {
        "p" -> listOfNotNull(paragraph())
        "tbl" -> children().filter { it.name == "tr" }.mapNotNull { row ->
            val cells = row.children().filter { it.name == "tc" }.map { cell ->
                buildList {
                    val paragraphs = cell.blocks()
                    for ((index, paragraph) in paragraphs.withIndex()) {
                        if (index > 0) add(DocxRun("\n"))
                        if (paragraph.kind == DocxBlockKind.TableRow) add(DocxRun(paragraph.text))
                        else addAll(paragraph.runs)
                    }
                }
            }.toList()
            if (cells.isEmpty()) null else DocxBlock(DocxBlockKind.TableRow, cells = cells)
        }.toList()
        else -> children().flatMap { it.blocks() }.toList()
    }

    private fun Element.paragraph(): DocxBlock? {
        val runs = inlineRuns()
        if (runs.plainText().isEmpty()) return null
        val properties = child("pPr")
        val style = properties?.child("pStyle")?.value().orEmpty().lowercase()
        val kind = when {
            style in setOf("title", "heading1", "1") -> DocxBlockKind.Heading1
            style in setOf("heading3", "3") -> DocxBlockKind.Heading3
            style == "subtitle" || style == "2" || style.startsWith("heading") -> DocxBlockKind.Heading2
            properties?.child("numPr") != null -> DocxBlockKind.Bullet
            else -> DocxBlockKind.Body
        }
        return DocxBlock(kind, runs)
    }

    private fun Element.inlineRuns(bold: Boolean = false, italic: Boolean = false): List<DocxRun> = when (name) {
        "t" -> listOf(DocxRun(textContent, bold, italic))
        "tab" -> listOf(DocxRun(" ", bold, italic))
        "br", "cr" -> listOf(DocxRun("\n", bold, italic))
        "pPr", "rPr", "drawing", "del", "instrText" -> emptyList()
        "r" -> {
            val style = child("rPr")
            val runBold = style?.child("b")?.isEnabled() ?: bold
            val runItalic = style?.child("i")?.isEnabled() ?: italic
            children().flatMap { it.inlineRuns(runBold, runItalic) }.toList()
        }
        else -> children().flatMap { it.inlineRuns(bold, italic) }.toList()
    }

    private val Element.name: String get() = tagName.substringAfter(':')

    private fun Element.children(): Sequence<Element> = sequence {
        var node = firstChild
        while (node != null) {
            if (node is Element) yield(node)
            node = node.nextSibling
        }
    }

    private fun Element.child(name: String): Element? = children().firstOrNull { it.name == name }

    private fun Element.value(): String {
        for (index in 0 until attributes.length) {
            val attribute = attributes.item(index)
            if (attribute.nodeName.substringAfter(':') == "val") return attribute.nodeValue
        }
        return ""
    }

    private fun Element.isEnabled(): Boolean = value().lowercase() !in setOf("0", "false", "off")

    private fun List<DocxRun>.plainText(): String = joinToString(separator = "", transform = DocxRun::text).trim()

    const val EMPTY_DOC_TEXT = "文档内容为空"
}
