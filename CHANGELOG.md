# 变更记录

## 待发布

- iOS / iPadOS 16+ 个人侧载预览。新增 SwiftUI 客户端，复用现有服务的账号、个人与共同计划、专注、轻拍、奖励和配对。详见 [安装及验证说明](ios/README.md)。
- 新增独立的 iOS 构建流程，使用 macOS 编译并校验 arm64 IPA，手动从 main 触发时发布预览附件。签名在用户本机完成，不影响 Android 正式版更新和生产服务。需真机复核签名、分屏、大字号、后台恢复及双人同步，暂不支持后台提醒。

## 2.6.0 · 2026-12-31

- **学习计划与双人自习室闭环重设计、待兑现券撤回、货架拖动排序与自由计时任务（`v2.6.0`）**：
  - **学习计划 ↔ 自习室闭环与服务端统计升级（向后兼容增量）**：服务端新增索引 `ix_focus_plan_user`；计划接口返回 `my_focused_minutes` 与 `partner_focused_minutes`（累计真实完成专注分钟，覆盖本人、伴侣、未配对与解绑后四视角）；专注结算接口 `POST /api/v1/focus/{session_id}/finish` 新增 `linked_plan` 摘要字段，将专注完成与计划打卡无缝衔接。
  - **Android 首页「今日学习计划」重设计**：标题旁新增 `已完成 X/Y` 进度胶囊，列表按未完成优先排序，打卡改为乐观更新（失败自动回滚）；计划卡片直接呈现专注进度（番茄模式显示 `已专注 X/Y 分钟` 与 4dp 进度条，自由计时显示 `自由计时 · 已专注 X 分钟`，支持双行换行防 `360dp @ 1.3x` 截断），进行中的关联计划高亮并展示呼吸脉冲「专注中 / 已暂停」胶囊直达自习室；右侧操作精简为聚焦按钮 + `⋯` 溢出菜单并支持轻点卡片编辑；计划编辑器升级为分段式「番茄倒计时 / 自由计时」切换与 `-5m` / `+5m` 自定义时长步进。
  - **Android「双人自习室」体验重设计**：准备态重排布局使 `开始专注` 主按钮在 `360dp` 首屏无需滚动即可触达，并修复切回 Tab 时旧预设覆盖关联计划/模式的问题；「跟 Ta 一起学」智能同步同桌的科目、计时模式与番茄时长；专注进行态新增关联计划徽章、实时预估星光与下一档长专注奖励里程碑，以及 `< 60s` 提前结算二次确认弹窗；结算面板为未完成关联计划内联展示累计专注时长与一键「顺便完成计划打卡 (+5✨)」。
  - **待兑现奖励券撤回、货架拖动排序与自由计时任务**：
    - **未确认兑换的券可撤回**：在「已兑券夹」待兑现券卡片新增「撤回兑换」及确认弹窗；服务端新增 `POST /api/v1/rewards/{reward_id}/withdraw`，原子移除待兑现记录并将星光精确退回原付款方（普通商品退个人池、特殊商品退共同池），不改动共学树累计成长值，不影响货架已自动补新的券。
    - **兑换货架支持拖动调整位置**：Android 奖励货架左侧新增拖动手柄（支持手柄拖动与卡片长按拖动、自动滚动与乐观更新），iOS 支持 `.onMove` 排序；服务端新增 `POST /api/v1/rewards/reorder`（支持全量与按池子集保位重排），双人实时同步。
    - **支持自由计时任务**：服务端 `plans` 表新增 `timer_mode`（`pomodoro` / `free`）字段与存量 `[free]` 备注一次性幂等迁移；建立/编辑计划可切换「自由计时」（`target_minutes = 0`），带入自习室自动进入自由正计时模式。
  - **全端同步、生产升级与双端发布**：Windows 11 桌面端（`desktop/`）与 iOS 预览端（`ios/`）同步适配未完成优先排序、专注进度展示与「专注中」快捷切换；全端版本统一同步至 `2.6.0`（Android `versionCode = 16`、`versionName = "2.6.0"`，`pyproject.toml`、`server/config.py`、`desktop/Cargo.toml`、`ios/project.yml`），完成生产服务端在线 SQLite 热备份、无损迁移升级与 13 步公网 E2E 核验，以及 GitHub Release `v2.6.0` 双端签名交付。
  - **涉及模块**：`server/`（`db.py`、`plans.py`、`focus.py`、`nudges.py`、`manage.py`、`config.py`）、`tests/`（`test_plans_checkins.py`、`test_focus_timer.py`、`test_nudges_resonance.py`、`test_e2e_sync.py`）、`android/`（`Models.kt`、`ApiClient.kt`、`StudyRepository.kt`、`NavGraph.kt`、`HomeDashboardScreen.kt`、`FocusRoomScreen.kt`、`RewardsScreen.kt`、`ModelsParsingTest.kt`、`StudyStateTest.kt`、`app/build.gradle`）、`desktop/`（`models.rs`、`storage.rs`、`api.rs`、`main.rs`、`ui/todo_view.rs`、`Cargo.toml`、`Cargo.lock` 及集成测试）、`ios/`（`Study.swift`、`Deskmate.swift`、`project.yml`）、`pyproject.toml` 与 `docs/releases/2.6.0.md`。 [版本记录](docs/releases/2.6.0.md)

## 2.5.1 · 2026-12-10

- **奖励券入口整合至互动页 & 暖心互动视觉全面升级（`v2.5.1`）**：
  - **入口整合与 4 栏底栏回归**：恢复 `共学 | 自习室 | 互动 | 我的` 经典 4 栏底栏（「互动」角标聚合未读轻拍与待兑现券数）；在「暖心互动」中新增「约定奖励券」主入口卡（展示三池星光余额、货架/券夹数量与待兑现提示），支持一键进入独立全屏「兑换货架」或直达「已兑券夹」，二级奖励页配备顶栏返回箭头并隐藏底栏以释放展示空间。
  - **暖心互动页面重设计**：升级「同桌共学日报」明信片（双人头像徽章 + `双人专注 / 同频共学 / 今日打卡` 三栏指标卡 + 连续火苗胶囊）；将「轻拍一下 Ta」4 项预设重构为对称 2×2 彩色快捷卡片网格并优化自定义消息输入区；升级「互动时间线」未读圆点、双方头像色阶、左侧竖条回应气泡与已读/待查收状态。
  - **全端版本同步与发布**：同步 Android（`versionCode = 15`、`versionName = "2.5.1"`）、Python 项目（`pyproject.toml`）、服务端健康检查版本（`server/config.py`）与 Windows 桌面端（`desktop/Cargo.toml`）至 `2.5.1`，完成 Android 15 模拟器 `360dp @ 1.0x / 1.3x` 视觉核验与 GitHub Release `v2.5.1` 双端签名交付（服务端无接口与表结构变更，生产服务端保持 `v2.5.0` 稳定运行）。
  - **涉及模块**：`android/`（`ui/components/Components.kt`、`ui/navigation/NavGraph.kt`、`ui/screens/NudgeInteractScreen.kt`、`ui/screens/RewardsScreen.kt`、`app/build.gradle`）、`pyproject.toml`、`server/config.py`、`tests/test_e2e_sync.py`、`desktop/Cargo.toml`、`desktop/Cargo.lock` 与 `docs/releases/2.5.1.md`。 [版本记录](docs/releases/2.5.1.md)

## 2.5.0 · 2026-12-10

- **独立奖励兑换券页、「已兑券夹」与兑换原位自动补新（`v2.5.0`）**：
  - **独立「奖励」底部导航页（`RewardsScreen`）**：将约定奖励券及三池星光钱包从「暖心互动」中完整拆分出来，在底栏新增「奖励」入口（`共学 | 自习室 | 互动 | 奖励 | 我的`），存在待兑现券时于底栏角标展示待兑现数量；「暖心互动」同步精简为共学日报、快捷轻拍与互动时间线。
  - **双区分离（「兑换货架」与「已兑券夹」）**：在「奖励」页内置双池切换器——「兑换货架」仅展示可兑换约定券（支持全部 / 普通·个人 / 特殊·共同筛选与新建/编辑/删除），「已兑券夹」统一承接所有已兑换过的约定券（按待兑现置顶、已兑现归档排序，支持全部 / 待兑现 / 已兑现筛选，展示兑换人、时间与「确认兑现」/「再上架一张」/「删除记录」）。
  - **兑换原位自动生成新券与存量迁移**：服务端在 `rewards` 表新增 `sort_order` 槽位字段；每次兑换成功时，原券原子转入待兑现并移入「已兑券夹」，同时在**原槽位（`sort_order` 不变）**自动生成一张新的可兑换券并返回 `replacement_reward`。老数据库升级执行 `db.initialize()` 时一次性幂等补齐槽位序号，并为活跃双人关系中历史已兑换/已兑现且货架尚无同名同池的约定券按原位置自动补一张新券；编辑或删除货架券不影响「已兑券夹」历史记录，未配对与解绑后视角同步清空。
  - **全端版本同步与上线**：同步 Android（`versionCode = 14`、`versionName = "2.5.0"`）、Python 项目（`pyproject.toml`）、服务端健康检查版本（`server/config.py`）与 Windows 桌面端（`desktop/Cargo.toml`）至 `2.5.0`，完成生产服务端热备份与无损迁移升级及 GitHub Release `v2.5.0` 双端交付。
  - **涉及模块**：`server/db.py`、`server/nudges.py`、`server/config.py`、`pyproject.toml`、`tests/test_nudges_resonance.py`、`tests/test_e2e_sync.py`、`tools/verify_live.py`、`android/`、`desktop/Cargo.toml`、`desktop/Cargo.lock` 与 `docs/releases/2.5.0.md`。 [版本记录](docs/releases/2.5.0.md)

## 2.4.1 · 2026-12-08

- **修复 Android 灵动岛下方区域无法点击问题（`v2.4.1`）**：
  - **修复收起后透明展开窗常驻拦截点击**：`FocusIslandView` 在专注/休息/预览计时进行中收起灵动岛时，呼吸光点动画（`shouldPulse`）此前导致帧回调永远无法进入收口分支，使 `setEnvelope(false)` 不被执行，悬浮窗持续停留在展开态宽尺寸（`336dp × ~190dp`）并静默吞掉下方所有点击；现将收口判定（`IslandLayoutMath.shouldCloseEnvelope`）独立于光点脉冲执行，并在 `FloatingIslandController` 显式同步收起态窗口高度，收起后即时缩回紧凑胶囊边界。
  - **收紧收起态下缘与防误触**：将居中挖孔机型的状态栏下缘可点区从 `16dp–20.6dp` 收紧至 `8dp`（不再侵入常规应用顶部搜索栏/标签栏，且与展开卡片 `panelY` 零重叠），无挖孔回退场景保持与视觉胶囊等高（`0dp` 多余外溢）；为胶囊头部补齐滑动容差取消（下滑不再误触发）与展开态悬浮窗空白边距点击收起。
  - **全端版本同步与发布**：同步 Android（`versionCode = 13`、`versionName = "2.4.1"`）、Python 项目（`pyproject.toml`）、服务端健康检查版本（`server/config.py`）与 Windows 桌面端（`desktop/Cargo.toml`）至 `2.4.1`，完成 GitHub Release `v2.4.1` 双端交付（服务端无接口与表结构变更，生产服务端保持 `2.4.0` 运行无需迁移）。
  - **涉及模块**：`android/`（`island/CameraDock.kt`、`island/FocusIslandView.kt`、`island/FloatingIslandController.kt`、`IslandPlatformTest.kt`、`app/build.gradle`）、`pyproject.toml`、`server/config.py`、`tests/test_e2e_sync.py`、`desktop/Cargo.toml`、`desktop/Cargo.lock` 与 `docs/releases/2.4.1.md`。 [版本记录](docs/releases/2.4.1.md)

## 2.4.0 · 2026-12-08

- **双人独立个人积分池、实时同频共同积分池与普通/特殊商品分池兑换（`v2.4.0`）**：
  - **独立个人积分池（按账号保存）**：每位用户拥有独立的个人星光池（`users.starlight_points` / `users.total_starlight_earned`），专注（`1 分钟 = 1 点` + 满 `25/45/60` 分钟 `+5/+10/+15` 长专注奖励）与计划打卡（每次 `+5`，每人每日最多 3 次）均计入个人积分池；未配对时照常计分，解绑后个人积分完整保留。
  - **共同积分池（仅两人实时一起学习时累加）**：新增专注分段记录 `focus_segments` 与去重共学区间 `couple_co_study_intervals`，结算时按两人真实重叠的活跃专注分钟数计分（排除暂停与超时未结算时段，重叠区间严格去重不重复累加，`1 分钟 = 1 点`），每日首次实时同频共学（重叠满 1 分钟）额外奖励 `+20` 进入共同池；非同时段的同日错峰学习不再触发共同池加分。
  - **约定奖励券分池兑换**：奖励券新增 `pool_type`（`personal` 普通商品 / `shared` 特殊商品），普通商品仅扣兑换人自己的个人星光池，特殊商品仅扣双人共同星光池；支持在创建与编辑尚未兑换的奖励券时切换类型，并支持按池筛选。
  - **共学树与存量无损迁移**：共学树累计成长值（`couples.total_starlight_earned`）继续汇总配对期间双方个人产出与共同池新增产出，升级节奏保持不变；老数据库升级时一次性幂等将原 `couples.starlight_points` 平分（奇数向上取整）至双方个人积分池，共同积分池从 0 起步，存量奖励券默认归为普通商品（`personal`），共学树等级与历史专注分钟数完整保留。
  - **全端同步与发布**：Android 端同步更新首页双人卡片（双方独立个人星光 + 共学树卡片共同池与今日同频分钟数）、自习室（个人/共同星光分栏结算面板、规则提示与今日记录标签）、互动页（三池钱包概览卡、普通/特殊筛选与分池编辑/兑换）与解绑说明，并完成 Android 15 模拟器 `360dp @ 1.0x / 1.3x` 窄屏视觉核验；Windows 桌面端同步扩展 DTO 与结算/打卡轻提示。同步全端版本号至 `2.4.0`（Android `versionCode = 12`），完成生产服务端热备份升级与 GitHub Release `v2.4.0` 双端交付。
  - **涉及模块**：`server/`、`tests/`、`android/`、`desktop/`、`tools/verify_live.py`、`README.md` 与 `docs/releases/2.4.0.md`。 [版本记录](docs/releases/2.4.0.md)

## 2.3.0 · 2026-12-08

- **品牌升级为「同桌 Deskmate」、全新书桌几何 Logo、桌面端深色/书卷主题与单实例防重复修复（`v2.3.0`）**：
  - **品牌与视觉体系升级**：对外品牌名正式升级为 **「同桌 Deskmate」**（口号：「隔着屏幕，也做彼此的同桌。」），保留 Android 包名（`top.tiantaishiju.twinstudy`）、仓库名、数据目录与服务路径 `/twinstudy`，老版本可直接覆盖升级、无损保留全部历史数据。
  - **全新书桌几何 Logo 与品牌套件**：由单一几何源（`tools/brand/generate_brand_assets.py`）统一生成 `docs/brand/`（SVG 图标/图形标、512px PNG、亮/暗色 README 横幅、1280×640 社交预览图）、Windows 多分辨率 `desktop/assets/deskmate.ico`（16–48px 32 位 DIB + 64–256px PNG，内嵌至 `.exe` PE 资源与系统托盘）及 Android 三层自适应图标（`ic_launcher_fg.xml` / `ic_launcher_bg.xml` / `ic_launcher_mono.xml`）、登录页矢量标与状态栏单色剪影。
  - **Windows 11 桌面端单实例防重复与托盘清理**：新增按数据目录隔离的 Win32 命名互斥量与跨进程唤醒事件（`desktop/src/single_instance.rs`），在后台托盘常驻时再次启动会在 ~45ms 内唤醒并置前已有窗口、不再叠加进程或托盘图标；退出时主动释放 `TrayController` 即时清理托盘图标。
  - **桌面端新增护眼暗色与书卷排版主题**：内置主题扩展至 8 套（新增 **深夜墨韵**护眼暗色与 Win11 DWM 暗色联动、**素纸书墨**书卷浅色），字体扩展至 4 套（新增 **书韵宋**），设置内提供实时排版预览条；同步重写商业化产品风 `README.md`。
  - **Android 端更新器与文案同步**：应用名更新为「同桌」，同步登录页/首页/设置/通知与灵动岛文案；`AppUpdates` 优先匹配 `Deskmate-v*.apk` 并向下兼容 `TwinStudy-v*.apk`（本次 Release 同步提供双命名同签名安装包以兼容 `v2.2.0` 及之前版本内建更新）。
  - **全端版本同步与上线**：同步 `server/config.py`、`pyproject.toml`、`android/app/build.gradle`（`versionCode = 11`、`versionName = "2.3.0"`）与 `desktop/Cargo.toml` 为 `2.3.0`，完成生产服务端升级与 GitHub Release `v2.3.0` 双端交付。
  - **涉及模块**：`tools/brand/`、`docs/brand/`、`docs/screenshots/`、`README.md`、`AGENTS.md`、`android/`、`desktop/`、`server/`、`tests/` 与 `docs/releases/2.3.0.md`。 [版本记录](docs/releases/2.3.0.md)

## 2.2.0 · 2026-12-06

- **双人共养小树数值重构、自习室体验、动效触觉反馈升级与 Windows 11 轻量化桌面端正式上线（`v2.2.0`）**：
  - **双人共养小树成长机制与数值系统重设计**：
    - 确立长线 6 阶 + 无限年轮成长体系：`Lv.1 嫩芽萌动 (0)` → `Lv.2 晨露小苗 (300)` → `Lv.3 向阳枝桠 (1,500)` → `Lv.4 繁花初绽 (5,000)` → `Lv.5 星光树冠 (12,000)` → `Lv.6 双星守望树 (24,000)` → `Lv.7+ 守望年轮·第 N 圈`（每 `+8,000` 升 1 圈，永不封顶，`EnergyTreeCanvas` 同步叠加金色年轮光环）。
    - 重构星光与成长值防刷产出规则：配对专注按真实时长 `1 分钟 = 1 点`（取消 1 分钟保底 5 点），单次满 `25 / 45 / 60` 分钟分别额外奖励 `+5 / +10 / +15`；每日同频共学加成提升至 `+20`；计划打卡调整为 `+5` 且每人每日最多计 3 次奖励（取消勾选自动回退配额）。
    - 同步校准约定奖励券默认与快捷推荐价位为 `120 / 240 / 500✨`（默认 `240✨`，保留 `10–5000` 合法区间兼容老数据）。
    - 补全 `CoupleSummary` 与 `/focus/{id}/finish` 成长详情及「我/Ta」贡献分钟数，覆盖本人、伴侣、未配对（领养预览）与解绑/重绑重置四视角；首页 `EnergyTreeCard` 保持直接清爽展示（不展示成长图鉴弹窗，无浇水入口）。
  - **自习室界面体验优化**：顶部栏新增手动刷新按钮；新增四视角 `PartnerPresenceStrip`（含伴侣专注中一键「跟 Ta 一起学」与 `+20✨` 同频加成提示）；计时准备/进行态采用 `AnimatedContent` 平滑切换，补全 `<60s` 结算提示、配对星光规则提示、关联计划时长与取消关联标签；针对 `360dp @ 1.3x` 适配 `FocusRingCanvas` 自由计时 8 字符时钟字号与进行态 `FlowRow` 头部；近 7 日对比柱状图支持柱高动画、7 日总计胶囊与点击单日查看；结算面板仅在配对时展示长专注奖励、同频加成、小树阶段进度与升级庆祝条。
  - **核心流程视觉动效与触觉反馈**：新增集中式 `TwinHaptics` 与纯 Kotlin `TwinFeedbackEngine` 状态机（基于 `View.performHapticFeedback`，不新增额外震动权限且跨 10 秒轮询去重）；增强 `EnergyTreeCanvas` 枝叶轻晃、双色专注光晕、年轮光环与升级星光绽放动效，以及 `FocusRingCanvas` 启停脉冲、计划打卡弹簧回弹与结算积分滚动。
  - **番茄钟自动课间休息与计时震动设置**：
    - 仅在番茄钟自然倒计时归零（`00:00`）完成结算时自动开启本地休息倒计时（不改后端表结构，支持杀进程/切后台恢复）；按当日完整番茄轮次 `1→2→3→4` 累计，前 3 轮触发 **5 分钟课间短休**，第 4 轮自动升级为 **15 分钟深度长休**并归零重算（跨天自动归零；手动提前结算、放弃、自由计时或跳过短休不清零轮次）。
    - 自习室新增极简暖琥珀色休息视图（倒计时圆环 + 轮次胶囊 + 放松提示 + 唯一「跳过休息」按钮），结算弹窗联动展示已自动进入短/长休，休息结束后发通知并回到准备态自动保留上一轮科目与时长。
    - `FocusTimerService`、应用内开孔灵动岛、桌面悬浮胶囊与实况通知无缝衔接休息模式（暖琥珀色胶囊显示剩余时间，展开与通知栏仅保留一键「跳过休息」）。
    - 在「我的 → 通知与显示」新增 **「计时到点震动提醒」** 开关（**默认关闭**），仅控制番茄钟自然归零与休息结束提醒震动（震感与界面轻触觉保持一致，关闭时通知静默不震动）；其余界面交互触觉反馈保持常开。
  - **新增 Windows 11 轻量化配套桌面端（`desktop/`）**：
    - 基于 Rust + `egui` + `egui_software_backend` + `winit` + `softbuffer` + `ureq` + `windows-sys` 构建单文件绿色可执行程序（~`9.4 MB`，运行内存 ~`36–74 MB`），聚焦 Todo 待办管理、番茄钟/自由计时、自动 5/15 分钟课间休息、低存在感悬浮迷你小窗（`332×92` 展开条与 `2.5s` 自动收缩 `172×76` 胶囊）、窗口置顶/40%–100% 透明度/位置锁定/80%–140% 缩放/系统托盘、8 套主题（双影暖绿默认 + 晴空蓝/樱花粉/薄荷绿/薰衣紫/静谧灰 + **素纸书墨**与**深夜墨韵**护眼暗色主题）与 4 套字体风格（雅黑 / 等线 / 圆体 / **书韵宋**），设置内提供实时时钟与排版预览条，默认连接生产地址 `https://tiantaishiju.top/twinstudy` 并支持离线使用。
    - 完成交互修复与视觉打磨：全局禁用静态标签选中与拖拽粘连防护、Win11 原生 DWM 圆角/暗色模式与主题细边、无斜杠 `0` 的 Bahnschrift / Segoe UI Semilight 等宽对齐数字时钟、零额外内存占用的半粗体层级；内嵌与 Android 端统一的多分辨率双叶星光 Windows PE `.ico` 图标与版本信息（覆盖资源管理器、桌面快捷方式、任务栏、Alt+Tab 与系统托盘）；修复展开计时卡片切入迷你小窗偶发高度未收缩问题（按钮区点击微抖动不再误触发 `StartDrag`、窗口尺寸同步持续校验真实 Win32 客户区并自愈、禁用 `WS_MAXIMIZEBOX` 与主线程托盘唤醒）。
  - **基线保持与全端版本同步**：完整保留暖色视觉体系、约定奖励券直接兑换、Q 弹灵动岛与 Android 16 实况通知、应用内 GitHub 检查更新及折叠式个人设置；同步统一 `server/config.py`、`pyproject.toml`、`android/app/build.gradle`（`versionCode = 10`、`versionName = "2.2.0"`）与 `desktop/Cargo.toml` 为 `2.2.0`，完成生产服务端升级与 GitHub Release `v2.2.0` 双端交付。
  - **涉及模块**：`server/`、`android/`、`desktop/`、`tests/`、`README.md` 与 `docs/releases/2.2.0.md`。 [版本记录](docs/releases/2.2.0.md)

## 2.1.0 · 2026-12-05

- **v2 开发基线（`v2.1.0`）**：
  - 确立 `v2` 分支基线，清理过往版本记录与冗余文档，以独立干净的工作区承接后续迭代。
  - 采用温暖活泼的视觉体系（暖奶油画布 `#FAF7F2`、松绿 `#2F6F5E`、珊瑚橙 `#D96B52`、琥珀星光 `#C98A2C`），完整包含双人共学首页、双人自习室、暖心互动与约定奖励券（编辑/删除/直接兑换）、折叠式「我的与设置」、应用内 GitHub 检查更新，以及前摄开孔 Q 弹灵动岛与 Android 16 实况通知适配。 [版本记录](docs/releases/2.1.0.md)
