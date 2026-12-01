package com.blens.core.model

/** 扫描状态机（由 ScanCoordinator / ViewModel 驱动） */
enum class ScanState {
    IDLE,
    STARTING,
    SCANNING,
    STOPPED,
    ERROR,
}
