# 历史 JSON 导入规范（IMPORT_SPEC.md）— 余白 Balance

## 1. 支持格式
- 文件扩展名：`.json`、`.txt`。
- 编码：UTF-8 及带 UTF-8 BOM（`0xEF 0xBB 0xBF`）。
- 顶层结构：JSON 数组 `[ ... ]`。

## 2. 字段映射
| 原始字段 | 目标字段 | 规则 |
| --- | --- | --- |
| `key` | `Transaction.id` | 必填非空字符串；用于去重 |
| `date` | `Transaction.date` / `dateKey` | 格式 `yyyy-MM-dd HH:mm:ss`（兼容 ISO8601）；校验合法日期（含闰年校验） |
| `category` | `Category` | 按名称与类型匹配现有分类；不存在时保留原名自动创建自定义分类 |
| `type` | `TransactionType` | `支出`→`expense`，`收入`→`income`，`报销`→`reimbursement`，`报销记录`→`reimbursementRecord` |
| `money` | `Transaction.amount` | 使用精确十进制（`Decimal` / `BigDecimal`）解析并乘以 100 转为整数分；禁止负值或超过 2 位小数精度异常（或四舍五入前校验） |
| `currency` | 校验字段 | 仅支持 `CNY`（缺失或非 `CNY` 记录跳过并给出原因） |
| `remark` | `Transaction.remark` | 可为空、`null` 或缺失 |
| `hasbx` | `hasReimbursement` | 仅记录历史报销标记 |
| `sourceid` | `sourceId` | 仅记录历史关联 ID |
| `asset` / `username` / `billflag` | 忽略 | 不解析入库 |

## 3. 去重与事务规则
1. 同时检查**文件内部重复 `key`** 与 **数据库已有 `id`**。
2. 重复记录不写入，在预览中计入重复数量；**绝不覆盖**已经被用户修改过的账单（含用户已设置的 `sceneId`）。
3. 旧版 JSON 缺少 `sceneId` 时正常导入，`sceneId` 默认为空，**禁止**根据全局当前场景自动填入。
4. 导入前必须展示预览：有效数、重复数、异常数（含序号与原因）。
5. 用户确认后在单个数据库事务中写入；任一写入失败整体回滚。
6. 导入成功后，首页自动跳转至最近一笔有效导入账单所在月份。

## 4. 完整备份与通用账单导出导入（Phase 6B）
- 自动识别文件根节点：
  - `format == "balance.backup"`（`schemaVersion: 1`）：完整备份，支持预览后**合并导入**或**完整恢复**（恢复前创建并校验本机保护性备份，单个事务原子替换）。
  - `format == "balance.transactions"`（`schemaVersion: 1`）：通用账单导出，支持预览后**合并导入**。
  - JSON 数组 `[ ... ]`：原始历史 JSON / TXT 账单数组。
- 遇到更高 `schemaVersion` 或不支持的格式时明确阻止并提示升级应用；详见 [BACKUP_SPEC.md](file:///Users/raymond/src/balance/docs/BACKUP_SPEC.md)。
