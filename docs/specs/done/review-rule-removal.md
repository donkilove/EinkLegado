# 移除 `ruleReview` 死链（review-rule-removal）

> 状态：done · 日期：2026-12-15（归档 2026-12-15）

## 目标

移除段评（`ruleReview`）功能在本分支的残留死代码：数据模型、序列化、渲染列、书源编辑页注释区与词条。

已确认的事实（2026-12-15 调查）：

- 用户书源「🍅大灰狼聚合5.9.30」的 `ruleReview` 存的是 `"null"`，**书源不用它**；它用正文内 SVG 图片 + 点击回调（`showCmt` / `showFanqieComment`）。
- 公开书源无人使用 `ruleReview`——起点、番茄、pocketbase 均为空对象或无该字段。
- `stringToReviewRule()` 恒返回 `null`、`reviewRuleToString()` 恒返回 `"null"`（本分支的桩），**规则存不进也读不出**。
- `ReviewColumn` 唯一构造点已被注释（`TextChapterLayout.kt:1220`），从不实例化。
- `BookChapterReview` 未注册为 Room 实体、零引用。
- 8~11 条段评字符串仅被注释代码引用，`values` 包中已被 `values-english-and-locale-gaps` 清过一部分。

**结论：这段代码不可达，删除不影响任何现行能力。**

## 范围与非目标

### 范围内（删除）

**数据模型与序列化**

| 文件 | 删除内容 |
|---|---|
| `app/src/main/java/io/legado/app/data/entities/rule/ReviewRule.kt` | 整个文件（10 字段 data class + jsonDeserializer） |
| `app/src/main/java/io/legado/app/data/entities/BookChapterReview.kt` | 整个文件（未注册 Room 实体、零引用） |
| `app/src/main/java/io/legado/app/data/entities/BookSource.kt` | `ruleReview` 字段（97 行）、`import ReviewRule`（16 行）、`stringToReviewRule` / `reviewRuleToString` 两个桩（308-311 行）、被注释的 `getReviewRule()`（155-160 行） |
| `app/src/main/java/io/legado/app/utils/GsonExtensions.kt` | `registerTypeAdapter(ReviewRule::class.java, ...)`（49 行）+ `import ReviewRule`（18 行） |

**渲染**

| 文件 | 删除内容 |
|---|---|
| `app/src/main/java/io/legado/app/ui/book/read/page/entities/column/ReviewColumn.kt` | 整个文件 |
| `app/src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt` | 192 行的 `is ReviewColumn` 分支（仅 toast「Button Pressed!」）+ `import ReviewColumn`（23 行） |
| `app/src/main/java/io/legado/app/ui/book/read/page/provider/ChapterProvider.kt` | `reviewPaint`（130 行）、被注释的初始化（181-183 行）、`reviewStr` / `reviewChar`（41-42 行） |
| `app/src/main/java/io/legado/app/ui/book/read/page/provider/TextChapterLayout.kt` | 与 `reviewStr` / `reviewChar` 相关的分支与导入（51、65、89、284、426、1208、1219-1225 行） |
| `app/src/main/java/io/legado/app/utils/PaintExtensions.kt` | `getTextWidthsCompat` 里的 `reviewChar` 特判（20-43 行） |

**书源编辑页与词条**

| 文件 | 删除内容 |
|---|---|
| `app/src/main/java/io/legado/app/ui/book/source/edit/BookSourceEditActivity.kt` | 被注释的段评配置区（`reviewEntities` 79 行、`6 -> reviewEntities` 276 行、`upSourceView` 的 6 个 EditEntity 395-408 行、`getSource` 的 reviewRule 组装 430+、588-609、615 行） |
| `app/src/main/res/values*/strings.xml` | `rule_review_url`、`rule_review_content`、`rule_review_quote`、`review_vote_up`、`review_vote_down`、`post_review_url`、`delete_review_url`、`rule_avatar`、`rule_post_time`、`post_quote_url`、`review`（4 个语言包各 7~11 条） |

**数据库**

| 文件 | 删除内容 |
|---|---|
| `app/src/main/java/io/legado/app/data/DatabaseMigrations.kt` | 新增 `Migration_91_92`：`@DeleteColumn(tableName = "book_sources", columnName = "ruleReview")` |
| `app/src/main/java/io/legado/app/data/AppDatabase.kt` | `version = 91` → `92`；`autoMigrations` 末尾加 `AutoMigration(from = 91, to = 92, spec = ...)` |
| `app/schemas/io.legado.app.data.AppDatabase/92.json` | 新生成的 schema（构建产物） |

### 非目标（不碰）

- **不动 `ruleReview` 在旧版本里写入的数据**——那只是 `"null"`，无意义；删列自然丢弃。
- **不做 `ruleReview` 的替代实现**（如移植 LegadoTeam 的 30 字段 `ReviewRuleParser`）——公开书源不用，将来需要再说。
- **不动** `chapters.reviewImg` 列（v84→v85 已删）与 `enabledReview` 列（v64→v65 已删）—— 二者已不在实体中。
- **不动** `BookChapterReview` 之外的阅读/段评相关逻辑（如 `RuleBigDataHelp` 里的其他规则）。

## 验收标准

- **AC-1**：`ReviewRule.kt`、`BookChapterReview.kt`、`ReviewColumn.kt` 三个文件被删除；全仓 `git grep -n "ReviewRule\|BookChapterReview\|ReviewColumn"` 无结果。
- **AC-2**：`BookSource.kt` 不再含 `ruleReview` 字段与 `stringToReviewRule` / `reviewRuleToString` / `getReviewRule` 符号；`git grep -n "ruleReview"` 无结果（除迁移与 schema 文件）。
- **AC-3**：`git grep -n "reviewPaint\|reviewStr\|reviewChar\|getTextWidthsCompat"` 中段评相关部分已清除；`PaintExtensions.kt` 的 `getTextWidthsCompat` 若只剩 `reviewChar` 特判则整个函数/文件一并删除。
- **AC-4**：`BookSourceEditActivity.kt` 中段评注释区清除，全仓无 `rule_review_*` / `review_vote_*` / `post_review_url` / `delete_review_url` 引用。
- **AC-5**：数据库 schema 升级到 v92；`book_sources` 表不再有 `ruleReview` 列；`AutoMigration(91→92)` 注册在 `AppDatabase.autoMigrations`。
- **AC-6**：`app/schemas/io.legado.app.data.AppDatabase/92.json` 生成，字段列表无 `ruleReview`。
- **AC-7**：`.\gradlew.bat :app:testAppDebugUnitTest` 全量通过（基线 369 用例 0 失败）。
- **AC-8**：`pwsh -NoProfile -File tools/check-docs.ps1` 通过（文档门禁）。
- **AC-9**：既有单元测试不被破坏（尤其 `GsonExtensions` 相关、数据库迁移相关）。

## 验收标准 ↔ 测试用例映射

| 验收标准 | 验证方式 | 位置 |
|---|---|---|
| AC-1、AC-2、AC-3、AC-4 | `git grep` 核查输出 | `docs/evidence/review-rule-removal-check.txt` |
| AC-5、AC-6 | 构建产出 + schema 比对 | `docs/evidence/review-rule-removal-check.txt` |
| AC-7 | `.\gradlew.bat :app:testAppDebugUnitTest` 输出 | `docs/evidence/review-rule-removal-check.txt` |
| AC-8 | `check-docs.ps1` 输出 | `docs/evidence/review-rule-removal-check.txt` |
| AC-9 | 同上测试输出 | 同上 |

> 本任务**无新增可测逻辑**（纯删除死代码 + 一次 schema 迁移断言），**不走 TDD 的 Red→Green**，改用结构校验 + 既有测试。数据库迁移的可测性：`DatabaseMigrations` 目前无单测（历史已确认），本任务不新增。

## 数据流与接口变化

- **`BookSource.ruleReview` 字段删除**：数据库列 `book_sources.ruleReview` 随迁移删除。旧书源 JSON 里若含 `ruleReview`，反序列化时被忽略（Gson 未知字段默认跳过）。
- **`GitHub` 上导入的老书源 JSON**：不再保留 `ruleReview` 字段（本来也是 `"null"`）。
- **`GsonExtensions`**：`registerTypeAdapter(ReviewRule::class.java, ...)` 移除。`INITIAL_GSON` 的其他 adapter 不受影响。
- **不涉及**任何公共 API（CLI / 库接口 / 序列化格式变化对用户不可见——`ruleReview` 在导入导出里本就无意义）。

## 边界情况与失败处理

1. **老版本升级**：v91 数据库升级到 v92 时执行 `ALTER TABLE book_sources DROP COLUMN ruleReview`（Room 的 `@DeleteColumn` 在 API 33+ 用 DROP COLUMN，低版本走重建表）。`ruleReview` 列内容全是 `"null"`，丢弃无损失。
2. **全新安装**：schema 92 里本就没有该列，迁移不执行。
3. **`ruleReview` 字段存在的用户书源**：UI/导出不再显示它；`bookSourceDao` 的读写不受影响。
4. **`getTextWidthsCompat` 删除**：需确认唯一调用点（`TextChapterLayout.kt:914`）不依赖它的其他行为——若函数只做 `reviewChar` 特判，删除后改为直接调用系统方法或保留空实现。

## 测试方案

- 框架：沿用仓库既有 JUnit4 + Robolectric（`app/src/test/java/...`）。
- 运行命令：`.\gradlew.bat :app:testAppDebugUnitTest`（环境：`JAVA_HOME` = JDK 17，`GRADLE_USER_HOME` = `D:\gradle-home`）。
- 结构校验：`git grep` 关键字核查 + `pwsh -NoProfile -File tools/check-docs.ps1`。
- 数据库迁移：靠 Room 的 schema 校验（`app/schemas/.../92.json` 由构建生成）保证列确实删除；迁移本身无单测（仓库现状，见 `docs/evidence/dao-testable-verify.md`）。

## 假设与风险

**假设**：
1. 公开书源无人使用 `ruleReview`（依据：2026-12-15 调查）。
2. 用户书源 `ruleReview` 为 `"null"`，删列无数据损失。

**风险与回滚**：

| 风险 | 等级 | 说明 | 回滚 |
|---|---|---|---|
| 数据库迁移失败（升级崩溃） | M | Room 的 `@DeleteColumn` 在不同 API 版本行为不同 | 回滚提交即可；已发布版本的数据库在迁移失败时 Room 会抛 `IllegalStateException`，需保证签名迁移正确 |
| 老书源导入丢失 `ruleReview` | 低 | 该字段内容为 `"null"`，无意义 | 无影响 |
| 破坏未知引用 | 低 | `git grep` 已核实全仓仅上述引用 | 回滚提交 |
| `getTextWidthsCompat` 删除影响排版宽度 | 低 | 需确认它只处理 `reviewChar` | 若存疑则保留文件只删特判 |

**回滚方案**：本任务是一次提交（或一组按文件分组的提交），`git revert <commit>` 即可完整回滚。数据库删除列不可逆——但该列数据无意义（`"null"`），丢无损失。若担心，可先备份 `book_sources` 表。

## 变更记录

- 2026-12-15：初稿（L 档）。用户要求「既然没用那不如删掉」。

## 决策记录（完成后追加）

- 决策日期：2026-12-15
- 决策：整条 uleReview 链路删除（数据模型 + 渲染死代码 + 编辑页注释区 + 词条 + 数据库列）
- 理由：用户「既然没用那不如删掉」。调查确认整条链路不可达：stringToReviewRule() 恒返回 
ull、eviewRuleToString() 恒返回 "null"；ReviewRule / BookChapterReview / ReviewColumn 零引用；BookSourceEditActivity 段评区整段注释；公开书源无人使用 uleReview。
- 被放弃的备选：①只删纯死代码、保留数据库列（未采纳：列内容全是 "null"，留着只会误导后人）②移植 LegadoTeam 的 30 字段 ReviewRuleParser（未采纳：公开书源不用它）
- 未达成的 AC：无
- 额外发现并一并清理：menu_enable_review 菜单项（isible="false"）、cb_is_enable_review（isibility="gone"）、AppConfig.enableReview、PreferKey.enableReview —— 它们是段评功能的隐藏 UI 入口与开关，同属死链
- 实现注意：TextChapterLayout 的 "TEXT" 与 "text" 分支原本都做同样的事（占位字符 + ImageColumn），只是 "TEXT" 用了 eviewChar；合并为共用 srcReplaceChar；ddCharToLine 的 isLineEnd 参数因唯一使用者是已删的 ReviewColumn 分支而一并移除；PaintExtensions.getTextWidthsCompat 去掉 eviewCharWidth 参数（保留 Android 15 letterSpacing 适配）
- 验证：编译通过、全量 369 用例 0 失败、schema v92 不含 uleReview、文档门禁通过（证据见 docs/evidence/review-rule-removal.verify.md）
