package io.github.gcbond.openhc.settings

import io.github.gcbond.openhc.connection.Phase

/** 连接开始时读取、在本次连接期间保持不变的设置。 */
enum class PendingSetting {
    FPS,
    UI_SCALE,
    CLARITY,
    FULL_SCREEN,
    MEDIA_KEYS,
    AUDIO_ENABLED,
    MIC_ENABLED,
    AUDIO_DELAY,
    NAVIGATION_GAIN,
    AUDIO_CODEC,
    MULTI_BUS,
    NAVIGATION_STREAM,
    MEDIA_STREAM,
    CALL_STREAM,
    CALL_QUIETER,
}

/** 离开设置页时，仅在当前连接（包括等插线）还使用旧设置时提醒重新连接。 */
object ReconnectReminder {
    /** 有线这次连接已经读定了设置。要拔线重插的那一下会重新开始、重新读，不算。 */
    fun wiredUsesOldSettings(phase: Phase): Boolean = when (phase) {
        Phase.IDLE, Phase.STOPPING, Phase.REPLUG_REQUIRED -> false
        else -> true
    }

    /**
     * [before] 是进设置页时的值，[after] 是离开时的值（按 [PendingSetting] 存成文字）。返回要提醒的项，按 [PendingSetting]
     * 的顺序；没有要提醒的返回空表。
     */
    fun changed(
        before: Map<PendingSetting, String>,
        after: Map<PendingSetting, String>,
        wiredActive: Boolean,
    ): List<PendingSetting> {
        if (!wiredActive) return emptyList()
        return PendingSetting.values().filter { key -> before[key] != after[key] }
    }
}
