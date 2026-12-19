package io.github.gcbond.openhc.settings

import io.github.gcbond.openhc.connection.Phase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReconnectReminderTest {
    private val base = mapOf(
        PendingSetting.CLARITY to "standard",
        PendingSetting.UI_SCALE to "100",
    )

    private fun after(vararg changes: Pair<PendingSetting, String>) = base + changes

    @Test
    fun nothingToSayWhenNoConnectionIsRunning() {
        val changed = ReconnectReminder.changed(base, after(PendingSetting.CLARITY to "high"), wiredActive = false)
        assertTrue(changed.isEmpty())
    }

    @Test
    fun listsChangedItemsInPageOrder() {
        val changed = ReconnectReminder.changed(
            base,
            after(PendingSetting.UI_SCALE to "85", PendingSetting.CLARITY to "high"),
            wiredActive = true,
        )
        assertEquals(listOf(PendingSetting.UI_SCALE, PendingSetting.CLARITY), changed)
    }

    @Test
    fun newlyExposedAudioOptionsRemindOnlyForAnActiveConnection() {
        val audio = listOf(
            PendingSetting.MIC_ENABLED, PendingSetting.NAVIGATION_GAIN,
            PendingSetting.AUDIO_CODEC, PendingSetting.MULTI_BUS,
        )
        val next = base + audio.associateWith { "changed" }
        assertEquals(audio, ReconnectReminder.changed(base, next, wiredActive = true))
        assertTrue(ReconnectReminder.changed(base, next, wiredActive = false).isEmpty())
    }

    @Test
    fun changedBackToTheSameValueIsNotAChange() {
        assertTrue(ReconnectReminder.changed(base, after(), wiredActive = true).isEmpty())
    }

    @Test
    fun whichPhasesHaveAlreadyReadTheSettings() {
        for (phase in listOf(Phase.WAITING_FOR_PHONE, Phase.CONNECTING, Phase.PAIRING, Phase.PROJECTING)) {
            assertTrue(ReconnectReminder.wiredUsesOldSettings(phase), "$phase")
        }
        for (phase in listOf(Phase.IDLE, Phase.STOPPING, Phase.REPLUG_REQUIRED)) {
            assertFalse(ReconnectReminder.wiredUsesOldSettings(phase), "$phase")
        }
    }
}
