# 发布流程（由 lead 负责执行）

> 适用范围：`blens` Android 应用。本文件是**操作手册**，约定版本、提交、打 tag、CI、回滚，以及本机环境的特殊处理。
> 维护者：lead（AI）。人类只需验收 Release 产物。

## 1. 职责边界

| 环节 | 谁做 | 说明 |
|---|---|---|
| 改代码 / 单测 / 文档 | lead | 每次改动必须带可验证的测试或验收说明 |
| 版本号与发布说明 | lead | 版本号单调递增，禁止回退 |
| 提交、打 tag、推送 | lead | 推送前必须让 `testDebugUnitTest` 在 CI 通过 |
| 构建与产物发布 | CI（GitHub Actions） | 本机无 JDK/SDK，禁止本地构建作为发布依据 |
| Release 验收 | 人类 | 下载 APK 实机安装确认 |

## 2. 版本约定

- `versionName`：`MAJOR.MINOR.PATCH`，与 tag 一一对应（`v0.2.0`）。
- `versionCode`：每次发布 **+1**，只增不减（已发布版本回滚时用新版本号重发）。
- 发布说明必须存在：`docs/release-notes/v<版本>.md`，否则 CI 用自动生成说明（不推荐）。

## 3. 标准发布步骤

```powershell
# 0) 工作区必须干净
git status --porcelain

# 1) 先写发布说明（脚本不会自动生成，强制先想清楚改了什么）
#    路径：docs/release-notes/v0.3.0.md

# 2) 一键发布（升版本 -> 提交 -> 打 tag -> 推送 main 与 tag）
powershell -NoProfile -ExecutionPolicy Bypass -File ./scripts/release.ps1 -Version 0.3.0
# PowerShell 7 用户可用：pwsh -File ./scripts/release.ps1 -Version 0.3.0

# 等价手工步骤：
#   改 app/build.gradle.kts：versionCode+1、versionName=0.3.0
#   git commit -m "chore(release): 0.3.0"
#   git tag -a v0.3.0 -m "release v0.3.0"
#   git push origin main && git push origin v0.3.0
```

> `scripts/release.ps1` 刻意只用 ASCII 输出：本机默认执行环境是 Windows PowerShell 5.1，
> 它会把无 BOM 的 UTF-8 当 ANSI 读，含中文的脚本会直接语法报错。维护时请保持纯 ASCII。

## 4. CI 行为（.github/workflows/android.yml）

| 触发 | 结果 |
|---|---|
| push 到 `main`/`master` | 跑单测 → 构建 debug APK → 上传 artifact |
| push `v*` tag | 同上，并 **创建 GitHub Release**，附 `app-debug.apk` |
| 手动 `workflow_dispatch` | 跑单测 + 构建（不发 Release） |

单测是发版闸门：失败则不产出 Release。修复后请打**新 tag**，不要移动已存在的 tag。

## 5. 失败处理

1. 在 Actions 页面看失败步骤；单测失败优先修断言/实现，不跳过。
2. 修复后按正常流程发下一个 PATCH 版本（如 `v0.2.1`）。
3. 已发布 Release 有问题：发新版本并标记旧的为 superseded（可在 Release 说明中注明），**不重写历史**。
4. CI 环境类失败（SDK/网络）可直接 `Re-run jobs`。

## 6. 本机环境注意事项（关键）

| 事项 | 结论 |
|---|---|
| 直接访问 github.com | 超时（出网被限制），必须走本机代理 `127.0.0.1:7897` |
| git 走 HTTP 代理 | `SSL_ERROR_SYSCALL`（TLS 指纹被拦）；**必须** `git config --local http.sslBackend schannel` |
| 代理连通性 | `curl --proxy http://127.0.0.1:7897 https://api.github.com` 返回 200 即可用 |
| 凭证 | Git Credential Manager 需读取工作区外凭证库，推送需提升权限（danger-full-access） |
| 仓库地址 | 已迁移：`https://github.com/blens202612/blens.git`（旧 `hqs93/blens` 会 301） |
| CI 查询 | 仓库为 public，可用 `api.github.com` 匿名查询 runs / releases |

## 7. 签名策略（v0.2.1 起）

**两把钥匙、两个包名**，从根上消除"签名不一致 / 覆盖安装失败"：

| 变体 | applicationId | 包名/应用名 | 签名 | 用途 |
|---|---|---|---|---|
| debug | `com.blens.debug` | 蓝牙透镜 调试 | 仓库 `app/keystore/debug.keystore`（固定） | 日常开发、CI 产物、内测 |
| release | `com.blens` | 蓝牙透镜 | CI secrets 中的正式 keystore（未配置则 unsigned） | 对外分发 |

要点：

1. **debug 包名带 `.debug` 后缀**，与手机里可能已存在的 `com.blens` 可以共存，互不覆盖。
2. **仓库内 debug keystore 是固定身份**：任何重新生成都会导致已装调试包无法更新。CI 用 `DEBUG_CERT_SHA256`
   钉住指纹（当前 `EBB13960…00958C34`），指纹不符直接构建失败。
3. **正式签名只走 CI secrets**，四个变量：
   - `BLENS_RELEASE_KEYSTORE_BASE64`：keystore 文件的 base64
   - `BLENS_RELEASE_STORE_PASSWORD`
   - `BLENS_RELEASE_KEY_ALIAS`
   - `BLENS_RELEASE_KEY_PASSWORD`
   - 可选 `BLENS_RELEASE_CERT_SHA256`：正式证书指纹，配置后 CI 会校验 release APK 的签名证书。
   未配置时 `assembleRelease` 产出 unsigned 包，且 Release 资产回退为调试包并在发布日志中标注。
4. 在手机上升级旧版（`com.blens`，旧钥匙签名）**只能**：卸载旧包 → 安装正式包；
   或直接安装调试包（`com.blens.debug`，不冲突）。

## 8. 待补的正式化事项

- **正式 keystore**：需要一次性生成并保存到 secrets（生成后必须长期保管，丢失则无法更新已发布用户）。
- **release 构建优化**：正式分发前再开启混淆/资源压缩，并做一次回归。
- **CI 版本自检**（可选）：用 `aapt2 dump badging` 校验 APK 的 `versionName/versionCode` 与 tag 一致。

