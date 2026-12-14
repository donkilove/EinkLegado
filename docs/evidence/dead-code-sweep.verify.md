# dead-code-sweep 验证证据

> 生成：2026-12-14 · 规格：docs/specs/done/dead-code-sweep.md · 状态：完成（17 条 AC 全部达成）
> 原始输出：[dead-code-sweep-check.txt](dead-code-sweep-check.txt)、[dead-code-sweep-followup.txt](dead-code-sweep-followup.txt)

## AC ↔ 验证映射

| 验收标准 | 做法 | 结果 | 原始输出 |
|---|---|---|---|
| AC-1 四条死依赖已删 | `Select-String app/build.gradle` 核查 nanohttpd / protobuf.javalite / glide.svg | 通过 | check 第 7 行 |
| AC-2 assets/bg 已删且零引用 | `Test-Path` + 源码树 grep | 通过 | check 第 8–9 行 |
| AC-3 33 个 res 资源已删 | 逐个 `Test-Path`；另核查 `view_my_exit_action.xml` 注释已改写 | 通过 | check 第 10–13 行 |
| AC-4 modules/web 及配套已删 | `Test-Path`；确认 `modules` 仅剩 book、rhino；dependabot 无 npm 段 | 通过 | check 第 14–17 行 |
| AC-5 5 个 workflow + scripts 已删，legado.jks 保留 | `Test-Path` 逐一核查 | 通过 | check 第 18–20 行 |
| AC-6 6 个死符号零命中 | 源码树与 res 全量 grep | 通过 | check 第 21 行 |
| AC-7 6 条独占字符串已删、共享资源保留 | 4 包 grep；`restore` 保留 4 处 | 通过 | check 第 22–23 行 |
| AC-8 curBgType 零命中 | 源码树 grep | 通过 | check 第 24 行 |
| AC-9 CronetCoroutineInterceptor 零命中、其余 4 类完好 | 源码树 grep + `class <名>` 存在性 | 通过 | check 第 25–26 行 |
| AC-10 web/help 零命中 | 源码树 grep | 通过 | check 第 27 行 |
| AC-11 README 无 nanohttpd / release.yml | `Select-String README.md` | 通过 | check 第 28 行 |
| AC-12 源码树 10 个 README 全删 | `Get-ChildItem -Recurse -Filter README.md` | 通过 | check 第 29 行 |
| AC-13 全量单测通过 | `:app:testAppDebugUnitTest` | 通过（364 / 0 失败） | check 第五节 |
| AC-14 构建成功且体积减少 | `:app:clean :app:assembleAppDebug` + APK 内部核验 | 通过（−1.4 MB） | check 第六节 |
| AC-15 文档门禁通过 | `tools/check-docs.ps1` | 通过（退出码 0） | check 第七节 |
| AC-16 应用启动与功能巡检 | 模拟器 eink_test 卸载重装 + 17 个页面巡检 | 通过（无崩溃、无 ANR） | followup 第十节 |

## Red（失败先行）

不适用。本次改动不引入也不改变可测逻辑——删除的全部是零调用点的死符号，
唯一有测试覆盖的 `ReadBookConfig.import()` 背景清洗语义不变。
按 TDD 判据不强行走 Red，改为「全量既有测试 + 结构校验 + 构建体积对比 + 模拟器巡检」。

## Green（通过）

- 命令：`.\gradlew.bat :app:testAppDebugUnitTest --console=plain`
- 结果：**364 用例通过 / 0 失败 / 0 错误 / 0 跳过**（42 个报告文件）
- 构建：`.\gradlew.bat :app:clean :app:assembleAppDebug --console=plain` → BUILD SUCCESSFUL
- APK：33,828,777 → 32,362,754 字节，**减少 1,466,023 字节（1.4 MB）**
- APK 内部核验：`assets/bg` 与 `assets/web` 条目数均为 0，8 个抽样资源均不存在
- 语言包：4 包各 1332 条，key 集合完全一致，XML 合法
- 门禁：`pwsh -NoProfile -File tools/check-docs.ps1` 退出码 0
- **AC-16 模拟器巡检**：17 个页面全部正常，全程 `logcat -b crash` 无 FATAL、`--pid` 无 ANR

## 执行过程中的事故

**误删 `app/src/main/res/menu/main_bnv.xml`（已修复）**

前期调查用文件名做 grep，`main_bnv.xml` 命中数仅 2（都在 `MainTabRouter.kt` 的注释里），
据此判定为死资源。但该文件实际定义了 `R.id.menu_bookshelf` / `menu_search_page` /
`menu_discovery` / `menu_rss` / `menu_my_config` 五个 id，被 `MainTabRouter.menuItemIdOf()`
与 `logicalIdOfMenuItem()` 实际引用。首次编译暴露 10 处 `Unresolved reference` 报错。

处置：`git checkout HEAD --` 恢复该文件，回滚对 `MainTabRouter.kt` 注释的改写。

**教训**：判定资源是否为死代码，必须核查文件内部定义的 id 与符号是否被引用，不能只看文件名。
事故后已对全部 33 个已删资源做了「内部 id 提取 → 引用核查 → 剩余定义来源确认」的补查，
11 个被引用的 id 在现存布局中均有定义来源（详见 check 第三节）。

## 未达成 / 主动放弃

无。17 条 AC 全部达成。

## 残余风险与后续

| 项 | 说明 |
|---|---|
| 墨水屏真机未复验 | AC-16 在模拟器（API 35）完成，未在 PKT110 真机复验；与 `web-service-removal` 的做法一致 |
| 首次建库 SQLite 锁异常 | `AppDatabase.kt:228` 的 `setLocale` 抛 SQLITE_BUSY，已被 try/catch 捕获不影响功能；本次未改动该文件，属既有问题 |
| 隐私协议与 README 不一致 | `assets/privacyPolicy.md` 仍称使用 Google Firebase，README 称已移除；属文档例外清单，未改动 |
| toml 仍有 12 个未引用别名 | `activity-activity`、`core-core`、`fragment-testing`、`media3-session`、`glide-compiler`、`avif` 等，属上游遗留，与本次删除无因果关系，按规格既定做法保留 |
| 人工升级 Cronet 失去版本比对脚本 | 已按用户决议删除 `cronet.sh`，README「升级 Cronet」一节已注明需手工比对上游版本号 |

## 后续清理（2026-12-14，规格归档后追加）

用户要求「顺手评估」的两项均已确认是零引用死代码并执行清理：

| 项 | 结论 | 处置 |
|---|---|---|
| `LocalConfig.isFirstOpenApp` | 零引用（唯一调用点随 MainActivity 首次引导分支移除） | 已删除 |
| `LocalConfig.lastBackup` | 零引用（旧版整包备份遗留） | 已删除 |
| `LocalConfig.lastCheckUpdate` | 零引用（旧版更新检查遗留） | 已删除 |
| toml 4 个死依赖别名 | 零引用 | 已删除 |
| toml 2 个孤儿版本键（`nanoHttpd`、`protobufJavalite`） | 删别名后 version.ref 引用归零 | 已删除 |

清理后：364 用例 0 失败、构建成功、8 个符号全仓零命中。详见
[dead-code-sweep-followup.txt](dead-code-sweep-followup.txt) 第十一节。
