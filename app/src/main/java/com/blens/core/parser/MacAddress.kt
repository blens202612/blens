package com.blens.core.parser

/** MAC 地址工具：判断 U/L 位（locally administered）。 */
object MacAddress {

    /**
     * 首字节 bit1（U/L 位）= 1 表示“本地管理”地址（随机地址），
     * 此时 IEEE OUI 前缀不是全局分配，不可用于厂商识别。
     */
    fun isLocallyAdministered(mac: String): Boolean {
        val first = mac.split(":", "-").firstOrNull()?.toIntOrNull(16) ?: return false
        return (first and 0x02) != 0
    }
}
