package com.blens.ui.scan

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blens.core.model.DeviceDetail
import com.blens.core.model.ScanState
import com.blens.core.permissions.BluetoothPermissions

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(
    onBack: () -> Unit,
    onDeviceClick: (String) -> Unit,
    viewModel: ScanViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var granted by remember { mutableStateOf(BluetoothPermissions.hasAll(context)) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        granted = result.values.all { it } || BluetoothPermissions.hasAll(context)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("扫描") },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
            )
        }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            ScanControlBar(
                state = uiState.scanState,
                count = uiState.devices.size,
                onToggle = {
                    val scanning = uiState.scanState == ScanState.SCANNING ||
                        uiState.scanState == ScanState.STARTING
                    if (scanning) viewModel.stopScan() else viewModel.startScan()
                },
            )
            when {
                !granted -> PermissionPrompt {
                    launcher.launch(BluetoothPermissions.required().toTypedArray())
                }
                else -> DeviceList(uiState.devices, onDeviceClick)
            }
        }
    }
}

@Composable
private fun ScanControlBar(state: ScanState, count: Int, onToggle: () -> Unit) {
    Surface(tonalElevation = 2.dp) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("状态：${statusText(state)}", style = MaterialTheme.typography.bodyMedium)
                Text("发现 $count 台设备", style = MaterialTheme.typography.bodySmall)
            }
            val scanning = state == ScanState.SCANNING || state == ScanState.STARTING
            if (scanning) {
                OutlinedButton(onClick = onToggle) { Text("停止扫描") }
            } else {
                Button(onClick = onToggle) { Text("开始扫描") }
            }
        }
    }
}

private fun statusText(state: ScanState): String = when (state) {
    ScanState.IDLE -> "空闲"
    ScanState.STARTING -> "启动中…"
    ScanState.SCANNING -> "扫描中"
    ScanState.STOPPED -> "已停止"
    ScanState.ERROR -> "错误"
}

@Composable
private fun PermissionPrompt(onRequest: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("需要蓝牙扫描权限", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text("用于扫描附近的蓝牙设备，数据仅本地展示。")
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRequest) { Text("授权") }
    }
}

@Composable
private fun DeviceList(devices: List<DeviceDetail>, onDeviceClick: (String) -> Unit) {
    if (devices.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("暂无设备，点击“开始扫描”")
        }
        return
    }
    LazyColumn {
        items(devices, key = { it.fingerprint }) { device ->
            DeviceRow(device, onClick = { onDeviceClick(device.fingerprint) })
        }
    }
}

@Composable
private fun DeviceRow(device: DeviceDetail, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                device.name ?: "未命名设备",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                "${device.address} · ${if (device.isLocallyAdministered) "随机地址" else "公共地址"}",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Text("${device.rssi} dBm", style = MaterialTheme.typography.bodyMedium)
    }
    HorizontalDivider()
}
