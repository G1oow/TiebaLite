package com.huanchengfly.tieba.post.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 剪贴板分享文本解析：贴吧的分享文本是「「标题」/ 链接 /（分享自贴吧 Lite）」，
 * 标题与链接可能同行、链接后可能直接跟全角标点，这里覆盖几种真实来源。
 */
class ClipBoardLinkParserTest {

    @Test
    fun `parses share text from tieba lite`() {
        val text = """
            「小黑盒的表情能再唐氏一点吗」
            https://tieba.baidu.com/p/11251051881
            （分享自贴吧 Lite）
        """.trimIndent()

        val parsed = ClipBoardLinkParser.parse(text)

        assertEquals("https://tieba.baidu.com/p/11251051881", parsed?.url)
        assertEquals("小黑盒的表情能再唐氏一点吗", parsed?.title)
    }

    @Test
    fun `keeps query string`() {
        val parsed = ClipBoardLinkParser.parse(
            "https://tieba.baidu.com/p/11251051881?see_lz=1&pn=2"
        )

        assertEquals("https://tieba.baidu.com/p/11251051881?see_lz=1&pn=2", parsed?.url)
        assertNull(parsed?.title)
    }

    @Test
    fun `stops at full width punctuation without space`() {
        val parsed = ClipBoardLinkParser.parse(
            "https://tieba.baidu.com/p/11251051881（分享自贴吧 Lite）"
        )

        assertEquals("https://tieba.baidu.com/p/11251051881", parsed?.url)
    }

    @Test
    fun `accepts http and upper case host`() {
        val parsed = ClipBoardLinkParser.parse("http://TIEBA.BAIDU.COM/p/42?pn=1")

        assertEquals("http://TIEBA.BAIDU.COM/p/42?pn=1", parsed?.url)
    }

    @Test
    fun `trims trailing sentence punctuation`() {
        val parsed = ClipBoardLinkParser.parse("看这个 https://tieba.baidu.com/p/42.")

        assertEquals("https://tieba.baidu.com/p/42", parsed?.url)
    }

    @Test
    fun `ignores non tieba url`() {
        assertNull(ClipBoardLinkParser.parse("https://example.com/p/11251051881"))
    }

    @Test
    fun `ignores text without url`() {
        assertNull(ClipBoardLinkParser.parse("「只是一个标题」"))
    }
}
