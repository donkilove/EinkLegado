# 验证证据

一切验证输出（构建日志、核查脚本输出、截图、基线数据）都放本目录，文件名以对应规格 slug 前缀命名，并在此登记。

| 证据文件 | 对应规格 | 内容 |
|---|---|---|
| [eink-only-check.txt](eink-only-check.txt) | eink-only | 构建门禁、残留引用核查与文档门禁的原始输出 |
| [eink-only.verify.md](eink-only.verify.md) | eink-only | 验收标准与验证结果对照（含阶段 4–7） |
| [engineering-debt-check.txt](engineering-debt-check.txt) | engineering-debt | 环境补齐、Red/Green 测试输出与文档门禁的原始输出 |
| [engineering-debt.verify.md](engineering-debt.verify.md) | engineering-debt | 验收标准与验证结果对照 |
| [backlog-cleanup-check.txt](backlog-cleanup-check.txt) | backlog-cleanup（依据 TODO.md T-1~T-7） | 各遗留项的调查、Red/Green 测试与门禁原始输出 |
| [backlog-cleanup-verify.md](backlog-cleanup-verify.md) | backlog-cleanup（依据 TODO.md T-1~T-7） | 事项与验证结果对照、未达成项与残余风险 |
| [bookshelf-deadcode-check.txt](bookshelf-deadcode-check.txt) | bookshelf-deadcode | 不可达路径调查、删除清单、编译与真机验证原始输出 |
| [bookshelf-deadcode-verify.md](bookshelf-deadcode-verify.md) | bookshelf-deadcode | 验收标准与验证结果对照 |
| [t6-shelf-page3.png](t6-shelf-page3.png) | bookshelf-deadcode | 真机第 3 页（11–12）与页码 |
| [t6-shelf-page2back.png](t6-shelf-page2back.png) | bookshelf-deadcode | 真机右滑返回第 2 页 |
| [t6-shelf-reuse.png](t6-shelf-reuse.png) | bookshelf-deadcode | 真机切回书架仍停在第 2 页（Fragment 复用） |
| [t6-my-page.png](t6-my-page.png) | bookshelf-deadcode | 真机「我的」页 5 项正常 |
| [backlog-cleanup-2-check.txt](backlog-cleanup-2-check.txt) | backlog-cleanup-2（依据 TODO.md T-9、T-10） | 删书页码收敛真机验证与 AppConfig getter 调查原始输出 |
| [backlog-cleanup-2-verify.md](backlog-cleanup-2-verify.md) | backlog-cleanup-2（依据 TODO.md T-9、T-10） | 事项与验证结果对照、T-9 不删的理由 |
| [t10-1-before-24books.png](t10-1-before-24books.png) | backlog-cleanup-2 | 删书前：24 本 5 页 |
| [t10-2-lastpage5of5.png](t10-2-lastpage5of5.png) | backlog-cleanup-2 | 删书前：第 5 页（末页）4 本 |
| [t10-5-delconfirm.png](t10-5-delconfirm.png) | backlog-cleanup-2 | 删书确认对话框 |
| [t10-3-afterdelete-converged.png](t10-3-afterdelete-converged.png) | backlog-cleanup-2 | 删书后：自动回到第 1 页，显示共 14 本 3 页 |
| [t10-4-lastpage-ok.png](t10-4-lastpage-ok.png) | backlog-cleanup-2 | 删书后末页 4 本完整可见 |
| [sync-testable-check.txt](sync-testable-check.txt) | sync-testable | 实体探针、Red/Green 测试、真机三场景同步与数据核对原始输出 |
| [sync-testable-verify.md](sync-testable-verify.md) | sync-testable | 验收标准与验证结果对照、缺陷记录 |
| [dao-testable-check.txt](dao-testable-check.txt) | dao-testable（依据 TODO.md T-4） | 模拟器搭建、appDb 可注入化、Robolectric 环境障碍与 120 用例输出 |
| [dao-testable-verify.md](dao-testable-verify.md) | dao-testable（依据 TODO.md T-4） | 事项与验证结果对照、未覆盖项与残余风险 |
| [p1-emu1.png](p1-emu1.png) | dao-testable | 模拟器冷启动：隐私协议页 |
| [p1-emu2.png](p1-emu2.png) | dao-testable | 模拟器冷启动：书架页（无崩溃） |
| [p2-unit-tests-check.txt](p2-unit-tests-check.txt) | p2-unit-tests（依据 TODO.md T-3） | 候选甄别、选错目标的经过、发现的越界缺陷与修复、143 用例输出 |
| [p2-unit-tests-verify.md](p2-unit-tests-verify.md) | p2-unit-tests（依据 TODO.md T-3） | 事项与验证结果对照、缺陷与行为变更记录 |
| [p3-deadcode-check.txt](p3-deadcode-check.txt) | p3-deadcode（TODO.md T-11） | isEInkMode 78 处引用的分类、isNightTheme 追踪、可清理范围 |
| [p3-deadcode-verify.md](p3-deadcode-verify.md) | p3-deadcode（TODO.md T-11） | 调查结论：不清理，及将来若清理的正确顺序 |
| [search-page-check.txt](search-page-check.txt) | search-page | 实现改动、两个隐患的修正、编译失败与模拟器验证原始输出 |
| [search-page-verify.md](search-page-verify.md) | search-page | 需求与 AC 对照、隐患说明、未覆盖项 |
| [search-page-1-bottom-entry.png](search-page-1-bottom-entry.png) | search-page | 底栏出现搜索入口，书架右上角为备份图标 |
| [search-page-2-opened.png](search-page-2-opened.png) | search-page | 点击底栏搜索后打开 SearchActivity |
| [search-page-3-back-keeps-tab.png](search-page-3-back-keeps-tab.png) | search-page | 返回后底栏仍停在书架（选中态未被劫持） |
| [search-page-4-disabled.png](search-page-4-disabled.png) | search-page | 关闭开关后底栏无搜索项，右上角仍为备份 |
| [search-page-5-my-ok.png](search-page-5-my-ok.png) | search-page | 关闭态下点「我的」正确进入，映射无误 |
| [search-page-6-real-device.png](search-page-6-real-device.png) | search-page | 底栏三图标（书架/搜索/我的），搜索入口正常显示 |
| [search-page-7-real-search.png](search-page-7-real-search.png) | search-page | 点底栏搜索进入搜索页，搜索历史与键盘正常 |
| [search-page-8-fixed-off.png](search-page-8-fixed-off.png) | search-page | 关闭搜索入口开关后，底栏只剩书架与我的 |
| [search-page-9-fixed-on.png](search-page-9-fixed-on.png) | search-page | 重新开启开关后，底栏恢复三个图标 |
| [search-page-archive-check.txt](search-page-archive-check.txt) | search-page（补归档） | 2026-11-25 补登记核查：证据对齐依据、143 用例复跑、文档门禁输出 |
| [webdav-sync-v3-red.txt](webdav-sync-v3-red.txt) | webdav-sync-v3（阶段 1） | v3 载荷测试三次 Red：符号缺失、签名不匹配、LocalDate 反射缺陷 |
| [webdav-sync-v3-green.txt](webdav-sync-v3-green.txt) | webdav-sync-v3（阶段 1） | 实现清单、null/空列表语义分界、161 用例 0 失败、门禁输出 |
| [webdav-sync-v3-trash.txt](webdav-sync-v3-trash.txt) | webdav-sync-v3（阶段 2） | 回收站 Red/Green、独立建表理由、保留期边界、删除传播、UI 与启动清理实测 |
| [webdav-sync-v3-trash-1-list.png](webdav-sync-v3-trash-1-list.png) | webdav-sync-v3（阶段 2） | 回收站列表：书名、作者、剩余天数 |
| [webdav-sync-v3-trash-2-restored.png](webdav-sync-v3-trash-2-restored.png) | webdav-sync-v3（阶段 2） | 恢复一本后列表只剩另一本 |
| [webdav-sync-v3-trash-3-empty.png](webdav-sync-v3-trash-3-empty.png) | webdav-sync-v3（阶段 2） | 清空后的空状态 |
| [webdav-sync-v3-trash-4-entry.png](webdav-sync-v3-trash-4-entry.png) | webdav-sync-v3（阶段 2） | 内容管理页的回收站入口 |
| [webdav-sync-v3-readrecord.txt](webdav-sync-v3-readrecord.txt) | webdav-sync-v3（阶段 3） | deviceId 缺陷、Red/Green、历史迁移与跨设备求和实测 |
| [webdav-sync-v3-readrecord.png](webdav-sync-v3-readrecord.png) | webdav-sync-v3（阶段 3） | 阅读记录页：两台设备时长相加为 15 分钟 |
| [webdav-sync-v3-switches.txt](webdav-sync-v3-switches.txt) | webdav-sync-v3（阶段 4） | 三个开关的设计、null/空列表闸门、回归与模拟器实测 |
| [webdav-sync-v3-switches-1.png](webdav-sync-v3-switches-1.png) | webdav-sync-v3（阶段 4） | WebDav 设置第 1 页：同步阅读时长（默认开） |
| [webdav-sync-v3-switches-2.png](webdav-sync-v3-switches-2.png) | webdav-sync-v3（阶段 4） | WebDav 设置第 2 页：自动上传（默认关）/ 按需下载（默认开） |
| [webdav-sync-v3-remove.txt](webdav-sync-v3-remove.txt) | webdav-sync-v3（阶段 5） | 备份全套删除清单、连带引用修复、符号清零核查、模拟器实测 |
| [webdav-sync-v3-remove-1-my.png](webdav-sync-v3-remove-1-my.png) | webdav-sync-v3（阶段 5） | 「我的」页已无备份与恢复入口 |
| [webdav-sync-v3-remove-2-webdav.png](webdav-sync-v3-remove-2-webdav.png) | webdav-sync-v3（阶段 5） | WebDav 设置 9 项，设备名称已移除 |
| [webdav-sync-v3-remove-3-shelf.png](webdav-sync-v3-remove-3-shelf.png) | webdav-sync-v3（阶段 5） | 书架工具栏备份图标已移除 |
| [webdav-sync-v3-syncbtn.txt](webdav-sync-v3-syncbtn.txt) | webdav-sync-v3（追加） | 书架同步按钮、设置页拆分、PreferencePager 无滑动的原因 |
| [webdav-sync-v3-syncbtn-1-shelf.png](webdav-sync-v3-syncbtn-1-shelf.png) | webdav-sync-v3（追加） | 书架工具栏的同步云图标 |
| [webdav-sync-v3-syncbtn-2-conn.png](webdav-sync-v3-syncbtn-2-conn.png) | webdav-sync-v3（追加） | 连接页 5 项 + 同步设置入口 |
| [webdav-sync-v3-syncbtn-3-switches.png](webdav-sync-v3-syncbtn-3-switches.png) | webdav-sync-v3（追加） | 同步开关页 5 项一屏可见 |
| [webdav-sync-v3-paging.txt](webdav-sync-v3-paging.txt) | webdav-sync-v3（追加二） | 云端文件删除、文件管理页删除、滑动翻页的 7 个缺陷与修复 |
| [webdav-sync-v3-syncbtn-4-toast.png](webdav-sync-v3-syncbtn-4-toast.png) | webdav-sync-v3（追加二） | 未配置 WebDAV 时点同步的提示 |
| [webdav-sync-v3-syncbtn-5-conn.png](webdav-sync-v3-syncbtn-5-conn.png) | webdav-sync-v3（追加二） | 连接页 5 项，无翻页条 |
| [webdav-sync-v3-syncbtn-6-sync.png](webdav-sync-v3-syncbtn-6-sync.png) | webdav-sync-v3（追加二） | 同步开关页 5 项，无翻页条 |
| [webdav-sync-v3-paging-1.png](webdav-sync-v3-paging-1.png) | webdav-sync-v3（追加二） | 封面设置第 1/2 页（6 项，无裁切） |
| [webdav-sync-v3-paging-2.png](webdav-sync-v3-paging-2.png) | webdav-sync-v3（追加二） | 封面设置第 2/2 页（3 项） |
| [webdav-sync-v3-nightmode.txt](webdav-sync-v3-nightmode.txt) | webdav-sync-v3（追加三） | 夜间模式分页修复、空服务器同步修复、双向同步与云端删除实测、布局与分组精简、README/关于重写 |
| [webdav-sync-v3-nightmode-1-light.png](webdav-sync-v3-nightmode-1-light.png) | webdav-sync-v3（追加三） | 切浅色后返回书架仍分页（1/3） |
| [webdav-sync-v3-nightmode-2-dark.png](webdav-sync-v3-nightmode-2-dark.png) | webdav-sync-v3（追加三） | 切深色后滑动翻到 2/3 |
| [webdav-sync-v3-layout.png](webdav-sync-v3-layout.png) | webdav-sync-v3（追加三） | 书架布局只剩 4 个开关 + 排序 |
| [webdav-sync-v3-groups.png](webdav-sync-v3-groups.png) | webdav-sync-v3（追加三） | 分组管理 7 项降为 2 项 |
| [webdav-sync-v3-upload-download.txt](webdav-sync-v3-upload-download.txt) | webdav-sync-v3（追加四） | 自动上传、按需下载、关闭提示三项实测，遗留项清零 |
| [webdav-sync-v3-autoupload.png](webdav-sync-v3-autoupload.png) | webdav-sync-v3（追加四） | 导入后 origin 变为 webDav:: |
| [webdav-sync-v3-ondemand.png](webdav-sync-v3-ondemand.png) | webdav-sync-v3（追加四） | 本地文件删除后按需下载成功 |
| [webdav-sync-v3-ondemand-off.png](webdav-sync-v3-ondemand-off.png) | webdav-sync-v3（追加四） | 关闭开关后的提示 |
| [webdav-sync-v3-purge.txt](webdav-sync-v3-purge.txt) | webdav-sync-v3（追加五） | 彻底删除补全本地文件清理，修复清空回收站不删云端 |
| [webdav-sync-v3-purge-confirm.png](webdav-sync-v3-purge-confirm.png) | webdav-sync-v3（追加五） | 彻底删除确认框新文案 |
| [webdav-sync-v3-purge-done.png](webdav-sync-v3-purge-done.png) | webdav-sync-v3（追加五） | 删除后回收站为空 |
| [my-page-audit.txt](my-page-audit.txt) | my-page-audit | 我的页及子页图标对齐/颜色/命名审计，修复项与实测数据 |
| [my-page-1-home.png](my-page-1-home.png) | my-page-audit | 我的页：4 个入口图标同色同位置 |
| [my-page-2-content.png](my-page-2-content.png) | my-page-audit | 内容管理页 |
| [my-page-3-settings.png](my-page-3-settings.png) | my-page-audit | 设置页 |
| [my-page-4-other.png](my-page-4-other.png) | my-page-audit | 其它页（修复后图标全黑同色） |
| [my-page-5-about.png](my-page-5-about.png) | my-page-audit | 关于页（品牌名已改为墨水屏版） |
| [my-page-6-webdav.png](my-page-6-webdav.png) | my-page-audit | WebDAV 设置页（拼写已统一） |
| [remove-scroll-and-sync-label.txt](remove-scroll-and-sync-label.txt) | remove-scroll | 滚动翻页整体移除的清单与连带改动、同步入口改文字、实测 |
| [remove-scroll-1-sync-text.png](remove-scroll-1-sync-text.png) | remove-scroll | 书架工具栏 Sync 文字按钮 |
| [remove-scroll-2-sync-zh.png](remove-scroll-2-sync-zh.png) | remove-scroll | 中英文对照 |
| [remove-scroll-3-reading.png](remove-scroll-3-reading.png) | remove-scroll | 真实 TXT 正常阅读 |
| [remove-scroll-4-interface.png](remove-scroll-4-interface.png) | remove-scroll | 界面设置无「翻页动画」区块 |
| [remove-scroll-5-page1.png](remove-scroll-5-page1.png) | remove-scroll | 14 页长文本第 1 页 |
| [remove-scroll-6-page3.png](remove-scroll-6-page3.png) | remove-scroll | 连续点击后第 3 页（翻页链路可用） |
| [webdav-sync-v4-check.txt](webdav-sync-v4-check.txt) | webdav-sync-v4 | 新设备首次同步拿不到数据的三个根因、两处附带修复、Red/Green 与模拟器四场景实测 |
| [webdav-sync-v4-bookshelf.png](webdav-sync-v4-bookshelf.png) | webdav-sync-v4 | 新设备同步后书架显示 2 本（网络书 + WebDAV 书），本地书被正确跳过 |
| [webdav-sync-v5-check.txt](webdav-sync-v5-check.txt) | webdav-sync-v5 | 提示只看单一计数导致误报「已是最新」的根因、SyncOutcome 设计、实测与三个环境坑 |
| [webdav-sync-v5-synced.png](webdav-sync-v5-synced.png) | webdav-sync-v5 | 只有书签变化时提示「Synced 1 items」（修复前误报已是最新） |
| [webdav-sync-v5-uptodate.png](webdav-sync-v5-uptodate.png) | webdav-sync-v5 | 确实无变化时提示「Already up to date」 |
| [webdav-sync-v5-addendum.txt](webdav-sync-v5-addendum.txt) | webdav-sync-v5 | 分组空列表保护（既有缺陷）与合并指纹（新增缺陷）的根因、修法与实测 |
| [webdav-sync-v6-check.txt](webdav-sync-v6-check.txt) | webdav-sync-v6 | v6 分层分域 + 逐条三方合并架构的单测（176 用例全绿）、Debug APK 构建、真实手机+坚果云实测与门禁结果 |
| [webdav-sync-v6-1-shelf.png](webdav-sync-v6-1-shelf.png) | webdav-sync-v6 | 真机（PKT110）安装 v6 冷启动并完成旧版迁移后的书架 |
| [webdav-sync-v6-2-sync.png](webdav-sync-v6-2-sync.png) | webdav-sync-v6 | 真机点「同步」增量上传后提示「已上传本地变更」 |
| [webdav-sync-v6-3-uptodate.png](webdav-sync-v6-3-uptodate.png) | webdav-sync-v6 | 真机 4 域 ETag 命中快路径（< 1.5s）提示「已是最新」 |
| [eink-paging-v2-check.txt](eink-paging-v2-check.txt) | eink-paging-v2 | 公共分页引擎 v2 零 postDelayed 静态检查、189 单测与 Robolectric 拦截测试、Debug APK 与 PKT110 真机实测记录 |
| [eink-paging-v2-1-shelf-p1.png](eink-paging-v2-1-shelf-p1.png) | eink-paging-v2 | 真机（PKT110）书架第 1/2 页：精准 5 本完整无裁切，无第 2 页书籍闪屏 |
| [eink-paging-v2-2-shelf-p2.png](eink-paging-v2-2-shelf-p2.png) | eink-paging-v2 | 真机（PKT110）书架左滑第 2/2 页：剩余 5 本瞬时渲染无闪屏 |
| [eink-paging-v2-3-settings.png](eink-paging-v2-3-settings.png) | eink-paging-v2 | 真机（PKT110）「其它设置」页面正常渲染，无 PreferencePager 误判 |
| [search-tab-and-back-check.txt](search-tab-and-back-check.txt) | search-tab-and-back | 底栏搜索 Tab 化与独立搜索页系统返回键修复：198 单测、Debug APK 与 PKT110 真机实测原始记录 |
| [search-tab-and-back.verify.md](search-tab-and-back.verify.md) | search-tab-and-back | AC-1~AC-6 验证结论对照表 |
| [search-tab-and-back-1-tab.png](search-tab-and-back-1-tab.png) | search-tab-and-back | 真机（PKT110）点底栏「搜索」进入 SearchFragment：底栏常驻且搜索图标高亮，无多余返回箭头 |
| [search-tab-and-back-2-back-to-shelf.png](search-tab-and-back-2-back-to-shelf.png) | search-tab-and-back | 真机（PKT110）在搜索 Tab 按系统返回键一次直接回到书架 Tab |
| [eink-zero-animation-check.txt](eink-zero-animation-check.txt) | eink-zero-animation | 全链路去动画静态清零检查、208 单测（API 33+34）与 PKT110 真机冒烟验证记录 |
| [eink-zero-animation.verify.md](eink-zero-animation.verify.md) | eink-zero-animation | AC-1~AC-5 验收标准与验证结果对照 |
| [eink-zero-animation-1-shelf.png](eink-zero-animation-1-shelf.png) | eink-zero-animation | 真机（PKT110）全链路去动画后书架、NoAnimTabLayout 与三底栏正常渲染（0 崩溃） |
| [eink-zero-animation-2-toolbar-menu.png](eink-zero-animation-2-toolbar-menu.png) | eink-zero-animation | 真机（PKT110）书源管理右上角排序 AZ 子菜单已接管为 0ms 页内覆盖层 |
| [eink-zero-animation-3-overflow-menu.png](eink-zero-animation-3-overflow-menu.png) | eink-zero-animation | 真机（PKT110）书源管理右上角 ⋮ 溢出菜单已通过 ActionMenuView 零反射接管为 0ms 页内覆盖层 |
| [eink-paging-and-polish-check.txt](eink-paging-and-polish-check.txt) | eink-paging-and-polish | 剩余列表分页接入、4 管理页等高缓存、弹窗去灰黑框、PopupMenu 清零的静态核查、208 单测与 PKT110 真机验证原始记录 |
| [eink-paging-and-polish.verify.md](eink-paging-and-polish.verify.md) | eink-paging-and-polish | AC-1~AC-4 验收标准与验证结果对照 |
| [eink-paging-and-polish-1-readrecord.png](eink-paging-and-polish-1-readrecord.png) | eink-paging-and-polish | 真机（PKT110）阅读记录页接入 EinkPager v2 后正常渲染，单页自动隐藏翻页栏 |
| [eink-paging-and-polish-2-dialog-border.png](eink-paging-and-polish-2-dialog-border.png) | eink-paging-and-polish | 真机（PKT110）删除确认 AlertDialog：彻底去除背景变灰，外围呈现锐利 1dp 纯黑实线边框 |
| [eink-paging-and-polish-3-search-paged.png](eink-paging-and-polish-3-search-paged.png) | eink-paging-and-polish | 真机（PKT110）搜索结果分页第 1/58 页（共 229 本）：4 本完整无裁切，悬浮按钮位于翻页栏上方零遮挡 |
| [eink-paper-editorial-theme-red.txt](eink-paper-editorial-theme-red.txt) | eink-paper-editorial-theme | 阶段1 TDD Red 证据：EinkTypographyTest 在实现前编译失败（Unresolved reference），证明测试先行且真红 |
| [eink-paper-editorial-theme-green.txt](eink-paper-editorial-theme-green.txt) | eink-paper-editorial-theme | 阶段1 TDD Green 证据：EinkTypographyTest 三档 SDK 全通过，含宋体子集字体体积/字符覆盖/表裁剪详情 |
| [eink-paper-editorial-theme.verify.md](eink-paper-editorial-theme.verify.md) | eink-paper-editorial-theme | AC-1~AC-6 验收标准与验证结果对照（含四阶段落地摘要与残余风险） |
| [eink-paper-editorial-theme-bytecode.txt](eink-paper-editorial-theme-bytecode.txt) | eink-paper-editorial-theme | 字节码级验证：证明 setWillNotDraw(false) 与 getPrimaryTextColor 参数顺序在编译产物中正确（绕开测试缓存） |
| [eink-paper-editorial-theme-commit-plan.txt](eink-paper-editorial-theme-commit-plan.txt) | eink-paper-editorial-theme | 分阶段提交执行清单：四阶段显式 pathspec 文件集、前置条件与自检命令（待用户批准后执行） |
| [eink-paper-editorial-theme-1-bookshelf.png](eink-paper-editorial-theme-1-bookshelf.png) | eink-paper-editorial-theme | 真机（PKT110）书架日间：宋体书名、细框封面、无三图标、两行·元信息、0.5dp 分隔线、纯文字底栏 |
| [eink-paper-editorial-theme-2-bookshelf-page2.png](eink-paper-editorial-theme-2-bookshelf-page2.png) | eink-paper-editorial-theme | 真机（PKT110）书架第 2 页 `2 / 2 · 共 10 本`：4 本完整可见、底部无裁切，证明 bookshelf_v2 缓存键升级生效 |
| [eink-paper-editorial-theme-3-search.png](eink-paper-editorial-theme-3-search.png) | eink-paper-editorial-theme | 真机（PKT110）搜索页：白底 1dp 黑框 3dp 圆角搜索框，右下角圆形黑色 FAB 已移除 |
| [eink-paper-editorial-theme-4-my.png](eink-paper-editorial-theme-4-my.png) | eink-paper-editorial-theme | 真机（PKT110）「我的」页：宋体加粗标题 + 标题下 1dp 通栏线，列表项保持 Preference 原生渲染 |
| [eink-paper-editorial-theme-5-night.png](eink-paper-editorial-theme-5-night.png) | eink-paper-editorial-theme | 真机（PKT110）夜间模式书架：黑底白字全部反白正确，封面细框转白、分隔线可见、顶底栏线条与选中下划线正常 |
| [eink-paper-editorial-theme-6-dialog.png](eink-paper-editorial-theme-6-dialog.png) | eink-paper-editorial-theme | 真机（PKT110）删除确认弹窗（夜间）：宋体标题、1dp 外框、无灰暗蒙层、主按钮实心黑底白字 / 次按钮白底细框 |

| [search-editorial-fix-check.txt](search-editorial-fix-check.txt) | eink-paper-editorial-theme（搜索页修复） | 搜索页视觉修复构建、272 单测（31 套件 0 失败）、真机日/夜间验证与门禁记录 |
| [search-editorial-fix-1-history.png](search-editorial-fix-1-history.png) | eink-paper-editorial-theme（搜索页修复） | 真机日间搜索历史：34dp 细框搜索栏、白底 1dp 细框历史标签（无灰胶囊/缩放动画）、0.5dp 分隔线 |
| [search-editorial-fix-2-results.png](search-editorial-fix-2-results.png) | eink-paper-editorial-theme（搜索页修复） | 真机日间搜索结果：48×64dp 细框封面、宋体书名左对齐、N 源描边徽章、· 串联元信息、2 行完整简介 |
| [search-editorial-fix-3-night-history.png](search-editorial-fix-3-night-history.png) | eink-paper-editorial-theme（搜索页修复） | 真机夜间反白搜索历史：黑底白框与输入框主题色对比清晰 |
| [search-editorial-fix-4-night-results.png](search-editorial-fix-4-night-results.png) | eink-paper-editorial-theme（搜索页修复） | 真机夜间反白搜索结果与翻页栏：`‹ 上一页 | 1 / 3 · 共 18 本 | 下一页 ›` 与全项反白正常 |
| [eink-global-songti-check.txt](eink-global-songti-check.txt) | eink-paper-editorial-theme（全界面宋体） | 全应用界面统一宋体与换源弹窗崩溃修复：276 单测（31 套件 0 失败）、模拟器与真机验收记录 |
| [eink-global-songti-1-bookshelf.png](eink-global-songti-1-bookshelf.png) | eink-paper-editorial-theme（全界面宋体） | 模拟器实拍（日间书架）：顶栏分组 Tab、同步按钮、书名/元信息/底栏/页码全宋体 |
| [eink-global-songti-2-bookinfo.png](eink-global-songti-2-bookinfo.png) | eink-paper-editorial-theme（全界面宋体） | 模拟器实拍（书籍信息）：顶栏、大书名、标签、元信息、简介与底部按钮全宋体 |
| [eink-global-songti-3-toc.png](eink-global-songti-3-toc.png) | eink-paper-editorial-theme（全界面宋体） | 模拟器实拍（目录页）：书名顶栏、Tab、章节列表与页码全宋体 |
| [eink-global-songti-4-webdav-dialog.png](eink-global-songti-4-webdav-dialog.png) | eink-paper-editorial-theme（全界面宋体） | 模拟器实拍（WebDAV 设置与弹窗）：设置列表、弹窗标题、输入框与主次按钮全宋体 |
| [eink-global-songti-5-night.png](eink-global-songti-5-night.png) | eink-paper-editorial-theme（全界面宋体） | 模拟器实拍（夜间模式）：全界面宋体在黑底白字反白主题下正常显示 |
| [legacy-sync-files-cleanup.verify.md](legacy-sync-files-cleanup.verify.md) | legacy-sync-files-cleanup（依据 TODO.md T-8） | T-8 前提消失的核查依据、两个孤儿文件清理的 Red/Green、286 用例全量回归与未覆盖项 |
| [legacy-sync-files-cleanup-1-after-cleanup.png](legacy-sync-files-cleanup-1-after-cleanup.png) | legacy-sync-files-cleanup | 真机（PKT110）清理后书架正常渲染，「全部」共 10 本，`sync_state.json` 已删除 |
| [legacy-sync-files-cleanup-2-sync-ok.png](legacy-sync-files-cleanup-2-sync-ok.png) | legacy-sync-files-cleanup | 真机（PKT110）手动点「同步」后 `lastSuccessAt` 正常推进，无崩溃 |
| [my-page-reorder.verify.md](my-page-reorder.verify.md) | my-page-reorder | 「我的」页重排的静态核查、286 用例、PKT110 真机 AC-1~AC-5 对照与未覆盖项 |
| [my-page-reorder-1-root.png](my-page-reorder-1-root.png) | my-page-reorder | 真机（PKT110）根页 5 项新次序，一屏无翻页条，第 5 项已改名「阅读与关于」 |
| [my-page-reorder-2-read-about.png](my-page-reorder-2-read-about.png) | my-page-reorder | 真机（PKT110）「阅读与关于」二级页，标题与返回箭头正常，4 个子项齐全 |
| [locale-slim-down.verify.md](locale-slim-down.verify.md) | locale-slim-down | 删除 4 个半成品语言包的引用核查、286 用例、PKT110 真机三语与日语回退验证、附带发现 |
| [locale-slim-down-1-traditional.png](locale-slim-down-1-traditional.png) | locale-slim-down | 真机（PKT110）繁体中文「我的」页，补齐的「內容管理」「閱讀與關於」正常显示 |
| [locale-slim-down-2-english.png](locale-slim-down-2-english.png) | locale-slim-down | 真机（PKT110）英文「我的」页，「Reading & About」正确，无中文混入 |
| [values-english-and-locale-gaps.verify.md](values-english-and-locale-gaps.verify.md) | values-english-and-locale-gaps | 四语言包对齐 1342 条、三语无对方语言混入、占位符完整性、286 用例；**真机三语因设备锁屏未完成**，后由用户口述确认关闭（见文末「用户确认补记」） |
| [my-page-exit-button.verify.md](my-page-exit-button.verify.md) | my-page-exit-button | 退出按钮真机验证：边框被裁缺陷的根因与修法、确认对话框、二级页只剩 3 项 |
| [my-page-exit-button-1-button.png](my-page-exit-button-1-button.png) | my-page-exit-button | 真机（PKT110）修复后「我的」页，退出按钮边框完整、右侧留白 56px |
| [my-page-exit-button-2-confirm.png](my-page-exit-button-2-confirm.png) | my-page-exit-button | 真机（PKT110）退出确认对话框，宋体标题、1dp 黑框、无灰暗蒙层 |
| [my-page-exit-button-3-subpage.png](my-page-exit-button-3-subpage.png) | my-page-exit-button | 真机（PKT110）「阅读与关于」二级页，列表只剩书签、阅读记录、关于 |
| [release-v3.26.12-check.txt](release-v3.26.12-check.txt) | release-v3.26.12 | 全量单测 286 用例、文档门禁、updateLog 变更、规格归档清单与 TODO 编号核查的原始输出 |
| [release-v3.26.12-apk.txt](release-v3.26.12-apk.txt) | release-v3.26.12 | Release APK 核验：aapt2 版本信息、apksigner 证书指纹、与上一版对比、签名注入与清理记录 |
| [release-v3.26.12-release.txt](release-v3.26.12-release.txt) | release-v3.26.12 | tag 指向与远端同步核验、GitHub Release 元数据与 APK 资产信息 |
| [bg-dead-code-cleanup-red.txt](bg-dead-code-cleanup-red.txt) | bg-dead-code-cleanup | Red 证据：实现体退化为空操作后 4 个断言失败的命令、行号与差异 |
| [bg-dead-code-cleanup-check.txt](bg-dead-code-cleanup-check.txt) | bg-dead-code-cleanup | Green 与核查：291 用例、Debug 构建、死符号与图片分支的 git grep 零命中、curBgType 等价性论证 |
| [bg-dead-code-cleanup.verify.md](bg-dead-code-cleanup.verify.md) | bg-dead-code-cleanup | AC 对照、过程中修复的 DefaultData 路径缺陷、Red 诚实性说明与残余风险 |
| [pref-sync-red.txt](pref-sync-red.txt) | pref-sync | Red 证据：export/apply 退化为空操作后 5 个断言失败的命令、行号与差异 |
| [pref-sync-check.txt](pref-sync-check.txt) | pref-sync | Green 与核查：311 用例、Debug 构建、61 键白名单与敏感键交集核查、键值 vs 常量名差异 |
| [pref-sync.verify.md](pref-sync.verify.md) | pref-sync | AC 对照、AppConfig 快照/实时读取分析、AC-6 未完整验证的诚实说明与残余风险 |
| [rss-read-record-sync-red.txt](rss-read-record-sync-red.txt) | rss-read-record-sync | Red 证据：merge/limitForUpload 退化后 9 个断言失败的命令、行号与差异 |
| [rss-read-record-sync-check.txt](rss-read-record-sync-check.txt) | rss-read-record-sync | Green 与核查：326 用例、Debug 构建、已读机制与合并策略说明 |
| [rss-read-record-sync.verify.md](rss-read-record-sync.verify.md) | rss-read-record-sync | AC 对照、过程中修复的两个真实缺陷、Red 诚实性说明与残余风险 |
| [readrecord-time-inflation-red.txt](readrecord-time-inflation-red.txt) | readrecord-time-inflation | Red 证据：本机行吸收对端时长（100+50→150 分钟、10+999→1009 分钟），含三次假 Green 的排查记录 |
| [readrecord-time-inflation-green.txt](readrecord-time-inflation-green.txt) | readrecord-time-inflation | Green：全量 345 用例 0 失败、BUILD SUCCESSFUL |
| [readrecord-time-inflation.verify.md](readrecord-time-inflation.verify.md) | readrecord-time-inflation | AC 对照、真机 1234 天观测、历史数据不订正的取舍与残余风险 |
| [readrecord-time-inflation-device.txt](readrecord-time-inflation-device.txt) | readrecord-time-inflation | 真机（PKT110）阅读记录页 UI 树原文：总 1234 天、绍宋单本 1197 天 |
| [about-page-paging.verify.md](about-page-paging.verify.md) | about-page-paging | 关于页改翻页的 AC 对照、过程中修复的两个缺陷、未达成的真机复验 |
| [about-page-paging-1-page1.png](about-page-paging-1-page1.png) | about-page-paging | 模拟器关于页第 1 页：Hero + 设计理念卡片，翻页栏 `1 / 2 · 共 5 项`，无按钮 |
| [about-page-paging-2-page2.png](about-page-paging-2-page2.png) | about-page-paging | 模拟器关于页第 2 页：项目与版本 + 诊断与合规 + 脚注，`2 / 2` |
| [about-page-paging-3-lastpage-bound.png](about-page-paging-3-lastpage-bound.png) | about-page-paging | 末页再左滑仍停在 `2 / 2`，证明无空页 |
| [about-page-paging-4-shelf-regression.png](about-page-paging-4-shelf-regression.png) | about-page-paging | 书架等高模式回归：4 本完整、单页隐藏翻页栏 |
| [pager-variable-height-pages-red.txt](pager-variable-height-pages-red.txt) | pager-variable-height-pages | Red：页数抖动探针、三种估算方案的失败推演、UNSPECIFIED 前提实测 |
| [pager-variable-height-pages-green.txt](pager-variable-height-pages-green.txt) | pager-variable-height-pages | Green：全量 364 用例 0 失败 |
| [pager-variable-height-pages.verify.md](pager-variable-height-pages.verify.md) | pager-variable-height-pages | AC 对照、实现要点、AC-7 未实测的诚实说明 |
| [language-ui-reorder.verify.md](language-ui-reorder.verify.md) | language-ui-reorder（S 档无规格） | 「语言与界面」重排与存储图标配色统一的 AC 对照、像素采样数据、相对路径装错包的教训 |
| [language-ui-reorder-1-day.png](language-ui-reorder-1-day.png) | language-ui-reorder | 真机日间「语言与界面」：6 项新顺序、分隔线完整 |
| [language-ui-reorder-2-icons-day.png](language-ui-reorder-2-icons-day.png) | language-ui-reorder | 真机日间 6 个二级入口图标放大对照：存储与缓存已与其余同色同粗细 |
| [language-ui-reorder-3-night.png](language-ui-reorder-3-night.png) | language-ui-reorder | 真机夜间「其它设置」：图标整体反白，存储图标随主题切换 |
| [language-ui-reorder-4-icons-night.png](language-ui-reorder-4-icons-night.png) | language-ui-reorder | 真机夜间 6 个图标放大对照：全部反白一致 |
| [language-ui-reorder-sample-day.txt](language-ui-reorder-sample-day.txt) | language-ui-reorder | 日间 6 图标像素采样原始输出（前景像素数、覆盖率、平均灰度） |
| [language-ui-reorder-sample-night.txt](language-ui-reorder-sample-night.txt) | language-ui-reorder | 夜间 6 图标像素采样原始输出 |
| [web-service-removal-check.txt](web-service-removal-check.txt) | web-service-removal | 删除清单执行结果、符号清零核查、345 用例与门禁、APK 体积对比、模拟器冒烟 |
| [release-v3.26.120916-check.txt](release-v3.26.120916-check.txt) | release-v3.26.120916 | 版本/签名/体积核验、10 个提交清单、tag 与 Release 信息、签名方式固化与验证 |
| [dead-code-sweep-check.txt](dead-code-sweep-check.txt) | dead-code-sweep | AC-1~AC-12 结构校验、语言包对齐、已删 id 安全性核查、误删事故记录、364 用例、APK 体积对比、门禁 |
| [dead-code-sweep-followup.txt](dead-code-sweep-followup.txt) | dead-code-sweep | AC-16 模拟器 17 页面巡检、两项后续清理的核查与验证、既有 SQLite 异常说明 |
| [dead-code-sweep.verify.md](dead-code-sweep.verify.md) | dead-code-sweep | AC 对照（17 条全部达成）、误删 main_bnv.xml 的事故与教训、残余风险 |
| [dead-code-sweep-1-launch.png](dead-code-sweep-1-launch.png) | dead-code-sweep | AC-16 冷启动：MainActivity 前台，首次弹隐私协议 |
| [dead-code-sweep-2-shelf.png](dead-code-sweep-2-shelf.png) | dead-code-sweep | AC-16 书架（空）：底栏三项、右上角「同步」、空书架提示 |
| [dead-code-sweep-3-my.png](dead-code-sweep-3-my.png) | dead-code-sweep | AC-16「我的」页：5 项入口 + 右上角「退出」按钮 |
| [dead-code-sweep-4-content.png](dead-code-sweep-4-content.png) | dead-code-sweep | AC-16 内容管理：5 项，Web 服务入口已移除 |
| [dead-code-sweep-5-source.png](dead-code-sweep-5-source.png) | dead-code-sweep | AC-16 书源管理：搜索框、全选、反选、删除 |
| [dead-code-sweep-6-webdav.png](dead-code-sweep-6-webdav.png) | dead-code-sweep | AC-16 WebDAV 设置：地址、账号、密码、子文件夹、同步设置 |
| [dead-code-sweep-7-theme.png](dead-code-sweep-7-theme.png) | dead-code-sweep | AC-16 主题设置：夜间模式、软件设置；背景图入口已移除 |
| [dead-code-sweep-8-other.png](dead-code-sweep-8-other.png) | dead-code-sweep | AC-16 其它设置：6 项二级入口 |
| [dead-code-sweep-9-network.png](dead-code-sweep-9-network.png) | dead-code-sweep | AC-16 网络页：恰好 4 项，webPort/webService 已移除 |
| [dead-code-sweep-10-readabout.png](dead-code-sweep-10-readabout.png) | dead-code-sweep | AC-16 阅读与关于：3 项，退出已移至右上角 |
| [dead-code-sweep-11-bookmark.png](dead-code-sweep-11-bookmark.png) | dead-code-sweep | AC-16 书签：空状态 |
| [dead-code-sweep-12-readrecord.png](dead-code-sweep-12-readrecord.png) | dead-code-sweep | AC-16 阅读记录：总阅读时间 0 秒 |
| [dead-code-sweep-13-search.png](dead-code-sweep-13-search.png) | dead-code-sweep | AC-16 搜索页：常驻底栏、搜索框、搜索历史 |
| [dead-code-sweep-14-trash.png](dead-code-sweep-14-trash.png) | dead-code-sweep | AC-16 回收站：空状态 |
| [dead-code-sweep-15-read.png](dead-code-sweep-15-read.png) | dead-code-sweep | AC-16 阅读页：宋体排版、章节标题、页码 1/7、纯色背景 |
| [dead-code-sweep-16-readmenu.png](dead-code-sweep-16-readmenu.png) | dead-code-sweep | AC-16 阅读菜单：10 个控件齐全，无背景图选项 |
| [dead-code-sweep-17-shelf-with-book.png](dead-code-sweep-17-shelf-with-book.png) | dead-code-sweep | AC-16 书架（有书）：test-book、封面、阅读进度、本地分组 |
| [feature-trim-red.txt](feature-trim-red.txt) | feature-trim | 第 2 批 Red：`RulesDomainNoHttpTtsTest` 断言 rules 域不含 httpTTS 的失败输出 |
| [review-svg-click.verify.md](review-svg-click.verify.md) | review-svg-click（TODO.md T-16） | 段评/本章说结论：最新版验证通过；书源走 SVG+点击回调、`ruleReview` 与用户书源无关；排查中排除的假设清单 |
| [review-svg-click-1-para-bubbles.png](review-svg-click-1-para-bubbles.png) | review-svg-click | 最新版模拟器：每段末尾「99+」段评小气泡 |
| [review-svg-click-2-chapter-card.png](review-svg-click-2-chapter-card.png) | review-svg-click | 手机 debug 包：章节「本章说」大卡片 |
| [review-rule-removal.verify.md](review-rule-removal.verify.md) | review-rule-removal（TODO.md T-19） | 死链移除：AC 映射、变更明细、无 TDD 理由、回滚 |
| [review-rule-removal-check.txt](review-rule-removal-check.txt) | review-rule-removal | grep 残留核查、schema v92、全量 369 用例 0 失败、文档门禁输出 |
| [cronet-progress.verify.md](cronet-progress.verify.md) | cronet-progress（TODO.md T-17） | 结论：AC-2/5 单测通过、AC-7/8 通过；AC-1/3/4/6 待设备验证 |
| [cronet-progress-check.txt](cronet-progress-check.txt) | cronet-progress | Red→Green 输出、全量 385 用例、开关动态生效结构核查 |
| [cronet-progress-1-dialog.png](cronet-progress-1-dialog.png) | cronet-progress | 打开开关弹出进度对话框（准备下载） |
| [cronet-progress-2-done.png](cronet-progress-2-done.png) | cronet-progress | 下载到 100%，摘要「已安装」 |
| [cronet-progress-3-failed.png](cronet-progress-3-failed.png) | cronet-progress | 断网下载失败：摘要显示失败 |
| [cronet-progress-4-failed-reason.png](cronet-progress-4-failed-reason.png) | cronet-progress | 失败摘要含真实原因（Unable to resolve host） |
| [read-aloud-orphan.verify.md](read-aloud-orphan.verify.md) | read-aloud-orphan（TODO.md T-18） | 朗读高亮孤儿链清理：AC 映射、保留搜索高亮、模拟器验证 |
| [read-aloud-orphan-check.txt](read-aloud-orphan-check.txt) | read-aloud-orphan | 残留 grep 核查、条件简化、搜索高亮链路存活计数、385 用例输出 |
| [read-aloud-orphan-1-search-highlight.png](read-aloud-orphan-1-search-highlight.png) | read-aloud-orphan | 模拟器：搜索"2000"命中并红色高亮 + 下划线 |
| [no-pager-buttons-check.txt](no-pager-buttons-check.txt) | no-pager-buttons（TODO.md T-12） | showButtons 现状、滑动手势接线、385 用例、模拟器实测记录 |
| [no-pager-buttons.verify.md](no-pager-buttons.verify.md) | no-pager-buttons（TODO.md T-12） | AC 映射、调查纠正 T-12 原描述、未覆盖项 |
| [no-pager-buttons-1-shelf.png](no-pager-buttons-1-shelf.png) | no-pager-buttons | 模拟器书架底栏 `1 / 2 · 共 11 本` 无按钮 |
| [no-pager-buttons-2-readconfig-page1.png](no-pager-buttons-2-readconfig-page1.png) | no-pager-buttons | 阅读设置「排版」`1 / 2 · 共 6 项` 无按钮 |
| [no-pager-buttons-3-readconfig-page2.png](no-pager-buttons-3-readconfig-page2.png) | no-pager-buttons | 阅读设置「排版」滑动到 `2 / 2 · 共 6 项` |
| [release-v3.26.1216-check.txt](release-v3.26.1216-check.txt) | release-v3.26.1216 | 发布前物料核对：updateLog 新增节、规格归档与门禁、385 用例单测 |
| [release-v3.26.1216-apk.txt](release-v3.26.1216-apk.txt) | release-v3.26.1216 | Release APK 核验：包名/versionCode 17407/versionName 3.26.121610/证书 SHA-256 一致 |
| [release-v3.26.1216-release.txt](release-v3.26.1216-release.txt) | release-v3.26.1216 | 远端核验：annotated tag v3.26.121610、GitHub Release 与 APK 资产 |
