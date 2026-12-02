# eink-zero-animation 验证证据

> 生成：2026-12-02 · 规格：docs/specs/eink-zero-animation.md · 状态：完成
> 原始输出：eink-zero-animation-check.txt

## AC ↔ 验证映射

| 验收标准 | 做法 | 结果 | 原始输出 |
|---|---|---|---|
| AC-1（静态清零核查） | grep 清零 `windowAnimations=0` / `sDurationScale` / `overrideActivityTransition(0,0)` + Manifest/styles 核查 | 通过 | `eink-zero-animation-check.txt` |
| AC-2（Activity 转场与 API 33/34 兼容） | `EinkZeroAnimationRobolectricTest` 双 SDK（API 33 + 34）启停与 `FLAG_ACTIVITY_NO_ANIMATION` 校验 | 通过 | `eink-zero-animation-check.txt` |
| AC-3（无动画控件行为正确） | `EinkZeroAnimationRobolectricTest` 验证 `NoAnimTabLayout`、`NoAnimSwitchCompat`/`CheckBox`/`RadioButton` 与 `RefreshProgressBar` 零循环重绘 | 通过 | `eink-zero-animation-check.txt` |
| AC-4（弹窗与页内菜单零动画） | `EinkZeroAnimationRobolectricTest` 验证 `AlertDialog` 使用 `Style.NoAnimation` 与 `EinkPopupMenu` 同窗口 Overlay 瞬现/关闭 | 通过 | `eink-zero-animation-check.txt` |
| AC-5（真机实测与全量门禁） | 208 单测全绿 + Debug APK 安装 PKT110 实测（0 崩溃）+ `tools/check-docs.ps1` | 通过 | `eink-zero-animation-1-shelf.png` |

## Red（失败先行）

- 审计直接复现 4 类现存动画根因：`ValueAnimator.sDurationScale` 在 Android 9+ 被屏蔽、`Style.NoAnimation` 缺失 Activity 转场属性与空 `<set/>`、`windowAnimations = 0` 语义反向、`RefreshProgressBar.onDraw` 无限循环 `invalidate()`。

## Green（通过）

- 命令：`.\gradlew.bat :app:testAppDebugUnitTest :app:assembleAppDebug --console=plain`（通过 208 / 失败 0 / 共 208）
- 命令：`pwsh -NoProfile -File tools/check-docs.ps1`（退出码 0）

## 未达成 / 主动放弃

无。

## 残余风险与后续

- 彩色手机（ColorOS 等）桌面进出 App 缩放动画与系统软键盘升降动画由系统窗口管理器控制，属操作系统级行为，需在墨水屏系统或手机「开发者选项」关闭系统动画缩放才能彻底消失。
