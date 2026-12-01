package com.blens.ui.detail

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blens.core.model.DeviceDetail
import com.blens.data.repository.DeviceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class DetailViewModel @Inject constructor(
    repository: DeviceRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val fingerprint: String =
        Uri.decode(savedStateHandle.get<String>("fingerprint") ?: "")

    val device: StateFlow<DeviceDetail?> = repository.liveDevices
        .map { it[fingerprint] }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
}
