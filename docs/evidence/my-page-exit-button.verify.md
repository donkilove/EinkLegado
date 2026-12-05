# 「退出」移至「我的」页右上角文字按钮验证（my-page-exit-button）

> 依据：docs/specs/my-page-exit-button.md · 日期：2026-12-05
> 状态：AC-1~AC-5 全部通过（含真机 PKT110 实测）

## 变更摘要

| 文件 | 变更 |
|---|---|
| `res/layout/view_my_exit_action.xml` | 新增，样式对齐书架「同步」按钮 |
| `res/menu/main_my.xml` | 新增 `menu_exit` 项（`actionLayout` + `showAsAction="always"`） |
| `MyFragment.kt` | 挂 actionView 点击回调、新增 `confirmExit()`、移除 `"exit"` 分支 |
| `res/xml/pref_main.xml` | 从 `myOtherScreen` 删除 `exit` 的 `Preference` |
| 4 个 `strings.xml` | 新增 `exit_confirm`；修正 `my_read_about_s`（去掉「退出」） |

未删除 `@string/exit`（6 个编辑页仍依赖）与 `@drawable/ic_exit`（共享资源）。

## 真机验证（PKT110，1216×2640）

设备 `WWZHIBUKSKCM5LGA`，`io.legado.app.debug` 3.26.120517debug。

### 发现并修复的缺陷：按钮右边框被屏幕边缘裁掉

首版实现直接照搬书架「同步」按钮的 `layout_marginEnd="6dp"`，真机截图显示**右侧 1dp 边框贴到屏幕边缘被裁掉**。

根因对比：

| 页面 | 按钮 bounds | 右侧剩余 | 原因 |
|---|---|---|---|
| 书架「同步」 | `[908,184][1076,282]` | 140px（⋮ 菜单占位） | 右边还有「⋮」更多选项 |
| 我的「退出」（首版） | `[1048,184][1216,282]` | **0px** | 本页 menu 只有一项，被推到最右，`marginEnd` 不生效 |

**修法**：边框画在 TextView 自身上，不能用 `padding`（会把边框一起推走）。改为外包一层 `FrameLayout` 提供 `paddingEnd="16dp"`。

修复后 bounds：`[992,184][1160,282]`，**右边距 56px**，边框完整。

### AC-1：按钮渲染与根页布局

`uiautomator dump` 提取：

```
tv_exit_action bounds=[992,184][1160,282]   右边距=56px
```

截图确认：按钮完整显示、白底 1dp 黑框、样式与书架「同步」一致；根页 5 项次序不变、一屏可见无翻页条。

### AC-2：确认对话框

点击按钮后 `uiautomator dump` 提取对话框内容：

```
退出            ← 标题（复用 @string/exit）
确定退出应用？   ← 消息（新增 exit_confirm）
否
是
```

截图确认符合「现代文库风」：宋体标题、1dp 黑框、无灰暗蒙层、次按钮白底细框 / 主按钮实心黑底。

**点「否」**：进程存活（PID 20004），回到「我的」页，对话框关闭 —— 符合预期。

**点「是」**：`dumpsys activity activities` 显示我们的 `MainActivity` 已从栈中移除，前台切到其他应用（`com.deepseek.chat`）。进程仍存活属正常 —— `activity?.finish()` 只关闭 Activity，不杀进程。

### AC-3：二级页只剩 3 项

进入「阅读与关于」后 `uiautomator dump`：

```
阅读与关于
退出        ← 顶栏按钮，非列表项
书签 / 所有书签
阅读记录 / 阅读时间记录
关于
```

列表项只剩书签、阅读记录、关于三项；`pref_main.xml` 中 `android:key="exit"` 零命中、`MyFragment` 中 `"exit"` 分支零命中。

### AC-4：字符串

| 语言包 | `exit_confirm` | `my_read_about_s`（已去掉「退出」） |
|---|---|---|
| `values` | `Exit the app?` | `Bookmarks, reading records, about` |
| `values-zh` | `确定退出应用？` | `书签、阅读记录、关于` |
| `values-zh-rTW` | `確定退出應用程式？` | `書籤、閱讀記錄、關於` |
| `values-zh-rHK` | `確定退出應用程式？` | `書籤、閱讀記錄、關於` |

`@string/exit` 四语言均保留（6 个编辑页依赖）。

### AC-5：构建与稳定性

```
$ gradlew :app:assembleAppDebug
BUILD SUCCESSFUL in 10s
```

真机全程 `FATAL EXCEPTION` 零命中；重启应用后按钮位置与内容一致。

## 证据截图

- [my-page-exit-button-1-button.png](my-page-exit-button-1-button.png)：修复后「我的」页，右上角「退出」按钮边框完整、右侧留白 56px；副标题已改为「书签、阅读记录、关于」
- [my-page-exit-button-2-confirm.png](my-page-exit-button-2-confirm.png)：退出确认对话框，宋体标题、1dp 黑框、无灰暗蒙层、主次按钮层级分明
- [my-page-exit-button-3-subpage.png](my-page-exit-button-3-subpage.png)：「阅读与关于」二级页，列表只剩书签、阅读记录、关于三项

## 未覆盖项与残余风险

- **夜间模式未验证**：`bg_eink_button_outline` 在夜间反白是否正确未实测（书架「同步」按钮已验证同一 drawable，风险低）。
- **确认对话框文案**为人工翻译，繁中按 tw/hk 习惯区分（「應用程式」），未经母语校对。
- **未验证 Release 版**（本次改动含 Kotlin 代码，但无反射依赖，R8 风险低）。
- **`@drawable/ic_exit` 仍保留**：删除 `exit` 的 Preference 后该图标在本页不再使用，但属共享资源，未删以免误伤。
- **`TitleBar` 的 EInk overflow 接管逻辑**未对本页 `actionLayout` 产生干扰（已实测确认按钮正常渲染）。
