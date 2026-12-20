package io.github.gcbond.openhc.connection

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.usb.UsbManager
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test

class UsbAutoConnectTest {
    @Test
    fun attachFilterIsEnabledByDefaultAndCanBeDisabledAndRestored() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val pm = app.packageManager
        val alias = ComponentName(app.packageName, "io.github.gcbond.openhc.UsbAttachAlias")
        val attach = Intent(UsbManager.ACTION_USB_DEVICE_ATTACHED).setPackage(app.packageName)
        val original = pm.getComponentEnabledSetting(alias)
        fun checkEnabled(enabled: Boolean) {
            assertEquals(enabled, UsbAutoConnect.isEnabled(app))
            @Suppress("DEPRECATION")
            val matches = pm.queryIntentActivities(attach, 0)
            assertEquals(enabled, matches.any { it.activityInfo.name == alias.className })
        }
        try {
            pm.setComponentEnabledSetting(alias, PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, PackageManager.DONT_KILL_APP)
            checkEnabled(true)
            UsbAutoConnect.setEnabled(app, false)
            checkEnabled(false)
            UsbAutoConnect.setEnabled(app, true)
            checkEnabled(true)
            // 旧版本显式打开的开关，更新后仍保持打开。
            pm.setComponentEnabledSetting(alias, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            checkEnabled(true)
        } finally {
            pm.setComponentEnabledSetting(alias, original, PackageManager.DONT_KILL_APP)
        }
    }
}
