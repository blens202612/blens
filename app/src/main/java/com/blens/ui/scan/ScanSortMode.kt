package com.blens.ui.scan

/** 列表排序模式。默认 [SIGNAL_STABLE]：分档 + 档内稳定序，列表不会频繁跳动。 */
enum class ScanSortMode(val label: String, val description: String) {
    SIGNAL_STABLE(
        label = "信号强度 · 稳定",
        description = "按近 / 中 / 远分档，档内顺序保持稳定，列表不会频繁跳动",
    ),
    SIGNAL_LIVE(
        label = "信号强度 · 实时",
        description = "按实时信号精确排序，列表会随信号变化跳动（适合排查设备）",
    ),
    LAST_SEEN(
        label = "最近发现",
        description = "最近上报的设备排在前面",
    ),
    NAME_ASC(
        label = "名称 A→Z",
        description = "按名称字母序排列，未命名设备排在最后",
    );

    companion object {
        fun fromStorage(value: String?): ScanSortMode =
            entries.firstOrNull { it.name == value } ?: SIGNAL_STABLE
    }
}
