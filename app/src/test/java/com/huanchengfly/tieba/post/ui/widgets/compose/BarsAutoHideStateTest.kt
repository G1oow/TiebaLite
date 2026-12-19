package com.huanchengfly.tieba.post.ui.widgets.compose

import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BarsAutoHideStateTest {

    private class ImmediateFrameClock : MonotonicFrameClock {
        private var timeNanos = 0L

        override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R {
            // 每帧推进 500ms，超过 220ms tween 时长，使 Animatable 立即落到目标值。
            timeNanos += 500_000_000L
            return onFrame(timeNanos)
        }
    }

    private fun withState(block: suspend (BarsAutoHideState, suspend () -> Unit) -> Unit) = runBlocking {
        val clock = ImmediateFrameClock()
        val job = SupervisorJob()
        val scope = CoroutineScope(coroutineContext + job + clock)
        val state = BarsAutoHideState(
            scope = scope,
            hideThresholdPx = 24f,
            showThresholdPx = 72f,
            fullShowDragThresholdPx = 220f,
            fullShowVelocityPx = 1800f,
        )
        val settle: suspend () -> Unit = {
            repeat(6) { yield() }
        }
        try {
            block(state, settle)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun normalPullDownFromHiddenRevealsSecondaryStageOnlyAndBottomBar() = withState { state, settle ->
        // 向下阅读收起全部栏
        state.onScroll(-30f)
        settle()
        assertEquals(1f, state.hiddenFraction, 0.001f)
        assertEquals(1f, state.topBarHiddenFraction, 0.001f)
        assertEquals(1f, state.topBarPrimaryHiddenFraction, 0.001f)

        // 轻微回滚不超过 72px 仍保持完全隐藏
        state.onScroll(50f, source = NestedScrollSource.UserInput)
        settle()
        assertEquals(1f, state.topBarHiddenFraction, 0.001f)
        assertEquals(1f, state.topBarPrimaryHiddenFraction, 0.001f)

        // 正常浏览幅度下滑越过 72px（合计 90px < 220px）：底栏与顶栏次级槽展开，主标题行保持隐藏
        state.onScroll(40f, source = NestedScrollSource.UserInput)
        settle()
        assertEquals(0f, state.hiddenFraction, 0.001f)
        assertEquals(0f, state.topBarHiddenFraction, 0.001f)
        assertEquals(1f, state.topBarPrimaryHiddenFraction, 0.001f)
        assertTrue(state.isTopBarNotFullyShown)
    }

    @Test
    fun flingCoastAndRepeatedGentlePullsStayInSecondaryStage() = withState { state, settle ->
        state.onScroll(-30f)
        settle()

        // 第一次轻缓下拉 90px，并以普通速度（800 < 1800）松手
        state.onScroll(90f, source = NestedScrollSource.UserInput)
        state.onPreFling(Velocity(0f, 800f))
        // 惯性滑行 300px（SideEffect）不应把顶栏误展开到完整形态
        state.onScroll(150f, source = NestedScrollSource.SideEffect)
        state.onScroll(150f, source = NestedScrollSource.SideEffect)
        settle()
        assertEquals(0f, state.topBarHiddenFraction, 0.001f)
        assertEquals(1f, state.topBarPrimaryHiddenFraction, 0.001f)

        // 第二、三次独立轻缓下拉（每次 120px < 220px）仍停留在第一段
        repeat(2) {
            state.onScroll(120f, source = NestedScrollSource.UserInput)
            state.onPreFling(Velocity(0f, 900f))
        }
        settle()
        assertEquals(0f, state.topBarHiddenFraction, 0.001f)
        assertEquals(1f, state.topBarPrimaryHiddenFraction, 0.001f)
    }

    @Test
    fun continuousLongDragExpandsToFullTopBar() = withState { state, settle ->
        state.onScroll(-30f)
        settle()

        // 单次持续手指下拉：先在 80px 进入第一段，继续拖至 230px 展开完整顶栏
        state.onScroll(80f, source = NestedScrollSource.UserInput)
        settle()
        assertEquals(0f, state.topBarHiddenFraction, 0.001f)
        assertEquals(1f, state.topBarPrimaryHiddenFraction, 0.001f)

        state.onScroll(150f, source = NestedScrollSource.UserInput)
        settle()
        assertEquals(0f, state.topBarHiddenFraction, 0.001f)
        assertEquals(0f, state.topBarPrimaryHiddenFraction, 0.001f)
        assertFalse(state.isTopBarNotFullyShown)
    }

    @Test
    fun forcefulDownwardFlingExpandsToFullTopBarAndIgnoresHorizontalSwipe() = withState { state, settle ->
        state.onScroll(-30f)
        settle()

        // 横向主导的斜滑不应误触发完整顶栏
        state.onPreFling(Velocity(x = 2500f, y = 2000f))
        settle()
        assertEquals(1f, state.topBarHiddenFraction, 0.001f)
        assertEquals(1f, state.topBarPrimaryHiddenFraction, 0.001f)

        // 纵向用力下拉（y >= 1800 且 y > |x|）：直接展开完整顶栏
        state.onPreFling(Velocity(x = 200f, y = 2000f))
        settle()
        assertEquals(0f, state.hiddenFraction, 0.001f)
        assertEquals(0f, state.topBarHiddenFraction, 0.001f)
        assertEquals(0f, state.topBarPrimaryHiddenFraction, 0.001f)
    }

    @Test
    fun overscrollAtTopExpandsToFullTopBar() = withState { state, settle ->
        state.onScroll(-30f)
        settle()
        state.onScroll(80f, source = NestedScrollSource.UserInput)
        settle()
        assertEquals(1f, state.topBarPrimaryHiddenFraction, 0.001f)

        // 触顶继续下拉（availableY > 0）补全完整顶栏
        state.onScroll(consumedY = 0f, availableY = 12f, source = NestedScrollSource.UserInput)
        settle()
        assertEquals(0f, state.topBarHiddenFraction, 0.001f)
        assertEquals(0f, state.topBarPrimaryHiddenFraction, 0.001f)
    }

    @Test
    fun pinnedTopBarAlwaysReportsFullVisibleAndNestedScrollNeverConsumes() = withState { state, settle ->
        state.topBarPinned = true
        val postConsumed = state.nestedScrollConnection.onPostScroll(
            consumed = Offset(0f, -40f),
            available = Offset.Zero,
            source = NestedScrollSource.UserInput,
        )
        val preFlingConsumed = state.nestedScrollConnection.onPreFling(Velocity(0f, 2400f))
        settle()

        assertEquals(Offset.Zero, postConsumed)
        assertEquals(Velocity.Zero, preFlingConsumed)
        assertEquals(0f, state.topBarHiddenFraction, 0.001f)
        assertEquals(0f, state.topBarPrimaryHiddenFraction, 0.001f)
        assertFalse(state.isTopBarNotFullyShown)
    }
}
