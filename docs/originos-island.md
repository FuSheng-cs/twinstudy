# OriginOS 原子岛与双影专注计时

本次依据 vivo 开放平台的接入、产品、技术三份原文，检查 1.2.1 的通知参数、摄像头位置与展开方式。下表记录依据和实现选择，供后续版本复核。

| 依据 | 对双影共学的影响 |
| --- | --- |
| vivo 要求应用先在其商店上架，再提交包名、业务场景、交互示意和需求说明。经评审、授权和联调后逐步上线。 | 当前公开包没有配置获批场景。默认使用 Android 实况通知；选择桌面悬浮后，由双影绘制兼容胶囊。未来获得审批后，在构建时配置厂商核发的场景标识。 [vivo 接入指导](https://dev.vivo.com.cn/documentCenter/doc/894) |
| vivo 的原子岛交互示意展示了三个层次。收起时提供扫一眼即可读完的信息，点开显示本次活动卡片，再点卡片进入对应业务。普通胶囊和开孔原子岛有不同的手势约定。 | 紧凑态显示时间与状态，展开后以科目和大字号时间为主，暂停或继续放在操作区。点卡片空白处返回自习室。桌面兼容胶囊保留开孔下缘的触控区。 [vivo 产品规范 §1.3、§3.2](https://dev.vivo.com.cn/documentCenter/doc/895) · [官方交互示意图](https://swsdl.vivo.com.cn/appstore/developer/uploadFile/20250903/dat1ip/20250903112715618090.png) |
| vivo 分别定义了本地通知的 Bundle 参数与云端推送的 JSON 参数，规定了创建、更新和结束的生命周期，并对高频刷新设限。 | 移除旧版的 JSON 扩展字段和自定义场景常量。获批构建使用本地模板的基础、强调、小卡、普通胶囊和左右岛数据。公开包使用系统计时器走秒；常规进度按十秒粒度刷新，暂停和恢复单独更新。 [vivo 技术规范 §2、§3](https://dev.vivo.com.cn/documentCenter/doc/896) · [阿里云本地与推送路径说明](https://help.aliyun.com/zh/document_detail/3030718.html) |
| Android 区分通知是否具备提升条件、用户是否允许提升和系统是否实际提升。厂商可增加条件。应用悬浮窗处在状态栏之下。 | 保留系统进度通知、倒计时和暂停操作。设置中的格式检查只描述通知资格。其他应用的系统原子岛出现时可能遮挡双影的紧凑态，其排序由系统决定。 [Android Live Updates](https://developer.android.com/develop/ui/views/notifications/live-update) · [Android 官方示例](https://github.com/android/codelab-live-updates) · [窗口层级](https://developer.android.com/reference/android/view/WindowManager.LayoutParams#TYPE_APPLICATION_OVERLAY) |
| Android 动效指南区分空间变化和内容显隐。系统提供可反向运行的属性动画和系统动效开关。 | 应用内与桌面共享同一个视图。轮廓由摄像头区域过渡到详情卡，文字稍后出现；反向操作从当前进度继续。系统关闭动画时直接切换。340 毫秒及渐显时机是双影的设计取值。 [Material 动效](https://m3.material.io/styles/motion) · [ValueAnimator](https://developer.android.com/reference/android/animation/ValueAnimator) |
| Android 的开孔区域和窗口安全边距会随窗口环境变化。 | 根据窗口报告的边界布局。遇到超宽刘海、偏角开孔或无开孔，使用安全区下方的布局；横屏桌面通过通知继续控制专注。 [Android 开孔与安全区](https://developer.android.com/develop/ui/views/layout/display-cutout) |

### 验收口径

分别确认紧凑态的物理位置、运动中间帧、反向点击、动画结束后的触控范围以及活动真正的状态。使用测试账号和 X100 系统录屏，截取顶部区域。系统录屏用于确认形变过程，不能据此推断屏幕达到 120 FPS。厂商模板的线上联调需要正式接入资格。
