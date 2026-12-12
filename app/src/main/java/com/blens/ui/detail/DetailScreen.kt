package com.blens.ui.detail

import android.bluetooth.BluetoothDevice
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blens.core.model.DeviceDetail
import com.blens.core.model.SignalTier
import com.blens.core.model.Source
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val timeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    onBack: () -> Unit,
    viewModel: DetailViewModel = hiltViewModel(),
) {
    val device by viewModel.device.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设备详情") },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
            )
        }
    ) { padding ->
        val d = device
        if (d == null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                Text("设备未找到（可能已离开扫描范围）")
            }
        } else {
            DetailContent(d, Modifier.padding(padding))
        }
    }
}

@Composable
private fun DetailContent(d: DeviceDetail, modifier: Modifier = Modifier) {
    LazyColumn(modifier.fillMaxSize()) {
        item { SectionTitle("基础信息") }
        item { DetailRow("名称", d.name ?: "未命名设备") }
        item { DetailRow("MAC 地址", d.address) }
        item { DetailRow("地址类型", if (d.isLocallyAdministered) "随机地址（本地管理）" else "公共地址（IEEE 分配）") }
        item { DetailRow("来源", if (d.source == Source.CLASSIC) "经典蓝牙 (BR/EDR)" else "低功耗蓝牙 (BLE)") }
        item { DetailRow("设备大类", d.deviceClass ?: "—（BLE 无此项）") }
        item { DetailRow("配对状态", bondStateText(d.bondState)) }

        item { SectionTitle("信号") }
        item { DetailRow("当前 RSSI", "${d.rssi} dBm") }
        item { DetailRow("最强 / 最弱", "${d.rssiMax} dBm / ${d.rssiMin} dBm") }
        item { DetailRow("广播功率 Tx Power", d.txPower?.let { "$it dBm" } ?: "未广播") }
        item { DetailRow("距离档位（估算，不可跨设备精确比较）", distanceBand(d.rssi)) }

        item { SectionTitle("广播数据") }
        item { DetailRow("厂商公司 ID", d.companyId?.let { "0x%04X".format(it) } ?: "未广播") }
        item {
            DetailRow(
                "广播服务 UUID",
                if (d.serviceUuids.isEmpty()) "无" else d.serviceUuids.joinToString("\n"),
            )
        }

        if (d.manufacturerData.isNotEmpty()) {
            item { SectionTitle("Manufacturer Data") }
            items(d.manufacturerData.entries.toList()) { entry ->
                DetailRow("0x%04X".format(entry.key), entry.value, mono = true)
            }
        }

        if (d.beacon != null) {
            item { SectionTitle("Beacon") }
            item { DetailRow("类型", d.beacon.type.name) }
            item { DetailRow("UUID", d.beacon.uuid?.toString() ?: "—") }
            item { DetailRow("Major / Minor", "${d.beacon.major ?: "—"} / ${d.beacon.minor ?: "—"}") }
            item { DetailRow("Tx Power", d.beacon.txPower?.let { "$it dBm" } ?: "—") }
        }

        if (d.rawAdvertHex != null) {
            item { SectionTitle("原始广播报文 (hex)") }
            item { DetailRow("bytes", d.rawAdvertHex, mono = true) }
        }

        item { SectionTitle("时间") }
        item { DetailRow("首次发现", fmt(d.firstSeen)) }
        item { DetailRow("最后发现", fmt(d.lastSeen)) }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

@Composable
private fun DetailRow(label: String, value: String, mono: Boolean = false) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(
            text = value,
            style = if (mono) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
            fontFamily = if (mono) FontFamily.Monospace else null,
        )
    }
    HorizontalDivider()
}

private fun bondStateText(state: Int?): String = when (state) {
    BluetoothDevice.BOND_NONE -> "未配对 (BOND_NONE)"
    BluetoothDevice.BOND_BONDING -> "配对中 (BOND_BONDING)"
    BluetoothDevice.BOND_BONDED -> "已配对 (BOND_BONDED)"
    else -> "—"
}

/**
 * 只给"近 / 中 / 远"的定性档位。
 * RSSI 受发射功率、天线、遮挡影响很大，给出"约 1m / 1~5m"属于假精度（见复审 L1）。
 */
private fun distanceBand(rssi: Int): String = when {
    rssi <= SignalTier.RSSI_UNKNOWN -> "未知（未上报信号强度）"
    rssi >= SignalTier.BOUNDARY_NEAR -> "近（估算）"
    rssi >= SignalTier.BOUNDARY_MEDIUM -> "中（估算）"
    else -> "远（估算）"
}

private fun fmt(ts: Long): String =
    Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).format(timeFmt)
