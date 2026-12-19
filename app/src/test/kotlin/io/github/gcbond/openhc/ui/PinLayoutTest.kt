package io.github.gcbond.openhc.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PinLayoutTest {
    @Test
    fun sixDigitsStayVisibleOnNarrowDisplays() {
        for (width in listOf(200f, 360f, 720f, 960f)) {
            val (box, gap) = PinLayout.pinRow(width, digits = 6, maxBox = PinLayout.PIN_BOX_COMPACT)
            assertTrue(box > 0f && box <= PinLayout.PIN_BOX_COMPACT)
            assertTrue(gap > 0f && 6 * (box + 2 * gap) <= width + 0.01f)
        }
    }

    @Test
    fun pinRowShrinksToWidth() {
        val (box, gap) = PinLayout.pinRow(width = 300f, digits = 6, maxBox = PinLayout.PIN_BOX)
        assertTrue(6 * (box + 2 * gap) <= 300f + 0.01f)
        val (wideBox, wideGap) = PinLayout.pinRow(width = 2000f, digits = 6, maxBox = PinLayout.PIN_BOX)
        assertEquals(PinLayout.PIN_BOX, wideBox)
        assertEquals(PinLayout.PIN_GAP, wideGap)
    }
}
