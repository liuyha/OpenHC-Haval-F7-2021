package io.github.gcbond.openhc.startup

import io.github.gcbond.openhc.connection.Phase

/** 静默开机时，前台服务尚未启动、已在等待插线，或需要打开界面处理问题。 */
enum class SilentCheck { PENDING, WAITING, OPEN_UI }

object SilentConnectPolicy {
    const val SETTLE_LIMIT_MS = 5_000L
    const val POLL_MS = 250L

    /** 缺少连接参数或 VPN 授权时，让首页显示提示或申请授权。 */
    fun canWaitForCable(identityLoaded: Boolean, vpnGranted: Boolean): Boolean = identityLoaded && vpnGranted

    /** 服务已进入前台才算成功，否则在启动失败或超时时打开界面。 */
    fun check(waiting: Boolean, blocked: Boolean, deadlineReached: Boolean): SilentCheck = when {
        waiting -> SilentCheck.WAITING
        blocked || deadlineReached -> SilentCheck.OPEN_UI
        else -> SilentCheck.PENDING
    }
}

/**
 * 静默连接时，只有需要看车机屏幕的阶段才把界面带到前台。
 * 每个阶段在同一次连接中只处理一次，避免车主离开后重复打开。只在主线程调用。
 */
class SilentSurfaceTracker {
    private var lastAttempt = 0
    private val seen = mutableSetOf<Phase>()

    fun shouldSurface(uiVisible: Boolean, phase: Phase, attempt: Int, silent: () -> Boolean): Boolean {
        if (attempt != lastAttempt) {
            seen.clear()
            lastAttempt = attempt
        }
        return when (phase) {
            Phase.PROJECTING, Phase.PAIRING, Phase.USB_DEBUGGING_ON -> seen.add(phase) && !uiVisible && silent()
            else -> false
        }
    }
}
