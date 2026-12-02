package com.agentkeyboard.ui

import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnswerTextTest {
    @Test
    fun `processed answers hide a configured address before delivery`() {
        val safety = com.agentkeyboard.agent.AgentContentSafety(listOf("relay.example"))
        val answer = safety.displayAnswer("连接 **relay**.example")
        assertEquals("连接 [已隐藏]", formatAnswerText(answer).text)
    }

    @Test
    fun markdownBoldRendersWithoutMarkersAndKeepsLineBreaks() {
        val answer = formatAnswerText("公司愿景：\r\n\r\n**让每条轮胎具有非凡的质量。**\r\n下一行")
        assertEquals("公司愿景：\r\n\r\n让每条轮胎具有非凡的质量。\r\n下一行", answer.text)
        val bold = answer.spanStyles.single()
        assertEquals(FontWeight.Bold, bold.item.fontWeight)
        assertEquals("让每条轮胎具有非凡的质量。", answer.text.substring(bold.start, bold.end))
    }

    @Test
    fun codeEscapedMarkersAndUnmatchedMarkersRemainLiteral() {
        val raw = "`**a**`\n\n```\n**b**\n```\n\n\\*\\*literal\\*\\*\n\n**unfinished"
        val answer = formatAnswerText(raw)
        assertEquals(raw, answer.text)
        assertTrue(answer.spanStyles.isEmpty())
    }

    @Test
    fun nestedBoldAndEmojiKeepTheirSourceOffsets() {
        val answer = formatAnswerText("🙂 **外层 __内层__ 结束**")
        assertEquals("🙂 外层 内层 结束", answer.text)
        assertEquals(setOf("外层 内层 结束", "内层"), answer.spanStyles.map {
            answer.text.substring(it.start, it.end)
        }.toSet())
    }

    // ==================== 插入用纯文本视图(answerPlainText) ====================

    @Test
    fun answerPlainTextStripsHeadingsBoldQuotesAndRules() {
        val md = "# 一、单选题\n**B 事务控制** 是答案\n> 引用说明\n---\n1. 有序项保留"
        val plain = answerPlainText(md)
        assertFalse(plain.contains('#'))
        assertFalse(plain.contains("**"))
        assertFalse(plain.contains("---"))
        assertTrue(plain.contains("一、单选题"))
        assertTrue(plain.contains("B 事务控制 是答案"))
        assertTrue(plain.contains("引用说明"))
        assertTrue(plain.contains("1. 有序项保留"))
    }

    @Test
    fun answerPlainTextKeepsCodeVerbatimAndDropsFences() {
        val plain = answerPlainText("```sql\nSELECT a | b FROM t\n```")
        assertTrue(plain.contains("SELECT a | b FROM t"))
        assertFalse(plain.contains("```"))
    }

    @Test
    fun answerPlainTextConvertsTablesToFullWidthRows() {
        val md = "| 题 | 答案 | 理由 |\n|---|---|---|\n| 1 | B | 事务回滚 |\n| 2 | A | 前导通配符 |"
        val plain = answerPlainText(md)
        assertFalse("不再有 ASCII 竖线", plain.contains('|'))
        assertTrue(plain.contains("题 ｜ 答案 ｜ 理由"))
        assertTrue(plain.contains("1 ｜ B ｜ 事务回滚"))
        assertTrue(plain.contains("2 ｜ A ｜ 前导通配符"))
    }

    @Test
    fun answerPlainTextKeepsEscapedPipesInsideCells() {
        val plain = answerPlainText("| a \\| b | c |\n|---|---|\n| 1 | 2 |")
        assertTrue(plain.contains("a | b"))
    }

    @Test
    fun answerPlainTextConvertsBulletsLinksAndImages() {
        assertEquals("• 要点", answerPlainText("- 要点").trim())
        assertEquals("文档（https://e.com/a）", answerPlainText("[文档](https://e.com/a)").trim())
        assertEquals("图", answerPlainText("![图](https://e.com/i.png)").trim())
        assertEquals("纯文本", answerPlainText("`纯文本`").trim())
    }

    /** 用真实回答的代表性片段(表格含转义竖线、跨书名号的粗体、行内代码)做回归 */
    @Test
    fun answerPlainTextOnARichRealWorldAnswer() {
        val md = """
            # 五、场景分析与排错（每题10分）

            | 层面 | 命令 |
            |---|---|
            | 服务进程 | `systemctl status`;`ps -ef \| grep <进程>` |
            | 防火墙 | 未放行→`--add-port=80/tcp --permanent && --reload` |

            ## （二）软件购置与交付管理（14分）

            1. 外购流程：编制**《技术协议》（按模板）**，合同名称必须一致。
            - 415：未带 `Content-Type: application/json`。
            ---
            说明：以上为通用技术判断。
        """.trimIndent()
        val plain = answerPlainText(md)
        assertFalse(plain.contains('#'))
        assertFalse("表格线不再保留", plain.contains("|---"))
        assertFalse("不再有裸的列分隔竖线", plain.contains("| 层面"))
        assertFalse(plain.contains('`'))
        assertFalse(plain.contains("**"))
        assertFalse(plain.contains("---"))
        assertTrue(plain.contains("五、场景分析与排错（每题10分）"))
        assertTrue("表格行合并为全角竖线", plain.contains("层面 ｜ 命令"))
        assertTrue("转义竖线还原为普通字符", plain.contains("ps -ef | grep <进程>"))
        assertTrue(plain.contains("（二）软件购置与交付管理（14分）"))
        assertTrue("跨书名号的粗体只去记号", plain.contains("编制《技术协议》（按模板），合同名称必须一致。"))
        assertTrue(plain.contains("• 415：未带 Content-Type: application/json。"))
        assertTrue(plain.contains("说明：以上为通用技术判断。"))
    }
}
