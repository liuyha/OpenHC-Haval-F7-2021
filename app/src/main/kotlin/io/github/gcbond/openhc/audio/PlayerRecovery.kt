package io.github.gcbond.openhc.audio

/** 每个播放器各自记录失败。按创建时间限频，正常播放一段时间后出错可立即用下一包恢复。 */
internal class PlayerRecovery(private val createdAtMillis: Long) {
    enum class Action { REUSE, SKIP, REPLACE }

    @Volatile
    private var failed = false

    /** 播放线程遇到不可恢复的错误，不会再消费队列。 */
    fun markFailed() {
        failed = true
    }

    /** 在协议线程上决定新包的去向。换编码时原播放器无论如何都不能复用。 */
    fun forPacket(sameEncoding: Boolean, nowMillis: Long): Action = when {
        !sameEncoding -> Action.REPLACE
        !failed -> Action.REUSE
        nowMillis - createdAtMillis < RETRY_INTERVAL_MILLIS -> Action.SKIP
        else -> Action.REPLACE
    }

    private companion object {
        const val RETRY_INTERVAL_MILLIS = 1_000L
    }
}
