package com.blens.core.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.content.Context
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout

enum class GattState { IDLE, CONNECTING, DISCOVERING, READY, CLOSED }

/**
 * GATT 连接管理：连接数限流 + 超时 + finally 释放。
 * GATT 是单线程、有状态、易泄漏的协议，务必通过 withConnection 统一收发。
 */
class GattManager(
    private val context: Context,
    private val maxConnections: Int = 4,
) {
    private val semaphore = Semaphore(maxConnections)

    @SuppressLint("MissingPermission")
    suspend fun <T> withConnection(
        device: BluetoothDevice,
        block: suspend (BluetoothGatt) -> T,
    ): T = semaphore.withPermit {
        val callback = GattCallback()
        val gatt = device.connectGatt(context, false, callback)
            ?: throw IllegalStateException("connectGatt 返回 null")

        try {
            withTimeout(CONNECT_TIMEOUT_MS) { callback.awaitConnected() }
            withTimeout(DISCOVERY_TIMEOUT_MS) {
                gatt.discoverServices()
                callback.awaitServicesDiscovered()
            }
            block(gatt)
        } finally {
            gatt.close() // 必须释放，否则资源泄漏
        }
    }

    private class GattCallback : BluetoothGattCallback() {
        private val connected = CompletableDeferred<Unit>()
        private val services = CompletableDeferred<Unit>()

        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothGatt.STATE_CONNECTED) {
                connected.complete(Unit)
            } else {
                connected.completeExceptionally(IllegalStateException("连接失败 status=$status"))
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                services.complete(Unit)
            } else {
                services.completeExceptionally(IllegalStateException("服务发现失败 status=$status"))
            }
        }

        suspend fun awaitConnected() = connected.await()
        suspend fun awaitServicesDiscovered() = services.await()
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 10_000L
        const val DISCOVERY_TIMEOUT_MS = 10_000L
    }
}
