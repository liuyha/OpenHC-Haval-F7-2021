package io.github.gcbond.openhc.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.gcbond.openhc.R
import io.github.gcbond.openhc.audio.MicPermission
import io.github.gcbond.openhc.settings.AppSettings
import io.github.gcbond.openhc.settings.AudioPreferences
import io.github.gcbond.openhc.settings.ClarityPreferences
import io.github.gcbond.openhc.settings.MediaKeyPreferences
import io.github.gcbond.openhc.settings.PendingSetting

/** 读出「下次连接才生效」的各项设置现在的值，进出设置页各读一次，对比看改了什么（见 [ReconnectReminder]）。 */
internal fun pendingSettingsSnapshot(context: Context, settings: AppSettings): Map<PendingSetting, String> {
    val audio = AudioPreferences(context)
    return PendingSetting.values().associateWith { key ->
        when (key) {
            PendingSetting.FPS -> settings.fps.toString()
            PendingSetting.UI_SCALE -> settings.uiScalePercent.toString()
            PendingSetting.CLARITY -> ClarityPreferences(context).clarity.key
            PendingSetting.FULL_SCREEN -> settings.fullScreen.toString()
            PendingSetting.MEDIA_KEYS -> MediaKeyPreferences(context).enabled.toString()
            PendingSetting.AUDIO_ENABLED -> audio.enabled.toString()
            PendingSetting.MIC_ENABLED -> "${audio.micEnabled}:${audio.micEnabled && MicPermission.granted(context)}"
            PendingSetting.NAVIGATION_GAIN -> audio.navigationGainDb.toString()
            PendingSetting.AUDIO_CODEC -> audio.codec.name
            PendingSetting.MULTI_BUS -> audio.multiBus.toString()
            PendingSetting.AUDIO_DELAY -> audio.delayMillis.toString()
            PendingSetting.NAVIGATION_STREAM -> audio.navigationStream.toString()
            PendingSetting.MEDIA_STREAM -> audio.mediaStream.toString()
            PendingSetting.CALL_STREAM -> audio.callStream.toString()
            PendingSetting.CALL_QUIETER -> audio.callQuieterDb.toString()
        }
    }
}

/** 设置页上这一项的名字。 */
private fun PendingSetting.label(): Int = when (this) {
    PendingSetting.FPS -> R.string.settings_fps
    PendingSetting.UI_SCALE -> R.string.settings_ui_scale
    PendingSetting.CLARITY -> R.string.settings_clarity
    PendingSetting.FULL_SCREEN -> R.string.settings_full_screen
    PendingSetting.MEDIA_KEYS -> R.string.settings_media_keys
    PendingSetting.AUDIO_ENABLED -> R.string.settings_audio_enabled
    PendingSetting.MIC_ENABLED -> R.string.settings_mic_enabled
    PendingSetting.NAVIGATION_GAIN -> R.string.settings_audio_navigation_gain
    PendingSetting.AUDIO_CODEC -> R.string.settings_audio_codec
    PendingSetting.MULTI_BUS -> R.string.settings_audio_multi_bus
    PendingSetting.AUDIO_DELAY -> R.string.settings_audio_delay
    PendingSetting.NAVIGATION_STREAM -> R.string.settings_audio_navigation_stream
    PendingSetting.MEDIA_STREAM -> R.string.settings_audio_media_stream
    PendingSetting.CALL_STREAM -> R.string.settings_audio_call_stream
    PendingSetting.CALL_QUIETER -> R.string.settings_audio_call_quieter
}

/** 从设置页回到首页时：改了的这几项，正在进行的连接用不上，要重新连接。[projecting] 为真时说「断开后重连」，否则说「停止再开始」。 */
@Composable
internal fun ReconnectReminderDialog(changed: List<PendingSetting>, projecting: Boolean, onDismiss: () -> Unit) {
    val names = changed.map { stringResource(it.label()) }.joinToString("、")
    CarDialog(stringResource(R.string.reconnect_reminder_title), onDismiss) {
        RowDescription(stringResource(if (projecting) R.string.reconnect_reminder_projecting else R.string.reconnect_reminder_waiting, names))
    }
}
