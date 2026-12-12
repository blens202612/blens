package com.blens.core.model

import com.blens.core.parser.ParsedAdvert

/**
 * 设备列表键（一次扫描会话内稳定）。
 *
 * 规则（对应复审 B1 / Q7）：
 * 1. **无任何身份证据**（无名称、无 Service UUID、无公司 ID）→ 只用地址做键。
 *    绝不能再让所有匿名设备折叠成同一行（那会让一行显示多台设备的混合 RSSI）。
 * 2. 有身份证据 → 用身份指纹；随机地址（RPA）允许轮换后仍合并。
 * 3. 公共地址（U/L=0）→ 指纹中追加地址，避免"3 台同名耳机合并成 1 行"。
 */
object DeviceKey {

    fun of(observation: DeviceObservation, advert: ParsedAdvert): String {
        val displayName = observation.name ?: advert.localName
        val hasEvidence = !displayName.isNullOrBlank() ||
            advert.companyId != null ||
            advert.serviceUuids.isNotEmpty()

        if (!hasEvidence) {
            return "addr:" + observation.address
        }

        val identity = DeviceIdentity(
            name = displayName,
            serviceUuids = advert.serviceUuids,
            companyId = advert.companyId,
            addressType = observation.isLocallyAdministered,
        ).fingerprint()

        return if (observation.isLocallyAdministered) {
            "id:$identity"
        } else {
            "id:$identity@${observation.address}"
        }
    }
}
