# 段评 / 本章说（review-svg-click）

> 依据：TODO.md T-16 · 日期：2026-12-15 · 状态：最新版已验证通过

## 结论先说

**最新版（debug HEAD，3.26.121416）上，用户书源的段评与本章说功能正常。** 之前「点击无反应」是旧版本 / 登录态的问题，不是代码缺陷。T-16 按「以最新版为准」闭环。

## 书源实际机制（不是 `ruleReview`）

用户的唯一书源「🍅大灰狼聚合5.9.30」的 `ruleReview` 字段存的是字符串 `"null"`——本分支转换器桩 `reviewRuleToString()` 的返回值。该书源**压根不用 `ruleReview`**。

它把段评做成**正文内的 SVG 图片 + 点击事件回调**：

| 粒度 | 位置 | 回调 |
|---|---|---|
| 段落级「段评」 | `jsLib.createSvg` | `showCmt(url, source, '段评')` |
| 整章「本章说」 | `ruleContent` | `showFanqieComment(url, '本章说')` |

`showCmt` / `showFanqieComment` 都是**书源 `jsLib` 自定义函数**，app 侧不提供。

### 书源 JS 走的链路（本分支全通）

| 环节 | 状态 |
|---|---|
| `checkEnv()` → `"改版"`（因 `java.reLoginView` 存在） | ✅ |
| 「改版」分支 → `java.showBrowser(url, html, preloadJs, config)` | ✅ 存在（`SourceLoginJsExtensions.kt:63`） |
| `showBrowser` → `BottomWebViewDialog` | ✅ 存在 |
| 正文里 `<img src="...,{...click...}">` 的 meta 解析 | ✅ `TextChapterLayout` 用 `paramPattern` + GSON，单引号 JSON 也能解析 |
| 点击 `ImageColumn` → `clickImg` → `evalJS`（经 `getShareScope` 加载 `jsLib`） | ✅ |

## 验证记录（模拟器 debug HEAD）

环境：AVD `eink_test`，`io.legado.app.debug` 3.26.121416（HEAD 构建）。数据从手机导出后倒入，**书源登录态因 androidId 变化无法解密**，在模拟器上重新登录书源后：

1. 打开《序列：吃神者》（source=番茄，书源段评白名单内）→ 每段末尾显示「99+」小气泡。
2. 点击气泡 → 日志出现 `chromium: [INFO:CONSOLE] "加载完成: 当前页20条, hasMore=true, cursor='20'"`，来源 `get_para_review?...&para=0&source=番茄`——评论列表加载成功。
3. 章节末尾的「本章说」大卡片同样可点击打开。

截图：`tmp/legado-phone/emu-4-reviews.png`（段评气泡）、`phone-14-debug-read.png`（本章说卡片）。

## 排查中排除的假设

| 假设 | 结论 |
|---|---|
| `ruleReview` 死链导致打不开 | ❌ 该书源不用 `ruleReview` |
| 缺 11 个 `java.*` API | ❌ 实际缺 4 个（`deviceID`/`qread`/`showReadingBrowser`/`startBrowserDp`），「改版」分支不用 |
| `clickImgWay` 被设成「关闭点击」 | ❌ 用户截图确认 release 是「默认行为」；`clickImgWay=3` 只是手机 **debug 包**的配置 |
| 手机与模拟器缓存正文不同 | ❌ 两边缓存逐字符比对只差 cache 时间戳（14 字符） |
| R8 混淆改掉 `showBrowser` 方法名 | ❌ release dex 里 `SourceLoginJsExtensions.showBrowser` 方法名完整保留 |

## 为什么之前「点不开」

1. **手机装的是旧版**：`io.legado.app.release` 3.26.120916 = 提交 `6a1954f98`（12-09），不是最新代码。按用户指示不再追究旧版。
2. **登录态与 androidId 绑定**：`BaseSource.getLoginInfo()` 用 `AppConst.androidId` 作 AES 密钥加密登录信息（`BaseSource.kt:172-174`）。把数据库从手机拷到模拟器后 androidId 变了，旧登录态解不开（`BadPaddingException: pad block corrupted`）→ 书源 JS 拿不到登录信息 → 段评图不生成。**在模拟器上重新登录书源后恢复。**

## 遗留（不影响本项闭环）

- `ruleReview` 链路本身仍是死链（`stringToReviewRule()` 恒返回 `null`，书源编辑页段评区被注释，`ReviewColumn` 构造点被注释，`BookChapterReview` 零 DAO）。**公开书源无人使用 `ruleReview`**——起点、番茄、pocketbase 的书源里该字段都是空对象或没有；会用标准协议的书源才需要修，属将来事项。
- 手机上的旧版 release 包未验证（用户明确表示「只要最新版本是对的就行」）。

## 未验证部分

- 未在**最新 release 构建**上验证（只验证了 debug HEAD）。两者段评相关代码在 `6a1954f98..HEAD` 之间只改了朗读删除部分，未触及图片点击链路。
- 未在真机最新构建上验证；模拟器验证已完成。
