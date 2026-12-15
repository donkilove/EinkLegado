# Cronet 下载进度与开关生效验证证据（cronet-progress）

> 生成：2026-12-15 · 规格：docs/specs/done/cronet-progress.md · 状态：完成
> 原始输出：`cronet-progress-check.txt`
> 截图：`cronet-progress-1-dialog.png`、`cronet-progress-2-done.png`、`cronet-progress-3-failed.png`、`cronet-progress-4-failed-reason.png`

## AC ↔ 验证映射

| 验收标准 | 做法 | 结果 |
|---|---|---|
| AC-1 打开开关弹进度对话框，完成自动关闭 | 模拟器实机：开开关→对话框 0%→100%→自动关闭，摘要变「已安装」 | ✅ 通过 |
| AC-2 进度计算正确 | `CronetDownloadProgressTest` 16 用例 | ✅ 通过 |
| AC-3 失败 toast + 摘要 | 关网络后开开关→摘要显示真实原因 | ✅ 通过 |
| AC-4 已安装不重复下载 | 已安装时开开关→无弹窗、不下载 | ✅ 通过 |
| AC-5 启动不无条件下载 | 开关关→「跳过预下载」；开关开且未装→启动自动下载 | ✅ 通过 |
| AC-6 开关切换无需重启即生效 | 开开关后不重启，点刷新→日志出现 `Cronet version: 128.0.6613.40` | ✅ 通过 |
| AC-7 全量单测通过 | `:app:testAppDebugUnitTest` | ✅ 385 用例 0 失败（基线 369 + 新增 16） |
| AC-8 文档门禁通过 | `check-docs.ps1` | ✅（见文末） |

## TDD：Red → Green

**Red**（先写 `CronetDownloadProgressTest`，未实现）：

```
e: .../CronetDownloadProgressTest.kt:22:17 Unresolved reference 'CronetDownloadProgress'.
e: .../CronetDownloadProgressTest.kt:60:20 Unresolved reference 'CronetDownloadPolicy'.
```

**Green**：实现 `CronetDownloadProgress.kt` 后 16 用例 0 失败。

## 模拟器验证过程中的两个缺陷（均已修复）

### 缺陷 1：进度对话框到 100% 不关闭

**现象**：第一次验证时对话框停在 100%，摘要已变「已安装」，但对话框不消失。

**根因**：`OtherConfigFragment.openSubScreen` 用 `replace + addToBackStack`，根页 Fragment 不销毁、其 `OnSharedPreferenceChangeListener` 仍在监听。根页与子页**两个实例**都收到 `PreferKey.cronet` 变更、各建一个对话框；下载完成后子页的 observer 走 `view?.post` 关掉自己的，而根页实例 `view == null` → `view?.post` 永不执行 → 第二个对话框卡住。

**修复**：
- `onSharedPreferenceChanged` 的 cronet 分支加 `view != null` 判断（只有当前可见那页处理）
- `onResult` 改用 `mainHandler.post` 而非 `view?.post`（关闭对话框与 view 解耦）

### 缺陷 2（既有）：开启 Cronet 后请求崩溃 `NoClassDefFoundError: com.google.protobuf.GeneratedMessageLite`

**现象**：开 Cronet 开关后发请求，抛 `FATAL EXCEPTION: CronetInit` 崩溃，堆栈指向 `CronetHelperKt.cronetEngine_delegate` → `CronetUrlRequestContext.<init>`。

**根因**：Cronet 的 `cronet_impl_native_java.jar` 运行时需要 `com.google.protobuf.*`（javalite）。`93b2280b0` 清理死条目时把 `libs.versions.toml` 的 `protobuf-javalite` 与 `protobufJavalite` 当「零引用别名」删除（此前靠 firebase 传递依赖带入）。firebase 移除后 protobuf 也随之消失，而 Cronet 路径因开关旧实现是 `val`（要重启才生效）一直没人走到。

**修复**：`libs.versions.toml` 加回 `protobufJavalite = "4.26.1"` 与 `protobuf-javalite` 别名，`app/build.gradle` 加 `implementation(libs.protobuf.javalite)`。修复后日志出现 `cr_CronetLibraryLoader: Cronet version: 128.0.6613.40, arch: x86_64`，无崩溃。

## 模拟器验证记录

设备：AVD `eink_test`（1080x2340，x86_64）。APK：`:app:assembleAppDebug` 构建（3.26.121523）。

1. **AC-5（关开关不下载）**：开关 `false`、无 so → 启动 → 日志 `Cronet 开关未打开，跳过预下载`，`app_cronet` 空。
2. **AC-1（进度对话框）**：网络开、无 so → 开开关 → 对话框「正在下载 Cronet 组件…」0% → 100% → **自动关闭** → 摘要「已安装」、so 6.2 MB 落盘。
3. **AC-4（已安装不重复下载）**：so 已装 → 开开关 → 无弹窗、无下载，摘要「已安装」，开关 `true`。
4. **AC-6（立即生效）**：开开关（so 已装）→ **不重启** → 打开书并点「刷新」→ 日志 `CronetLoader: load from:...libcronet.128.0.6613.40.so`、`cr_CronetLibraryLoader: Cronet version: 128.0.6613.40, arch: x86_64`，无崩溃。
5. **AC-3（失败反馈）**：关网络（`ping` 报 Network unreachable）→ 未安装开开关 → 摘要显示 `下载失败：Unable to resolve host "storage.googleapis.com": No address associated with hostname`（真实原因）。
6. **AC-5（开开关自动下载）**：开关 `true` 且无 so → 重启 → 日志 `download success`、so 已安装。

## 实现清单

| 文件 | 改动 |
|---|---|
| 新增 `lib/cronet/CronetDownloadProgress.kt` | `CronetDownloadProgress`（percent）、`CronetDownloadPolicy`（shouldPreDownload / shouldRefreshProgress / 阈值常量） |
| 新增 `ui/widget/dialog/CronetDownloadDialog.kt` | 进度对话框：水平进度条 + 百分比，刷新经 `shouldRefreshProgress` 节流 |
| 新增 `res/layout/dialog_cronet_download.xml` | 标题 + 消息 + `ThemeProgressBar`（水平）+ 百分比 |
| 改 `CronetLoader.kt` | `downloadFileIfNotExist` 返回值改为 `String?`（null 成功 / 错误原因）；加 `onProgress(downloaded, total)`；`contentLengthLongCompat()`；`DownloadObserver`、`addObserver/removeObserver/startDownload/cronetSummary`；`preDownload()` 按 `AppConfig.isCronet` 提前返回；`runDownload` 通报结果 |
| 改 `OtherConfigFragment.kt` | cronet 开关监听（`view != null` 才处理）；弹对话框；`onResult` 转 `mainHandler` 更新 summary+toast；`onDestroy` 注销；`cronetSummary()` 初始化 |
| 改 `AppConfig.kt` | `isCronet` 改为动态 getter（不再是初始化时读一次的 val） |
| 改 `HttpHelper.kt` | Cronet 拦截器无条件加入 client，由拦截器内部动态判定 |
| 改 `CronetInterceptor.kt` | 头部 `if (!AppConfig.isCronet) return chain.proceed(...)` |
| 改 `libs.versions.toml` + `app/build.gradle` | 加回 `protobuf-javalite` 依赖（Cronet 运行时需要） |
| 改 4 个语言包 | 新增 8 条字符串：`cronet_download_title/preparing/in_progress/percent/done/failed/failed_unknown`、`cronet_installed` |

## 未达成 / 主动放弃

无。（原「AC-1/3/4/6 待设备验证」已在模拟器上完成。）

## 残余风险与后续

- 真机（墨水屏 PKT110）未验证，仅在模拟器完成。墨水屏残影的最终观感需真机确认（已做节流：百分比变化 ≥5% 或 ≥2s，100% 立刻刷新）。
- `preDownload()` 现在只在开关打开时下载；`cronetEngine` 的 `by lazy` 初始化里也调一次 `preDownload()`，但因内部有开关判断不会真的下载。
- `startDownload` 与 `preDownload` 共用 `download` 去重标志，重复开开关不叠加下载。
