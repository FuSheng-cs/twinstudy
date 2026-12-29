# 同桌 · iOS 个人预览

iOS / iPadOS 16 起。使用现有同桌服务，联网登录后同步计划、专注、轻拍与奖励。前台每 30 秒同步，后台没有到点通知，回到前台请点完成保存专注。配对、解除和星光兑换会影响真实账号。

## Windows 安装

1. 在 GitHub 的 iOS 预发布页下载 Deskmate-iOS-unsigned.ipa 和 SHA256SUMS.txt，用 Get-FileHash 核对 SHA-256。不要直接在 iPad 上打开未签名的 IPA。
2. 从 https://sideloadly.io/ 获取 Windows 版 Sideloadly，按官网要求准备 iTunes 和 iCloud。用 USB 连接 iPad，在平板上信任自己的电脑。
3. 在 Sideloadly 选中 iPad，拖入 IPA，仅在本机工具中使用自己的 Apple 账号签名，点击 Start。不要向项目或聊天发送账号密码、验证码或证书。
4. 按设备提示在「设置 → 通用 → VPN 与设备管理」信任自己的开发者身份。如有要求，在「隐私与安全性 → 开发者模式」开启并重启。随后从主屏幕启动同桌。
5. 免费签名通常 7 天有效。保持相同 Apple 账号及应用标识续签，可在 Sideloadly 开启自动刷新并让电脑能连接到设备。

## 构建与验证

在 macOS 安装 Xcode 与 XcodeGen 后从仓库根执行 bash ios/build.sh。GitHub Actions 的 Deskmate iOS 在相关提交上生成构建附件，手动从 main 运行还会创建独立预发布，不影响 Android 正式版更新。生成的工程、资源目录和 build 均为本地构建产物。

真机自测请使用测试账号，覆盖未配对、新建计划、两人分别打卡、专注暂停与恢复、互动回执、兑换及解绑。检查横竖屏、分屏和放大字体。
