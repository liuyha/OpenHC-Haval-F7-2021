package io.github.gcbond.openhc.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import io.github.gcbond.openhc.core.dmsdp.audio.MicCodec
import io.github.gcbond.openhc.core.dmsdp.audio.MicEvent
import io.github.gcbond.openhc.core.dmsdp.audio.MicParameters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** 限已授权的旧版模拟器。用系统独占录音模拟唤醒服务，释放后确认同一条连接能交出 PCM。 */
class AssistantMicTest {
    @SuppressLint("MissingPermission")
    @Test
    fun followUpSessionRecoversAfterTheWakeRecorderReleasesTheMic() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(Build.HARDWARE == "ranchu" && Build.VERSION.SDK_INT in 24..28 && MicPermission.granted(app))
        val pending = LinkedBlockingQueue<() -> ByteArray?>()
        val mono = AudioFormat.CHANNEL_IN_MONO
        val pcm = AudioFormat.ENCODING_PCM_16BIT
        val size = AudioRecord.getMinBufferSize(16_000, mono, pcm)
        val busy = AudioRecord(MediaRecorder.AudioSource.MIC, 16_000, mono, pcm, maxOf(size, 3_200))
        fun start(id: String) = MicEvent.Started(MicParameters(id, 16_000, 1, 16, MicCodec.PCM, ""))
        MicInput(app, 1).use { mic ->
            mic.attach { pending.add(it) }
            try {
                busy.startRecording()
                assertEquals(AudioRecord.RECORDSTATE_RECORDING, busy.recordingState)
                assertTrue(MicAvailability.occupied(app))
                mic.onMicEvent(start("1"))
                SystemClock.sleep(50)
                mic.onMicEvent(start("2"))
                assertNull(pending.poll(3_200, TimeUnit.MILLISECONDS))
            } finally {
                busy.release()
            }
            repeat(10) {
                val block = pending.poll(1, TimeUnit.SECONDS)?.invoke()
                assertNotNull("占用解除后应在第二个会话连续采集", block)
                assertEquals(640, block!!.size)
            }
            assertTrue(MicAvailability.occupied(app))
        }
        assertFalse(MicAvailability.occupied(app))
        assertTrue(pending.all { it() == null })
    }
}
