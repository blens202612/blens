# -*- coding: utf-8 -*-
"""生成《蓝牙透镜》技术方案与产品设计蓝图 v2.0 的 Word 文档。"""
from docx import Document
from docx.shared import Pt, RGBColor, Mm
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.oxml.ns import qn
from docx.oxml import OxmlElement

EA = "微软雅黑"      # 中文正文字体
EA_HEAD = "微软雅黑"  # 标题中文字体
MONO = "Consolas"

ACCENT = RGBColor(0x1F, 0x4E, 0x79)   # 深蓝
DARK = RGBColor(0x26, 0x26, 0x26)


def set_run(run, size=10.5, bold=False, color=DARK, mono=False, italic=False):
    run.font.size = Pt(size)
    run.font.bold = bold
    run.font.italic = italic
    run.font.color.rgb = color
    ascii_font = MONO if mono else "Calibri"
    run.font.name = ascii_font
    rpr = run._element.get_or_add_rPr()
    rfonts = rpr.find(qn("w:rFonts"))
    if rfonts is None:
        rfonts = OxmlElement("w:rFonts")
        rpr.append(rfonts)
    rfonts.set(qn("w:ascii"), ascii_font)
    rfonts.set(qn("w:hAnsi"), ascii_font)
    rfonts.set(qn("w:eastAsia"), EA)


def shade_cell(cell, fill):
    tcPr = cell._tc.get_or_add_tcPr()
    shd = OxmlElement("w:shd")
    shd.set(qn("w:val"), "clear")
    shd.set(qn("w:color"), "auto")
    shd.set(qn("w:fill"), fill)
    tcPr.append(shd)


def para(doc, text, size=10.5, bold=False, color=DARK, before=4, after=4,
         align=None, indent=None):
    p = doc.add_paragraph()
    if before is not None:
        p.paragraph_format.space_before = Pt(before)
    if after is not None:
        p.paragraph_format.space_after = Pt(after)
    if align is not None:
        p.alignment = align
    if indent is not None:
        p.paragraph_format.left_indent = Pt(indent)
    r = p.add_run(text)
    set_run(r, size=size, bold=bold, color=color)
    return p


def bullet(doc, text, level=0, bold=False, size=10.5):
    p = doc.add_paragraph(style="List Bullet" if level == 0 else "List Bullet 2")
    p.paragraph_format.space_before = Pt(2)
    p.paragraph_format.space_after = Pt(2)
    r = p.add_run(text)
    set_run(r, size=size, bold=bold)
    return p


def heading(doc, text, level=1):
    h = doc.add_heading(level=level)
    r = h.add_run(text)
    sizes = {0: 24, 1: 15, 2: 12.5, 3: 11}
    set_run(r, size=sizes.get(level, 11), bold=True, color=ACCENT)
    h.paragraph_format.space_before = Pt(12 if level else 0)
    h.paragraph_format.space_after = Pt(6)
    return h


def code_block(doc, text):
    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(4)
    p.paragraph_format.space_after = Pt(8)
    p.paragraph_format.left_indent = Pt(8)
    pPr = p._p.get_or_add_pPr()
    shd = OxmlElement("w:shd")
    shd.set(qn("w:val"), "clear")
    shd.set(qn("w:color"), "auto")
    shd.set(qn("w:fill"), "F2F2F2")
    pPr.append(shd)
    for i, line in enumerate(text.split("\n")):
        if i:
            p.add_run().add_break()
        r = p.add_run(line)
        set_run(r, size=9, mono=True)
    return p


def make_table(doc, headers, rows, widths=None, header_fill="1F4E79"):
    t = doc.add_table(rows=1, cols=len(headers))
    t.style = "Table Grid"
    t.alignment = WD_TABLE_ALIGNMENT.CENTER
    hdr = t.rows[0].cells
    for i, htext in enumerate(headers):
        hdr[i].text = ""
        r = hdr[i].paragraphs[0].add_run(htext)
        set_run(r, size=9.5, bold=True, color=RGBColor(0xFF, 0xFF, 0xFF))
        shade_cell(hdr[i], header_fill)
    for row in rows:
        cells = t.add_row().cells
        for i, val in enumerate(row):
            cells[i].text = ""
            r = cells[i].paragraphs[0].add_run(str(val))
            set_run(r, size=9.5)
    if widths:
        for i, w in enumerate(widths):
            for row in t.rows:
                row.cells[i].width = Mm(w)
    return t


doc = Document()

# 页面 A4
sec = doc.sections[0]
sec.page_width = Mm(210)
sec.page_height = Mm(297)
for m in ("top_margin", "bottom_margin"):
    setattr(sec, m, Mm(22))
for m in ("left_margin", "right_margin"):
    setattr(sec, m, Mm(20))

# Normal 样式默认中文字体
normal = doc.styles["Normal"]
normal.font.name = "Calibri"
normal.font.size = Pt(10.5)
normal.element.rPr.rFonts.set(qn("w:eastAsia"), EA)

# ============ 封面标题 ============
para(doc, "蓝牙透镜 · Bluetooth Lens", size=24, bold=True, color=ACCENT,
     align=WD_ALIGN_PARAGRAPH.CENTER, before=0, after=4)
para(doc, "技术方案与产品设计蓝图", size=16, bold=True, color=DARK,
     align=WD_ALIGN_PARAGRAPH.CENTER, after=2)
para(doc, "版本 v3.0（含技术复审与 P0 关键设计）  ·  2026-11-30", size=10, color=RGBColor(0x80, 0x80, 0x80),
     align=WD_ALIGN_PARAGRAPH.CENTER, after=10)

para(doc, "一句话定位：一款“蓝牙版放大镜”——把周围看不见的蓝牙信号“照”出来，扫描、识别、解读并记录附近每一台蓝牙设备。",
     size=11, bold=True, after=10)

# ============ 1 项目概述 ============
heading(doc, "1. 项目概述", 1)
heading(doc, "1.1 产品定位", 2)
para(doc, "蓝牙透镜是一款面向 Android 的蓝牙扫描与设备详情工具。它以“透镜”为隐喻，聚焦于“把附近蓝牙设备看得更清楚”：实时扫描、详细信息解读、厂商识别、历史记录与导出。产品强调可视化体验、中文易用性与诚实的能力边界，不夸大系统 API 无法提供的底层信息。")

heading(doc, "1.2 目标用户与使用场景", 2)
make_table(doc,
    ["目标用户", "典型场景"],
    [
        ["数码爱好者 / 极客", "了解身边有哪些蓝牙设备、品牌与信号强弱"],
        ["硬件 / 嵌入式开发者", "调试 BLE 设备，查看广播数据、Service UUID，连接读取 GATT"],
        ["测试 / QA 工程师", "信号覆盖测试、广播观察、配对与连接排查"],
        ["安防 / 运维人员", "检测陌生蓝牙设备出现（中性提醒，不做“防偷拍”承诺）"],
        ["普通用户", "寻找耳机/手环，判断设备是否在附近"],
    ],
    widths=[48, 120])

heading(doc, "1.3 设计原则", 2)
for t in [
    "可视化优先：用信号热力、距离环、RSSI 曲线把抽象信号讲清楚。",
    "易用：权限引导分步、扫描一键开启、详情结构化，降低使用门槛。",
    "诚实边界：如实标注随机地址、能力限制，不做“芯片/固件级识别”等虚假承诺。",
    "隐私优先：数据默认仅存本地、最小权限、可一键清除。",
]:
    bullet(doc, t)

# ============ 2 产品设计蓝图 ============
heading(doc, "2. 产品设计蓝图", 1)

heading(doc, "2.1 核心功能模块", 2)
bullet(doc, "实时扫描（信号热力视图）：同时扫描经典蓝牙（BR/EDR）与低功耗蓝牙（BLE）双模式；设备列表按 RSSI 实时排序并可视化；支持按名称、信号强度、类型、配对态、收藏过滤排序。", bold=False)
bullet(doc, "设备详情（“透镜”放大查看）：基础信息、RSSI 实时曲线、距离估算、BLE 广播数据完整解析、厂商识别、GATT 服务浏览、iBeacon/Eddystone 解码。", bold=False)
bullet(doc, "历史与收藏：自动记录发现过的设备（Room 本地库），支持收藏、标签、备注、按时间/地点/标签检索。", bold=False)
bullet(doc, "设备监控 / 告警：某设备出现 / 离开 / 信号消失时通知（依赖 MATCH_LOST，见 3.3.4）。", bold=False)
bullet(doc, "数据导出：单设备或全量导出 JSON / CSV，可选的扫描报告。", bold=False)

heading(doc, "2.2 信息架构", 2)
code_block(doc,
"""首页（扫描热力视图）
 ├─ 实时设备列表（按信号排序）
 ├─ 扫描历史
 ├─ 收藏
 └─ 设置
设备详情
 ├─ 概览卡片（名称 / MAC / 类型 / 厂商 / 配对态）
 ├─ 信号实时曲线 + 距离估算
 ├─ 广播数据解析（可展开原始 hex 报文）
 ├─ GATT 浏览器（连接后）
 └─ 操作：收藏 / 备注 / 导出 / 监控""")

heading(doc, "2.3 关键用户流程", 2)
para(doc, "流程 A —— 首次使用：启动 → 权限分步引导（解释用途）→ 蓝牙开关检测与引导 → 进入扫描 → 空状态提示与“重试”。", before=2, after=2)
para(doc, "流程 B —— 查看设备：列表点击设备 → 详情页（信号曲线 / 广播解析 / 厂商）→ 可选连接读取 GATT → 收藏或导出。", before=2, after=2)
para(doc, "流程 C —— 设备监控：详情页开启“盯梢” → 前台服务常驻通知 → 设备出现/离开时通知 → 可在设置一键关闭并清除。", before=2, after=2)

heading(doc, "2.4 非功能需求", 2)
make_table(doc,
    ["指标", "要求"],
    [
        ["扫描功耗", "三档可选（低功耗/平衡/低延迟），可设扫描周期与间隔"],
        ["响应速度", "冷启动 < 1.5s，扫描 3s 内出首条结果"],
        ["列表性能", "大量设备时 Compose LazyColumn 稳定 key，RSSI 采样降频"],
        ["稳定性", "真机矩阵覆盖 MIUI/EMUI/ColorOS 等国产 ROM"],
        ["合规", "最小权限、数据本地化、隐私政策与能力边界说明"],
    ],
    widths=[40, 128])

heading(doc, "2.5 商业模式", 2)
for t in [
    "免费版：扫描、设备详情、基础历史与收藏。",
    "Pro 版（订阅或买断）：GATT 浏览器、数据导出、设备监控告警、去广告、更多历史保留。",
    "轻量广告：免费版列表/详情底部非侵入式广告。",
]:
    bullet(doc, t)

heading(doc, "2.6 能力边界（如实声明）", 2)
para(doc, "Android 公开 API 可获取：设备名、MAC（经典为真实地址，BLE 多为随机地址）、RSSI、广播数据、配对态、设备大类（仅经典）。", before=2, after=2)
para(doc, "Android 公开 API 无法直接获取：蓝牙芯片型号、硬件/协议版本（Bluetooth 5.x 等）、固件版本。这些仅在设备通过 GATT Device Information Service 开放时才能读到，且不保证存在。", before=2, after=2)

# ============ 3 技术方案 ============
heading(doc, "3. 技术方案", 1)

heading(doc, "3.1 技术选型", 2)
make_table(doc,
    ["层", "选型", "说明"],
    [
        ["语言", "Kotlin", "官方首选，协程友好"],
        ["UI", "Jetpack Compose", "热力视图、实时列表响应式更新更简洁"],
        ["架构", "MVVM + Repository + 单向数据流", "UI ← ViewModel ← Repository ← 蓝牙层"],
        ["异步", "Coroutines + Flow", "扫描回调流式化（callbackFlow）"],
        ["依赖注入", "Hilt", "管理 BluetoothAdapter / Scanner / 仓储"],
        ["本地存储", "Room + DataStore", "设备历史 / 用户偏好"],
        ["网络（可选）", "Retrofit + OkHttp", "在线 OUI 厂商库、版本更新"],
        ["图表", "Compose Canvas 自绘 / Vico", "RSSI 曲线、热力环"],
    ],
    widths=[30, 48, 90])

heading(doc, "3.2 系统架构", 2)
code_block(doc,
"""┌─────────────────────────────────────────────┐
│  UI 层 (Compose)                             │
│   热力视图 / 设备列表 / 详情页 / 设置         │
└──────────────┬──────────────────────────────┘
               │ StateFlow<UiState>
┌──────────────▼──────────────────────────────┐
│  ViewModel 层                                │
│   ScanViewModel / DetailViewModel / ...      │
└──────────────┬──────────────────────────────┘
┌──────────────▼──────────────────────────────┐
│  Repository 层                               │
│   DeviceRepository（扫描/历史/收藏聚合）      │
│   OuiRepository（厂商查询，离线+在线）        │
│   GattRepository（连接/GATT 读取）            │
└──────┬───────────────────┬──────────────────┘
┌──────▼─────────┐  ┌──────▼──────────────┐
│ 蓝牙数据源      │  │ 本地数据源          │
│  ClassicScanner │  │ Room(DeviceDao)    │
│  BleScanner     │  │ DataStore(偏好)    │
│  GattClient     │  └────────────────────┘
└────────────────┘""")

heading(doc, "3.3 蓝牙技术实现", 2)

heading(doc, "3.3.1 双模式并行扫描", 3)
code_block(doc,
"""// 1) 经典蓝牙扫描（startDiscovery + BroadcastReceiver）
adapter.startDiscovery()  // 系统回调 ACTION_FOUND / DISCOVERY_FINISHED

// 2) BLE 扫描（callbackFlow 封装为 Flow）
val scanFlow: Flow<ScanResult> = callbackFlow {
    val scanner = adapter.bluetoothLeScanner  // 可能为 null，需判空
    val cb = object : ScanCallback() {
        override fun onScanResult(cbType: Int, result: ScanResult) {
            trySend(result)
        }
    }
    scanner.startScan(scanFilters, scanSettings, cb)
    awaitClose { scanner.stopScan(cb) }
}""")

heading(doc, "3.3.2 扫描生命周期（两类扫描分开管理）", 3)
para(doc, "经典蓝牙 startDiscovery() 每次约 12 秒、时长由系统决定，App 只能 cancelDiscovery() 提前终止，无法设为“10 秒”。BLE 扫描可用 ScanSettings 精确控制时长与模式（低功耗/平衡/低延迟）。产品上按两种生命周期分别展示状态，避免“10s 可调”的错误表述。", before=2, after=2)

heading(doc, "3.3.3 去重与实时更新（修正点）", 3)
para(doc, "不能在 Flow 上使用 distinctUntilChangedBy { device.address }——它会丢弃同一设备的后续 RSSI 更新。正确做法：ScanResult 流不过滤，在 ViewModel 用 Map<address, DeviceState> 聚合，每个地址只更新最新 RSSI；“新设备发现”用 firstSeen 标记而非去重。", before=2, after=2)
code_block(doc,
"""// 聚合示例（示意）
scanFlow
    .onEach { result ->
        _devices.update { map ->
            val cur = map[result.device.address] ?: DeviceState.new()
            map + (result.device.address to cur.update(result))
        }
    }
    .launchIn(viewModelScope)""")

heading(doc, "3.3.4 设备离开监控（MATCH_LOST 专项）", 3)
para(doc, "普通 ScanCallback 拿不到“设备消失”事件。实现盯梢/离开告警需三者同时满足：MATCH_LOST 回调、MATCH_MODE_AGGRESSIVE 匹配模式、至少一个 ScanFilter；aggressive 模式更耗电。", before=2, after=2)
code_block(doc,
"""scanSettings.setCallbackType(
    CALLBACK_TYPE_ALL_MATCHES or CALLBACK_TYPE_MATCH_LOST)
scanSettings.setMatchMode(MATCH_MODE_AGGRESSIVE)
scanner.startScan(scanFilters, scanSettings, cb)  // 必须至少一个 ScanFilter""")

heading(doc, "3.3.5 厂商识别（U/L 位判断）", 3)
para(doc, "BLE 地址大量为随机地址，其首字节次低位（U/L 位，locally administered）= 1 时，OUI 前缀不是 IEEE 分配，查厂商无意义。查询 OUI 前必须先判断 U/L 位：U/L=0（公共地址/经典设备）才可查且可信；U/L=1（随机地址）不查，并在详情页标注“随机地址，无法识别厂商”。", before=2, after=2)
code_block(doc,
"""fun isLocallyAdministered(mac: String): Boolean {
    val first = mac.split(":")[0].toInt(16)
    return (first and 0x02) != 0   // U/L 位 = 首字节 bit1
}""")

heading(doc, "3.4 可采集信息清单", 2)
make_table(doc,
    ["信息", "来源", "说明"],
    [
        ["设备名", "Device.name / ScanRecord", "需 CONNECT 权限；BLE 常无完整名，需空值处理"],
        ["MAC 地址", "Device.address", "BLE 多为随机地址（见 3.3.5）"],
        ["设备类型/大类", "BluetoothClass", "仅经典设备；Android 13 起已 Deprecated，需兜底"],
        ["配对/绑定状态", "bondState", "BOND_NONE / BONDING / BONDED"],
        ["RSSI", "ScanResult.rssi", "信号强度，可绘制曲线"],
        ["广播数据", "ScanRecord", "Service UUID、Manufacturer Data、Tx Power、Appearance"],
        ["厂商", "Manufacturer ID / MAC OUI", "需内置 IEEE OUI 库 + U/L 位判断"],
        ["iBeacon/Eddystone", "解析广播字节", "需自定义解析 UUID/Major/Minor"],
        ["GATT 服务/特征", "连接后 discoverServices", "高级功能"],
        ["设备信息（型号/固件）", "GATT 读 0x180A", "设备端是否开放决定，不保证存在"],
    ],
    widths=[34, 50, 84])

heading(doc, "3.5 权限适配矩阵", 2)
code_block(doc,
"""<uses-permission android:name="android.permission.BLUETOOTH_SCAN"
    android:usesPermissionFlags="neverForLocation" />
<uses-permission android:name="android.permission.BLUETOOTH_CONNECT" />
<!-- 兼容 6.0 ~ 11 -->
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
<uses-permission android:name="android.permission.BLUETOOTH" android:maxSdkVersion="30" />
<uses-permission android:name="android.permission.BLUETOOTH_ADMIN" android:maxSdkVersion="30" />""")
make_table(doc,
    ["Android 版本", "扫描所需权限", "备注"],
    [
        ["6.0 – 11（API 23–30）", "ACCESS_FINE_LOCATION 或 ACCESS_COARSE_LOCATION + BLUETOOTH/BLUETOOTH_ADMIN", "定位权限可用粗粒度降低门槛；且必须打开系统“位置信息”开关，否则 BLE 返回空"],
        ["12+（API 31+）", "BLUETOOTH_SCAN + BLUETOOTH_CONNECT", "设 neverForLocation 可免定位权限，但系统会过滤部分可定位信息/beacon，可能漏设备"],
    ],
    widths=[36, 74, 58])
para(doc, "权限策略：Scan / Connect 两个权限分别、分时机申请（扫描时申请 Scan，连接时申请 Connect）；neverForLocation 的“隐私模式（可能漏设备）”与“完整模式（定位权限，结果最全）”做成二选一，让用户知情选择。", before=2, after=2)

heading(doc, "3.6 数据模型（核心）", 2)
code_block(doc,
"""Device(实体表)
 ├─ id, name, address, deviceClass, bondState
 ├─ firstSeen, lastSeen, rssiAvg, rssiMin, rssiMax
 ├─ isFavorite, tag, note
 └─ manufacturer, isBle, isBeacon, beaconType

RssiSample(时序表)   // 详情页曲线用，滚动清理
 ├─ deviceId, rssi, timestamp

GattService / GattCharacteristic(缓存表)
 ├─ uuid, properties, value""")

heading(doc, "3.7 后台扫描与功耗", 2)
for t in [
    "前台优先：扫描/监控期间用 Foreground Service + 常驻通知，避免后台被杀。",
    "Android 14+ 需声明 FOREGROUND_SERVICE_CONNECTED_DEVICE 权限 + foregroundServiceType=\"connectedDevice\"；Android 12+ 后台启动 FGS 受限，须由用户在前台主动开启。",
    "可调扫描参数：ScanSettings 三档功耗模式，扫描周期可设（如扫 10s 停 5s）。",
    "RSSI 曲线降低采样频率到约 1Hz，历史时序表滚动清理，避免内存膨胀。",
]:
    bullet(doc, t)

# ============ 4 难点与对策 ============
heading(doc, "4. 关键技术难点与对策", 1)
make_table(doc,
    ["难点", "对策"],
    [
        ["BLE 地址随机化，MAC 每次变化，无法稳定识别同一设备", "用“设备名 + 广播特征(UUID/Manufacturer Data)”做指纹去重；展示标注“随机地址”；可解析私有地址需配对才能还原身份地址"],
        ["RSSI 距离估算不准", "明确标注“估算值”，用 Tx Power + RSSI 的对数距离损耗模型，提示受遮挡/天线影响"],
        ["厂商识别覆盖不全 / 随机地址查错", "内置精简 OUI 库离线可用 + 联网增量更新完整 IEEE OUI 库；先判断 U/L 位再查询"],
        ["设备信息少（芯片/协议版本拿不到）", "靠 GATT Device Information Service 与 OUI 尽量补齐，产品文案避免夸大"],
        ["后台扫描被系统节流", "前台服务 + 用户主动开启，不做静默长期监听（也符合合规）"],
        ["MATCH_LOST 实现成本", "作为独立技术专项，aggressive 匹配 + ScanFilter + 前台服务"],
    ],
    widths=[62, 106])

# ============ 5 隐私与合规 ============
heading(doc, "5. 隐私与合规", 1)
for t in [
    "最小权限：不申请无关权限；定位权限可用 coarse 或 neverForLocation 弱化。",
    "数据本地化：扫描记录默认仅存本地（Room），上传需用户明确授权。",
    "明示告知：首次扫描弹窗说明“本 App 会读取附近蓝牙设备信息，仅用于本地展示”。",
    "导出脱敏：导出前可勾选是否包含完整 MAC。",
    "合规要点：Google Play 蓝牙权限政策、个人位置数据政策；不发布“检测间谍/偷拍设备”类虚假宣传；数据可一键清除、卸载即删。",
    "版本策略：minSdk 26（Android 8）+ 分支适配；2026 年 Google Play 要求 targetSdk ≥ 35（Android 15），需按最新 SDK 重验权限与 FGS 行为。",
]:
    bullet(doc, t)

# ============ 6 里程碑 ============
heading(doc, "6. 开发计划与里程碑", 1)
make_table(doc,
    ["阶段", "内容", "产出"],
    [
        ["M1（1 周）", "骨架 + 权限框架 + 双模式扫描打通", "可扫描并列表展示"],
        ["M2（2 周）", "详情页、广播数据解析、RSSI 曲线、OUI 厂商识别（含 U/L 判断）", "核心“透镜”体验"],
        ["M3（1 周）", "历史记录、收藏、标签、搜索", "完整闭环"],
        ["M4（2 周）", "MATCH_LOST 监控专项 + iBeacon/Eddystone 解析 + GATT 浏览器 + 导出", "进阶能力"],
        ["M5（1 周）", "设置、功耗优化、隐私文案、真机矩阵测试", "打磨上线"],
    ],
    widths=[30, 88, 50])

# ============ 7 风险 ============
heading(doc, "7. 风险与对策", 1)
make_table(doc,
    ["风险", "对策"],
    [
        ["能力天花板：Android 不开放芯片/固件等底层信息", "定位上诚实，靠 GATT + OUI 尽力补齐"],
        ["兼容性：国产 ROM 对蓝牙/后台限制差异大", "真机矩阵测试 MIUI/EMUI/ColorOS"],
        ["竞品：nRF Connect、LightBlue 等工具成熟", "在可视化、历史管理、厂商识别、中文易用性上差异化"],
        ["隐私合规与商店审核", "能力边界声明 + 最小权限 + 不做“防偷拍”宣传"],
    ],
    widths=[62, 106])

# ============ 8 附录 ============
heading(doc, "8. 附录", 1)
heading(doc, "8.1 v2 修订说明（相对首版复审）", 2)
for t in [
    "修正：Flow 去重逻辑错误（改 Map 聚合），避免吞掉 RSSI 更新。",
    "修正：经典蓝牙扫描时长固定约 12s，不可“10s 可调”，两类扫描生命周期分开描述。",
    "新增：MATCH_LOST + MATCH_MODE_AGGRESSIVE + ScanFilter 的离开监控专项。",
    "新增：OUI 查询前 U/L 位判断，避免随机地址查厂商得出垃圾数据。",
    "补正：6.0–11 可用 coarse 权限、必须开定位开关；neverForLocation 会过滤结果需二选一。",
    "补正：Android 14+ FGS connectedDevice 类型与权限声明。",
    "产品补：商业模式、冷启动/空状态、列表性能、数据清除条款；删除“防偷拍”误导定位。",
]:
    bullet(doc, t)

heading(doc, "8.2 待确认事项", 2)
for t in [
    "minSdk / targetSdk 最终取值（建议 minSdk 26、targetSdk 35+）。",
    "付费墙边界：GATT 浏览器 / 导出 / 监控是否归 Pro。",
    "OUI 库的离线内置体积与在线更新频率。",
]:
    bullet(doc, t)

# ============ 9 技术复审与 P0 关键设计（v3.0 增补） ============
heading(doc, "9. 技术复审意见与 P0 关键设计（v3.0 增补）", 1)
para(doc, "本节为第二轮技术复审结论：整体骨架正确，但在动工前需补齐 4 个 P0 结构项（领域模型 / 接入层 / 连接层 / 后台节流），并落实一批 P1 优化。以下给出 P0 的可落地接口与伪代码。", after=6)

heading(doc, "9.1 复审优先级总表", 2)
make_table(doc,
    ["优先级", "事项", "理由"],
    [
        ["P0", "设备身份与观测分离（RPA 轮换）", "地址随机化会从根上破坏历史/收藏/监控"],
        ["P0", "统一蓝牙接入抽象（BluetoothSource）", "消除异构回调分支，可测、可扩展"],
        ["P0", "GattManager 连接状态机 + 超时", "GATT 是高级功能门面，易卡死/泄漏"],
        ["P0", "后台扫描被 Android 8+ 节流如实说明", "系统硬限制，不写清会误判为 bug"],
        ["P1", "背压/降采样、Compose 状态粒度、ScanRecord 缓存", "高频回调下的稳定性与流畅性"],
        ["P1", "厂商识别首选 Manufacturer Data 公司 ID", "BLE 随机地址下 OUI 大多失效"],
        ["P1", "距离估算定性分档 + ScanCoordinator + 测试策略", "诚实性、状态仲裁、可维护性"],
        ["P2", "聚合字段去冗余、OUI/公司库加载方式", "数据一致性与启动性能"],
    ],
    widths=[16, 84, 68])

heading(doc, "9.2 P0-1：设备身份与观测分离", 2)
para(doc, "随机地址（RPA）会轮换，同一设备地址一变就在列表“分身”、历史“重复”。因此把“一次观测”与“稳定身份”拆开：观测保留瞬时字段，身份用指纹合并。", before=2, after=4)
code_block(doc,
"""// 一次扫描观测（瞬时，不可作唯一键）
data class DeviceObservation(
    val address: String,          // 可能随机化
    val name: String?,            // 可能为空
    val rssi: Int,
    val record: ScanRecord?,
    val source: Source,           // CLASSIC / BLE
    val timestamp: Long,
    val isLocallyAdministered: Boolean,
)

// 稳定身份指纹（用于合并“同一设备”）
data class DeviceIdentity(
    val name: String?,            // 归一化后的名称
    val serviceUuids: Set<UUID>,  // 广播服务集合
    val companyId: Int?,          // Manufacturer Data 公司 ID
    val addressType: Boolean,     // U/L 位
) {
    fun fingerprint(): String =
        listOf(name ?: "", serviceUuids.sorted().joinToString(),
               companyId?.toString() ?: "", addressType.toString())
            .joinToString("|")
}""")

heading(doc, "9.3 P0-2：统一蓝牙接入抽象", 2)
code_block(doc,
"""interface BluetoothSource {
    val observations: Flow<DeviceObservation>
    fun start()
    fun stop()
    val state: StateFlow<ScanState>
}

// 经典适配器：BroadcastReceiver + ACTION_FOUND 归一化
class ClassicScanner(...) : BluetoothSource {
    override val observations = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                if (i?.action == BluetoothDevice.ACTION_FOUND)
                    trySend(i.toObservation())
            }
        }
        context.registerReceiver(receiver, IntentFilter(ACTION_FOUND),
            Context.RECEIVER_NOT_EXPORTED)      // Android 14+ 必填
        awaitClose { context.unregisterReceiver(receiver) }
    }.buffer(BUFFERED, BufferOverflow.DROP_OLDEST)
}

// BLE 适配器：ScanCallback 归一化，降采样
class BleScanner(...) : BluetoothSource {
    override val observations = callbackFlow {
        val cb = object : ScanCallback() {
            override fun onScanResult(t: Int, r: ScanResult) { trySend(r.toObservation()) }
        }
        scanner.startScan(filters, settings, cb)
        awaitClose { scanner.stopScan(cb) }
    }.buffer(BUFFERED, BufferOverflow.DROP_OLDEST)
     .conflate()              // 同地址合并，只留最新
     .sample(1.seconds)       // RSSI 降采样
}""")

heading(doc, "9.4 P0-3：GattManager 连接状态机", 2)
code_block(doc,
"""enum class GattState { IDLE, CONNECTING, DISCOVERING, READY, CLOSED }

class GattManager(
    private val semaphore: Semaphore = Semaphore(4),   // 连接数限流
) {
    suspend fun <T> withConnection(
        device: BluetoothDevice, block: (BluetoothGatt) -> T,
    ): T = semaphore.withPermit {
        val gatt = device.connectGatt(ctx, false, callback)
            ?: throw GattException("connect failed")
        try {
            withTimeout(CONNECT_TIMEOUT) { callback.awaitConnected() }
            withTimeout(DISCOVERY_TIMEOUT) {
                gatt.discoverServices(); callback.awaitServicesDiscovered()
            }
            block(gatt)
        } finally {
            gatt.close()      // 必须释放，否则资源泄漏
        }
    }
}""")

heading(doc, "9.5 P0-4：后台扫描节流（如实说明）", 2)
para(doc, "Android 8.0（API 26）起，应用进入后台后 BLE 扫描结果被系统降频，前台服务不豁免。因此：前台可见 = 低延迟扫描 + 实时曲线；后台监控 = 接受降频，只做“出现/消失”判定。产品文案需注明“后台告警存在秒级~十秒级延迟”。", before=2, after=2)

heading(doc, "9.6 P1 关键优化落地", 2)
bullet(doc, "厂商识别双通道：BLE 用广播 Manufacturer Specific Data 前两字节（little-endian 公司 ID）查 Bluetooth SIG Assigned Numbers；经典/公共地址再走 IEEE OUI。", bold=False)
bullet(doc, "距离估算定性分档（近/中/远）：RSSI 滑动窗口平滑后分档；经典设备不给距离；避免“米”的假精度。", bold=False)
bullet(doc, "ScanCoordinator 仲裁扫描状态（Idle/Starting/Scanning/Stopped/Error），处理适配器 null、权限缺失、startScan 返回 false。", bold=False)
bullet(doc, "Compose：用 mutableStateMapOf 按 key 原地更新 + @Immutable 设备项 + LazyColumn 稳定 key + derivedStateOf 过滤排序。", bold=False)
bullet(doc, "测试：解析层（广播/U-L 位/iBeacon/Company ID）纯函数单测 + 权限矩阵 Robolectric + Fake BluetoothSource 测 VM + 真机矩阵。", bold=False)

out = "D:\\code\\ai-dev\\blens\\docs\\蓝牙透镜-技术方案与产品设计蓝图-v3.0.docx"
doc.save(out)
print("SAVED:", out)
