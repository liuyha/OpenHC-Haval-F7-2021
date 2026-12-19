package io.github.gcbond.openhc.input

/** 调试构建中检查车机的方向盘键码，设置自定义语音键。 */
internal object DebugKeyOverrides {
    /**
     * `adb shell setprop debug.openhc.voice_keys 304,312`：这些车机键码当「语音键」，连接中收到就给手机发语音助手键
     * （试方向盘语音键能不能唤起手机的语音助手）。清空关掉。
     */
    val voiceKeys: Set<Int>
        get() = property("debug.openhc.voice_keys").split(',').mapNotNull { it.trim().toIntOrNull()?.takeIf { code -> code in 1..0xFFFF } }.toSet()

    /** 调试构建里主界面收到的每个按键都记进日志，看方向盘各键的键码。 */
    const val logAllKeys: Boolean = true

    private fun property(key: String): String = try {
        Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, key) as? String ?: ""
    } catch (e: ReflectiveOperationException) {
        ""
    } catch (e: RuntimeException) {
        ""
    }
}
