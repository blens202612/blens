package com.blens.core.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import com.blens.core.model.DeviceObservation
import com.blens.core.model.ScanState
import com.blens.core.model.Source
import com.blens.core.parser.MacAddress
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

/**
 * BLE 扫描：ScanCallback 归一化为 DeviceObservation。
 * - buffer(DROP_OLDEST) + conflate()：高频回调下背压保护，同地址只留最新。
 * - 生产环境可再叠加 sample(1.seconds) 做 RSSI 降采样。
 */
class BleScanner(
    private val adapter: BluetoothAdapter?,
) : BluetoothSource {

    private val _state = MutableStateFlow(ScanState.IDLE)
    override val state: StateFlow<ScanState> = _state

    private val settings = ScanSettings.Builder()
        .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
        .build()

    @SuppressLint("MissingPermission")
    override val observations: Flow<DeviceObservation> = callbackFlow {
        val scanner = adapter?.bluetoothLeScanner
        if (scanner == null) {
            _state.value = ScanState.ERROR
            close()
            return@callbackFlow
        }

        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val address = result.device.address ?: ""
                trySend(
                    DeviceObservation(
                        address = address,
                        name = result.device.name,
                        rssi = result.rssi,
                        record = result.scanRecord,
                        source = Source.BLE,
                        timestamp = result.timestampNanos / 1_000_000,
                        isLocallyAdministered = MacAddress.isLocallyAdministered(address),
                    )
                )
            }
        }

        _state.value = ScanState.SCANNING
        scanner.startScan(null, settings, cb)

        awaitClose {
            scanner.stopScan(cb)
            _state.value = ScanState.STOPPED
        }
    }.buffer(capacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)
        .conflate()
}
