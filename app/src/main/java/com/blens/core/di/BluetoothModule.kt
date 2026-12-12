package com.blens.core.di

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import com.blens.core.bluetooth.BleScanner
import com.blens.core.bluetooth.BluetoothSource
import com.blens.core.bluetooth.ClassicScanner
import com.blens.core.bluetooth.GattManager
import com.blens.core.bluetooth.ScanCoordinator
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope

@Module
@InstallIn(SingletonComponent::class)
object BluetoothModule {

    @Provides
    @Singleton
    fun provideBluetoothAdapter(@ApplicationContext context: Context): BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    @Provides
    @Singleton
    fun provideClassicScanner(
        @ApplicationContext context: Context,
        adapter: BluetoothAdapter?,
    ): ClassicScanner = ClassicScanner(context, adapter)

    @Provides
    @Singleton
    fun provideBleScanner(
        @ApplicationContext context: Context,
        adapter: BluetoothAdapter?,
    ): BleScanner = BleScanner(context, adapter)

    @Provides
    @Singleton
    fun provideScanCoordinator(
        classic: ClassicScanner,
        ble: BleScanner,
        @ApplicationScope scope: CoroutineScope,
    ): ScanCoordinator = ScanCoordinator(setOf<BluetoothSource>(classic, ble), scope)

    @Provides
    @Singleton
    fun provideGattManager(@ApplicationContext context: Context): GattManager = GattManager(context)
}
