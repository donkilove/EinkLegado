# 正式版发布：v3.26.120916 之后的 16 个提交（release-v3.26.1216）

> 状态：done · 日期：2026-12-16（归档 2026-12-16）

## 目标

把 `v3.26.120916` 之后未发布的 16 个提交整理为一次正式发布，产出可签名安装的
Release APK、更新发布物料与规格归档，并推送 tag 与 GitHub Release。

- G1：**发布内容准确**：应用内更新日志 `updateLog.md` 覆盖本轮全部用户可见变更（含破坏性变更）。
- G2：**发布物料一致**：`docs/specs/` 下唯一未归档的 `feature-trim.md` 归档进 `done/`，索引一致。
- G3：**产物可验证**：Release APK 包名、`versionCode` 单调递增、签名证书与历史版本一致。
- G4：**元数据可回溯**：annotated tag 与 GitHub Release 指向同一提交，Release 说明与 updateLog 同源。

## 背景

### 待发布的提交（`v3.26.120916..HEAD`，共 16 个）

| 提交 | 用户可见变更 | 是否写入更新日志 |
|---|---|---|
| `99ac2d6fc` | 翻页栏不再显示「上一页/下一页」按钮；换源弹窗与阅读设置弹窗补滑动手势 | 是 |
| `2c13b5395` | 清理朗读高亮孤儿渲染链（纯内部死代码） | 否 |
| `21e126750` | Cronet 开关打开时弹出下载进度对话框；开关切换立即生效（无需重启）；修复开启后闪退 | 是 |
| `c20038742` | 移除 `ruleReview` 段评死链与书源表该列（数据库升至 v92） | 是（简） |
| `e54dca62d` / `fe6088f86` / `ea977308f` / `933aae8de` | 文档与证据（T-16/T-19 登记与闭环） | 否 |
| `e1cb719f1` | 彻底移除音频/视频书籍类型、分组与相关入口 | 是 |
| `f1c6d7383` | **彻底移除朗读与在线 TTS**（含 `httpTTS` 数据表与同步域字段，**BREAKING CHANGE**） | 是（重点） |
| `c2ab5d707` | 移除书源调试与订阅源调试 | 是 |
| `127698b06` | 注释（`setLocale` 首启日志说明） | 否 |
| `3e1d81ddc` | 隐私协议删除已移除的 Firebase 与整包备份表述 | 是 |
| `93b2280b0` | 清理 `LocalConfig` 与版本目录死条目（纯内部） | 否 |
| `918d5d546` | 清理死依赖、死资源与死代码（安装包体积减少约 1.4 MB） | 是（简） |
| `f3f0fb65c` | 发布签名固定使用版本库内 keystore（构建配置，无对外契约变化） | 否 |

### 现状核实（2026-12-16）

| 项 | 实测结果 |
|---|---|
| 分支 / 工作区 | `main`，干净，无未提交改动；本地与 `origin/main` 一致（`99ac2d6fc`） |
| 上一版 tag | `v3.26.120916`（annotated，指向 `6a1954f98`） |
| 上一版 APK | 包名 `io.legado.app.release`、`versionCode 17390`、`versionName 3.26.120916` |
| 版本号机制 | `versionName = "3." + yy.MMddHH`（GMT+8），`versionCode = 10000 + git 提交数`（当前 7406 → 17406；**发布提交后会 +1**） |
| 签名 | `app/build.gradle` 已固定读 `.github/workflows/legado.jks`（`f3f0fb65c`），**无需临时写 `gradle.properties`**；证书 SHA-256 `93A28468B0F69E8D14C8A99AB45841CEF902BBBA3761BBFEE02E67CBA801563E` |
| `gh` | 已登录 `donkilove`（2.100.0），可读上次 Release（资产 `legado_app_3.26.120916.apk`） |
| `updateLog.md` | 最新一节仍是「2026/12 — 阅读时长修复、关于页翻页与 Web 服务移除」，本轮 16 个提交**零记录** |
| `docs/specs/` | 仅剩 `feature-trim.md`（draft，未归档）；`done/README.md` 最大编号 **32** |
| CI | 上次发布已确认 CI 发布链路对当前仓库失效，**继续本地构建** |

## 范围与非目标

### 范围内

1. `app/src/main/assets/updateLog.md`：新增本轮发布一节（覆盖上表全部「是」项）。
2. `docs/specs/feature-trim.md` → 迁入 `docs/specs/done/feature-trim.md`，状态改 done，追加决策记录。
3. `docs/specs/README.md`（移出）与 `docs/specs/done/README.md`（追加编号 **33**）。
4. 本规格自身：完成后迁入 `done/`，编号 **34**。
5. `docs/evidence/`：新增 `release-v3.26.1216-check.txt`、`release-v3.26.1216-apk.txt`、
   `release-v3.26.1216-release.txt`，并登记 `docs/evidence/README.md`。
6. 签名构建 `:app:assembleAppRelease`，产物归集并核验。
7. annotated tag + `git push` + `gh release create` + 上传 APK。

### 非目标

- **不改任何 Kotlin / Java / 资源代码**（除 `updateLog.md` 这份 assets 文档）。本次是发布整理，不是功能开发。
- 不改 `app/build.gradle` 的版本号机制（沿用自动生成）。
- 不修 CI workflow（既有问题，另行处理）。
- 不解决 TODO 中其余未闭环项（T-3、T-9、T-11、T-1、T-14、T-15 等）。
- 不重新验证本轮已验收的 16 个提交（沿用其既有验收结论与证据）。

## 验收标准

- **AC-1**：`updateLog.md` 新增一节，覆盖上表 5 个「是」项（翻页按钮去图标、Cronet 进度、
  段评列清理、音视频类型移除、朗读/TTS 移除、书源调试移除、隐私协议、体积精简）。
  `git diff` 该文件非空。
- **AC-2**：`docs/specs/` 下仅剩 `README.md`（本规格归档后）；`docs/specs/done/` 新增
  `feature-trim.md`（33）与本规格（34），编号不重复。
- **AC-3**：两个规格索引与实体双向一致（`check-docs.ps1` 的 I2 通过）。
- **AC-4**：全量单元测试 `:app:testAppDebugUnitTest` 退出码 0，用例数 ≥ 385、失败 0。
- **AC-5**：文档门禁 `pwsh -NoProfile -File tools/check-docs.ps1` 退出码 0。
- **AC-6**：Release APK 构建成功，且经 `aapt2 dump badging` 与 `apksigner verify --print-certs` 核验：
  - 包名 `io.legado.app.release`
  - `versionCode` > 17390（上一版），`versionName` 与本次 tag 一致
  - 签名证书 SHA-256 = `93a28468b0f69e8d14c8a99ab45841cef902bbba3761bbfee02e67cba801563e`
  - `minSdkVersion 21`、`targetSdkVersion 36` 不变
- **AC-7**：annotated tag 指向 `main` 上包含全部发布物料的提交，tag 说明含版本号与主题；
  推送后 `git ls-remote --tags origin` 可见。
- **AC-8**：GitHub Release 存在，tag 与 AC-7 一致，附带 1 个 APK 资产，说明正文与 `updateLog.md` 新增节同源。
- **AC-9**：失败即停——单测/门禁/签名/版本号任一不通过，不推 tag、不建 Release。

## 验收标准 ↔ 验证方式映射

| 验收标准 | 验证方式 | 证据落点 |
|---|---|---|
| AC-1 | `git show --stat`；人工通读 diff | `release-v3.26.1216-check.txt` |
| AC-2、AC-3、AC-5 | `tools/check-docs.ps1` + 目录清单 | 同上 |
| AC-4 | gradlew 单测输出与 XML 汇总 | 同上 |
| AC-6 | `aapt2 dump badging` + `apksigner verify --print-certs` 原始输出 | `release-v3.26.1216-apk.txt` |
| AC-7 | `git cat-file -p <tag>`、`git ls-remote --tags origin` | `release-v3.26.1216-release.txt` |
| AC-8 | `gh release view --json tagName,assets` | 同上 |
| AC-9 | 整个流程按序执行，失败即停（不提交/不推送） | 同上 |

## 数据流与接口变化

无代码接口变化。仅发布元数据：

- 应用内更新日志新增一节（面向用户的纯文档）。
- Android 包版本：`versionCode` 17390 → ≥17406；`versionName` 取构建时刻 `3.yy.MMddHH`（GMT+8）。
- Git 层：新增 annotated tag + 远端 Release。

## 边界情况与失败处理

| 边界 | 处理 |
|---|---|
| `updateLog.md` 与 Release 说明不一致 | Release 正文直接复用 updateLog 新增节，不另写一份 |
| 构建失败（R8 / 资源收缩） | 不提交 tag、不推远端；修正后重跑，汇报里保留失败输出 |
| `versionCode` 与上一版相等 | 不可能（提交数只增不减）；若相等则停止发布并排查 |
| 签名证书指纹不符 | 停止发布，不推送（会导致老用户无法覆盖安装） |
| 单测失败 | 停止发布流程，先定位；不得声称通过 |
| 文档门禁判定失败 | 修复文档结构后重跑，任务判定为未完成 |
| `gh release create` 时同名 tag 已存在 | 先 `gh release view` 核对后决定 amend 或中止 |
| 推送后才发现物料有误 | 只追加新提交 + 新 tag；不重写已推送历史 |

### 回滚方案

- **APK 与物料**：未提交前可直接 `git checkout --` 撤销；已提交未推送用 `git reset --soft`（仅本地未推送允许）。
- **已推送 tag / Release**：`gh release delete <tag> --yes` 或 `--cleanup-tag` 连 tag 删除，
  再追加说明性提交；**不 force push**。
- **数据影响**：本次不涉及用户数据结构与数据库 schema，无需数据迁移回滚。

## 测试方案

沿用仓库既有设施，不引入新框架：

- 单元测试：`.\gradlew.bat :app:testAppDebugUnitTest --console=plain`（JUnit + Robolectric）
- Release 构建：`.\gradlew.bat :app:assembleAppRelease --console=plain`
- 文档门禁：`pwsh -NoProfile -File tools/check-docs.ps1`
- APK 核验：`aapt2 dump badging`、`apksigner verify --print-certs`（Android SDK build-tools 36.0.0）
- 远端核验：`git ls-remote --tags origin`、`gh release view`

环境前置：`JAVA_HOME=C:\Program Files\Microsoft\jdk-17.0.21.102-hotspot`、
`GRADLE_USER_HOME=D:\gradle-home`。

签名注入：本版本起 `app/build.gradle` 已固定读 `.github/workflows/legado.jks`，
**无需临时写 `gradle.properties`**（`f3f0fb65c`），构建后核对证书指纹即可。

**构建时序（沿用上次发布）**：先提交发布物料（updateLog + 规格归档 + 本规格），
再在该提交上执行 `:app:assembleAppRelease`，使 APK 的 `versionCode` / `versionName`
与 tag 指向的提交一致；然后打 tag、推送、建 Release。

## 假设与风险

### 假设

- A1：`.github/workflows/legado.jks` 证书与历史正式版一致（`f3f0fb65c` 已验证）。
- A2：`versionCode` 只增不减（`10000 + git rev-list --count HEAD`）。
- A3：本轮 16 个提交的验收结论有效（各自提交内已有测试/证据）。

### 风险

- **R1（高）破坏性变更的文档告知**：朗读/TTS 移除会删除 `httpTTS` 表与云端 TTS 配置、
  移除 `rules.json` 的 `httpTTS` 字段。若更新日志未写明，用户升级后配置丢失无预期。
  缓解：updateLog 与 Release 说明均显著标注「⚠️ 破坏性变更」。
- **R2（中）Release 版未真机安装验证**：历史各版本同样只验证 Debug 版。
  缓解：签名、包名、版本号三项硬核验；`applicationIdSuffix .release` 与上一版一致，可覆盖安装。
- **R3（中）远端操作不可逆**：tag 与 Release 一旦推送只能追加。
  缓解：push 前本地核验 APK 与 tag 内容；push 后 `git ls-remote` 复核。
- **R4（低）文档归档改动引入索引失配**：以 `check-docs.ps1` 的 I2 双向校验为准。

## 变更记录

| 时间 | 变化点 | 重新确认结果 |
|---|---|---|
| 2026-12-16 | 初稿 | 用户已确认：完整发布链路（含推 tag 与建 Release）、updateLog 按 16 提交起草、feature-trim 归档进 done |

## 决策记录（完成后追加）

- 决策日期：2026-12-16
- 决策：走完整发布链路（updateLog + 归档 feature-trim + 签名 Release APK + annotated tag + GitHub Release），沿用上次发布的本地构建方式（CI 发布链路对当前仓库失效）
- 理由：v3.26.120916 之后累积 16 个提交未发布，其中 3 项为破坏性变更（朗读/TTS 数据表与同步字段删除、音视频类型移除、书源调试移除），需要一并告知用户
- 被放弃的备选：只准备物料不推 tag（用户选择完整发布）
- 未达成的 AC：无（AC-1~AC-9 全部达成）
- 实际发布：tag `v3.26.121610` → 提交 `10788f695`，
  Release https://github.com/donkilove/EinkLegado/releases/tag/v3.26.121610 ，
  APK `legado_app_3.26.121610.apk` / 16,445,586 字节 / versionCode 17407 / versionName 3.26.121610
- 与上一版对比：包名一致、证书 SHA-256 一致（可覆盖升级）、versionCode 17390 → 17407、APK 大小 18,167,316 → 16,445,586 字节（减小约 1.6 MB）
- 归档：`docs/specs/done/feature-trim.md`（33）、本规格（34）；`docs/specs/` 仅剩 `README.md`
- 证据：`docs/evidence/release-v3.26.1216-check.txt`、`-apk.txt`、`-release.txt`
- 遗留：Release 版未真机安装验证（历史各版本同样只验证 Debug 版）；两处证据文件本身上述提交后才补交（与上次发布相同做法）
