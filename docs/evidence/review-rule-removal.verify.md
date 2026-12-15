# `ruleReview` 死链移除验证证据

> 生成：2026-12-15 · 规格：docs/specs/review-rule-removal.md · 状态：完成
> 原始输出：`review-rule-removal-check.txt`

## AC ↔ 验证映射

| 验收标准 | 做法 | 结果 | 原始输出 |
|---|---|---|---|
| AC-1 删 3 个文件 | `git status` + `git grep` | 3 文件已删除，全仓 grep 无结果 | `review-rule-removal-check.txt` §AC-1 |
| AC-2 `BookSource` 无 `ruleReview` | `git grep` | 仅迁移代码提及（有意保留） | 同上 |
| AC-3 渲染死代码清除 | `git grep` | `reviewPaint`/`reviewStr`/`reviewChar` 清零 | 同上 |
| AC-4 编辑页注释区与字符串 | `git grep` | `reviewEntities` 清零；11 条字符串 4 包全删 | 同上 |
| AC-5/6 schema v92 | 构建生成 `92.json` | 已生成，不含 `ruleReview` | 同上 |
| AC-7 全量测试 | `:app:testAppDebugUnitTest` | **369 用例 0 失败**（基线一致） | 同上 |
| AC-8 文档门禁 | `check-docs.ps1` | 通过（68 .md / 1997 文件） | 同上 |
| AC-9 既有测试不破坏 | 同 AC-7 | 0 失败 | 同上 |

## 无 TDD 的理由

本任务**无新增可测逻辑**：纯删除死代码 + 一次声明式 schema 迁移（`@DeleteColumn` 由 Room 在构建期校验 schema 一致性）。按 persona「SDD→TDD」，改为结构校验（`git grep`）+ 既有 369 用例回归。

数据库迁移本身无单测——仓库现状（历史已确认，见 `dao-testable-verify.md`）；本轮由 Room 的 schema 校验（`92.json` 由构建生成并与实体比对）保证列确实被删。

## 变更明细

| 文件 | 改动 |
|---|---|
| `ReviewRule.kt` / `BookChapterReview.kt` / `ReviewColumn.kt` | 整个文件删除 |
| `BookSource.kt` | 删 `ruleReview` 字段、import、`stringToReviewRule` / `reviewRuleToString` 桩、注释的 `getReviewRule` |
| `GsonExtensions.kt` | 删 `ReviewRule` adapter 注册与 import |
| `ContentTextView.kt` | 删 `is ReviewColumn` 分支与 import |
| `ChapterProvider.kt` | 删 `reviewPaint`、`reviewStr`、`reviewChar`、注释的初始化 |
| `TextChapterLayout.kt` | 删 `reviewChar`/`reviewStr` 引用；`"TEXT"` 与 `"text"` 分支合并（都走 `srcReplaceChar`）；`addCharToLine` 去掉已无用的 `isLineEnd` 参数 |
| `PaintExtensions.kt` | `getTextWidthsCompat` 去掉 `reviewCharWidth` 参数与 `lastReview` 分支（保留 Android 15 letterSpacing 适配） |
| `BookSourceEditActivity.kt` | 删段评注释区（`reviewEntities`、6 个 EditEntity、`reviewRule` 组装） |
| `ReadBookActivity.kt` | 删 `menu_enable_review` 注释分支 |
| `AppConfig.kt` | 删 `enableReview` 属性 |
| `PreferKey.kt` | 删 `enableReview` 常量 |
| `activity_book_source_edit.xml` | 删隐藏的 `cb_is_enable_review`（`visibility="gone"`） |
| `book_read.xml` | 删 `menu_enable_review` 菜单项（`visible="false"`） |
| 4 个语言包 `strings.xml` | 删 11 条段评字符串（各包相同 11 条） |
| `AppDatabase.kt` | `version = 91` → `92`；新增 `AutoMigration(from = 91, to = 92, spec = DatabaseMigrations.Migration_91_92::class)` |
| `DatabaseMigrations.kt` | 新增 `Migration_91_92`（`@DeleteColumn(tableName = "book_sources", columnName = "ruleReview")`） |
| `app/schemas/.../92.json` | 新 schema（构建生成），不含 `ruleReview` |

## 未达成 / 主动放弃

无。

## 残余风险与后续

- **数据库删列不可逆**：`book_sources.ruleReview` 列随 v91→v92 迁移删除。列中历史内容只能是 `"null"`（本分支桩的返回值），删除无数据损失。
- **未在真机/模拟器上安装验证**：本轮只有编译 + 全量单测 + schema 校验，没有安装运行。若要真机验证，安装后首次启动会触发 v91→v92 迁移。
- 老书源 JSON 若含 `ruleReview` 字段，导入时被 Gson 忽略（未知字段跳过）。
