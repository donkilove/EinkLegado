# 清理死依赖、死资源与死代码（dead-code-sweep）

> 状态：done · 日期：2026-12-09（归档 2026-12-14）

## 目标

把 Web 服务、音视频、背景图、旧版备份四轮功能移除后残留在仓库里的死依赖、死资源与死代码一次清干净，
让「仓库里有什么」与「应用实际能做什么」一致。

- G1：**移除零引用的第三方依赖**（nanohttpd ×2、protobuf-javalite、glide-svg），不再为已删功能携带二进制。
- G2：**移除零引用的资源**：`assets/bg` 14 张背景图（0.98 MB）、22 个 drawable、9 个 layout、2 个 menu。
- G3：**移除零引用的前端工程与失效 CI**：`modules/web`（95 个跟踪文件 / 0.26 MB）与 4 个指向不存在文件或上游仓库的 workflow。
- G4：**移除已登记但未执行的小体量死代码**：`BgTextConfigDialog` 全类、`curBgType()`、`CronetCoroutineInterceptor` 全类。
- G5：**删除源码树内 10 个已与现实脱节的 README**，消除「照着它找不到目录」的误导。
- G6：**不改变任何可观测行为**：不动仍可达的功能（媒体键、朗读、背景纯色渲染、`ReadBookConfig.import` 的清洗语义）。

## 背景

四轮功能移除各自只删到「入口与主实现」，残留物分散在依赖、资源、CI 与死类里：

| 已移除的功能 | 移除时间 | 残留物 |
|---|---|---|
| Web 服务与 `ReaderProvider` | 2026-12-09（`557263d65`） | nanohttpd 两个依赖、README 致谢行、`modules/web` 前端与 `web.yml` |
| 视频 / 弹幕 / 本地音频 | 2026-11-21 起 | 12 个播放类 drawable、`VideoPlay` / `AudioPlay` 的空壳 |
| 阅读背景图 | 2026-12-05（`bg-dead-code-cleanup`） | `assets/bg` 14 张图、`BgTextConfigDialog`、`curBgType()` |
| 旧版整包备份 | 2026-11-25 | `backup_restore` menu、`ic_backup` / `ic_cfg_backup` |

`bg-dead-code-cleanup.md` 的「遗留」一节已明确记录 `BgTextConfigDialog` 不可达与 `curBgType()` 成为新死代码，
本次一并闭环。

## 范围与非目标

### 范围内

#### 1. `app/build.gradle` —— 删除 4 条依赖声明

| 行 | 依赖 | 删除依据 |
|---|---|---|
| 267 | `implementation(libs.protobuf.javalite)` | `com.google.protobuf` 全仓零命中 |
| 277 | `implementation(libs.glide.svg)` | `com.github.qoqa` 全仓零命中；SVG 渲染实际走 `SvgUtils` + androidsvg |
| 280 | `implementation(libs.nanohttpd.nanohttpd)` | `fi.iki.elonen\|org.nanohttpd` 全仓零命中 |
| 281 | `implementation(libs.nanohttpd.websocket)` | 同上 |

> `gradle/libs.versions.toml` 的版本目录条目**保留**：它们是版本目录的一部分，删除需同步检查
> `media3-exoplayer-hls` / `media3-ui` / `media3-session` 等其它已被注释掉的条目，收益低、风险高。

#### 2. `app/src/main/assets/bg/` —— 整目录删除（14 个文件 / 0.98 MB）

零引用证据：`git grep "assets/bg\|bg/边彩\|bg/羊皮纸\|bg/护眼"` 全仓零命中；
`BitmapUtils.decodeAssetsBitmap` 是唯一的 assets 图片解码函数且**零调用点**；
`ThemeConfig.getBgImage` 只读 `externalFiles` 下的路径，从不读 assets。

#### 3. `app/src/main/res/drawable/` —— 删除 22 个文件（19.1 KB）

全部经 `git grep` 二次核查零命中：

```
bg_video_chapter_item.xml      card_video_background.xml
ic_float_window.xml            ic_fast_forward.xml
ic_fast_rewind.xml             ic_play_mode_list_end_stop.xml
ic_play_mode_list_loop.xml     ic_play_mode_random.xml
ic_play_mode_single_loop.xml   ic_speed_control.xml
ic_timer_black_24dp.xml        ic_scoring.xml
ic_image.xml                   ic_web_service_noti.xml
ic_read_aloud.xml              ic_pause_outline_24dp.xml
ic_backup.xml                  ic_cfg_backup.xml
ic_cfg_donate.xml              ic_exit.xml
ic_update.xml                  ic_storage_black_24dp.xml
```

> `ic_exit` 唯一命中在 `view_my_exit_action.xml:7` 的**注释**里（「用文字而非 ic_exit 图标」），
> 该注释指向的图标本身无人引用，删除图标后需同步改写该注释为不再提具体图标名。

#### 4. `app/src/main/res/layout/` —— 删除 9 个文件（8.6 KB）

```
activity_donate.xml            dialog_image_blurring.xml
dialog_progressbar_view.xml    item_book_file_import.xml
item_read_style.xml            item_theme_config.xml
layout_loading_dialog.xml      popup_seek_bar.xml
view_refresh_recycler.xml
```

全部 `git grep` 零命中（含 `R.layout.` 与 ViewBinding 生成的 `<Pascal>Binding` 两种引用形式）。

#### 5. `app/src/main/res/menu/` —— 删除 3 个文件

`backup_restore.xml`、`file_long_click.xml`（零命中）。

> **执行中修正**：`main_bnv.xml` 曾在初稿被列为死资源，**执行时发现误判并已恢复**。
> 该文件定义了 `R.id.menu_bookshelf` / `menu_search_page` / `menu_discovery` / `menu_rss` /
> `menu_my_config` 五个 id，被 `MainTabRouter.menuItemIdOf()` 与 `logicalIdOfMenuItem()` 实际引用。
> 初稿仅凭「文件名在注释中出现」判定为死资源，遗漏了文件内部 id 的引用。
> **教训：判定资源是否为死代码必须核查文件内部定义的 id 与符号，不能只看文件名。**

#### 6. `modules/web/` —— 整目录删除（95 个跟踪文件 / 0.26 MB）

Web 服务已整体删除，这份 Vue 前端无任何消费者。连带删除：
- `.github/workflows/web.yml`
- `.github/dependabot.yml` 中 `package-ecosystem: npm` / `directory: modules/web` 一段（3 行）

> `modules/book` 与 `modules/rhino` **不动**，它们仍被 `app/build.gradle` 引用。

#### 7. `.github/workflows/` —— 删除 4 个 workflow

| 文件 | 删除依据 |
|---|---|
| `web.yml` | 构建 `modules/web` 并推送到已不存在的 `app/src/main/assets/web/vue/` |
| `release.yml` | 引用 `CHANGELOG.md`（不存在）、matrix `[app, google]`（只有 `app` 一个 flavor）、`google-services.json`（不存在）、Google Play 包名 `io.legado.play` |
| `test.yml` | `prerelease` 条件指向 `Luoyacheng/legado-E`；蓝奏云 / Telegram / Gitee / link-E 四个分发任务全部指向他人仓库与 secrets |
| `cronet.yml` | `if: github.repository == 'Luoyacheng/legado'` 在本仓库永远跳过 |
| `stale.yml` | 同上，`if: github.repository == 'Luoyacheng/legado'` 在本仓库永远跳过（用户 2026-12-09 确认删除） |

连带删除 `.github/scripts/` 全部 3 个脚本（`lzy_web.py` 仅 `test.yml` 引用、`tg_bot.py` 零引用、
`cronet.sh` 仅 `cronet.yml` 引用；**用户 2026-12-09 确认 `cronet.sh` 一并删除**）。

**必须保留**：`.github/workflows/legado.jks`（发布签名密钥，`app/build.gradle:46` 与 README:117 都依赖它）、
`.github/ISSUE_TEMPLATE/**`、`.github/dependabot.yml`（只删 npm 段）。

> 与 T-7 的关系：T-7 记录「用户决定不使用 CI」。本项把这一决定落实到文件层面。
> `app/download.gradle` 的 `downloadCronet` 任务保留（人工升级 Cronet 时仍可用），
> 但不再有配套的版本比对脚本——升级时需手工比对版本号。

#### 8. `BgTextConfigDialog` —— 删除整类与布局

| 文件 / 符号 | 删除依据 |
|---|---|
| `app/src/main/java/io/legado/app/ui/book/read/config/BgTextConfigDialog.kt`（344 行） | 唯一入口 `showBgTextConfig()` 零调用点（`bg-dead-code-cleanup.md` 已登记） |
| `app/src/main/res/layout/dialog_read_bg_text.xml` | 仅被该类引用 |
| `BaseReadBookActivity.kt:33` 的 import | 随类删除 |
| `BaseReadBookActivity.kt:132-134` 的 `showBgTextConfig()` | 随类删除 |
| `ReadBookConfig.kt:444` 的 `getExportConfig()` | 仅被该类引用 |
| `ReadBookConfig.kt:190` 的 `deleteDur()` | 仅被该类引用 |

**连带删除 6 条独占字符串**（4 个语言包同步）：
`style_name`、`import_str`、`export_str`、`bg_alpha`、`dark_status_icon`、`text_underline`。

> `restore` **不删**：`item_book_trash.xml:43` 仍在用。
> `ic_clear_all` / `ic_edit` / `ic_export` / `ic_import` **不删**：分别有 3 / 10 / 1 / 5 处其它引用。
> `ReadBookConfig.import()` **不删**：`OnLineImportViewModel:59` 仍在调用，其背景清洗行为由
> `ReadBookConfigBgCleanupTest` 钉住。
> `ReadConfigBgSanitizer` **不删**：仍被 `ReadBookConfig` 与测试引用。

#### 9. `curBgType()` —— 删除

`ReadBookConfig.kt:604` 恒返回 0，两处调用点已在 `bg-dead-code-cleanup` 中简化为注释 + 直接判断，
**现在零调用**。同步删除 `ReadBookConfig.kt:601-603` 的注释与
`BaseReadBookActivity.kt:185`、`ReadMenu.kt:86` 两处提到 `curBgType()` 的注释中的该符号引用。

#### 10. `CronetCoroutineInterceptor` —— 删除整类

`app/src/main/java/io/legado/app/lib/cronet/CronetCoroutineInterceptor.kt`（121 行）全仓零引用，
且核心方法 `waitForDone` 是 `TODO("Not yet implemented")`——一份从未接线的半成品。
实际生效的是 `CronetInterceptor`（`help/http/Cronet.kt:18` 引用）。

> `AbsCallBack` / `NewCallBack` / `OldCallback` **不动**：`CronetInterceptor` 仍在使用。

#### 11. `MainActivity.kt:313` —— 修正失效 assets 路径

该行 `assets.open("web/help/md/appHelp.md")` 指向已随 Web 服务删除的目录。
当前被 `!AppConfig.isEInkMode` 挡住不可达，但 T-11 记录了「把 `isEInkMode` 改成真实开关」的路线，
一旦执行此处必崩。**本次改为直接删除该分支**（连同 `LocalConfig.isFirstOpenApp` 的判断），
因为墨水屏版本按设计不再弹首次引导。

#### 12. `README.md` —— 3 处更新

| 行 | 改动 |
|---|---|
| 125 | 「如 `release.yml` 从 secrets 解码的 `key.jks`」→ 改为不引用已删 workflow 的表述 |
| 171 | 致谢列表删除 `org.nanohttpd:nanohttpd` 与 `org.nanohttpd:nanohttpd-websocket` |
| 新增 | 「构建环境」一节补充：仓库不使用 GitHub Actions，发布走本地签名构建（与 T-7 一致） |

#### 13. 源码树内 10 个 README —— 全部删除

`app/src/main/java/io/legado/app/` 下 10 个 `README.md`（`base` / `data` / `help` / `help/crypto` /
`lib` / `model` / `model/localBook` / `service` / `ui` / 根）均已与现实脱节：
`service/README.md` 列出不存在的 `AudioPlayService` 与 `WebService`；
`ui/README.md` 列的 26 个目录里 9 个已不存在；`help/crypto/README.md` 是一份上游 PR 说明。

> 这些文件在 README「文档约定」的例外清单内（`app/src/main/java/**/*.md`），门禁不校验其内容，
> 删除后需同步更新 README 例外清单的该行。

### 非目标

- **不动** `VideoPlay` / `AudioPlay` 两个空壳：它们仍被 `SourceHelp`、`SourceLoginViewModel`、
  `RssJsExtensions`、`BookSource` 引用，且 `VideoPlay.VIDEO_PREF_NAME` 是旧备份恢复的配置名锚点。
- **不动**媒体键相关代码（`MediaButtonReceiver`、`mediaButtonOnExit`、`readAloudByMediaButton`）：
  媒体键功能本身仍活跃，manifest 仍注册该 receiver，`mediaButtonPerNext` 开关经阅读页朗读弹窗仍可达。
- **不动** `ThemeConfig.getBgImage` 与 `PreferKey.bgImage*`：虽在墨水屏恒返回 null，
  但属 T-11 记录的「先改开关再删」路线，跨议题。
- **不动** `AppConfig.bookGroupStyle` / `bookshelfLayout`（T-9 已决定保留作设计决策痕迹）。
- **不动** `gradle/libs.versions.toml` 的版本目录条目。
- **不动** `app/src/androidTest/**`（5 个 instrumented 测试）与 `app/src/test/**`（43 个文件）。
- **不动** `AudioPlayService` 等已在 README 中提及但代码中不存在的类之外的一切服务。
- **不新增**任何功能、不改任何视觉呈现。

## 验收标准

| 编号 | 标准 |
|---|---|
| AC-1 | `app/build.gradle` 不再声明 nanohttpd、nanohttpd-websocket、protobuf-javalite、glide-svg 四条依赖 |
| AC-2 | `app/src/main/assets/bg/` 目录不存在；全仓 `assets/bg` 零命中 |
| AC-3 | 22 个 drawable、9 个 layout、2 个 menu（`backup_restore`、`file_long_click`）文件不存在；`view_my_exit_action.xml` 的注释不再引用已删的 `ic_exit` |
| AC-4 | `modules/web/` 与 `.github/workflows/web.yml` 不存在；`dependabot.yml` 无 `modules/web` 段；`modules/book` 与 `modules/rhino` 完好 |
| AC-5 | `web.yml` / `release.yml` / `test.yml` / `cronet.yml` / `stale.yml` / `.github/scripts/` 3 个脚本均不存在；**`.github/workflows/legado.jks` 仍存在** |
| AC-6 | `BgTextConfigDialog`、`showBgTextConfig`、`DialogReadBgTextBinding`、`dialog_read_bg_text`、`getExportConfig`、`deleteDur` 全仓零命中 |
| AC-7 | 6 条独占字符串在 4 个语言包中同步删除；`restore` 等 7 条共享资源保留 |
| AC-8 | `curBgType` 全仓零命中；`ReadBookConfig` 其余公开 API 签名不变 |
| AC-9 | `CronetCoroutineInterceptor` 全仓零命中；`CronetInterceptor` / `AbsCallBack` / `NewCallBack` / `OldCallback` 完好 |
| AC-10 | `MainActivity.kt` 不再出现 `web/help` 路径 |
| AC-11 | `README.md` 不再提及 nanohttpd 与 `release.yml`；文档例外清单与构建环境一节已更新 |
| AC-12 | 源码树内 10 个 `README.md` 全部删除 |
| AC-13 | 全量单元测试通过（基线 364 用例，删除 `ReadBookConfig` 两个函数不应改变用例数） |
| AC-14 | `:app:assembleAppDebug` 构建成功；APK 体积相比改动前减少 |
| AC-15 | `pwsh -NoProfile -File tools/check-docs.ps1` 退出码 0 |
| AC-16 | 应用可正常启动；书架、阅读、搜索、书源管理、WebDAV 同步、朗读、书签、回收站功能不受影响 |

## 验收标准 ↔ 测试用例映射

| 验收标准 | 验证方式 | 位置 |
|---|---|---|
| AC-1 | `git grep -n "nanohttpd\|protobuf.javalite\|glide.svg" -- app/build.gradle` 零命中 | 证据文本 |
| AC-2 | `Test-Path app/src/main/assets/bg` 为 False；`git grep "assets/bg"` 零命中 | 同上 |
| AC-3 | 33 个资源文件 `Test-Path` 全部 False；`view_my_exit_action.xml` 中 `ic_exit` 零命中 | 同上 |
| AC-4 | `Test-Path modules/web` 为 False；`git ls-files modules` 只剩 book 与 rhino | 同上 |
| AC-5 | 5 个 workflow 与 `.github/scripts/` 目录 `Test-Path` 为 False；`Test-Path .github/workflows/legado.jks` 为 True | 同上 |
| AC-6 | 6 个符号 `git grep` 零命中 | 同上 |
| AC-7 | 4 个语言包中 6 条 key 零命中；`restore` / `ic_edit` / `ic_export` / `ic_import` / `ic_clear_all` 仍有引用 | 同上 |
| AC-8 | `git grep "curBgType"` 零命中 | 同上 |
| AC-9 | `git grep "CronetCoroutineInterceptor"` 零命中；另 4 个 Cronet 类 `git grep` 仍有命中 | 同上 |
| AC-10 | `git grep "web/help"` 零命中 | 同上 |
| AC-11 | `Select-String README.md -Pattern 'nanohttpd\|release\.yml'` 零命中 | 同上 |
| AC-12 | `Get-ChildItem -Recurse app/src/main/java -Filter README.md` 零结果 | 同上 |
| AC-13 | `:app:testAppDebugUnitTest`（`ReadBookConfigBgCleanupTest` 10 个用例必须仍通过） | `docs/evidence/dead-code-sweep-check.txt` |
| AC-14 | `:app:assembleAppDebug`；记录 APK 字节数前后对比 | 同上 |
| AC-15 | `tools/check-docs.ps1` | 同上 |
| AC-16 | 模拟器启动冒烟 + 关键页面巡检 | 截图存 `docs/evidence/` |

> **TDD 说明**：本次改动**不引入也不改变可测逻辑**——删除的全部是零调用点的死符号，
> `ReadBookConfig` 的背景清洗行为（唯一有测试覆盖的部分）语义不变。
> 按判据**不强行 TDD**，改为：①全量既有测试通过（AC-13）②结构校验零命中（AC-1~AC-12）③构建与体积对比（AC-14）。

## 数据流与接口变化

**无对外契约变化**。具体：

- **构建依赖**：`app` 模块的 4 条 `implementation` 依赖移除。不影响 `modules/book`、`modules/rhino`。
- **APK 内容**：移除 `assets/bg`（0.98 MB）与 34 个 res 文件（约 28 KB）。R8 `shrinkResources` 已开启，
  但这些资源此前因 `@drawable/` 引用链未断而可能被打包，删除后体积应下降。
- **内部 API**：删除 `ReadBookConfig.getExportConfig()` 与 `deleteDur()`（均为 `ReadBookConfig` 内部成员，
  删除前已确认零调用）、`ReadBookConfig.curBgType()`、`BaseReadBookActivity.showBgTextConfig()`。
- **字符串**：4 个语言包各删 6 条 key（`style_name`、`import_str`、`export_str`、`bg_alpha`、
  `dark_status_icon`、`text_underline`），删后 4 包应仍对齐 1332 条。
- **数据库**：无 schema 变更、无迁移。
- **用户数据**：无影响。`readConfig.json` 与云端 `config.json` 的结构不变。
- **同步**：`ReadBookConfig.import()` 的背景清洗逻辑不变，`contentHash()` 不因此变化，不触发额外上传。

## 边界情况与失败处理

| 情形 | 处理 |
|---|---|
| 漏删某处引用导致编译失败 | 编译期即暴露，属可恢复失败；修复后重跑 |
| `dialog_read_bg_text.xml` 的 ViewBinding 类被别处引用 | 已核查零命中；若构建报错说明核查有漏，须逐个排查 |
| `modules/web` 删除后 `dependabot.yml` 的 npm 段悬空 | 同批删除该段（3 行），不留悬空配置 |
| 删除 `main_bnv.xml` 后 `MainTabRouter` 注释失真 | 同步改写两处注释 |
| 删除 `ic_exit` 后 `view_my_exit_action.xml` 注释指向不存在的图标 | 同步改写该注释 |
| 4 个语言包删除 6 条 key 时漏改某个包 | 门禁不校验语言包对齐；用脚本核对 4 包 key 集合一致 |
| 删除 `cronet.sh` 后人工升级 Cronet 失去版本比对脚本 | 已在 README「构建环境」注明需手工比对版本号；`downloadCronet` 任务本身保留 |
| 升级用户的旧 APK 残留 `assets/bg` | 资源在 APK 内，升级即整体替换，不存在设备侧残留 |

### 回滚方案

全部为文件删除、依赖声明移除与注释/文档改写，**无数据迁移、无 schema 变更、无不可逆副作用**。

- 回滚方式：`git revert <commit>` 即可完整恢复，全部文件从版本库还原。
- 若只想回滚某一部分：`app/build.gradle`、资源、CI、modules/web、死类、README 六组互相独立，
  可按文件粒度 `git checkout <commit> -- <path>` 单独恢复。
- 唯一需注意：`.github/workflows/legado.jks` 属保留项，任何情况下不删（删除会导致 Release 无法签名）。

## 测试方案

沿用仓库既有设施，不引入新框架、不新增测试：

- **全量单元测试**：`.\gradlew.bat :app:testAppDebugUnitTest --console=plain`
  （重点确认 `ReadBookConfigBgCleanupTest` 10 个用例仍通过——它覆盖的 `import()` 与 `initConfigs()`
  清洗逻辑本次不改）
- **结构校验**：`git grep` / `Test-Path` 逐条核对 AC-1~AC-12，输出存
  `docs/evidence/dead-code-sweep-check.txt`
- **构建与体积**：`.\gradlew.bat :app:assembleAppDebug`，记录 APK 字节数前后对比
- **门禁**：`pwsh -NoProfile -File tools/check-docs.ps1`
- **启动冒烟**：模拟器（API 36）安装启动，巡检书架、阅读、搜索、书源、WebDAV 同步入口、朗读、书签、回收站

## 假设与风险

### 假设

- A1：无外部应用或构建流程依赖 `modules/web`（Web 服务已删除，无消费者）。
- A2：`release.yml` / `test.yml` / `cronet.yml` 从未在本仓库成功运行过（条件均指向他人仓库或依赖不存在的文件）。
- A3：`assets/bg` 14 张图在墨水屏版本无任何加载路径（已由零引用 + 唯一的 assets 解码函数零调用双重确认）。
- A4：用户确认删除源码树内 10 个 README（本次对话已确认）。

### 风险

| 风险 | 等级 | 缓解 |
|---|---|---|
| R1 漏删引用导致编译失败 | 低 | 编译期暴露，可恢复；AC-13/AC-14 兜底 |
| R2 误删仍在使用的资源 | 低 | 每个资源已做 `git grep` 二次核查；共享资源（`restore`、4 个图标）已显式列入非目标 |
| R2b 只看文件名判定死资源，遗漏文件内部 id 的引用 | **高（已发生）** | 执行时误删 `main_bnv.xml`，编译暴露后已恢复。补做了「已删资源内部 id 提取 → 引用核查 → 剩余定义来源确认」的全面排查，11 个被引用 id 均有其它定义来源 |
| R3 `.github/workflows/legado.jks` 被误删导致 Release 无法签名 | **高** | AC-5 显式要求其存在；执行时先确认该文件在保留清单内 |
| R4 APK 体积未如预期下降（资源此前已被 R8 裁掉） | 低 | AC-14 只要求「减少」，如实记录实际字节数；`assets/bg` 未被引用故大概率曾被打包 |
| R5 人工升级 Cronet 失去版本比对脚本 | 低 | 已在 README 注明需手工比对；`downloadCronet` 任务保留可用 |
| R6 4 个语言包删 key 后不对齐 | 中 | 用脚本核对 4 包 key 集合一致；这是此前 T-15 已建立的做法 |
| R7 真机行为未验证 | 中 | 墨水屏真机（PKT110）复验列为交付后的建议项，与 `web-service-removal` 的做法一致 |

## 决议

| 时间 | 决议 | 结论 |
|---|---|---|
| 2026-12-09 | `.github/scripts/cronet.sh` 删还是留 | **删除**（用户确认） |
| 2026-12-09 | `.github/workflows/stale.yml` 是否删除 | **删除**（用户确认） |
| 2026-12-09 | 是否改写已归档的 `web-service-removal.md` | **不改写**，本次作为独立规格记录（用户确认） |

## 变更记录

| 时间 | 变化点 | 重新确认结果 |
|---|---|---|
| 2026-12-09 | 初始规格；范围由用户在对话中勾选确定（A 类 + modules/web + CI + 小体量死代码 + 删除源码 README） | 用户批准 |
| 2026-12-09 | `cronet.sh` 与 `stale.yml` 由「推荐保留」改为「删除」 | 用户明确指示删除 |
| 2026-12-09 | 不改写已归档的 `web-service-removal.md` | 用户确认 |
| 2026-12-14 | 执行时发现 `main_bnv.xml` 误判为死资源，编译暴露后已恢复；第 5 组删除项由 3 个 menu 改为 2 个 | 已恢复并补做全面 id 核查，无残留影响 |
| 2026-12-14 | AC-3/AC-5/AC-13 的表述按实际执行结果校正（33 个资源、5 个 workflow、364 用例基线） | 与证据文件一致 |
| 2026-12-14 | 补做 AC-16：模拟器 eink_test 卸载重装，17 个页面巡检全部正常 | AC-16 达成 |
| 2026-12-14 | 追加清理 `LocalConfig` 三个零引用成员与 toml 4 个死依赖别名 + 2 个孤儿版本键 | 用户要求「顺手评估」，评估确认为零引用后执行 |

## 决策记录

- **决策日期**：2026-12-14
- **决策**：按批准范围执行清理，17 条 AC 全部达成（AC-16 于同日补做完成）。
- **理由**：删除项均经零引用核查；`ReadBookConfig` 的背景清洗语义未改动，364 用例 0 失败可证；
  模拟器 17 个页面巡检无崩溃、无 ANR。
- **被放弃的备选**：
  - *保留 `cronet.sh`*：用户明确指示删除，README 已补「升级 Cronet」一节说明需手工比对版本。
  - *保留 `stale.yml`*：用户明确指示删除。
  - *清理 toml 剩余 12 个未引用别名*：与本次删除无因果关系，属上游遗留，按规格第 1 组既定做法保留。
- **未达成的 AC**：无。17 条全部达成。
- **过程中修复的缺陷**：误删 `main_bnv.xml`（详见第 5 组与 R2b），已恢复并补做全面 id 核查。
- **归档后追加的清理**：`LocalConfig.isFirstOpenApp` / `lastBackup` / `lastCheckUpdate` 三个零引用成员，
  以及 `libs.versions.toml` 的 4 个死依赖别名与 2 个孤儿版本键。详见证据文件第十一节。
