package com.blens.core.model

/**
 * 扫描状态机（源级：每个 [com.blens.core.bluetooth.BluetoothSource] 各自持有）。
 *
 * [PAUSED] 专指经典蓝牙：系统发现窗口（约 12 秒）结束后到下一次自动重启之间的间歇。
 * 处于 PAUSED 时**不得**判定设备"消失"（否则每次窗口结束都会把整批设备判死）。
 */
enum class ScanState {
    IDLE,
    STARTING,
    SCANNING,
    PAUSED,
    STOPPED,
    ERROR,
}
