package com.huanchengfly.tieba.post.ui.widgets.compose

import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.arch.BaseComposeActivity.Companion.LocalWindowSizeClass
import com.huanchengfly.tieba.post.arch.GlobalEvent
import com.huanchengfly.tieba.post.arch.onGlobalEvent
import com.huanchengfly.tieba.post.ui.common.windowsizeclass.contentMaxWidth

/**
 * 列表在宽屏下的居中收窄容器。
 *
 * [maxContentWidth] 由窗口尺寸类推导（见 [contentMaxWidth]）：Compact / Medium 返回 null，
 * 列表保持原样铺满；Expanded（平板横屏、桌面窗口）收窄到固定宽度并居中，
 * 避免单列信息流横跨整个窗口。
 */
@Composable
private fun AdaptiveListWidthContainer(
    modifier: Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    val maxWidth: Dp? = LocalWindowSizeClass.current.contentMaxWidth
    if (maxWidth == null) {
        content(modifier)
    } else {
        Box(modifier = modifier, contentAlignment = Alignment.TopCenter) {
            content(
                Modifier
                    .fillMaxHeight()
                    .widthIn(max = maxWidth)
                    .fillMaxWidth()
            )
        }
    }
}

/**
 * 列表统一避让悬浮栏。
 *
 * 页面正文铺满整屏（见 [MyScaffold]），所以「不让最后一条被胶囊压住」只能靠
 * [LocalBarsContentPadding] 换算成 `contentPadding`——**不能**再用 `Modifier.padding`
 * 缩视口，那会让栏所在的那几条永远不显示滚动内容（看起来就是一圈黑边）。
 * 这里默认把两层栏的占位合并进来，页面只需传自己的装饰性 padding。
 *
 * [avoidTopBar] 为 false 时只忽略顶栏占位（start / end / bottom 照旧）：页面若已用一个
 * 固定头部把列表整体推到栏下方，列表自己再避让一次就会多出一整条栏高的空档。
 */
@Composable
private fun barsAwareContentPadding(
    contentPadding: PaddingValues,
    avoidTopBar: Boolean = true,
): PaddingValues {
    val bars = LocalBarsContentPadding.current
    if (bars == PaddingValues(0.dp)) return contentPadding
    val layoutDirection = LocalLayoutDirection.current
    return remember(contentPadding, bars, layoutDirection, avoidTopBar) {
        val barsTop = if (avoidTopBar) bars.calculateTopPadding() else 0.dp
        PaddingValues(
            start = contentPadding.calculateStartPadding(layoutDirection) +
                    bars.calculateStartPadding(layoutDirection),
            top = contentPadding.calculateTopPadding() + barsTop,
            end = contentPadding.calculateEndPadding(layoutDirection) +
                    bars.calculateEndPadding(layoutDirection),
            bottom = contentPadding.calculateBottomPadding() + bars.calculateBottomPadding(),
        )
    }
}

@Composable
fun MyLazyColumn(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    avoidTopBar: Boolean = true,
    reverseLayout: Boolean = false,
    verticalArrangement: Arrangement.Vertical =
        if (!reverseLayout) Arrangement.Top else Arrangement.Bottom,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    flingBehavior: FlingBehavior = ScrollableDefaults.flingBehavior(),
    userScrollEnabled: Boolean = true,
    content: LazyListScope.() -> Unit,
) {
    val shouldLoad = LocalShouldLoad.current
    onGlobalEvent<GlobalEvent.ScrollToTop>(filter = { shouldLoad }) {
        state.animateScrollToItem(0)
    }
    if (!reverseLayout && avoidTopBar) {
        SyncTopBarAtListTop(
            shouldLoad = shouldLoad,
            firstVisibleIndexProvider = { state.firstVisibleItemIndex },
            firstVisibleOffsetProvider = { state.firstVisibleItemScrollOffset },
            listStateKey = state,
        )
    }

    val resolvedContentPadding = barsAwareContentPadding(contentPadding, avoidTopBar)
    AdaptiveListWidthContainer(modifier = modifier) { listModifier ->
        LazyColumn(
            modifier = listModifier,
            state = state,
            contentPadding = resolvedContentPadding,
            reverseLayout = reverseLayout,
            verticalArrangement = verticalArrangement,
            horizontalAlignment = horizontalAlignment,
            flingBehavior = flingBehavior,
            userScrollEnabled = userScrollEnabled,
            content = content
        )
    }
}

@Composable
fun MyLazyVerticalGrid(
    columns: GridCells,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    avoidTopBar: Boolean = true,
    reverseLayout: Boolean = false,
    verticalArrangement: Arrangement.Vertical =
        if (!reverseLayout) Arrangement.Top else Arrangement.Bottom,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    flingBehavior: FlingBehavior = ScrollableDefaults.flingBehavior(),
    userScrollEnabled: Boolean = true,
    content: LazyGridScope.() -> Unit,
) {
    val shouldLoad = LocalShouldLoad.current
    onGlobalEvent<GlobalEvent.ScrollToTop>(filter = { shouldLoad }) {
        state.animateScrollToItem(0)
    }
    if (!reverseLayout && avoidTopBar) {
        SyncTopBarAtListTop(
            shouldLoad = shouldLoad,
            firstVisibleIndexProvider = { state.firstVisibleItemIndex },
            firstVisibleOffsetProvider = { state.firstVisibleItemScrollOffset },
            listStateKey = state,
        )
    }

    val resolvedContentPadding = barsAwareContentPadding(contentPadding, avoidTopBar)
    AdaptiveListWidthContainer(modifier = modifier) { gridModifier ->
        LazyVerticalGrid(
            columns = columns,
            modifier = gridModifier,
            state = state,
            contentPadding = resolvedContentPadding,
            reverseLayout = reverseLayout,
            verticalArrangement = verticalArrangement,
            horizontalArrangement = horizontalArrangement,
            flingBehavior = flingBehavior,
            userScrollEnabled = userScrollEnabled,
            content = content
        )
    }
}

private const val TOP_ZONE_AT_TOP = 0
private const val TOP_ZONE_NEAR_TOP = 1
private const val TOP_ZONE_PAST_TOP = 2

/**
 * 列表回到顶部区域时补全完整顶栏。
 *
 * 双段式顶栏下，列表 `contentPadding.top` 恒等于完整顶栏高度（状态栏 + 标题行 + 次级槽）；
 * 若用户轻缓回滚到首项进入原标题行占位区（`offset <= primaryHeightPx`）或切到已在顶部的页签，
 * 只留第一段次级槽会在次级槽与首条内容间露出一截空白带。这里只在「朝顶部靠近」或「切入激活页」时
 * 补全完整顶栏，向下起滑时不会与收起动画打架。
 */
@Composable
private fun SyncTopBarAtListTop(
    shouldLoad: Boolean,
    firstVisibleIndexProvider: () -> Int,
    firstVisibleOffsetProvider: () -> Int,
    listStateKey: Any,
) {
    val barsAutoHideState = LocalBarsAutoHideState.current ?: return
    val topBarMetrics = LocalTopBarLayoutMetrics.current
    val activeState = rememberUpdatedState(shouldLoad)

    LaunchedEffect(listStateKey, barsAutoHideState, topBarMetrics) {
        var initialized = false
        var prevActive = false
        var prevZone = TOP_ZONE_AT_TOP
        snapshotFlow {
            val primaryPx = topBarMetrics?.primaryHeightPx ?: 0
            val secondaryPx = topBarMetrics?.secondaryHeightPx ?: 0
            val thresholdPx = if (secondaryPx > 0) primaryPx else 0
            val index = firstVisibleIndexProvider()
            val offset = firstVisibleOffsetProvider()
            val zone = when {
                index > 0 -> TOP_ZONE_PAST_TOP
                offset == 0 -> TOP_ZONE_AT_TOP
                offset <= thresholdPx -> TOP_ZONE_NEAR_TOP
                else -> TOP_ZONE_PAST_TOP
            }
            activeState.value to zone
        }
            .distinctUntilChanged()
            .collect { (active, zone) ->
                if (!initialized) {
                    initialized = true
                    prevActive = active
                    prevZone = zone
                    if (active && zone != TOP_ZONE_PAST_TOP && barsAutoHideState.isTopBarNotFullyShown) {
                        barsAutoHideState.show()
                    }
                    return@collect
                }
                val becameActive = active && !prevActive
                val movedCloserToTop = active && zone < prevZone
                if ((becameActive || movedCloserToTop) && zone != TOP_ZONE_PAST_TOP &&
                    barsAutoHideState.isTopBarNotFullyShown
                ) {
                    barsAutoHideState.show()
                }
                prevActive = active
                prevZone = zone
            }
    }
}
