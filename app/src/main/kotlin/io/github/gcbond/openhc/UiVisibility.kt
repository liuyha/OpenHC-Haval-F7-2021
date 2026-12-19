package io.github.gcbond.openhc

import android.app.Activity
import android.app.Application
import android.os.Bundle

/** 在主线程跟踪可见的 Activity，避免静默连接成功时重复打开界面。 */
internal class UiVisibility : Application.ActivityLifecycleCallbacks {

    private var started = 0

    /** 现在有界面看得见。主线程上读。 */
    val visible: Boolean get() = started > 0

    override fun onActivityStarted(activity: Activity) {
        started++
    }

    override fun onActivityStopped(activity: Activity) {
        if (started == 0) return
        started--
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
