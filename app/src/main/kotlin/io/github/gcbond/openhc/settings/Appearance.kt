package io.github.gcbond.openhc.settings

/** 存储值独立于界面文案和枚举顺序。日夜模式、卡片风格可以分别更改。 */
enum class CardStyle(val key: String) {
    GLASS("glass"), SOFT("soft"), FLAT("flat");

    companion object {
        fun fromKey(value: String?) = entries.firstOrNull { it.key == value } ?: GLASS
    }
}

data class Appearance(val style: CardStyle = CardStyle.GLASS, val dark: Boolean = false)
