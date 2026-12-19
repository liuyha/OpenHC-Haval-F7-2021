package io.github.gcbond.openhc.startup

import io.github.gcbond.openhc.connection.Phase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SilentConnectPolicyTest {
    @Test
    fun waitingForCableRequiresBothIdentityAndVpnConsent() {
        assertTrue(SilentConnectPolicy.canWaitForCable(identityLoaded = true, vpnGranted = true))
        assertFalse(SilentConnectPolicy.canWaitForCable(identityLoaded = false, vpnGranted = true))
        assertFalse(SilentConnectPolicy.canWaitForCable(identityLoaded = true, vpnGranted = false))
        assertFalse(SilentConnectPolicy.canWaitForCable(identityLoaded = false, vpnGranted = false))
    }

    @Test
    fun waitsForTheForegroundServiceOrOpensTheUiOnFailure() {
        assertEquals(SilentCheck.PENDING, SilentConnectPolicy.check(waiting = false, blocked = false, deadlineReached = false))
        assertEquals(SilentCheck.WAITING, SilentConnectPolicy.check(waiting = true, blocked = false, deadlineReached = false))
        assertEquals(SilentCheck.WAITING, SilentConnectPolicy.check(waiting = true, blocked = false, deadlineReached = true))
        assertEquals(SilentCheck.OPEN_UI, SilentConnectPolicy.check(waiting = false, blocked = true, deadlineReached = false))
        assertEquals(SilentCheck.OPEN_UI, SilentConnectPolicy.check(waiting = false, blocked = false, deadlineReached = true))
    }

    @Test
    fun onlyCablePromptsAndProjectionSurfaceOncePerAttempt() {
        val tracker = SilentSurfaceTracker()
        for (attempt in 1..2) {
            for (phase in Phase.entries) {
                val needsScreen = phase in setOf(Phase.USB_DEBUGGING_ON, Phase.PAIRING, Phase.PROJECTING)
                assertEquals(needsScreen, tracker.shouldSurface(false, phase, attempt) { true }, phase.name)
                assertFalse(tracker.shouldSurface(false, phase, attempt) { true }, phase.name)
            }
        }
    }

    @Test
    fun leavingTheAppOrEnablingSilentModeDoesNotReopenAnExistingProjection() {
        val tracker = SilentSurfaceTracker()
        val phase = Phase.PROJECTING
        assertFalse(tracker.shouldSurface(true, phase, 1) { error("已在前台，不读设置") })
        assertFalse(tracker.shouldSurface(false, phase, 1) { true })
        assertFalse(tracker.shouldSurface(false, phase, 2) { false })
        assertFalse(tracker.shouldSurface(false, phase, 2) { true })
        assertFalse(tracker.shouldSurface(false, Phase.WAITING_FOR_PHONE, 3) { error("等插线时不读设置") })
    }
}
