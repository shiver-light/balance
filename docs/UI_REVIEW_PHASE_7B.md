# Phase 7B 全局 UI 精修与交互一致性报告（UI_REVIEW_PHASE_7B.md）

## 1. 审查与精修范围

对照 `shared/design/tokens.json`、`docs/UI.md` 与 `docs/AUDIT_PHASE_7A.md`，对 iOS（SwiftUI）与 Android（Jetpack Compose）全量已实现页面进行视觉统一、交互防冲突、深色对比度与无障碍审查及精修。

## 2. 本轮调整内容

1. **DesignTokens 与共享规范同步**（`shared/design/tokens.json`、`DesignTokens.swift`、`DesignTokens.kt`）
   - 新增 `Spacing.pageHorizontal = 20`（20pt / 20dp）规范基准；
   - 统一 `Radius` 基准为 `sm = 8`、`md = 10`、`lg = 12`，收紧全局圆角一致性。
2. **日历大金额缩写补齐**（`AmountParser.swift`、`AmountParser.kt`）
   - 在 `formatCalendarCell` 中补充 `≥ 1亿`（`10_000_000_000` 分）的规范缩写（如 `+1亿`、`-1.2亿`），避免超大金额显示为五位数「万」导致日历格子拥挤或截断。
3. **多选模式与左滑手势防冲突 + 深色对比度修复**（`DailyReceiptView.swift`、`CalendarAndReceiptComponents.kt`）
   - 当日明细与流水视图处于多选模式（`isMultiSelect = true`）时禁用左滑删除手势，避免点选与滑动手势冲突。
   - 修复 Android `SwipeToDeleteReceiptRow` 删除按钮文字在「Ink 墨夜」深色主题下使用 `Colors.paper`（深灰）导致对比度不足的问题，统一改为 `Colors.onAccent`（与 iOS `theme.onAccent` 一致）。
4. **无障碍（VoiceOver / TalkBack）语义精修**
   - `CalendarDayCell`（iOS/Android）：补充完整无障碍标签（日期、是否今天、支出/收入金额或无记录），确保收支不依赖单一颜色区分。
   - `ReceiptDashedDivider` 与 `ReceiptSerratedEdge`（iOS/Android）：标记为无障碍忽略（`accessibilityHidden(true)` / `clearAndSetSemantics {}`），与小票装饰条形码保持一致，避免干扰读屏。

## 3. 组件复用与四套主题核查

- **账单行组件复用**：首页当日明细、流水模式、分类详情、场景详情及搜索结果均统一复用两行小票排版规则（有备注+场景：`备注 / 分类 · 场景`；无备注+场景：`分类 / 场景`；无场景有备注：`备注 / 分类`；无场景无备注：单行居中）。
- **四套主题（Paper / Moss / Sepia / Ink）**：全工程业务视图均通过 `AppThemePalette` / `DesignTokens.Colors` 注入语义色彩；小票纸张保持独立 `ReceiptTheme`；结合 Phase 7A 修复的 `BalanceApp.swift` 跟随系统深色模式，四套主题与小票预览外围均保持一致。

## 4. 双端视觉差异说明

- 保留各自平台原生交互习惯：iOS 使用系统 Sheet/NavigationStack、下拉刷新呼出搜索与 Swift Charts；Android 使用 `ModalBottomSheet`/Dialog、顶部轻量搜索入口与 Compose Canvas 柱状图。核心信息层级、金额格式、日期归属、图标语义与四套主题色值保持双端一致。

## 5. 实际渲染与截图检查情况

- **自动化构建与测试**：已通过双端编译与新增 `亿` 缩写回归断言验证。
- **未完成的实际视觉验证**：本次命令行环境未执行 iOS Simulator 与 Android 真机/模拟器的 16 页面截图渲染比对（01–16 页在 375pt/390pt/430pt 与 360dp/393dp/412dp 下的真实截屏与系统大字体动态检查），需在后续真机视觉走查中完成。
