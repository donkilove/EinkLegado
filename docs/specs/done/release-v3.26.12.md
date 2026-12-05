# 正式版发布：v3.26.120513 之后的 5 个提交（release-v3.26.12）

> 状态：done · 日期：2026-12-05

## 目标

把 `v3.26.120513` 之后未发布的 5 个提交整理为一次正式发布，产出可签名安装的
Release APK、更新发布物料、写入规格归档，并推送 tag 与 GitHub Release。

- G1：**发布内容准确**：应用内更新日志 `updateLog.md` 覆盖本轮 5 个提交的全部用户可见变更。
- G2：**发布物料一致**：规格索引与归档不再残留「已上线但仍标 in-progress」的条目。
- G3：**产物可验证**：Release APK 的包名、`versionCode` 单调递增、签名证书与上一版一致。
- G4：**元数据可回溯**：annotated tag 与 GitHub Release 指向同一提交，Release 说明与 updateLog 同源。

## 背景

### 待发布的提交（`v3.26.120513..HEAD`，共 5 个）

| 提交 | 用户可见变更 |
|---|---|
| `9b5cbf24f` | 升级后自动清理 v6 遗留的 `sync_state.json` / `pending_progress.json` |
| `9e8aca3d4` | 「我的」页拆掉「设置」二级页，WebDAV 设置升至第 2 位，「其它」改名「阅读与关于」 |
| `74791a1f7` | 删除 4 个半成品语言包，只维护简中 / 繁中 / 英文 |
| `cc3f59fda` | 149 条英文翻译补齐、34 条死条目删除、四语言包对齐 1342 条 |
| `71a2c9284` | 「退出」移至「我的」页右上角文字按钮并加确认对话框 |

### 现状核实（2026-12-05）

| 项 | 实测结果 |
|---|---|
| 分支 / 工作区 | `main`，干净，无未提交改动 |
| 上一版 tag | `v3.26.120513`（annotated，指向 `3c50f4092`） |
| 上一版 APK | `versionCode 17365`、`versionName 3.26.120513`、包名 `io.legado.app.release` |
| 版本号机制 | `versionName = "3." + yy.MMddHH`（GMT+8），`versionCode = 10000 + git 提交数`（当前 7370 → 17370） |
| 签名 | `.github/workflows/legado.jks`，别名 `legado`，SHA-256 `93A2:…:0156:3E`，与上一版 APK 证书**一致** |
| 本地签名配置 | `gradle.properties` 无 `RELEASE_*`，直接构建会产出**未签名** APK |
| JDK | 默认 `JAVA_HOME` 指向 JDK 21，需切到 `C:\Program Files\Microsoft\jdk-17.0.21.102-hotspot` |
| CI 发布链路 | **对当前仓库失效**：`release.yml` 要求 `refs/heads/master`（实为 `main`）；`test.yml` 的发布 job 要求 `repository == 'Luoyacheng/legado-E'`（实为 `donkilove/EinkLegado`）。故正式版只能本地构建 |
| `updateLog.md` | 最新一节仍是「2026/12 — WebDAV 同步 v6 重构」，本轮 5 个提交**零记录** |
| `docs/specs/` | 11 个 `in-progress`，均无「决策记录」实体内容 |

## 范围与非目标

### 范围内

1. `app/src/main/assets/updateLog.md`：新增本轮发布一节。
2. `docs/specs/` 下 11 个规格（`webdav-sync-v4/v5/v6`、`eink-paging-v2`、
   `eink-paging-and-polish`、`eink-zero-animation`、`search-tab-and-back`、
   `locale-slim-down`、`values-english-and-locale-gaps`、`my-page-reorder`、
   `my-page-exit-button`）：迁入 `docs/specs/done/`，文末追加决策记录，
   索引编号续编 9–19。
3. `docs/specs/README.md` 与 `docs/specs/done/README.md`：双向同步。
4. `TODO.md`：T-15 移入「已完成」区；T-8 已在提交内闭环，不再列入未闭环表。
5. `docs/evidence/values-english-and-locale-gaps.verify.md`：文末追加一条用户确认记录。
6. 本规格自身：完成后迁入 `done/`。
7. 签名构建 `:app:assembleAppRelease`，产物归集到 `build/release-check/`。
8. annotated tag + `git push` + `gh release create` + 上传 APK。

### 非目标

- **不改任何 Kotlin / Java / 资源代码**（除 updateLog 这一 assets 文档）。本次是发布整理，不是功能开发。
- 不改 `app/build.gradle` 的版本号机制（用户已确认沿用自动生成）。
- 不修 CI workflow（对当前仓库的失效属既有问题，另行处理）。
- 不解决 TODO 中其余未闭环项（T-3、T-12）。
- 不改 `values-english-and-locale-gaps` 证据中的原始「AC-4 未完成」记载（只追加，不改写）。

## 验收标准

- **AC-1**：`updateLog.md` 新增一节，覆盖上表 5 个提交的全部用户可见变更。
  `git diff HEAD~1 -- app/src/main/assets/updateLog.md` 非空。
- **AC-2**：`docs/specs/` 下仅剩 `README.md` 与本规格（发布后本规格亦迁走则仅剩 `README.md`）；
  `docs/specs/done/` 新增 12 个 `.md`（11 个归档规格 + 本规格），编号 9–20 无重复无缺号。
- **AC-3**：两个索引与实体双向一致——`docs/specs/README.md` 不再列已归档规格，
  `docs/specs/done/README.md` 每条链接可达且每个实体都被登记。
- **AC-4**：`TODO.md` 未闭环表中不再有 T-15；已完成表新增 T-15 行并注明「真机三语由用户确认」。
  编号在 `TODO.md` 与 `docs/specs/done/README.md` 两个来源内均唯一。
- **AC-5**：`docs/evidence/values-english-and-locale-gaps.verify.md` 文末追加用户确认记录，
  原有「AC-4 未完成」记载保持原样可查。
- **AC-6**：全量单元测试 `:app:testAppDebugUnitTest` 退出码 0，用例数 ≥ 286、失败 0。
- **AC-7**：文档门禁 `pwsh -NoProfile -File tools/check-docs.ps1` 退出码 0。
- **AC-8**：Release APK 构建成功，且经 `aapt2 dump badging` 与 `apksigner verify --print-certs` 核验：
  - 包名 `io.legado.app.release`
  - `versionCode` > 17365（上一版），`versionName` 与本次 tag 一致
  - 签名证书 SHA-256 = `93A28468B0F69E8D14C8A99AB45841CEF902BBBA3761BBFEE02E67CBA801563E`
  - `minSdkVersion 21`、`targetSdkVersion 36` 不变
- **AC-9**：annotated tag 指向 `main` 上包含全部发布物料的提交，tag 说明含版本号与主题；
  推送后 `git ls-remote --tags origin` 可见。
- **AC-10**：GitHub Release 存在，tag 与 AC-9 一致，附带 1 个 APK 资产，
  说明正文与 `updateLog.md` 新增节同源。

## 验收标准 ↔ 验证方式映射

| 验收标准 | 验证方式 | 证据落点 |
|---|---|---|
| AC-1 | `git show --stat`；人工通读 diff | `release-v3.26.12-check.txt` |
| AC-2、AC-3、AC-4、AC-7 | `tools/check-docs.ps1` + `git status` 目录清单 | 同上 |
| AC-5 | `git diff` 该证据文件 | 同上 |
| AC-6 | gradlew 单测输出与 `TEST-*.xml` 汇总 | `release-v3.26.12-green.txt` |
| AC-8 | `aapt2 dump badging` + `apksigner verify --print-certs` 原始输出 | `release-v3.26.12-apk.txt` |
| AC-9 | `git cat-file -p <tag>`、`git ls-remote --tags origin` | `release-v3.26.12-release.txt` |
| AC-10 | `gh release view --json tagName,assets` | 同上 |

## 数据流与接口变化

无代码接口变化。仅发布元数据变化：

- 应用内更新日志新增一节（面向用户的纯文档）。
- Android 包版本：`versionCode` 17365 → 17370（可随构建时提交数继续增长），
  `versionName` 取构建时刻 `3.yy.MMddHH`。
- Git 层：新增 annotated tag + 远端 Release。

## 边界情况与失败处理

| 边界 | 处理 |
|---|---|
| `updateLog.md` 与 Release 说明不一致 | Release 正文直接复用 updateLog 新增节，不另写一份 |
| 构建失败（R8 / 资源收缩） | 不提交 tag、不推远端；修正后重跑，汇报里保留失败输出 |
| `versionCode` 与上一版相等 | 不可能：提交数只增不减；若相等则停止发布并排查 |
| 签名证书指纹不符 | 停止发布，不推送；证书不符会导致老用户无法覆盖安装 |
| 单测失败 | 停止发布流程，先定位；不得声称通过 |
| 文档门禁判定失败 | 修复文档结构后重跑，任务判定为未完成 |
| 文档门禁无法执行（脚本自身报错） | 显著声明并给出替代核验，不静默略过 |
| tag 已存在于远端 | 不 force push；先核对远端 tag 指向 |
| `gh release create` 时同名 tag 已存在 | 改用 `gh release view` 核对后决定 amend 或中止 |
| 推送后才发现物料有误 | 只允许追加新提交 + 新 tag；不重写已推送历史 |

### 回滚方案

- **APK 与物料**：均未提交前可直接 `git checkout --` 撤销；已提交未推送用 `git reset --soft`（本地未推送才允许）。
- **已推送 tag / Release**：`gh release delete <tag> --yes`（保留 tag）或 `gh release delete <tag> --yes --cleanup-tag`（连 tag 删除），
  并在仓库中追加说明性提交，**不 force push 覆盖已推送提交**。
- **数据影响**：本次不涉及用户数据结构与数据库 schema，无需数据迁移回滚。

## 测试方案

沿用仓库既有设施，不引入新框架：

- 单元测试：`.\gradlew.bat :app:testAppDebugUnitTest --console=plain`（JUnit + Robolectric）
- Release 构建：`.\gradlew.bat :app:assembleAppRelease --console=plain`
- 文档门禁：`pwsh -NoProfile -File tools/check-docs.ps1`
- APK 核验：`aapt2 dump badging`、`apksigner verify --print-certs`（Android SDK build-tools 36.0.0）
- 远端核验：`git ls-remote --tags origin`、`gh release view`

环境前置：`JAVA_HOME=C:\Program Files\Microsoft\jdk-17.0.21.102-hotspot`、
`GRADLE_USER_HOME=D:\gradle-home`、`ANDROID_HOME=C:\Android\Sdk`。

签名注入方式：在仓库根 `gradle.properties` 临时追加 `RELEASE_STORE_FILE` /
`RELEASE_KEY_ALIAS` / `RELEASE_STORE_PASSWORD` / `RELEASE_KEY_PASSWORD` 四项，
构建完成后**移除这四项**（`gradle.properties` 受 git 跟踪，不得把密钥写进提交）。

## 假设与风险

### 假设

- A1：`.github/workflows/legado.jks` 的证书与历史正式版一致（已用 `apksigner` 比对确认）。
- A2：`versionCode` 只增不减（`10000 + git rev-list --count HEAD`）。
- A3：用户已在真机完成三语界面核对（T-15 的 AC-4），本轮按其确认关闭。

### 风险

- **R1（高）资源改动的运行时风险**：本轮 2 个提交只改 `res/values*` 字符串，
  R8 与资源收缩对字符串无风险，但**英文长句折行**未经真机排版核对（见 A3）。
  缓解：T-15 由用户确认关闭；本轮 Release 构建会暴露资源缺失类问题。
- **R2（中）Release 版本轮未做真机安装验证**：历史提交多数只验证过 Debug 版。
  缓解：签名、包名、版本号三项硬核验；`applicationIdSuffix .release` 与上一版一致，可覆盖安装。
- **R3（中）密钥写入 `gradle.properties` 的泄漏风险**：该文件受 git 跟踪。
  缓解：构建后立即移除四项并 `git diff` 确认未暂存；提交前自检范围清单。
- **R4（中）文档归档改动量大（12 个文件 + 2 个索引）**：索引与实体易失配。
  缓解：以 `check-docs.ps1` 的 I2 双向校验为准，失败即修。
- **R5（低）远端操作不可逆**：tag 与 Release 一旦推送，只能追加不能改写。
  缓解：push 前本地核验 APK 与 tag 内容；push 后 `git ls-remote` 复核。

## 变更记录

| 时间 | 变化点 | 重新确认结果 |
|---|---|---|
| 2026-12-05 | 初稿 | 用户已确认：完整发布链路（含推 tag 与建 Release）、更新 updateLog、归档全部 11 个规格、关闭 T-15（追加用户确认记录）、沿用自动版本号、发布前跑全量单测 |

## 决策记录

- 决策日期：2026-12-05
- 决策：正式版走本地签名构建 + 本地打 tag 推送 + `gh release create`，不使用 CI（CI 发布链路对当前仓库已失效）。
- 理由：`release.yml` 要求 `refs/heads/master`（实为 `main`），`test.yml` 的发布 job 要求 `repository == 'Luoyacheng/legado-E'`（实为 `donkilove/EinkLegado`），两者都不命中，workflow_dispatch 手动触发也只是空跑。
- 被放弃的备选：修 workflow 后走 CI——修复涉及仓储归属判断与分支名，属独立事项，不应阻塞本次发布。
- 未达成的 AC：无。AC-1~AC-10 全部实测通过（见 `docs/evidence/release-v3.26.12-check.txt`、`release-v3.26.12-apk.txt`、`release-v3.26.12-release.txt`）。
- 遗留：Release 版真机安装验证未做（历史各版本同样只验证 Debug 版）；`updateLog.md` 的 Release 说明与 GitHub Release 正文同源，靠人工复用保证一致。
- 实际发布：tag `v3.26.120522` → 提交 `f27a20dca`，
  Release https://github.com/donkilove/EinkLegado/releases/tag/v3.26.120522 ，
  APK `versionCode 17371` / 18,959,995 字节。

