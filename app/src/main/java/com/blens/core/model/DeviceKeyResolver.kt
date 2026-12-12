package com.blens.core.model

import com.blens.core.parser.ParsedAdvert

/**
 * 会话级设备键解析器：**同一地址在一次扫描会话内只分配一个键**。
 *
 * 为什么需要它：`DeviceKey` 在"身份证据"出现/消失时会给出不同的键
 * （例如经典设备首次 `getName()` 为 null，稍后才返回名称），若不锁定首键，
 * 同一物理设备会分裂成两行、旧行永久灰显。
 */
class DeviceKeyResolver {

    private val keyByAddress = HashMap<String, String>()

    fun resolve(observation: DeviceObservation, advert: ParsedAdvert): String =
        keyByAddress.getOrPut(observation.address) { DeviceKey.of(observation, advert) }

    fun reset() = keyByAddress.clear()
}
