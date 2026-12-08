package com.huanchengfly.tieba.post.update

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * 更新模块 ViewModel：两个入口（启动检查弹窗 + 关于页手动检查）共用，
 * 状态与逻辑都在单例 [UpdateManager] 中，这里只做转发。
 */
@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val manager: UpdateManager
) : ViewModel() {

    val state = manager.state

    /** 线路测速状态（关于页线路卡片展示各线路延迟）。 */
    val speedTest = manager.speedTest

    /**
     * 启动自动检查。更新来源固定为本仓库 fork 的 GitHub Releases；debug 构建传
     * [enableMock]=true 时走本地 mock 源（[mockRoot] 可覆盖 gradle 注入的
     * MOCK_UPDATE_API_ROOT）。
     */
    fun startupCheck(mockRoot: String? = null, enableMock: Boolean = false) =
        manager.check(UpdateSource.STARTUP, mockRoot, enableMock)

    /**
     * 关于页手动检查（不节流、不受"本次忽略"限制、失败可见）。
     */
    fun manualCheck() = manager.check(UpdateSource.MANUAL)

    /**
     * "本次忽略"当前版本（强更版本不可忽略）。
     */
    fun ignoreCurrentVersion() {
        val available = manager.state.value as? UpdateUiState.Available ?: return
        manager.ignore(available.release.tagName, available.force)
    }

    /** 仅本会话收起启动更新弹窗，不写入永久忽略。 */
    fun dismissStartupAvailableForSession() = manager.dismissStartupAvailableForSession()

    fun download() = manager.download()

    fun install() = manager.install()

    /** 强制重测线路延迟（关于页「测速」按钮）。 */
    fun runSpeedTest() = manager.runSpeedTest()
}
