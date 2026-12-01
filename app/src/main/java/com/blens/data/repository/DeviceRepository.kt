package com.blens.data.repository

import com.blens.core.bluetooth.ScanCoordinator
import com.blens.core.model.DeviceObservation
import com.blens.data.db.DeviceDao
import com.blens.data.db.DeviceEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DeviceRepository @Inject constructor(
    private val coordinator: ScanCoordinator,
    private val dao: DeviceDao,
) {
    /** 实时观测流（经典 + BLE 已合并） */
    val observations: Flow<DeviceObservation> = coordinator.observations

    /** 历史记录 */
    val history: Flow<List<DeviceEntity>> = dao.observeAll()

    /** 收藏 */
    val favorites: Flow<List<DeviceEntity>> = dao.observeFavorites()

    suspend fun upsert(entity: DeviceEntity) = dao.upsert(entity)

    suspend fun clearHistory() = dao.clearAll()
}
