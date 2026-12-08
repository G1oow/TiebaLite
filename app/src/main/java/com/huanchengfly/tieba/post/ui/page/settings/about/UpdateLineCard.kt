package com.huanchengfly.tieba.post.ui.page.settings.about

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.stringPreferencesKey
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.rememberPreferenceAsState
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.widgets.compose.Dialog
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogNegativeButton
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogState
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberDialogState
import com.huanchengfly.tieba.post.update.LineSpeedTestState
import com.huanchengfly.tieba.post.update.UpdateLine
import com.huanchengfly.tieba.post.update.UpdateViewModel
import com.huanchengfly.tieba.post.utils.appPreferences

/**
 * 更新线路卡片（Material 3）。
 *
 * 检查更新与 APK 下载走同一条「偏好」，但各自按能力与测速结果排候选链
 * （见 [com.huanchengfly.tieba.post.update.updateLineChain]）：
 * - 检查更新只能走能代理 api.github.com 的线路；
 * - 下载按实测吞吐排序（只测延迟会选到高延迟低带宽的线路）。
 *
 * 只读偏好展示 + 选中即写 DataStore；[com.huanchengfly.tieba.post.update.UpdateManager]
 * 读的是同一个键 [UpdateLine.PREF_KEY]。本文件是全 M3 的新增区块，AboutPage 其余存量
 * M2 组件按 `docs/plan-m3-migration.md` 阶段 5 处理。
 */
@Composable
fun UpdateLineCard(viewModel: UpdateViewModel) {
    val context = LocalContext.current
    val lineKey = remember { stringPreferencesKey(UpdateLine.PREF_KEY) }
    val lineValue by rememberPreferenceAsState(lineKey, UpdateLine.DEFAULT)
    val currentLine = UpdateLine.parsePreference(lineValue)
    val dialogState = rememberDialogState()
    val speedTestState by viewModel.speedTest.collectAsState()

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(id = R.string.title_update_line),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = ExtendedTheme.colors.text
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(id = autoLabelRes(currentLine)),
                style = MaterialTheme.typography.bodySmall,
                color = ExtendedTheme.colors.textSecondary
            )
        }
        TextButton(onClick = { dialogState.show() }) {
            Text(
                text = stringResource(id = R.string.button_update_line_change),
                color = ExtendedTheme.colors.accent,
                fontSize = 13.sp
            )
        }
    }

    UpdateLineDialog(
        dialogState = dialogState,
        selected = currentLine,
        speedTestState = speedTestState,
        onSelect = { line ->
            context.appPreferences.updateLine = line?.value ?: UpdateLine.AUTO_VALUE
        },
        onSpeedTest = { viewModel.runSpeedTest() }
    )
}

@Composable
private fun UpdateLineDialog(
    dialogState: DialogState,
    selected: UpdateLine?,
    speedTestState: LineSpeedTestState,
    onSelect: (UpdateLine?) -> Unit,
    onSpeedTest: () -> Unit
) {
    val latencyByLine = remember(speedTestState) {
        (speedTestState as? LineSpeedTestState.Done)
            ?.probes
            ?.associate { it.line to it.latencyMs }
            .orEmpty()
    }
    val testing = speedTestState is LineSpeedTestState.Running

    Dialog(
        dialogState = dialogState,
        title = { Text(text = stringResource(id = R.string.title_update_line)) },
        buttons = {
            DialogNegativeButton(text = stringResource(id = R.string.button_cancel))
        }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 测速按钮固定在顶部、不随列表滚动：它是「刷新这份列表」的动作，
            // 放列表末尾时用户得先滚到底才能点，与操作顺序相反。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(id = R.string.summary_update_line_auto),
                    style = MaterialTheme.typography.bodySmall,
                    color = ExtendedTheme.colors.textSecondary,
                    modifier = Modifier.weight(1f)
                )
                if (testing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = ExtendedTheme.colors.accent
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(id = R.string.text_update_line_speed_testing),
                        style = MaterialTheme.typography.bodySmall,
                        color = ExtendedTheme.colors.textSecondary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                } else {
                    TextButton(onClick = onSpeedTest) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = ExtendedTheme.colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(id = R.string.button_update_line_speed_test),
                            color = ExtendedTheme.colors.accent,
                            fontSize = 13.sp
                        )
                    }
                }
            }
            HorizontalDivider(color = ExtendedTheme.colors.text.copy(alpha = 0.12f))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // 自动项：选中即回到「测速选优」
                LineRow(
                    title = stringResource(id = R.string.title_update_line_auto),
                    subtitle = null,
                    trailing = null,
                    selected = selected == null,
                    onClick = {
                        onSelect(null)
                        dismiss()
                    }
                )
                HorizontalDivider(color = ExtendedTheme.colors.text.copy(alpha = 0.12f))
                UpdateLine.entries.forEach { line ->
                    // 没测过时不显示延迟：把「未测速」标成「不可用」会误导用户以为线路坏了。
                    val latencyText = when {
                        testing -> null
                        speedTestState is LineSpeedTestState.Idle -> null
                        else -> latencyByLine[line]?.let { latency ->
                            stringResource(id = R.string.text_update_line_latency, latency.toInt())
                        } ?: stringResource(id = R.string.text_update_line_unavailable)
                    }
                    LineRow(
                        title = stringResource(id = line.labelRes()),
                        subtitle = if (line.proxiesApi) {
                            null
                        } else {
                            stringResource(id = R.string.text_update_line_download_only)
                        },
                        trailing = latencyText,
                        selected = selected == line,
                        onClick = {
                            onSelect(line)
                            dismiss()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun LineRow(
    title: String,
    subtitle: String?,
    trailing: String?,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = if (selected) {
                    ExtendedTheme.colors.accent.copy(alpha = 0.1f)
                } else {
                    Color.Transparent
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = if (selected) ExtendedTheme.colors.accent else ExtendedTheme.colors.text
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = ExtendedTheme.colors.textSecondary
                )
            }
        }
        if (trailing != null) {
            Text(
                text = trailing,
                style = MaterialTheme.typography.bodySmall,
                color = ExtendedTheme.colors.textSecondary
            )
        }
        Box(modifier = Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = stringResource(id = R.string.desc_checked),
                    tint = ExtendedTheme.colors.accent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/** 线路显示名；新增线路时这里与 strings.xml 一起加。 */
private fun UpdateLine.labelRes(): Int = when (this) {
    UpdateLine.EDGEONE -> R.string.title_update_line_edgeone
    UpdateLine.GH_PROXY -> R.string.title_update_line_gh_proxy
    UpdateLine.WGET_LA -> R.string.title_update_line_wget_la
    UpdateLine.MONLOR -> R.string.title_update_line_monlor
    UpdateLine.DDAYH -> R.string.title_update_line_ddayh
    UpdateLine.GH_053000 -> R.string.title_update_line_ghproxy_053000
    UpdateLine.GH_PROXY_COM -> R.string.title_update_line_gh_proxy_com
    UpdateLine.DIRECT -> R.string.title_update_line_direct
}

/** 自动项没有对应枚举，单独给一个显示名。 */
private fun autoLabelRes(line: UpdateLine?): Int =
    line?.labelRes() ?: R.string.title_update_line_auto
