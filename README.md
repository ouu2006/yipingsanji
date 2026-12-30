# 一屏三记 · v0.1 雏形

**把花出去的，记清楚。**

一个从中文支付截图或一句话开始记账的本地小账本原型：先复核，再入账；账只留在手机上。

> 本项目以开源 Android 应用 **Bellnote 3.22.2**（MIT）为底座独立派生，用于探索“截图记账”这条路线。
> 状态：v0.1 雏形，调试包可安装；尚未做真机验证和正式签名。

![浏览器交互原型](docs/previews/preview-web.png)

## 现在能做什么

| 能力 | 当前做到什么程度 |
|---|---|
| 截图记账 | 系统照片选择器选一张支付截图 → ML Kit **离线中文 OCR** → 识别金额、商户、分类、时间 → 复核页确认后入账 |
| 样例图体验 | 不用准备图片，点“用样例图体验”读内置账单（一食堂二楼 ¥18.50） |
| 手动记一笔 | 写一句“午饭 18.5”也能记；认不出金额就留空让用户补，不卡流程 |
| 复核页 | 金额、商户、分类、备注都能改；原来识别出的文字留在页面下方方便对照 |
| 本地账本 | SQLite 存在手机本地；首页给本月合计、笔数、今日合计和最近明细 |
| 删除与撤销 | 删除先确认；删完 5 秒内底部有“撤销” |
| 重复拦截 | 同一张截图 + 同一个金额只记一次；改了金额就可以当新的一笔存 |
| 浏览器点一点 | `web/index.html` 是不用安装、不用联网的单文件交互原型 |

## 最快体验

### 1. 打开浏览器原型

直接双击 `web/index.html`（或者运行 `start web\index.html`）。它不依赖构建或服务器。

- 点橙色“截图记账” → “读取样例账单” → 看复核页 → “确认入账”。
- 也可以点“手动记一笔”，试“午饭 18.5”或“书店 42”。
- 重复点一次同样的样例图，能看到“已经记过”的提示。

浏览器版不跑真的 OCR，识别结果是演示数据；**真的 OCR 在 Android 工程里**。

| 首页 | 复核这一笔 | 截图记账抽屉 |
|---|---|---|
| ![首页](docs/previews/preview-mobile-home.png) | ![复核](docs/previews/preview-mobile-review.png) | ![抽屉](docs/previews/preview-mobile-sheet.png) |

### 2. 安装 Android 调试包

调试包位置（构建成功后生成）：

```
dist/yiping-sanji-v0.1.0-proto-debug.apk
```

手机打开“USB 调试”并连电脑后，可运行：

```powershell
adb install -r .\dist\yiping-sanji-v0.1.0-proto-debug.apk
```

也可以把 APK 直接传到手机上点安装（需允许“安装未知应用”）。

**当前没有连接过 Android 真机或模拟器**：包已经构建出来，但真机上的 OCR、相册选择、软键盘和不同品牌 ROM 的兼容性还没人工验证。详见[验证记录](#验证记录)。

## 主要文件

| 路径 | 作用 |
|---|---|
| `web/index.html` | 单文件可点原型：所有演示数据和交互都在这一页 |
| `app/src/main/java/com/bellnote/ledger/ExpenseParser.kt` | 识别规则：金额、商户、分类、时间、去重哈希（纯 Kotlin，有单测） |
| `app/src/main/java/com/bellnote/ledger/LedgerStore.kt` | SQLite 账本：新增、修改、删除、撤销、按月/今日统计 |
| `app/src/main/java/com/bellnote/ui/LedgerHomeActivity.kt` | 首页 / 全部明细 / 我的 |
| `app/src/main/java/com/bellnote/ui/ExpenseReviewActivity.kt` | 复核页：新增和修改共用 |
| `app/src/main/java/com/bellnote/ai/OfflineOcr.kt` | ML Kit 中文 OCR（模型随包，不联网） |
| `docs/原型说明.md` | 更完整的产品思路、交互决定、数据规则和下一步 |
| `docs/previews/` | 浏览器原型的预览图 |

## 验证记录

- **Android 单元测试**：`testDebugUnitTest --tests "com.bellnote.ledger.*"` 通过，共 13 条（`ExpenseParserTest` 10 条 + `LedgerMathTest` 3 条），0 失败。
- **调试包构建**：`assembleDebug` 成功，APK 31.22 MB（32,739,180 字节），SHA-256 `3e788e0c84ccbc9da6f7f2c782b4e8090cf3632fc07ed30002e6a15fdfff70fb`。
- **APK 结构检查**：包名 `com.yipingsanji.app`，版本名 `0.1.0-proto`，启动页 `com.bellnote.ui.LedgerHomeActivity`，minSdk 26 / targetSdk 34，原生库仅 `arm64-v8a`；已用 `apksigner` 验证 APK Signature Scheme v2 签名有效（Android Debug 调试证书）。
- **权限检查**：已从合并清单显式移除 `INTERNET` 与 `ACCESS_NETWORK_STATE`；最终只保留 AndroidX 自动生成的应用私有权限 `com.yipingsanji.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`，没有联网、相册、通知监听等权限。
- **浏览器原型**：Playwright + Edge 自动走通完整流程，console error 0。
  覆盖：空态 → 样例截图 → 复核 → 入账 → 重复拦截 → 改金额后入账 → 手动无金额提示 → “午饭 18.5”解析 → 删除撤销 → 明细/我的标签。
- **没有做到的验证**：没有 Android 真机/模拟器，因此没有真机 OCR 和安装后截图。上述浏览器预览图**不是** Android 运行截图。

## 当前边界

- 只做了 Android `minSdk 26`（Android 8.0）及以上的 **arm64-v8a** 竖屏手机；没有平板优化，32 位手机和 x86 模拟器装不上。
- 只面向中文支付截图；不同 App 的账单版式没有逐一定制。
- 不做自动记账（没有通知监听、悬浮窗、后台截图）、不做云同步/账号/多账本/预算/图表。
- 只有 debug 签名包，不能当正式产品对外发布。
- 仓库里保留了上游 Bellnote 的旧代码和资源以保留历史；当前 Manifest 只声明“一屏三记”的两个页面，没有申请网络、读取相册等权限（系统照片选择器不需要权限；依赖库合并带入的联网权限已显式移除）。
- 正式清理旧组件、独立签名、隐私政策、许可证合规复核属于 v0.2 之后的工作。
- 上游 Bellnote 的自动发版/依赖机器人工作流不适用于本仓库，已移除（它们需要原仓库的签名 Secrets）。

## 设计与规则（摘）

- **先复核，后入账**：OCR 和规则都可能错，复核页是唯一的写账入口。
- **金额按“分”存整数**：不用浮点数，避免 0.1 + 0.2 的问题。
- **去重**：`SHA-256(规范化 OCR 原文 + 金额分)` 建唯一索引；手动账不参与。
- **删除可反悔**：删除先确认，之后 5 秒内可撤销。
- 完整的解析优先级、字段规则、界面决定见 [`docs/原型说明.md`](docs/原型说明.md)。

## 来源与许可

- 上游 Bellnote 3.22.2，MIT License，`Copyright (c) 2026 Bellnote contributors`；原 `LICENSE` 保留在仓库根目录。
- 本仓库是对上游的独立派生实验，不向上游回写，也不代表上游作者立场。
- “一屏三记”的新增账本、OCR 抽取、复核页与浏览器原型为本次新增代码。
