package io.github.gcbond.openhc.audio

import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import io.github.gcbond.openhc.platform.media.AudioFocusController
import io.github.gcbond.openhc.platform.media.AudioFocusPolicy
import io.github.gcbond.openhc.platform.media.AudioPlayer
import io.github.gcbond.openhc.platform.media.AudioUsage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** 让两条真实的 AudioTrack 播放静音 PCM，验证导航反复放空、重启后音乐仍能写入和放完。 */
class AudioPlaybackTest {
    private val format = AudioPlayer.Format(48_000, 2, AudioPlayer.Encoding.PCM_16)
    private val block = ByteArray(format.sampleRate / 50 * format.frameBytes)

    private class Events : AudioPlayer.Listener {
        val events = LinkedBlockingQueue<AudioPlayer.Event>()

        override fun onAudioPlayerEvent(event: AudioPlayer.Event) {
            events.add(event)
        }

        inline fun <reified T : AudioPlayer.Event> await(feed: () -> Unit = {}) {
            val end = SystemClock.elapsedRealtime() + 5_000
            while (SystemClock.elapsedRealtime() < end) {
                feed()
                val event = events.poll(10, TimeUnit.MILLISECONDS) ?: continue
                if (event is AudioPlayer.Event.Failed) error(event.toString())
                if (event is T) return
            }
            error("没有等到 ${T::class.java.simpleName}")
        }
    }

    @Test
    fun assistantFinishesWithoutReleasingMusicFocusOrPausingAgainOnAShortGap() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val focusStates = LinkedBlockingQueue<Boolean>()
        val phone = LinkedBlockingQueue<AudioFocusPolicy.PhoneChange>()
        val volumes = LinkedBlockingQueue<Float>()
        val focus = AudioFocusController(app, object : AudioFocusController.Listener {
            override fun onVolume(usage: AudioUsage, volume: Float) {
                if (usage == AudioUsage.MEDIA) volumes.add(volume)
            }
            override fun onMediaFocus(held: Boolean) { focusStates.add(held) }
            override fun onPhoneChange(change: AudioFocusPolicy.PhoneChange) { phone.add(change) }
            override fun onLog(message: String) = Unit
        })
        fun player(usage: AudioUsage, events: Events) = AudioPlayer(format, { event ->
            when (event) {
                is AudioPlayer.Event.Started, is AudioPlayer.Event.Resumed -> focus.soundStarted(usage)
                is AudioPlayer.Event.Starved -> focus.soundStopped(usage)
                else -> Unit
            }
            events.onAudioPlayerEvent(event)
        }, usage = usage)
        val mediaEvents = Events()
        val voiceEvents = Events()
        val music = player(AudioUsage.MEDIA, mediaEvents)
        val voice = player(AudioUsage.ASSISTANT, voiceEvents)
        fun burst(player: AudioPlayer) = repeat(6) { player.queuePcm(block, 0, block.size, false) }
        try {
            focus.phoneRequested(AudioUsage.MEDIA)
            assertEquals(true, focusStates.poll(3, TimeUnit.SECONDS))
            burst(music)
            mediaEvents.await<AudioPlayer.Event.Started>()
            focus.phoneRequested(AudioUsage.ASSISTANT, AudioFocusPolicy.Gain.TRANSIENT)
            burst(voice)
            voiceEvents.await<AudioPlayer.Event.Started>()
            focus.phoneAbandoned(AudioUsage.MEDIA)
            focus.assistantStateChanged(true)
            assertEquals(0.3f, volumes.poll(3, TimeUnit.SECONDS))
            voiceEvents.await<AudioPlayer.Event.Starved>()
            mediaEvents.await<AudioPlayer.Event.Starved>()
            assertNull(focusStates.poll(AudioFocusPolicy.MEDIA_RELEASE_MILLIS + 100, TimeUnit.MILLISECONDS))

            focus.phoneRequested(AudioUsage.ASSISTANT, AudioFocusPolicy.Gain.TRANSIENT)
            burst(voice)
            voiceEvents.await<AudioPlayer.Event.Resumed>()
            focus.phoneAbandoned(AudioUsage.MEDIA)
            focus.assistantStateChanged(false)
            assertEquals(1f, volumes.poll(3, TimeUnit.SECONDS))
            focus.phoneRequested(AudioUsage.MEDIA)
            burst(music)
            mediaEvents.await<AudioPlayer.Event.Resumed>()
            // 实车中手机重新播放后又出现了 784ms 的包间隔。短暂断流时保持音轨在播放状态。
            assertNull(mediaEvents.events.poll(784, TimeUnit.MILLISECONDS))
            focus.phoneRequested(AudioUsage.MEDIA)
            burst(music)
            assertNull(mediaEvents.events.poll(500, TimeUnit.MILLISECONDS))
            mediaEvents.await<AudioPlayer.Event.Starved>()
            assertTrue(focusStates.isEmpty())
            assertTrue(phone.isEmpty())
        } finally {
            voice.close()
            music.close()
            focus.close()
        }
        assertEquals(false, focusStates.poll(3, TimeUnit.SECONDS))
    }

    @Test
    fun musicContinuesAcrossNavigationBurstsAndCanResumeAfterAnInterruption() {
        val musicEvents = Events()
        val navEvents = Events()
        val music = AudioPlayer(format, musicEvents, usage = AudioUsage.MEDIA)
        val nav = AudioPlayer(format, navEvents, usage = AudioUsage.NAVIGATION)
        fun feedMusic() {
            if (music.queuedMillis < 100) music.queuePcm(block, 0, block.size, false)
        }
        try {
            musicEvents.await<AudioPlayer.Event.Started>(::feedMusic)
            repeat(10) { index ->
                repeat(6) { nav.queuePcm(block, 0, block.size, false) }
                if (index == 0) navEvents.await<AudioPlayer.Event.Started>(::feedMusic)
                else navEvents.await<AudioPlayer.Event.Resumed>(::feedMusic)
                navEvents.await<AudioPlayer.Event.Starved>(::feedMusic)
            }
            musicEvents.await<AudioPlayer.Event.Starved>()
            musicEvents.await<AudioPlayer.Event.Resumed>(::feedMusic)
            musicEvents.await<AudioPlayer.Event.Starved>()
        } finally {
            nav.close()
            music.close()
            assertTrue(nav.awaitReleased(3_000))
            assertTrue(music.awaitReleased(3_000))
        }
    }
}
