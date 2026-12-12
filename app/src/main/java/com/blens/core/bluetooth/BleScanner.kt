package com.blens.core.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.blens.core.model.DeviceObservation
import com.blens.core.model.ScanState
import com.blens.core.model.SignalTier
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
 *
 * - 时间戳统一用 `System.currentTimeMillis()`（epoch 毫秒）。
 *   不能用 `result.timestampNanos / 1_000_000`：那是 since boot 的时间，混用会让
 *   "距今多少秒"的判定全部失真（复审 B3）。
 * - 监听 `BluetoothAdapter.ACTION_STATE_CHANGED`：扫描中关蓝牙时立即上报 ERROR 并结束流，
 *   避免活跃时钟继续走、把设备误判成"已消失"（复审缺陷 #8）。
 * - buffer(DROP_OLDEST) + conflate()：高频回调下的背压保护。
 */
class BleScanner(
    private val context: Context,
    private val adapter: BluetoothAdapter?,
) : BluetoothSource {

    override val kind: Source = Source.BLE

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

        val adapterStateReceiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                // 注意：`intent?.action ?: return` 不会建立非空智能转换，必须先取非空局部量
                val received = intent ?: return
                if (received.action != BluetoothAdapter.ACTION_STATE_CHANGED) return
                val state = received.getIntExtra(
                    BluetoothAdapter.EXTRA_STATE,
                    BluetoothAdapter.ERROR,
                )
                if (state == BluetoothAdapter.STATE_OFF) {
                    _state.value = ScanState.ERROR
                    close()
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            adapterStateReceiver,
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device
                trySend(
                    DeviceObservation(
                        address = device.address,
                        name = device.name,
                        rssi = if (result.rssi <= SignalTier.RSSI_UNKNOWN) {
                            SignalTier.RSSI_UNKNOWN
                        } else {
                            result.rssi
                        },
                        record = result.scanRecord,
                        source = Source.BLE,
                        timestamp = System.currentTimeMillis(),
                        isLocallyAdministered = MacAddress.isLocallyAdministered(device.address),
                        bondState = device.bondState,
                    ),
                )
            }

            override fun onScanFailed(errorCode: Int) {
                _state.value = ScanState.ERROR
                close()
            }
        }

        _state.value = ScanState.STARTING
        val started = runCatching { scanner.startScan(null, settings, callback) }
        if (started.isFailure) {
            _state.value = ScanState.ERROR
            close()
            return@callbackFlow
        }
        _state.value = ScanState.SCANNING

        awaitClose {
            runCatching { scanner.stopScan(callback) }
            runCatching { context.unregisterReceiver(adapterStateReceiver) }
            if (_state.value != ScanState.ERROR) _state.value = ScanState.STOPPED
        }
    }.buffer(capacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)
        .conflate()
}
