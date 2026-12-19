package io.github.gcbond.openhc.ui

import io.github.gcbond.openhc.R
import io.github.gcbond.openhc.connection.ConnectionUiState
import io.github.gcbond.openhc.connection.Notice
import io.github.gcbond.openhc.connection.Phase
import io.github.gcbond.openhc.settings.Appearance
import io.github.gcbond.openhc.settings.CardStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DashboardTest {
    @Test
    fun firstLaunchAndUnknownStylesUseLightGlass() {
        assertEquals(Appearance(CardStyle.GLASS, dark = false), Appearance())
        assertEquals(CardStyle.GLASS, CardStyle.fromKey(null))
        assertEquals(CardStyle.GLASS, CardStyle.fromKey("unknown"))
        for (style in CardStyle.entries) {
            assertEquals(style, CardStyle.fromKey(style.key))
            val light = Appearance(style)
            assertEquals(style, light.copy(dark = true).style)
        }
    }

    @Test
    fun prototypeCanvasFitsTheHeadUnitAtDifferentDensities() {
        assertEquals(CarLayout(1f, compact = false, portrait = false), CarLayout.forWindow(1920, 720))
        assertEquals(CarLayout(.5f, compact = false, portrait = false), CarLayout.forWindow(960, 360))
        for ((width, height) in listOf(1280 to 720, 1024 to 600, 1920 to 720, 2560 to 1080)) {
            val layout = CarLayout.forWindow(width, height)
            assertFalse(layout.portrait)
            assertTrue(width / layout.density >= 1439f)
            assertTrue(height / layout.density >= 719f)
        }
        assertTrue(CarLayout.forWindow(720, 1280).portrait)
    }

    @Test
    fun settingsFollowPrototypeOrderWithAllCategoriesReachable() {
        assertEquals(
            listOf("PICTURE", "AUDIO", "APPEARANCE", "CONNECTION", "KEYS", "STARTUP", "DIAGNOSTICS", "ABOUT"),
            SettingsCategory.entries.map { it.name },
        )
    }

    @Test
    fun statusSeparatesPermissionsPairingAndConnectionProgress() {
        assertEquals(R.string.status_idle, statusLabel(ConnectionUiState()))
        assertEquals(R.string.status_vpn, statusLabel(ConnectionUiState(notice = Notice.VpnConsentRequired)))
        assertEquals(R.string.status_waiting, statusLabel(ConnectionUiState(phase = Phase.WAITING_FOR_PHONE)))
        assertEquals(R.string.status_confirm, statusLabel(ConnectionUiState(phase = Phase.CONFIRM_ON_PHONE)))
        assertEquals(R.string.status_pairing, statusLabel(ConnectionUiState(phase = Phase.PAIRING)))
        assertEquals(R.string.status_interrupted, statusLabel(ConnectionUiState(phase = Phase.REPLUG_REQUIRED)))
        assertEquals(R.string.phase_projecting, statusLabel(ConnectionUiState(phase = Phase.PROJECTING)))
    }
}
