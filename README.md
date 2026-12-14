<div align="center">

<img width="96" height="96" src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="EinkLegado" />

# EinkLegado

**面向墨水屏的开源阅读器，源自 [Legado（阅读 3.0）](https://github.com/gedoor/legado)**

无动画按页翻页 · 纯净黑白排版 · WebDAV v6 多端同步

[![License](https://img.shields.io/badge/License-GPL--3.0-111111?style=flat-square)](LICENSE)
[![Releases](https://img.shields.io/github/v/release/donkilove/EinkLegado?include_prereleases&style=flat-square&color=111111&label=Release)](https://github.com/donkilove/EinkLegado/releases)
[![Platform](https://img.shields.io/badge/Platform-Android%20%7C%20E--Ink-111111?style=flat-square)](#版本与下载)

</div>

---

## 设计理念

电子纸的物理特性决定了「持续刷新」与「过渡动画」只有负面效果：残影累积、反复闪烁、操作迟滞。  
EinkLegado 做的核心是**减法**——把面向普通手机屏幕、在墨水屏上添乱的交互和模块去掉，把留下的能力彻底重做成适合电子纸与多端协同的形态：

- **极简翻页，告别残影**：去除滚动翻页、水波纹、过渡动画与跟手滑动；书架、目录、书源、替换规则与全部设置页均改为自动测高按页切换，首屏零滚动。
- **WebDAV v6 多端同步**：以多端同步取代整包备份；阅读进度按设备独占写入、以最后操作为准，书架/书源/规则/排版分域逐条三方合并，坚果云低请求快同步。
- **本地优先，数据归你**：不设自建服务端、不收集任何用户信息，全部数据仅保存在本机与你自己的 WebDAV 网盘。

---

## 墨水屏专属改造

| 维度 | 改造内容 |
|---|---|
| **长列表与设置页** | 书架、目录、书源、替换规则、全部设置页均按实际项高自动计算每页条数，支持按钮与左右滑动翻页，页内不滚动 |
| **阅读体验** | 移除滚动翻页与多余动画；保留完整排版自定义、字典、段评、朗读与 Web 端编辑 |
| **视觉与布局** | 高对比极简黑白风格；书架收敛为列表 + 顶部标签分组，右上角提供清晰的「同步」文字入口，搜索移至底栏 |
| **内容精简** | 移除视频、弹幕、本地音频播放、Firebase 统计、文件管理页与旧版整包备份/恢复（书源 JS 相关接口保留签名兼容） |
| **30 天回收站** | 删书改为移入回收站，30 天内可在任意设备恢复，超期自动清理本地与云端文件 |
| **语言** | 只支持简体中文、繁体中文（台湾 / 香港）与英文三种；其余系统语言自动回退为英文 |

---

## WebDAV v6 多端同步

本分支**移除了传统的整包备份与恢复**，多端一致完全由 **WebDAV 同步 v6** 承担：

```text
<WebDAV 目录>/sync_v6/
├── devices/                  # 高频通道：每台设备独占写自己的文件，零冲突
│   ├── <deviceId_A>.json     #   阅读进度（最后操作胜出） + 本设备阅读时长
│   └── <deviceId_B>.json
└── domains/                  # 低频通道：4 个独立域，逐条三方合并（3-Way Merge）
    ├── shelf.json            #   书架元数据（不含进度）+ 回收站 + 分组 + 书签
    ├── sources.json          #   书源 + RSS 源 + RSS 收藏（未改时 0 流量跳过）
    ├── rules.json            #   替换规则 + 字典 + TTS + 目录规则 + 服务器 + 搜索历史 + 键盘辅助
    └── config.json           #   阅读排版配置
```

- **高频零冲突**：翻章上传仅发 **1 次 PUT** 写入本设备文件，绝不覆盖其他设备；离线读完多本书，联网后一次性补齐。
- **以最后操作为准**：阅读进度按最后阅读时间合并，支持误跳章节后往回翻或从头重读；未翻开的新书不会误覆盖已有进度。
- **双端并发不丢数据**：书架、书源、规则与排版基于本机基线做条目级三方合并——手机加书 A、墨水屏同时加书 B，合并后全部保留；改分组名、改书源、开关替换规则与回收站恢复均可精准传播。
- **坚果云友好**：依托 WebDAV `ETag` 秒判变化，无变更同步仅 **2 次请求**，大体积书源未改动时 0 下载、0 上传。
- **本地书互通**：支持开启「导入本地书自动上传」与「WebDAV 书按需下载」；阅读时长按设备分别记录、展示时求和不重复计数。
- **平滑升级**：首次从旧版（v2–v5）升级到 v6 时，会自动只读迁移云端既有 `syncData.json` 与 `bookProgress.json`（保留旧文件不删）。

> 注意：旧版整包备份 `.zip` 无法恢复；参与同步的多台设备建议统一升级至 v6。

---

## 版本与下载

| 版本 | 包名 | 说明 |
|---|---|---|
| 正式版 | `io.legado.app` | 稳定阶段发布 |
| 测试版（Debug） | `io.legado.app.debug` | 可与正式版共存安装，更新更及时 |

- 下载地址：[GitHub Releases](https://github.com/donkilove/EinkLegado/releases)
- 问题反馈：[GitHub Issues](https://github.com/donkilove/EinkLegado/issues)
- 上游项目：[gedoor/legado](https://github.com/gedoor/legado) · [帮助文档](https://www.yuque.com/legado/wiki) · [书源规则教程](https://mgz0227.github.io/The-tutorial-of-Legado/)

> 本软件不内置任何内容，需要自行导入书源或本地电子书（TXT / EPUB / PDF 等）。

### 语言支持

应用内提供「其它设置 → 语言」开关，可选 **跟随系统 / 简体中文 / 繁体中文 / English**。

本分支**只维护简体中文、繁体中文（台湾与香港各一份）与英文**三种语言。其余系统语言（日语、西班牙语、葡萄牙语、越南语等）**暂不支持**，界面会完整回退为英文。

---

## 唤起协议

- 支持 URL Scheme 一键导入：`legado://import/{path}?src={url}`，其中 `{path}` 可选 `bookSource`、`rssSource`、`replaceRule`、`textTocRule`、`httpTTS`、`theme`、`readConfig`、`dictRule`、[addToBookshelf](app/src/main/java/io/legado/app/ui/association/AddToBookshelfDialog.kt)。

---

## 构建环境

本地构建需满足两个前置条件：

1. **JDK 17**：项目声明 `jvmToolchain(17)`，仅安装 JDK 11/21 会报找不到 Java 17。Windows 可通过 `winget install --id Microsoft.OpenJDK.17` 安装，并通过 `JAVA_HOME` 指定。
2. **`GRADLE_USER_HOME` 与项目同盘符**：Glide KSP 处理器不支持跨盘符路径（例如缓存在 C 盘而项目在 D 盘），请将缓存目录设到与项目同盘符。

```powershell
$env:JAVA_HOME        = "C:\Program Files\Microsoft\jdk-17.0.21.102-hotspot"
$env:GRADLE_USER_HOME = "D:\gradle-home"

.\gradlew.bat :app:testAppDebugUnitTest   # 运行单元测试
.\gradlew.bat :app:assembleAppDebug       # 构建 Debug 安装包
.\gradlew.bat :app:assembleAppRelease     # 构建 Release 安装包（自动签名）
```

> Kotlin 构建报告默认输出至 `build/reports/kotlin-build/`，请勿在 `gradle.properties` 中重新添加已废弃的 `kotlin.build.report.dir`。

### 发布签名

Release 包**固定使用版本库内的 `.github/workflows/legado.jks` 自动签名**，无需任何环境变量或手动配置：

```powershell
.\gradlew.bat :app:assembleAppRelease
```

- 证书 SHA-256：`93a28468b0f69e8d14c8a99ab45841cef902bbba3761bbfee02e67cba801563e`
- 该证书与历史所有发布版一致，老用户可直接覆盖升级。**更换密钥会导致老用户无法升级**，非必要不要更换。
- 若 `gradle.properties` 提供了 `RELEASE_STORE_FILE`（连同 `RELEASE_KEY_ALIAS` / `RELEASE_KEY_PASSWORD` / `RELEASE_STORE_PASSWORD`），则优先使用外部配置，便于在不改代码的前提下更换密钥。
- 验证签名：`apksigner verify --print-certs app/build/outputs/apk/app/release/*.apk`

> 本仓库**不使用 GitHub Actions**，发布一律走上面的本地签名构建。

### 升级 Cronet

Cronet 版本在 `gradle.properties` 的 `CronetVersion` / `CronetMainVersion` 中声明，
改动后执行 `.\gradlew.bat :app:downloadCronet` 重新下载 jar / so 并刷新 `assets/cronet.json`。
本仓库没有自动比对上游版本的脚本，升级前需**手工**核对
[Chromium Dash](https://chromiumdash.appspot.com/fetch_releases?channel=Stable&platform=Android&num=1)
上的最新版本号。

---

## Docs-文档约定

本仓库只允许四类文档，其余 `.md` 只能作为上游既有文档或随产品发布的工件存在。新文档先归类，四类都装不下就不新增，改写进既有文档。

| 类型 | 落点 | 索引 | 说明 |
|---|---|---|---|
| TODO | `TODO.md` | — | 只装未闭环事项，完成即时移出 |
| SPEC | `docs/specs/` | [docs/specs/README.md](docs/specs/README.md) | 进行中的规格 |
| 证据 | `docs/evidence/` | [docs/evidence/README.md](docs/evidence/README.md) | 一切验证输出（构建日志、核查输出、截图、基线） |
| 已完成 SPEC | `docs/specs/done/` | [docs/specs/done/README.md](docs/specs/done/README.md) | 规格与决策记录归档 |

**例外**

以下为上游既有文档与随产品发布、被工具消费的工件，不属于上述四类：

- `README.md`
- `app/src/main/assets/**/*.md`

**编号**

新增条目编号取「已用最大号 + 1」，扫描来源：`TODO.md`、`docs/specs/done/README.md`。

**门禁**

- 校验入口：`pwsh -NoProfile -File tools/check-docs.ps1`，校验三条不变式：归类完备、索引与实体双向一致、编号唯一。
- **克隆后启用提交钩子**：`powershell -File tools/install-hooks.ps1`（幂等，支持 `-Check` 与 `-Uninstall`）。
- 逃生门：`git commit --no-verify` 可显式跳过，但会留痕于 `git log`。

---

## 致谢与免责声明

感谢 [gedoor](https://github.com/gedoor) 与 Legado 社区全体贡献者。本分支遵循 [GNU General Public License v3.0](LICENSE) 开源。

<details>
<summary>主要开源依赖</summary>

- `org.jsoup:jsoup` / `cn.wanghaomiao:JsoupXpath` / `com.jayway.jsonpath:json-path`
- `com.github.gedoor:rhino-android` / `com.squareup.okhttp3:okhttp` / `com.github.bumptech.glide:glide`
- `io.noties.markwon:core` / `com.caverock:androidsvg-aar` / `com.github.jenly1314:zxing-lite`
- `com.hankcs:hanlp` / `com.positiondev.epublib:epublib-core` / `io.github.rosemoe:editor`

</details>

<details>
<summary>免责声明</summary>

本软件为本地阅读工具，通过用户自行导入的第三方书源规则访问网页并呈现内容，对任何第三方书源及其返回内容的合法性概不负责，亦不承担任何法律责任。使用者应对自行导入与搜索获取的内容承担相应风险。如权利人认为相关第三方内容涉嫌侵权，请向对应内容来源站点主张权利。

</details>
