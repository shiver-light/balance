# 余白 Balance

**记下花费，留白生活。**

一款极简、安静、完全离线运行的个人记账应用，提供 iOS（SwiftUI + SwiftData）与 Android（Jetpack Compose + Room）双端原生实现。

## 核心理念

- 打开即可记账，尽可能在 3 秒内完成一次记账
- 通过日历直观查看每日收支
- 每个月生成一张生活小票（后续阶段）
- 默认完全离线运行：无登录、无广告、无服务器、无网络依赖

## 目录结构

```text
balance/
├── AGENTS.md                 # 长期开发约束
├── README.md                 # 项目说明
├── docs/                     # 产品、设计、数据与架构文档
│   ├── PRD.md
│   ├── UI.md
│   ├── DATA_MODEL.md
│   ├── IMPORT_SPEC.md
│   ├── ARCHITECTURE.md
│   └── ROADMAP.md
├── shared/                   # 双端共享契约与脱敏测试集
│   ├── design/tokens.json
│   ├── schema/transaction.json
│   ├── fixtures/
│   └── assets/
├── ios/                      # iOS 原生工程 (Swift / SwiftUI / SwiftData)
└── android/                  # Android 原生工程 (Kotlin / Compose / Room)
```

- **记下花费，留白生活。**
- 完整文档索引：[`docs/PRD.md`](docs/PRD.md)、[`docs/UI.md`](docs/UI.md)、[`docs/DATA_MODEL.md`](docs/DATA_MODEL.md)、[`docs/BRAND.md`](docs/BRAND.md)、[`docs/ROADMAP.md`](docs/ROADMAP.md)

## 本地安装

在仓库根目录运行 `scripts/install_local.sh`。默认依次构建并安装 iOS、Android 的 Debug 和 Release。iOS 安装到唯一已启动的模拟器；Android 安装到唯一已连接且授权的设备。两种构建使用不同应用 ID，可以同时保留。

```bash
scripts/install_local.sh
scripts/install_local.sh --platform ios --configuration debug
scripts/install_local.sh --platform android --configuration release
scripts/install_local.sh --platform all --configuration all --ios-udid <模拟器UDID> --android-serial <设备序列号>
```

`--platform` 可选 `ios`、`android`、`all`，`--configuration` 可选 `debug`、`release`、`all`。Android Release 调用现有签名脚本，需要本机签名文件并交互输入密码。脚本要求 Xcode、Android SDK 与相应设备已就绪；可用 `--help` 查看参数。
