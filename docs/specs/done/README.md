# 已完成的规格

归档规则：规格完成后从 `docs/specs/` 迁入本目录，并在文末追加「决策记录」；首列编号取「已用最大编号 + 1」，不得重复。

| 编号 | 规格 | 完成日期 | 决策记录 |
|---|---|---|---|
| 1 | [工程债清理：文档一致性、核心纯逻辑单测、门禁启用](engineering-debt.md) | 2026-11-23 | 单测只覆盖零 Android 依赖的纯逻辑类；规格完成后归档 |
| 2 | [书架死代码清理：移除 style2 与网格/紧凑列表分支](bookshelf-deadcode.md) | 2026-11-23 | 删除不可达的 style2 与网格适配器；保留 AppConfig 两个 getter 以兼容旧备份 |
| 3 | [同步逻辑可测化：抽出决策与差异计算](sync-testable.md) | 2026-11-23 | 只抽纯函数不引入 Robolectric；首次同步多余上传不修只钉住 |
| 4 | [EInk 专属化改造](eink-only.md) | 2026-11-21（归档 2026-11-23） | 阶段 3 整体取消；主题固定 EInk 但保留浅色/深色分支；放弃体积目标 |
| 5 | [WebDav 同步 v2：聚合进度同步与多数据同步](webdav-sync-v2.md) | 2026-11-21（归档 2026-11-23） | 取最远位置；聚合单文件；合并语义由「只增不删」改为「最后修改者胜」 |
| 6 | [搜索页改为底栏入口，书架右上角改为备份](search-page.md) | 2026-11-24（归档 2026-11-25） | 搜索页保持独立 Activity 不并入 ViewPager；新开关代码默认取 true；底栏选中态改显式映射 |
| 7 | [WebDav 同步 v3：以同步取代备份，实现多端完全一致](webdav-sync-v3.md) | 2026-11-25 | 同步载荷扩到 15 类且区分缺失/空列表；删除走回收站 30 天；阅读时长按设备求和；彻底删除备份且不兼容旧 zip |
| 8 | [墨水屏「现代文库」视觉体系改造](eink-paper-editorial-theme.md) | 2026-12-03 | 宋体子集化 2.78MB；底栏自绘替代 Material；保留 5 项不砍功能；「我的」页只改标题区；缓存键升 v2；真机视觉验收延后至次日（T-12） |
| 9 | [WebDav 同步 v4：新设备首次同步拿不到数据](webdav-sync-v4.md) | 2026-11-30（归档 2026-12-05） | 区分「空本地列表」与「用户真清空」，只后者覆盖云端；下载方向不受书源保护拦截 |
| 10 | [WebDav 同步 v5：同步提示与结果判定](webdav-sync-v5.md) | 2026-11-30（归档 2026-12-05） | 结果判定改为 `SyncOutcome` 显式返回，三入口共用；写库异常不再静默吞掉 |
| 11 | [WebDav 同步 v6：分层分域 + 逐条三方合并架构](webdav-sync-v6.md) | 2026-12-01（归档 2026-12-05） | 高频进度按设备分文件；低频数据拆 4 域做条目级三方合并；旧版数据只读迁移保留不删 |
| 12 | [墨水屏公共分页引擎 v2：零闪屏、零定时器、瞬时翻页](eink-paging-v2.md) | 2026-12-01（归档 2026-12-05） | 用 `OnPreDrawListener` 替代定时器轮询；单行测量结果绝不写入每页条数缓存 |
| 13 | [剩余高频列表分页补齐与墨水屏视觉收尾](eink-paging-and-polish.md) | 2026-12-02（归档 2026-12-05） | 最后三处滚动列表接入 `EinkPager` v2；弹窗边框由淡灰统一升级为纯黑实线 |
| 14 | [墨水屏全链路去动画](eink-zero-animation.md) | 2026-12-02（归档 2026-12-05） | 全部走官方公开 API 不依赖隐藏 API；`windowAnimations = 0` 改为显式零时长动画资源 |
| 15 | [底栏搜索页常驻底栏与系统返回键修复](search-tab-and-back.md) | 2026-12-02（归档 2026-12-05） | 搜索常驻 `ViewPager`；独立 `SearchActivity` 改为薄外壳复用 `SearchFragment` |
| 16 | [语言包精简：删除 4 个半成品语言包](locale-slim-down.md) | 2026-12-05 | 只维护简中/繁中/英文；删除 4 个用户选不到的半成品包；不补齐只删减 |
| 17 | [补齐英文包与繁中缺口](values-english-and-locale-gaps.md) | 2026-12-05 | 149 条译英 + 34 条删死条目 + 简中回填 83 条 + 繁中各补 173 条；AC-4 真机三语由用户口述确认 |
| 18 | [「我的」页入口重排：拆掉设置二级页](my-page-reorder.md) | 2026-12-05 | 拆多层「设置」页；WebDAV 提升至第 2 位；「其它」改名「阅读与关于」 |
| 19 | [「退出」移至「我的」页右上角文字按钮](my-page-exit-button.md) | 2026-12-05 | 退出改为右上角文字按钮 + 二次确认；复用书架「同步」样式；外包 FrameLayout 补右边距 |
| 20 | [正式版发布：v3.26.120513 之后的 5 个提交](release-v3.26.12.md) | 2026-12-05 | 本地签名构建发布，不走已失效的 CI；归档全部 11 个 in-progress 规格；T-15 按用户口述确认关闭 |
| 21 | [清理阅读背景图的死代码残留](bg-dead-code-cleanup.md) | 2026-12-06 | 只删死函数与图片分支，5 个背景字段保留；读取旧配置时清洗一次并写回；附带修复 DefaultData 的 assets 路径分隔符 |
| 22 | [同步应用设置：把阅读与界面偏好纳入 WebDAV](pref-sync.md) | 2026-12-06 | 61 键打开式白名单并入 config 域；TTS 与凭据全排除；键级并集本机优先；AC-6 仅部分验证 |
| 23 | [RSS 已读状态同步](rss-read-record-sync.md) | 2026-12-06 | 全字段并入 config 域；2000 条上限；null 与空数组语义区分使删除可传播；附带修复空载荷覆盖云端的既有缺陷 |
| 24 | [阅读记录时长膨胀修复](readrecord-time-inflation.md) | 2026-12-09 | 求和只用于展示、不用于累加基数；新增纯函数 `baseTimeOf` 钉住口径；顺带重置 `readStartTime`；历史膨胀数据经用户确认不订正 |
| 25 | [关于页改为翻页](about-page-paging.md) | 2026-12-09 | 复用 `EinkPager` 变高模式；5 个条目按卡片整体划分；无翻页按钮；过程中修复 `itemName` 语义错误并暴露了引擎的页数抖动缺陷 |
| 26 | [修复 EinkPager 变高模式总页数抖动](pager-variable-height-pages.md) | 2026-12-09 | 新增 `Paginator.setPageSizes`；变高模式改用 `UNSPECIFIED` 首帧一次性测量全部条目；三种估算方案均已推演证明不可行 |
| 27 | [移除 Web 服务与外部 Provider 接口](web-service-removal.md) | 2026-12-09 | 入口已于 2026-11-21 移除、代码成死代码，整体删除；api.md 整份删除；Cronet 保持现场下载不内嵌 |
| 28 | [清理死依赖、死资源与死代码](dead-code-sweep.md) | 2026-12-14 | 删 4 条死依赖、assets/bg、33 个 res、modules/web、5 个 workflow、3 个死类；AC-16 于同日补做；过程中误删 main_bnv.xml 已恢复 |
| 29 | [移除 `ruleReview` 死链](review-rule-removal.md) | 2026-12-15 | 整条链删除（含 schema v92 删列）；额外清理隐藏菜单项与 enableReview 开关；TEXT/text 分支合并 |
| 30 | [Cronet 下载进度与开关生效](cronet-progress.md) | 2026-12-15 | 4 条用户决策；修 2 个缺陷（对话框不关、缺 protobuf-javalite）；isCronet 动态 getter + 拦截器内动态判定 |
| 31 | [清理朗读高亮渲染链孤儿代码](read-aloud-orphan.md) | 2026-12-16 | 删 isReadAloud/hasReadAloudSpan/removePageAloudSpan/upPageAloudSpan/getNeedReadAloud + 3 处条件 + 8 处空操作调用；完整保留搜索高亮链路 |
| 32 | [翻页栏去掉「上一页 / 下一页」按钮](no-pager-buttons.md) | 2026-12-16 | 用户决定全应用不显示翻页按钮；showButtons 默认改 false、删 2 处 = true；换源弹窗/阅读设置弹窗补滑动手势 |
| 33 | [功能精简：移除朗读、书源调试与音视频类型](feature-trim.md) | 2026-12-16 | 3 批：书源/订阅源调试移除、朗读与在线 TTS 彻底移除（含 httpTTS 表与规则同步字段）、音视频类型移除；随 v3.26.1216 发布 |
| 34 | [正式版发布：v3.26.120916 之后的 16 个提交](release-v3.26.1216.md) | 2026-12-16 | 完整发布链路：updateLog 新增一节、归档 feature-trim（33）、构建签名 Release APK、annotated tag + GitHub Release |
