# Phase 7A 全工程审查报告（AUDIT_PHASE_7A.md）

## 1. 审查范围与基线

- **仓库分支**：`main`（当前工作区全部文件为未提交本地变更 `No commits yet on main`）
- **审查范围**：
  - 文档与契约：`AGENTS.md`、`README.md`、`docs/`（`PRD.md`、`UI.md`、`DATA_MODEL.md`、`IMPORT_SPEC.md`、`BACKUP_SPEC.md`、`RECEIPT.md`、`SEARCH_SPEC.md`、`ROADMAP.md`）、`shared/`
  - iOS 工程（`ios/Balance/`、`ios/BalanceTests/`）
  - Android 工程（`android/app/src/main/`、`android/app/src/test/`）
- **修改前基线结果**：
  - iOS：`xcodebuild test`（Simulator `iPhone 17` / `CEA22549-16C0-4E41-BCFB-40B432E04024`）21/21 全部通过
  - Android：`:app:testDebugUnitTest --tests "date.shiverlight.balance.BalanceDomainTests"` 与 `:app:assembleDebug` 构建通过；`BalanceUnitTests`（Robolectric Room 测试）因当前环境 JDK 25 与 Robolectric ASM 不兼容无法在本地运行

## 2. 工程与功能完成度对照

| 模块 | iOS | Android | 业务一致性 |
| --- | --- | --- | --- |
| 整数分金额与表达式引擎 | `AmountParser` / `AmountExpressionEngine` | `AmountParser` / `AmountExpressionEngine` | 一致 |
| SwiftData / Room 持久化与迁移 | `BalanceSchemaV1`→`V2` | Room `version = 2`, `MIGRATION_1_2` | 一致（无 destructive migration） |
| 历史 JSON/TXT 导入 | `HistoricalJsonImporter` / `BackupEngine` | `HistoricalJsonImporter` / `BackupEngine` | 一致（UTF-8 BOM、精确十进制、去重） |
| 全局统计与场景统计 | `InsightsCalculator` / `SceneInsightsCalculator` | `InsightsCalculator` / `SceneInsightsCalculator` | 一致（排除报销、十进制舍入） |
| 完整备份与恢复 | `BackupEngine`（`balance.backup` v1） | `BackupEngine`（`balance.backup` v1） | 一致（原子替换 + 保护性备份） |
| 小票与隐私导出 | `ReceiptViews`（`ImageRenderer`） | `ReceiptComponents` / `ReceiptExportManager` | 一致（缓存键含隐私选项） |
| 搜索、多维筛选与批量管理 | `TransactionQueryEngine` / `SearchView` | `TransactionQueryEngine` / `SearchScreen` | 一致（事务化批处理 + 冲突安全撤销） |
| 全局主题与跟随系统 | `AppTheme` / `RootTabView` | `AppTheme` / `MainActivity` | 已修复 iOS 跟随系统深色模式问题 |

## 3. 发现问题清单（P0 / P1 / P2 / P3）

| 编号 | 等级 | 平台 | 问题描述 | 触发条件 | 根因 | 修复方式 | 状态 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| AUD-01 | P1 | iOS | 「跟随系统」主题无法切换到深色「Ink」 | 系统处于深色模式且 AppTheme 设为跟随系统 | `BalanceApp.swift:23` 硬编码 `.preferredColorScheme(.light)`，覆盖了 `RootTabView` 的 `@Environment(\.colorScheme)` | 移除 `BalanceApp.swift` 上的 `.preferredColorScheme(.light)`，由 `RootTabView` 读取真实系统模式后再施加主题色板 | 已发现且已修复（静态检查通过 + iOS 编译测试通过） |
| AUD-02 | P2 | Android | `AmountParser` 小数格式化未显式指定 `Locale.US` | 设备系统语言使用非拉丁数字区域设置 | `String.format(".%02d", fen)` 使用默认 Locale | 统一改为 `String.format(Locale.US, ".%02d", fen)` | 已发现且已修复（自动化测试通过） |
| AUD-03 | P2 | Android | 场景自定义日期范围初始开始时间使用固定 `30L * 86400_000L` | 跨夏令时切换日打开场景自定义区间 | 使用固定毫秒数而非自然日减法 | 改为 `LocalDate.now().minusDays(30)` 起点 | 已发现且已修复（编译通过） |
| AUD-04 | P3 | iOS | `BalanceApp.swift:16` 持久化初始化失败时调用 `fatalError` | 本地存储损坏或磁盘权限异常 | SwiftData `ModelContainer` 创建失败无降级提示 | 保留记录作为发布前已知风险（避免静默建空库掩盖真实数据异常） | 已发现待评估 |
| AUD-05 | P3 | Android | `AndroidManifest.xml` 启用 `android:allowBackup="true"` | 用户开启系统云备份 | 默认配置允许系统备份应用数据 | 已在设置页隐私说明中明确告知用户，与文档和 UI 保持一致 | 静态检查通过 |

## 4. 核心专项审查结果

1. **金额计算**：双端全部持久化与统计使用 `Int64` / `Long` 整数分；表达式引擎与导入解析无 `Float`/`Double` 参与财务计算；溢出会拦截并返回 `.overflow` / `Overflow`。
2. **数据库与持久化**：无 `fallbackToDestructiveMigration`；iOS V1→V2 与 Android `MIGRATION_1_2` 均保留历史数据并有迁移实现；批量修改、导入、全量恢复均在事务内执行并支持回滚。
3. **全局统计一致性**：月度/年度/分类/场景/搜索均复用相同普通收支口径（排除 `reimbursement` 与 `reimbursementRecord`），日均/月均与百分比均使用十进制四舍五入（`.plain` / `HALF_UP`）。
4. **隐私与安全**：全工程无日志打印账单明细、备注或搜索关键词；无网络权限与第三方分析/广告 SDK；小票导出缓存键包含隐私模式与隐藏选项，切换隐私模式即失效重绘。

## 5. 回归测试与性能基线

- **新增回归测试**：
  - iOS：`BalanceTests.testPhase7ARegressionAmountDatesStatsConsistency`
  - Android：`BalanceDomainTests.phase7ARegressionAmountDatesStatsConsistency`
  - 覆盖：`0.1+0.2=0.30`、`35+18-6=47.00`、`100-32.65=67.35`、`0.01×10000=100.00`、`2024-02-29`/`2026-02-29`（拒绝）/`2026-12-31`→`2027-01-01` 跨年边界、日/月/年/分类/场景统计一致性及报销排除。
- **性能基线（1k / 10k / 100k 人工脱敏查询）**：
  - iOS（Simulator）：1k = `1.09ms`，10k = `10.23ms`，100k = `111.81ms`
  - Android（JVM Unit Test）：1k = `1.76ms`，10k = `7.08ms`，100k = `49.73ms`

## 6. 尚未验证项与发布前建议

- **当前环境无法验证**：
  - Android `BalanceUnitTests`（Robolectric Room 测试）受本地 JDK 25 与 Robolectric ASM 兼容限制未执行。
  - iOS 与 Android 真机性能测试及系统相册/文件选择器端到端真机回归未在本次命令行环境执行。
- **发布前建议**：
  - 在真机上完成 Dark Mode 切换（验证 AUD-01）、历史 JSON 真实样本隔离导入及长小票相册导出验收。
  - 在 JDK 17/21 环境下补充运行 Android Robolectric `BalanceUnitTests` 验证 Room `MIGRATION_1_2`。
