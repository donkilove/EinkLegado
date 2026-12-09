# readrecord-time-inflation 验证证据

> 生成：2026-12-09 · 规格：docs/specs/done/readrecord-time-inflation.md · 状态：完成
> 原始输出：readrecord-time-inflation-red.txt、readrecord-time-inflation-green.txt

## AC ↔ 验证映射

| 验收标准 | 做法 | 结果 | 原始输出 |
|---|---|---|---|
| AC-1 基数取本机行而非跨设备求和 | 纯函数 `ReadRecordMerge.baseTimeOf` 3 个用例 + 真实 `resetData` 集成用例 | 通过 | green.txt |
| AC-2 打开书不放大本机行 | 真实 `resetData` + `upReadTime` 后断言库值增量 ≈ 0 | 通过（Red 时为 +50 分钟） | red.txt / green.txt |
| AC-3 `resetData` 重置 `readStartTime` | 真实 `resetData` 后断言 `readStartTime` 已推进到当前 | 通过 | green.txt |
| AC-4 既有跨设备求和展示语义不变 | `ReadRecordMergeTest` 10 个用例 | 通过 | green.txt |

## 真机观测（修复前）

设备 PKT110 / `io.legado.app.release` 3.26.120820，经 `adb` + UI Automator 读取「阅读与记录」页：

| 项 | 数值 |
|---|---|
| 总阅读时间 | **1234天19小时19分钟54秒** |
| 绍宋 | **1197天22小时31分钟9秒** |
| 我有一本冒险者指南 | 36天20小时44分钟13秒 |
| 启示路 | 4分钟15秒 |
| 龙族VI：蚀梦之徒 | 4秒 |
| 序列：吃神者 | 0秒 |

「绍宋」单本占总量 97%，且量级远超正常阅读时长——单本书只可能来自同书多端反复累加，
与放大回路的预测一致。

## Red（失败先行）

命令：`.\gradlew.bat :app:testAppDebugUnitTest --tests "io.legado.app.model.ReadBookReadTimeTest"`
（在未修复的源码上运行）

```
ReadBookReadTimeTest > 对端时长更大时也不被吸收 FAILED
ReadBookReadTimeTest > 打开书后本机行不吸收其它设备时长 FAILED
3 tests completed, 2 failed
```

关键断言：

- 本机 100 分钟 + 对端 50 分钟 → 本机行 9000000ms（=150 分钟），**增量恰为对端时长**。
- 本机 10 分钟 + 对端 999 分钟 → 本机行 60540000ms（≈1009 分钟）。

详见 red.txt，其中还记录了排查三次**假 Green** 的过程（AppConst 未初始化 / androidId 回退 "null" /
断言时机错在 `resetData` 不落库），供后续复用。

## Green（通过）

- 命令：`.\gradlew.bat :app:testAppDebugUnitTest --rerun-tasks`
- 结果：测试类 40，用例 **345**，失败 0，错误 0，跳过 0；BUILD SUCCESSFUL in 1m 18s
- 新增用例：`ReadRecordMergeBaseTimeTest` 8 个（纯 JVM）+ `ReadBookReadTimeTest` 3 个（Robolectric）

文档门禁：`pwsh -NoProfile -File tools/check-docs.ps1` → I1/I2/I3 全部通过，退出码 0。

## 真机复验（修复后）

设备 PKT110（`WWZHIBUKSKCM5LGA`），安装 debug 包 `3.26.120911debug`（覆盖安装，保留原有数据）。

**操作**：启动 → 点开「绍宋」→ 阅读界面 → 左右各滑一次翻页，全程约 20 秒。

**结果**：本机行 `124f021dc401de82` 的「绍宋」：

| 时点 | readTime | 增量 |
|---|---|---|
| 修复前 | 2,557,156,515 ms | — |
| 打开书并翻页后 | 2,557,177,352 ms | **+20,837 ms（20.8 秒）** |

增量与真实操作时长一致，**未吸收其它设备时长**。对照 Red 证据（旧代码下增量恰等于对端时长），
修复在真机上确认生效。

**修复前的库内分布**（同一次导出，证明膨胀真实存在）：

| deviceId | 绍宋 readTime | 换算 |
|---|---|---|
| `21b86dbd9a329840` | 74,047,880,605 | 857 天 |
| `0000000000000000` | 3,333,596,040 | 38 天 |
| `124f021dc401de82` | 2,557,156,515 | 29 天 |
| `1d26259dcbeafc45` | — | （无该书行） |

三行合计 925 天。若缺陷仍在，本机行基数会被写成该合计值再累加；修复后仅 +20.8 秒。

**过程中需记录的两个观测**：

1. `adb shell settings get secure android_id` 返回 `66d05ea38d9c2baf`，而应用内
   `AppConst.androidId` 取到的是 `124f021dc401de82`——该 ROM 对 ANDROID_ID 做了按应用隔离。
   排查时曾据此找错行，误判为「写入失败」。后续验证一律以库内 `lastRead` 时间戳定位本机行。
2. 测试期间 `21b86dbd` 的绍宋由 74,047,880,605 变为 97,611,116,574（+272 天），
   其 `lastRead` 为 10:45:01，**早于**本次安装（11:43），且该机未配置 WebDAV 服务器。
   该变化与本修复无关，具体来源未查清，如实记录。

## 未达成 / 主动放弃

**历史膨胀数据未订正** —— 用户于 2026-12-09 明确选择「只修代码，历史数据保留现状」，
并在真机验证后再次确认「不用订正」。因此修复后：

- 总阅读时间仍显示约 1234 天；
- 「绍宋」仍显示 1197 天。

这不是遗漏，是已确认的取舍。若要订正，需另行授权（涉及写库，属高风险操作）。

## 残余风险与后续

1. **历史数据订正入口缺失**：若用户日后想修正「绍宋」等单本数值，目前只能手动「清除」整条记录
   （会丢失该书全部时长），没有「改为指定值」的功能。
2. **`ReadRecordDao.getReadTime(bookName)` 保留未删**：它是求和版本，仍被 `ReadRecordMergeTest`
   用作「展示层求和正确」的断言对象。本次未删，避免扩大改动面；但它已不再用于累加基数，
   后续若有人误用会重现同类缺陷，建议加注释或改名。
3. **`getReadTime(androidId, bookName)` 仍无生产调用点**：本次改用 `ReadRecordMerge.baseTimeOf`
   （走内存列表），该 DAO 重载依旧只被测试使用。两条路径语义一致，但存在冗余。
