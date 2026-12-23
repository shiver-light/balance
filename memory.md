# Balance 开发备忘

## 长期约束

- iOS 与 Android 的业务规则、数据格式和统计口径保持一致；业务改动同步检查双端并更新 `docs/`。共享契约在 `shared/`。
- 应用默认完全离线。不要提交真实账单、签名文件或密钥；数据库改动须保留迁移路径和用户数据。
- 每阶段运行可用的双端构建与测试，如实区分自动化验证和设备交互验收。完整约束见 `AGENTS.md`。

## 四主题实现

- 主题只有 Paper、Moss、Sepia、Ink。iOS 在 `ios/Balance/App/BalanceApp.swift` 的 `ThemedRootView` 解析主题，在 `RootTabView` 之上注入 `appTheme`；跟随系统时 `preferredColorScheme` 为 `nil`，避免系统明暗识别受到手动外观影响。弹窗和二级页面从此环境继承主题。
- Android 在 `MainActivity.kt` 设置完整的 Material3 `ColorScheme` 和 `LocalContentColor`；`LocalBalanceColors` 提供业务语义色。
- 双端调色板分别在 `ios/Balance/DesignSystem/AppTheme.swift` 与 `android/app/src/main/java/date/shiverlight/balance/designsystem/AppTheme.kt`。普通文字优先使用 `primaryText`、`secondaryText`、`tertiaryText`；accent 背景使用 `onAccent`，selection 背景使用 `selectedText`。热敏小票导出使用独立纸张配色。
- 双端有四主题文字对比度自动化测试。2026-12-23 的三级文字对卡片背景对比度为 Paper 4.77、Moss 4.74、Sepia 4.68、Ink 5.72；源代码检查矩阵见 `docs/UI.md`。主题切换、弹窗打开期间切换和重启恢复仍需设备交互验收。

## 本地构建与安装

- 根目录运行 `scripts/install_local.sh`；`--platform ios|android|all` 和 `--configuration debug|release|all` 均默认 `all`。`--ios-udid` 与 `--android-serial` 可指定设备。
- iOS 安装到已启动的模拟器；Android 安装到已连接且授权的设备。Debug 与 Release 的应用 ID 不同，可并存。Android Release 复用 `scripts/build_android_release.sh`，需要本机签名文件并交互输入密码；不要将密码写入脚本或仓库。
- 2026-12-23 已实际构建并安装双端 Debug，且核对安装后的应用 ID。Release 安装未执行。安装脚本用法见 `README.md`。
