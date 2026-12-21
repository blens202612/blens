# 蓝牙透镜 · Blens（Android 初始骨架）

蓝牙版“放大镜”：扫描附近经典蓝牙（BR/EDR）与低功耗蓝牙（BLE）设备，展示详细信息、厂商识别、历史记录与导出。本仓库为 Kotlin + Jetpack Compose + MVVM + Hilt + Room 的**初始工程骨架**，对应《蓝牙透镜技术方案与产品设计蓝图 v3.0》第 9 章的 P0 设计。

## 技术栈

| 层 | 选型 |
|---|---|
| 语言 | Kotlin 2.0.20 |
| UI | Jetpack Compose (BOM 2024.09.03) + Material3 |
| 架构 | MVVM + Repository + 单向数据流 |
| 异步 | Coroutines + Flow（callbackFlow / shareIn / merge） |
| DI | Hilt 2.52（kapt） |
| 存储 | Room 2.6.1 |
| 构建 | AGP 8.7.3 / Gradle 8.9 / JDK 17 |

## 目录结构

```
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
├── gradle/
│   ├── libs.versions.toml            # 版本目录
│   └── wrapper/gradle-wrapper.properties
├── .github/
│   └── workflows/android.yml         # GitHub Actions 在线打包
├── docs/                             # 蓝图文档（docx）与生成脚本
├── BUILD.md                          # 本地构建 / 实机安装指引
└── app/
    ├── build.gradle.kts
    └── src/main/
        ├── AndroidManifest.xml       # 蓝牙/定位/前台服务权限（分 SDK 适配）
        ├── res/                      # strings / themes / 矢量图标
        └── java/com/blens/
            ├── BlensApplication.kt   # @HiltAndroidApp
            ├── MainActivity.kt
            ├── core/
            │   ├── model/            # DeviceObservation / DeviceIdentity / DeviceKey / SignalTier / ScanState
            │   ├── parser/           # MacAddress(U/L) / AdRecord / Beacon
            │   ├── permissions/      # BluetoothPermissions
            │   ├── bluetooth/        # BluetoothSource / ClassicScanner（发现窗口自动循环）/ BleScanner /
            │   │                     # ScanCoordinator（状态聚合）/ GattManager（未接线）
            │   └── di/               # BluetoothModule / DatabaseModule / CoroutineModule
            ├── data/
            │   ├── db/               # DeviceEntity / DeviceDao / AppDatabase
            │   └── repository/       # DeviceRepository
            └── ui/
                ├── theme/            # Color / Type / Theme
                ├── scan/             # ScanViewModel / ScanScreen / ScanSortMode / ScanRow /
                │                     # RssiSmoother / TierTracker / DeviceNameMatcher
                └── detail/           # DetailScreen / DetailViewModel
```

## 关键设计落地（对应蓝图 P0）

- **设备身份与观测分离**：`DeviceObservation`（瞬时）+ `DeviceKey`（会话内稳定键）。公共地址入键、随机地址按指纹合并、无名称/无 UUID/无公司 ID 的设备**只按地址分行**（不再把多台匿名设备折叠成一行）。
- **稳定列表**：信号分"近 / 中 / 远"，档内稳定序；档位变化带 ±5 dBm 迟滞与 30 s 冷却；位置只在 5 s 节拍提交，1 Hz 只刷新数值；滚动/点击自动冻结 3 s，另有排序锁定。
- **RSSI 平滑**：1 秒窗口均值 + EMA(α=0.2)；详情页只给"近/中/远（估算）"，不承诺米级精度。
- **失联判定用活跃观测时钟**：经典蓝牙 `PAUSED`（发现窗口约 12 s 的间歇）期间时钟冻结，不会整批判死；失联设备原位灰显、不搬移。
- **统一接入抽象**：`BluetoothSource` 把经典/BLE 归一化为 `Flow<DeviceObservation>`；`ScanCoordinator` 用 `merge` 合并并聚合各源状态（含 ERROR 上报）。
- **背压与降采样**：`buffer(DROP_OLDEST) + conflate()`；经典发现窗口 `DISCOVERY_FINISHED` 后自动 4 s 重启。
- **名称模糊搜索**：前缀/子串/子序列四级评分 + 多词 AND + 命中高亮；退出搜索按锚点设备恢复滚动位置。
- **GATT 连接状态机**：`GattManager` 信号量限流 + `withTimeout` + `finally { close() }`（当前未接线）。
- **权限分 SDK**：12+ 用 `BLUETOOTH_SCAN/CONNECT`（`neverForLocation`），6–11 用 `ACCESS_FINE_LOCATION`。

## 如何运行

1. 用 **Android Studio** 打开仓库根目录（首次会同步下载依赖）。
2. 若提示缺少 Gradle Wrapper，选择使用本地 Gradle 8.9，或在根目录下运行 `gradle wrapper --gradle-version 8.9` 生成。
3. 连接真机（蓝牙扫描需真机；模拟器蓝牙支持有限），运行 `app`。

> 首次进入会请求蓝牙权限，授权后进入扫描列表（按 RSSI 排序）。

## 尚未实现（下一里程碑）

- GATT 浏览器：`GattManager` 已就绪但未接线，详情页无连接入口。
- 厂商识别：Company ID → Bluetooth SIG 公司库、IEEE OUI 离线库（目前仅显示 hex 公司 ID）。
- 设备监控（MATCH_LOST + Foreground Service）、数据导出、收藏/备注 UI。
- Eddystone 解析（当前仅 iBeacon）。
- i18n：新增 UI 仍为中文字面量。
- 单元测试已写入 `app/src/test`，但本地/CI 尚未跑过（见下）。

> 本轮新增/重构的规格见 `docs/UE-扫描列表稳定性与名称搜索-设计方案-v2.md`，
> 对抗性复审结论见 `docs/UE-扫描列表稳定性与名称搜索-对抗性复审-v1.md`。

## 在线构建（GitHub Actions）

仓库已内置 `.github/workflows/android.yml`：push 到 `main`/`master` 或手动触发即自动打包 debug APK。

1. 把工程推送到 GitHub 后，打开仓库 **Actions** 页；
2. 找到 **Build APK** 运行记录（push 自动触发，或点 **Run workflow** 手动触发）；
3. 进入该次运行，底部 **Artifacts** 里下载 `bluetooth-lens-debug`；
4. 解压得到 `app-debug.apk`，`adb install -r app-debug.apk` 即可实机安装。

## 说明

- **本轮改动未经编译验证**：开发环境无 JDK / Android SDK / Gradle，仓库也未提交 wrapper。
  首次在 Android Studio 打开后请先执行 `assembleDebug` 与 `testDebugUnitTest`。
- 当前 release 关闭混淆；Hilt/Room 使用 kapt（可平滑迁移 KSP）。
- **包名**：调试包为 `com.blens.debug`（可与正式包 `com.blens` 共存），正式包为 `com.blens`（需正式签名）。
- 扫描类均加 `@SuppressLint("MissingPermission")`，实际运行时由 `ScanScreen` 的权限门先行授权。
- CI 里通过 `gradle/actions/setup-gradle` 指定 Gradle 8.9，无需在仓库提交 gradle wrapper 二进制。
