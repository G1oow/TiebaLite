package com.huanchengfly.tieba.post.update

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme

/**
 * 发版说明的 markdown 排版渲染（更新弹窗与关于页卡片共用）。
 *
 * 版式：标题按层级加粗缩小、段落正文、列表悬挂缩进、引用左侧竖线、代码块等宽底衬、
 * 分隔线细线；行内样式走 [AnnotatedString]。链接只做样式标记，不响应点击——弹窗里的
 * 主要动作是「立即更新」，不需要再叠一层跳转。
 *
 * 弹窗的 content 槽是普通 Column（Dialogs.kt），自己限高滚动，避免长日志把弹窗顶出屏幕。
 */
@Composable
fun UpdateChangelog(
    release: GitHubRelease,
    modifier: Modifier = Modifier,
) {
    val blocks = remember(release.body) { release.changelogBlocks }
    val fallback = remember(release.body, release.name) {
        release.summary().takeIf { it.isNotEmpty() && it != release.name && it != release.tagName }
    }
    if (blocks.isEmpty() && fallback == null) {
        return
    }

    // 高度取屏幕的 45% 且不超过 320dp：竖屏够看完整说明，横屏（或小屏）也不会把弹窗撑爆。
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val maxHeight = (screenHeight * 0.45f).coerceAtMost(320.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (blocks.isEmpty()) {
            Text(
                text = fallback.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 14.sp,
                color = ExtendedTheme.colors.textSecondary,
            )
        } else {
            blocks.forEach { block -> ChangelogBlock(block = block) }
        }
    }
}

@Composable
private fun ChangelogBlock(block: MarkdownBlock) {
    val textColor = ExtendedTheme.colors.text
    val secondaryColor = ExtendedTheme.colors.textSecondary
    when (block) {
        is MarkdownBlock.Heading -> Text(
            text = block.spans.toAnnotatedString(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            fontSize = when (block.level) {
                1 -> 17.sp
                2 -> 15.sp
                else -> 14.sp
            },
            color = textColor,
        )

        is MarkdownBlock.Paragraph -> Text(
            text = block.spans.toAnnotatedString(),
            style = MaterialTheme.typography.bodyMedium,
            fontSize = 14.sp,
            color = secondaryColor,
        )

        is MarkdownBlock.ListItem -> Row(
            modifier = Modifier.padding(start = (block.indent * 12).dp)
        ) {
            Text(
                text = if (block.ordered) block.marker else "•",
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 14.sp,
                color = secondaryColor,
                modifier = Modifier.width(16.dp),
            )
            Spacer(modifier = Modifier.width(2.dp))
            Text(
                text = block.spans.toAnnotatedString(),
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 14.sp,
                color = textColor,
                modifier = Modifier.weight(1f),
            )
        }

        is MarkdownBlock.Quote -> Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(secondaryColor.copy(alpha = 0.5f), RoundedCornerShape(2.dp))
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = block.spans.toAnnotatedString(),
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 14.sp,
                color = secondaryColor,
                modifier = Modifier.weight(1f),
            )
        }

        is MarkdownBlock.Code -> Text(
            text = block.text,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            color = secondaryColor,
            modifier = Modifier
                .fillMaxWidth()
                .background(ExtendedTheme.colors.chip, RoundedCornerShape(6.dp))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
        )

        MarkdownBlock.Divider -> Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(ExtendedTheme.colors.divider)
        )
    }
}

@Composable
private fun List<MarkdownSpan>.toAnnotatedString(): AnnotatedString {
    val linkColor = ExtendedTheme.colors.accent
    val codeBackground = ExtendedTheme.colors.chip
    return remember(this, linkColor, codeBackground) {
        buildAnnotatedString {
            forEach { span ->
                withStyle(
                    SpanStyle(
                        color = if (span.link != null) linkColor else Color.Unspecified,
                        fontWeight = if (span.bold) FontWeight.Bold else null,
                        fontStyle = if (span.italic) FontStyle.Italic else null,
                        fontFamily = if (span.code) FontFamily.Monospace else null,
                        textDecoration = when {
                            span.strike -> TextDecoration.LineThrough
                            span.link != null -> TextDecoration.Underline
                            else -> null
                        },
                        background = if (span.code) codeBackground else Color.Unspecified,
                    )
                ) {
                    append(span.text)
                }
            }
        }
    }
}
