# 开发路线图（ROADMAP.md）— 余白 Balance

## Phase 0：工程初始化与规范（已完成）
- [x] 建立双端统一仓库与 `AGENTS.md`
- [x] 编写 `PRD.md`、`UI.md`、`DATA_MODEL.md`、`IMPORT_SPEC.md`、`ARCHITECTURE.md`、`ROADMAP.md`
- [x] 建立 `shared/design/tokens.json`、`shared/schema/transaction.json` 与脱敏测试样例 `shared/fixtures/`
- [x] 初始化 iOS 与 Android 原生工程（Debug/Release 标识隔离）

## Phase 1：基础账本、导入与记账闭环（已完成）
- [x] 建立 Paper 设计系统与单色线性图标集
- [x] 实现本地持久化（SwiftData / Room）与统计计算层
- [x] 实现历史 JSON/TXT 导入（预览、去重、事务回滚、精确十进制、BOM 支持）
- [x] 实现首页日历视图（4/5/6 行、4 种显示模式、当日小票明细、左右滑动与年月切换）
- [x] 实现首页流水视图（按日倒序、细虚线小票特征）
- [x] 实现基础记账（新增、编辑、删除确认与撤销）
- [x] 编写并运行双端自动化测试

## Phase 2：首页视觉精修与日历交互优化（已完成）
- [x] 精简卡片与边框，统一 Paper 底色、杂志排版与基线协调主金额
- [x] 精修日历格子对齐（日期行固定、支出在上收入在下、万位缩写、长按快速记账）
- [x] 将日历筛选栏改为轻量文本 Tab 并持久化选择偏好
- [x] 优化当日小票明细（左滑删除撤销、细虚线与锯齿边缘）与流水淡入淡出切换
- [x] 增加保存账单触觉反馈与减少动态效果适配

## Phase 3A：场景管理与账单归属（当前阶段）
- [x] 新增 `LedgerScene` 模型与 `Transaction.sceneId`，完成 SwiftData V1→V2 与 Room `MIGRATION_1_2`
- [x] 实现场景管理（新建、重命名、排序、归档、恢复、批量设置历史账单场景）
- [x] 实现全局当前场景（Active Scene）持久化及新增/补记/日期切换自动填入规则
- [x] 实现首页顶部场景入口、会话级场景筛选及两行小票明细展示
- [x] 补充 Phase 3A 双端自动化测试与文档规范

## Phase 3B：效率记账与分类管理（已完成）
- [x] 实现独立整数分算式引擎与双端统一自定义数字键盘（含退格/长按清空、加减计算、连续记账）
- [x] 优化快速记账面板布局（2×4 分页分类、单行备注与日期、放弃修改确认、防重复提交）
- [x] 实现分类管理（支出/收入独立管理、新增、重命名、19 种语义线性图标、排序、归档与恢复、兜底分类保护）
- [x] 补充 Phase 3B 双端自动化测试与文档更新

## Phase 4A：月度统计、年度统计与分类分析（已完成）
- [x] 实现独立统计计算层 `InsightsCalculator`（月度/年度收支、日均/月均、上期同期对比、十进制四舍五入、报销排除）
- [x] 实现原生消费趋势柱状图（iOS Swift Charts / Android Compose Canvas，支持支出/收入/结余双向零基线与交互查看）
- [x] 实现分类构成排行（前 5 + 展开）、分类详情页与消费记录摘要
- [x] 实现统计页独立场景筛选并补充双端自动化测试

## Phase 4B：场景统计与跨周期消费分析（已完成）
- [x] 实现统计页第三个 Tab「场景」，支持全部时间/本月/本年/自定义跨年范围及支出/收入/结余汇总
- [x] 实现场景详情与自适应趋势（≤31天按日、32~180天按周一为首周、181天~24月按月、>24月按年）
- [x] 实现场景限定分类详情、未设置场景虚拟分组（含跳转批量设置）与已归档场景历史统计
- [x] 实现双场景对比面板（指标对比、分类支出对比与客观日均差值描述）与双端自动化测试

## Phase 5A：生活小票 Receipt（已完成）
- [x] 实现 `ReceiptSnapshotBuilder` 与 `ReceiptDisplayModelBuilder`（月度/年度/场景小票，严格复用 Phase 4A/4B 统计口径）
- [x] 实现 `ReceiptTheme`、`ReceiptLayout`（锯齿纸边、虚线、确定性装饰条形码）与全屏预览页
- [x] 实现三种隐私模式（仅支出/完整/比例）及场景名、自定义分类名隐藏脱敏
- [x] 编写 `docs/RECEIPT.md` 与双端自动化测试，预留 Phase 5B 无依赖导出接口

## Phase 5B：小票动效、图片导出与系统分享（已完成）
- [x] 实现热敏出纸动画、可选顶部虚线撕纸交互与减少动态效果/轻触觉适配
- [x] 实现原纸/旧纸/苔纸三种纸张样式与带背景/纯小票透明 PNG 导出设置
- [x] 实现 `1440px` 高清离屏渲染（iOS `ImageRenderer` / Android `ReceiptBitmapRenderer`）与像素预算/分页降级
- [x] 实现相册保存（iOS `PHPhotoLibrary` `.addOnly` / Android `MediaStore`）、系统分享（`UIActivityViewController` / `FileProvider`）、隐私缓存失效与双端自动化测试

## Phase 6A：全局主题系统与设置页面重构（已完成）
- [x] 建立四套全局主题（Paper / Moss / Sepia / Ink）、跟随系统深浅色切换及 `shared/design/tokens.json` 语义 Token 同步
- [x] 完成 iOS（Environment）与 Android（CompositionLocal + MaterialTheme + 状态栏/导航栏适配）全页面主题适配，保持 AppTheme 与 ReceiptTheme 独立
- [x] 重构设置页面（01–05 编号分组）、2×2 实时绘制主题缩略图、默认账本视图、日历农历显示、触觉/音效/小票动效开关、关于余白与隐私说明
- [x] 补充 Phase 6A 双端自动化测试（主题切换、偏好恢复、农历转换、小票独立性）

## Phase 6B：完整备份、数据恢复与跨平台迁移（已完成）
- [x] 建立跨平台 `balance.backup`（`schemaVersion: 1`）与 `balance.transactions` 协议（`shared/schema/backup-v1.json`、`shared/fixtures/backup-v1.json`、`docs/BACKUP_SPEC.md`）
- [x] 实现双端数据管理页（01–04 分组）、系统文件导出（`fileExporter` / SAF）、格式自动识别与导入预览
- [x] 实现非破坏性合并导入（幂等去重、ID 冲突保留本地、分类/场景映射）与原子化完整恢复（保护性备份校验与失败回滚）
- [x] 实现通用 JSON 导出、UTF-8 BOM CSV 导出（含公式注入防护）、只读完整性检查、两步清空数据及双端自动化测试

## Phase 6C：账单搜索、多维筛选与批量管理（已完成）
- [x] 实现统一 `TransactionQueryEngine`（多关键词 AND/OR、整数分精确金额、多维筛选与稳定排序）
- [x] 实现搜索页（防抖、筛选面板、条件标签、快捷筛选、隐私可控最近搜索、分页加载与完整摘要）
- [x] 实现首页/流水/搜索多选模式、事务化批量修改分类/场景/导出/删除与冲突安全撤销
- [x] 编写 `docs/SEARCH_SPEC.md` 与双端自动化及 1k/10k/100k 性能测试

## Phase 7A：全工程审查、数据可靠性与业务一致性（已完成）
- [x] 完成双端金额计算、数据库持久化与迁移、日期边界、统计一致性、导入/备份及隐私安全全面审查
- [x] 修复 iOS `BalanceApp` 强制浅色覆盖系统深色模式、Android `AmountParser` Locale 格式化及自定义日期起点问题
- [x] 补充 Phase 7A 双端回归测试（精确小数、10,000 笔汇总、闰年/跨年边界、全局统计一致性）并输出 `docs/AUDIT_PHASE_7A.md`

## Phase 7B：全局 UI 精修与交互一致性（已完成）
- [x] 同步 `shared/design/tokens.json` 与双端 `DesignTokens`（`pageHorizontal = 20`、圆角 `8/10/12`），补齐日历 `亿` 单位缩写
- [x] 优化多选模式下禁用左滑删除防冲突、修复 Android 深色模式删除文字对比度，完善日历与装饰元素无障碍语义
- [x] 更新 `docs/UI.md` 并输出 `docs/UI_REVIEW_PHASE_7B.md`

## Phase 7C：App 图标、启动页与品牌视觉（已完成）
- [x] 建立 `shared/assets/brand/` 临时矢量品牌母版及可重复生成脚本 `generate_brand_assets.swift`
- [x] 配置双端 Release（`#234735`/`#F8F7F0`，「余白」）与 Debug（`#171816`/`#D6BB87`，「余白 Dev」）图标，保留既有应用标识与签名配置
- [x] 配置 iOS `UILaunchScreen`（浅/深色 `LaunchBackground` + `LaunchMark`）与 Android `values-v31` 原生 SplashScreen，优化双端「关于余白」页面并输出 `docs/BRAND.md`

## Phase 8：多账户、私密账户与账单双时间体系（已完成）
- [x] 新增 `AccountRecord` / `AccountEntity` 与账户间转账（`transfer`，不计入收支），实现 V2→V3 幂等事务迁移
- [x] 实现加密独立「私密空间」（iOS CryptoKit AES-GCM + Keychain / Android Keystore AES-GCM），支持密码/生物识别、隐藏入口长按唤醒与后台隐私遮罩
- [x] 实现账单双时间体系（`occurredAt` + 时区、`createdAt?` 未知保留、`updatedAt` 仅编辑后展示、禁止未来时间、双时间排序）与双端单元测试
