package com.huanchengfly.tieba.post.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 发版说明的 markdown 解析：只覆盖 Release 正文实际用到的语法子集。
 */
class MarkdownLiteTest {

    private fun release(body: String, name: String = "v9.9.9") = GitHubRelease(
        tagName = name,
        name = name,
        htmlUrl = "",
        body = body,
        isPrerelease = false,
        apkUrl = null,
        apkName = null,
        apkDigest = null,
    )

    @Test
    fun `splits paragraph and bullets into separate blocks`() {
        val body = """
            剪贴板分享链接现在能自动识别。

            - 新增：切回应用即弹提示
            - 修复：读空后永久跳过
        """.trimIndent()

        val blocks = MarkdownLite.parse(body)

        assertEquals(3, blocks.size)
        assertEquals("剪贴板分享链接现在能自动识别。", (blocks[0] as MarkdownBlock.Paragraph).spans.plainText())
        val second = blocks[1] as MarkdownBlock.ListItem
        assertEquals("-", second.marker)
        assertFalse(second.ordered)
        assertEquals(0, second.indent)
        assertEquals("新增：切回应用即弹提示", second.spans.plainText())
        assertEquals("修复：读空后永久跳过", (blocks[2] as MarkdownBlock.ListItem).spans.plainText())
    }

    @Test
    fun `keeps ordered list marker and indent`() {
        val blocks = MarkdownLite.parse("1. 第一步\n  2) 第二步")

        val first = blocks[0] as MarkdownBlock.ListItem
        assertTrue(first.ordered)
        assertEquals("1.", first.marker)
        val second = blocks[1] as MarkdownBlock.ListItem
        assertTrue(second.ordered)
        assertEquals("2)", second.marker)
        assertEquals(1, second.indent)
    }

    @Test
    fun `parses heading level`() {
        val heading = MarkdownLite.parse("## v5.2.3")[0] as MarkdownBlock.Heading

        assertEquals(2, heading.level)
        assertEquals("v5.2.3", heading.spans.plainText())
    }

    @Test
    fun `nests inline code inside bold`() {
        val paragraph = MarkdownLite.parse("**工程：**追加 `debuglog.md` 条目")[0] as MarkdownBlock.Paragraph
        val spans = paragraph.spans

        assertEquals("工程：追加 debuglog.md 条目", spans.plainText())
        assertTrue(spans[0].bold)
        assertEquals("工程：", spans[0].text)
        assertFalse(spans[1].bold)
        assertTrue(spans[2].code)
        assertEquals("debuglog.md", spans[2].text)
    }

    @Test
    fun `parses strike and link`() {
        val spans = MarkdownLite.parse("~~旧版~~ 见 [Release](https://github.com/G1oow/TiebaLite)")[0]
            .let { it as MarkdownBlock.Paragraph }
            .spans

        assertEquals("旧版 见 Release", spans.plainText())
        assertTrue(spans[0].strike)
        val link = spans.first { it.link != null }
        assertEquals("Release", link.text)
        assertEquals("https://github.com/G1oow/TiebaLite", link.link)
    }

    @Test
    fun `keeps underscores inside identifiers plain`() {
        val spans = (MarkdownLite.parse("min_version 与 update_content 都不是斜体")[0] as MarkdownBlock.Paragraph).spans

        assertEquals("min_version 与 update_content 都不是斜体", spans.plainText())
        assertTrue(spans.all { !it.italic && !it.code })
    }

    @Test
    fun `keeps fenced code block raw`() {
        val code = MarkdownLite.parse("```\nval a = \"**不加粗**\"\n```")[0] as MarkdownBlock.Code

        assertEquals("val a = \"**不加粗**\"", code.text)
    }

    @Test
    fun `merges consecutive quote lines`() {
        val quote = MarkdownLite.parse("> 强更提示\n> 第二行")[0] as MarkdownBlock.Quote

        assertEquals("强更提示 第二行", quote.spans.plainText())
    }

    @Test
    fun `parses divider`() {
        assertEquals(MarkdownBlock.Divider, MarkdownLite.parse("---")[0])
    }

    @Test
    fun `unclosed markers stay literal`() {
        val spans = (MarkdownLite.parse("**未闭合 与 `未闭合")[0] as MarkdownBlock.Paragraph).spans

        assertEquals("**未闭合 与 `未闭合", spans.plainText())
        assertTrue(spans.all { !it.bold && !it.code })
    }

    @Test
    fun `changelog body drops min_version line`() {
        val release = release("min_version: 501013\n真正的更新说明")

        assertEquals("真正的更新说明", release.changelogBody.trim())
        assertFalse(release.changelogBody.contains("min_version"))
    }

    @Test
    fun `changelog blocks drop the duplicated version heading`() {
        val release = release("## v9.9.9\n\n修复：xxx\n\n- 优化：yyy")

        val blocks = release.changelogBlocks

        assertEquals(2, blocks.size)
        assertEquals("修复：xxx", (blocks[0] as MarkdownBlock.Paragraph).spans.plainText())
        assertTrue(blocks[1] is MarkdownBlock.ListItem)
    }

    @Test
    fun `empty body yields no blocks`() {
        assertTrue(release("").changelogBlocks.isEmpty())
    }
}
