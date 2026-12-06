package com.huanchengfly.tieba.post.update

/**
 * 发版说明用的极简 markdown 解析（不引第三方依赖）。
 *
 * 只覆盖 GitHub Release 正文里实际出现的语法子集：ATX 标题、段落、无序 / 有序列表、引用、
 * 围栏代码块、分隔线，以及行内粗体 / 斜体 / 删除线 / 行内代码 / 链接。
 * 表格、图片（只留 alt 文本）、嵌套缩进列表一律按纯文本处理——发版说明用不上。
 */
sealed interface MarkdownBlock {

    data class Heading(val level: Int, val spans: List<MarkdownSpan>) : MarkdownBlock

    data class Paragraph(val spans: List<MarkdownSpan>) : MarkdownBlock

    /**
     * [marker] 保留原文标号（无序列表为 `-` / `*` / `+`，有序列表为 `1.` / `1)`）；
     * [indent] 是前导空格折算的层级，渲染时按层级缩进。
     */
    data class ListItem(
        val marker: String,
        val spans: List<MarkdownSpan>,
        val indent: Int = 0
    ) : MarkdownBlock {

        val ordered: Boolean
            get() = marker.firstOrNull()?.isDigit() == true
    }

    data class Quote(val spans: List<MarkdownSpan>) : MarkdownBlock

    /** 围栏代码块，内容原样保留，不再做行内解析。 */
    data class Code(val text: String) : MarkdownBlock

    data object Divider : MarkdownBlock
}

/**
 * 一段行内文本及其样式。内层片段复制外层样式，因此 `**修复：`debuglog.md`**` 能同时是粗体与行内代码。
 */
data class MarkdownSpan(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val strike: Boolean = false,
    val code: Boolean = false,
    val link: String? = null,
)

fun List<MarkdownSpan>.plainText(): String = joinToString(separator = "") { it.text }

object MarkdownLite {

    fun parse(markdown: String): List<MarkdownBlock> {
        val blocks = mutableListOf<MarkdownBlock>()
        val lines = markdown.replace("\r\n", "\n").replace('\r', '\n').lines()
        val paragraph = mutableListOf<String>()
        var index = 0

        fun flushParagraph() {
            if (paragraph.isNotEmpty()) {
                blocks += MarkdownBlock.Paragraph(inline(paragraph.joinToString(" ")))
                paragraph.clear()
            }
        }

        while (index < lines.size) {
            val raw = lines[index]
            val line = raw.trim()
            when {
                line.isEmpty() -> {
                    flushParagraph()
                    index++
                }

                line.startsWith("```") -> {
                    flushParagraph()
                    val fence = line.takeWhile { it == '`' }
                    val code = mutableListOf<String>()
                    index++
                    while (index < lines.size && !lines[index].trim().startsWith(fence)) {
                        code += lines[index]
                        index++
                    }
                    if (index < lines.size) index++ // 跳过结束围栏
                    blocks += MarkdownBlock.Code(code.joinToString("\n"))
                }

                HEADING_REGEX.matches(line) -> {
                    flushParagraph()
                    val match = HEADING_REGEX.find(line)!!
                    blocks += MarkdownBlock.Heading(
                        level = match.groupValues[1].length,
                        spans = inline(match.groupValues[2].trim())
                    )
                    index++
                }

                line.length >= 3 && (line.all { it == '-' } || line.all { it == '*' } || line.all { it == '_' }) -> {
                    flushParagraph()
                    blocks += MarkdownBlock.Divider
                    index++
                }

                line.startsWith(">") -> {
                    flushParagraph()
                    val quote = mutableListOf<String>()
                    while (index < lines.size && lines[index].trim().startsWith(">")) {
                        quote += lines[index].trim().trimStart('>').trim()
                        index++
                    }
                    blocks += MarkdownBlock.Quote(inline(quote.filter { it.isNotEmpty() }.joinToString(" ")))
                }

                LIST_REGEX.matches(line) -> {
                    flushParagraph()
                    val match = LIST_REGEX.find(line)!!
                    blocks += MarkdownBlock.ListItem(
                        marker = match.groupValues[1],
                        spans = inline(match.groupValues[2].trim()),
                        indent = (raw.length - raw.trimStart().length) / 2
                    )
                    index++
                }

                else -> {
                    paragraph += line
                    index++
                }
            }
        }
        flushParagraph()
        return blocks
    }

    /**
     * 行内解析：识别 `代码`、**粗体**、~~删除线~~、[链接](url)、*斜体* / _斜体_、![图片](url)。
     * 未闭合的标记按纯文本原样输出，不会吞掉后面的内容。
     */
    internal fun inline(text: String, base: MarkdownSpan = MarkdownSpan("")): List<MarkdownSpan> {
        val spans = mutableListOf<MarkdownSpan>()
        val plain = StringBuilder()
        var index = 0

        fun flushPlain() {
            if (plain.isNotEmpty()) {
                spans += base.copy(text = plain.toString())
                plain.clear()
            }
        }

        while (index < text.length) {
            val char = text[index]
            if (char == '`') {
                val end = text.indexOf('`', index + 1)
                if (end > index + 1) {
                    flushPlain()
                    spans += base.copy(text = text.substring(index + 1, end), code = true)
                    index = end + 1
                    continue
                }
            }
            if (text.startsWith("**", index)) {
                val end = text.indexOf("**", index + 2)
                if (end > index + 2) {
                    flushPlain()
                    spans += inline(text.substring(index + 2, end), base.copy(bold = true))
                    index = end + 2
                    continue
                }
            }
            if (text.startsWith("~~", index)) {
                val end = text.indexOf("~~", index + 2)
                if (end > index + 2) {
                    flushPlain()
                    spans += inline(text.substring(index + 2, end), base.copy(strike = true))
                    index = end + 2
                    continue
                }
            }
            if (text.startsWith("![", index) || char == '[') {
                val image = text.startsWith("![", index)
                val labelStart = if (image) index + 2 else index + 1
                val labelEnd = text.indexOf(']', labelStart)
                if (labelEnd > labelStart && labelEnd + 1 < text.length && text[labelEnd + 1] == '(') {
                    val urlEnd = text.indexOf(')', labelEnd + 2)
                    if (urlEnd > labelEnd + 2) {
                        val label = text.substring(labelStart, labelEnd)
                        val url = text.substring(labelEnd + 2, urlEnd)
                        flushPlain()
                        // 图片没有可展示的位图，只保留 alt 文本，避免把说明里的图示吞掉。
                        spans += if (image) base.copy(text = label) else base.copy(text = label, link = url)
                        index = urlEnd + 1
                        continue
                    }
                }
            }
            if (char == '*' && !text.startsWith("**", index)) {
                val end = text.indexOf('*', index + 1)
                if (end > index + 1 && (end + 1 >= text.length || text[end + 1] != '*')) {
                    flushPlain()
                    spans += inline(text.substring(index + 1, end), base.copy(italic = true))
                    index = end + 1
                    continue
                }
            }
            // 下划线只在不黏着单词时才算斜体，避免把 min_version 这类标识符拆成斜体。
            if (char == '_' && (index == 0 || !text[index - 1].isLetterOrDigit())) {
                val end = text.indexOf('_', index + 1)
                if (end > index + 1 && (end + 1 >= text.length || !text[end + 1].isLetterOrDigit())) {
                    flushPlain()
                    spans += inline(text.substring(index + 1, end), base.copy(italic = true))
                    index = end + 1
                    continue
                }
            }
            plain.append(char)
            index++
        }
        flushPlain()
        return spans
    }

    private val HEADING_REGEX = Regex("""^(#{1,6})\s+(.+)$""")
    private val LIST_REGEX = Regex("""^([-*+]|\d+[.)])\s+(.*)$""")
}
