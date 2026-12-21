package com.huanchengfly.tieba.post.ui.page.hottopic.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.arch.collectPartialAsState
import com.huanchengfly.tieba.post.arch.pageViewModel
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.widgets.compose.BackNavigationIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.ErrorScreen
import com.huanchengfly.tieba.post.ui.widgets.compose.FeedCard
import com.huanchengfly.tieba.post.ui.widgets.compose.LazyLoad
import com.huanchengfly.tieba.post.ui.widgets.compose.LoadMoreLayout
import com.huanchengfly.tieba.post.ui.widgets.compose.MyLazyColumn
import com.huanchengfly.tieba.post.ui.widgets.compose.MyScaffold
import com.huanchengfly.tieba.post.ui.widgets.compose.PullRefresh
import com.huanchengfly.tieba.post.ui.widgets.compose.SegmentedTab
import com.huanchengfly.tieba.post.ui.widgets.compose.SegmentedTabRow
import com.huanchengfly.tieba.post.ui.widgets.compose.TitleCentredToolbar
import com.huanchengfly.tieba.post.ui.widgets.compose.states.StateScreen
import kotlinx.collections.immutable.persistentListOf

/**
 * 话题相关贴页：热榜 / 话题榜条目点进来的落地页。
 *
 * 这里列的是服务端按话题标记归到该话题下的贴子（网页版话题聚合页的「吧友热议」），
 * 不再拿话题名去搜贴 —— 搜索是全文匹配，热门话题名多为概括性短语，命中结果常和话题无关（#34）。
 */
@Composable
fun TopicRelateThreadPage(
    topicId: Long,
    topicName: String,
    navigator: NavHostController,
    viewModel: TopicRelateThreadViewModel = pageViewModel(),
) {
    LazyLoad(loaded = viewModel.initialized) {
        viewModel.send(TopicRelateThreadUiIntent.Load(topicId, topicName))
        viewModel.initialized = true
    }
    val isRefreshing by viewModel.uiState.collectPartialAsState(
        prop1 = TopicRelateThreadUiState::isRefreshing,
        initial = true
    )
    val isLoadingMore by viewModel.uiState.collectPartialAsState(
        prop1 = TopicRelateThreadUiState::isLoadingMore,
        initial = false
    )
    val error by viewModel.uiState.collectPartialAsState(
        prop1 = TopicRelateThreadUiState::error,
        initial = null
    )
    val data by viewModel.uiState.collectPartialAsState(
        prop1 = TopicRelateThreadUiState::data,
        initial = persistentListOf()
    )
    val currentPage by viewModel.uiState.collectPartialAsState(
        prop1 = TopicRelateThreadUiState::currentPage,
        initial = 1
    )
    val hasMore by viewModel.uiState.collectPartialAsState(
        prop1 = TopicRelateThreadUiState::hasMore,
        initial = false
    )
    val sortType by viewModel.uiState.collectPartialAsState(
        prop1 = TopicRelateThreadUiState::sortType,
        initial = TopicRelateSortType.HOT
    )
    val loadedTopicName by viewModel.uiState.collectPartialAsState(
        prop1 = TopicRelateThreadUiState::topicName,
        initial = topicName
    )
    val reload: () -> Unit = {
        viewModel.send(TopicRelateThreadUiIntent.Load(topicId, topicName, sortType))
    }

    val lazyListState = rememberLazyListState()

    MyScaffold(
        backgroundColor = Color.Transparent,
        topBar = {
            TitleCentredToolbar(
                title = {
                    Text(
                        text = loadedTopicName.ifBlank { stringResource(id = R.string.hot_topic_rank) },
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    BackNavigationIcon(onBackPressed = { navigator.popBackStack() })
                },
            ) {
                // 固定次级槽高度 50dp：与「动态 / 搜索」页签槽一致，
                // 避免顶栏高度随内容变化导致列表 contentPadding 重算、正文上下跳动。
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    SegmentedTabRow(
                        selectedTabIndex = if (sortType == TopicRelateSortType.HOT) 0 else 1,
                        onPrimarySurface = true,
                        contentColor = ExtendedTheme.colors.onTopBar,
                        equalWidth = true,
                        minTabWidth = 72.dp,
                        modifier = Modifier.align(Alignment.Center),
                    ) {
                        SegmentedTab(
                            selected = sortType == TopicRelateSortType.HOT,
                            onClick = {
                                if (sortType != TopicRelateSortType.HOT) {
                                    viewModel.send(
                                        TopicRelateThreadUiIntent.Load(
                                            topicId = topicId,
                                            topicName = topicName,
                                            sortType = TopicRelateSortType.HOT,
                                        )
                                    )
                                }
                            },
                        ) {
                            Text(text = stringResource(id = R.string.topic_relate_sort_hot), maxLines = 1)
                        }
                        SegmentedTab(
                            selected = sortType == TopicRelateSortType.NEWEST,
                            onClick = {
                                if (sortType != TopicRelateSortType.NEWEST) {
                                    viewModel.send(
                                        TopicRelateThreadUiIntent.Load(
                                            topicId = topicId,
                                            topicName = topicName,
                                            sortType = TopicRelateSortType.NEWEST,
                                        )
                                    )
                                }
                            },
                        ) {
                            Text(text = stringResource(id = R.string.topic_relate_sort_newest), maxLines = 1)
                        }
                    }
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { _ ->
        StateScreen(
            modifier = Modifier.fillMaxSize(),
            isEmpty = data.isEmpty(),
            isError = error != null,
            isLoading = isRefreshing,
            onReload = reload,
            errorScreen = {
                ErrorScreen(error = error?.get())
            },
        ) {
            PullRefresh(
                refreshing = isRefreshing,
                onRefresh = reload,
            ) {
                LoadMoreLayout(
                    isLoading = isLoadingMore,
                    onLoadMore = {
                        viewModel.send(
                            TopicRelateThreadUiIntent.LoadMore(
                                topicId = topicId,
                                topicName = topicName,
                                page = currentPage + 1,
                                sortType = sortType,
                            )
                        )
                    },
                    loadEnd = !hasMore,
                    lazyListState = lazyListState,
                ) {
                    MyLazyColumn(
                        state = lazyListState,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 8.dp),
                    ) {
                        itemsIndexed(
                            items = data,
                            key = { _, item -> "TopicRelate_${item.get { threadId }}" },
                        ) { _, item ->
                            FeedCard(
                                item = item,
                                onClick = { threadInfo ->
                                    navigator.navigate("thread/${threadInfo.threadId}")
                                },
                                onClickReply = { threadInfo ->
                                    navigator.navigate("thread/${threadInfo.threadId}")
                                },
                                onAgree = { threadInfo ->
                                    viewModel.send(
                                        TopicRelateThreadUiIntent.Agree(
                                            threadId = threadInfo.threadId,
                                            postId = threadInfo.firstPostId,
                                            hasAgree = threadInfo.agree?.hasAgree ?: 0,
                                        )
                                    )
                                },
                                onClickForum = { forum ->
                                    navigator.navigate("forum/${forum.name}")
                                },
                                onClickUser = { user ->
                                    navigator.navigate("user/${user.id}")
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
