package io.github.gcbond.openhc.connection

import io.github.gcbond.openhc.core.common.identity.BluetoothAddress

/** 车机蓝牙地址取自哪里。 */
enum class BluetoothSource {
    /** 车机系统属性。 */
    SYSTEM_PROPERTY,

    /** 旧版设置里保存的地址。 */
    MANUAL,

    /** 都没有：按取不到处理（线上发 `02:00:00:00:00:00`，设备 ID 按退化规则算）。 */
    UNAVAILABLE,

    /**
     * 有线专用：系统里读不到、也没手填时，本应用生成一个固定的地址存在本机（[BluetoothAddressPolicy.generate]）。
     * 按占位地址算身份时，手机第一次配对能过，之后免码回连一律验签失败（errorCode 17）；换成一个固定的普通地址就好。
     */
    GENERATED,
}

/** 选定的车机蓝牙地址。[address] 是大写、冒号分隔的文本；取不到时为 null。 */
data class BluetoothChoice(val address: String?, val source: BluetoothSource)

/**
 * 车机蓝牙地址怎么定。纯逻辑。
 *
 * 安卓 6.0 起普通应用读不到本机蓝牙地址（系统只给 `02:00:00:00:00:00`）。有的车机系统把它放在一个普通应用可读的
 * 系统属性里（[SYSTEM_PROPERTY_KEYS]：部分车机写在 `persist.sys.bt_addr`，德赛西威一类车机写在
 * `persist.vehicle.bt.mac_addr`），按顺序取第一个有效的。优先沿用旧版手填的地址，以免已有的有线配对失效。
 * 新装时如果系统属性不可用，使用本机生成并保存的固定地址。这个字段只用作协议标识。
 *
 * 地址参与 carInfo、控制通道握手、认证身份和设备信息里的本机标识：**地址变了，手机会把车机当成另一台车**，
 * 之前的配对记录对不上，要重新输入连接码。
 */
object BluetoothAddressPolicy {
    /** 存车机蓝牙地址的系统属性，按顺序读，取第一个有效的。 */
    val SYSTEM_PROPERTY_KEYS = listOf("persist.sys.bt_addr", "persist.vehicle.bt.mac_addr")

    /** 几个系统属性读到的值（按 [SYSTEM_PROPERTY_KEYS] 的顺序）里第一个有效的地址；都无效返回 null。 */
    fun firstValid(values: List<String?>): String? = values.firstNotNullOfOrNull { normalize(it) }

    /** 全 0、全 F：属性没初始化或读错了。 */
    private val INVALID = setOf("00:00:00:00:00:00", "FF:FF:FF:FF:FF:FF", BluetoothAddress.UNAVAILABLE)

    fun choose(systemProperty: String?, manual: String?): BluetoothChoice {
        normalize(manual)?.let { return BluetoothChoice(it, BluetoothSource.MANUAL) }
        normalize(systemProperty)?.let { return BluetoothChoice(it, BluetoothSource.SYSTEM_PROPERTY) }
        return BluetoothChoice(null, BluetoothSource.UNAVAILABLE)
    }

    /**
     * 有线连接用的地址：手填的优先，其次系统属性；都没有时用 [generated] 给的本机固定地址（见 [BluetoothSource.GENERATED]）。
     */
    fun chooseForWired(systemProperty: String?, manual: String?, generated: () -> String): BluetoothChoice {
        val chosen = choose(systemProperty, manual)
        if (chosen.address != null) return chosen
        return BluetoothChoice(normalize(generated()), BluetoothSource.GENERATED)
    }

    /**
     * 由 6 个随机字节生成一个固定地址：置「本地管理」位、清组播位（单播），避开占位值。结果要存起来一直用，
     * 地址变了手机会把车机当成另一台车。
     */
    fun generate(random: ByteArray): String {
        require(random.size == 6) { "要 6 个随机字节" }
        val bytes = random.copyOf()
        bytes[0] = ((bytes[0].toInt() or 0x02) and 0xFE).toByte()
        val text = bytes.joinToString(":") { "%02X".format(it.toInt() and 0xFF) }
        // 只剩 0 和本地管理位时就是占位值，换一个。
        return if (normalize(text) == null) "02:00:00:00:00:01" else text
    }

    /**
     * 整理成 `AA:BB:CC:DD:EE:FF`：接受冒号或 `-` 分隔、大小写，也接受不带分隔的 12 位十六进制；
     * 前后空白去掉。格式不对，或是全 0、全 F、`02:00:00:00:00:00` 这类占位值，返回 null。
     */
    fun normalize(text: String?): String? {
        val trimmed = text?.trim() ?: return null
        val withSeparators = if (trimmed.length == 12 && trimmed.all { it.isAsciiHex() }) {
            trimmed.chunked(2).joinToString(":")
        } else {
            trimmed
        }
        val bytes = try {
            BluetoothAddress.parse(withSeparators)
        } catch (e: IllegalArgumentException) {
            return null
        }
        val formatted = BluetoothAddress.format(bytes)
        return formatted.takeIf { it !in INVALID }
    }

    private fun Char.isAsciiHex() = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'
}
