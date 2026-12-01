# 构建 APK 与实机安装（路径 A）

> 本机无 JDK17 / Android SDK / Gradle / adb，且沙箱内网络下载不可用，因此改为在装有
> Android Studio 的开发机上构建。以下为完整步骤。

## 一、一次性环境准备

1. 安装 **Android Studio**（自带 JDK 17 与 SDK 管理）：https://developer.android.com/studio
2. 首次启动时按向导安装：**Android SDK Platform 35**、**Build-Tools**、**Platform-Tools(adb)**。

## 二、打开工程

1. `File → Open`，选择 `D:\code\ai-dev\blens`（仓库根目录）。
2. 等待 Gradle 同步（自动下载 Gradle 8.9 与依赖，需联网）。
   - 若提示 **Gradle wrapper 缺失**：选择“使用 wrapper / 下载 Gradle 8.9”（Studio 会依据
     `gradle/wrapper/gradle-wrapper.properties` 自动处理）。
   - 若提示 **JDK 版本**：`Settings → Build Tools → Gradle → Gradle JDK` 选 **Embedded JDK (17)**。
3. 若提示 **SDK 未找到**：把 SDK 位置指向 `%LOCALAPPDATA%\Android\Sdk`。

## 三、生成 APK

**方式 1 —— Studio 界面（推荐首次）**
`Build → Build App Bundle(s)/APK(s) → Build APK(s)`
完成后弹出的通知里点 **locate**，产物在：

```
app\build\outputs\apk\debug\app-debug.apk
```

**方式 2 —— 命令行**
```bash
cd D:\code\ai-dev\blens
# 首次若没有 gradlew，先在 Studio 的 Terminal 里执行一次：
gradle wrapper --gradle-version 8.9
# 然后：
gradlew.bat assembleDebug
```

## 四、实机安装

1. 手机：`设置 → 关于手机 → 连点“版本号”7 次` 开启开发者选项 → 打开 **USB 调试**。
2. USB 连接电脑，手机上点 **允许 USB 调试**。
3. 校验设备（adb 位于 `%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe`）：
```bash
adb devices          # 应显示 device（而非 unauthorized）
```
4. 安装：
```bash
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

## 五、首次运行

1. 打开“蓝牙透镜”App，会弹出权限请求，点 **授权**（Android 12+ 为“附近的设备”权限）。
2. Android 8–11 设备还需在系统里打开 **“位置信息”开关**，否则 BLE 扫描返回空。
3. 进入后即开始扫描，列表按 RSSI 信号强度排序。

## 六、常见问题

| 现象 | 处理 |
|---|---|
| `SDK location not found` | SDK Manager 里装 Platform 35 + Build-Tools，或指向正确 SDK 目录 |
| 提示 JDK 8 不兼容 | Gradle JDK 切成 Embedded JDK 17 |
| `licenses not accepted` | SDK Manager → 勾选接受 License，或命令行 `sdkmanager --licenses` |
| 扫描列表为空 | 检查蓝牙/定位开关；模拟器蓝牙支持有限，请用真机 |
| `adb devices` 显示 unauthorized | 手机上重新确认“允许 USB 调试” |

> 说明：工程目前是**可编译的 debug 骨架**（扫描列表 + 权限门 + Room 历史），
> 详情页 / GATT / 厂商识别 / 监控为下一里程碑。
