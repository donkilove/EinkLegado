# 补齐英文包与繁中缺口验证（values-english-and-locale-gaps）

> 依据：docs/specs/values-english-and-locale-gaps.md · 日期：2026-12-05
> 状态：AC-1/AC-2/AC-3/AC-5 通过；**AC-4（真机三语）因设备锁屏未完成**

## 变更摘要

| 语言包 | 变更 | 条目数 |
|---|---|---|
| `values` | 149 条中文 → 英文；删除 34 条零引用死条目 | 1376 → **1342** |
| `values-zh` | 回填 83 条中文；修正 1 条英文残留；删除 12 条死条目 | 1271 → **1342** |
| `values-zh-rTW` | 补 76 + 97 条繁体译文；修正 1 条；删除 11 条死条目 | 1180 → **1342** |
| `values-zh-rHK` | 补 77 + 96 条繁体译文；修正 14 条英文残留；删除 11 条死条目 | 1180 → **1342** |

**四个语言包最终条目数完全一致（1342），key 集合完全对齐。**

未改动任何 Kotlin / Java 代码。

## 调查阶段的关键修正

### 引用扫描必须同时匹配两种写法

初版扫描只查 `R.string.X`（Kotlin/Java），得出「48 条需翻译、135 条零引用」的**错误结论**。修正为同时匹配 `R.string.X` 与 `@string/X`（XML 布局）后才是正确的 149 / 34：

| 扫描范围 | 命中数 |
|---|---|
| `app/src/main/java`（`R.string.X`） | 48 |
| `app/src/main/res`（`@string/X`） | 110 |
| `app/src/main/assets` | 0 |
| `modules` | 0 |
| **合计（去重）** | **149** |

### 繁中实际缺 173 条，不是 76 条

初版统计只算了「`values` 中值为拉丁」的 76 条。实际执行时发现：把 `values` 的 149 条改成英文后，繁中**新缺 97 条**（它们原本在 `values` 是中文、繁中缺失，现在 `values` 变英文了）。

故繁中需补 = 76（原有）+ 97（新缺）= **173 条**，tw/hk 各一份。

### 删除与回填的重叠陷阱

34 条待删条目中有 **22 条同时在 `values-zh` 缺失清单里**（既零引用、简中又缺）。处理方式：从 `values` 删除后，简中也不回填 —— 它们零引用，功能已移除。

## 静态验证（脚本化，全部通过）

### AC-1：`values` 无汉字

```
values 条目数: 1342
值含汉字的条目数: 0
```

### AC-2：`values-zh` 覆盖 `values` 全部 key

```
相对 values 缺失: 0
```

### AC-3：繁中覆盖 + 无英文残留

```
values-zh-rTW: 相对 values 缺失 0，包内纯拉丁残留 0
values-zh-rHK: 相对 values 缺失 0，包内纯拉丁残留 0
```

「纯拉丁残留」判定已排除专有名词与占位符（`EinkLegado`、`LegadoPlus`、`CookieJar`、`WebDAV`、`TTS`、`WeChat`、`GitHub`、各 `xxxJs` 规则标识等）。

### 死条目彻底删除

```
values: 仍存在 0
values-zh: 仍存在 0
values-zh-rTW: 仍存在 0
values-zh-rHK: 仍存在 0
```

### 占位符完整性

翻译后的 `values` 与 `values-zh` 逐条比对 `%s` / `%d` / `%1$d` 占位符：**不匹配 0 条**。`\n` 与 `%%` 转义亦全部一致。

### XML 良构性与重复 key

四个文件均 `<resources>` / `</resources>` 各 1 个、重复 key 0 个。

## AC-5：构建与单测

```
$ gradlew :app:testAppDebugUnitTest :app:assembleAppDebug --console=plain
BUILD SUCCESSFUL in 45s
suites=32 tests=286 failures=0 errors=0
```

安装后启动无崩溃、无 `Resources$NotFoundException`。

## 附带修复的既有英文残留

`values-zh-rHK` 原本有 14 条值是英文（本次调查才发现，非翻译引入）：

```
menu_backup=Home → 備份
menu_send=Send → 傳送
version_name=Version %s → 版本 %s
tts=TTS → 語音合成
wechat=WeChat → 微信
rss_source_empty=Empty now! → 目前是空的！
end=end → 結束
upload_book_success=Upload Success → 上傳成功
upload_book_fail=Upload Fail → 上傳失敗
download_book_success=Download Success → 下載成功
download_book_fail=Download Fail → 下載失敗
upload_to_remote=Upload → 上傳
rule_web_js=WebViewJs(webJs) → WebViewJs（webJs）
auto_save_cookie=CookieJar（保持，專有名詞）
```

`values-zh` 原本有 `menu_backup=Home`，已改为「备份」。

## 未完成项

### AC-4：真机三语验证（未完成）

设备 `WWZHIBUKSKCM5LGA`（PKT110）在验证期间屏幕进入休眠锁屏（`mWakefulness=Dozing`、`isKeyguardShowing=true`），`uiautomator dump` 只能读到锁屏时钟，**无法完成界面核对**。

已完成的部分：
- APK 安装成功（`legado_app_3.26.120517.apk`）
- 启动后**无崩溃**（`FATAL EXCEPTION` 零命中）、**无资源缺失**
- 286 用例 0 失败

**待补**：解锁设备后核对简/繁/英三语界面，重点为「我的」页、设置页、书架、搜索页。

## 未覆盖项与残余风险

- **真机三语未核对**（见上）。静态验证已覆盖「无对方语言混入」，但**界面排版**（如英文长文案折行、按钮溢出）未实测。
- **翻译质量未经母语校对**：149 条英文、173×2 条繁体均为人工翻译。繁中已按 tw/hk 用词习惯区分（如「軟體/軟件」、「設定/設置」、「回收桶/回收筒」、「網路/網絡」、「快取」等），但未请母语者核对。
- **34 条删除的运行时风险**：已做全仓库静态引用 + `getIdentifier()` 动态查找核查（零命中），但无法排除极端情况下的运行时反射拼接字符串。构建与启动验证未发现问题。
- **「关于」页文案重写**：`about_principle_1/2/3_desc` 等长句为本次新译，英文版排版未实测。
- **未验证 Release 版**（本次仅改资源文件，未动代码，R8 混淆风险极低）。
- **未验证夜间模式**（资源与配色无关，风险低）。

## 用户确认补记

- **日期**：2026-12-05
- **内容**：用户确认已在真机完成 AC-4 要求的简中 / 繁中 / 英文三语界面核对，
  据此关闭 `TODO.md` 的 T-15。
- **诚实性声明**：本节是**用户口述确认的补记**，不改变上方原有记载。
  上文「AC-4：真机三语验证（未完成）」与「未完成项」两节保持原样，
  当时（设备锁屏期间）的实际状态就是未完成，后续核对记录未落盘为截图或日志。
  若日后需要可复核的排版证据（英文长句折行、按钮溢出），需另行补截图。

