# 架构设计（ARCHITECTURE.md）— 余白 Balance

## 1. 总体原则
- 双端原生独立实现，遵循各自平台习惯（SwiftUI + SwiftData / Jetpack Compose + Room），避免过度抽象与第三方依赖。
- 严格分层：
  1. **Design System**：`DesignTokens`、`Typography`、`Spacing` 与基础小票组件（虚线、图标映射、金额格式化）。
  2. **Domain / Core**：纯值类型模型、精确金额/日期工具、统计计算引擎（`StatisticsCalculator`）、JSON 导入解析与校验器（`JsonImportParser`）。
  3. **Data / Repository**：SwiftData `ModelContainer` / Room `BalanceDatabase`、`TransactionRepository`（含事务写入与去重）。
  4. **Presentation (MVVM)**：`LedgerViewModel`、`TransactionEditorViewModel`、`ImportViewModel`，UI 层不直接编写统计或导入业务逻辑。

## 2. Build Variants & Bundle/Application ID
- **Release**：`date.shiverlight.balance`
- **Debug**：`date.shiverlight.balance.debug`
- 双端 Debug 与 Release 数据目录天然隔离（不同 Bundle ID / Application ID）。
