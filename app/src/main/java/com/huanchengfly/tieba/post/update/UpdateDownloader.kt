package com.huanchengfly.tieba.post.update

import android.util.Log
import com.huanchengfly.tieba.post.BuildConfig
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.DigestOutputStream
import java.security.MessageDigest

/**
 * 更新元数据拉取 + APK 下载。只用 HttpURLConnection（无 token，匿名访问 Releases API），
 * debug 构建允许通过系统属性覆盖 API 根地址用于本地 mock。
 *
 * 更新来源只有本仓库 fork 的 GitHub Releases：此前的 Codeberg 备用渠道已移除，
 * 免得备用渠道把用户提示去升级成别的仓库的构建。域名可被 [UpdateLine] 前缀代理
 * （镜像线路），但代理的始终是本仓库这一个来源。
 */
object UpdateDownloader {

    private const val TAG = "UpdateDownloader"

    private const val GITHUB_API_ROOT = "https://api.github.com/repos/G1oow/TiebaLite"

    /** debug 构建可覆盖的 API 根地址（本地 mock 用），release 恒为官方地址。 */
    val apiRoot: String
        get() = if (BuildConfig.DEBUG) {
            System.getProperty("tieba.update.apiRoot") ?: GITHUB_API_ROOT
        } else {
            GITHUB_API_ROOT
        }

    /**
     * stable 通道端点：recent releases 中筛"非预发布且非 ai tag"取版本最大者。
     * 不用 /releases/latest：该端点只返回单个 release，排除预发布时可能直接 404；
     * 列表筛选既能一次剔掉 prerelease 与 ai tag，也让两条通道共用同一份快照。
     * App 侧仍二次剔除 ai tag（GitHub 的 ai release prerelease=false，只按
     * isPrerelease 筛会漏，该护栏是 stable/ai 通道分离的最后防线）。
     *
     * [cacheDir] 非空时启用 ETag 条件请求：GitHub 匿名 API 限额 60 次/小时/IP，
     * 命中 304 的请求不计入限额（GitHub 官方行为），可显著降低用户撞 403 的概率；
     * 403/网络失败仍返回 null。
     */
    fun fetchStableRelease(
        root: String = apiRoot,
        cacheDir: File? = null,
        line: UpdateLine = UpdateLine.DIRECT
    ): GitHubRelease? {
        val json = httpGetConditional(releasesUrl(root, line), cacheDir) ?: return null
        return pickLatestStable(GitHubRelease.fromJsonArray(json))
    }

    /**
     * ai 通道端点：recent releases 中筛 ai tag（tag 含 -ai.）取最新者。
     * 判据只认 isAiTag 不认 isPrerelease：真实 CI 未加 --prerelease，
     * 真实 ai release 的 prerelease=false，按 isPrerelease 筛会把它滤空、
     * 两通道同时空转（P0-2 实测）。版本解析失败与 stable tag 由 [pickLatestAi] 统一剔除。
     */
    fun fetchLatestAiRelease(
        root: String = apiRoot,
        cacheDir: File? = null,
        line: UpdateLine = UpdateLine.DIRECT
    ): GitHubRelease? {
        val json = httpGetConditional(releasesUrl(root, line), cacheDir) ?: return null
        return pickLatestAi(GitHubRelease.fromJsonArray(json))
    }

    /**
     * releases 列表地址。trimEnd('/')：mockRoot / 自定义根尾带斜杠时防出现 // 双斜杠 404；
     * [line] 为镜像时把整条 URL 交给前缀代理（镜像自身不改写路径）。
     */
    private fun releasesUrl(root: String, line: UpdateLine): String =
        "${line.resolve(root.trimEnd('/'))}/releases?per_page=10"

    /**
     * 下载 APK 到目标文件（调用方保证父目录已存在）。
     * 流式下载同时计算 SHA-256，完成后与 release 资产 digest（若提供）比对，
     * 不匹配则删除半成品并报错。
     *
     * [line] 为镜像线路时资产 URL 整条走前缀代理（大文件走镜像才是选线路的主要目的）。
     */
    fun downloadApk(
        release: GitHubRelease,
        target: File,
        line: UpdateLine = UpdateLine.DIRECT,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> }
    ): DownloadResult {
        val url = release.apkUrl?.let { line.resolve(it) }
            ?: return DownloadResult.Error("没有可用的安装包")
        try {
            val conn = openConnection(url) ?: return DownloadResult.Error("无法连接服务器")
            conn.connect()
            val code = conn.responseCode
            if (code !in 200..299) {
                return DownloadResult.Error("下载失败（HTTP $code）")
            }
            val total = conn.contentLengthLong
            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            DigestOutputStream(FileOutputStream(target), digest).use { out ->
                conn.inputStream.use { input ->
                    val buf = ByteArray(DEFAULT_BUFFER_SIZE * 8)
                    while (true) {
                        val read = input.read(buf)
                        if (read < 0) break
                        out.write(buf, 0, read)
                        downloaded += read
                        onProgress(downloaded, total)
                    }
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            val expected = release.apkDigest?.removePrefix("sha256:")?.lowercase()
            if (!expected.isNullOrEmpty() && actual != expected) {
                target.delete()
                return DownloadResult.Error("安装包校验失败")
            }
            return DownloadResult.Success(target, actual)
        } catch (e: IOException) {
            target.delete()
            return DownloadResult.Error(e.message ?: "下载失败")
        } catch (e: Exception) {
            Log.w(TAG, "downloadApk failed", e)
            target.delete()
            return DownloadResult.Error("下载失败")
        } finally {
            runCatching { }
        }
    }
    /**
     * 延迟探针：`GET` + `Range: bytes=0-0`，只等响应头，不读 body，返回毫秒耗时。
     *
     * 不用 HEAD：gh.monlor.com / hub.ddayh.com 对 HEAD 返回 502，对 Range GET 返回 206。
     * 探针目标必须是 raw.githubusercontent.com 一类不消耗 API 限额的地址（见 [UpdateSpeedTest]）。
     */
    fun probeLatency(url: String, timeoutMs: Int): Long? {
        return try {
            val conn = openConnection(url) ?: return null
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.setRequestProperty("Range", "bytes=0-0")
            val start = System.currentTimeMillis()
            val code = conn.responseCode
            val elapsed = System.currentTimeMillis() - start
            // 206 = 镜像透传了 Range；200 = 忽略 Range 但能连通，同样可用于测速
            if (code == 206 || code in 200..299) elapsed else null
        } catch (e: Exception) {
            Log.w(TAG, "probeLatency failed for $url: $e")
            null
        }
    }

    /**
     * 吞吐探针：拉 [budgetBytes] 字节并计时，返回 bytes/秒；读不满预算就按实际读到的算。
     *
     * 超时只用于「迟迟没有数据」的情形：读满预算或流结束就立即返回，避免慢线路把
     * 整个测速拖到超时。失败返回 null，由排名逻辑把它排到链尾。
     */
    fun measureThroughput(url: String, budgetBytes: Int, timeoutMs: Int): Long? {
        return try {
            val conn = openConnection(url) ?: return null
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.setRequestProperty("Range", "bytes=0-${budgetBytes - 1}")
            val code = conn.responseCode
            if (code !in 200..299) return null
            val start = System.currentTimeMillis()
            var read = 0L
            conn.inputStream.use { input ->
                val buf = ByteArray(DEFAULT_BUFFER_SIZE * 8)
                while (read < budgetBytes) {
                    val want = minOf(buf.size.toLong(), budgetBytes - read).toInt()
                    val n = input.read(buf, 0, want)
                    if (n < 0) break
                    read += n
                    if (System.currentTimeMillis() - start >= timeoutMs) break
                }
            }
            val elapsed = System.currentTimeMillis() - start
            if (read <= 0 || elapsed <= 0) null else read * 1000 / elapsed
        } catch (e: Exception) {
            Log.w(TAG, "measureThroughput failed for $url: $e")
            null
        }
    }


    private fun openConnection(url: String): HttpURLConnection? {
        return try {
            (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 30000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "TiebaLite-Update")
            }
        } catch (e: Exception) {
            Log.w(TAG, "openConnection failed: $e")
            null
        }
    }

    private fun httpGet(url: String): String? {
        return try {
            val conn = openConnection(url) ?: return null
            val code = conn.responseCode
            if (code !in 200..299) {
                Log.w(TAG, "HTTP $code for $url")
                return null
            }
            conn.inputStream.use { it.bufferedReader().readText() }
        } catch (e: Exception) {
            Log.w(TAG, "httpGet failed: $e")
            null
        }
    }

    /**
     * 带 ETag 条件请求的 GET：[cacheDir] 为空时退化为普通 GET。
     * 缓存按 URL 哈希落盘（etag + body 成对），304 时直接复用缓存 body——
     * GitHub 明确 304 不计入匿名限额。
     */
    private fun httpGetConditional(url: String, cacheDir: File?): String? {
        if (cacheDir == null) return httpGet(url)
        return try {
            val cached = readListingCache(cacheDir, url)
            val conn = openConnection(url) ?: return null
            if (cached != null) conn.setRequestProperty("If-None-Match", cached.etag)
            val code = conn.responseCode
            val freshBody =
                if (code in 200..299) conn.inputStream.use { it.bufferedReader().readText() } else null
            val resolved = resolveListingBody(code, cached, freshBody)
            if (resolved == null && code != 304) {
                Log.w(TAG, "HTTP $code for $url")
            }
            if (code in 200..299 && freshBody != null) {
                val etag = conn.getHeaderField("ETag")
                if (!etag.isNullOrBlank()) writeListingCache(cacheDir, url, etag, freshBody)
            }
            resolved
        } catch (e: Exception) {
            Log.w(TAG, "httpGetConditional failed: $e")
            null
        }
    }

    private fun listingCacheFile(cacheDir: File, url: String): File {
        val digest = MessageDigest.getInstance("MD5")
            .digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(cacheDir, "update_listing_$digest.json")
    }

    private fun readListingCache(cacheDir: File, url: String): CachedListing? {
        return try {
            val f = listingCacheFile(cacheDir, url)
            if (!f.isFile) return null
            val obj = JSONObject(f.readText())
            val etag = obj.optString("etag").takeIf { it.isNotBlank() } ?: return null
            val body = obj.optString("body").takeIf { it.isNotBlank() } ?: return null
            CachedListing(etag, body)
        } catch (e: Exception) {
            null
        }
    }

    private fun writeListingCache(cacheDir: File, url: String, etag: String, body: String) {
        try {
            cacheDir.mkdirs()
            val obj = JSONObject()
            obj.put("etag", etag)
            obj.put("body", body)
            listingCacheFile(cacheDir, url).writeText(obj.toString())
        } catch (e: Exception) {
            Log.w(TAG, "writeListingCache failed: $e")
        }
    }

    private const val DEFAULT_BUFFER_SIZE = 8192
}

/** ETag 条件请求的缓存条目（etag 与响应体成对落盘）。 */
internal data class CachedListing(val etag: String, val body: String)

/**
 * 条件请求体决策（纯函数，可 JVM 单测）：
 * - 304 且有缓存 → 复用缓存 body（不计入平台匿名限额）；
 * - 2xx → 用新拉取的 body（ETag 由调用方落盘）；
 * - 其余（403 限额 / 429 / 5xx / 网络异常经上层转 null）→ null，调用方回退备用渠道。
 */
internal fun resolveListingBody(code: Int, cached: CachedListing?, freshBody: String?): String? =
    when {
        code == 304 && cached != null -> cached.body
        code in 200..299 -> freshBody
        else -> null
    }

/**
 * ai 通道候选集选版（生产侧纯函数，可 JVM 单测）：
 * 1. 只留 tag 含 -ai. 的候选（isAiTag——不依赖 CI 是否加 --prerelease，真实 CI 未加）；
 * 2. tag 解析失败的剔除；
 * 3. base 优先排序取最大：base 高者恒胜，preVer 仅在同 base 内比较
 *    （只比 preVer 时 base 升级窗口内 4.0.0-ai.51 会压过 4.0.1-ai.1 选出旧 base，
 *    经 compare 判 Equal → 新 base 推送被静默屏蔽，每个 base 升级必触发）。
 */
fun pickLatestAi(candidates: List<GitHubRelease>): GitHubRelease? {
    return candidates.asSequence()
        .filter { it.isAiTag }
        .mapNotNull { release ->
            VersionCompat.parse(release.tagName)?.let { release to it }
        }
        .maxWithOrNull(
            compareBy({ it.second.base }, { it.second.preReleaseVer ?: 0 })
        )
        ?.first
}

/**
 * stable 通道候选集选版（生产侧纯函数，可 JVM 单测），判据与 [pickLatestAi] 镜像：
 * 1. 剔除 prerelease（GitHub 的 ai release 实际未加 --prerelease，其 prerelease=false，
 *    仅靠 isPrerelease 剔除会漏掉这类 ai tag）；
 * 2. 剔除 ai tag；
 * 3. tag 解析失败的剔除；
 * 4. base 优先排序取最大：base 高者恒胜，preVer 仅在同 base 内比较。
 */
fun pickLatestStable(candidates: List<GitHubRelease>): GitHubRelease? {
    return candidates.asSequence()
        .filter { !it.isPrerelease && !it.isAiTag }
        .mapNotNull { release ->
            VersionCompat.parse(release.tagName)?.let { release to it }
        }
        .maxWithOrNull(
            compareBy({ it.second.base }, { it.second.preReleaseVer ?: 0 })
        )
        ?.first
}

sealed class DownloadResult {
    data class Success(val file: File, val sha256: String) : DownloadResult()
    data class Error(val message: String) : DownloadResult()
}
