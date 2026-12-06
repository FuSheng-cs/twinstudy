# 双影共学 · TwinStudy

两个人可以在手机上建立共同学习计划、分别打卡、进入专注自习室，以及用共享星光兑换约定奖励。单人使用时也可以创建个人计划和记录专注时长。

| 目录 | 用途 |
| --- | --- |
| `android/` | Kotlin、Jetpack Compose Material 3 客户端。界面在 `ui/`，请求和状态在 `data/`，后台计时和提醒在 `service/`。 |
| `desktop/` | Windows 11 轻量化原生桌面端（Rust + `egui` + `winit` + `softbuffer`），提供待办、番茄钟、自动课间休息、低存在感悬浮小窗与服务端同步。 |
| `server/` | FastAPI 服务、SQLite 数据模型、配对、计划、专注和奖励接口。 |
| `tests/` | 使用临时数据库的服务端测试，包含双人流程与并发检查。 |
| `tools/` | 备份、部署与线上验收脚本。部署会操作目标服务器，日常开发使用本地服务。 |

## 本地启动

使用 Python 3.11 或更高版本。在仓库根目录运行以下命令。`TWINSTUDY_DB` 可指定独立数据库，默认保存在 `data/twinstudy.db`。

```sh
python -m venv .venv
# Windows PowerShell
.\.venv\Scripts\Activate.ps1
python -m pip install -r requirements.txt pytest
python -m uvicorn server.app:app --host 127.0.0.1 --port 47870
```

用 Android Studio 打开 `android/`，配置 JDK 17 或兼容的 Android Studio JBR 和 Android SDK 36。运行 `app` 的 debug 变体。在模拟器登录页展开“高级：切换服务器”，选择“本地调试 10.0.2.2”，保存地址后注册测试账号。发布变体使用 HTTPS。

## 测试与交付

```powershell
python -m pytest -q
cd android
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
cd ..\desktop
cargo test
cargo build --release
```

发布签名由维护者在本地 `android/signing.properties` 配置。运行 `:app:assembleRelease` 后，安装包位于 `android/app/build/outputs/apk/release/`；桌面端单文件可执行程序位于 `desktop/target/release/twinstudy-desktop.exe`。

可在「我的 → 检查更新」或 GitHub Release 页面获取正式版 Android APK 与 Windows 11 桌面端程序。Android 10 及以上使用系统下载，完成后可直接拉起安装器或从下载记录打开 APK 安装。 [GitHub Release](https://github.com/FuSheng-cs/twinstudy/releases/latest)

开发协作见 [AGENTS.md](AGENTS.md)，版本变更见 [CHANGELOG.md](CHANGELOG.md)，基线与发布记录见 [docs/releases](docs/releases/)。
