package io.github.gcbond.openhc.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import io.github.gcbond.openhc.connection.ConnectionUiState
import io.github.gcbond.openhc.connection.DeviceInfo
import io.github.gcbond.openhc.connection.Phase
import io.github.gcbond.openhc.core.hisight.HiSightInput
import io.github.gcbond.openhc.platform.media.VideoDecoder
import io.github.gcbond.openhc.projection.SystemBars
import io.github.gcbond.openhc.settings.AppSettings
import io.github.gcbond.openhc.settings.PendingSetting
import io.github.gcbond.openhc.settings.ReconnectReminder

private enum class Screen { HOME, SETTINGS, PROJECTION }

/** 界面只消费会话状态。授权、连接和解码始终归 Activity 和前台服务管理。 */
@Composable
internal fun CarApp(
    state: ConnectionUiState,
    decoder: VideoDecoder?,
    touchResets: Int,
    onInput: (HiSightInput) -> Unit,
    settings: AppSettings,
    identityProblem: String?,
    actions: HomeActions,
) {
    var appearance by remember(settings) { mutableStateOf(settings.appearance) }
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    // 已经自动切到投屏页的那次连接：用户按返回回到首页后，同一次连接不再强拉回去。
    var autoShownAttempt by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current
    // 进设置页时「下次连接才生效」各项的值；回首页时对比，正在进行的连接用不上的改动弹框提醒。
    var settingsOnEntry by remember { mutableStateOf<Map<PendingSetting, String>?>(null) }
    var reconnectReminder by remember(state.attempt) { mutableStateOf<List<PendingSetting>>(emptyList()) }
    var reminderWhileProjecting by remember { mutableStateOf(false) }
    var category by rememberSaveable { mutableStateOf(SettingsCategory.PICTURE) }
    val openSettings: (SettingsCategory) -> Unit = {
        category = it
        settingsOnEntry = pendingSettingsSnapshot(context, settings)
        screen = Screen.SETTINGS
    }

    LaunchedEffect(state.phase, state.attempt, state.pinCode) {
        if (state.phase == Phase.IDLE) autoShownAttempt = 0
        if (state.phase == Phase.PAIRING || !ReconnectReminder.wiredUsesOldSettings(state.phase)) {
            reconnectReminder = emptyList()
        }
        when {
            state.phase == Phase.PROJECTING && autoShownAttempt != state.attempt -> {
                autoShownAttempt = state.attempt
                reconnectReminder = emptyList()
                screen = Screen.PROJECTION
            }
            screen == Screen.PROJECTION && state.phase != Phase.PROJECTING -> screen = Screen.HOME
            // 要输连接码时回首页，免得用户停在设置页看不到。
            state.phase == Phase.PAIRING && screen == Screen.SETTINGS -> screen = Screen.HOME
        }
    }
    // 已经启动的会话使用旧设置，需要重新连接才生效的改动给出提示。
    val closeSettings = {
        val before = settingsOnEntry
        settingsOnEntry = null
        if (before != null && state.phase != Phase.PAIRING) {
            reconnectReminder = ReconnectReminder.changed(
                before,
                pendingSettingsSnapshot(context, settings),
                wiredActive = ReconnectReminder.wiredUsesOldSettings(state.phase),
            )
            reminderWhileProjecting = state.phase == Phase.PROJECTING
        }
        screen = Screen.HOME
    }
    // 返回键：设置页、投屏页都回首页；投屏时连接保持，可以再回到投屏画面。
    BackHandler(enabled = screen != Screen.HOME) {
        if (screen == Screen.SETTINGS) closeSettings() else screen = Screen.HOME
    }

    OpenHcTheme(appearance) {
        if (screen == Screen.PROJECTION && state.phase == Phase.PROJECTING) {
            ProjectionScreen(state, decoder, touchResets, onInput, onHome = { screen = Screen.HOME })
            return@OpenHcTheme
        }

        // 投屏视图离开窗口时会恢复系统栏，首页重新进入沉浸式。
        val window = LocalActivity.current?.window
        LaunchedEffect(window) {
            if (window != null) SystemBars.hide(window, window.decorView)
        }
        val screenSpec = remember(context, LocalConfiguration.current) { DeviceInfo.screen(context) }
        Surface(Modifier.fillMaxSize(), color = Palette.Background) {
            CarViewport {
                CarShell(onBack = if (screen == Screen.SETTINGS) closeSettings else null) { status ->
                    if (screen == Screen.SETTINGS) {
                        SettingsScreen(
                            settings, screenSpec, state.phase, category,
                            onAppearance = {
                                settings.appearance = it
                                appearance = it
                            },
                            status = status,
                        )
                    } else {
                        HomeScreen(
                            wired = state,
                            identityProblem = identityProblem,
                            settings = settings,
                            screen = screenSpec,
                            actions = actions,
                            onShowProjection = {
                                if (state.phase == Phase.PROJECTING) screen = Screen.PROJECTION
                            },
                            onOpenSettings = openSettings,
                        )
                        if (reconnectReminder.isNotEmpty()) {
                            ReconnectReminderDialog(reconnectReminder, reminderWhileProjecting) { reconnectReminder = emptyList() }
                        }
                    }
                }
            }
        }
    }
}
