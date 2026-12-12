package com.blens.ui.scan

import com.blens.core.model.SignalTier
import com.blens.core.model.Source
import java.util.Locale

/** 扫描列表的一行（已平滑、已定档、已判定是否失联）。 */
data class ScanRow(
    val key: String,
    val displayName: String,
    val unnamed: Boolean,
    val address: String,
    val isLocallyAdministered: Boolean,
    val source: Source,
    val rssi: Int?,
    val tier: SignalTier,
    val firstSeen: Long,
    val lastSeen: Long,
    val isLost: Boolean,
    val lostSeconds: Int,
    val matchScore: Int = 0,
    val matchRanges: List<IntRange> = emptyList(),
)

/** LazyColumn 的元素：档位小标题或设备行。 */
sealed interface ScanListItem {
    val itemKey: String
}

data class TierSectionItem(
    val tier: SignalTier,
    val count: Int,
) : ScanListItem {
    override val itemKey: String = "section:${tier.name}"
}

data class DeviceItem(
    val row: ScanRow,
) : ScanListItem {
    override val itemKey: String = row.key
}

/** 来源筛选（与搜索正交叠加）。 */
enum class SourceFilter(val label: String) {
    ALL("全部"),
    CLASSIC("经典"),
    BLE("BLE");

    fun accepts(source: Source): Boolean = when (this) {
        ALL -> true
        CLASSIC -> source == Source.CLASSIC
        BLE -> source == Source.BLE
    }

    companion object {
        fun fromStorage(value: String?): SourceFilter =
            entries.firstOrNull { it.name == value } ?: ALL
    }
}

/** 名称排序键：未命名设备排最后，其余按忽略大小写升序。 */
fun ScanRow.nameSortKey(): String = displayName.lowercase(Locale.ROOT)
