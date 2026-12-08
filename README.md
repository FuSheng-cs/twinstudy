<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/brand/banner-dark.png" />
    <source media="(prefers-color-scheme: light)" srcset="docs/brand/banner.png" />
    <img src="docs/brand/banner.png" alt="同桌 Deskmate — 隔着屏幕，也做彼此的同桌。" width="100%" />
  </picture>
</p>

<p align="center">
  <a href="https://github.com/FuSheng-cs/twinstudy/releases/latest">
    <img src="https://img.shields.io/github/v/release/FuSheng-cs/twinstudy?label=Release&color=2F6F5E&style=flat-square" alt="Latest Release" />
  </a>
  <img src="https://img.shields.io/badge/Android-10%2B-2F6F5E?style=flat-square&logo=android&logoColor=white" alt="Android 10+" />
  <img src="https://img.shields.io/badge/Windows-11%20x64-2D4859?style=flat-square&logo=windows11&logoColor=white" alt="Windows 11 x64" />
  <img src="https://img.shields.io/badge/Backend-FastAPI%20%2B%20SQLite-6B7A75?style=flat-square" alt="FastAPI + SQLite" />
</p>

<p align="center">
  <a href="#快速开始">下载体验</a> ·
  <a href="#核心功能">核心功能</a> ·
  <a href="#桌面端预览">桌面端预览</a> ·
  <a href="#自建与本地开发">自建与开发</a> ·
  <a href="CHANGELOG.md">更新日志</a>
</p>

---

**同桌（Deskmate）** 是一款面向双人共学与轻量专注的跨端应用，提供 **Android 客户端**、**Windows 11 原生桌面端** 与可自托管的 **FastAPI 服务端**。

两个人用邀请码成为同桌后，可以共享今日计划、进入同一间自习室、并肩种一棵会生长的共学树，并用共同攒下的星光兑换约定奖励。单人使用时，它同样是一款干净克制的番茄钟与待办工具。

> 原名「双影共学 · TwinStudy」。本次品牌升级为 **同桌 Deskmate**，完整保留包名、数据目录与服务路径，老版本可直接覆盖安装、无损保留全部历史数据。

---

## 核心功能

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>双人自习室 & 番茄钟</h3>
      支持 25 / 45 / 60 分钟番茄倒计时与自由正计时；同桌正在专注时可一键「跟 Ta 一起学」。自然完成番茄后自动进入 <b>5 分钟短休</b>，每满 4 轮升级为 <b>15 分钟长休</b>。
    </td>
    <td width="50%" valign="top">
      <h3>共学树 & 三池星光约定券</h3>
      按真实专注分钟与打卡各自独立累积个人星光，两人同时在线自习时按重叠分钟实时累加共同星光池；6 阶树冠 + 无限守望年轮持续见证成长，普通商品扣个人池、特殊商品扣共同池。
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>共享计划 & 暖心轻拍</h3>
      今日计划支持「共同约定」「我的」「Ta 的」视图与一键打卡，跨端同步；随时轻拍同桌发送鼓励或开局提醒，让坚持更有回响。
    </td>
    <td width="50%" valign="top">
      <h3>低存在感桌面端 & 灵动岛</h3>
      Windows 11 原生 Rust 客户端（单文件 ~9 MB），支持置顶、透明度调节、悬浮迷你条与自动收缩胶囊；Android 端适配前摄开孔灵动岛与 Android 16 实况通知。
    </td>
  </tr>
</table>

---

## 桌面端预览

Windows 11 桌面端内置 **8 套主题**（含护眼暗色「深夜墨韵」与书卷风格「素纸书墨」）及 **4 套排版字体**（雅黑 / 等线 / 圆体 / 书韵宋），专注时可收起为低打扰悬浮条或自动收缩胶囊，同时支持离线记账与联网同步。

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/desktop-paper-todo.png" alt="待办清单 · 素纸书墨 + 书韵宋" width="260" /><br />
      <sub><b>待办清单</b> · 素纸书墨 + 书韵宋</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/desktop-paper-focus.png" alt="专注计时 · 浅色书卷" width="260" /><br />
      <sub><b>专注计时</b> · 浅色展开态</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/desktop-dark-focus.png" alt="专注计时 · 深夜墨韵" width="260" /><br />
      <sub><b>专注计时</b> · 深夜墨韵（护眼暗色）</sub>
    </td>
  </tr>
</table>

<p align="center">
  <img src="docs/screenshots/desktop-dark-mini.png" alt="悬浮迷你计时条" width="340" /><br />
  <sub><b>悬浮迷你计时条</b> · 置顶贴边、2.5 秒无操作自动收为极简胶囊</sub>
</p>

---

## 快速开始

前往 [**GitHub Releases**](https://github.com/FuSheng-cs/twinstudy/releases/latest) 获取最新正式版：

| 平台 | 要求 | 获取方式 |
| --- | --- | --- |
| **Android** | Android 10 及以上 | 下载 Release 中的 APK 直接安装；老版本亦可在「我的 → 检查更新」内直接更新 |
| **Windows 11** | Windows 10/11 64 位 | 下载单文件可执行程序，双击即用，无需安装运行时；支持离线使用与登录同步 |

---

## 架构与目录

| 目录 | 技术栈 | 说明 |
| --- | --- | --- |
| `android/` | Kotlin · Jetpack Compose · Material 3 | 手机端主应用：共学首页、双人自习室、互动与奖励券、灵动岛与实况通知 |
| `desktop/` | Rust · `egui` · `winit` · `softbuffer` | Windows 11 轻量化桌面端：待办、番茄钟、课间休息、悬浮小窗与服务端同步 |
| `server/` | FastAPI · SQLite | 轻量单库后端：账号认证、双人配对、计划打卡、专注统计与每日报表 |
| `tests/` | pytest | 使用隔离临时数据库的后端集成与并发测试 |
| `tools/` | Python · Shell | 品牌资产生成（`tools/brand/`）、数据库备份、服务端部署与验收脚本 |

---

## 自建与本地开发

### 1. 启动后端服务

需要 Python 3.11+。可通过环境变量 `TWINSTUDY_DB` 指定数据库路径（默认 `data/twinstudy.db`）：

```powershell
python -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install -r requirements.txt pytest
python -m uvicorn server.app:app --host 127.0.0.1 --port 47870
```

### 2. 运行桌面端（Windows 11）

需要 Rust stable 工具链与 Windows SDK（`rc.exe`，用于嵌入图标与版本信息）：

```powershell
cd desktop
cargo test
cargo build --release
# 产物位于 desktop/target/release/twinstudy-desktop.exe
```

### 3. 运行 Android 端

使用 Android Studio 打开 `android/`（JDK 17 + Android SDK 36），运行 `debug` 变体。在登录页展开「高级：切换服务器」，选择「本地调试 10.0.2.2」即可连接本地后端；正式构建请在本地配置 `android/signing.properties` 后执行 `:app:assembleRelease`。

### 4. 全量测试

```powershell
python -m pytest -q
cd android && .\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
cd ..\desktop && cargo test
```

---

## 品牌视觉规范

品牌图形以 **「并肩同坐一张书桌的两个人」** 为核心几何符号，确保在 16 px 系统托盘到 512 px 应用图标下均具备清晰识别度：

| 色彩角色 | 色值 | 用途 |
| --- | --- | --- |
| 松绿 `Pine` | `#2F6F5E` | 主品牌色、桌面图标底板、主操作按钮 |
| 暖纸 `Cream` | `#FAF7F2` | 默认画布底色、书桌与左侧人物剪影 |
| 珊瑚 `Coral` | `#E8836A` | 右侧同桌剪影、互动与情绪点缀 |
| 墨炭 `Ink` | `#1F2A27` | 标题与核心正文 |

所有 SVG、PNG、Windows `.ico` 与 Android 自适应矢量图标均由 [tools/brand/generate_brand_assets.py](tools/brand/generate_brand_assets.py) 单一数据源生成，资产存放在 [docs/brand/](docs/brand/)。

---

## 相关文档

- [协作与发布约定 (AGENTS.md)](AGENTS.md)
- [版本变更记录 (CHANGELOG.md)](CHANGELOG.md)
- [各版本交付记录 (docs/releases/)](docs/releases/)
