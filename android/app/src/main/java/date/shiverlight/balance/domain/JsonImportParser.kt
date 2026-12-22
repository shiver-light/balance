package date.shiverlight.balance.domain

import org.json.JSONArray
import org.json.JSONObject

data class ImportRowError(
    val index: Int, // 1-based index
    val key: String?,
    val reason: String
)

data class ParsedImportItem(
    val id: String,
    val dateEpochMillis: Long,
    val dateKey: String,
    val type: TransactionType,
    val amount: Long,
    val categoryName: String,
    val remark: String?,
    val hasReimbursement: Boolean,
    val sourceId: String?
)

data class ImportPreviewResult(
    val validItems: List<ParsedImportItem>,
    val duplicateCount: Int,
    val errors: List<ImportRowError>,
    val latestImportedYearMonth: Pair<Int, Int>?
) {
    val validCount: Int get() = validItems.size
    val errorCount: Int get() = errors.size
}

object JsonImportParser {
    fun stripUtf8Bom(bytes: ByteArray): ByteArray {
        return if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            bytes.copyOfRange(3, bytes.size)
        } else {
            bytes
        }
    }

    fun parse(bytes: ByteArray, existingTransactionIds: Set<String>): ImportPreviewResult {
        val text = stripUtf8Bom(bytes).toString(Charsets.UTF_8).trim()
        val array = try {
            JSONArray(text)
        } catch (_: Exception) {
            throw IllegalArgumentException("JSON 文件结构无效，请确认顶层为账单数组")
        }

        val seenKeysInFile = mutableSetOf<String>()
        val validItems = mutableListOf<ParsedImportItem>()
        var duplicateCount = 0
        val errors = mutableListOf<ImportRowError>()
        var latestMillis: Long? = null
        var latestDateKey: String? = null

        for (i in 0 until array.length()) {
            val rowNumber = i + 1
            val obj = array.optJSONObject(i)
            if (obj == null) {
                errors.add(ImportRowError(rowNumber, null, "记录格式错误"))
                continue
            }

            val trimmedKey = optCleanString(obj, "key")
            if (trimmedKey.isNullOrEmpty()) {
                errors.add(ImportRowError(rowNumber, null, "缺少 key 标识"))
                continue
            }

            if (trimmedKey in seenKeysInFile || trimmedKey in existingTransactionIds) {
                duplicateCount++
                continue
            }

            val currency = optCleanString(obj, "currency")?.uppercase() ?: ""
            if (currency != "CNY") {
                val reason = if (currency.isEmpty()) "缺少币种字段" else "暂不支持币种 $currency（仅支持 CNY）"
                errors.add(ImportRowError(rowNumber, trimmedKey, reason))
                continue
            }

            val rawType = optCleanString(obj, "type")
            val mappedType = mapType(rawType)
            if (mappedType == null) {
                errors.add(ImportRowError(rowNumber, trimmedKey, "未知账单类型：${rawType ?: "空"}"))
                continue
            }

            val rawDate = optCleanString(obj, "date")
            val parsedDate = rawDate?.let { DateHelper.parseImportDate(it) }
            if (parsedDate == null) {
                errors.add(ImportRowError(rowNumber, trimmedKey, "日期无效：${rawDate ?: "空"}"))
                continue
            }

            val moneyRaw = if (obj.has("money") && !obj.isNull("money")) obj.get("money").toString() else null
            if (moneyRaw == null) {
                errors.add(ImportRowError(rowNumber, trimmedKey, "缺少金额字段"))
                continue
            }

            val cents = try {
                AmountParser.parseCents(moneyRaw)
            } catch (e: AmountParser.ParseException) {
                errors.add(ImportRowError(rowNumber, trimmedKey, e.message ?: "金额格式无效"))
                continue
            }

            val categoryName = optCleanString(obj, "category")?.takeIf { it.isNotEmpty() } ?: "其他"
            val remark = optCleanString(obj, "remark")?.takeIf { it.isNotEmpty() }
            val hasBx = obj.optInt("hasbx", 0) != 0
            val sourceId = optCleanString(obj, "sourceid")?.takeIf { it.isNotEmpty() }

            seenKeysInFile.add(trimmedKey)
            validItems.add(
                ParsedImportItem(
                    id = trimmedKey,
                    dateEpochMillis = parsedDate.epochMillis,
                    dateKey = parsedDate.dateKey,
                    type = mappedType,
                    amount = cents,
                    categoryName = categoryName,
                    remark = remark,
                    hasReimbursement = hasBx,
                    sourceId = sourceId
                )
            )

            if (latestMillis == null || parsedDate.epochMillis > latestMillis) {
                latestMillis = parsedDate.epochMillis
                latestDateKey = parsedDate.dateKey
            }
        }

        val latestYM = latestDateKey?.let { DateHelper.yearMonth(it) }
        return ImportPreviewResult(
            validItems = validItems,
            duplicateCount = duplicateCount,
            errors = errors,
            latestImportedYearMonth = latestYM
        )
    }

    private fun optCleanString(obj: JSONObject, key: String): String? {
        if (!obj.has(key) || obj.isNull(key)) return null
        return obj.optString(key).trim()
    }

    private fun mapType(raw: String?): TransactionType? = when (raw) {
        "支出" -> TransactionType.EXPENSE
        "收入" -> TransactionType.INCOME
        "报销" -> TransactionType.REIMBURSEMENT
        "报销记录" -> TransactionType.REIMBURSEMENT_RECORD
        else -> null
    }
}
