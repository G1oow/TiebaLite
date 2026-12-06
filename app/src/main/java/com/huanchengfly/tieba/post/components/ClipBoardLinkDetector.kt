package com.huanchengfly.tieba.post.components

import android.app.Activity
import android.net.Uri
import com.huanchengfly.tieba.post.MainActivityV2
import com.huanchengfly.tieba.post.arch.collectIn
import com.huanchengfly.tieba.post.utils.QuickPreviewUtil
import com.huanchengfly.tieba.post.utils.getClipBoardText
import com.huanchengfly.tieba.post.utils.getClipBoardTimestamp
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

open class ClipBoardLink(
    val url: String,
    val title: String? = null,
)

class ClipBoardForumLink(
    url: String,
    val forumName: String,
    title: String? = null,
) : ClipBoardLink(url, title)

class ClipBoardThreadLink(
    url: String,
    val threadId: String,
    title: String? = null,
) : ClipBoardLink(url, title)

/**
 * 剪贴板贴吧链接检测。
 *
 * 读剪贴板要求应用处于焦点：Android 10+ 在应用没有焦点时 `getPrimaryClip()` 直接返回 null。
 * 入口是 [checkNow]，由 `MainActivityV2` 的 `onResume` 与 `onWindowFocusChanged` 触发
 * （底部弹层等场景活动窗口拿不到焦点回调，只靠焦点回调会漏）。
 */
object ClipBoardLinkDetector {
    private val mutablePreviewInfoStateFlow = MutableStateFlow<QuickPreviewUtil.PreviewInfo?>(null)
    val previewInfoStateFlow
        get() = mutablePreviewInfoStateFlow.asStateFlow()

    /**
     * 已处理过的剪贴板版本（`ClipDescription.timestamp`）。
     * 内容没变就不再读剪贴板内容，避免 Android 12+ 每次聚焦都弹系统「已粘贴」提示。
     */
    private var lastCheckedKey: String? = null

    /** 已经弹过窗的链接，避免同一内容反复打扰。 */
    private var lastPromptedUrl: String? = null

    private var previewJob: Job? = null

    fun checkNow(activity: Activity) {
        if (activity !is MainActivityV2 || activity.isFinishing) return
        checkClipBoard(activity)
    }

    /** 弹窗关闭后清空状态，避免进程/配置恢复时拿旧值重弹。 */
    fun consume() {
        previewJob?.cancel()
        previewJob = null
        mutablePreviewInfoStateFlow.value = null
    }

    private fun checkClipBoard(activity: MainActivityV2) {
        val context = activity.applicationContext
        val timestamp = context.getClipBoardTimestamp()
        if (timestamp != 0L && "t:$timestamp" == lastCheckedKey) return
        // 读失败（如 OEM 限制）时不记账，留给下一次获得焦点重试。
        val text = runCatching { context.getClipBoardText() }.getOrElse { return }
        if (text == null) return
        lastCheckedKey = if (timestamp != 0L) "t:$timestamp" else "h:${text.hashCode()}"
        if (text.isBlank()) return
        val parsed = ClipBoardLinkParser.parse(text) ?: return
        val link = parseLink(parsed.url, parsed.title) ?: return
        if (link.url == lastPromptedUrl) return
        lastPromptedUrl = link.url
        previewJob?.cancel()
        previewJob = QuickPreviewUtil.getPreviewInfoFlow(activity, link, activity.lifecycle)
            .collectIn(activity) { mutablePreviewInfoStateFlow.value = it }
    }

    /**
     * 只认能真正打开的链接：帖子 `/p/{id}`、吧 `/f?kw=` / `/mo/q/m?kz=`。
     * 其它贴吧页面（话题、活动等）不返回，避免弹出点「打开」却没有任何反应的窗。
     */
    private fun parseLink(url: String, title: String?): ClipBoardLink? {
        val uri = Uri.parse(url)
        val path = uri.path.orEmpty()
        return when {
            path.startsWith("/p/") -> {
                val threadId = path.removePrefix("/p/").substringBefore('/').toLongOrNull()
                threadId?.let { ClipBoardThreadLink(url, it.toString(), title) }
            }

            path.equals("/f", ignoreCase = true) || path.equals("/mo/q/m", ignoreCase = true) -> {
                val forumName = uri.getQueryParameter("kw") ?: uri.getQueryParameter("word")
                if (forumName != null) {
                    ClipBoardForumLink(url, forumName, title)
                } else {
                    uri.getQueryParameter("kz")
                        ?.toLongOrNull()
                        ?.let { ClipBoardThreadLink(url, it.toString(), title) }
                }
            }

            else -> null
        }
    }
}
