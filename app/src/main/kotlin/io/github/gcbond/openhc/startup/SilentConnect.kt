package io.github.gcbond.openhc.startup

import android.content.BroadcastReceiver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import io.github.gcbond.openhc.IdentityLoader
import io.github.gcbond.openhc.OpenHcApp
import io.github.gcbond.openhc.platform.log.Log
import io.github.gcbond.openhc.platform.net.VpnConsent

/**
 * 静默开机时，保留开机广播直到连接服务进入前台，防止后台进程被提前回收。
 * 最多等待 [SilentConnectPolicy.SETTLE_LIMIT_MS]，启动失败时交给 [BootLaunchWatch] 打开首页。
 */
internal class SilentBootWatch(
    private val app: OpenHcApp,
    private val pending: BroadcastReceiver.PendingResult?,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val atMillis = System.currentTimeMillis()
    private val sinceBootMillis = SystemClock.elapsedRealtime()
    private val installStamp = BootStart.installedAtMillis(app)
    private var startedAt = 0L
    private var done = false

    fun start() {
        val kind = if (BootStartPolicy.isFreshBoot(sinceBootMillis)) "系统刚启动" else "系统已运行 ${sinceBootMillis / 60_000} 分钟"
        Log.i(BootStart.TAG, "收到开机广播（$kind），开机静默连接已开启，安卓 API ${Build.VERSION.SDK_INT}")
        val canWait = SilentConnectPolicy.canWaitForCable(
            identityLoaded = IdentityLoader.load(app) is IdentityLoader.Result.Loaded,
            vpnGranted = VpnConsent.isGranted(app),
        )
        if (!canWait) return openUi("缺少连接参数或 VPN 授权")
        // 先记一笔：进程之后被收掉的话，设置页至少知道开机广播送到了。
        record(BootOutcome.PENDING)
        app.connection.start()
        startedAt = SystemClock.elapsedRealtime()
        handler.postDelayed(::check, SilentConnectPolicy.POLL_MS)
    }

    private fun check() {
        if (done) return
        val deadline = SystemClock.elapsedRealtime() - startedAt >= SilentConnectPolicy.SETTLE_LIMIT_MS
        val connection = app.connection
        val state = connection.state.value
        val result = SilentConnectPolicy.check(
            waiting = connection.wantsForeground && connection.serviceInForeground,
            blocked = !state.active && state.notice != null && !connection.wantsForeground,
            deadlineReached = deadline,
        )
        when (result) {
            SilentCheck.PENDING -> handler.postDelayed(::check, SilentConnectPolicy.POLL_MS)
            SilentCheck.OPEN_UI -> openUi("未能在后台等待插线（${state.phase}）")
            SilentCheck.WAITING -> {
                done = true
                record(BootOutcome.SILENT_WIRED)
                Log.i(BootStart.TAG, "开机静默连接：服务已启动，等待插线")
                pending?.finish()
            }
        }
    }

    /** 改走原来打开界面的路：开机广播交给它接着握。 */
    private fun openUi(why: String) {
        done = true
        handler.removeCallbacksAndMessages(null)
        Log.i(BootStart.TAG, "开机静默连接：$why，改为打开界面")
        BootLaunchWatch(app, pending).start()
    }

    private fun record(outcome: BootOutcome) {
        try {
            BootStart.saveRecord(app, BootRecord(atMillis, sinceBootMillis, outcome, installStamp))
        } catch (e: RuntimeException) {
            Log.w(BootStart.TAG, "记录开机结果失败：${e.message}")
        }
    }
}

/**
 * 开机静默连接开着时，手机连上了、而界面不在前台，就把界面带到前台（规则见 [SilentSurfaceTracker]）。
 * 连接调度在主线程通知前台服务时同步检查。
 *
 * 安卓 10 起后台应用打开界面要悬浮窗权限：没有的话请求不报错、界面不出来，这时前台服务的通知还在，点它回到本应用。
 */
internal class ProjectionSurfacer(private val app: OpenHcApp) {
    private val tracker = SilentSurfaceTracker()

    /** 主线程。 */
    fun onStateChanged() {
        val state = app.connection.state.value
        val show = tracker.shouldSurface(app.uiVisibility.visible, state.phase, state.attempt) {
            BootStart.silentEffective(app)
        }
        if (!show) return
        val overlay = !BootStartPolicy.overlayRequired(Build.VERSION.SDK_INT) || BootStart.canDrawOverlays(app)
        Log.i(
            BootStart.TAG,
            "开机静默连接：第 ${state.attempt} 次连接 ${state.phase}，" +
                "界面不在前台，带到前台${if (overlay) "" else "（没有悬浮窗权限，多半被系统拦下）"}",
        )
        try {
            app.startActivity(BootStart.surfaceIntent(app))
        } catch (e: RuntimeException) {
            Log.w(BootStart.TAG, "带不到前台：${e.javaClass.simpleName}：${e.message}")
        }
    }
}
