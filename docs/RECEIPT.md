# 生活小票规范（RECEIPT.md）— 余白 Balance

## 1. 架构与职责分离
为满足 Phase 5A 预览与 Phase 5B 高清 PNG 导出复用，小票模块严格分为四层：
1. **`ReceiptSnapshotBuilder`**：直接基于 `InsightsSummary`（月度/年度）或 `SceneDetailSummary`（场景）生成只读 `ReceiptSnapshot`，不持久化入库，不重复维护统计口径。
2. **`ReceiptPrivacyOptions` / `ReceiptDisplayModelBuilder`**：根据隐私模式（`仅支出` / `完整` / `比例`）与隐藏开关（`hideSceneName`、`hideCustomCategoryNames`）生成脱敏 `ReceiptDisplayModel`。被隐藏字段在模型层直接置空或替换（如 `分类 01`），绝不通过透明度或白色文字遮盖。
3. **`ReceiptTheme` & `ReceiptLayoutView` / `ReceiptLayout`**：纯无状态热敏小票渲染组件，零依赖数据库、导航与工具栏，可直接传入 Phase 5B 的 `ImageRenderer`（iOS）或 `ComposeView` / `Picture`（Android）离屏渲染导出长图。
4. **`ReceiptPreviewView` / `ReceiptPreviewDialog`**：全屏预览容器，提供顶部返回/展示设置与底部隐私模式切换。

## 2. 小票纸张样式与视觉（ReceiptPaperStyle / ReceiptTheme）
- 预览底色：`#E9E6DF`
- 三种内置纸张样式（持久化保存，独立于 App 全局主题）：
  - **01 Original 原纸**：纸面 `#FFFDF7`、主墨色 `#292824`、辅助文字 `#77736B`、虚线 `#AAA69D`
  - **02 Vintage 旧纸**：纸面 `#F1E6CF`、主墨色 `#514331`、辅助文字 `#74634D`、虚线 `#AA987B`
  - **03 Moss 苔纸**：纸面 `#E6ECE1`、主墨色 `#304839`、辅助文字 `#637363`、虚线 `#A2B09D`
- 两种导出背景：**带背景**（暖灰底 `#E9E6DF` + 四周留白 + 轻阴影，默认）与 **纯小票**（纸张外部透明 Alpha 通道 PNG，保留锯齿纸边与纸面底色）。
- 视觉特征：顶部/底部原生 `Path` 锯齿边缘、细虚线分隔、等宽数字、超长分类换行并优先保证金额完整、确定性装饰条形码（仅基于小票类型/编号/笔数生成，不包含账单 ID、备注或敏感金额）。

## 3. 三种小票类型
- **月度小票**（`BL-YYYY-MM`）：英文月份+年份、日期范围（当月截至今日）、全部分类支出降序、总支出/收入/结余、记录笔数/日均支出/有支出天数、文案 `THANK YOU FOR LIVING.`。
- **年度小票**（`BL-YYYY`）：`ANNUAL RECEIPT`、已到达月份（`JAN`..`DEC`，历史年份 12 个月，未来月份不展示）、前 5 分类 + 合并 `其他分类`、月均支出、文案 `A YEAR OF LITTLE THINGS.`。
- **场景小票**（`BL-S-YYYYMMDD`）：场景名称、记录范围/跨度、各分类支出、消费日均支出（总支出 / 有支出记录的天数）、文案 `A LITTLE TIME ELSEWHERE.`。

## 4. 动效、撕纸交互与高清导出（Phase 5B）
- **打印动效**：首次进入预览播放一次热敏出纸动画（背景 150ms + 裁剪位移出纸 780ms + 停顿 100ms + 操作栏渐显 150ms，总时长 ≤ 1.3s），支持点击跳过、减少动态效果适配及轻触觉反馈；切换纸张样式或隐私模式不重播。
- **可选撕纸交互**：打印完成后在小票顶部虚线区域支持横向拖动（≥ 60% 宽度完成撕纸，隐藏顶部打印出口），不影响数据库、统计或导出图片完整性。
- **高清离线渲染与内存保护**：
  - iOS 使用 `ImageRenderer`（`scale = 4.0`）、Android 使用原生离屏 `Canvas`/`Bitmap` 渲染 `ReceiptDisplayModel`，默认目标宽度 `1440px`，完全独立于当前屏幕滚动位置。
  - `ReceiptExportPlanner` 根据 `24,000,000` 像素预算与 `12,000px` 单图高度上限自动降级宽度（最低 `720px`）或按自然分类行分页导出，绝不静默截断或崩溃。
- **相册保存与系统分享**：
  - iOS 使用 `PHPhotoLibrary` `.addOnly` 权限（`NSPhotoLibraryAddUsageDescription`）与 `UIActivityViewController`；Android 使用 `MediaStore`（`Pictures/Balance`，API 28 及以下按需申请 `WRITE_EXTERNAL_STORAGE`）与 `FileProvider` `ACTION_SEND`。
  - 默认导出文件名仅含类型与日期（如 `Balance_2026_11.png`、`Balance_2026_Annual.png`、`Balance_Scene_20261221.png`），不含姓名、金额、备注或敏感场景名。
  - 切换隐私模式、纸张样式或导出背景立即失效已有导出缓存；若切换至更严格隐私模式，正在进行的异步导出结果会被丢弃。

纸张样式只在预览中选择并自动记忆；隐私模式每次新建预览默认「仅支出」，预览内更改不持久化。打印动效默认开启且遵循系统减少动态效果，旧用户已关闭打印动效的偏好继续保留。
