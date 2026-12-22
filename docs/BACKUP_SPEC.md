# 完整备份与跨平台迁移规范（BACKUP_SPEC.md）— 余白 Balance

## 1. 协议定位
`balance.backup`（`schemaVersion: 1`）是余白 Balance 的平台无关完整备份协议，用于 iOS 与 Android 之间双向迁移、本机保护性备份与全量恢复。所有字段统一使用 `camelCase`，以 UTF-8 明文 JSON 编码，默认文件名 `Balance_Backup_yyyyMMdd_HHmmss.json`。

## 2. 根对象结构
| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `format` | `String` | 固定为 `"balance.backup"` |
| `schemaVersion` | `Int` | 当前为 `1`；遇到高于当前支持版本的备份时禁止恢复并提示升级应用 |
| `appVersion` | `String` | 导出时应用版本号 |
| `exportedAt` | `String` | ISO 8601 UTC 时间戳 |
| `currency` | `String` | 固定为 `"CNY"` |
| `summary` | `Object?` | 导出时统计快照（仅供参考，恢复时必须重新校验实际数组） |
| `categories` | `Array` | 全部分类（含稳定 `id`、名称、类型、语义图标、排序、归档状态） |
| `scenes` | `Array` | 全部场景（含稳定 `id`、名称、排序、归档状态、`createdAt`） |
| `transactions` | `Array` | 全部账单（`amount` 为 `Int64` 整数分，`dateKey` + `time` 保留本地自然日） |
| `preferences` | `Object?` | 可迁移用户偏好（主题、默认视图、农历、触觉/音效、当前场景、小票设置）；不包含临时文件、权限状态或调试配置 |

## 3. 通用账单导出协议（`balance.transactions`）
- 根对象：`format = "balance.transactions"`、`schemaVersion = 1`、`exportedAt`、`currency = "CNY"`、`amountUnit = "cents"`、`categories`、`scenes`、`transactions`。
- 支持按时间范围（全部/本月/本年/自定义）及收支类型、分类、场景筛选导出；不包含用户偏好，支持重新合并导入。

## 4. CSV 导出规范
- 编码：UTF-8 BOM（`0xEF 0xBB 0xBF`），兼容 Excel 与 Numbers。
- 列：`账单ID,日期,时间,类型,金额（元）,币种,分类,场景,备注`（支持导出前关闭备注列）。
- 安全处理：严格遵循 RFC 4180 转义逗号、双引号与换行；对以 `=`、`+`、`-`、`@`、`\t`、`\r` 开头的文本单元格自动加单引号 `'` 前缀，防止表格公式注入。

## 5. 合并导入与完整恢复安全机制
1. **合并导入**：按稳定 `id` 匹配账单，业务内容一致则跳过（幂等），内容冲突默认保留本地版本；按 `(type, name)` 与稳定 `id` 映射分类，按稳定 `id` 与歧义检测处理场景，不覆盖用户偏好与 `activeSceneId`。
2. **完整恢复**：仅接受通过完整性校验的 `balance.backup`；执行前必须在应用私有目录创建保护性备份并验证可解析，随后在单个数据库事务中原子替换全量数据；偏好恢复默认关闭，需用户显式勾选。
