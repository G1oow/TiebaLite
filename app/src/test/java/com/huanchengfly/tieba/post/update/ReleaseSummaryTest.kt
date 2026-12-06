package com.huanchengfly.tieba.post.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 应用内更新摘要：只取发版说明第一段，去掉 markdown 标记与约定行。
 * 完整更新日志留在 GitHub Release，弹窗只回答「这版改了什么」。
 */
class ReleaseSummaryTest {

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
    fun `keeps only the first paragraph`() {
        val body = """
            剪贴板分享链接现在能自动识别，切回应用即弹「打开帖子」。

            - 新增：xxx
            - 修复：yyy
            - 工程：debuglog 追加 DBG-031
        """.trimIndent()

        assertEquals(
            "剪贴板分享链接现在能自动识别，切回应用即弹「打开帖子」。",
            release(body).summary()
        )
    }

    @Test
    fun `strips markdown markers`() {
        val body = "**修复**：`debuglog.md` 与 ~~旧逻辑~~ 都处理掉"

        assertEquals("修复：debuglog.md 与 旧逻辑 都处理掉", release(body).summary())
    }

    @Test
    fun `falls back to first bullet when no paragraph`() {
        val body = "- 修复：切回时不弹提示\n- 新增：别的"

        assertEquals("修复：切回时不弹提示", release(body).summary())
    }

    @Test
    fun `drops min_version convention line`() {
        val body = "min_version: 501012\n真正的更新说明"

        assertEquals("真正的更新说明", release(body).summary())
    }

    @Test
    fun `joins multi line paragraph`() {
        val body = "第一行\n第二行\n\n- 列表"

        assertEquals("第一行 第二行", release(body).summary())
    }

    @Test
    fun `truncates long summary`() {
        val summary = release("一".repeat(300)).summary(maxLen = 20)

        assertEquals(21, summary.length)
        assertTrue(summary.endsWith("…"))
    }

    @Test
    fun `empty body falls back to release name`() {
        assertEquals("v9.9.9", release("").summary())
    }
}
