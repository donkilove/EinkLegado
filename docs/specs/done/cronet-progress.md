# Cronet 下载进度与开关生效（cronet-progress）

> 状态：done · 日期：2026-12-15（归档 2026-12-15）

## 目标

打开 Cronet 开关时下载 so 库给出**可感知的进度**（水平进度条 + 百分比），失败有反馈，并让开关切换**立即生效**（不用重启 app）。

用户 2026-12-14 反馈：「现在打开就是打开了，我觉得还是整个窗口弄个进度条比较好」。当前打开开关后静默下载 20 MB，无任何反馈，失败只写 `printOnDebug()`（仅 Debug 可见）。

4 条用户决策（2026-12-15 确认）：
1. 触发时机：**打开开关时弹窗 + 下载**；`App.onCreate` 的无条件预下载改为「只在开关打开且未安装时下」
2. UI 形式：**进度对话框**（文字 + 水平进度条 + 百分比，完成自动关闭）
3. 失败处理：**toast + 摘要**（设置项下方显示错误摘要，可再次点击重试）
4. 开关生效：**一并修** —— 切换后立即生效，不用重启

## 范围与非目标

### 范围内

**1. 进度回调（数据层）**

| 文件 | 改动 |
|---|---|
| `app/src/main/java/io/legado/app/lib/cronet/CronetLoader.kt` | `downloadFileIfNotExist` 改为可回调进度：读 `connection.contentLength`（`contentLengthLong`），每读写一块触发回调 `(downloaded, total)`。下载失败返回失败而非静默 |
| 新增 `CronetDownloadState` / `CronetDownloadProgress` | 承载「下载中 / 成功 / 失败（原因）」状态与进度数据，供 UI 与测试使用 |

**2. 进度对话框（UI 层）**

| 文件 | 改动 |
|---|---|
| 新增 `CronetDownloadDialog.kt`（`ui/widget/dialog/`） | 对话框：标题「Cronet 组件」+ 水平进度条 + 百分比文字；完成自动关闭；失败关闭并 toast |
| 新增布局 `dialog_cronet_download.xml` | 标题 + `ThemeProgressBar`（`?android:attr/progressBarStyleHorizontal`）+ 百分比 TextView |

**3. 开关联动（`OtherConfigFragment` / `App`）**

| 文件 | 改动 |
|---|---|
| `app/src/main/java/io/legado/app/ui/config/OtherConfigFragment.kt` | 给 `PreferKey.cronet` 开关挂监听：打开时 → 检查是否已安装 → 弹进度对话框下载；失败在设置项 summary 显示错误摘要 |
| `app/src/main/java/io/legado/app/App.kt` | `Cronet.preDownload()` 从无条件调用改为**只在 `AppConfig.isCronet` 为 true 且未安装时**调用；不再无条件下载 |
| `app/src/main/res/xml/pref_config_other.xml` | Cronet 开关项加 `android:summary`（初始/错误摘要由 Fragment 更新） |

**4. 开关立即生效**

| 文件 | 改动 |
|---|---|
| `app/src/main/java/io/legado/app/help/config/AppConfig.kt` | `isCronet` 由 `val`（只读一次）改为动态 getter（每次读 prefs） |
| `app/src/main/java/io/legado/app/help/http/HttpHelper.kt` | `okHttpClient` 是 `lazy` 单例，切换开关后不会映上 Cronet 拦截器 → 抽出可重建/可刷新入口（或把 Cronet 拦截器改为按开关动态判定） |

**5. 字符串**

新增 4 语言（`values` / `values-zh` / `values-zh-rTW` / `values-zh-rHK`）：对话框标题、下载中、下载完成、下载失败、失败摘要格式（如 `下载失败：%1$s`）、重试提示。

### 非目标

- 不改成系统 DownloadManager 或通知栏进度（用户选了对话框）
- 不改 Cronet 的版本/下载 URL/校验逻辑（MD5 校验、目录、拷贝流程保持）
- 不改 `Cronet.preDownload()` 之外的 Cronet 行为（拦截器、引擎初始化等）
- 不动 `pref_cronet_summary` 的既有文案

## 验收标准

- **AC-1**：打开 Cronet 开关（未安装时）→ 弹出进度对话框，显示水平进度条与百分比；下载完成自动关闭。
- **AC-2**：进度回调数值正确：`downloaded` 单调递增、`total` 为 `contentLength`（不可得时为 -1 走不确定进度），`progress = downloaded / total`。**这条要单测**。
- **AC-3**：下载失败（网络错误 / 磁盘错误）→ 对话框关闭 + toast 提示失败原因；设置项 summary 显示错误摘要；再次打开开关可重试。
- **AC-4**：已安装（so 存在且 MD5 通过）时打开开关 → 不重复下载、不弹对话框（或立即关闭），开关正常置为打开。
- **AC-5**：`App.onCreate` 不再无条件下载：`AppConfig.isCronet == false` 时**不发起下载**；为 true 且未安装时才下载。
- **AC-6**：切换 Cronet 开关后**无需重启 app 即生效**：关闭后请求不走 Cronet 拦截器；打开后（且 so 已安装）请求走 Cronet 拦截器。
- **AC-7**：全量单测通过（基线 369 + 新增用例）。
- **AC-8**：文档门禁通过。

## 验收标准 ↔ 测试用例映射

| 验收标准 | 测试用例 | 位置 |
|---|---|---|
| AC-2 进度计算 | `CronetDownloadProgressTest`（纯逻辑：total 可得/不可得、边界 0、超过 100% 钳制、除以 0 保护） | `app/src/test/java/io/legado/app/lib/cronet/CronetDownloadProgressTest.kt` |
| AC-5 启动不无条件下载 | 纯逻辑：`shouldPreDownload(isCronet, installed)` 判定表 | 同上 |
| AC-1、AC-3、AC-4、AC-6 | 真机/模拟器手动验证（对话框、toast、summary、开关立即生效） | `docs/evidence/cronet-progress.verify.md` |
| AC-7 | 全量测试输出 | `docs/evidence/cronet-progress-check.txt` |
| AC-8 | 文档门禁输出 | 同上 |

## 数据流与接口变化

**新增**（`lib/cronet/`）：

```kotlin
// 进度数据（纯数据，可测）
data class CronetDownloadProgress(
    val downloaded: Long,
    val total: Long,          // -1 表示未知
) {
    val percent: Int?         // total > 0 时 0..100，否则 null（不确定进度）
}

// 状态
sealed class CronetDownloadState {
    object Idle : ...
    data class Running(val progress: CronetDownloadProgress) : ...
    object Done : ...
    data class Failed(val reason: String) : ...
}
```

**改动**：

- `CronetLoader.downloadFileIfNotExist(url, destFile, onProgress: ((Long, Long) -> Unit)? = null): Boolean`
  —— 回调 `(downloaded, total)`；total 取 `connection.contentLengthLong`（未知为 -1）
- `CronetLoader.download(...)` 增加可选进度回调，内部转发；去重逻辑保留（`download` 标志）
- 新增 `CronetLoader` 的公开入口用于 UI 触发下载并观察状态（如 `object CronetDownloader` 或 `CronetLoader` 上增加 `Flow`/回调）
- `Cronet.preDownload()` 新增条件：`if (!AppConfig.isCronet) return`
- `AppConfig.isCronet`：`val` → `val ... get() = appCtx.getPrefBoolean(PreferKey.cronet)`
- `okHttpClient`：抽出「按开关构建拦截器」的判定（切换后重建或动态判定）

**不改公共契约**：无 DB schema 变化、无对外 API、无 CLI。

## 边界情况与失败处理

1. **`contentLength == -1`**（服务端未给长度）：进度条走不确定模式（只转圈 / 不显示百分比），完成前不报错。
2. **下载 0 字节 / total == 0**：不做除法，`percent = null`，走不确定进度。
3. **写入失败或 IO 异常**：删临时文件、返回失败、状态 `Failed(原因)`；UI toast + summary。
4. **磁盘空间不足**：`FileOutputStream` 抛异常 → 同上（捕获 `Throwable`）。
5. **重复触发**（用户在下载中再次点开关）：`download` 标志去重，复用正在进行的下载与同一个对话框，不叠加。
6. **MD5 校验失败**：删除临时文件、状态 `Failed("MD5 校验失败")`。
7. **下载中退出设置页 / 应用被杀**：对话框随 Fragment 销毁关闭；下载协程在 `Coroutine.async` 里继续或随进程结束，下次启动按 AC-5 复查状态（未装完则不再自动下载，等用户再开开关）。
8. **墨水屏残影**：进度更新做**节流**——仅在百分比变化 ≥ 5% 或距上次更新 ≥ 2 秒时刷新 UI（而不是每块都刷）。

## 测试方案

- 框架：JUnit4（仓库既有，见 `app/src/test/java/...`，无 Robolectric 依赖的纯逻辑测试）
- 运行：`.\gradlew.bat :app:testAppDebugUnitTest`（环境：`JAVA_HOME`=JDK 17，`GRADLE_USER_HOME`=D:\gradle-home）
- **TDD**：先写 `CronetDownloadProgressTest`（AC-2、AC-5 的纯逻辑：百分比/不确定进度/边界 `shouldPreDownload`），跑红 → 实现 → 跑绿。
- UI 与网络（AC-1、AC-3、AC-4、AC-6）无自动化测试，靠模拟器/真机手动验证并留截图。
- 结构校验：`git grep` 确认 `isCronet` 不再是 `val`、无遗留 `val`；文档门禁。

## 假设与风险

**假设**：
1. `connection.contentLengthLong` 在 storage.googleapis.com 可拿到（若拿不到走不确定进度，已定义边界）。
2. Cronet 开关的真实用户路径是「其它设置 → 网络 → Cronet 开关」。
3. so 库约 20 MB（用户反馈），下载耗时数秒到数十秒，值得有进度条。

**风险与降级**：

| 风险 | 说明 | 降级 |
|---|---|---|
| 改 `okHttpClient` 重建可能影响在途请求 | `okHttpClient` 是全局 lazy 单例，切换时重建会换实例 | 优先采用「拦截器内按 `AppConfig.isCronet` 动态判定」而不是重建实例；若必须重建，保留旧实例引用并让新请求走新实例 |
| 墨水屏进度刷新残影 | 每块刷新会累积残影 | 节流（≥5% 或 ≥2s），并在完成后立即最终刷新一次 |
| 进度回调在 IO 线程，刷新 UI 要到主线程 | 协程调度 | 回调里 `withContext(Main)` 或在 UI 侧用 `post`，对写入不影响 |
| `HttpURLConnection` 的 `contentLength` 可能为 -1 | 已定义不确定进度 | 不阻断下载，仅不显示百分比 |
| 删除 `App.onCreate` 无条件下载后，首次启用体验变化 | 原来提前下好了，现在要等用户开开关 | 用户已确认「打开开关时弹窗 + 下载」，属预期 |

**回滚方案**：本次改动集中在 `CronetLoader` / `OtherConfigFragment` / `App` / `AppConfig` / `HttpHelper` + 新增对话框与字符串。一次性提交，`git revert <commit>` 即可完整回滚。无数据库迁移、无不可逆数据操作。

## 变更记录

- 2026-12-15：初稿（M/L 档）。4 条用户决策见「目标」。

## 决策记录（完成后追加）

- 决策日期：2026-12-15
- 决策：4 条用户决策——①打开开关时弹窗+下载（App.onCreate 无条件预下载改为按开关条件）②进度对话框（水平进度条+百分比，完成自动关闭）③失败 toast+设置项摘要 ④开关切换立即生效（isCronet 改动态 getter + 拦截器内动态判定，不重建 okHttpClient）
- 理由：用户 2026-12-14 反馈「现在打开就是打开了，还是整个窗口弄个进度条比较好」；下载 20 MB 无任何反馈，失败只 printOnDebug()（仅 Debug 可见）。
- 被放弃的备选：①系统 DownloadManager / 通知栏进度（用户选对话框）②转圈等待框（用户选百分比进度条）③切换时重建 okHttpClient（影响在途请求；改拦截器内动态判定）
- 模拟器验证中修复的两个缺陷：
  1. **进度对话框 100% 不关闭**：openSubScreen 用 eplace + addToBackStack，根页 OtherConfigFragment 不销毁、监听器仍在监听 PreferKey.cronet → 两个实例各建一个对话框，根页实例 iew == null 使其 iew?.post 永不执行。修复：cronet 分支加 iew != null 判断 + onResult 改用 mainHandler.post。
  2. **既有缺陷：开启 Cronet 后请求崩溃**（NoClassDefFoundError: com.google.protobuf.GeneratedMessageLite，FATAL EXCEPTION: CronetInit）：Cronet 的 cronet_impl_native_java.jar 运行时需要 protobuf-javalite，93b2280b0 清理「零引用别名」时删掉了它（此前靠 firebase 传递依赖带入）。修复：libs.versions.toml 加回 protobufJavalite = "4.26.1" 与 protobuf-javalite，pp/build.gradle 加 implementation(libs.protobuf.javalite)。**此前 Cronet 一直不可用**，因旧 isCronet 是 val 要重启才生效。
- 未达成的 AC：无（AC-1/3/4/5/6 在模拟器 eink_test 上全部通过；真机未验证）
- 验证证据：docs/evidence/cronet-progress.verify.md + cronet-progress-check.txt + 4 张截图
