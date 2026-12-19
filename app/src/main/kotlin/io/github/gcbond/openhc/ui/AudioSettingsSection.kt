package io.github.gcbond.openhc.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.gcbond.openhc.R
import io.github.gcbond.openhc.audio.MicPermission
import io.github.gcbond.openhc.core.dmsdp.audio.AudioCodec
import io.github.gcbond.openhc.platform.log.Log
import io.github.gcbond.openhc.platform.media.AudioPreview
import io.github.gcbond.openhc.platform.media.AudioStreamChoice
import io.github.gcbond.openhc.platform.media.AudioTuning
import io.github.gcbond.openhc.platform.media.AudioUsage
import io.github.gcbond.openhc.settings.AudioPreferences
import io.github.gcbond.openhc.settings.PcmPhoneRecord
import io.github.gcbond.openhc.startup.BootStart
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

/** 日常设置和原有的声道试听、按设备恢复 PCM 共用同一份连接偏好。 */
@Composable
internal fun AudioSettingsSection(advanced: Boolean) {
    val context = LocalContext.current
    val prefs = remember(context) { AudioPreferences(context) }
    if (advanced) return AdvancedAudio(prefs)
    var enabled by remember { mutableStateOf(prefs.enabled) }
    var delay by remember { mutableIntStateOf(prefs.delayMillis) }
    var codec by remember { mutableStateOf(prefs.codec) }
    var multiBus by remember { mutableStateOf(prefs.multiBus) }
    SwitchRow(
        stringResource(R.string.settings_audio_enabled), stringResource(R.string.settings_audio_enabled_summary), enabled,
    ) {
        enabled = it
        prefs.enabled = it
    }
    MicrophoneRow(prefs)
    if (!enabled) return

    val delays = AudioPreferences.DELAY_CHOICES
    ChoiceRow(
        stringResource(R.string.settings_audio_delay), stringResource(R.string.settings_audio_delay_summary),
        delays.map { if (it == 0) stringResource(R.string.settings_audio_delay_min) else it.toString() },
        delays.indexOf(delay),
    ) {
        delay = delays[it]
        prefs.delayMillis = delay
    }
    GainRow(prefs)
    val codecs = AudioCodec.entries
    ChoiceRow(
        stringResource(R.string.settings_audio_codec), stringResource(R.string.codec_summary),
        codecs.map { it.label }, codecs.indexOf(codec),
    ) {
        codec = codecs[it]
        prefs.codec = codec
    }
    SwitchRow(
        stringResource(R.string.settings_audio_multi_bus), stringResource(R.string.split_summary), multiBus,
    ) {
        multiBus = it
        prefs.multiBus = it
    }
}

/** 麦克风与扬声器独立。缺录音权限时可主动申请，系统不再弹框时可跳转应用权限页。 */
@Composable
private fun MicrophoneRow(prefs: AudioPreferences) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var enabled by remember { mutableStateOf(prefs.micEnabled) }
    var granted by remember { mutableStateOf(MicPermission.granted(context)) }
    var asked by remember { mutableStateOf(prefs.micPermissionAsked) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        asked = true
        if (!it) Toast.makeText(context, R.string.mic_permission_denied, Toast.LENGTH_LONG).show()
    }
    LifecycleResumeEffect(context) {
        granted = MicPermission.granted(context)
        onPauseOrDispose { }
    }
    SwitchRow(
        stringResource(R.string.settings_mic_enabled),
        stringResource(if (granted) R.string.mic_summary_granted else R.string.mic_summary),
        checked = enabled,
        action = {
            if (enabled && !granted) {
                val openSettings = asked && activity?.shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO) == false
                ActionButton(
                    stringResource(if (openSettings) R.string.mic_settings else R.string.mic_request),
                    onClick = {
                        try {
                            if (openSettings) {
                                context.startActivity(BootStart.appDetailsIntent(context))
                            } else {
                                prefs.micPermissionAsked = true
                                permission.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(context, R.string.settings_boot_no_settings_page, Toast.LENGTH_LONG).show()
                        }
                    },
                )
            }
        },
    ) {
        enabled = it
        prefs.micEnabled = it
    }
}

@Composable
private fun GainRow(prefs: AudioPreferences) {
    var value by remember { mutableIntStateOf(prefs.navigationGainDb) }
    val max = AudioTuning.MAX_NAVIGATION_GAIN_DB
    val label = stringResource(R.string.settings_audio_navigation_gain)
    SettingRow(label, stringResource(R.string.settings_audio_navigation_gain_summary)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Slider(
                value = value.toFloat(),
                onValueChange = { value = it.roundToInt().coerceIn(0, max) },
                valueRange = 0f..max.toFloat(),
                steps = max - 1,
                onValueChangeFinished = { prefs.navigationGainDb = value },
                modifier = Modifier.width(280.dp).semantics { contentDescription = label },
                colors = SliderDefaults.colors(
                    thumbColor = Palette.On, activeTrackColor = Palette.On, inactiveTrackColor = Palette.Track,
                    activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent,
                ),
            )
            Spacer(Modifier.width(14.dp))
            Text(
                stringResource(R.string.settings_audio_navigation_gain_plus, value),
                style = carText(20), color = Palette.Text, modifier = Modifier.widthIn(min = 80.dp),
            )
        }
    }
}

@Composable
private fun AdvancedAudio(prefs: AudioPreferences) {
    var navigationStream by remember { mutableIntStateOf(prefs.navigationStream) }
    var mediaStream by remember { mutableIntStateOf(prefs.mediaStream) }
    var callStream by remember { mutableIntStateOf(prefs.callStream) }
    var callQuieter by remember { mutableIntStateOf(prefs.callQuieterDb) }
    var fallbacks by remember { mutableStateOf(prefs.pcmFallbacks().records.filter { it.useAac }) }
    if (!prefs.enabled) Note(stringResource(R.string.advanced_audio_disabled))
    StreamRow(
        title = stringResource(R.string.settings_audio_navigation_stream),
        description = stringResource(R.string.settings_audio_navigation_stream_hint),
        usage = AudioUsage.NAVIGATION,
        selected = navigationStream,
        lowLatency = prefs.lowLatency,
    ) {
        navigationStream = it
        prefs.navigationStream = it
    }
    StreamRow(
        title = stringResource(R.string.settings_audio_media_stream),
        description = stringResource(R.string.settings_audio_media_stream_hint),
        usage = AudioUsage.MEDIA,
        selected = mediaStream,
        lowLatency = prefs.lowLatency,
    ) {
        mediaStream = it
        prefs.mediaStream = it
    }
    StreamRow(
        title = stringResource(R.string.settings_audio_call_stream),
        description = stringResource(R.string.settings_audio_call_stream_hint),
        usage = AudioUsage.CALL,
        selected = callStream,
        lowLatency = prefs.lowLatency,
    ) {
        callStream = it
        prefs.callStream = it
    }
    val quieter = AudioPreferences.CALL_QUIETER_CHOICES
    ChoiceRow(
        title = stringResource(R.string.settings_audio_call_quieter),
        summary = stringResource(R.string.settings_audio_call_quieter_summary),
        options = quieter.map {
            if (it == 0) stringResource(R.string.settings_audio_call_quieter_none) else stringResource(R.string.settings_audio_call_quieter_db, it)
        },
        selected = quieter.indexOf(callQuieter),
    ) { index ->
        callQuieter = quieter[index]
        prefs.callQuieterDb = quieter[index]
    }
    GroupRow {
        RowHeader(stringResource(R.string.settings_audio_fallback_title), stringResource(R.string.settings_audio_fallback_help))
        if (fallbacks.isEmpty()) {
            RowDescription(stringResource(R.string.settings_audio_fallback_none), Modifier.padding(top = 2.dp))
        } else {
            for (record in fallbacks) {
                FallbackRow(record) {
                    prefs.forgetPcmFallback(record.key)
                    fallbacks = prefs.pcmFallbacks().records.filter { it.useAac }
                }
            }
        }
    }
}

/** 一台改用 AAC 的手机：名字、编号前 6 位、原因、记下的日期，右边「恢复 PCM」。 */
@Composable
private fun FallbackRow(record: PcmPhoneRecord, onReset: () -> Unit) {
    val name = record.name ?: stringResource(R.string.settings_audio_fallback_unnamed)
    val date = DateFormat.getDateInstance(DateFormat.SHORT).format(Date(record.updatedAtMillis))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowDescription(
            stringResource(R.string.settings_audio_fallback_item, name, record.key.take(6), record.lastFailure ?: "", date),
            Modifier.weight(1f),
            color = Palette.Text,
        )
        Spacer(Modifier.width(12.dp))
        ActionButton(stringResource(R.string.settings_audio_fallback_reset), onClick = onReset)
    }
}

/** 上次试听的结果；[warn] 为 true 时（被拒、放不出来）用提醒色。 */
private class PreviewNote(val text: String, val warn: Boolean)

/**
 * 一路声音放到哪个声道：名称 / 说明 / 上次试听的结果，右边「试听」；下面一排能左右滑的「自动 1 2 … 20」。
 * 试听和正式播放用同一个建音轨函数（[AudioPreview]），听到的就是连上以后走的路；换了声道就清掉上次的结果。
 */
@Composable
private fun StreamRow(
    title: String,
    description: String,
    usage: AudioUsage,
    selected: Int,
    lowLatency: Boolean,
    onSelect: (Int) -> Unit,
) {
    val context = LocalContext.current
    val main = remember { Handler(Looper.getMainLooper()) }
    var previewing by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<PreviewNote?>(null) }
    GroupRow(spacing = 10.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                RowHeader(title, description)
                note?.let { RowNote(it.text, warn = it.warn) }
            }
            Spacer(Modifier.width(12.dp))
            ActionButton(
                stringResource(if (previewing) R.string.settings_audio_preview_playing else R.string.settings_audio_preview),
                enabled = !previewing,
                onClick = {
                    previewing = true
                    note = null
                    AudioPreview.play(usage, selected, lowLatency) { result ->
                        Log.i(
                            PREVIEW_TAG,
                            "试听${usage.label}：声道 ${AudioStreamChoice.label(result.stream)}，" +
                                result.route.ifEmpty { "按用途建" } + (result.error?.let { "；放不出来：$it" } ?: ""),
                        )
                        main.post {
                            previewing = false
                            note = previewNote(context, result)
                        }
                    }
                },
            )
        }
        StreamChips(selected) {
            note = null
            onSelect(it)
        }
    }
}

private fun previewNote(context: Context, result: AudioPreview.Result): PreviewNote = when {
    result.error != null -> PreviewNote(context.getString(R.string.settings_audio_preview_failed, result.error), warn = true)
    result.streamRejected -> PreviewNote(context.getString(R.string.settings_audio_preview_rejected, result.stream), warn = true)
    result.stream == AudioStreamChoice.AUTO -> PreviewNote(context.getString(R.string.settings_audio_preview_auto), warn = false)
    else -> PreviewNote(context.getString(R.string.settings_audio_preview_stream, result.stream), warn = false)
}

/** 一排能左右滑的声道：「自动」和 1～20 号，选中的蓝底加粗。打开时滚到选中的那个附近。 */
@Composable
private fun StreamChips(selected: Int, onSelect: (Int) -> Unit) {
    val choices = remember { listOf(AudioStreamChoice.AUTO) + (AudioStreamChoice.MIN..AudioStreamChoice.MAX) }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (choices.indexOf(selected) - 2).coerceAtLeast(0))
    val auto = stringResource(R.string.settings_audio_stream_auto)
    LazyRow(
        state = state,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Palette.Track)
            .padding(3.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items(choices) { value ->
            val on = value == selected
            Box(
                Modifier
                    .width(CHIP_WIDTH)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (on) Palette.On else Color.Transparent)
                    .selectable(selected = on, role = Role.RadioButton) { onSelect(value) }
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (value == AudioStreamChoice.AUTO) auto else value.toString(),
                    style = carText(19, if (on) FontWeight.Bold else FontWeight.Normal),
                    color = if (on) Color.White else Palette.Text2,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 试听结果写进声音那一路的日志（和播放同一个标签）。 */
private const val PREVIEW_TAG = "OpenHC-Audio"

/** 每个声道格子的宽度：「自动」两个字也放得下。 */
private val CHIP_WIDTH = 64.dp
