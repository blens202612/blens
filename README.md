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
            │   ├── model/            # DeviceObservation / DeviceIdentity / ScanState
            │   ├── parser/           # MacAddress(U/L) / AdRecord / Beacon
            │   ├── permissions/      # BluetoothPermissions
            │   ├── bluetooth/        # BluetoothSource / ClassicScanner / BleScanner /
            │   │                     # ScanCoordinator / GattManager
            │   └── di/               # BluetoothModule / DatabaseModule
            ├── data/
            │   ├── db/               # DeviceEntity / DeviceDao / AppDatabase
            │   └── repository/       # DeviceRepository
            └── ui/
                ├── theme/            # Color / Type / Theme
                ├── scan/             # ScanViewModel / ScanScreen
                └── detail/           # DetailScreen（占位）
```

## 关键设计落地（对应蓝图 P0）

- **设备身份与观测分离**：`DeviceObservation`（瞬时）+ `DeviceIdentity.fingerprint()`（名称 + Service UUID + 公司 ID + U/L 位）合并随机地址轮换的同一设备。
- **统一接入抽象**：`BluetoothSource` 把经典/BLE 归一化为 `Flow<DeviceObservation>`；`ScanCoordinator` 用 `merge` 合并。
- **背压与降采样**：`buffer(DROP_OLDEST) + conflate()`；持久化独立一条 `debounce` 流，`shareIn` 保证冷流只启动一次扫描。
- **GATT 连接状态机**：`GattManager` 信号量限流 + `withTimeout` + `finally { close() }`。
- **权限分 SDK**：12+ 用 `BLUETOOTH_SCAN/CONNECT`（`neverForLocation`），6–11 用 `ACCESS_FINE_LOCATION`。

## 如何运行

1. 用 **Android Studio** 打开仓库根目录（首次会同步下载依赖）。
2. 若提示缺少 Gradle Wrapper，选择使用本地 Gradle 8.9，或在根目录下运行 `gradle wrapper --gradle-version 8.9` 生成。
3. 连接真机（蓝牙扫描需真机；模拟器蓝牙支持有限），运行 `app`。

> 首次进入会请求蓝牙权限，授权后进入扫描列表（按 RSSI 排序）。

## 尚未实现（下一里程碑）

- 设备详情页（RSSI 曲线 / 广播 hex 解析 / GATT 浏览器）——见 `ui/detail/DetailScreen.kt` 占位。
- 厂商识别：Company ID → Bluetooth SIG 公司库、IEEE OUI 离线库。
- iBeacon/Eddystone 列表化展示（解析逻辑 `BeaconParser` 已就绪）。
- 设备监控（MATCH_LOST + Foreground Service）。
- 数据导出、收藏/标签 UI、测试套件。

## 在线构建（GitHub Actions）

仓库已内置 `.github/workflows/android.yml`：push 到 `main`/`master` 或手动触发即自动打包 debug APK。

1. 把工程推送到 GitHub 后，打开仓库 **Actions** 页；
2. 找到 **Build APK** 运行记录（push 自动触发，或点 **Run workflow** 手动触发）；
3. 进入该次运行，底部 **Artifacts** 里下载 `bluetooth-lens-debug`；
4. 解压得到 `app-debug.apk`，`adb install -r app-debug.apk` 即可实机安装。

## 说明

- 当前 release 关闭混淆；Hilt/Room 使用 kapt（可平滑迁移 KSP）。
- 扫描类均加 `@SuppressLint("MissingPermission")`，实际运行时由 `ScanScreen` 的权限门先行授权。
- CI 里通过 `gradle/actions/setup-gradle` 指定 Gradle 8.9，无需在仓库提交 gradle wrapper 二进制。
