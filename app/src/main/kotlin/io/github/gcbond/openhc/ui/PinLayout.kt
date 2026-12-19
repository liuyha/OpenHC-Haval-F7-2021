package io.github.gcbond.openhc.ui

import kotlin.math.max
import kotlin.math.min

/** 有线配对时按可用宽度缩放整行连接码，单位 dp。 */
internal object PinLayout {
    const val PIN_BOX = 100f
    const val PIN_BOX_COMPACT = 56f
    const val PIN_GAP = 16f
    private const val PIN_GAP_RATIO = 0.16f

    /** 返回每个方框的边长及左右各自的间距。 */
    fun pinRow(width: Float, digits: Int, maxBox: Float): Pair<Float, Float> {
        val w = width.coerceAtLeast(0f)
        val box = min(maxBox, rowLimit(w, digits)).coerceAtLeast(1f)
        return box to gapFor(box, w, digits)
    }

    /** 一行 [digits] 个方框（每个左右各留 [PIN_GAP_RATIO] 倍边长）放进 [width] 时，方框最大能多大。 */
    private fun rowLimit(width: Float, digits: Int): Float = width / (max(1, digits) * (1f + 2f * PIN_GAP_RATIO))

    /** 一行放得下就用固定间距，放不下按方框边长等比缩。 */
    private fun gapFor(box: Float, width: Float, digits: Int): Float =
        if (max(1, digits) * (box + 2 * PIN_GAP) <= width) PIN_GAP else box * PIN_GAP_RATIO
}
