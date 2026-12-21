package com.huanchengfly.tieba.post.ui.page.hottopic.detail

import androidx.compose.runtime.Stable
import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.AgreeBean
import com.huanchengfly.tieba.post.api.models.TopicRelateThreadBean
import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.api.models.protos.updateAgreeStatus
import com.huanchengfly.tieba.post.api.models.toThreadInfo
import com.huanchengfly.tieba.post.arch.BaseViewModel
import com.huanchengfly.tieba.post.arch.ImmutableHolder
import com.huanchengfly.tieba.post.arch.PartialChange
import com.huanchengfly.tieba.post.arch.PartialChangeProducer
import com.huanchengfly.tieba.post.arch.UiEvent
import com.huanchengfly.tieba.post.arch.UiIntent
import com.huanchengfly.tieba.post.arch.UiState
import com.huanchengfly.tieba.post.arch.wrapImmutable
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flatMapConcat
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import javax.inject.Inject

/**
 * 话题相关贴页（热榜 / 话题榜点进来就是这里）。
 *
 * 数据来自网页版话题聚合页的「吧友热议」接口，按话题 ID 取贴，替代此前「拿话题名去搜贴」的做法
 * —— 搜索走的是全文匹配，热门话题名往往是概括性短语，命中结果常和话题无关（#34）。
 */
@Stable
@HiltViewModel
class TopicRelateThreadViewModel @Inject constructor() :
    BaseViewModel<TopicRelateThreadUiIntent, TopicRelateThreadPartialChange, TopicRelateThreadUiState, UiEvent>() {
    override fun createInitialState(): TopicRelateThreadUiState = TopicRelateThreadUiState()

    override fun createPartialChangeProducer(): PartialChangeProducer<TopicRelateThreadUiIntent, TopicRelateThreadPartialChange, TopicRelateThreadUiState> =
        TopicRelateThreadPartialChangeProducer

    private object TopicRelateThreadPartialChangeProducer :
        PartialChangeProducer<TopicRelateThreadUiIntent, TopicRelateThreadPartialChange, TopicRelateThreadUiState> {
        @OptIn(ExperimentalCoroutinesApi::class)
        override fun toPartialChangeFlow(intentFlow: Flow<TopicRelateThreadUiIntent>): Flow<TopicRelateThreadPartialChange> =
            merge(
                intentFlow.filterIsInstance<TopicRelateThreadUiIntent.Load>()
                    .flatMapLatest { it.producePartialChange() },
                intentFlow.filterIsInstance<TopicRelateThreadUiIntent.LoadMore>()
                    .flatMapConcat { it.producePartialChange() },
                intentFlow.filterIsInstance<TopicRelateThreadUiIntent.Agree>()
                    .flatMapConcat { it.producePartialChange() },
            )

        private fun TopicRelateThreadUiIntent.Load.producePartialChange(): Flow<TopicRelateThreadPartialChange.Load> =
            TiebaApi.getInstance()
                .topicRelateThreadFlow(topicId, topicName, page = 1, sortType = sortType)
                .map<TopicRelateThreadBean, TopicRelateThreadPartialChange.Load> { bean ->
                    TopicRelateThreadPartialChange.Load.Success(
                        topicId = topicId,
                        topicName = topicName,
                        sortType = sortType,
                        data = bean.data?.threadList.orEmpty().map { it.toThreadInfo() },
                        hasMore = bean.data?.hasMore == true,
                    )
                }
                .onStart { emit(TopicRelateThreadPartialChange.Load.Start) }
                .catch { emit(TopicRelateThreadPartialChange.Load.Failure(it)) }

        private fun TopicRelateThreadUiIntent.LoadMore.producePartialChange(): Flow<TopicRelateThreadPartialChange.LoadMore> =
            TiebaApi.getInstance()
                .topicRelateThreadFlow(topicId, topicName, page = page, sortType = sortType)
                .map<TopicRelateThreadBean, TopicRelateThreadPartialChange.LoadMore> { bean ->
                    TopicRelateThreadPartialChange.LoadMore.Success(
                        data = bean.data?.threadList.orEmpty().map { it.toThreadInfo() },
                        page = page,
                        hasMore = bean.data?.hasMore == true,
                    )
                }
                .onStart { emit(TopicRelateThreadPartialChange.LoadMore.Start) }
                .catch { emit(TopicRelateThreadPartialChange.LoadMore.Failure(it)) }

        private fun TopicRelateThreadUiIntent.Agree.producePartialChange(): Flow<TopicRelateThreadPartialChange.Agree> =
            TiebaApi.getInstance()
                .opAgreeFlow(threadId.toString(), postId.toString(), hasAgree, objType = 3)
                .map<AgreeBean, TopicRelateThreadPartialChange.Agree> {
                    TopicRelateThreadPartialChange.Agree.Success(threadId, hasAgree xor 1)
                }
                .onStart { emit(TopicRelateThreadPartialChange.Agree.Start(threadId, hasAgree xor 1)) }
                .catch { emit(TopicRelateThreadPartialChange.Agree.Failure(threadId, hasAgree, it)) }
    }
}

sealed interface TopicRelateThreadUiIntent : UiIntent {
    data class Load(
        val topicId: Long,
        val topicName: String,
        val sortType: Int = TopicRelateSortType.HOT,
    ) : TopicRelateThreadUiIntent

    data class LoadMore(
        val topicId: Long,
        val topicName: String,
        val page: Int,
        val sortType: Int,
    ) : TopicRelateThreadUiIntent

    data class Agree(
        val threadId: Long,
        val postId: Long,
        val hasAgree: Int,
    ) : TopicRelateThreadUiIntent
}

sealed interface TopicRelateThreadPartialChange : PartialChange<TopicRelateThreadUiState> {
    sealed class Load : TopicRelateThreadPartialChange {
        override fun reduce(oldState: TopicRelateThreadUiState): TopicRelateThreadUiState =
            when (this) {
                Start -> oldState.copy(isRefreshing = true, error = null)
                is Success -> oldState.copy(
                    isRefreshing = false,
                    isLoadingMore = false,
                    error = null,
                    topicId = topicId,
                    topicName = topicName,
                    sortType = sortType,
                    data = data.wrapImmutable(),
                    currentPage = 1,
                    hasMore = hasMore,
                )

                is Failure -> oldState.copy(
                    isRefreshing = false,
                    isLoadingMore = false,
                    error = error.wrapImmutable(),
                )
            }

        data object Start : Load()

        data class Success(
            val topicId: Long,
            val topicName: String,
            val sortType: Int,
            val data: List<ThreadInfo>,
            val hasMore: Boolean,
        ) : Load()

        data class Failure(val error: Throwable) : Load()
    }

    sealed class LoadMore : TopicRelateThreadPartialChange {
        override fun reduce(oldState: TopicRelateThreadUiState): TopicRelateThreadUiState =
            when (this) {
                Start -> oldState.copy(isLoadingMore = true, error = null)
                is Success -> oldState.copy(
                    isLoadingMore = false,
                    error = null,
                    data = (oldState.data.map { it.get() } + data).wrapImmutable(),
                    currentPage = page,
                    hasMore = hasMore,
                )

                is Failure -> oldState.copy(isLoadingMore = false, error = error.wrapImmutable())
            }

        data object Start : LoadMore()

        data class Success(
            val data: List<ThreadInfo>,
            val page: Int,
            val hasMore: Boolean,
        ) : LoadMore()

        data class Failure(val error: Throwable) : LoadMore()
    }

    sealed class Agree private constructor() : TopicRelateThreadPartialChange {
        private fun List<ImmutableHolder<ThreadInfo>>.updateAgreeStatus(
            threadId: Long,
            hasAgree: Int,
        ): ImmutableList<ImmutableHolder<ThreadInfo>> = map {
            val threadInfo = it.get()
            if (threadInfo.threadId == threadId) {
                threadInfo.updateAgreeStatus(hasAgree).wrapImmutable()
            } else {
                it
            }
        }.toImmutableList()

        override fun reduce(oldState: TopicRelateThreadUiState): TopicRelateThreadUiState =
            when (this) {
                is Start -> oldState.copy(data = oldState.data.updateAgreeStatus(threadId, hasAgree))
                is Success -> oldState.copy(data = oldState.data.updateAgreeStatus(threadId, hasAgree))
                is Failure -> oldState.copy(data = oldState.data.updateAgreeStatus(threadId, hasAgree))
            }

        data class Start(
            val threadId: Long,
            val hasAgree: Int,
        ) : Agree()

        data class Success(
            val threadId: Long,
            val hasAgree: Int,
        ) : Agree()

        data class Failure(
            val threadId: Long,
            val hasAgree: Int,
            val error: Throwable,
        ) : Agree()
    }
}

data class TopicRelateThreadUiState(
    val isRefreshing: Boolean = true,
    val isLoadingMore: Boolean = false,
    val error: ImmutableHolder<Throwable>? = null,
    val topicId: Long = 0L,
    val topicName: String = "",
    val sortType: Int = TopicRelateSortType.HOT,
    val data: ImmutableList<ImmutableHolder<ThreadInfo>> = persistentListOf(),
    val currentPage: Int = 1,
    val hasMore: Boolean = false,
) : UiState

object TopicRelateSortType {
    /** 网页版「最热」 */
    const val HOT = 1

    /** 网页版「最新」 */
    const val NEWEST = 2
}
