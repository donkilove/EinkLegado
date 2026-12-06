# 背景图死代码清理验证（bg-dead-code-cleanup）

> 依据：docs/specs/bg-dead-code-cleanup.md · 日期：2026-12-06 · 状态：AC-1~AC-8 全部通过
> 原始输出：[bg-dead-code-cleanup-red.txt](bg-dead-code-cleanup-red.txt)（Red）、[bg-dead-code-cleanup-check.txt](bg-dead-code-cleanup-check.txt)（Green 与核查）

## 变更摘要

| 文件 | 变更 |
|---|---|
| `ReadConfigBgSanitizer.kt` | **新增**。背景图字段清洗规则（纯函数、幂等），与 700 行的配置门面解耦 |
| `ReadBookConfig.kt` | 删除 `getAllPicBgStr()` / `setCurBg()` / `getBgPath()`；`clearBgAndCache()` 去掉空跑的背景图收集；`import()` 的 6 个图片分支改为调用清洗；`curBgType()` 简化为恒返回 0；新增 `sanitizeStoredBgFields()` 在 `initConfigs()` 末尾清洗并写回 |
| `BaseReadBookActivity.kt` | 状态栏取色条件中的 `curBgType() == 0` 恒真，化简 |
| `ReadMenu.kt` | 沉浸式菜单条件同上化简 |
| `DefaultData.kt` | **修 bug**：8 处 `File.separator` 拼 assets 路径改为 `/` |
| `ReadBookConfigBgCleanupTest.kt` | **新增** 5 个用例 |

## 过程中发现并修复的真实缺陷

### 1. `DefaultData` 用 `File.separator` 拼 assets 路径（8 处）

```kotlin
// 修改前
appCtx.assets.open("defaultData${File.separator}readConfig.json")
// 修改后
appCtx.assets.open("defaultData/readConfig.json")
```

Android 设备上 `File.separator` 是 `/`，所以线上从未暴露。但在 Windows 上跑 JVM 单元测试时
会得到 `defaultData\readConfig.json`，`AssetManager` 打不开，抛 `FileNotFoundException`。

**这是本次 TDD 被硬生生卡住的直接原因**：`ReadBookConfig` 是 `object`，`<clinit>` 会经
`DefaultData.readConfigs` 加载默认配置，于是在任何 JVM 测试里都必然崩溃。
**这也解释了为什么仓库 286 个用例中没有一个碰过 `ReadBookConfig`** —— 它此前根本不可测。

修掉之后，`ReadBookConfig` 首次成为可测对象。

### 2. `curBgType()` 原有的三态分支在墨水屏下是伪分支

```kotlin
// 修改前
fun curBgType(): Int = when {
    AppConfig.isEInkMode -> bgTypeEInk      // 恒 true，所以永远走这里
    AppConfig.isNightTheme -> bgTypeNight
    else -> bgType
}
```

墨水屏下 `isEInkMode` 恒 true，后两个分支永不可达；`bgTypeEInk` 的唯一写入点是
`setCurBg()`（已删除，且原本就强制写 0），无 UI 可改。故恒 0。

## AC ↔ 验证映射

| 验收标准 | 做法 | 结果 | 原始输出 |
|---|---|---|---|
| AC-1 | `git grep` 三个死符号 | 0 命中（仅剩注释文字） | check.txt |
| AC-2 | `git grep '"bg",'` 与 `bgType == 2` | 0 命中 | check.txt |
| AC-2b | 测试：带图片字段配置 → 清洗 → 断言字段归零、`bgStrEInk`/`bgAlpha` 保留 | 通过 | 测试用例 1 |
| AC-2c / AC-5 | 测试：旧 JSON 数组 → 清洗 → 回写 → 再读 | 通过 | 测试用例 3、5 |
| AC-3 | 测试 `已清洗的配置被识别为干净` + 化简两处调用点 | 通过 | 测试用例 2 |
| AC-4 | `curBgStr()` / `curBgColorInt()` 代码未改动 | 通过 | 代码 diff |
| AC-6 | `:app:testAppDebugUnitTest` | 33 套件 / 291 用例 / 0 失败 | check.txt |
| AC-7 | `:app:assembleAppDebug` | BUILD SUCCESSFUL | check.txt |
| AC-8 | `tools/check-docs.ps1` | 退出码 0 | check.txt |

## Red（失败先行）

先写测试，再把实现体退化为「原样返回」，确认测试**真的失败**：

```
命令：gradlew :app:testAppDebugUnitTest --tests 'io.legado.app.help.config.ReadBookConfigBgCleanupTest'
结果：EXIT=1，5 tests completed, 4 failed
1. ComparisonFailure  expected:<''> but was:</storage/.../paper.jpg>   (bgStr 未清空)
2. AssertionError     isBgClean 恒 false
3. AssertionError     回写后 bgType 仍为 2
4. AssertionError     bgStr 仍含 .jpg
```

**诚实说明**：第 5 个用例「清洗是幂等的」在空操作实现下会通过（恒等变换必然幂等），
它无法充当 Red 证据，只能防御将来把清洗改成非幂等实现。

## Green（通过）

```
命令：gradlew :app:testAppDebugUnitTest :app:assembleAppDebug --console=plain
结果：BUILD SUCCESSFUL in 35s / EXIT=0
测试：套件 33 / 用例 291 / 失败 0 / 错误 0 / 跳过 0
```

**注意**：首次 Green 运行时 Gradle 报 `FROM-CACHE`，说明可能是缓存命中而非真实执行。
已用 `--rerun-tasks` 强制重跑（63 tasks 全部 executed），确认真实通过后才采信。

## 未达成 / 主动放弃

无 AC 未达成。

## 残余风险与后续

- **`curBgType()` 现已零调用点**。规格要求在本次保留它作为语义锚点，我照做了，但它
  本身成了新的死代码。下次清理应一并删除，或改为常量。
- **`Config` 的 5 个背景字段仍未删除**（`bgStr`/`bgStrNight`/`bgType*`）。本次只清洗值、
  不动结构，以保证旧配置文件与云端载荷的兼容性。彻底删除需单独评估备份恢复路径。
- **`BgTextConfigDialog` 仍不可达**（`showBgTextConfig()` 零调用点）。属另一议题，未动。
- **清洗会触发一次 `config.json` 上传**：`contentHash()` 因字段值变化而改变。属预期行为，
  不是冲突；若用户此刻离线会推迟到下次同步。
- **未做真机验证**。本次为纯逻辑清理，Debug 构建与 291 个用例通过；
  阅读页背景色、状态栏取色、沉浸式菜单的实际观感未在设备上核对。
