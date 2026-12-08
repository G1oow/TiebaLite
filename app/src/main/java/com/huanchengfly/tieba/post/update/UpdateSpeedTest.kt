package com.huanchengfly.tieba.post.update

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 单条线路的实测结果。[latencyMs] 与 [throughputBps] 为 null 表示该项测不通。
 *
 * 两个指标分开记录：只测延迟会选错——实测 ghproxy.053000.xyz 延迟低于 gh.monlor.com，
 * 但资产吞吐只有它的 1/9（83 KB/s vs 726 KB/s）。检查更新只关心延迟（响应是几十 KB 的
 * JSON），下载 APK 只关心吞吐，所以两处各用各的排名（[rankByLatency] / [rankByThroughput]）。
 */
data class LineProbe(
    val line: UpdateLine,
    val latencyMs: Long? = null,
    val throughputBps: Long? = null,
)

/** 按延迟升序排名（纯函数，可 JVM 单测）；测不通的线路不参与排名，由兜底链兜住。 */
fun rankByLatency(probes: List<LineProbe>): List<UpdateLine> =
    probes.asSequence()
        .filter { it.latencyMs != null }
        .sortedBy { it.latencyMs }
        .map { it.line }
        .distinct()
        .toList()

/** 按吞吐降序排名（纯函数，可 JVM 单测）；测不通的线路不参与排名，由兜底链兜住。 */
fun rankByThroughput(probes: List<LineProbe>): List<UpdateLine> =
    probes.asSequence()
        .filter { it.throughputBps != null }
        .sortedByDescending { it.throughputBps }
        .map { it.line }
        .distinct()
        .toList()

/**
 * 线路测速：并发探针 + 内存缓存。
 *
 * **探针必须打 `raw.githubusercontent.com`，不能打 `api.github.com`**（2026-11 实测）：
 * 直连 api.github.com 的 HEAD 会消耗匿名限额（60 次/小时/IP，实测 delta=1），每次检查更新
 * 都测 7 条线路会把额度很快耗光；镜像转发虽不扣本机额度，但会扣镜像自身的额度。而
 * raw.githubusercontent.com 的 Range 请求实测**不消耗 core 限额**（delta=0），且 7 条线路
 * 全部返回 206，是唯一安全的全线路通用探针。
 *
 * **探针必须用 `GET + Range: bytes=0-0`，不能用 HEAD**：gh.monlor.com 与 hub.ddayh.com
 * 对 HEAD 返回 502，对 Range GET 返回 206。
 */
object UpdateSpeedTest {

    private const val TAG = "UpdateSpeedTest"

    /** 探针目标：本仓库 README（公开、体积小、raw 域名不消耗 API 限额）。 */
    const val PROBE_URL =
        "https://raw.githubusercontent.com/G1oow/TiebaLite/master/README.md"

    /** 单线路探针超时：超过这个时间就不值得选它了。 */
    const val PROBE_TIMEOUT_MS = 2500

    /** 吞吐探针预算：256KB × 7 条线路 ≈ 1.8MB，只在下 APK 前跑一次。 */
    const val THROUGHPUT_BUDGET_BYTES = 256 * 1024

    /** 吞吐探针超时：比延迟探针宽松，留出读满预算的时间。 */
    const val THROUGHPUT_TIMEOUT_MS = 5000

    /** 结果缓存时长：同一会话内不重复测速（避免每次冷启动都发 7 个请求）。 */
    private const val CACHE_TTL_MS = 10L * 60 * 1000

    @Volatile
    private var latencyCache: List<LineProbe> = emptyList()

    @Volatile
    private var latencyCachedAt: Long = 0L

    @Volatile
    private var throughputCache: Map<String, List<LineProbe>> = emptyMap()

    @Volatile
    private var throughputCachedAt: Long = 0L

    /** 清空缓存，供关于页「测速」强制刷新。 */
    fun invalidate() {
        latencyCache = emptyList()
        latencyCachedAt = 0L
        throughputCache = emptyMap()
        throughputCachedAt = 0L
    }

    /**
     * 并发测各线路延迟。[force] = true 时跳过缓存（关于页「测速」用）。
     *
     * 只测能代理 api.github.com 的线路？不——下载也要用其余线路的延迟做兜底排序，
     * 而且 raw 探针对所有镜像都有效，多测几条不额外消耗 API 限额。
     */
    suspend fun measureLatencies(force: Boolean = false): List<LineProbe> {
        val now = System.currentTimeMillis()
        if (!force && latencyCache.isNotEmpty() && now - latencyCachedAt < CACHE_TTL_MS) {
            return latencyCache
        }
        val probes = coroutineScope {
            UpdateLine.entries.map { line ->
                async(Dispatchers.IO) { probeLatency(line) }
            }.awaitAll()
        }
        latencyCache = probes
        latencyCachedAt = System.currentTimeMillis()
        Log.i(TAG, "latency probes: " + probes.joinToString { "${it.line.value}=${it.latencyMs}" })
        return probes
    }

    private suspend fun probeLatency(line: UpdateLine): LineProbe {
        val url = line.resolve(PROBE_URL)
        val latency = withTimeoutOrNull(PROBE_TIMEOUT_MS + 500L) {
            UpdateDownloader.probeLatency(url, PROBE_TIMEOUT_MS)
        }
        return LineProbe(line = line, latencyMs = latency)
    }

    /**
     * 并发测各线路对 [assetUrl] 的下载吞吐（256KB 预算）。结果按资产 URL 缓存：
     * 不同版本的资产 URL 不同，换版本会自然重新测。
     */
    suspend fun measureThroughputs(assetUrl: String, force: Boolean = false): List<LineProbe> {
        val now = System.currentTimeMillis()
        val cached = throughputCache[assetUrl]
        if (!force && cached != null && now - throughputCachedAt < CACHE_TTL_MS) return cached
        val probes = coroutineScope {
            UpdateLine.downloadCapable.map { line ->
                async(Dispatchers.IO) { probeThroughput(line, assetUrl) }
            }.awaitAll()
        }
        throughputCache = throughputCache + (assetUrl to probes)
        throughputCachedAt = System.currentTimeMillis()
        Log.i(TAG, "throughput probes: " + probes.joinToString { "${it.line.value}=${it.throughputBps}" })
        return probes
    }

    private suspend fun probeThroughput(line: UpdateLine, assetUrl: String): LineProbe {
        val url = line.resolve(assetUrl)
        val throughput = withTimeoutOrNull(THROUGHPUT_TIMEOUT_MS + 1000L) {
            UpdateDownloader.measureThroughput(url, THROUGHPUT_BUDGET_BYTES, THROUGHPUT_TIMEOUT_MS)
        }
        return LineProbe(line = line, throughputBps = throughput)
    }
}
