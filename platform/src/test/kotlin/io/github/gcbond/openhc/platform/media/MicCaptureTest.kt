package io.github.gcbond.openhc.platform.media

import io.github.gcbond.openhc.platform.media.MicRecorder.Source
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 用可控的录音设备跑真实采集循环，不依赖安卓音频服务。 */
class MicCaptureTest {
    private val format = MicCapture.Format(16_000, 1)

    private class Fake(
        val source: Source,
        val rate: Int,
        private val failStart: Boolean = false,
        private val readBlock: (ShortArray) -> Int,
    ) : MicRecorder {
        var releases = 0
        val stopped = CountDownLatch(1)

        override fun start(): MicCapture.Event.Opened {
            if (failStart) throw MicRecorder.StartRejected()
            return MicCapture.Event.Opened(source.name, rate, 0, null, null)
        }

        override fun read(input: ShortArray) = readBlock(input)
        override fun stop() = stopped.countDown()
        override fun close() { releases++ }
    }

    @Test
    fun startFailureTriesMicAndCloseDiscardsLastRead() {
        val records = mutableListOf<Fake>()
        val reading = CountDownLatch(1)
        var chunks = 0
        val capture = MicCapture(format, { _, _ -> chunks++ }, {}) { source, rate ->
            if (source == Source.VOICE_COMMUNICATION && rate != format.sampleRate) error("初始化失败")
            lateinit var device: Fake
            device = Fake(source, rate, failStart = source == Source.VOICE_COMMUNICATION) { input ->
                reading.countDown()
                device.stopped.await(3, TimeUnit.SECONDS)
                input.size // stop 唤出的最后一次读不能交给下游
            }
            records += device
            device
        }
        capture.use {
            assertTrue(it.start())
            assertTrue(reading.await(3, TimeUnit.SECONDS))
        }
        capture.close()
        assertEquals(listOf(Source.VOICE_COMMUNICATION, Source.MIC), records.map { it.source })
        assertTrue(records.all { it.releases == 1 })
        assertEquals(0, chunks)
    }

    @Test
    fun silenceAfterWakeSwitchesOnceAndForwardsSubsequentSpeech() {
        val records = mutableListOf<Fake>()
        var chunks = 0
        val speech = CountDownLatch(1)
        lateinit var capture: MicCapture
        capture = MicCapture(format, { bytes, length ->
            chunks++
            if (chunks > 100 && length == format.chunkBytes && bytes[0] == 42.toByte()) {
                speech.countDown()
                capture.close()
            }
        }, {}) { source, rate ->
            var reads = 0
            Fake(source, rate) { input ->
                reads++
                // 通话源先有 49 块全零、1 块声音再连续 50 块全零。备用源先有 100 块全零。
                val speaking = if (source == Source.VOICE_COMMUNICATION) reads == 50 else reads > 100
                input.fill(if (speaking) 42 else 0)
                input.size
            }.also { records += it }
        }
        capture.use {
            assertTrue(it.start())
            assertTrue(speech.await(3, TimeUnit.SECONDS))
        }
        assertEquals(201, chunks)
        assertEquals(listOf(Source.VOICE_COMMUNICATION, Source.MIC), records.map { it.source })
        assertTrue(records.all { it.releases == 1 })
    }

    @Test
    fun deviceLossResetsPendingSamplesAndResamplesTheNewSource() {
        var firstByte: Byte? = null
        val delivered = CountDownLatch(1)
        lateinit var capture: MicCapture
        capture = MicCapture(format, { bytes, _ ->
            firstByte = bytes[0]
            delivered.countDown()
            capture.close()
        }, {}) { source, rate ->
            if (source == Source.MIC && rate != 48_000) error("不支持")
            var reads = 0
            Fake(source, rate) { input ->
                if (source == Source.MIC) {
                    input.fill(42)
                    input.size
                } else {
                    input.fill(7)
                    if (++reads == 1) input.size / 2 else -6
                }
            }
        }
        capture.use {
            assertTrue(it.start())
            assertTrue(delivered.await(3, TimeUnit.SECONDS))
        }
        assertEquals(42.toByte(), firstByte)
    }

    @Test
    fun repeatedEmptyOrFailedReadsAndExceptionsHaveABoundedRetryBudget() {
        val records = mutableListOf<Fake>()
        val stopped = CountDownLatch(1)
        val capture = MicCapture(format, { _, _ -> }, { if (it is MicCapture.Event.Stopped) stopped.countDown() }) { source, rate ->
            Fake(source, rate) {
                when (records.size) {
                    1 -> 0
                    2 -> -1
                    3 -> error("录音服务失效")
                    else -> -3
                }
            }.also { records += it }
        }
        capture.use {
            assertTrue(it.start())
            assertTrue(stopped.await(3, TimeUnit.SECONDS))
        }
        assertEquals(4, records.size)
        assertTrue(records.all { it.releases == 1 })
    }

    @Test
    fun closingDuringRecoveryNeverReopensMicrophone() {
        val stopped = CountDownLatch(1)
        var attempts = 0
        lateinit var capture: MicCapture
        capture = MicCapture(format, { _, _ -> }, {
            if (it is MicCapture.Event.Recovering) capture.close()
            if (it is MicCapture.Event.Stopped) stopped.countDown()
        }) { source, rate ->
            attempts++
            Fake(source, rate) { -6 }
        }
        capture.use {
            assertTrue(it.start())
            assertTrue(stopped.await(3, TimeUnit.SECONDS))
        }
        assertEquals(1, attempts)
    }

    @Test
    fun busyMicrophoneGetsAnotherChanceWithoutANewSession() {
        var available = false
        val received = CountDownLatch(1)
        val capture = MicCapture(format, { _, _ -> received.countDown() }, {
            if (it is MicCapture.Event.Recovering) available = true
        }) { source, rate ->
            check(available) { "唤醒录音设备仍被占用" }
            Fake(source, rate) { input ->
                input.fill(42)
                input.size
            }
        }
        capture.use {
            assertTrue(it.start())
            assertTrue(received.await(3, TimeUnit.SECONDS))
        }
    }

    @Test
    fun rejectedStartsAreSpacedOutAndVoiceRecognitionCanDeliverTheFollowUp() {
        val records = mutableListOf<Fake>()
        val received = CountDownLatch(1)
        var elapsed = 0L
        val capture = MicCapture(format, { bytes, length ->
            if (length == 640 && bytes[0] == 42.toByte()) received.countDown()
        }, {
            if (it is MicCapture.Event.Recovering) elapsed += it.delayMillis
        }) { source, rate ->
            // 仿真实车，启动后 3 秒内一直被占用，释放后仅语音识别音源可以用。
            val busy = elapsed < 3_000 || source != Source.VOICE_RECOGNITION
            Fake(source, rate, failStart = busy) { input ->
                input.fill(42)
                input.size
            }.also { records += it }
        }
        capture.use {
            assertTrue(it.start())
            assertTrue(received.await(2, TimeUnit.SECONDS))
        }
        assertEquals(Source.VOICE_RECOGNITION, records.last().source)
        assertTrue(records.size < 30, "同一轮被拒绝后不能把所有采样率再试一遍")
        assertTrue(records.all { it.releases == 1 })
    }

    @Test
    fun whenAnActiveRecordingIsVisibleWaitForReleaseBeforeReopening() {
        var polls = 0
        var waits = 0
        val records = mutableListOf<Fake>()
        val received = CountDownLatch(1)
        val capture = MicCapture(format, { _, _ -> received.countDown() }, {
            if (it is MicCapture.Event.WaitingForInput) waits++
        }) { source, rate ->
            Fake(source, rate, failStart = polls < 4) { input ->
                input.fill(42)
                input.size
            }.also { records += it }
        }
        capture.use {
            assertTrue(it.start { ++polls < 4 })
            assertTrue(received.await(1, TimeUnit.SECONDS))
        }
        assertEquals(1, waits)
        assertEquals(Source.entries + Source.MIC, records.map { it.source })
        assertEquals(format.sampleRate, records.last().rate)
        assertTrue(records.all { it.releases == 1 })
    }

    @Test
    fun replacingAWakeSessionCancelsProbesBeforeTheNextSessionStarts() {
        val worker = Executors.newSingleThreadExecutor()
        val creating = CountDownLatch(1)
        val resume = CountDownLatch(1)
        val records = mutableListOf<Fake>()
        val wake = MicCapture(format, { _, _ -> error("旧会话不能再送声音") }, {}) { source, rate ->
            creating.countDown()
            resume.await(2, TimeUnit.SECONDS)
            Fake(source, rate, failStart = true) { -3 }.also { records += it }
        }
        val received = CountDownLatch(1)
        val speech = MicCapture(format, { _, _ -> received.countDown() }, {}) { source, rate ->
            Fake(source, rate) { input ->
                input.fill(42)
                input.size
            }
        }
        try {
            val old = worker.submit<Boolean> { wake.start() }
            assertTrue(creating.await(2, TimeUnit.SECONDS))
            wake.cancel()
            resume.countDown()
            val fresh = worker.submit<Boolean> {
                wake.close()
                speech.start()
            }
            assertFalse(old.get(1, TimeUnit.SECONDS))
            assertTrue(fresh.get(1, TimeUnit.SECONDS))
            assertTrue(received.await(1, TimeUnit.SECONDS))
            assertEquals(1, records.single().releases)
        } finally {
            resume.countDown()
            wake.close()
            speech.close()
            worker.shutdownNow()
        }
    }

    @Test
    fun cancelWhileWaitingForAnotherStartDoesNotTryAnotherSource() {
        val records = mutableListOf<Fake>()
        lateinit var capture: MicCapture
        capture = MicCapture(format, { _, _ -> }, {
            if (it is MicCapture.Event.Recovering) capture.cancel()
        }) { source, rate ->
            Fake(source, rate, failStart = true) { -3 }.also { records += it }
        }
        capture.use { assertFalse(it.start()) }
        assertEquals(Source.entries.toList(), records.map { it.source })
        assertTrue(records.all { it.releases == 1 })
    }

    @Test
    fun permissionFailureDoesNotTryOtherSources() {
        var attempts = 0
        val capture = MicCapture(format, { _, _ -> }, {}) { _, _ ->
            attempts++
            throw SecurityException()
        }
        capture.use { assertFalse(it.start()) }
        assertEquals(1, attempts)
    }
}
