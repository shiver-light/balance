# 品牌视觉与图标规范（BRAND.md）— 余白 Balance

## 1. 品牌定义

- **中文名称**：余白
- **英文名称**：Balance（展示排版：`B A L A N C E`）
- **品牌文案**：记下花费，留白生活。
- **桌面显示名称**：
  - Release：`余白`
  - Debug：`余白 Dev`

## 2. 品牌色彩与图标资源（当前为临时矢量占位资源）

> 说明：仓库当前未包含最终设计稿母版图片，已使用极简几何「纸张轮廓 + 平衡双线」矢量符号作为临时占位品牌资源，后续可直接替换母版并重新运行生成脚本。

| 版本 | 背景色 | 主体图形色 | 1024×1024 母版 |
| --- | --- | --- | --- |
| Release | `#234735` | `#F8F7F0` | `shared/assets/brand/app-icon-release.png` |
| Debug | `#171816` | `#D6BB87` | `shared/assets/brand/app-icon-debug.png` |

- 矢量母版：`shared/assets/brand/brand-mark.svg`、`brand-mark-light.svg`、`brand-mark-dark.svg`
- 资源生成脚本（可重复执行）：
  ```bash
  DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer swift shared/assets/brand/generate_brand_assets.swift
  ```

## 3. iOS 图标与启动页配置

- **图标集**：
  - Release：`AppIcon.appiconset/AppIcon-1024.png`（不透明 sRGB PNG，无透明通道）
  - Debug：`AppIconDebug.appiconset/AppIcon-1024.png`（不透明 sRGB PNG，无透明通道）
  - 通过 `ASSETCATALOG_COMPILER_APPICON_NAME` 与 `BALANCE_DISPLAY_NAME` 按 Build Configuration 切换，保留 `date.shiverlight.balance` / `date.shiverlight.balance.debug` 与签名配置不变。
- **Launch Screen**（`Info.plist` `UILaunchScreen`）：
  - 背景色：`LaunchBackground` colorset（浅色 `#F8F7F3`，深色 `#171816`）
  - 中央图标：`LaunchMark` imageset（72×72pt 矢量 SVG，浅色 `#234735` / 深色 `#F8F7F0`），无额外延迟或广告。

## 4. Android 图标与启动页配置

- **Adaptive Icon**（`mipmap-anydpi-v26/ic_launcher.xml` & `ic_launcher_round.xml`）：
  - 背景：`@color/ic_launcher_background`（`src/main` `#234735` / `src/debug` `#171816`）
  - 前景：`@drawable/ic_launcher_foreground`（`src/main` `#F8F7F0` / `src/debug` `#D6BB87`，图形位于 66dp 安全区域内）
  - Monochrome：`@drawable/ic_launcher_monochrome`（Android 13+ 系统主题图标支持）
- **Legacy Mipmap**：`src/main` 与 `src/debug` 均提供 `mdpi`、`hdpi`、`xhdpi`、`xxhdpi`、`xxxhdpi` 对应 `ic_launcher.png` 与 `ic_launcher_round.png`。
- **Splash Screen**：
  - API 26–30：`values/themes.xml`（`#F8F7F3`）与 `values-night/themes.xml`（`#171816`）配置 `windowBackground`
  - API 31+：`values-v31/themes.xml` 与 `values-night-v31/themes.xml` 配置 `windowSplashScreenBackground` 与 `@drawable/ic_splash_brand_light` / `ic_splash_brand_dark`。

## 5. 尚未验证的设备表现

- 尚未在真实 iPhone 与 Android 手机桌面验证 Debug/Release 并排图标显示、Android 圆形/圆角方形/单色蒙版裁切效果及冷启动浅色/深色闪烁表现。
