package com.blens.ui.detail

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 设备详情页占位：概览卡片 / RSSI 曲线 / 广播数据解析 / GATT 浏览器，
 * 对应蓝图 M2~M4 实现。此处仅给出入口签名，待接入 DetailViewModel。
 */
@Composable
fun DetailScreen(fingerprint: String) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        Text("设备详情", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text("fingerprint: $fingerprint")
        Text("TODO: 接入 DetailViewModel，展示信号曲线 / 广播解析 / GATT")
    }
}
