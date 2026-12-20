package io.github.gcbond.openhc.audio

import io.github.gcbond.openhc.audio.PlayerRecovery.Action
import kotlin.test.Test
import kotlin.test.assertEquals

class PlayerRecoveryTest {
    @Test
    fun failedMusicPlayerIsReplacedOnNextPacketWithoutInterruptingNavigation() {
        val music = PlayerRecovery(0)
        val navigation = PlayerRecovery(2_000)
        assertEquals(Action.REUSE, music.forPacket(true, 20_000))
        music.markFailed()
        assertEquals(Action.REPLACE, music.forPacket(true, 20_005))
        assertEquals(Action.REUSE, navigation.forPacket(true, 20_005))
        val replacement = PlayerRecovery(20_005)
        assertEquals(Action.REUSE, replacement.forPacket(true, 20_010))
    }

    @Test
    fun repeatedStartupFailuresRetryAtMostOncePerSecond() {
        var player = PlayerRecovery(0).also { it.markFailed() }
        val retries = mutableListOf<Long>()
        for (time in 5L..3_000L step 5) {
            when (player.forPacket(true, time)) {
                Action.REUSE -> error("不能继续给已退出的播放线程送包")
                Action.SKIP -> Unit
                Action.REPLACE -> {
                    retries += time
                    player = PlayerRecovery(time).also { it.markFailed() }
                }
            }
        }
        assertEquals(listOf(1_000L, 2_000L, 3_000L), retries)
    }

    @Test
    fun changedEncodingCanStartEvenDuringRetryDelay() {
        val player = PlayerRecovery(100)
        assertEquals(Action.REPLACE, player.forPacket(false, 110))
        player.markFailed()
        assertEquals(Action.SKIP, player.forPacket(true, 120))
        assertEquals(Action.REPLACE, player.forPacket(false, 130))
    }
}
