package com.blens.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/** 已发现设备的历史记录（本地 Room 存储）。 */
@Entity(tableName = "devices")
data class DeviceEntity(
    @PrimaryKey val fingerprint: String,
    val name: String?,
    val address: String,
    val source: String,
    val companyId: Int?,
    val firstSeen: Long,
    val lastSeen: Long,
    val rssi: Int,
    val isFavorite: Boolean = false,
    val note: String? = null,
)
