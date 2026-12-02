package com.agentkeyboard.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import org.commonmark.node.AbstractVisitor
import org.commonmark.node.StrongEmphasis
import org.commonmark.parser.IncludeSourceSpans
import org.commonmark.parser.Parser

private val answerParser = Parser.builder()
    .includeSourceSpans(IncludeSourceSpans.BLOCKS_AND_INLINES)
    .build()

private data class BoldRange(val start: Int, val end: Int, val delimiterLength: Int)

/** Keep the original text layout and remove only delimiters parsed as strong emphasis. */
internal fun formatAnswerText(raw: String): AnnotatedString {
    if (!raw.contains("**") && !raw.contains("__")) return AnnotatedString(raw)

    val bold = mutableListOf<BoldRange>()
    answerParser.parse(raw).accept(object : AbstractVisitor() {
        override fun visit(strongEmphasis: StrongEmphasis) {
            val spans = strongEmphasis.sourceSpans
            if (spans.isNotEmpty()) {
                val last = spans.last()
                bold.add(BoldRange(spans.first().inputIndex, last.inputIndex + last.length, strongEmphasis.openingDelimiter.length))
            }
            visitChildren(strongEmphasis)
        }
    })
    if (bold.isEmpty()) return AnnotatedString(raw)

    val delimiters = BooleanArray(raw.length)
    for ((start, end, length) in bold) {
        delimiters.fill(true, start, start + length)
        delimiters.fill(true, end - length, end)
    }
    return buildAnnotatedString {
        val offsets = IntArray(raw.length + 1)
        raw.forEachIndexed { index, char ->
            if (!delimiters[index]) append(char)
            offsets[index + 1] = this.length
        }
        for ((start, end) in bold) {
            addStyle(SpanStyle(fontWeight = FontWeight.Bold), offsets[start], offsets[end])
        }
    }
}

private const val CELL_SEPARATOR = " ｜ "
private const val ESCAPED_PIPE = "\u0001"
private val HEADING = Regex("""^\s{0,3}#{1,6}\s+(.*?)\s*#*\s*$""")
private val BLOCKQUOTE = Regex("""^\s{0,3}>\s?""")
private val HORIZONTAL_RULE = Regex("""^\s{0,3}([-*_])\s*(\1\s*){2,}$""")
private val BULLET = Regex("""^(\s*)[-*+]\s+""")
private val FENCE = Regex("""^\s{0,3}(```+|~~~+).*$""")
private val TABLE_ROW = Regex("""^\s*\|.*\|\s*$""")
private val TABLE_SEPARATOR_ROW = Regex("""^\s*\|?[\s:|-]+\|\s*$""")
private val LINK = Regex("""\[([^\]]*)]\(([^)]*)\)""")
private val IMAGE = Regex("""!\[([^\]]*)]\([^)]*\)""")

private fun isTableRow(line: String): Boolean = TABLE_ROW.containsMatchIn(line)

private fun isTableSeparator(line: String): Boolean = TABLE_SEPARATOR_ROW.matches(line.trim())

/** 一行表格 → 按全角竖线合并的文本行;转义的 \| 先占位再还原,避免被当列分隔符 */
private fun tableRowToLine(line: String): String {
    val escaped = line.trim().replace("\\|", ESCAPED_PIPE)
    val cells = escaped.removePrefix("|").removeSuffix("|").split("|").map { it.trim().replace(ESCAPED_PIPE, "|") }
    return cells.filterIndexed { index, cell -> cell.isNotEmpty() || index in 1..cells.lastIndex - 1 }
        .ifEmpty { cells }
        .joinToString(CELL_SEPARATOR)
}

/** 非代码行的行内记号清理:粗体/下划线定界、行内代码反引号、链接与图片 */
private fun stripInlineMarks(line: String): String {
    var out = line
        .replace(IMAGE) { match -> match.groupValues[1] }
        .replace(LINK) { match ->
            val text = match.groupValues[1]
            val url = match.groupValues[2]
            if (url.isEmpty() || url == text) text else "$text（$url）"
        }
        .replace("**", "")
        .replace("__", "")
    if ('`' in out) out = out.replace("`", "")
    return out
}

/**
 * 供插入/复制的纯文本视图:去掉 Markdown 排版记号,只留内容本身。
 * - 标题 `#`、引用 `>` 去掉记号;列表 `-`/`*` 改为「•」;水平线整行丢弃;
 * - 代码围栏的 ``` 行丢弃,围栏内的代码原样保留(不做任何行内清理);
 * - 表格:分隔行(`|---|`)丢弃,数据行按「单元格 ｜ 单元格」合并为一行;
 * - 行内记号(`**粗体**`、`` `代码` ``、`[链接](地址)`)按常见方式去掉。
 */
internal fun answerPlainText(raw: String): String {
    val normalized = raw.replace("\r\n", "\n")
    val lines = mutableListOf<String>()
    var inCode = false
    for (line in normalized.split('\n')) {
        lines += when {
            FENCE.containsMatchIn(line) -> {
                inCode = !inCode
                ""
            }
            inCode -> line
            isTableRow(line) && !isTableSeparator(line) -> stripInlineMarks(tableRowToLine(line))
            isTableSeparator(line.trim()) -> ""
            else -> {
                val stripped = stripInlineMarks(
                    line.replace(HEADING) { match -> match.groupValues[1] }
                        .replace(BLOCKQUOTE, "")
                        .replace(BULLET) { match -> match.groupValues[1] + "• " },
                )
                if (HORIZONTAL_RULE.containsMatchIn(stripped)) "" else stripped
            }
        }.trimEnd()
    }
    return lines.joinToString("\n").replace("\n{3,}", "\n\n").trim('\n') + "\n"
}
