package com.huanchengfly.tieba.post.update

import org.json.JSONArray
import org.json.JSONObject

/**
 * GitHub Release 元数据（只保留更新流程需要的字段）。
 */
data class GitHubRelease(
    val tagName: String,
    val name: String,
    val htmlUrl: String,
    val body: String,
    val isPrerelease: Boolean,
    val apkUrl: String?,
    val apkName: String?,
    /** 资产 SHA256（形如 "sha256:..."，可能为 null，此时跳过完整性校验）。 */
    val apkDigest: String?
) {

    val isAiTag: Boolean
        get() = tagName.contains("-ai.")

    /**
     * 强更最低 versionCode（release body 约定行，如 "min_version: 400005"），无则 null。
     */
    val minVersion: Int?
        get() = MIN_VERSION_REGEX.find(body)?.groupValues?.get(1)?.toIntOrNull()

    /**
     * markdown 渲染用的正文：去掉 `min_version:` 这类只给客户端看的约定行。
     */
    val changelogBody: String
        get() = body.lineSequence()
            .filterNot { it.trim().startsWith("min_version", ignoreCase = true) }
            .joinToString("\n")

    /**
     * markdown 渲染用的块列表。正文若自带版本标题（不是 CI 抽取出来的 body），去掉它——
     * 弹窗标题已经显示版本号，留着就是重复。
     */
    val changelogBlocks: List<MarkdownBlock>
        get() {
            val blocks = MarkdownLite.parse(changelogBody)
            val first = blocks.firstOrNull() as? MarkdownBlock.Heading
            return if (first != null && first.spans.plainText().trim() in setOf(name, tagName)) {
                blocks.drop(1)
            } else {
                blocks
            }
        }
    /**
     * 纯文本更新摘要：只取正文第一段（发版说明里那句概述），去掉 markdown 标记后截断到 [maxLen]；
     * 正文只有列表时退回第一条列表项。现在主要作为 [changelogBlocks] 解析不出内容时的兜底
     * （正文为空等），正常展示走 [UpdateChangelog] 的 markdown 排版。
     */
    fun summary(maxLen: Int = 160): String {
        val lines = body.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filterNot { it.startsWith("min_version", ignoreCase = true) }
            .toList()
        val paragraph = lines.takeWhile { !it.isListItem() }
            .joinToString(" ")
            .stripMarkdown()
        val text = paragraph.ifEmpty {
            lines.firstOrNull { it.isListItem() }?.stripMarkdown().orEmpty()
        }
        if (text.isEmpty()) return name.ifEmpty { tagName }
        return if (text.length <= maxLen) text else text.take(maxLen).trimEnd() + "…"
    }

    private fun String.isListItem(): Boolean =
        startsWith("- ") || startsWith("* ") || startsWith("+ ") || LIST_ITEM_REGEX.matches(this)

    private fun String.stripMarkdown(): String = replace(BOLD_REGEX, "$1")
        .replace(INLINE_CODE_REGEX, "$1")
        .replace(STRIKE_REGEX, "$1")
        .replace(LEADING_MARKER_REGEX, "")
        .replace(WHITESPACE_REGEX, " ")
        .trim()

    companion object {
        private val MIN_VERSION_REGEX = Regex("""min_version\s*[:=]\s*(\d+)""", RegexOption.IGNORE_CASE)
        private val LIST_ITEM_REGEX = Regex("""^\d+\.\s""")
        private val BOLD_REGEX = Regex("""\*\*(.+?)\*\*""")
        private val INLINE_CODE_REGEX = Regex("""`([^`]+)`""")
        private val STRIKE_REGEX = Regex("""~~(.+?)~~""")
        private val LEADING_MARKER_REGEX = Regex("""^[>#\s]*[-*+]?\s*""")
        private val WHITESPACE_REGEX = Regex("""\s+""")

        /**
         * 从 assets 中按约定挑选 release-*.apk 资产（并要求文件名含 versionName，避免误选 debug 包）。
         */
        fun pickApkAsset(tagName: String, assets: JSONArray): Triple<String, String, String?>? {
            val versionName = tagName.removePrefix("v")
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val assetName = asset.optString("name", "")
                val url = asset.optString("browser_download_url", "")
                if (assetName.startsWith("release-") && assetName.endsWith(".apk") &&
                    assetName.contains(versionName) && url.isNotEmpty()
                ) {
                    return Triple(url, assetName, asset.optString("digest", "").ifEmpty { null })
                }
            }
            return null
        }

        fun fromJson(obj: JSONObject): GitHubRelease? {
            val tagName = obj.optString("tag_name", "")
            if (tagName.isEmpty()) return null
            val assets = obj.optJSONArray("assets")
            val picked = if (assets != null) pickApkAsset(tagName, assets) else null
            return GitHubRelease(
                tagName = tagName,
                name = obj.optString("name", tagName).ifEmpty { tagName },
                htmlUrl = obj.optString("html_url", ""),
                body = obj.optString("body", ""),
                isPrerelease = obj.optBoolean("prerelease", false),
                apkUrl = picked?.first,
                apkName = picked?.second,
                apkDigest = picked?.third
            )
        }

        fun fromJsonArray(text: String): List<GitHubRelease> {
            val array = JSONArray(text)
            val result = ArrayList<GitHubRelease>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                fromJson(obj)?.let { result.add(it) }
            }
            return result
        }
    }
}
