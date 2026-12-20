package io.github.gcbond.openhc.platform.media

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AudioEffect
import android.media.audiofx.NoiseSuppressor
import java.io.Closeable

/** 一次尝试独占录音设备和它的音效。只有真正进入录音状态后，[start] 才返回。 */
internal interface MicRecorder : Closeable {
    enum class Source(val id: Int) {
        VOICE_COMMUNICATION(MediaRecorder.AudioSource.VOICE_COMMUNICATION),
        MIC(MediaRecorder.AudioSource.MIC),
        VOICE_RECOGNITION(MediaRecorder.AudioSource.VOICE_RECOGNITION),
    }

    /** 设备接受了格式，调用 startRecording 后却仍处于停止状态。 */
    class StartRejected : IllegalStateException("没有进入录音状态")

    fun start(): MicCapture.Event.Opened
    fun read(input: ShortArray): Int
    fun stop()
}

@SuppressLint("MissingPermission") // 调用方先检查，权限被收回时由 MicCapture 处理 SecurityException。
internal class AndroidMicRecorder(private val source: MicRecorder.Source, private val rate: Int) : MicRecorder {
    private val bufferBytes: Int
    private val record: AudioRecord
    private var echo: AcousticEchoCanceler? = null
    private var noise: NoiseSuppressor? = null

    init {
        val minimum = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        require(minimum > 0) { "不支持此采样率" }
        // 单声道 16 位，缓冲至少能放 4 块 20ms 的声音。
        bufferBytes = maxOf(minimum, rate / MicCapture.CHUNKS_PER_SECOND * 2 * 4)
        record = AudioRecord(source.id, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufferBytes)
    }

    override fun start(): MicCapture.Event.Opened {
        check(record.state == AudioRecord.STATE_INITIALIZED) { "初始化失败" }
        // 备用音源不叠加通话音效，避免把导致全零的处理也带过去。
        val process = source == MicRecorder.Source.VOICE_COMMUNICATION
        val echoState = if (process) enableEffect {
            if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(record.audioSessionId)?.also { echo = it } else null
        } else null
        val noiseState = if (process) enableEffect {
            if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(record.audioSessionId)?.also { noise = it } else null
        } else null
        record.startRecording()
        if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) throw MicRecorder.StartRejected()
        return MicCapture.Event.Opened(source.name, rate, bufferBytes, echoState, noiseState)
    }

    private fun enableEffect(create: () -> AudioEffect?): Boolean? = try {
        create()?.setEnabled(true)?.let { it == AudioEffect.SUCCESS }
    } catch (e: RuntimeException) {
        false
    }

    override fun read(input: ShortArray): Int = record.read(input, 0, input.size)

    override fun stop() = safely { record.stop() }

    override fun close() {
        // 录音服务失效时部分方法可能抛异常，其余资源仍要释放。
        safely { echo?.release() }
        safely { noise?.release() }
        safely { record.release() }
    }

    private inline fun safely(action: () -> Unit) {
        try {
            action()
        } catch (e: RuntimeException) {
            // 设备或音效可能已经失效。
        }
    }
}
