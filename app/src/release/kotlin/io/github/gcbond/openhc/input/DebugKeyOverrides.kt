package io.github.gcbond.openhc.input

/** 正式包：试验开关恒为关（调试构建里的同名对象才读系统属性）。 */
internal object DebugKeyOverrides {
    val voiceKeys: Set<Int> = emptySet()
    const val logAllKeys: Boolean = false
}
