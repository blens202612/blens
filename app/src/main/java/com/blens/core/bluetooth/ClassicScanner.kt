package com.blens.core.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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

/**
 * 经典蓝牙（BR/EDR）扫描：startDiscovery + ACTION_FOUND 广播，归一化为 DeviceObservation。
 * 注意：经典扫描每次约 12 秒、时长由系统决定，App 只能 cancelDiscovery() 提前停止。
 */
class ClassicScanner(
    private val context: Context,
    private val adapter: BluetoothAdapter?,
) : BluetoothSource {

    private val _state = MutableStateFlow(ScanState.IDLE)
    override val state: StateFlow<ScanState> = _state

    @SuppressLint("MissingPermission")
    override val observations: Flow<DeviceObservation> = callbackFlow {
        val a = adapter ?: run { _state.value = ScanState.ERROR; close(); return@callbackFlow }
        if (!a.isEnabled) { _state.value = ScanState.ERROR; close(); return@callbackFlow }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                if (intent?.action != BluetoothDevice.ACTION_FOUND) return
                val device: BluetoothDevice? =
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
                device ?: return
                val address = device.address ?: ""
                trySend(
                    DeviceObservation(
                        address = address,
                        name = device.name,
                        rssi = if (rssi == Short.MIN_VALUE) -127 else rssi.toInt(),
                        record = null,
                        source = Source.CLASSIC,
                        timestamp = System.currentTimeMillis(),
                        isLocallyAdministered = MacAddress.isLocallyAdministered(address),
                        deviceClass = device.bluetoothClass?.toString(),
                        bondState = device.bondState,
                    )
                )
            }
        }

        context.registerReceiver(
            receiver,
            IntentFilter(BluetoothDevice.ACTION_FOUND),
            Context.RECEIVER_NOT_EXPORTED, // Android 14+ 必填，系统广播用 NOT_EXPORTED
        )

        _state.value = ScanState.STARTING
        val ok = a.startDiscovery()
        if (!ok) {
            context.unregisterReceiver(receiver)
            _state.value = ScanState.ERROR
            close()
            return@callbackFlow
        }
        _state.value = ScanState.SCANNING

        awaitClose {
            a.cancelDiscovery()
            context.unregisterReceiver(receiver)
            _state.value = ScanState.STOPPED
        }
    }.buffer(capacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)
}
