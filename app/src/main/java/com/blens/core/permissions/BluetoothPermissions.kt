package com.blens.core.permissions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * 蓝牙扫描所需运行时权限，按系统版本分支：
 * - Android 12+：BLUETOOTH_SCAN + BLUETOOTH_CONNECT（neverForLocation 已免定位）
 * - Android 6–11：ACCESS_FINE_LOCATION（且系统“位置信息”开关需打开）
 */
object BluetoothPermissions {

    fun required(): List<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Manifest.permission.BLUETOOTH_SCAN)
            add(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun missing(context: Context): List<String> =
        required().filterNot { has(context, it) }

    fun hasAll(context: Context): Boolean = missing(context).isEmpty()

    private fun has(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
