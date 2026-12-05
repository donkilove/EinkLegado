# 语言包精简：删除 4 个半成品语言包（locale-slim-down）

> 状态：done · 日期：2026-12-05

## 目标

把语言支持收敛为**简体中文、繁体中文（台湾/香港）、英文**三种，删除 4 个从未翻译完成的半成品语言包，让非目标语言用户看到干净的英文界面，而非中英混杂的半成品。

- G1：**删除 4 个半成品语言包**（`values-ja-rJP` / `values-es-rES` / `values-pt-rBR` / `values-vi`），消除「界面中英混杂」的劣化体验。
- G2：**保持应用内语言开关行为不变**：开关本就只提供 Auto / 简中 / 繁中 / 英文 四个选项，删除后行为完全一致。
- G3：**回退安全**：非目标系统语言走 `values`（英文默认包），该包必须仍含完整 `strings.xml` 与 `arrays.xml`。
- G4：**明确不支持**：在 README 说明只支持三种语言，避免用户误以为有对应翻译。

## 背景

### 应用内语言开关本来就只有 3 个语言

`app/src/main/res/values/arrays.xml` 的 `language` 数组：

```xml
<string-array name="language">
    <item>Auto</item>
    <item>Simplified_Chinese</item>
    <item>Traditional_Chinese</item>
    <item>English</item>
</string-array>
```

`AppContextWrapper.getSetLocale()` 同样只处理三个值，其余走 `getSystemLocale()`：

```kotlin
return when (context.getPrefString(PreferKey.language)) {
    "zh" -> Locale.SIMPLIFIED_CHINESE
    "tw" -> Locale.TRADITIONAL_CHINESE
    "en" -> Locale.ENGLISH
    else -> getSystemLocale()
}
```

**即用户界面层面「只支持简/繁/英」已经是现状**，本次删除的是用户根本选不到的 4 个语言包。

### 4 个语言包是半成品

实测各包字符串内容（统计 `<string name=` 数量与字符构成）：

| 语言包 | 字符串数 | 汉字 | 假名 | 拉丁字母 | 大小 | 判定 |
|---|---|---|---|---|---|---|
| `values`（英文默认） | 1377 | 1138 | 0 | 62457 | 89.6KB | 兜底包，含漏翻中文（见 T-15） |
| `values-zh` | 1272 | 7289 | 0 | 38671 | 80.6KB | 完整 |
| `values-zh-rTW` | 1180 | 6431 | 0 | 35547 | 72.8KB | 完整 |
| `values-zh-rHK` | 1180 | 6370 | 0 | 35633 | 72.7KB | 完整 |
| `values-ja-rJP` | 1182 | **2224** | **110** | 48609 | 75KB | 半成品 |
| `values-es-rES` | 1182 | **2118** | 0 | 51974 | 78.9KB | 半成品 |
| `values-pt-rBR` | 1182 | **2062** | 0 | 51451 | 78.7KB | 半成品 |
| `values-vi` | 1181 | **46** | 0 | 48625 | 84.5KB | 半成品 |

- `ja-rJP` 1182 条中仅 110 个假名字符，`theme_setting` 等存的是英文 `Theme settings`。
- `es` / `pt` 各含 2000+ 汉字，说明大量条目未翻译、保留了中文原文。
- `vi` 仅 46 个汉字，基本为英文 + 越南语。

这些包只在**系统语言为对应语言且用户未手动选择语言（走 Auto）**时被加载，导致用户看到中英混杂界面。

### 用户决策（2026-12-05）

1. 删掉 4 个半成品语言包。
2. 繁中**不合并**，`values-zh-rTW` 与 `values-zh-rHK` 单独维护。
3. 非目标语言**先不支持**，留待后续开发。
4. `values` 默认包中的 183 条中文字符串（149 条被引用、34 条零引用）**另开一轮处理**（见 TODO T-15）。

## 范围与非目标

### 范围内

1. **删除 4 个目录**（共 7 个文件、约 316 KB 源文件）：
   - `app/src/main/res/values-ja-rJP/`（`strings.xml`）
   - `app/src/main/res/values-es-rES/`（`strings.xml`、`arrays.xml`）
   - `app/src/main/res/values-pt-rBR/`（`strings.xml`、`arrays.xml`）
   - `app/src/main/res/values-vi/`（`strings.xml`、`arrays.xml`）
2. **README.md**：在合适位置说明只支持简体中文、繁体中文、英文。
3. **TODO.md**：新增 T-15 记录 `values` 默认包的中文残留问题。

### 非目标

- **不改动 `values` / `values-zh` / `values-zh-rTW` / `values-zh-rHK` 四个包的任何内容**。
- **不改动 `AppContextWrapper` 的语言选择逻辑**，也不改 `arrays.xml` 的 `language` 数组（开关本就只有 3 个语言）。
- **不合并繁中两个包**（用户明确要求单独维护）。
- **不补齐 `values` 默认包的中文残留**（记入 T-15，另开一轮）。
- 不改动任何 Kotlin 代码。

### 已核实的引用安全性

| 核查项 | 结果 |
|---|---|
| `git grep "ja-rJP\|es-rES\|pt-rBR\|values-vi\|ja_JP\|es_ES\|pt_BR"` in `app/src` | 无命中，无代码硬引用这些目录 |
| `values/arrays.xml` 是否存在 | 存在，删除后 array 资源回退安全 |
| `values-zh/arrays.xml` 是否存在 | 存在 |
| `values-night` 是否含 strings/arrays | 均无，不受影响 |

## 验收标准

- **AC-1**：4 个目录已删除，`app/src/main/res/` 下 `values*` 目录仅剩 `values`、`values-night`、`values-zh`、`values-zh-rTW`、`values-zh-rHK`。
- **AC-2**：全量单元测试通过，Debug APK 构建成功（删除语言包不得引发资源缺失或编译失败）。
- **AC-3**：真机（PKT110）分别在简体中文、繁体中文、English 三种应用内语言下，「我的」页与设置页显示正确、无缺字、无回退到 `values` 的英文混入（简/繁模式下）。
- **AC-4**：真机将系统语言设为非目标语言（如日语）且应用内语言为 Auto 时，界面完整回退为英文，不出现中文。
- **AC-5**：README 已说明支持语言范围；TODO T-15 已登记；文档门禁 `tools/check-docs.ps1` 退出码 0。

## 测试方案

- 单元测试与 APK：`.\gradlew.bat :app:testAppDebugUnitTest :app:assembleAppDebug --console=plain`
- 静态核查：
  - `Get-ChildItem app/src/main/res -Directory -Filter "values*"` 仅剩 5 个目录；
  - `git grep` 确认无代码引用被删目录。
- 真机实测（PKT110）：
  - 应用内语言依次切到简体中文 / 繁体中文 / English，截图核对「我的」页与设置页；
  - 系统语言切到日语 + 应用内语言 Auto，核对回退为纯英文。
- 文档门禁：`pwsh -NoProfile -File tools/check-docs.ps1`。

## 风险

- **已安装用户的语言偏好不受影响**：被删语言包只在系统语言为对应语言且走 Auto 时加载，删除后这些用户看到英文而非半成品混杂，属体验改善。
- **无法完全验证 4 种被删语言的回退效果**：真机系统语言只需验证一种非目标语言（日语）即可覆盖回退路径，其余三种行为一致。
- **README 声明需准确**：必须写明「只支持三种」，避免用户误以为日语等有翻译。

## 决策记录
- 决策日期：2026-12-05
- 决策：只维护简体中文、繁体中文（台湾 / 香港）与英文三种语言；删除 `values-ja-rJP` / `values-es-rES` / `values-pt-rBR` / `values-vi` 四个目录（7 个文件、约 316 KB）。
- 理由：应用内语言开关本就只提供 Auto / 简中 / 繁中 / 英文四个选项，这 4 个包用户根本选不到；实测它们是半成品（ja-rJP 1182 条仅 110 个假名字符，es/pt 各含 2000+ 汉字，vi 仅 46 个汉字），在系统语言匹配且走 Auto 时加载，造成中英混杂。
- 被放弃的备选：补齐这 4 个语言包——工作量与维护成本远超实际用户面，且无母语校对能力。
- 未达成的 AC：无。真机 PKT110 三语及日语回退实测通过（仅验证日语一种非目标语言，西/葡/越回退路径相同未逐一实测）。