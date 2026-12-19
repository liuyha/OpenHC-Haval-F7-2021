package io.github.gcbond.openhc

import android.app.Application
import io.github.gcbond.openhc.connection.ConnectionController
import io.github.gcbond.openhc.diagnostics.LogRecorder
import io.github.gcbond.openhc.startup.ProjectionSurfacer

class OpenHcApp : Application() {

    /** 有线投屏的总调度，进程内唯一。 */
    val connection: ConnectionController by lazy { ConnectionController(this) }

    /** 本应用有没有界面在前台。 */
    internal val uiVisibility = UiVisibility()

    /** 开机静默连接：手机连上时把界面带到前台（静默关着时什么都不做）。 */
    private val surfacer by lazy { ProjectionSurfacer(this) }

    override fun onCreate() {
        super.onCreate()
        // 一启动就开始记自己的日志（「设置 → 诊断 → 导出诊断日志」用），越早越能把启动过程记全。
        LogRecorder.start(this)
        registerActivityLifecycleCallbacks(uiVisibility)
        connection.addHostListener { surfacer.onStateChanged() }
    }
}
