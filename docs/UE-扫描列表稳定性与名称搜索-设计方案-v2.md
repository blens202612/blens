# 扫描列表稳定性 + 名称模糊搜索 · v2 规格与实施记录

> 状态：**已批准并实施**（Q1–Q10 全部按建议执行）
> 取代：`UE-扫描列表稳定性与名称搜索-设计方案-v1.md`
> 复审依据：`UE-扫描列表稳定性与名称搜索-对抗性复审-v1.md`（3 阻断 / 8 高 / 10 中 / 7 低）
> 构建状态：**未编译**（本环境无 JDK / Android SDK / Gradle），见 §7

---

## 1. 审批结论（已锁定）

| # | 决策 | 落地值 |
|---|---|---|
| Q1 | 默认排序 | `SIGNAL_STABLE`：近/中/远分档 + 档内首次发现升序 |
| Q2 | 新设备出现 | **按 Q10 裁剪**：不设"新发现区"，新设备插入所属档位末尾（零位移），已滚动/冻结期间不插入 |
| Q3 | 搜索范围 | 仅名称（未命名设备可用 `未命名/unnamed/unknown/n/a/未知` 命中） |
| Q4 | 搜索入口 | 顶栏 🔍 图标 → 展开为整行搜索条 |
| Q5 | 实时精确序 | 保留为 `SIGNAL_LIVE`，排序弹层内可选并附风险说明 |
| Q6 | 档位阈值 | 近 ≥ −62、中 ≥ −78、迟滞 **±5 dBm** |
| Q7 | 身份键 | 采用 (c) 先止血 + (a) 公共地址入键（见 §3） |
| Q8 | 扫描阶段 | 引入 `PAUSED`，经典发现窗口自动循环重启 |
| Q9 | 消失设备 | (a) 原位灰显，**永不搬移** |
| Q10 | MVP 裁剪 | 砍：新发现区、pill、趋势箭头、已消失折叠区；保：分档/稳定序/节拍/冻结/排序面板/搜索 |

---

## 2. 与 v1 的差异（R1–R12 执行情况）

| R | 内容 | 状态 |
|---|---|---|
| R1 | 身份键修复 | ✅ `DeviceKey` + `DeviceIdentity` 名称归一化 |
| R2 | 扫描阶段模型 | ✅ `ScanState.PAUSED` + `ScanCoordinator.sourceStates` |
| R3 | 时间基统一 | ✅ BLE/经典统一 `System.currentTimeMillis()` |
| R4 | 搜索态不分组 | ✅ |
| R5 | 冻结期间禁止插入 | ✅ 新设备需下一次 `evaluateTiers` 才入列 |
| R6 | 冷却 30s、迟滞 ±5 | ✅ `TierTracker` 默认值 |
| R7 | 删除"已消失"折叠区 | ✅ 原位灰显 |
| R8 | 批量上限/首批豁免 | ✅ 改为"按档位整体提交 + 首批 1s 内建立"（无行数上限，因为同批只发生一次整体分档） |
| R9 | 错误上抛 + 重试 | ✅ coordinator 聚合 ERROR，UI 可重试 |
| R10 | 滚动位置按 key 恢复 | ✅ 锚点设备键 + `scrollToItem` |
| R11 | 状态归属与持久化 | ✅ `sortMode/filter/searching/query` 入 `SavedStateHandle` |
| R12 | M/L 级细则 | ✅ 大部分；i18n 与收藏 UI 推迟（见 §6） |

---

## 3. 关键规则（实施后版本）

### 3.1 设备键（`core/model/DeviceKey.kt`）

```
无身份证据（无名、无 UUID、无公司 ID）      → "addr:<MAC>"
有证据 + 随机地址（U/L=1）                 → "id:<指纹>"
有证据 + 公共地址（U/L=0）                 → "id:<指纹>@<MAC>"
```
指纹 = `名称(trim+小写)|UUID集合|公司ID|U/L位`。

**已知残留**：两台"同名 + 同 UUID + 同公司 ID"的随机地址设备仍会合并（如同一型号手环）。
这是 Q7 选择"先止血"的代价；后续可用"同指纹多地址并存 + 手动合并提示"解决。

### 3.2 节拍

| 周期 | 动作 |
|---|---|
| 1 s | 推进活跃时钟、刷新数值（平滑 RSSI、失联秒数）；不换档、不插入 |
| 5 s | 评估档位（迟滞 + 30 s 冷却）、插入新设备、提交一次位置变化 |
| 2 s | 批量落库（每设备只保留最后一条待写观测） |
| 事件 | 滚动/点击 → 冻结 3 s；排序/筛选/搜索为显式动作，立即重排 |

### 3.3 失联（活跃观测时钟）

- 只有数据源处于 `STARTING/SCANNING` 时，该源的时钟才 `+1s`。
- 设备"距今" = `clock[source] - lastActive[key]`。
- 阈值：BLE **10 s**、经典 **30 s**（经典一次窗口约 12 s，30 s ≈ 2–3 个窗口，避免"一个窗口漏扫"就判死）。
- 经典 `PAUSED`（窗口间歇）期间时钟冻结 → **不会**把整批设备判死（复审 B2）。
- 失联行原位灰显（`信号消失 Ns`），恢复后自动复原。

### 3.4 平滑

`1 秒窗口均值 → EMA(α=0.2)`。测试用 `-40/-80` 交替验证窗口均值 = `-60`，阶梯变化验证 EMA 滞后一档（`-60 → -64`）。

### 3.5 搜索评分

| 命中 | 分值 |
|---|---|
| 完全相等 | 100 |
| 前缀 | 85（名称 ≤6 字符 +5） |
| 连续子串 | 65 − 2×起始下标，最低 45 |
| 子序列（token ≥3 字符） | 35 + 4×连续命中 − 跳过字符数，最低 12 |
| 未命名别名 | 70（无高亮） |

下限 `max(12, 8 × token 总长度)`；多词 AND；单字符只允许前缀。

**与复审的偏离**：删除了"子序列跨度 ≤ 名称 60%"的限制——它会误杀 `mb8 → Mi Band 8` 这类首字母输入（复审 M1 与验收 #6 自相矛盾），改用"仅 ≥3 字符 + 分数下限"约束。

**高亮安全**：预处理只做"全角转半角 + 小写"，长度保持，命中下标可 1:1 用于原文 `AnnotatedString`。

---

## 4. 实施清单

**新增（10）**
- `core/model/SignalTier.kt`、`core/model/DeviceKey.kt`
- `ui/scan/RssiSmoother.kt`、`TierTracker.kt`、`DeviceNameMatcher.kt`、`ScanSortMode.kt`、`ScanRow.kt`
- `core/di/CoroutineModule.kt`
- 测试 4 份：`DeviceNameMatcherTest`、`RssiSmootherTest`、`TierTrackerTest`、`DeviceKeyTest`

**修改（12）**
- `core/model/ScanState.kt`（+PAUSED）、`DeviceIdentity.kt`（名称归一化）
- `core/bluetooth/BluetoothSource.kt`（+`kind`）、`ClassicScanner.kt`（发现循环 + 阶段）、`BleScanner.kt`（时间基 + 失败上报）、`ScanCoordinator.kt`（状态聚合）
- `core/di/BluetoothModule.kt`（注入作用域）
- `data/db/DeviceDao.kt`（`findByFingerprint`）、`data/repository/DeviceRepository.kt`（键规则 + 保留收藏/首次时间 + 返回键）
- `ui/scan/ScanViewModel.kt`（重写）、`ui/scan/ScanScreen.kt`（重写）
- `ui/detail/DetailScreen.kt`（定性距离 + 配对常量）
- `gradle/libs.versions.toml`、`app/build.gradle.kts`（junit、material-icons-core、unit test 配置）

**未改动**：GATT 管理器（未接线）、`Background` 服务、权限门（保留原有分 SDK 分支）。

---

## 5. 验收标准（可测项）

1. `mb8` 命中 `Mi Band 8`；`airp` 命中 `AirPods Pro`；`air pro` 命中；单字符 `a` 只命中前缀设备（已写成单测，待 `testDebugUnitTest`）。
2. 档位跨边界反复抖动时，冷却 30 s + 迟滞 5 dBm 下 60 s 内跨档 ≤3 次（单测已覆盖单次判定，端到端需回放轨迹）。
3. 经典发现窗口结束后设备不会被判失联（需真机：观察 30 s 内无灰显批量出现）。
4. 3 台匿名 BLE 设备显示为 3 行（单测覆盖键规则）。
5. 搜索态不显示档位小标题；退出搜索恢复到锚点设备所在位置。
6. 失联行原位灰显、不搬移。

---

## 6. 已知限制 / 推迟项

| 项 | 说明 |
|---|---|
| 候选未编译 | 无 JDK/SDK，见 §7 |
| RPA 同型号合并 | 见 §3.1 |
| 收藏 / 备注 / 导出 / GATT / 监控 | 未在本轮范围 |
| i18n | 新增 UI 仍用中文字面量；未抽 `strings.xml` |
| 无设备过期清理 | 本轮会话内只灰显不删除；跨会话靠内存回收 |
| 经典窗口自动重启 4 s | 增加功耗与延迟，未做用户开关 |
| 排序模式 `SIGNAL_LIVE` | 会真实跳动，属显式选择 |
| 无障碍 | 行内容可读，但未写 `stateDescription`/播报策略 |

---

## 7. 构建与验证状态（务必先读）

本环境**没有 JDK、Android SDK、Gradle**，仓库也未提交 wrapper，因此：

- 未执行 `assembleDebug` / `testDebugUnitTest`，以上代码尚未经过编译器验证；
- 已做人工静态核对与两名独立复审（编译风险 + 行为逻辑）；
- **预期风险点**（若首次编译失败，优先看这几处）：
  1. `Modifier.animateItem()`（Compose 1.7 API，位于 `LazyItemScope`）；
  2. `TextFieldValue.composition`；
  3. `androidx.compose.material:material-icons-core` 依赖（已显式加入）；
  4. `combine(Iterable<Flow<T>>, transform)` 与 `associate { it }` 的类型推断；
  5. 测试里 `DeviceObservation(record = null)` 对 Android 桩类的依赖。
- 建议在 Android Studio 打开后先跑：`./gradlew :app:assembleDebug` 与 `:app:testDebugUnitTest`。

---

## 8. 复审回归修订（两名独立复审返回后）

### 8.1 会编译失败的问题（已修）

| 位置 | 问题 | 修法 |
|---|---|---|
| `ScanViewModel` 搜索排序 | `Comparator.thenBy(Comparator)` 不存在 | 改用 `thenComparator` |
| `ClassicScanner.onReceive` | 在 `Intent?` 上直接调用 `getParcelableExtra`，智能转换不成立 | 先 `val received = intent ?: return` |

### 8.2 行为缺陷（已修）

| # | 问题 | 修法 |
|---|---|---|
| 1 | 输入完整名称（`airpods pro` / `mi band 8`）搜不到 | 增加"整名精确"短路（100 分）；下限改为按最长 token 计算；单字符 token 支持"独立单词"（如 `band 8` 的 `8`） |
| 2 | `SIGNAL_LIVE` / `LAST_SEEN` 在冻结/锁定时仍每秒重排 | 冻结/锁定时保留既有 key 顺序，新设备追加末尾；`allowSort` 与 `allowMotion` 解耦 |
| 3 | 锁定后新设备永不显示 | 锁定时仍为新键定档并插入（既有行顺序不变） |
| 4 | 名称后到导致键变化、同一设备分裂两行 | 新增 `DeviceKeyResolver`：同一地址在会话内只分配一个键 |
| 5/6 | 无 RSSI 的 −120 哨兵参与平滑，导致档位抖动 | 哨兵不进入平滑；展示时映射为 `null`→"—" |
| 7 | 重进扫描页把旧设备当实时设备 | 每次 `startScan` 清空会话（仓库快照 + 平滑/档位/时钟） |
| 8 | 扫描中关蓝牙不报错、时钟继续走 | BLE/经典都监听 `ACTION_STATE_CHANGED`，`STATE_OFF` → ERROR + 结束流 |
| 9 | 停止扫描的写入可能被取消 | 落库改到应用级作用域 + 互斥串行；键由调用方传入（避免后台线程访问解析器） |
| 10 | ERROR 下"开始扫描"是死按钮 | `toggleScan` 在 ERROR 时走 `retry`；`startScan` 先取消旧 job |
| 11 | 被筛选清空时的空态文案错误、搜索态无筛选入口 | 空态按"隐藏数量"分支；筛选 chips 在搜索态也保留 |
| 12 | 无 RSSI 显示 `-120` | 映射为 `null`，显示"—" |
| 13 | `lowercase()` 对个别字符扩长导致高亮错位 | 改为逐字符 `lowercaseChar()`（长度保持） |
| 14 | 单 token 也拿 +10 奖励 | 奖励仅限多 token 且每个都达到"词首命中"分 |
| 15 | 滚动只冻结 3 秒（持续拖动会中途解冻） | 滚动期间持续冻结（30s 滚动窗口），停止后再延 3 秒 |
| 16 | 锁定时"立即重排"无效、换排序绕过锁定 | 显式动作走 `force=true` 一次性豁免 |
| 17 | 首帧定档即进入冷却，新设备 30s 内无法降档 | 冷却只对"已发生过变化"的设备生效 |
| 18 | 空字符串名称显示空白、排最前 | 统一 `takeIf { isNotBlank() }` → 占位名 |
| 19 | 漏收 `DISCOVERY_FINISHED` 时状态卡在 SCANNING | 20s 超时兜底 + 每轮开始前排空残留信号 |

### 8.3 明确未修（记录在案）

| 项 | 原因 |
|---|---|
| 观测热路径仍在主线程解析/hex（复审 #20） | 牵涉线程边界与状态归属，单独排期；当前 1Hz 渲染已限制 UI 压力 |
| `GattManager` 仍未接线 | 本轮范围外 |
| i18n | 推迟 |
| RPA 同型号设备（同名 + 同 UUID + 同公司 ID）仍会合并 | Q7"先止血"的已知代价 |

### 8.4 测试回归

- `DeviceNameMatcherTest`：新增整名精确（含数字）、`band 8`、词首 vs 子序列、奖励分数断言；把过松断言（`>=12`、`>=85`）改为确定值或收紧。
- `TierTrackerTest`：改为真正验证迟滞（不再被冷却掩盖），新增"首帧豁免冷却"与"变化后冷却"两条。
- 新增 `DeviceKeyResolverTest`：晚到名称不改键、地址轮换仍合并、匿名设备分行、reset 后可重算。

