package com.huanchengfly.tieba.post.update

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme

/**
 * 更新弹窗 / 关于页内联卡片共享的更新说明渲染（版本名 + markdown 排版的完整说明）。
 */
@Composable
fun UpdateReleaseContent(release: GitHubRelease) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = release.name.ifEmpty { release.tagName },
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            color = ExtendedTheme.colors.text
        )
        UpdateChangelog(
            release = release,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

/**
 * 下载进度条（Downloading 状态共用）。
 */
@Composable
fun UpdateDownloadProgress(downloaded: Long, total: Long) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (total > 0) {
            val progress = (downloaded.toFloat() / total).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp),
                color = ExtendedTheme.colors.accent,
                trackColor = ExtendedTheme.colors.text.copy(alpha = 0.1f)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "${formatBytes(downloaded)} / ${formatBytes(total)}",
                style = MaterialTheme.typography.bodySmall,
                color = ExtendedTheme.colors.textSecondary,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        } else {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp),
                color = ExtendedTheme.colors.accent,
                trackColor = ExtendedTheme.colors.text.copy(alpha = 0.1f)
            )
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "%.1f KB".format(kb)
    val mb = kb / 1024.0
    return "%.1f MB".format(mb)
}
