package com.blens.core.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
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
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 经典蓝牙（BR/EDR）扫描：startDiscovery + ACTION_FOUND。
 *
 * 系统的一次发现窗口约 12 秒，结束后 App 无法继续收事件，因此这里做**显式循环重启**：
 * DISCOVERY_FINISHED → [ScanState.PAUSED] → 等待 [RESTART_DELAY_MS] → 再次 startDiscovery。
 * 若收不到 FINISHED（广播丢失），用 [WINDOW_TIMEOUT_MS] 兜底，避免状态卡在 SCANNING
 * 让活跃时钟持续增长、整批设备被误判失联。
 */
class ClassicScanner(
    private val context: Context,
    private val adapter: BluetoothAdapter?,
) : BluetoothSource {

    override val kind: Source = Source.CLASSIC

    private val _state = MutableStateFlow(ScanState.IDLE)
    override val state: StateFlow<ScanState> = _state

    @SuppressLint("MissingPermission")
    override val observations: Flow<DeviceObservation> = callbackFlow {
        val bluetoothAdapter = adapter
        if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled) {
            _state.value = ScanState.ERROR
            close()
            return@callbackFlow
        }

        val windowFinished = Channel<Unit>(Channel.CONFLATED)

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                val received = intent ?: return
                when (received.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        val device: BluetoothDevice? =
                            received.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                        if (device != null) {
                            val extraRssi =
                                received.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
                            trySend(
                                DeviceObservation(
                                    address = device.address,
                                    name = device.name,
                                    rssi = if (extraRssi == Short.MIN_VALUE) {
                                        SignalTier.RSSI_UNKNOWN
                                    } else {
                                        extraRssi.toInt()
                                    },
                                    record = null,
                                    source = Source.CLASSIC,
                                    timestamp = System.currentTimeMillis(),
                                    isLocallyAdministered = MacAddress.isLocallyAdministered(device.address),
                                    deviceClass = majorClassLabel(device.bluetoothClass),
                                    bondState = device.bondState,
                                ),
                            )
                        }
                    }

                    // 注意：DISCOVERY_STARTED / DISCOVERY_FINISHED 是 BluetoothAdapter 的常量，
                    // 不是 BluetoothDevice 的（ACTION_FOUND 才是 BluetoothDevice 的）。
                    BluetoothAdapter.ACTION_DISCOVERY_STARTED -> _state.value = ScanState.SCANNING

                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> windowFinished.trySend(Unit)

                    BluetoothAdapter.ACTION_STATE_CHANGED -> {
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
            }
        }

        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        val restartLoop = launch {
            while (isActive) {
                // 丢掉上一轮残留的 FINISHED 信号，避免把本轮刚开始的发现立刻判为结束
                while (windowFinished.tryReceive().isSuccess) {
                    // drain
                }

                val started = runCatching { bluetoothAdapter.startDiscovery() }.getOrDefault(false)
                if (!started) {
                    _state.value = ScanState.ERROR
                    close()
                    return@launch
                }
                _state.value = ScanState.SCANNING

                withTimeoutOrNull(WINDOW_TIMEOUT_MS) { windowFinished.receive() }
                _state.value = ScanState.PAUSED
                delay(RESTART_DELAY_MS)
            }
        }

        awaitClose {
            restartLoop.cancel()
            runCatching { bluetoothAdapter.cancelDiscovery() }
            runCatching { context.unregisterReceiver(receiver) }
            if (_state.value != ScanState.ERROR) _state.value = ScanState.STOPPED
        }
    }.buffer(capacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    private companion object {
        const val RESTART_DELAY_MS = 4_000L
        const val WINDOW_TIMEOUT_MS = 20_000L
    }
}

@Suppress("DEPRECATION")
private fun majorClassLabel(bluetoothClass: BluetoothClass?): String? {
    val major = bluetoothClass?.majorDeviceClass ?: return null
    return when (major) {
        BluetoothClass.Device.Major.MISC -> "其他"
        BluetoothClass.Device.Major.COMPUTER -> "电脑"
        BluetoothClass.Device.Major.PHONE -> "手机"
        BluetoothClass.Device.Major.NETWORKING -> "网络设备"
        BluetoothClass.Device.Major.AUDIO_VIDEO -> "音频 / 视频"
        BluetoothClass.Device.Major.PERIPHERAL -> "外设"
        BluetoothClass.Device.Major.IMAGING -> "影像"
        BluetoothClass.Device.Major.WEARABLE -> "可穿戴"
        BluetoothClass.Device.Major.TOY -> "玩具"
        BluetoothClass.Device.Major.HEALTH -> "健康"
        BluetoothClass.Device.Major.UNCATEGORIZED -> "未分类"
        else -> "其他"
    }
}
