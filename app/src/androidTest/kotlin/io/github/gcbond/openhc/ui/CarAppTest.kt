package io.github.gcbond.openhc.ui

import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.platform.app.InstrumentationRegistry
import io.github.gcbond.openhc.connection.ConnectionUiState
import io.github.gcbond.openhc.connection.Notice
import io.github.gcbond.openhc.connection.Phase
import io.github.gcbond.openhc.connection.VideoClarity
import io.github.gcbond.openhc.connection.VideoInfo
import io.github.gcbond.openhc.core.dmsdp.audio.AudioCodec
import io.github.gcbond.openhc.core.hisight.HiSightInput
import io.github.gcbond.openhc.settings.AppSettings
import io.github.gcbond.openhc.settings.Appearance
import io.github.gcbond.openhc.settings.AudioPreferences
import io.github.gcbond.openhc.settings.CardStyle
import io.github.gcbond.openhc.settings.ClarityPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** 仅在测试 APK 里输入会话事件。复用正式页面、偏好、投屏视图和触摸换算，不申请权限或启动服务。 */
class CarAppTest {
    @get:Rule val ui = createComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val settings = AppSettings(instrumentation.targetContext)
    private var state by mutableStateOf(ConnectionUiState())
    private val commands = mutableListOf<String>()
    private val inputs = mutableListOf<HiSightInput>()

    private fun launch(problem: String? = null) {
        val actions = HomeActions(
            onStart = { commands += "start" },
            onStop = { commands += "stop" },
            onRetryNow = { commands += "retry" },
            onGrantVpn = { commands += "vpn" },
            onResetTrustStore = { commands += "reset" },
        )
        ui.setContent {
            CarApp(state, null, 0, { inputs += it }, settings, problem, actions)
        }
    }

    private fun button(text: String) = ui.onNode(hasText(text) and hasClickAction())

    @Test fun missingIdentityStillOffersHelpAndSettingsWithoutStarting() {
        launch("缺少测试参数")
        button("开始有线连接").performClick()
        ui.onNodeWithText("缺少测试参数").assertIsDisplayed()
        button("知道了").performClick()
        button("连接帮助").performClick()
        ui.onNodeWithText("准备手机和数据线").assertIsDisplayed()
        ui.onNodeWithContentDescription("关闭").performClick()
        button("关于本机").performClick()
        button("关于本机").assertIsSelected().assertIsDisplayed()
        ui.onNodeWithText("HiCar · USB 有线").performScrollTo().assertIsDisplayed()
        button("返回").performClick()
        button("开始有线连接").assertIsDisplayed()
        assertTrue(commands.isEmpty())
    }

    @Test fun allCategoriesAndShortcutsShareTheCurrentAppearance() {
        val before = settings.appearance
        try {
            launch()
            button("全部设置").performClick()
            button("投屏画面").assertIsSelected()
            for (title in listOf("声音设置", "USB 连接", "方向盘按键", "启动", "诊断", "关于本机")) {
                button(title).performScrollTo().performClick()
                button(title).assertIsSelected()
            }
            button("返回").performClick()
            button("声音设置").performClick()
            button("高级声道").performClick()
            button("基础设置").performClick()
            button("返回").performClick()
            button("主题设置").performClick()
            for ((style, name) in listOf(CardStyle.GLASS to "玻璃拟态", CardStyle.SOFT to "新拟态", CardStyle.FLAT to "简约")) {
                button(name).performScrollTo().performClick()
                for (dark in listOf(false, true)) {
                    val label = if (dark) "暗黑" else "高亮"
                    button(label).performScrollTo().performClick()
                    button(name).assertIsSelected()
                    button(label).assertIsSelected()
                    assertEquals(Appearance(style, dark), settings.appearance)
                }
            }
            button("返回").performClick()
            ui.onNodeWithText("简约 · 暗黑模式").assertIsDisplayed()
        } finally {
            settings.appearance = before
        }
    }

    @Test fun pictureOptionsPersistAcrossSystemBackWithoutResizingTheScreen() {
        val quality = ClarityPreferences(instrumentation.targetContext)
        val previousQuality = quality.clarity
        val scale = settings.uiScalePercent
        val fullScreen = settings.fullScreen
        try {
            launch()
            button("投屏画面").performClick()
            val resolution = ui.onNodeWithText(" × ", substring = true).fetchSemanticsNode()
                .config[androidx.compose.ui.semantics.SemanticsProperties.Text].single().text
            button("高 · 12 Mbps").performScrollTo().performClick()
            button("85%").performScrollTo().performClick()
            button("全屏显示").performScrollTo().performClick()
            ui.waitForIdle()
            assertEquals(VideoClarity.HIGH, quality.clarity)
            assertEquals(85, settings.uiScalePercent)
            assertEquals(!fullScreen, settings.fullScreen)
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            ui.onNodeWithText("$resolution · ", substring = true).assertIsDisplayed()
            ui.onNodeWithText("需要重新连接").assertDoesNotExist()
            button("全部设置").performClick()
            button("高 · 12 Mbps").assertIsSelected()
            button("85%").assertIsSelected()
            ui.onNodeWithText(resolution).assertIsDisplayed()
        } finally {
            quality.clarity = previousQuality
            settings.uiScalePercent = scale
            settings.fullScreen = fullScreen
        }
    }

    @Test fun speakerControlsDoNotDisableTheMicrophoneAndSummariesFollowPlayback() {
        val audio = AudioPreferences(instrumentation.targetContext)
        val wasEnabled = audio.enabled
        val mic = audio.micEnabled
        val gain = audio.navigationGainDb
        val codec = audio.codec
        try {
            audio.enabled = true
            audio.codec = AudioCodec.PCM
            launch()
            button("声音设置").performClick()
            ui.onNodeWithContentDescription("导航增益").performScrollTo()
                .performSemanticsAction(SemanticsActions.SetProgress) { it(12f) }
            ui.onNodeWithText("+12 dB").assertIsDisplayed()
            assertEquals(12, audio.navigationGainDb)
            button("AAC").performScrollTo().performClick()
            button("返回").performClick()
            ui.onNodeWithText("车机播放 · AAC").assertIsDisplayed()
            button("声音设置").performClick()
            button("车机播放").performClick()
            button("车机麦克风").assertIsDisplayed()
            assertEquals(mic, audio.micEnabled)
            button("AAC").assertDoesNotExist()
            button("返回").performClick()
            ui.onNodeWithText("手机播放").assertIsDisplayed()
        } finally {
            audio.enabled = wasEnabled
            audio.codec = codec
            audio.navigationGainDb = gain
        }
    }

    @Test fun blockedAndInterruptedStatesDispatchDistinctCommands() {
        launch()
        button("开始有线连接").performClick()
        state = ConnectionUiState(notice = Notice.VpnConsentRequired)
        button("去授权").performClick()
        button("停止").performClick()
        state = ConnectionUiState(phase = Phase.REPLUG_REQUIRED, attempt = 1)
        button("立即重试").performClick()
        state = ConnectionUiState(notice = Notice.TrustStoreCorrupt("测试"))
        button("清除配对记录并重试").performClick()
        button("取消").performClick()
        assertEquals(listOf("start", "vpn", "stop", "retry"), commands)
        button("清除配对记录并重试").performClick()
        ui.onNode(hasText("清除配对记录并重试") and hasAnyAncestor(isDialog())).performClick()
        assertEquals("reset", commands.last())
    }

    @Test fun pendingPictureSettingsNeverObscureThePairingCode() {
        val before = settings.fps
        try {
            state = ConnectionUiState(phase = Phase.WAITING_FOR_PHONE, attempt = 1)
            launch()
            button("投屏画面").performClick()
            val rate = if (before == 30) 60 else 30
            button("$rate fps").performClick()
            button("返回").performClick()
            ui.onNodeWithText("需要重新连接").assertIsDisplayed()
            state = state.copy(phase = Phase.PAIRING, pinCode = "012345")
            ui.onNodeWithText("需要重新连接").assertDoesNotExist()
            ui.onNodeWithContentDescription("连接码 012345").assertIsDisplayed()
            ui.onNodeWithText("· $rate fps", substring = true).assertIsDisplayed()
            state = state.copy(phase = Phase.CONNECTING, pinCode = null)
            ui.onNodeWithContentDescription("连接码 012345").assertDoesNotExist()
            button("全部设置").performClick()
            state = state.copy(phase = Phase.PAIRING)
            button("连接帮助").performClick()
            ui.onNodeWithText("准备手机和数据线").assertIsDisplayed()
            state = state.copy(pinCode = "765432")
            ui.onNodeWithText("准备手机和数据线").assertDoesNotExist()
            ui.onNodeWithContentDescription("连接码 765432").assertIsDisplayed()
        } finally {
            settings.fps = before
        }
    }

    @Test fun projectionButtonDragsWithoutLeakingTouchesAndHomeKeepsTheSession() {
        val area = settings.projectionArea
        try {
            state = ConnectionUiState(
                phase = Phase.PROJECTING, attempt = 1, phoneName = "测试手机",
                video = VideoInfo(1920, 720, 60, true), videoWidth = 1920, videoHeight = 720,
                inputReady = true, firstFrame = true,
            )
            launch()
            val home = button("返回首页")
            val start = home.fetchSemanticsNode().boundsInRoot
            home.performTouchInput { swipe(center, center + Offset(95f, 80f)) }
            assertTrue(home.fetchSemanticsNode().boundsInRoot.left > start.left)
            assertTrue(inputs.isEmpty())
            ui.onRoot().performTouchInput { click(center) }
            ui.runOnIdle { assertTrue(inputs.isNotEmpty()) }
            val count = inputs.size
            home.performTouchInput { click() }
            ui.onNodeWithText("测试手机").assertIsDisplayed()
            assertEquals(count, inputs.size)
            state = state.copy(videoWidth = 1280, videoHeight = 480)
            button("回到投屏画面").performClick()
            button("返回首页").performClick()
            assertTrue(commands.isEmpty())
            button("断开连接").performClick()
            assertEquals(listOf("stop"), commands)
            state = state.copy(phase = Phase.IDLE)
            button("开始有线连接").assertIsDisplayed()
            state = state.copy(phase = Phase.PROJECTING, attempt = 2)
            button("返回首页").assertIsDisplayed()
        } finally {
            settings.projectionArea = area
        }
    }
}
