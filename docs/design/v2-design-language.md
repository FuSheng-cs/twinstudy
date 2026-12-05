# 双影共学 2.0 设计语言

> 从容 · 秩序 · 克制。2.0 只重做界面，接口、数据结构和业务流程与 1.3.x 一致。

## 三条原则

| 原则 | 含义 | 在界面里的做法 |
| --- | --- | --- |
| 从容 | 不催促、不喧哗，留出呼吸 | 页面左右 20dp、分组间 28dp；动效统一缓出、不弹跳；大数字用细体；文案短、语气平 |
| 秩序 | 信息有固定位置与层级 | 题眉 → 标题 → 分组标题 → 卡片的固定结构；8dp 网格；四档圆角；同类信息同一种组件 |
| 克制 | 颜色、装饰、强调只在必要处出现 | 页面是「纸与墨」，颜色只表达含义（我 / Ta / 星光 / 错误）；界面文案不加 emoji；一个区域最多一个实底主按钮 |

## 色彩（`ui/theme/Theme.kt` · `TwinColors`）

| 角色 | Token | 用途 |
| --- | --- | --- |
| 纸 | `BgCanvas` `#F4F2ED` | 页面、底栏、面板底色 |
| 卡片 | `SurfaceCard` `#FDFCF9` | 卡片、输入框、对话框 |
| 浅底 | `SurfaceMuted` / `SurfaceSunken` | 次要按钮、分段控件轨道、进度轨道、头像底 |
| 细线 | `BorderSubtle` / `BorderStrong` | 卡片描边与分隔线 / 未选中胶囊、空心勾选 |
| 墨 | `InkPrimary` / `InkSecondary` / `InkTertiary` / `InkDisabled` | 正文与标题 / 说明 / 题眉、元信息 / 不可用 |
| 我 · 主操作 | `SagePrimary` 松绿，`SageContainer` | 我的数据、主按钮、选中、进度 |
| Ta | `CoralPartner` 陶土，`CoralContainer` | 伙伴数据、轻拍、绑定 |
| 星光 | `AmberStarlight` 赭金，`AmberContainer` | 星光余额、奖励券、暂停态 |
| 错误 | `ErrorRed`，`ErrorContainer` | 错误、删除等破坏性操作 |

规则：

- 不新增颜色。需要「带一点颜色」时用 `TwinTone`（Neutral / Sage / Partner / Starlight / Error）。
- 浅色容器（`*Container`）只做大面积底色，不和同色描边叠加。
- 选中态用墨色实底（`TwinChip`）或白色滑块（`TwinSegmentedControl`），不用彩色实底。

## 字阶（`MaterialTheme.typography`）

| 样式 | 规格 | 用途 |
| --- | --- | --- |
| `displayLarge` / `displayMedium` / `displaySmall` | 60 / 44 / 32sp Light，等宽数字 | 计时、今日分钟、星光余额等关键数字 |
| `headlineLarge` | 28sp Medium | 页面标题（`TwinTopBar`） |
| `headlineMedium` | 22sp Medium | 面板标题（`TwinSheetHeader`） |
| `titleLarge` | 18sp Medium | 对话框标题 |
| `titleMedium` | 16sp Medium | 分组标题、卡片标题 |
| `titleSmall` | 14sp Medium | 名字、小数值 |
| `bodyLarge` / `bodyMedium` / `bodySmall` | 16 / 14 / 12sp | 输入与列表 / 正文 / 元信息 |
| `labelLarge` | 14sp Medium | 按钮、胶囊、分段 |
| `labelSmall` | 11sp Medium，字距 1.2sp | 题眉 `TwinOverline` |

不用 Bold 制造层级，最多到 SemiBold（底栏选中、今日标记）。所有数字加 `fontFeatureSettings = "tnum"`。

## 间距、圆角、动效

- `TwinSpace`：4 / 8 / 12 / 16 / 20 / 24 / 32 / 40；`page = 20`、`card = 20`、`stack = 12`（卡片间）、`section = 28`（分组间）。
- `TwinShapes`：`control` 14dp（按钮、输入框）、`card` 20dp、`sheet` 顶部 28dp、`pill` 全圆。
- `TwinMotion`：`standard()` 280ms 缓出，`exit()` 160ms；进度类用 `LONG` 420ms。按压统一 `twinPressScale`（0.98）。不使用弹簧回弹（专注胶囊除外，它有独立的物理动效）。

## 页面骨架

```
TwinTopBar(overline = 日期或上下文, title = 页面标题, trailing = 1–2 个 TwinIconButton)
LazyColumn(contentPadding = 20dp 左右, 卡片间距 12dp)
  [错误 TwinErrorBanner]
  [核心卡片：今日 / 计时 / 关系]
  TwinSectionHeader(title, caption, action)   ← 分组之间额外 +20dp 顶部留白
  [同类卡片 …]
```

## 组件清单（`ui/components/Components.kt`）

| 组件 | 说明 |
| --- | --- |
| `TwinTopBar` | 题眉 + 28sp 标题 + 副标题，处理状态栏与开孔 |
| `TwinSectionHeader` | 分组标题 + 灰色说明 + 右侧文字操作 |
| `TwinOverline` | 小号题眉 |
| `TwinCard` / `TwinListGroup` / `TwinListItem` / `TwinDivider` | 卡片、列表分组、列表行、细分隔线 |
| `TwinPrimaryButton` / `TwinSecondaryButton` / `TwinTextButton` / `TwinIconButton` | 实底主按钮（支持 `loading`、`leadingIcon`）、纸色次按钮（传 `borderColor` 变描边）、文字按钮、44dp 图标按钮 |
| `TwinChip` / `TwinSegmentedControl` | 可换行的多选项 / 2–4 个互斥选项 |
| `TwinTag` / `TwinAvatar` / `TwinStat` / `TwinProgressBar` | 小标签、emoji 头像、数值 + 标签、细进度条 |
| `TwinTextField` | 统一的输入框 |
| `TwinBottomSheet` / `TwinSheetHeader` / `TwinAlertDialog` | 面板、面板标题、确认对话框（`destructive` 用红色动词） |
| `TwinBanner` / `TwinErrorBanner` / `TwinLoadingCard` / `TwinEmptyState` | 提示、错误、加载、空状态 |
| `FocusRingCanvas` / `EnergyTreeCanvas` / `SevenDayComparisonChart` | 计时圆环（刻度 + 端点）、能量树、近七日双人柱状图 |

## 文案

- 界面固定文案不加 emoji。用户内容（头像、昵称、留言、奖励名）原样展示。
- 发给服务端的内容保持 1.3.x 的原文，例如轻拍回复「收到 💪」，避免改变对方看到的内容。
- 按钮用动词（「保存计划」「删除」「绑定」），确认框标题直接陈述后果。

## 验收

- 360dp 宽（vivo X100）默认字号与 1.3 倍字号下无截断、无单字折行。
- 本人、伙伴、未配对、解绑后四种视角都检查过。
- 触控目标不小于 44dp。
