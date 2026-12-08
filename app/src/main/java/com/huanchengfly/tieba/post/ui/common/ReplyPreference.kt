package com.huanchengfly.tieba.post.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.datastore.preferences.core.booleanPreferencesKey
import com.huanchengfly.tieba.post.rememberPreferenceAsState

/**
 * 「关闭回帖功能」的 DataStore 键。
 *
 * 与 [com.huanchengfly.tieba.post.utils.AppPreferencesUtils.hideReply] 的属性名一致：
 * `DataStoreDelegates` 默认拿属性名当 key，改属性名必须同步改这里。
 */
const val ReplyDisabledPrefKey = "hideReply"

/**
 * 顶层共享的「关闭回帖功能」开关状态（由 `BaseComposeActivity` 统一订阅 DataStore 后提供）。
 *
 * 信息流每个 item 都会读这个开关：若在卡片内部各自订阅 DataStore Flow，滚动时每新进一个 item
 * 都会新开协程监听，且首帧可能按默认值闪烁一次。与 `LocalFeedCardStyle` 同样只订阅一次。
 */
val LocalReplyDisabled = staticCompositionLocalOf<Boolean?> { null }

/**
 * 回帖功能是否已关闭（设置 → 个性化 → 关闭回帖功能）。
 *
 * 必须走 [rememberPreferenceAsState] 订阅 DataStore，不能读 `appPreferences` 的缓存委托：
 * 后者在组合期只拿到当前快照，切换开关不会触发重组，要等页面重建才生效。
 */
@Composable
fun rememberReplyDisabled(): Boolean {
    LocalReplyDisabled.current?.let { return it }
    return rememberPreferenceAsState(
        key = booleanPreferencesKey(ReplyDisabledPrefKey),
        defaultValue = false,
    ).value
}
