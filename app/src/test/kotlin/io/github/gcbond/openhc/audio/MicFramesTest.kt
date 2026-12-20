package io.github.gcbond.openhc.audio

import io.github.gcbond.openhc.core.dmsdp.audio.MicCodec
import io.github.gcbond.openhc.core.dmsdp.audio.MicParameters
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

class MicFramesTest {
    private fun pcm() = MicParameters("42", 16_000, 1, 16, MicCodec.PCM, "")

    @Test
    fun formatSwitchDiscardsQueuedWakeAudioAndReleasesCapacity() {
        val frames = MicFrames(1)
        val wake = pcm()
        frames.active = wake
        val pending = assertNotNull(frames.enqueue(wake, ByteArray(640)))
        assertNull(frames.enqueue(wake, ByteArray(640)))

        val speech = MicParameters("42", 48_000, 2, 16, MicCodec.AAC, "")
        frames.active = speech
        assertNull(pending())
        val bytes = byteArrayOf(1, 2, 3)
        val fresh = assertNotNull(frames.enqueue(speech, bytes))
        assertSame(bytes, fresh())
    }

    @Test
    fun disconnectInvalidatesPendingFramesEvenIfSessionIdAndFormatAreReused() {
        val frames = MicFrames(2)
        val first = pcm()
        frames.active = first
        val a = assertNotNull(frames.enqueue(first, ByteArray(640)))
        val b = assertNotNull(frames.enqueue(first, ByteArray(640)))
        frames.active = null
        assertNull(a())
        frames.active = pcm()
        assertNull(b())
    }
}
