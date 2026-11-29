package com.huanchengfly.tieba.post.update

/**
 * 更新线路：GitHub 官方直连或 gh-proxy 系镜像。
 *
 * 镜像一律是「前缀代理」：`{mirror}{原始 GitHub URL}`。两类请求都实测可用
 * （api.github.com 的 releases 列表、命名含 `%2B` 的 releases/download 资产），
 * 所以检查更新与 APK 下载共用同一条线路，不需要分别配置。
 *
 * 默认走 edgeone 镜像：国内直连 api.github.com 常被限速或阻断，直连只在用户
 * 显式选择、或镜像全部不可用时兜底（见 [updateLineChain]）。
 */
enum class UpdateLine(
    val value: String,
    /** 镜像前缀；null = GitHub 官方直连。 */
    val mirrorPrefix: String?,
) {
    EDGEONE("edgeone", "https://edgeone.gh-proxy.org/"),
    GH_PROXY("gh_proxy", "https://hk.gh-proxy.org/"),
    WGET_LA("wget_la", "https://wget.la/"),
    DIRECT("direct", null);

    /** 把官方 URL 换成本线路下的实际请求地址。 */
    fun resolve(url: String): String = mirrorPrefix?.let { it + url } ?: url

    companion object {
        /** DataStore 键：AppPreferencesUtils.updateLine 与关于页读同一键。 */
        const val PREF_KEY = "update_line"

        /** 默认线路：镜像优先。 */
        val DEFAULT: UpdateLine = EDGEONE

        /** 未知值（脏数据 / 线路被移除后的存量值）回落默认线路，不能卡死更新检查。 */
        fun fromValue(value: String?): UpdateLine =
            entries.firstOrNull { it.value == value } ?: DEFAULT
    }
}

/**
 * 线路尝试顺序（纯函数，可 JVM 单测）：选中线路最先，其后是其余镜像，官方直连垫底。
 *
 * 显式选直连时不做任何镜像回退——用户选直连通常是不信任第三方代理，不能偷偷走镜像。
 */
fun updateLineChain(selected: UpdateLine): List<UpdateLine> {
    if (selected == UpdateLine.DIRECT) return listOf(UpdateLine.DIRECT)
    val mirrors = UpdateLine.entries.filter { it != UpdateLine.DIRECT }
    return listOf(selected) + mirrors.filter { it != selected } + UpdateLine.DIRECT
}
