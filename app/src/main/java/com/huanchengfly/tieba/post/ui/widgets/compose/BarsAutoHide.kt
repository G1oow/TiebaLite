package com.huanchengfly.tieba.post.ui.widgets.compose

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.booleanPreferencesKey
import com.huanchengfly.tieba.post.rememberPreferenceAsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 顶栏 / 底栏「跟随滑动自动隐藏」的共享状态。
 *
 * 设计约束（勿轻易改动）：
 * 1. **不消费滚动**。[nestedScrollConnection] 的 pre/post 回调一律返回 [Offset.Zero]，
 *    只「观察」已消费的位移方向，从不把用户的滑动增量拿去做动画。因此隐藏动画
 *    不会给滚动本身加速、减速或产生抢手（拖拽 delta 仍 1:1 交给列表）。
 * 2. **独立动画**。方向满足阈值后，栏的收起/展开用固定时长的 tween 播完，
 *    与手指位移解耦——松手后仍会平滑地滑到底，不会停在半路。
 * 3. **可反向打断**。[Animatable] 自带 MutatorMutex，方向反转时直接改目标值，
 *    动画从当前位置反向继续，不回跳。
 */
@Stable
class BarsAutoHideState internal constructor(
    private val scope: CoroutineScope,
    private val hideThresholdPx: Float,
    private val showThresholdPx: Float,
) {
    private val fraction = Animatable(0f)

    /**
     * 0 = 完全展示，1 = 完全隐藏。
     *
     * 只允许在**绘制层**读（`graphicsLayer { }` / `drawWithContent` 等）——那样只让图层重绘。
     * 在组合里拿它算 padding / 高度会让栏动画期间逐帧布局，内容被推着走（AGENTS.md §6.3）。
     */
    val hiddenFraction: Float
        get() = fraction.value

    private var lastDirection = 0
    private var accumulated = 0f

    /** 关闭后不再改变隐藏状态（例如「不跟随滑动隐藏」设置关掉时）。 */
    var enabled: Boolean = true

    /**
     * 页面级「顶栏常驻」计数。>0 时不跟随滚动收起。
     *
     * 用于页头本身就是导航标识的页面（个人主页：头像 / ID / 返回 / 黑名单）。
     * 这类页面如果让栏滑走，正文仍按栏高留了 padding，状态栏下方会留下一条纯底色空白带。
     *
     * 计数器而不是布尔值：栏状态是 Activity 级共享的，同一时刻可能有多个页面持有请求。
     */
    private var pinCount = 0

    /** 请求顶栏常驻并立即展开；与 [unpin] 成对调用（页面进入 / 离开）。 */
    fun pin() {
        pinCount++
        show()
    }

    fun unpin() {
        if (pinCount > 0) pinCount--
    }

    /**
     * 顶栏是否常驻（「自定义设置 → 顶栏固定」）。
     *
     * 只影响顶栏的绘制位移：底栏仍按 [hiddenFraction] 跟随滑动收起。
     * 与 [pin] 的区别是 [pin] 冻结整份状态（含底栏），这里只冻结顶栏。
     *
     * 用 Compose 状态而不是普通字段：[topBarHiddenFraction] 只在 `graphicsLayer` 的绘制块里读，
     * 普通字段不会建立快照订阅，切换开关后要等下一次重绘才会生效。
     */
    var topBarPinned by mutableStateOf(false)

    /**
     * 顶栏可见度：0 = 完全展示，1 = 完全收起。
     *
     * 与 [hiddenFraction] 一样只允许在**绘制层**读。顶栏相关的读取点（顶栏位移、
     * 吸顶页签与搜索分组条避让）必须用这一份，否则顶栏固定后它们会跟着底栏动画乱动。
     */
    val topBarHiddenFraction: Float
        get() = if (topBarPinned) 0f else fraction.value

    private fun animateTo(target: Float) {
        if (fraction.targetValue == target) return
        scope.launch {
            fraction.animateTo(
                targetValue = target,
                animationSpec = tween(durationMillis = HideDurationMillis, easing = FastOutSlowInEasing)
            )
        }
    }

    /** 立即回到「完全展示」，用于页面切换、跳转等需要重置的场景。 */
    fun show() {
        accumulated = 0f
        lastDirection = 0
        animateTo(0f)
    }

    /**
     * 观察滚动位移（px，正数为朝列表头部滚动）。
     *
     * 只累加、不消费；同方向累计超过阈值才触发一次状态切换，避免像素级抖动
     * 把栏抖成频闪。收起与展开的阈值不同：收起灵敏，展开需要明显上滑（见 DBG-030）。
     */
    internal fun onScroll(deltaY: Float) {
        if (!enabled || pinCount > 0 || deltaY == 0f) return
        val direction = if (deltaY > 0f) 1 else -1
        if (direction != lastDirection) {
            lastDirection = direction
            accumulated = 0f
        }
        accumulated += abs(deltaY)
        // 不对称阈值：收起灵敏、展开迟钝，避免阅读时的小幅回滚把顶栏弹出来（DBG-030）。
        val threshold = if (direction < 0) hideThresholdPx else showThresholdPx
        if (accumulated < threshold) return
        accumulated = 0f
        // 向下滚动（看更新的内容，delta < 0）收起，向上滚动展开。
        animateTo(if (direction < 0) 1f else 0f)
    }

    internal val nestedScrollConnection: NestedScrollConnection =
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                onScroll(consumed.y)
                // 不消费：滚动增量全部留给列表本身。
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                // 惯性滚动同样只观察，不改速度。
                return Velocity.Zero
            }
        }
}

private const val HideDurationMillis = 220

/** 触发收起所需的最小同向滚动距离（下刷即收，保持灵敏）。 */
private val HideScrollThreshold = 24.dp

/**
 * 触发展开所需的最小同向滚动距离。
 *
 * 明显大于收起阈值：阅读时手指的小幅回滚（换行、微调位置）不再把顶栏弹出来，
 * 只有明确、持续的上滑才唤出顶栏（DBG-030）。
 */
private val ShowScrollThreshold = 72.dp

/**
 * 供各 Scaffold / 栏组件读取的自动隐藏状态。
 *
 * 由 [com.huanchengfly.tieba.post.arch.BaseComposeActivity] 在 Activity 级别提供，
 * 因此任何页面（含直接用 Material `Scaffold` 的页面）都能拿到同一份状态。
 */
val LocalBarsAutoHideState = compositionLocalOf<BarsAutoHideState?> { null }

@Composable
fun rememberBarsAutoHideState(): BarsAutoHideState {
    val scope = rememberCoroutineScope()
    val hideThresholdPx = with(LocalDensity.current) { HideScrollThreshold.toPx() }
    val showThresholdPx = with(LocalDensity.current) { ShowScrollThreshold.toPx() }
    // 用 rememberPreferenceAsState 而不是 appPreferences 缓存读：后者在组合期只拿到
    // DataStore delegate 的当前快照，切换开关不触发重组，要等 Activity 重建才生效。
    val enabledPref by rememberPreferenceAsState(
        key = booleanPreferencesKey("hide_bars_on_scroll"),
        defaultValue = true,
    )
    val pinTopBarPref by rememberPreferenceAsState(
        key = booleanPreferencesKey("pin_top_bar"),
        defaultValue = false,
    )
    // 在组合期显式读一次，建立快照订阅：SideEffect 的 lambda 在 apply 阶段执行，
    // 在里面读 State 不算组合期读取，偏好变化后这个作用域不会重组——
    // 表现为「改了开关要等下一次别的原因重组才生效」。
    val enabled = enabledPref
    val pinTopBar = pinTopBarPref
    // 不把 enabled / pinTopBar 放进 remember key：否则切换开关会销毁重建 BarsAutoHideState，
    // 丢失 pinCount 并引发整个 Activity CompositionLocal 子树重组。
    val state = remember(scope, hideThresholdPx, showThresholdPx) {
        BarsAutoHideState(
            scope = scope,
            hideThresholdPx = hideThresholdPx,
            showThresholdPx = showThresholdPx,
        )
    }
    SideEffect {
        state.enabled = enabled
        state.topBarPinned = pinTopBar
        if (!enabled) {
            state.show()
        }
    }
    return state
}

