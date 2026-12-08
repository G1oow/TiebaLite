package com.huanchengfly.tieba.post.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 更新渠道（平台来源）与 stable 通道选版：
 * - apiRoot：唯一来源是本仓库 fork 的 GitHub Releases（Codeberg 备用渠道已移除）
 * - pickLatestStable：列表筛选替代 /releases/latest（latest 只给单个 release，
 *   无正式版时 404），判据剔除 prerelease 与 ai tag，base 优先取最大
 */
class UpdateOriginTest {

    private fun rel(tag: String, prerelease: Boolean = false) = GitHubRelease(
        tagName = tag, name = tag, htmlUrl = "", body = "",
        isPrerelease = prerelease, apkUrl = null, apkName = null, apkDigest = null
    )

    // ---- 更新来源（单一 GitHub 渠道，指向本仓库 fork）----

    @Test
    fun `api root points to the fork repository`() {
        // debug 变体允许系统属性覆盖（本地 mock 用），清掉以保证断言的是默认值
        val previous = System.getProperty("tieba.update.apiRoot")
        System.clearProperty("tieba.update.apiRoot")
        try {
            assertEquals(
                "https://api.github.com/repos/G1oow/TiebaLite",
                UpdateDownloader.apiRoot
            )
        } finally {
            if (previous != null) System.setProperty("tieba.update.apiRoot", previous)
        }
    }

    // ---- stable 通道候选集选版 ----

    @Test
    fun `stable picks max base among non-prerelease non-ai`() {
        val selected = pickLatestStable(
            listOf(rel("v4.0.0"), rel("v4.0.1"), rel("v3.9.0"))
        )
        assertEquals("v4.0.1", selected?.tagName)
    }

    @Test
    fun `stable excludes prerelease and ai tags`() {
        // GitHub 的 ai release 实际未加 --prerelease（prerelease=false），
        // 只按 isPrerelease 筛会漏，两个判据都必须有，否则会选到预发布
        val selected = pickLatestStable(
            listOf(
                rel("v4.0.0-ai.51", prerelease = true),
                rel("v4.0.0-ai.50", prerelease = false),
                rel("v4.0.0", prerelease = false)
            )
        )
        assertEquals("v4.0.0", selected?.tagName)
    }

    @Test
    fun `stable base wins over higher prerelease ver of older base`() {
        val selected = pickLatestStable(
            listOf(rel("v4.0.0-ai.99", prerelease = true), rel("v4.0.1"))
        )
        assertEquals("v4.0.1", selected?.tagName)
    }

    @Test
    fun `stable unparseable tags and empty list yield null`() {
        assertNull(pickLatestStable(emptyList()))
        assertNull(pickLatestStable(listOf(rel("garbage-tag"))))
        assertNull(pickLatestStable(listOf(rel("v4.0.0-ai.1", prerelease = true))))
    }

    // ---- ETag 条件请求决策（resolveListingBody）----

    @Test
    fun `conditional 304 with cache reuses cached body`() {
        val cached = CachedListing("\"etag-v1\"", "[{\"tag_name\":\"v4.0.54\"}]")
        assertEquals(cached.body, resolveListingBody(304, cached, null))
    }

    @Test
    fun `conditional 200 uses fresh body`() {
        val fresh = "[{\"tag_name\":\"v4.0.55\"}]"
        assertEquals(fresh, resolveListingBody(200, null, fresh))
    }

    @Test
    fun `conditional 200 prefers fresh body over stale cache`() {
        val cached = CachedListing("\"etag-v1\"", "old-body")
        assertEquals("new-body", resolveListingBody(200, cached, "new-body"))
    }

    @Test
    fun `conditional 304 without cache yields null`() {
        assertNull(resolveListingBody(304, null, null))
    }

    @Test
    fun `conditional 403 rate limit yields null for fallback`() {
        // GitHub 匿名限额 60 次/小时/IP：403 时必须返回 null 让调用方回退备用渠道
        assertNull(resolveListingBody(403, null, null))
        assertNull(resolveListingBody(403, CachedListing("\"e\"", "body"), null))
    }

    @Test
    fun `conditional 429 and 5xx yield null`() {
        assertNull(resolveListingBody(429, null, null))
        assertNull(resolveListingBody(500, null, null))
        assertNull(resolveListingBody(502, null, null))
    }

    // ---- 更新线路（镜像前缀代理 + 能力位 + 回退顺序）----

    @Test
    fun `mirror lines prefix the official url`() {
        val apiUrl = "https://api.github.com/repos/G1oow/TiebaLite/releases?per_page=10"
        assertEquals("https://edgeone.gh-proxy.org/$apiUrl", UpdateLine.EDGEONE.resolve(apiUrl))
        assertEquals("https://hk.gh-proxy.org/$apiUrl", UpdateLine.GH_PROXY.resolve(apiUrl))
        assertEquals("https://wget.la/$apiUrl", UpdateLine.WGET_LA.resolve(apiUrl))
        assertEquals("https://gh.monlor.com/$apiUrl", UpdateLine.MONLOR.resolve(apiUrl))
        assertEquals("https://hub.ddayh.com/$apiUrl", UpdateLine.DDAYH.resolve(apiUrl))
        assertEquals("https://ghproxy.053000.xyz/$apiUrl", UpdateLine.GH_053000.resolve(apiUrl))
        assertEquals("https://gh-proxy.com/$apiUrl", UpdateLine.GH_PROXY_COM.resolve(apiUrl))
    }

    @Test
    fun `mirror lines also proxy the apk asset url`() {
        // 资产名含 %2B（"+" 的转义），镜像必须原样透传，否则 404
        val assetUrl =
            "https://github.com/G1oow/TiebaLite/releases/download/v5.1.9/release-5.1.9%2Bf6833f5.501009.apk"
        assertEquals("https://edgeone.gh-proxy.org/$assetUrl", UpdateLine.EDGEONE.resolve(assetUrl))
        assertEquals("https://gh.monlor.com/$assetUrl", UpdateLine.MONLOR.resolve(assetUrl))
    }

    @Test
    fun `direct line keeps url untouched`() {
        val url = "https://api.github.com/repos/G1oow/TiebaLite/releases?per_page=10"
        assertEquals(url, UpdateLine.DIRECT.resolve(url))
    }

    @Test
    fun `only api capable lines may be used for update check`() {
        // 实测 monlor / ddayh 对 api.github.com 返回 404，053000 返回 403，
        // 这三条只能下载资产；混进检查更新的候选集只会白试一次。
        assertEquals(false, UpdateLine.MONLOR.proxiesApi)
        assertEquals(false, UpdateLine.DDAYH.proxiesApi)
        assertEquals(false, UpdateLine.GH_053000.proxiesApi)
        assertEquals(true, UpdateLine.EDGEONE.proxiesApi)
        assertEquals(true, UpdateLine.GH_PROXY.proxiesApi)
        assertEquals(true, UpdateLine.WGET_LA.proxiesApi)
        assertEquals(true, UpdateLine.GH_PROXY_COM.proxiesApi)
        assertEquals(true, UpdateLine.DIRECT.proxiesApi)
        assertEquals(UpdateLine.entries.toSet(), UpdateLine.downloadCapable.toSet())
        assertEquals(
            setOf(
                UpdateLine.EDGEONE, UpdateLine.GH_PROXY, UpdateLine.WGET_LA,
                UpdateLine.GH_PROXY_COM, UpdateLine.DIRECT
            ),
            UpdateLine.apiCapable.toSet()
        )
    }

    @Test
    fun `preference auto and dirty values mean automatic`() {
        assertEquals("auto", UpdateLine.AUTO_VALUE)
        assertEquals("auto", UpdateLine.DEFAULT)
        assertNull(UpdateLine.parsePreference(null))
        assertNull(UpdateLine.parsePreference(""))
        assertNull(UpdateLine.parsePreference(UpdateLine.AUTO_VALUE))
        assertNull(UpdateLine.parsePreference("legacy-mirror"))
        assertEquals(UpdateLine.WGET_LA, UpdateLine.parsePreference(UpdateLine.WGET_LA.value))
        assertEquals(UpdateLine.DIRECT, UpdateLine.parsePreference(UpdateLine.DIRECT.value))
        assertEquals(UpdateLine.MONLOR, UpdateLine.parsePreference(UpdateLine.MONLOR.value))
    }

    @Test
    fun `unknown pref value still falls back to a concrete line`() {
        // fromValue 的回落语义保留给必须拿到具体线路的场景（auto 不算具体线路）
        assertEquals(UpdateLine.EDGEONE, UpdateLine.fromValue(null))
        assertEquals(UpdateLine.EDGEONE, UpdateLine.fromValue("legacy-mirror"))
        assertEquals(UpdateLine.EDGEONE, UpdateLine.fromValue(UpdateLine.AUTO_VALUE))
    }

    @Test
    fun `selected mirror is tried first and direct is last`() {
        assertEquals(
            listOf(
                UpdateLine.EDGEONE, UpdateLine.GH_PROXY, UpdateLine.WGET_LA,
                UpdateLine.MONLOR, UpdateLine.DDAYH, UpdateLine.GH_053000,
                UpdateLine.GH_PROXY_COM, UpdateLine.DIRECT
            ),
            updateLineChain(UpdateLine.EDGEONE)
        )
        // 换成备用镜像：自己排最前，其余镜像仍参与回退，官方直连垫底
        val chain = updateLineChain(UpdateLine.WGET_LA)
        assertEquals(UpdateLine.WGET_LA, chain.first())
        assertEquals(UpdateLine.DIRECT, chain.last())
        assertEquals(UpdateLine.entries.toSet(), chain.toSet())
    }

    @Test
    fun `api check chain excludes download only mirrors`() {
        val chain = updateLineChain(null, needApi = true)
        assertEquals(
            listOf(
                UpdateLine.EDGEONE, UpdateLine.GH_PROXY, UpdateLine.WGET_LA,
                UpdateLine.GH_PROXY_COM, UpdateLine.DIRECT
            ),
            chain
        )
        // 手动选了只能下载的线路：它不会出现在检查更新的链里，其余 api 线路兜底
        val manual = updateLineChain(UpdateLine.MONLOR, needApi = true)
        assertEquals(false, manual.contains(UpdateLine.MONLOR))
        assertEquals(UpdateLine.DIRECT, manual.last())
    }

    @Test
    fun `automatic mode ranks by measured latency`() {
        // 实测排名优先，未进排名的候选接在后面，直连仍垫底
        val chain = updateLineChain(
            selected = null,
            needApi = true,
            ranked = listOf(UpdateLine.GH_PROXY, UpdateLine.GH_PROXY_COM)
        )
        assertEquals(UpdateLine.GH_PROXY, chain.first())
        assertEquals(UpdateLine.GH_PROXY_COM, chain[1])
        assertEquals(UpdateLine.DIRECT, chain.last())
        assertEquals(
            setOf(
                UpdateLine.EDGEONE, UpdateLine.GH_PROXY, UpdateLine.WGET_LA,
                UpdateLine.GH_PROXY_COM, UpdateLine.DIRECT
            ),
            chain.toSet()
        )
    }

    @Test
    fun `explicit selection overrides the measured ranking`() {
        // 用户手选优先于测速：ranked 只在自动模式（selected == null）下生效
        val chain = updateLineChain(
            selected = UpdateLine.WGET_LA,
            needApi = false,
            ranked = listOf(UpdateLine.MONLOR)
        )
        assertEquals(UpdateLine.WGET_LA, chain.first())
        assertEquals(UpdateLine.DIRECT, chain.last())
    }

    @Test
    fun `explicit direct line never falls back to mirrors`() {
        assertEquals(listOf(UpdateLine.DIRECT), updateLineChain(UpdateLine.DIRECT))
        assertEquals(listOf(UpdateLine.DIRECT), updateLineChain(UpdateLine.DIRECT, needApi = true))
    }
}
