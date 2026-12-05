package com.chan.telepilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.MyAccentInfo
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibClient
import com.chan.telepilot.tdlib.TdLibManager
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi

/**
 * 名称颜色页（0.2.7）：我的名字颜色 + 个人资料页颜色。
 * 颜色表来自 TDLib 登录时推的 UpdateAccentColors / UpdateProfileAccentColors
 * （1.8.71 没有 GetAccentColors，只能缓存更新）；当前值走 GetMe。
 * 部分颜色要频道 Boost / Premium 才能用，TDLib 会返回错误——原样显示错误，
 * 不假装成功。
 */
@Composable
fun NameColorPage(
    manager: TdLibManager,
    client: TdLibClient?,
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val repository = remember(client) { client?.let { ChatRepository(it) } }
    DisposableEffect(repository) { onDispose { repository?.close() } }
    val scope = rememberCoroutineScope()
    val darkTheme = isSystemInDarkTheme()

    val accentColors by manager.accentColors.collectAsState()
    val profileAccentColors by manager.profileAccentColors.collectAsState()
    var myInfo by remember { mutableStateOf<MyAccentInfo?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(repository) {
        myInfo = repository?.loadMyAccentInfo()
    }

    fun accentColorOf(color: TdApi.AccentColor): Color {
        val argb = if (darkTheme) {
            color.darkThemeColors?.firstOrNull()
        } else {
            color.lightThemeColors?.firstOrNull()
        } ?: color.lightThemeColors?.firstOrNull() ?: 0xFF5288C1.toInt()
        return Color(argb)
    }

    fun profileColorOf(color: TdApi.ProfileAccentColor): Color {
        // ProfileAccentColor 的 light/darkThemeColors 是 ProfileAccentColors 对象，
        // 不是 int[]：取 paletteColors（调色板第一色）才是名字颜色。
        val palette = if (darkTheme) {
            color.darkThemeColors?.paletteColors
        } else {
            color.lightThemeColors?.paletteColors
        } ?: color.lightThemeColors?.paletteColors
        val argb = palette?.firstOrNull() ?: 0xFF5288C1.toInt()
        return Color(argb)
    }

    // 0.2.61：玻璃壳用的状态（分组卡片自动变玻璃）。
    val glass = rememberSettingsGlass(settings)
    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = "名称颜色", onBack = onBack) {
        if (accentColors.isEmpty() && profileAccentColors.isEmpty()) {
            Text(
                text = "颜色列表还没收到（TDLib 登录时推送）。退出重进一次再试。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        val errorText = error
        if (errorText != null) {
            Text(
                text = errorText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        if (accentColors.isNotEmpty()) {
            SettingsGroup(title = "我的名字颜色") {
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    for (color in accentColors) {
                        val selected = myInfo?.accentColorId == color.id
                        Box(
                            modifier = Modifier.size(40.dp)
                                .clip(CircleShape)
                                .background(accentColorOf(color))
                                .then(
                                    if (selected) {
                                        Modifier.border(
                                            2.dp,
                                            MaterialTheme.colorScheme.onSurface,
                                            CircleShape,
                                        )
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable {
                                    val repo = repository ?: return@clickable
                                    scope.launch {
                                        val err = repo.setMyAccentColor(color.id)
                                        if (err != null) {
                                            error = err
                                        } else {
                                            error = null
                                            myInfo = repo.loadMyAccentInfo()
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Text(
                                    text = "✓",
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
        if (profileAccentColors.isNotEmpty()) {
            SettingsGroup(title = "个人资料页颜色") {
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    for (color in profileAccentColors) {
                        val selected = myInfo?.profileAccentColorId == color.id
                        Box(
                            modifier = Modifier.size(40.dp)
                                .clip(CircleShape)
                                .background(profileColorOf(color))
                                .then(
                                    if (selected) {
                                        Modifier.border(
                                            2.dp,
                                            MaterialTheme.colorScheme.onSurface,
                                            CircleShape,
                                        )
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable {
                                    val repo = repository ?: return@clickable
                                    scope.launch {
                                        val err = repo.setMyProfileAccentColor(color.id)
                                        if (err != null) {
                                            error = err
                                        } else {
                                            error = null
                                            myInfo = repo.loadMyAccentInfo()
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Text(
                                    text = "✓",
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(
                text = "名称颜色影响别人在聊天里看到你的名字颜色；个人资料页颜色影响你的资料页背景。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "部分颜色需要频道 Boost 或 Premium，选了会显示 TDLib 返回的原因。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
    }
}
