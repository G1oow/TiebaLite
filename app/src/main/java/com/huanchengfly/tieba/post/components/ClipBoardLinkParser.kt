package com.huanchengfly.tieba.post.components

/**
 * 剪贴板分享文本的解析：纯文本处理，不依赖 Android API，便于 JVM 单测。
 *
 * 贴吧的分享文本形如：
 * ```
 * 「帖子标题」
 * https://tieba.baidu.com/p/11251051881
 * （分享自贴吧 Lite）
 * ```
 * 标题与链接可能在同一行，链接后面也可能直接跟全角标点，所以这里不靠正则边界，
 * 而是从 `https://` 起按 RFC 3986 允许的字符集向后取，遇到中文 / 全角符号 / 空白自然截断。
 */
object ClipBoardLinkParser {
    data class Parsed(
        val url: String,
        val title: String?,
    )

    private val SchemeRegex = Regex("(?i)https?://")
    private val TitleRegex = Regex("「([^」\\n]{1,80})」")

    private val TiebaHosts = setOf(
        "tieba.baidu.com",
        "tiebac.baidu.com",
        "wapp.baidu.com",
        "m.tieba.baidu.com",
    )

    /** RFC 3986 的 pchar 与分隔符集合；中文、全角标点、空白都不在其中。 */
    private const val UrlChars =
        "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-._~:/?#[]@!$&'()*+,;=%"

    /** 去掉句末常见的孤立标点，避免把 `.../p/123.` 当成 id。 */
    private const val TrailingPunctuation = ".,;"

    fun parse(text: String): Parsed? {
        for (match in SchemeRegex.findAll(text)) {
            val start = match.range.first
            var end = match.range.last + 1
            while (end < text.length && text[end] in UrlChars) {
                end++
            }
            while (end > start && text[end - 1] in TrailingPunctuation) {
                end--
            }
            if (end <= start) continue
            val url = text.substring(start, end)
            if (hostOf(url) !in TiebaHosts) continue
            return Parsed(url = url, title = findTitle(text, start))
        }
        return null
    }

    private fun findTitle(text: String, urlStart: Int): String? =
        TitleRegex.findAll(text.substring(0, urlStart))
            .lastOrNull()
            ?.groupValues
            ?.get(1)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

    private fun hostOf(url: String): String? {
        val authority = url.substringAfter("://", "")
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
        return authority.substringBefore(':').lowercase().takeIf { it.isNotEmpty() }
    }
}
