# pager-variable-height-pages 验证证据

> 生成：2026-12-09 · 规格：docs/specs/pager-variable-height-pages.md · 状态：完成
> 原始输出：pager-variable-height-pages-red.txt / green.txt

## AC ↔ 验证映射

| 验收标准 | 做法 | 结果 | 证据 |
|---|---|---|---|
| AC-1 总页数翻页中恒定 | `PaginatorPageCountStabilityTest` 12 用例 | 通过 | green |
| AC-2 关于页首末页 M 相同 | 模拟器逐页截图：`1 / 2` → `2 / 2` | 通过 | about-page-paging-1/2 |
| AC-3 末页无空页、不能后翻 | 末页再左滑仍停在 `2 / 2` | 通过 | about-page-paging-3 |
| AC-4 每页不溢出 | 目视：卡片完整、脚注可见 | 通过 | about-page-paging-2 |
| AC-5 既有 23 个 PaginatorTest | 全量回归 | 通过 | green |
| AC-6 等高模式行为不变 | 书架实测 4 本完整、单页隐藏翻页栏 | 通过 | about-page-paging-4 |
| AC-7 搜索/换源翻页正常 | **未界面级实测**（见残余风险） | 部分 | — |

## Red（失败先行）

探针 `PaginatorPageCountProbeTest` 精确复现真机现象：

```
PROBE pageCount: page1=3 page2=2
java.lang.AssertionError: 总页数应在翻页过程中保持稳定 expected:<3> but was:<2>
```

正式用例 `PaginatorPageCountStabilityTest`（12 个）在实现前编译失败：
`Unresolved reference 'setPageSizes'`（10 处）。

详见 red.txt，其中还记录了三种估算方案的失败推演，以及
`MeasureSpec.UNSPECIFIED` 前提验证的实测数据。

## Green（通过）

- `.\gradlew.bat :app:testAppDebugUnitTest --rerun-tasks`
- 测试类 42 / 用例 364 / 失败 0 / 错误 0 / 跳过 0
- 新增 12 个用例：`PaginatorPageCountStabilityTest`
- 文档门禁：I1/I2/I3 通过

## 实现要点

1. `Paginator` 新增 `pageSizes: List<Int>?` 与 `setPageSizes(sizes)`：
   非 null 时完全取代逐页估算，`pageCount` 与每页内容恒定。
2. `EinkPager` 变高模式改用 `computeAllPageSizes()`：用 `MeasureSpec.UNSPECIFIED`
   强制测量探测切片内全部条目的真实高度，一次算出每页条数。
3. 强制测量失败时回退到原逐页逻辑（行为等同修复前，不崩溃）。

## 未达成 / 主动放弃

**AC-7 未做界面级实测**：`SearchFragment` 与 `ChangeBookSourceDialog` 同为变高模式，
受本次改动影响。两者的翻页逻辑由 `PaginatorTest` 既有 23 个用例覆盖（含
`各页可以有不同的条数`、`moveBy 越界时返回 null`），但未在模拟器上逐一翻页验证。

## 残余风险与后续

1. **强制测量的性能**：搜索结果可能上百条，`computeAllPageSizes` 会为前 40 条
   （`PROBE_LIMIT`）各创建并测量一次 ViewHolder。仅在首帧发生一次，但未做性能实测。
2. **`SearchFragment` 条目高度差异小**：其条目由 `maxLines` 限制，高度差通常 1–2 行，
   修复前后表现应无差异；但 `setPageSizes` 现在会锁定边界，若搜索中途追加结果，
   依赖 `setAll` 重置边界（已实现，见用例 `setAll 重置后一次性边界失效`）。
3. **真机未复验**：全部验证在模拟器完成。
