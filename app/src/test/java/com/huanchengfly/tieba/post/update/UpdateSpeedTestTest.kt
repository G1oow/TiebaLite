package com.huanchengfly.tieba.post.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 线路测速排名（纯函数）：
 * - rankByLatency 升序，用于「检查更新」选线路；
 * - rankByThroughput 降序，用于「下载 APK」选线路。
 *
 * 两个指标必须分开：实测 ghproxy.053000.xyz 延迟低于 gh.monlor.com，
 * 但资产吞吐只有它的 1/9，只按延迟排会挑到慢线路。
 */
class UpdateSpeedTestTest {

    @Test
    fun `latency ranking is ascending`() {
        val ranked = rankByLatency(
            listOf(
                LineProbe(UpdateLine.WGET_LA, latencyMs = 660),
                LineProbe(UpdateLine.EDGEONE, latencyMs = 220),
                LineProbe(UpdateLine.GH_PROXY, latencyMs = 180),
            )
        )
        assertEquals(
            listOf(UpdateLine.GH_PROXY, UpdateLine.EDGEONE, UpdateLine.WGET_LA),
            ranked
        )
    }

    @Test
    fun `throughput ranking is descending`() {
        val ranked = rankByThroughput(
            listOf(
                LineProbe(UpdateLine.GH_053000, throughputBps = 85_000),
                LineProbe(UpdateLine.MONLOR, throughputBps = 743_000),
                LineProbe(UpdateLine.EDGEONE, throughputBps = 48_000),
            )
        )
        assertEquals(
            listOf(UpdateLine.MONLOR, UpdateLine.GH_053000, UpdateLine.EDGEONE),
            ranked
        )
    }

    @Test
    fun `unreachable lines are dropped from the ranking`() {
        // 测不通的线路不参与排名（由 updateLineChain 的兜底链兜住），不能排到最前面
        val ranked = rankByLatency(
            listOf(
                LineProbe(UpdateLine.MONLOR, latencyMs = null),
                LineProbe(UpdateLine.EDGEONE, latencyMs = 240),
            )
        )
        assertEquals(listOf(UpdateLine.EDGEONE), ranked)

        val throughput = rankByThroughput(
            listOf(
                LineProbe(UpdateLine.MONLOR, throughputBps = null),
                LineProbe(UpdateLine.EDGEONE, throughputBps = 50_000),
            )
        )
        assertEquals(listOf(UpdateLine.EDGEONE), throughput)
    }

    @Test
    fun `metric specific probes do not leak into the other ranking`() {
        // LineProbe 只有延迟没有吞吐时，不能出现在吞吐排名里（反之亦然）
        val probes = listOf(LineProbe(UpdateLine.MONLOR, latencyMs = 218))
        assertEquals(listOf(UpdateLine.MONLOR), rankByLatency(probes))
        assertTrue(rankByThroughput(probes).isEmpty())
    }

    @Test
    fun `empty probes yield empty rankings`() {
        assertTrue(rankByLatency(emptyList()).isEmpty())
        assertTrue(rankByThroughput(emptyList()).isEmpty())
    }

    @Test
    fun `rankings never repeat a line`() {
        val ranked = rankByLatency(
            listOf(
                LineProbe(UpdateLine.EDGEONE, latencyMs = 200),
                LineProbe(UpdateLine.EDGEONE, latencyMs = 200),
            )
        )
        assertEquals(listOf(UpdateLine.EDGEONE), ranked)
    }
}
