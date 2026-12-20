package io.github.gcbond.openhc.platform.media

import android.media.AudioRecord
import android.os.Process
import io.github.gcbond.openhc.platform.media.MicRecorder.Source
import java.io.Closeable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 车机麦克风采集：AudioRecord 单声道 16 位。音源优先 `VOICE_COMMUNICATION`（系统按通话处理，常自带回声消除），
 * 启动失败时退到 `MIC`、`VOICE_RECOGNITION`。读设备失效、连续读不到数据或连续 1 秒数字全零时优先用 MIC 恢复。
 *
 * 每 20ms 经 [Sink] 交出一块 [Format] 格式的 PCM（16 位小端交错）。设备开不了要的采样率时，按 [CAPTURE_RATES]
 * 依次试，用能开的采、重采样到要的（[PcmResampler]）；要双声道时把单声道复制成两个声道。
 *
 * 线程：[start] 在调用线程上开 AudioRecord（设备忙时会等待重试，别在协议线程上调），之后在自己的线程上阻塞读；
 * [Sink] 在采集线程上回调，交出的数组会复用，要留就复制。[close] 可以在任意线程调用，等采集线程退出。
 * 要有录音权限（调用方先检查）；没有时 [start] 返回 false。
 */
class MicCapture internal constructor(
    val format: Format,
    private val sink: Sink,
    private val listener: Listener,
    private val create: (Source, Int) -> MicRecorder,
) : Closeable {
    constructor(format: Format, sink: Sink, listener: Listener = Listener { }) :
        this(format, sink, listener, ::AndroidMicRecorder)

    /** 交出的格式：采样率和声道（16 位）。 */
    class Format(val sampleRate: Int, val channels: Int) {
        init {
            require(sampleRate in 8_000..48_000) { "麦克风采样率超出范围: $sampleRate" }
            require(channels in 1..2) { "只支持单声道和双声道: $channels" }
        }

        /** 20ms 一块的帧数和字节数。 */
        val chunkFrames: Int get() = sampleRate / CHUNKS_PER_SECOND
        val chunkBytes: Int get() = chunkFrames * channels * BYTES_PER_SAMPLE

        override fun toString() = "${sampleRate}Hz/${channels}声道/16位"
    }

    /** 一块 20ms 的 PCM：`data[0, length)`，数组会复用。 */
    fun interface Sink {
        fun onPcm(data: ByteArray, length: Int)
    }

    sealed class Event {
        /**
         * 开好了：实际音源、实际采样率（与 [Format] 不同时要重采样）、AudioRecord 缓冲；
         * 回声消除、降噪：null 表示未使用，true 已打开，false 有但没打开。
         */
        class Opened(
            val source: String,
            val captureRate: Int,
            val bufferBytes: Int,
            val echoCanceler: Boolean?,
            val noiseSuppressor: Boolean?,
        ) : Event() {
            override fun toString() = "麦克风开好：音源 $source，采 ${captureRate}Hz 单声道，缓冲 $bufferBytes 字节，" +
                "回声消除 ${effect(echoCanceler)}，降噪 ${effect(noiseSuppressor)}"
        }

        class OpenFailed(val reason: String) : Event() {
            override fun toString() = "麦克风开不了：$reason"
        }

        object WaitingForInput : Event() {
            override fun toString() = "系统已有录音，等待麦克风释放"
        }

        class Recovering(val reason: String, val attempt: Int, val delayMillis: Long) : Event() {
            override fun toString() = "麦克风$reason，${delayMillis}ms 后第 $attempt 次尝试恢复，优先用 MIC"
        }

        class ReadFailed(val code: Int) : Event() {
            override fun toString() = "读麦克风出错（$code）"
        }

        /**
         * 一段时间里的电平：最大的采样绝对值（0～32767）和全零的块数。开头 1 秒报一次，之后每 10 秒一次。
         * 一直是全零多半是被系统静音（例如应用不在前台）或麦克风被别的应用占着。
         */
        class Level(val chunks: Long, val peak: Int, val silentChunks: Long) : Event() {
            override fun toString() = "麦克风电平：最近 ${chunks * 1000 / CHUNKS_PER_SECOND}ms 峰值 ${describePeak(peak)}，" +
                "全零的块 $silentChunks/$chunks"
        }

        class Stopped(
            val chunks: Long,
            val readErrors: Long,
            val sinkErrors: Long,
            val peak: Int,
            val silentChunks: Long,
        ) : Event() {
            override fun toString() = "麦克风停止：交出 $chunks 块（${chunks * 1000 / CHUNKS_PER_SECOND}ms），读错 $readErrors 次，" +
                "下游出错 $sinkErrors 次；全程峰值 ${describePeak(peak)}，全零的块 $silentChunks"
        }

        internal fun effect(state: Boolean?) = when (state) {
            null -> "未使用"
            true -> "已开"
            false -> "没开成"
        }

        internal fun describePeak(peak: Int): String =
            if (peak == 0) "0（全是静音）" else "$peak（${"%.1f".format(java.util.Locale.ROOT, 20 * Math.log10(peak / 32768.0))} dBFS）"
    }

    fun interface Listener {
        fun onEvent(event: Event)
    }

    private class Opened(val recorder: MicRecorder, val info: Event.Opened)
    private val lock = Any()

    private val cancelled = CountDownLatch(1)
    private val closed: Boolean get() = cancelled.count == 0L
    private var recorder: MicRecorder? = null
    private var thread: Thread? = null
    private var started = false

    /** 只能调用一次。首次开录失败才查 [isInputBusy]，设备被占用时等释放再重试。 */
    fun start(isInputBusy: () -> Boolean = { false }): Boolean = synchronized(lock) {
        check(!started) { "start 只能调用一次" }
        started = true
        val opened = openForStart(isInputBusy) ?: return false
        try {
            thread = Thread({ loop(opened) }, "OpenHC-MicCapture").also { it.start() }
        } catch (e: RuntimeException) {
            release()
            throw e
        }
        true
    }

    /** 协议线程可直接调用，唤醒重试等待，不碰 AudioRecord、不等待锁。调用方仍需在工作线程上 [close]。 */
    fun cancel() = cancelled.countDown()

    /** 先阻止下一次打开，再用 stop 唤出阻塞读。读线程退出时释放，超时则在此兜底。 */
    override fun close() {
        cancel()
        val worker = synchronized(lock) {
            recorder?.stop()
            thread
        }
        try {
            if (worker !== Thread.currentThread()) worker?.join(JOIN_MILLIS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        } finally {
            synchronized(lock) { release() }
        }
    }

    /** 启动、替换和释放都在 lock 里进行，任何时候最多只持有一个录音设备。 */
    private fun release() {
        recorder?.close()
        recorder = null
    }

    /** 唤醒阶段可能还占着录音设备。把尝试分散到收音窗口，手机拆除或更换会话时立即让出线程。 */
    private fun openForStart(isInputBusy: () -> Boolean): Opened? {
        open(preferMic = false)?.let { return it }
        var remaining = START_RETRY_MILLIS.sum()
        for ((index, delay) in START_RETRY_MILLIS.withIndex()) {
            if (closed || remaining <= 0) return null
            val busy = isInputBusy()
            if (busy) {
                // 独占录音时不反复申请设备，释放后尽快按协商采样率开录。超时仍实际试一次。
                listener.onEvent(Event.WaitingForInput)
                do {
                    val wait = minOf(remaining, BUSY_POLL_MILLIS)
                    if (!waitUnlessCancelled(wait)) return null
                    remaining -= wait
                } while (remaining > 0 && isInputBusy())
            } else {
                val wait = minOf(remaining, delay)
                if (!waitForRetry("启动失败", index + 1, wait)) return null
                remaining -= wait
            }
            open(preferMic = true, round = if (busy) 0 else index + 1)?.let { return it }
        }
        return null
    }

    private fun waitForRetry(reason: String, attempt: Int, delay: Long): Boolean {
        if (closed) return false
        listener.onEvent(Event.Recovering(reason, attempt, delay))
        return waitUnlessCancelled(delay)
    }

    private fun waitUnlessCancelled(delay: Long): Boolean {
        return try {
            !cancelled.await(delay, TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
    }

    private fun open(preferMic: Boolean, round: Int = 0): Opened? {
        val failures = ArrayList<String>()
        val sources = if (preferMic) RECOVERY_SOURCES else Source.entries
        val rates = (listOf(format.sampleRate) + CAPTURE_RATES).distinct()
        for (source in sources) {
            for (index in rates.indices) {
                if (closed) return null
                val rate = rates[(round + index) % rates.size]
                var candidate: MicRecorder? = null
                try {
                    candidate = create(source, rate)
                    if (closed) return null
                    val info = candidate.start()
                    if (closed) return null
                    recorder = candidate
                    return Opened(candidate, info)
                } catch (e: SecurityException) {
                    cancel()
                    listener.onEvent(Event.OpenFailed("没有录音权限"))
                    return null
                } catch (e: RuntimeException) {
                    failures += "$source ${rate}Hz：${e.message}"
                    // 初始化成功但系统拒绝开录（F7 上 start -38）。先换音源，下一轮再换采样率。
                    if (e is MicRecorder.StartRejected) break
                } finally {
                    if (candidate !== recorder) candidate?.close()
                }
            }
        }
        listener.onEvent(Event.OpenFailed(failures.joinToString("；")))
        return null
    }

    private enum class Failure(val reason: String) {
        READ("读取失败"),
        SILENCE("连续 1 秒全零"),
    }

    private fun loop(first: Opened) {
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        } catch (e: RuntimeException) {
            // 车机不允许提优先级时仍可录音。
        }
        val stats = Stats()
        var opened = first
        var attempts = 0
        var switchedForSilence = false
        try {
            while (!closed) {
                listener.onEvent(opened.info)
                // 安静或被系统静音时全零也可能正常，只允许因此切换一次，不能反复打断录音。
                val failure = read(opened, stats, !switchedForSilence && attempts < MAX_RESTARTS) ?: break
                if (failure == Failure.SILENCE) switchedForSilence = true
                synchronized(lock) { release() }
                var next: Opened? = null
                while (!closed && next == null && attempts < MAX_RESTARTS) {
                    attempts++
                    if (!waitForRetry(failure.reason, attempts, RESTART_DELAY_MILLIS * attempts)) break
                    next = synchronized(lock) { open(preferMic = true, round = attempts - 1) }
                }
                opened = next ?: break
            }
        } finally {
            synchronized(lock) { release() }
            listener.onEvent(Event.Stopped(stats.chunks, stats.readErrors, stats.sinkErrors, stats.peak, stats.silent))
        }
    }

    private class Stats {
        var chunks = 0L
        var readErrors = 0L
        var sinkErrors = 0L
        var peak = 0
        var silent = 0L
    }

    /** 每次重开重新建立重采样器和零头缓冲，旧采样率的半块数据不能混入新设备。 */
    private fun read(opened: Opened, stats: Stats, detectSilence: Boolean): Failure? {
        val captureRate = opened.info.captureRate
        val inputFrames = captureRate / CHUNKS_PER_SECOND
        val input = ShortArray(inputFrames)
        val resampler = if (captureRate != format.sampleRate) PcmResampler(captureRate, format.sampleRate) else null
        val converted = ShortArray(resampler?.maxOutputFrames(inputFrames) ?: inputFrames)
        val chunkFrames = format.chunkFrames
        // 重采样后每次产出的帧数不固定，攒够 20ms 再交出。
        val pending = ShortArray(chunkFrames + converted.size)
        var pendingFrames = 0
        val out = ByteArray(format.chunkBytes)
        var failedReads = 0
        var consecutiveSilent = 0
        var windowChunks = 0L
        var windowPeak = 0
        var windowSilent = 0L
        var firstWindow = true
        while (!closed) {
            val n = try {
                opened.recorder.read(input)
            } catch (e: SecurityException) {
                listener.onEvent(Event.OpenFailed("录音权限被收回"))
                return null
            } catch (e: RuntimeException) {
                // 部分车机录音服务失效会抛异常而非返回负数。
                AudioRecord.ERROR_INVALID_OPERATION
            }
            if (closed) return null
            if (n <= 0) {
                stats.readErrors++
                failedReads++
                if (stats.readErrors <= MAX_READ_ERROR_EVENTS) listener.onEvent(Event.ReadFailed(n))
                if (n == AudioRecord.ERROR_INVALID_OPERATION || n == ERROR_DEAD_OBJECT || failedReads >= MAX_FAILED_READS) {
                    return Failure.READ
                }
                Thread.sleep(READ_ERROR_PAUSE_MILLIS)
                continue
            }
            failedReads = 0
            val produced = resampler?.process(input, n, converted) ?: n
            System.arraycopy(if (resampler != null) converted else input, 0, pending, pendingFrames, produced)
            pendingFrames += produced
            while (!closed && pendingFrames >= chunkFrames) {
                val chunkPeak = peakOf(pending, chunkFrames)
                if (chunkPeak == 0) {
                    stats.silent++
                    windowSilent++
                }
                if (chunkPeak > stats.peak) stats.peak = chunkPeak
                if (chunkPeak > windowPeak) windowPeak = chunkPeak
                windowChunks++
                PcmResampler.toLittleEndian(pending, chunkFrames, format.channels, out, 0)
                try {
                    sink.onPcm(out, format.chunkBytes)
                } catch (e: RuntimeException) {
                    stats.sinkErrors++
                }
                System.arraycopy(pending, chunkFrames, pending, 0, pendingFrames - chunkFrames)
                pendingFrames -= chunkFrames
                stats.chunks++
                // 开头 1 秒报一次电平，之后每 10 秒一次：分得清「采到的是静音」和「送出去了对方没收」。
                if ((firstWindow && windowChunks == LEVEL_FIRST_CHUNKS) || windowChunks >= LEVEL_EVERY_CHUNKS) {
                    firstWindow = false
                    listener.onEvent(Event.Level(windowChunks, windowPeak, windowSilent))
                    windowChunks = 0
                    windowPeak = 0
                    windowSilent = 0
                }
                if (detectSilence) {
                    consecutiveSilent = if (chunkPeak == 0) consecutiveSilent + 1 else 0
                    if (consecutiveSilent >= CHUNKS_PER_SECOND) return Failure.SILENCE
                }
            }
        }
        return null
    }

    private fun peakOf(samples: ShortArray, frames: Int): Int {
        var max = 0
        for (i in 0 until frames) {
            val v = samples[i].toInt()
            val a = if (v < 0) -v else v
            if (a > max) max = a
        }
        return minOf(max, Short.MAX_VALUE.toInt())
    }

    companion object {
        const val CHUNKS_PER_SECOND = 50
        private const val BYTES_PER_SAMPLE = 2

        /** 开不了要的采样率时依次试的采样率。 */
        val CAPTURE_RATES = listOf(48_000, 16_000, 44_100, 32_000, 8_000)

        private val RECOVERY_SOURCES = listOf(Source.MIC, Source.VOICE_RECOGNITION, Source.VOICE_COMMUNICATION)
        // 实车一次收音约 10 秒，提示音本身可能持续 3 秒。等待总计 8.1 秒，另留时间给系统开设备。
        private val START_RETRY_MILLIS = longArrayOf(100, 200, 400, 600, 800, 1_000, 1_000, 1_000, 1_500, 1_500)
        private const val BUSY_POLL_MILLIS = 100L
        private const val MAX_RESTARTS = 3
        private const val RESTART_DELAY_MILLIS = 50L
        private const val MAX_FAILED_READS = 10
        private const val MAX_READ_ERROR_EVENTS = 3
        private const val READ_ERROR_PAUSE_MILLIS = 10L
        private const val JOIN_MILLIS = 1_000L

        /** 电平统计：第一次在 1 秒（50 块）时报，之后每 10 秒（500 块）。 */
        private const val LEVEL_FIRST_CHUNKS = 50L
        private const val LEVEL_EVERY_CHUNKS = 500L

        /** `AudioRecord.ERROR_DEAD_OBJECT`（安卓 7.0 才有这个名字，值在老系统上一样）：录音服务没了，不用再读。 */
        private const val ERROR_DEAD_OBJECT = -6
    }
}
