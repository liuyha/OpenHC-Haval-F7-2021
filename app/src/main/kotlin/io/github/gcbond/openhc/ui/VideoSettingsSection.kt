package io.github.gcbond.openhc.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import io.github.gcbond.openhc.R
import io.github.gcbond.openhc.connection.DisplayPlan
import io.github.gcbond.openhc.connection.ScreenSpec
import io.github.gcbond.openhc.connection.VideoClarity
import io.github.gcbond.openhc.settings.AppSettings
import io.github.gcbond.openhc.settings.ClarityPreferences

/** 显示车机原生分辨率。是否让出底栏、投屏 DPI 和帧率在下一次连接时应用。 */
@Composable
internal fun PictureSettingsSection(settings: AppSettings, screen: ScreenSpec) {
    val context = LocalContext.current
    val prefs = remember(context) { ClarityPreferences(context) }
    var fps by remember { mutableIntStateOf(settings.fps) }
    var clarity by remember { mutableStateOf(prefs.clarity) }
    var scale by remember { mutableIntStateOf(settings.uiScalePercent) }
    var full by remember { mutableStateOf(settings.fullScreen) }

    SettingRow(stringResource(R.string.settings_resolution), stringResource(R.string.settings_resolution_summary)) {
        Text(resolution(screen), color = Palette.Text, style = carText(20, FontWeight.Bold))
    }
    val rates = listOf(0) + DisplayPlan.FPS_CHOICES
    ChoiceRow(
        stringResource(R.string.settings_fps), stringResource(R.string.settings_fps_summary),
        rates.map { if (it == 0) stringResource(R.string.settings_choice_auto) else stringResource(R.string.settings_fps_fixed, it) },
        rates.indexOf(fps),
    ) {
        fps = rates[it]
        settings.fps = fps
    }
    val qualities = VideoClarity.entries
    ChoiceRow(
        stringResource(R.string.settings_clarity), stringResource(R.string.settings_clarity_summary),
        qualities.map {
            val mbps = (it.bitrate ?: 0) / 1_000_000
            when (it) {
                VideoClarity.STANDARD -> stringResource(R.string.settings_clarity_standard_short)
                VideoClarity.HIGH -> stringResource(R.string.settings_clarity_high, mbps)
                VideoClarity.HIGHEST -> stringResource(R.string.settings_clarity_highest, mbps)
            }
        },
        qualities.indexOf(clarity),
    ) {
        clarity = qualities[it]
        prefs.clarity = clarity
    }
    val sizes = DisplayPlan.UI_SCALE_CHOICES
    ChoiceRow(
        stringResource(R.string.settings_ui_scale), stringResource(R.string.settings_ui_scale_summary),
        sizes.map { if (it == DisplayPlan.DEFAULT_UI_SCALE) stringResource(R.string.settings_ui_scale_default) else "$it%" },
        sizes.indexOf(scale),
    ) {
        scale = sizes[it]
        settings.uiScalePercent = scale
    }
    SwitchRow(stringResource(R.string.settings_full_screen), stringResource(R.string.settings_full_screen_summary), full) {
        full = it
        settings.fullScreen = it
    }
}
