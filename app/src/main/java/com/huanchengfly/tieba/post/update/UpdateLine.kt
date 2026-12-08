package com.huanchengfly.tieba.post.update

/**
 * 更新线路：GitHub 官方直连或 gh-proxy 系镜像。
 *
 * 镜像一律是「前缀代理」：`{mirror}{原始 GitHub URL}`。
 *
 * **各线路能代理的域名并不相同**（2026-11 实测，`{mirror}https://api.github.com/...`）：
 *
 * | 线路 | api.github.com（检查更新） | releases/download 资产（下载） |
 * |---|---|---|
 * | edgeone / hk.gh-proxy.org / wget.la / gh-proxy.com | 200 | 200，SHA256 校验通过 |
 * | gh.monlor.com / hub.ddayh.com | 404 | 200，SHA256 校验通过 |
 * | ghproxy.053000.xyz | 403 | 200，SHA256 校验通过 |
 *
 * 所以检查更新与 APK 下载必须用两套候选集（见 [proxiesApi] 与 [updateLineChain] 的
 * `needApi`），不能共用一条链——否则选中 monlor 时检查更新会白白 404 一次。
 *
 * 默认是「自动」：先测速再排序（[UpdateSpeedTest]），手动选中的具体线路仍完全可用。
 */
enum class UpdateLine(
    val value: String,
    /** 镜像前缀；null = GitHub 官方直连。 */
    val mirrorPrefix: String?,
    /**
     * 是否代理 `api.github.com`（= 能否用于「检查更新」）。
     *
     * 为 false 的线路只能下载 APK 资产；检查更新必须排除它们。直连恒为 true。
     */
    val proxiesApi: Boolean = true,
) {
    EDGEONE("edgeone", "https://edgeone.gh-proxy.org/"),
    GH_PROXY("gh_proxy", "https://hk.gh-proxy.org/"),
    WGET_LA("wget_la", "https://wget.la/"),
    MONLOR("monlor", "https://gh.monlor.com/", proxiesApi = false),
    DDAYH("ddayh", "https://hub.ddayh.com/", proxiesApi = false),
    GH_053000("ghproxy_053000", "https://ghproxy.053000.xyz/", proxiesApi = false),
    GH_PROXY_COM("gh_proxy_com", "https://gh-proxy.com/"),
    DIRECT("direct", null);

    /** 把官方 URL 换成本线路下的实际请求地址。 */
    fun resolve(url: String): String = mirrorPrefix?.let { it + url } ?: url

    companion object {
        /** DataStore 键：AppPreferencesUtils.updateLine 与关于页读同一键。 */
        const val PREF_KEY = "update_line"

        /** 「自动」哨兵值：偏好里存这个值表示按测速结果选线路，不对应任何具体枚举项。 */
        const val AUTO_VALUE = "auto"

        /** 默认线路：自动（测速选优）。 */
        const val DEFAULT: String = AUTO_VALUE

        /** 可用于「检查更新」的线路（能代理 api.github.com）。 */
        val apiCapable: List<UpdateLine> = entries.filter { it.proxiesApi }

        /** 可下载 APK 资产的线路（实测所有镜像都能代理 releases/download）。 */
        val downloadCapable: List<UpdateLine> = entries.toList()

        /** 未知值（脏数据 / 线路被移除后的存量值）回落默认线路，不能卡死更新检查。 */
        fun fromValue(value: String?): UpdateLine =
            entries.firstOrNull { it.value == value } ?: EDGEONE

        /**
         * 把偏好值解析成「手动选中的线路」或「自动」。
         *
         * 返回 null 表示自动（含 [AUTO_VALUE]、缺失值与脏值）；[fromValue] 的回落语义
         * 仍用于必须拿到具体线路的场景，这里不能复用——否则 `auto` 会被当成脏值
         * 悄悄固定到某条具体线路上。
         */
        fun parsePreference(value: String?): UpdateLine? =
            entries.firstOrNull { it.value == value }
    }
}

/**
 * 线路尝试顺序（纯函数，可 JVM 单测）。
 *
 * 候选集先按能力过滤（[needApi] = true 时剔除不能代理 api.github.com 的线路），
 * 再按「首选 → 实测排名 → 其余候选 → 官方直连垫底」排：
 *
 * 1. [selected] 非空（手动选择）时它就是首选，[ranked] 不参与——用户的选择优先于测速；
 * 2. [selected] 为空（自动）时按 [ranked] 的顺序排，未进排名的候选接在后面；
 * 3. 显式选直连时不做任何镜像回退——用户选直连通常是不信任第三方代理，不能偷偷走镜像。
 */
fun updateLineChain(
    selected: UpdateLine?,
    needApi: Boolean = false,
    ranked: List<UpdateLine> = emptyList(),
): List<UpdateLine> {
    if (selected == UpdateLine.DIRECT) return listOf(UpdateLine.DIRECT)
    val candidates = if (needApi) UpdateLine.apiCapable else UpdateLine.downloadCapable
    val mirrors = candidates.filter { it != UpdateLine.DIRECT }
    val preferred = selected?.let { listOf(it) } ?: ranked.filter { it in mirrors }
    // 首选/排名项可能因能力过滤而不在候选集里（例如手动选了 monlor 但要检查更新）：
    // 过滤掉它们即可，剩余候选仍会兜底，不需要额外分支。
    val ordered = preferred.filter { it in mirrors }.distinct() +
        mirrors.filter { it !in preferred }
    return ordered + UpdateLine.DIRECT
}
