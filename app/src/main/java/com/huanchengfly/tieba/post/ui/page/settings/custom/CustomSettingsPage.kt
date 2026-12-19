package com.huanchengfly.tieba.post.ui.page.settings.custom

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Brightness2
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FontDownload
import androidx.compose.material.icons.outlined.FormatColorFill
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Upcoming
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.activities.AppFontSizeActivity
import com.huanchengfly.tieba.post.dataStore
import com.huanchengfly.tieba.post.goToActivity
import com.huanchengfly.tieba.post.rememberPreferenceAsState
import com.huanchengfly.tieba.post.ui.common.prefs.PrefsScreen
import com.huanchengfly.tieba.post.ui.common.prefs.widgets.ListPref
import com.huanchengfly.tieba.post.ui.common.prefs.widgets.SwitchPref
import com.huanchengfly.tieba.post.ui.common.prefs.widgets.TextPref
import com.huanchengfly.tieba.post.ui.page.settings.LeadingIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.AvatarIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.BackNavigationIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.MyScaffold
import com.huanchengfly.tieba.post.ui.widgets.compose.Sizes
import com.huanchengfly.tieba.post.ui.widgets.compose.TitleCentredToolbar
import com.huanchengfly.tieba.post.utils.AppIconUtil
import com.huanchengfly.tieba.post.utils.LauncherIcons
import com.huanchengfly.tieba.post.utils.RefreshRateUtil
import com.huanchengfly.tieba.post.utils.ThemeUtil
import androidx.navigation.NavHostController
import kotlinx.collections.immutable.persistentListOf

@OptIn(ExperimentalMaterialApi::class, ExperimentalComposeUiApi::class)
@Composable
fun CustomSettingsPage(
    navigator: NavHostController
) {
    val context = LocalContext.current
    MyScaffold(
        backgroundColor = Color.Transparent,
        topBar = {
            TitleCentredToolbar(
                title = {
                    Text(
                        text = stringResource(id = R.string.title_settings_custom),
                        fontWeight = FontWeight.Bold, style = MaterialTheme.typography.h6
                    )
                },
                navigationIcon = {
                    BackNavigationIcon(onBackPressed = { navigator.popBackStack() })
                }
            )
        },
    ) { paddingValues ->
        PrefsScreen(
            dataStore = context.dataStore,
            dividerThickness = 0.dp,
            modifier = Modifier
                .fillMaxSize(),
        ) {
            prefsItem {
                TextPref(
                    title = stringResource(id = R.string.title_custom_font_size),
                    leadingIcon = {
                        LeadingIcon {
                            AvatarIcon(
                                icon = Icons.Outlined.FontDownload,
                                size = Sizes.Small,
                                contentDescription = null,
                            )
                        }
                    },
                    onClick = {
                        context.goToActivity<AppFontSizeActivity>()
                    }
                )
            }
            prefsItem {
                val darkThemeValues = stringArrayResource(id = R.array.dark_theme_values)
                val darkThemeNames = stringArrayResource(id = R.array.dark_theme_names)
                ListPref(
                    key = "dark_theme",
                    title = stringResource(id = R.string.settings_night_mode),
                    defaultValue = ThemeUtil.THEME_AMOLED_DARK,
                    leadingIcon = {
                        LeadingIcon {
                            AvatarIcon(
                                icon = Icons.Outlined.Brightness2,
                                size = Sizes.Small,
                                contentDescription = null,
                            )
                        }
                    },
                    entries = darkThemeValues.associateWith { value ->
                        darkThemeNames[darkThemeValues.indexOf(
                            value
                        )]
                    },
                    useSelectedAsSummary = true,
                )
            }
            prefsItem {
                ListPref(
                    key = "app_icon",
                    title = stringResource(id = R.string.settings_app_icon),
                    defaultValue = LauncherIcons.DEFAULT_ICON,
                    leadingIcon = {
                        LeadingIcon {
                            AvatarIcon(
                                icon = Icons.Outlined.Apps,
                                size = Sizes.Small,
                                contentDescription = null,
                            )
                        }
                    },
                    entries = mapOf(
                        LauncherIcons.NEW_ICON to "新图标",
                        LauncherIcons.NEW_ICON_INVERT to "新图标（反色）",
                        LauncherIcons.OLD_ICON to "旧图标",
                    ),
                    icons = mapOf(
                        LauncherIcons.NEW_ICON to {
                            Image(
                                painter = rememberDrawablePainter(
                                    drawable = LocalContext.current.getDrawable(
                                        R.drawable.ic_launcher_new_round
                                    )
                                ),
                                contentDescription = "新图标",
                                modifier = Modifier.size(Sizes.Medium)
                            )
                        },
                        LauncherIcons.NEW_ICON_INVERT to {
                            Image(
                                painter = rememberDrawablePainter(
                                    drawable = LocalContext.current.getDrawable(
                                        R.drawable.ic_launcher_new_invert_round
                                    )
                                ),
                                contentDescription = "新图标（反色）",
                                modifier = Modifier.size(Sizes.Medium)
                            )
                        },
                        LauncherIcons.OLD_ICON to {
                            Image(
                                painter = rememberDrawablePainter(
                                    drawable = LocalContext.current.getDrawable(
                                        R.drawable.ic_launcher_round
                                    )
                                ),
                                contentDescription = "旧图标",
                                modifier = Modifier.size(Sizes.Medium)
                            )
                        },
                    ),
                    onValueChange = { AppIconUtil.setIcon(icon = it) },
                    useSelectedAsSummary = true,
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                prefsItem {
                    val supportThemedIcons = remember {
                        persistentListOf(
                            LauncherIcons.NEW_ICON,
//                            LauncherIcons.NEW_ICON_INVERT,
                        )
                    }
                    val currentLauncherIcon by rememberPreferenceAsState(
                        key = stringPreferencesKey("app_icon"),
                        defaultValue = LauncherIcons.NEW_ICON
                    )
                    val isCurrentSupportThemedIcon by remember {
                        derivedStateOf {
                            supportThemedIcons.contains(currentLauncherIcon)
                        }
                    }
                    SwitchPref(
                        key = "useThemedIcon",
                        title = stringResource(id = R.string.title_settings_use_themed_icon),
                        defaultChecked = false,
                        enabled = isCurrentSupportThemedIcon,
                        leadingIcon = {
                            LeadingIcon {
                                AvatarIcon(
                                    icon = Icons.Outlined.ColorLens,
                                    size = Sizes.Small,
                                    contentDescription = null,
                                )
                            }
                        },
                        onCheckedChange = {
                            AppIconUtil.setIcon(isThemed = it)
                        },
                        summary = stringResource(id = R.string.tip_settings_use_themed_icon_summary_not_supported).takeUnless { isCurrentSupportThemedIcon },
                    )
                }
            }
            prefsItem {
                SwitchPref(
                    key = "follow_system_night",
                    title = stringResource(id = R.string.title_settings_follow_system_night),
                    defaultChecked = true,
                ) {
                    LeadingIcon {
                        AvatarIcon(
                            icon = Icons.Outlined.BrightnessAuto,
                            size = Sizes.Small,
                            contentDescription = null,
                        )
                    }
                }
            }
            prefsItem {
                ListPref(
                    key = "content_density",
                    title = "内容密度",
                    defaultValue = "1",
                    useSelectedAsSummary = true,
                    summary = "调整页面间距和内容密度",
                    leadingIcon = {
                        LeadingIcon {
                            AvatarIcon(
                                icon = Icons.Outlined.ViewAgenda,
                                size = Sizes.Small,
                                contentDescription = null,
                            )
                        }
                    },
                    entries = mapOf(
                        "0" to "紧凑 - 更多内容",
                        "1" to "标准 - 默认",
                        "2" to "舒适 - 宽松间距",
                    ),
                    onValueChange = {},
                )
            }
            prefsItem {
                SwitchPref(
                    key = "status_bar_darker",
                    title = stringResource(id = R.string.title_settings_status_bar_darker),
                    summary = stringResource(id = R.string.summary_settings_status_bar_darker),
                    defaultChecked = true,
                ) {
                    LeadingIcon {
                        AvatarIcon(
                            icon = ImageVector.vectorResource(id = R.drawable.ic_beaker),
                            size = Sizes.Small,
                            contentDescription = null,
                        )
                    }
                }
            }
            prefsItem {
                SwitchPref(
                    key = "custom_toolbar_primary_color",
                    title = stringResource(id = R.string.tip_toolbar_primary_color),
                    defaultChecked = false,
                    leadingIcon = {
                        LeadingIcon {
                            AvatarIcon(
                                icon = Icons.Outlined.FormatColorFill,
                                size = Sizes.Small,
                                contentDescription = null,
                            )
                        }
                    },
                    summary = stringResource(id = R.string.tip_toolbar_primary_color_summary),
                )
            }
            prefsItem {
                SwitchPref(
                    key = "listSingle",
                    title = stringResource(id = R.string.settings_forum_single),
                    defaultChecked = false,
                ) {
                    LeadingIcon {
                        AvatarIcon(
                            icon = Icons.Outlined.ViewAgenda,
                            size = Sizes.Small,
                            contentDescription = null,
                        )
                    }
                }
            }
            prefsItem {
                SwitchPref(
                    key = "hideExplore",
                    title = stringResource(id = R.string.title_hide_explore),
                    defaultChecked = false,
                ) {
                    LeadingIcon {
                        AvatarIcon(
                            icon = Icons.Outlined.Explore,
                            size = Sizes.Small,
                            contentDescription = null,
                        )
                    }
                }
            }
            prefsItem {
                SwitchPref(
                    key = "hide_bars_on_scroll",
                    title = stringResource(id = R.string.title_hide_bars_on_scroll),
                    defaultChecked = true,
                    leadingIcon = {
                        LeadingIcon {
                            AvatarIcon(
                                icon = Icons.Outlined.Visibility,
                                size = Sizes.Small,
                                contentDescription = null,
                            )
                        }
                    },
                    summary = stringResource(id = R.string.summary_hide_bars_on_scroll),
                )
            }
            prefsItem {
                // 顶栏固定只影响顶栏；总开关关闭时顶栏本来就不收起，置灰避免两个开关语义打架。
                val hideBarsOnScroll by rememberPreferenceAsState(
                    key = booleanPreferencesKey("hide_bars_on_scroll"),
                    defaultValue = true,
                )
                SwitchPref(
                    key = "pin_top_bar",
                    title = stringResource(id = R.string.title_pin_top_bar),
                    defaultChecked = false,
                    enabled = hideBarsOnScroll,
                    leadingIcon = {
                        LeadingIcon {
                            AvatarIcon(
                                icon = Icons.Outlined.PushPin,
                                size = Sizes.Small,
                                contentDescription = null,
                            )
                        }
                    },
                    summary = stringResource(id = R.string.summary_pin_top_bar),
                )
            }

            prefsItem {
                // 底栏页签文字常驻：键名与 AppPreferencesUtils.alwaysShowBottomBarLabels 一致。
                SwitchPref(
                    key = "always_show_bottom_bar_labels",
                    title = stringResource(id = R.string.title_bottom_bar_always_show_labels),
                    summary = stringResource(id = R.string.summary_bottom_bar_always_show_labels),
                    defaultChecked = false,
                    leadingIcon = {
                        LeadingIcon {
                            AvatarIcon(
                                icon = Icons.AutoMirrored.Outlined.Label,
                                size = Sizes.Small,
                                contentDescription = null,
                            )
                        }
                    },
                )
            }
            prefsItem {
                // 悬浮底栏「层次感」来源：阴影描边 / 色调分层。键名必须与
                // FloatingBarStylePrefKey（floating_bar_style）一致，切换后栏立即重组生效。
                ListPref(
                    key = "floating_bar_style",
                    title = stringResource(id = R.string.title_floating_bar_style),
                    summary = stringResource(id = R.string.summary_floating_bar_style),
                    defaultValue = "shadow",
                    useSelectedAsSummary = true,
                    leadingIcon = {
                        LeadingIcon {
                            AvatarIcon(
                                icon = Icons.Outlined.Layers,
                                size = Sizes.Small,
                                contentDescription = null,
                            )
                        }
                    },
                    entries = mapOf(
                        "shadow" to stringResource(id = R.string.entry_floating_bar_style_shadow),
                        "tonal" to stringResource(id = R.string.entry_floating_bar_style_tonal),
                    ),
                )
            }
            prefsItem {
                // 帖子卡片视觉样式：默认柔和浮卡（方案 A），同时提供色调胶囊卡（D）、极简通栏（B）、原版四种切换。
                // 键名必须与 FeedCardStylePrefKey（feed_card_style）一致。
                ListPref(
                    key = "feed_card_style",
                    title = stringResource(id = R.string.title_feed_card_style),
                    summary = stringResource(id = R.string.summary_feed_card_style),
                    defaultValue = "elevated",
                    useSelectedAsSummary = true,
                    leadingIcon = {
                        LeadingIcon {
                            AvatarIcon(
                                icon = Icons.Outlined.ViewAgenda,
                                size = Sizes.Small,
                                contentDescription = null,
                            )
                        }
                    },
                    entries = mapOf(
                        "elevated" to stringResource(id = R.string.entry_feed_card_style_elevated),
                        "tonal_capsule" to stringResource(id = R.string.entry_feed_card_style_tonal_capsule),
                        "minimal" to stringResource(id = R.string.entry_feed_card_style_minimal),
                        "classic" to stringResource(id = R.string.entry_feed_card_style_classic),
                    ),
                )
            }
            prefsItem {
                // 帖子评论与楼中楼卡片样式：默认引导线楼中楼（方案 B），同时提供柔和浮卡（A）、全宽浮卡引用（C）切换。
                // 键名必须与 ThreadCommentStylePrefKey（thread_comment_style）一致。
                ListPref(
                    key = "thread_comment_style",
                    title = stringResource(id = R.string.title_thread_comment_style),
                    summary = stringResource(id = R.string.summary_thread_comment_style),
                    defaultValue = "clean_stream",
                    useSelectedAsSummary = true,
                    leadingIcon = {
                        LeadingIcon {
                            AvatarIcon(
                                icon = Icons.Outlined.ViewAgenda,
                                size = Sizes.Small,
                                contentDescription = null,
                            )
                        }
                    },
                    entries = mapOf(
                        "clean_stream" to stringResource(id = R.string.entry_thread_comment_style_clean_stream),
                        "soft_card" to stringResource(id = R.string.entry_thread_comment_style_soft_card),
                        "compact_quote" to stringResource(id = R.string.entry_thread_comment_style_compact_quote),
                    ),
                )
            }
            prefsItem {
                // 屏幕刷新率：动态探测当前屏幕在同一物理分辨率下支持的全部档位，
                // 切换后由 BaseComposeActivity 实时提交给 WindowManager 生效（无需重启）。
                val supportedRates = remember(context) {
                    RefreshRateUtil.getSupportedRefreshRates(context)
                }
                val maxRate = supportedRates.maxOrNull() ?: 60
                val autoLabel = stringResource(id = R.string.entry_refresh_rate_auto)
                val maxLabel = stringResource(id = R.string.entry_refresh_rate_max, maxRate)
                val entries = remember(supportedRates, autoLabel, maxLabel) {
                    buildMap {
                        put(RefreshRateUtil.MODE_AUTO, autoLabel)
                        put(RefreshRateUtil.MODE_MAX, maxLabel)
                        supportedRates.forEach { hz ->
                            put(hz.toString(), "$hz Hz")
                        }
                    }
                }
                ListPref(
                    key = RefreshRateUtil.PREF_KEY_REFRESH_RATE,
                    title = stringResource(id = R.string.title_refresh_rate),
                    summary = stringResource(id = R.string.summary_refresh_rate),
                    defaultValue = RefreshRateUtil.MODE_AUTO,
                    useSelectedAsSummary = true,
                    leadingIcon = {
                        LeadingIcon {
                            AvatarIcon(
                                icon = Icons.Outlined.Speed,
                                size = Sizes.Small,
                                contentDescription = null,
                            )
                        }
                    },
                    entries = entries,
                )
            }
            prefsItem {
                SwitchPref(
                    key = "liftUpBottomBar",
                    title = stringResource(id = R.string.title_lift_up_bottom_bar),
                    defaultChecked = true,
                    leadingIcon = {
                        LeadingIcon {
                            AvatarIcon(
                                icon = Icons.Outlined.Upcoming,
                                size = Sizes.Small,
                                contentDescription = null,
                            )
                        }
                    },
                    summary = stringResource(id = R.string.summary_lift_up_bottom_bar),
                )
            }
        }
    }
}