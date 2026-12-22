# 数据模型规范（DATA_MODEL.md）— 余白 Balance

## 1. 核心实体

### Transaction
| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `String` | 唯一标识（导入保留原始 `key`，新建使用 UUID/稳定 ID） |
| `date` | `DateTime` | 交易发生时间（包含自然日归属） |
| `dateKey` | `String` | 规范化本地自然日 `YYYY-MM-DD`，防止跨时区后账单跨日 |
| `type` | `TransactionType` | `expense` / `income` / `reimbursement` / `reimbursementRecord` |
| `amount` | `Int64` | 金额（整数分，非负） |
| `categoryId` | `String` | 关联分类稳定 ID |
| `sceneId` | `String?` | 关联场景稳定 ID（可为空） |
| `remark` | `String?` | 可选备注 |
| `hasReimbursement` | `Bool` | 对应原始 `hasbx != 0` |
| `sourceId` | `String?` | 对应原始 `sourceid` |
| `isUserModified` | `Bool` | 用户本地编辑过，重复导入时禁止覆盖 |
| `createdAt` | `DateTime` | 创建时间 |
| `updatedAt` | `DateTime` | 更新时间 |

### Category
| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `String` | 稳定分类 ID（如 `cat_expense_food` 或自定义 UUID） |
| `name` | `String` | 分类名称（同收支类型内唯一，可重命名） |
| `type` | `TransactionType` | 所属收支类型 |
| `icon` | `String` | 统一单色线性图标语义 key（`food`/`coffee`/`transport`/`shopping`/`daily`/`clothing`/`beauty`/`entertainment`/`education`/`medical`/`housing`/`communication`/`gift`/`travel`/`salary`/`bonus`/`investment`/`reimbursement`/`other`） |
| `sortOrder` | `Int` | 排序权重 |
| `archived` | `Bool` | 是否归档（归档后不删除历史账单；系统兜底「其他」不可归档） |

### Scene（内部类型：LedgerScene）
| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | `String` | 稳定场景 ID |
| `name` | `String` | 场景名称（去首尾空白、唯一） |
| `sortOrder` | `Int` | 排序权重 |
| `archived` | `Bool` | 是否归档（归档后保留历史账单关联） |
| `createdAt` | `DateTime` | 创建时间 |

## 2. 数据库迁移与版本演进
- **iOS (SwiftData)**：`BalanceSchemaV1` → `BalanceSchemaV2` 轻量迁移（`BalanceMigrationPlan`），为 `TransactionEntity` 新增可空 `sceneId`，新增 `LedgerSceneEntity`。
- **Android (Room)**：`BalanceDatabase` `version = 1` → `version = 2`，提供 `MIGRATION_1_2`（`ALTER TABLE transactions ADD COLUMN sceneId TEXT` 与 `CREATE TABLE IF NOT EXISTS scenes`），禁止破坏性迁移。

## 3. 金额与日期规则
- **金额**：全程以整数分（`Int64` / `Long`）存储与计算，禁止使用 `Float` / `Double` 进行金额运算。
- **日期与时区**：
  - 导入与新建时均解析并持久化 `dateKey`（`YYYY-MM-DD`）及对应自然日内的时间戳。
  - 按日、按月聚合严格基于 `dateKey`（或本地固定自然日提取），避免设备切换时区后导致历史账单跨日偏移。

## 4. 统计口径
- 普通月度/日度**支出**仅统计 `type == expense`。
- 普通月度/日度**收入**仅统计 `type == income`。
- **结余** = 收入 - 支出。
- `reimbursement`（报销）与 `reimbursementRecord`（报销记录）保留为可查看独立记录，默认**不计入**普通收入、支出和结余。

## 5. 完整备份导出协议（已实现，见 `shared/schema/backup-v1.json`）
- 根对象：`format: "balance.backup"`、`schemaVersion: 1`、`appVersion`、`exportedAt`、`currency: "CNY"`、`summary`、`categories`、`scenes`、`transactions`（`amount` 为整数分，`dateKey` + `time` 保留本地自然日语义）、`preferences`。
- 详见 [BACKUP_SPEC.md](file:///Users/raymond/src/balance/docs/BACKUP_SPEC.md) 与 [backup-v1.json](file:///Users/raymond/src/balance/shared/fixtures/backup-v1.json)。


## V3 扩展：多账户、私密账户与账单双时间体系
- **Account**：`id`、`name`、`kind`（`wechat` / `alipay` / `bankCard` / `cash` / `custom`）、`icon`、`initialBalanceCents`、`isPrivate`、`isDefault`、`sortOrder`、`archived`、`createdAt`。余额 = `initialBalanceCents + income - expense + transferIn - transferOut`；转账（`transfer`）不计入普通收支。
- **双时间体系**：`occurredAt`（原 `date`）+ `occurredTimeZoneId`（保存发生时 IANA 时区 ID，确保跨时区不跨日）；`createdAt` 可为空（V2 迁移历史记录保持空值，详情展示「未知」，编辑不覆盖）；`updatedAt`（仅编辑过时在详情展示）。
- **私密空间隔离**：私密账户与私密流水独立加密存储于 `private_vault.enc`（iOS `CryptoKit.AES.GCM` + Keychain；Android `AndroidKeyStore` `AES/GCM/NoPadding`），普通库查询、导出、统计与搜索物理隔离，锁定时内存即时清空。
