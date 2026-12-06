# 清理阅读背景图的死代码残留（bg-dead-code-cleanup）

> 状态：done · 日期：2026-12-05

## 目标

墨水屏版固定日间白底黑字、夜间黑底白字两套纯色主题，图片背景的**入口与渲染路径已全部移除**，
但 `ReadBookConfig` 里仍留着一整套以「颜色 / assets 图片 / 其它图片」三态模型的字段与函数。
本次清理这些死代码，让配置模型与实际能力一致。

- G1：**删除零调用函数**，不留「看起来还能用」的假能力。
- G2：**消除永不进入的图片分支**，`bgType*` 在墨水屏恒为 0，`== 2` 的分支是死路。
- G3：**不改变任何可观测行为**：日间/夜间背景色、状态栏取色、导航栏取色、正文渲染全部保持现状。
- G4：**旧配置文件安全兼容**：读取带背景图字段的旧 `readConfig.json` 不崩、不残留脏值。

## 背景

### 已确认的事实（2026-12-05 实测）

| 层面 | 状态 | 证据 |
|---|---|---|
| 主题设置页背景图入口 | 已删除 | `pref_config_theme.xml` 头部注释：「背景图片…共 14 项…一并删除」 |
| 阅读样式对话框 | 无背景图选项 | `dialog_read_book_style.xml` 无背景相关控件 |
| 背景文字配置弹窗 | **不可达** | `BgTextConfigDialog` 唯一入口 `showBgTextConfig()` 零调用点 |
| 阅读页背景渲染 | 强制纯色 | `curBgDrawable()` 只返回纯色，注释「图片背景相关逻辑已移除」 |
| `setCurBg()` | 强制 `bgTypeEInk = 0` | 且该函数本身零调用点 |

### 真实调用链（决定哪些能删）

```text
ReadBookConfig.upBg(width, height)          ← 真实使用
  ├─ curBgDrawable()   墨水屏恒返回纯色 Drawable
  ├─ bgMeanColor = 该纯色的颜色              ← 状态栏/导航栏取色，必须保留
  └─ bg = drawable                            ← PageView 渲染用，必须保留
       └─ PageView.upBg()  LayerDrawable([bgMeanColor 色块, bg])
            └─ upBgAlpha()  bg.alpha = bgAlpha / 100f * 255
```

### 逐项判定

| 项 | 判定 | 依据 |
|---|---|---|
| `getAllPicBgStr()` | **删除** | 全仓库零调用（`git grep` 仅定义处） |
| `setCurBg(bgType, bg)` | **删除** | 全仓库零调用 |
| `getBgPath(bgIndex)` | **删除** | 仅被 `clearBgAndCache` 内部调用，而该 gather 结果只用于删图片，墨水屏永不写图片 |
| `clearBgAndCache` 的背景图 gather 段 | **删除该段** | 扫描 `externalFiles/bg/` 删未引用图片，墨水屏该目录永远为空 |
| `clearBgAndCache` 的 `readConfig` / `readConfig.zip` 清理 | **保留** | 这是真实缓存清理，与背景图无关 |
| `import()` 中 `bgType == 2` 等 6 个分支 | **改为清洗** | **修正**：该路径并非不可达——`OnLineImportViewModel:59` 会调用 `import()` 导入外部配置包，包内可带任意 `bgType`。删除图片**复制**逻辑，改为把背景字段清洗为中性值 |
| `import()` 中 `bgType == 0` 的 3 个 `toColorInt()` 自校验 | **删除** | 纯校验、无赋值副作用；清洗后 `bgType` 恒 0，校验无意义 |
| `initConfigs()` 读取磁盘配置 | **新增清洗** | 旧版自身写出的 `readConfig.json` 也带背景图字段，需在读取处统一清洗，不能只依赖 `import()` |
| `curBgType()` | **简化** | 仍被 `BaseReadBookActivity:187`、`ReadMenu:87` 读取，改成恒返回 0 并简化两个调用点 |
| `bgStr` / `bgStrNight` 字段 | **保留**（下次清理） | 本次只删死函数，字段保留作旧配置兼容锚点 |
| `bgType` / `bgTypeNight` / `bgTypeEInk` 字段 | **保留**（下次清理） | 同上 |
| `bgStrEInk` 字段 | **必须保留** | `curBgColorInt()` 的 `getOrDefault` 回落值 |
| `bgAlpha` / `bgMeanColor` / `bg` | **必须保留** | 参与渲染与取色 |

## 范围与非目标

### 范围内

1. `app/src/main/java/io/legado/app/help/config/ReadBookConfig.kt`
   - 删除 `getAllPicBgStr()`（L153-167）
   - 删除 `setCurBg()`（L599-617）
   - 删除 `getBgPath()`（L649-…）
   - `clearBgAndCache()` 删除背景图 gather 段，保留缓存清理段
   - 加载逻辑（L456-497）删除三分支的图片处理与颜色自校验
   - `curBgType()` 简化为恒返回 0
2. `app/src/main/java/io/legado/app/ui/book/read/BaseReadBookActivity.kt`
   - L187 `curBgType() == 0` 恒真，简化该条件
3. `app/src/main/java/io/legado/app/ui/book/read/ReadMenu.kt`
   - L87 同上
4. `app/src/main/java/io/legado/app/App.kt`
   - L127 `clearBgAndCache()` 调用保留（函数仍在，只删内部背景图段）
5. 读取旧配置时**主动清洗一次**：清空 `bgStr`/`bgStrNight`（置空串）、`bgType*` 置 0，
   然后写回 `readConfig.json`，避免脏值继续被同步到云端。
6. 新增 Robolectric 测试类，验证旧配置读取与清洗行为。

### 非目标

- **不删除 `Config` data class 的任何字段**。字段保留，避免旧配置文件读取与云端载荷的结构性断裂。
- 不删除 `clearBgAndCache()` 函数本身（缓存清理仍需要）。
- 不删除 `clearBgAndCache` 中对 `externalFiles/bg/` 目录的删除（保留幂等清理）。
- 不删除 `bgStrEInk`（回落值）、`bgAlpha`、`bgMeanColor`、`bg`（渲染用）。
- 不删除 `BgTextConfigDialog`（属另一议题：不可达 UI 清理，另行评估）。
- 不改动 `readConfig.json` 的整体结构与同步载荷格式版本号。
- 不改任何视觉呈现。

## 验收标准

- **AC-1**：`getAllPicBgStr`、`setCurBg`、`getBgPath` 三个符号在仓库中**零命中**（含测试）。
- **AC-2**：`ReadBookConfig.kt` 中不再存在 `bgType == 2` / `bgTypeNight == 2` / `bgTypeEInk == 2` 的
  **图片复制或图片路径拼接**分支（`FileUtils.getPath(appCtx.externalFiles, "bg", ...)` 零命中）。
  保留的 `bgType*` 引用仅限清洗逻辑与 `curBgType()`。
- **AC-2b**：`import()` 导入一个 `bgType: 2` + 图片路径的配置包时，
  不复制任何图片文件，且返回的 `Config` 中 `bgType*` 为 0、`bgStr`/`bgStrNight` 为空串。
- **AC-2c**：`initConfigs()` 读取磁盘上带背景图字段的 `readConfig.json` 后，
  内存中的 `Config` 已被清洗，且清洗结果写回文件。
- **AC-3**：`curBgType()` 恒返回 `0`，且 `BaseReadBookActivity:187` 与 `ReadMenu:87` 的
  条件在简化后**求值结果与简化前完全一致**。
- **AC-4**：日间与夜间背景色、状态栏取色、导航栏取色、正文渲染**行为不变**：
  `curBgStr()` 仍返回 `"#" + curBgColorInt().hexString`，`curBgColorInt()` 仍以
  `ThemeConfig.getDurConfig(appCtx).backgroundColor` 为主、`bgStrEInk` 为回落。
- **AC-5**：读取一份**带背景图字段的旧 `readConfig.json`**（`bgType: 2`、`bgStr` 为图片路径）
  不抛异常，得到的 `Config` 中 `bgType*` 为 `0`、`bgStr`/`bgStrNight` 被清洗为空串，
  且清洗结果被写回文件。
- **AC-6**：全量单元测试通过（现有 286 用例 0 失败 + 新增用例）。
- **AC-7**：`./gradlew.bat :app:assembleAppDebug` 构建成功。
- **AC-8**：`pwsh -NoProfile -File tools/check-docs.ps1` 退出码 0。

## 验收标准 ↔ 测试用例映射

| 验收标准 | 验证方式 | 位置 |
|---|---|---|
| AC-1 | `git grep -n "getAllPicBgStr\|setCurBg\|getBgPath"` 零命中 | 证据文本 |
| AC-2 | `git grep -n "bgType == 2\|bgTypeNight == 2\|bgTypeEInk == 2"` 仅剩清洗逻辑；`git grep -n '"bg",'` 零命中 | 证据文本 |
| AC-2b | `ReadBookConfigBgCleanupTest`：构造带图片字段的配置包 → `import()` → 断言字段被清洗、图片未复制 | `app/src/test/java/io/legado/app/help/config/` |
| AC-2c | `ReadBookConfigBgCleanupTest`：写入旧格式 `readConfig.json` → `initConfigs()` → 断言内存与文件均已清洗 | 同上 |
| AC-3、AC-4 | `ReadBookConfigBgCleanupTest`：`curBgType()` 恒 0、`curBgStr()` 与 `curBgColorInt()` 取值断言 | `app/src/test/java/io/legado/app/help/config/` |
| AC-5 | `ReadBookConfigBgCleanupTest`：写入旧格式 JSON → 读取 → 断言清洗结果与文件回写 | 同上 |
| AC-6 | `:app:testAppDebugUnitTest` | `docs/evidence/bg-dead-code-cleanup-check.txt` |
| AC-7 | `:app:assembleAppDebug` | 同上 |
| AC-8 | `tools/check-docs.ps1` | 同上 |

## 数据流与接口变化

- **同步载荷**：`config.json` 的 `readConfigJson` 是 `readConfig.json` 原文。清洗后字段值变化
  （`bgType*` 归 0、`bgStr*` 置空），会使 `contentHash()` 变化一次，触发**一次**上传。
  这是预期行为，不是冲突。
- **文件格式**：`readConfig.json` 结构不变，仅字段值被规范化。
- **对外 API**：删除的三个函数均为 `ReadBookConfig` 内部成员，无外部调用点。

## 边界情况与失败处理

| 边界 | 处理 |
|---|---|
| `readConfig.json` 不存在 | 保持现状直接返回，不写文件 |
| 旧配置解析失败 | 沿用现有 `runCatching` + `printOnDebug`，不清洗、不覆盖 |
| `bgStr` 已是空串 | 清洗幂等，不重复写盘 |
| 清洗后写盘失败 | 吞异常并记录，不影响阅读主流程（与现有 `save()` 一致） |
| 云端已有旧配置、本机清洗后 | 下一轮同步以本机为准上传一次；云端被覆盖为清洗后的版本 |

### 回滚方案

纯代码改动，无数据库 schema 变更、无数据迁移。`git revert` 即可回滚；
`readConfig.json` 的字段值变化不影响旧版读取（GSON 缺字段用默认值）。

## 测试方案

沿用仓库既有设施，不引入新框架：

- **Robolectric**（已有 4.14.1 依赖）：`ReadBookConfigBgCleanupTest`，`@Config(sdk = [33], application = TestApplication::class)`，
  参照 `SyncV6DaoTest` 的写法，用临时目录构造 `readConfig.json`。
- 运行命令：`.\gradlew.bat :app:testAppDebugUnitTest --console=plain`
- 构建：`.\gradlew.bat :app:assembleAppDebug`
- 门禁：`pwsh -NoProfile -File tools/check-docs.ps1`

**TDD 说明**：本次改动**改变可测逻辑**（`curBgType()` 返回值语义、旧配置清洗行为），
按判据必须 TDD。先写 `ReadBookConfigBgCleanupTest` 并确认其**真失败**，再改实现。

## 假设与风险

### 假设

- A1：`bgType*` 在墨水屏模式下恒为 0（已由 `setCurBg()` 强制 + 无 UI 可改双重保证）。
- A2：`externalFiles/bg/` 目录在墨水屏版永远为空（无写入路径）。

### 风险

- **R1（中）`curBgType()` 简化引入语义偏差**：若 `BaseReadBookActivity:187` 或 `ReadMenu:87`
  的条件还有其它依赖，简化后可能与原逻辑不等价。缓解：AC-3 要求逐条对比求值结果，
  且新增断言钉住 `curBgType()` 恒 0。
- **R2（中）清洗触发一次云端上传**：`contentHash()` 变化会让 `config.json` 上传一次。
  属预期，但若用户恰在此刻离线，会推迟到下次同步。缓解：无副作用，仅延迟。
- **R3（低）删除图片分支后旧图片文件残留**：用户升级前若有 `externalFiles/bg/` 下的图片，
  不会再被清理。缓解：保留 `clearBgAndCache` 中对 `/bg/` 目录的删除逻辑。
- **R4（低）`bgStrEInk` 回落值被误删**：会退化为纯白底。缓解：AC-4 显式断言。

## 变更记录

| 时间 | 变化点 | 重新确认结果 |
|---|---|---|
| 2026-12-05 | 初稿 | 用户确认：只删死函数 + 图片分支、字段保留；旧配置读取时主动清洗一次 |

## 决策记录

- 决策日期：2026-12-06
- 决策：只删除死函数与图片分支，`Config` 的 5 个背景字段保留；旧配置读取时主动清洗一次并写回。
- 理由：字段保留可保证旧 `readConfig.json` 与云端 `config.json` 载荷的结构兼容；真正有害的是
  陈旧的图片路径被当作真实配置长期同步，清洗值即可消除，无需破坏结构。
- 被放弃的备选：
  - 连 data class 字段一并删除——需同时评估备份恢复路径与旧版 App 回读，改动面远超收益；
  - 只删代码不做清洗——旧图片路径仍会随 `config.json` 同步到云端并被其它设备读入。
- 未达成的 AC：无。AC-1~AC-8 全部实测通过。
- 附带修复：`DefaultData` 用 `File.separator` 拼 assets 路径（8 处），在 Windows JVM 下
  导致 `AssetManager` 打不开文件。这正是此前 286 个用例无一触碰 `ReadBookConfig` 的根因。
- 遗留：`curBgType()` 在化简两个调用点后已零调用，成为新的死代码（本次按规格保留作语义
  锚点）；`BgTextConfigDialog` 仍不可达；未做真机观感验证。