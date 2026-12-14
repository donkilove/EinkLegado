# dead-code-sweep 验证证据

> 生成：2026-12-14 · 规格：docs/specs/dead-code-sweep.md · 状态：部分完成（AC-16 未执行）
> 原始输出：[dead-code-sweep-check.txt](dead-code-sweep-check.txt)

## AC ↔ 验证映射

| 验收标准 | 做法 | 结果 | 原始输出 |
|---|---|---|---|
| AC-1 四条死依赖已删 | `Select-String app/build.gradle` 核查 nanohttpd / protobuf.javalite / glide.svg | 通过 | 第 7 行 |
| AC-2 assets/bg 已删且零引用 | `Test-Path` + 源码树 grep | 通过 | 第 8–9 行 |
| AC-3 34 个 res 资源已删 | 逐个 `Test-Path`；另核查 `view_my_exit_action.xml` 注释已改写 | 通过 | 第 10–13 行 |
| AC-4 modules/web 及配套已删 | `Test-Path`；确认 `modules` 仅剩 book、rhino；dependabot 无 npm 段 | 通过 | 第 14–17 行 |
| AC-5 5 个 workflow + 3 个脚本已删，legado.jks 保留 | `Test-Path` 逐一核查 | 通过 | 第 18–20 行 |
| AC-6 6 个死符号零命中 | 源码树与 res 全量 grep | 通过 | 第 21 行 |
| AC-7 6 条独占字符串已删、共享资源保留 | 4 包 grep；`restore` 保留 4 处 | 通过 | 第 22–23 行 |
| AC-8 curBgType 零命中 | 源码树 grep | 通过 | 第 24 行 |
| AC-9 CronetCoroutineInterceptor 零命中、其余 4 类完好 | 源码树 grep + `class <名>` 存在性 | 通过 | 第 25–26 行 |
| AC-10 web/help 零命中 | 源码树 grep | 通过 | 第 27 行 |
| AC-11 README 无 nanohttpd / release.yml | `Select-String README.md` | 通过 | 第 28 行 |
| AC-12 源码树 10 个 README 全删 | `Get-ChildItem -Recurse -Filter README.md` | 通过 | 第 29 行 |
| AC-13 全量单测通过 | `:app:testAppDebugUnitTest` | 通过（364 / 0 失败） | 第五节 |
| AC-14 构建成功且体积减少 | `:app:clean :app:assembleAppDebug` + APK 内部核验 | 通过（−1.4 MB） | 第六节 |
| AC-15 文档门禁通过 | `tools/check-docs.ps1` | 通过（退出码 0） | 第七节 |
| AC-16 应用启动与功能巡检 | — | **未执行** | 第九节 |

## Red（失败先行）

不适用。本次改动不引入也不改变可测逻辑——删除的全部是零调用点的死符号，
唯一有测试覆盖的 `ReadBookConfig.import()` 背景清洗语义不变。
按 TDD 判据不强行走 Red，改为「全量既有测试 + 结构校验 + 构建体积对比」。

## Green（通过）

- 命令：`.\gradlew.bat :app:testAppDebugUnitTest --console=plain`
- 结果：**364 用例通过 / 0 失败 / 0 错误 / 0 跳过**（42 个报告文件）
- 构建：`.\gradlew.bat :app:clean :app:assembleAppDebug --console=plain` → BUILD SUCCESSFUL
- APK：33,828,777 → 32,362,754 字节，**减少 1,466,023 字节（1.4 MB）**
- APK 内部核验：`assets/bg` 与 `assets/web` 条目数均为 0，8 个抽样资源均不存在
- 语言包：4 包各 1332 条，key 集合完全一致，XML 合法
- 门禁：`pwsh -NoProfile -File tools/check-docs.ps1` 退出码 0

## 执行过程中的事故

**误删 `app/src/main/res/menu/main_bnv.xml`（已修复）**

前期调查用文件名做 grep，`main_bnv.xml` 命中数仅 2（都在 `MainTabRouter.kt` 的注释里），
据此判定为死资源。但该文件实际定义了 `R.id.menu_bookshelf` / `menu_search_page` /
`menu_discovery` / `menu_rss` / `menu_my_config` 五个 id，被 `MainTabRouter.menuItemIdOf()`
与 `logicalIdOfMenuItem()` 实际引用。首次编译暴露 10 处 `Unresolved reference` 报错。

处置：`git checkout HEAD --` 恢复该文件，回滚对 `MainTabRouter.kt` 注释的改写。

**教训**：判定资源是否为死代码，必须核查文件内部定义的 id 与符号是否被引用，不能只看文件名。
事故后已对全部 34 个已删资源做了「内部 id 提取 → 引用核查 → 剩余定义来源确认」的补查，
11 个被引用的 id 在现存布局中均有定义来源（详见原始输出第三节）。

## 未达成 / 主动放弃

- **AC-16（应用启动与功能巡检）未执行**：`adb devices` 返回空列表，无连接设备。
  需在模拟器或墨水屏真机上补做启动冒烟与关键页面巡检（书架、阅读、搜索、书源管理、
  WebDAV 同步入口、朗读、书签、回收站）。
  决策人：待用户安排；日期：2026-12-14。

## 残余风险与后续

| 项 | 说明 |
|---|---|
| 真机行为未验证 | 与 `web-service-removal` 的做法一致：仅完成静态验证与构建，未在墨水屏真机（PKT110）复验 |
| `LocalConfig.isFirstOpenApp` 成为新的零调用点 | 删除 `MainActivity` 首次引导分支后，该 getter 已无调用方。**超出本规格范围，未擅自删除**，建议后续评估 |
| `gradle/libs.versions.toml` 保留死依赖的版本条目 | 按规格第 1 组决定保留版本目录条目（删除需同步检查其它已注释条目，收益低风险高） |
| 人工升级 Cronet 失去版本比对脚本 | 已按用户决议删除 `cronet.sh`，README「升级 Cronet」一节已注明需手工比对上游版本号 |
