package date.shiverlight.balance.domain

import date.shiverlight.balance.data.DefaultCategories
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class BackupSummaryDTO(
    val transactionCount: Int,
    val categoryCount: Int,
    val sceneCount: Int,
    val totalIncomeCents: Long,
    val totalExpenseCents: Long
)

data class BackupCategoryDTO(
    val id: String,
    val name: String,
    val type: String,
    val icon: String,
    val sortOrder: Int,
    val archived: Boolean
)

data class BackupSceneDTO(
    val id: String,
    val name: String,
    val sortOrder: Int,
    val archived: Boolean,
    val createdAt: String
)

data class BackupTransactionDTO(
    val id: String,
    val dateKey: String,
    val time: String,
    val type: String,
    val amount: Long,
    val categoryId: String,
    val sceneId: String?,
    val remark: String?,
    val hasReimbursement: Boolean,
    val sourceId: String?,
    val isUserModified: Boolean,
    val createdAt: String,
    val updatedAt: String
)

data class BackupPreferencesDTO(
    val themeMode: String?,
    val selectedTheme: String?,
    val defaultLedgerView: String?,
    val showLunarCalendar: Boolean?,
    val hapticsEnabled: Boolean?,
    val soundEnabled: Boolean?,
    val activeSceneId: String?,
    val receiptPaperStyle: String?,
    val receiptPrivacyMode: String?,
    val receiptPrintAnimationEnabled: Boolean?,
    val receiptTearEnabled: Boolean?,
    val receiptExportBackground: String?
)

data class BalanceBackupDocument(
    val format: String,
    val schemaVersion: Int,
    val appVersion: String,
    val exportedAt: String,
    val currency: String,
    val summary: BackupSummaryDTO?,
    val categories: List<BackupCategoryDTO>,
    val scenes: List<BackupSceneDTO>,
    val transactions: List<BackupTransactionDTO>,
    val preferences: BackupPreferencesDTO?
)

sealed interface DetectedImportFormat {
    val formatDisplayName: String
    data class FullBackup(val doc: BalanceBackupDocument) : DetectedImportFormat {
        override val formatDisplayName = "余白完整备份 (balance.backup)"
    }
    data class UniversalTransactions(val schemaVersion: Int, val exportedAt: String) : DetectedImportFormat {
        override val formatDisplayName = "余白通用账单 (balance.transactions)"
    }
    data class LegacyArray(val preview: ImportPreviewResult) : DetectedImportFormat {
        override val formatDisplayName = "历史 JSON 数组"
    }
}

class BackupParseException(message: String) : IllegalArgumentException(message)

data class IntegrityIssue(
    val kind: String,
    val detail: String
)

data class DataIntegrityReport(
    val transactionCount: Int,
    val categoryCount: Int,
    val sceneCount: Int,
    val issues: List<IntegrityIssue>
) {
    val isHealthy: Boolean get() = issues.isEmpty()
}

object DataIntegrityChecker {
    fun check(
        transactions: List<TransactionRecord>,
        categories: List<CategoryRecord>,
        scenes: List<LedgerScene>,
        activeSceneId: String?
    ): DataIntegrityReport {
        val issues = mutableListOf<IntegrityIssue>()
        val seenIds = HashSet<String>()
        var dupTx = 0
        var invalidAmount = 0
        var invalidDate = 0
        var danglingCat = 0
        var danglingScene = 0
        var typeMismatch = 0

        val catsById = categories.associateBy { it.id }
        val scenesById = scenes.associateBy { it.id }
        var totalExp = 0L
        var totalInc = 0L

        for (tx in transactions) {
            if (!seenIds.add(tx.id)) dupTx++
            if (tx.amount < 0L) invalidAmount++
            if (DateHelper.parseImportDate("${tx.dateKey} 00:00:00") == null) invalidDate++
            val cat = catsById[tx.categoryId]
            if (cat == null) {
                danglingCat++
            } else if (tx.type.isOrdinaryStatIncluded && cat.type != tx.type) {
                typeMismatch++
            }
            if (!tx.sceneId.isNullOrEmpty() && scenesById[tx.sceneId] == null) {
                danglingScene++
            }
            if (tx.type == TransactionType.EXPENSE) totalExp += tx.amount
            if (tx.type == TransactionType.INCOME) totalInc += tx.amount
        }

        if (dupTx > 0) issues.add(IntegrityIssue("重复账单 ID", "发现 $dupTx 笔重复主键"))
        if (invalidAmount > 0) issues.add(IntegrityIssue("无效金额", "发现 $invalidAmount 笔负数金额"))
        if (invalidDate > 0) issues.add(IntegrityIssue("非法日期", "发现 $invalidDate 笔非法日期"))
        if (danglingCat > 0) issues.add(IntegrityIssue("失效分类引用", "发现 $danglingCat 笔账单缺少对应分类"))
        if (danglingScene > 0) issues.add(IntegrityIssue("失效场景引用", "发现 $danglingScene 笔账单缺少对应场景"))
        if (typeMismatch > 0) issues.add(IntegrityIssue("分类类型不匹配", "发现 $typeMismatch 笔账单与分类收支类型不一致"))

        if (!activeSceneId.isNullOrEmpty()) {
            val active = scenesById[activeSceneId]
            if (active == null) {
                issues.add(IntegrityIssue("无效当前场景", "当前场景 ID 已不存在"))
            } else if (active.archived) {
                issues.add(IntegrityIssue("无效当前场景", "当前场景「${active.name}」已被归档"))
            }
        }

        val catExpSum = transactions.filter { it.type == TransactionType.EXPENSE && catsById[it.categoryId] != null }.sumOf { it.amount }
        val catIncSum = transactions.filter { it.type == TransactionType.INCOME && catsById[it.categoryId] != null }.sumOf { it.amount }
        if (catExpSum != totalExp || catIncSum != totalInc) {
            issues.add(IntegrityIssue("汇总一致性异常", "全局收支与分类汇总不一致"))
        }

        return DataIntegrityReport(
            transactionCount = transactions.size,
            categoryCount = categories.size,
            sceneCount = scenes.size,
            issues = issues
        )
    }
}

data class BackupImportPreview(
    val formatLabel: String,
    val schemaVersion: Int,
    val exportedAt: String,
    val dateRangeText: String,
    val totalRecordCount: Int,
    val newTransactionCount: Int,
    val duplicateCount: Int,
    val conflictCount: Int,
    val errorCount: Int,
    val newCategoryCount: Int,
    val newSceneCount: Int,
    val archivedCategoryCount: Int,
    val archivedSceneCount: Int,
    val sceneAmbiguityCount: Int,
    val errors: List<ImportRowError>,
    val canFullRestore: Boolean,
    val fullRestoreBlockedReason: String?,
    val categoriesToInsert: List<CategoryRecord>,
    val scenesToInsert: List<LedgerScene>,
    val transactionsToInsert: List<TransactionRecord>,
    val fullRestoreCategories: List<CategoryRecord>,
    val fullRestoreScenes: List<LedgerScene>,
    val fullRestoreTransactions: List<TransactionRecord>,
    val preferences: BackupPreferencesDTO?
)

object BackupEngine {
    const val CURRENT_SCHEMA_VERSION = 1

    fun stripUtf8Bom(bytes: ByteArray): ByteArray {
        return if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            bytes.copyOfRange(3, bytes.size)
        } else {
            bytes
        }
    }

    fun isoString(epochMillis: Long): String =
        DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(epochMillis))

    fun epochMillisFromIso(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        return try {
            Instant.parse(iso).toEpochMilli()
        } catch (_: Exception) {
            null
        }
    }

    fun timeString(epochMillis: Long): String {
        val sdf = SimpleDateFormat("HH:mm:ss", Locale.US)
        sdf.timeZone = TimeZone.getDefault()
        return sdf.format(Date(epochMillis))
    }

    fun reconstructEpochMillis(dateKey: String, time: String): Long? {
        if (DateHelper.parseImportDate("$dateKey 00:00:00") == null) return null
        val tParts = time.split(":").mapNotNull { it.toIntOrNull() }
        if (tParts.size != 3 || tParts[0] !in 0..23 || tParts[1] !in 0..59 || tParts[2] !in 0..59) return null
        val dParts = dateKey.split("-").mapNotNull { it.toIntOrNull() }
        if (dParts.size != 3) return null
        val cal = Calendar.getInstance()
        cal.set(dParts[0], dParts[1] - 1, dParts[2], tParts[0], tParts[1], tParts[2])
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun buildBackupDocument(
        transactions: List<TransactionRecord>,
        categories: List<CategoryRecord>,
        scenes: List<LedgerScene>,
        preferences: BackupPreferencesDTO?,
        appVersion: String,
        exportedAtMillis: Long = System.currentTimeMillis()
    ): BalanceBackupDocument {
        val totalIncome = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
        val totalExpense = transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
        return BalanceBackupDocument(
            format = "balance.backup",
            schemaVersion = CURRENT_SCHEMA_VERSION,
            appVersion = appVersion,
            exportedAt = isoString(exportedAtMillis),
            currency = "CNY",
            summary = BackupSummaryDTO(
                transactionCount = transactions.size,
                categoryCount = categories.size,
                sceneCount = scenes.size,
                totalIncomeCents = totalIncome,
                totalExpenseCents = totalExpense
            ),
            categories = categories.map {
                BackupCategoryDTO(it.id, it.name, it.type.rawValue, it.icon, it.sortOrder, it.archived)
            },
            scenes = scenes.map {
                BackupSceneDTO(it.id, it.name, it.sortOrder, it.archived, isoString(it.createdAtMillis))
            },
            transactions = transactions.map {
                BackupTransactionDTO(
                    id = it.id,
                    dateKey = it.dateKey,
                    time = timeString(it.dateEpochMillis),
                    type = it.type.rawValue,
                    amount = it.amount,
                    categoryId = it.categoryId,
                    sceneId = it.sceneId,
                    remark = it.remark,
                    hasReimbursement = it.hasReimbursement,
                    sourceId = it.sourceId,
                    isUserModified = it.isUserModified,
                    createdAt = isoString(it.createdAtMillis ?: it.dateEpochMillis),
                    updatedAt = isoString(it.updatedAtMillis)
                )
            },
            preferences = preferences
        )
    }

    fun encodeBackupJson(doc: BalanceBackupDocument): ByteArray {
        val root = JSONObject().apply {
            put("format", doc.format)
            put("schemaVersion", doc.schemaVersion)
            put("appVersion", doc.appVersion)
            put("exportedAt", doc.exportedAt)
            put("currency", doc.currency)
            doc.summary?.let { s ->
                put("summary", JSONObject().apply {
                    put("transactionCount", s.transactionCount)
                    put("categoryCount", s.categoryCount)
                    put("sceneCount", s.sceneCount)
                    put("totalIncomeCents", s.totalIncomeCents)
                    put("totalExpenseCents", s.totalExpenseCents)
                })
            }
            put("categories", JSONArray().apply {
                doc.categories.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("name", c.name)
                        put("type", c.type)
                        put("icon", c.icon)
                        put("sortOrder", c.sortOrder)
                        put("archived", c.archived)
                    })
                }
            })
            put("scenes", JSONArray().apply {
                doc.scenes.forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.id)
                        put("name", s.name)
                        put("sortOrder", s.sortOrder)
                        put("archived", s.archived)
                        put("createdAt", s.createdAt)
                    })
                }
            })
            put("transactions", JSONArray().apply {
                doc.transactions.forEach { tx ->
                    put(JSONObject().apply {
                        put("id", tx.id)
                        put("dateKey", tx.dateKey)
                        put("time", tx.time)
                        put("type", tx.type)
                        put("amount", tx.amount)
                        put("categoryId", tx.categoryId)
                        put("sceneId", tx.sceneId ?: JSONObject.NULL)
                        put("remark", tx.remark ?: JSONObject.NULL)
                        put("hasReimbursement", tx.hasReimbursement)
                        put("sourceId", tx.sourceId ?: JSONObject.NULL)
                        put("isUserModified", tx.isUserModified)
                        put("createdAt", tx.createdAt)
                        put("updatedAt", tx.updatedAt)
                    })
                }
            })
            doc.preferences?.let { p ->
                put("preferences", JSONObject().apply {
                    put("themeMode", p.themeMode ?: JSONObject.NULL)
                    put("selectedTheme", p.selectedTheme ?: JSONObject.NULL)
                    put("defaultLedgerView", p.defaultLedgerView ?: JSONObject.NULL)
                    put("showLunarCalendar", p.showLunarCalendar ?: JSONObject.NULL)
                    put("hapticsEnabled", p.hapticsEnabled ?: JSONObject.NULL)
                    put("soundEnabled", p.soundEnabled ?: JSONObject.NULL)
                    put("activeSceneId", p.activeSceneId ?: JSONObject.NULL)
                    put("receiptPaperStyle", p.receiptPaperStyle ?: JSONObject.NULL)
                    put("receiptPrivacyMode", p.receiptPrivacyMode ?: JSONObject.NULL)
                    put("receiptPrintAnimationEnabled", p.receiptPrintAnimationEnabled ?: JSONObject.NULL)
                    put("receiptTearEnabled", p.receiptTearEnabled ?: JSONObject.NULL)
                    put("receiptExportBackground", p.receiptExportBackground ?: JSONObject.NULL)
                })
            }
        }
        return root.toString(2).toByteArray(Charsets.UTF_8)
    }

    fun buildUniversalTransactionsJson(
        transactions: List<TransactionRecord>,
        categories: List<CategoryRecord>,
        scenes: List<LedgerScene>,
        exportedAtMillis: Long = System.currentTimeMillis()
    ): ByteArray {
        val catsById = categories.associateBy { it.id }
        val scenesById = scenes.associateBy { it.id }
        val usedCatIds = transactions.map { it.categoryId }.toSet()
        val usedSceneIds = transactions.mapNotNull { it.sceneId }.toSet()

        val root = JSONObject().apply {
            put("format", "balance.transactions")
            put("schemaVersion", CURRENT_SCHEMA_VERSION)
            put("exportedAt", isoString(exportedAtMillis))
            put("currency", "CNY")
            put("amountUnit", "cents")
            put("categories", JSONArray().apply {
                categories.filter { it.id in usedCatIds }.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("name", c.name)
                        put("type", c.type.rawValue)
                        put("icon", c.icon)
                        put("sortOrder", c.sortOrder)
                        put("archived", c.archived)
                    })
                }
            })
            put("scenes", JSONArray().apply {
                scenes.filter { it.id in usedSceneIds }.forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.id)
                        put("name", s.name)
                        put("sortOrder", s.sortOrder)
                        put("archived", s.archived)
                        put("createdAt", isoString(s.createdAtMillis))
                    })
                }
            })
            put("transactions", JSONArray().apply {
                transactions.forEach { tx ->
                    put(JSONObject().apply {
                        put("id", tx.id)
                        put("dateKey", tx.dateKey)
                        put("time", timeString(tx.dateEpochMillis))
                        put("type", tx.type.rawValue)
                        put("amountCents", tx.amount)
                        put("categoryId", tx.categoryId)
                        put("categoryName", catsById[tx.categoryId]?.name ?: "其他")
                        put("sceneId", tx.sceneId ?: JSONObject.NULL)
                        put("sceneName", tx.sceneId?.let { scenesById[it]?.name } ?: JSONObject.NULL)
                        put("remark", tx.remark ?: JSONObject.NULL)
                        put("hasReimbursement", tx.hasReimbursement)
                        put("sourceId", tx.sourceId ?: JSONObject.NULL)
                        put("isUserModified", tx.isUserModified)
                        put("createdAt", isoString(tx.createdAtMillis ?: tx.dateEpochMillis))
                        put("updatedAt", isoString(tx.updatedAtMillis))
                    })
                }
            })
        }
        return root.toString(2).toByteArray(Charsets.UTF_8)
    }

    fun buildCsvBytes(
        transactions: List<TransactionRecord>,
        categoriesById: Map<String, CategoryRecord>,
        scenesById: Map<String, LedgerScene>,
        includeRemark: Boolean
    ): ByteArray {
        val lines = mutableListOf<String>()
        lines.add(
            if (includeRemark) "账单ID,日期,时间,类型,金额（元）,币种,分类,场景,备注"
            else "账单ID,日期,时间,类型,金额（元）,币种,分类,场景"
        )
        for (tx in transactions) {
            val amountStr = AmountParser.formatFixedTwoDecimals(tx.amount, includeSign = false, includeCurrencySymbol = false)
                .replace(",", "")
            val catName = categoriesById[tx.categoryId]?.name ?: "其他"
            val sceneName = tx.sceneId?.let { scenesById[it]?.name } ?: ""
            val cols = mutableListOf(
                csvEscapeSafe(tx.id, protectFormula = true),
                csvEscapeSafe(tx.dateKey, protectFormula = false),
                csvEscapeSafe(timeString(tx.dateEpochMillis), protectFormula = false),
                csvEscapeSafe(tx.type.displayName, protectFormula = false),
                csvEscapeSafe(amountStr, protectFormula = false),
                "CNY",
                csvEscapeSafe(catName, protectFormula = true),
                csvEscapeSafe(sceneName, protectFormula = true)
            )
            if (includeRemark) {
                cols.add(csvEscapeSafe(tx.remark ?: "", protectFormula = true))
            }
            lines.add(cols.joinToString(","))
        }
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val body = lines.joinToString("\r\n").toByteArray(Charsets.UTF_8)
        return bom + body
    }

    fun csvEscapeSafe(raw: String, protectFormula: Boolean): String {
        var value = raw
        if (protectFormula && value.isNotEmpty()) {
            val c = value[0]
            if (c == '=' || c == '+' || c == '-' || c == '@' || c == '\t' || c == '\r') {
                value = "'$value"
            }
        }
        return if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    private data class TxInput(
        val id: String,
        val dateKey: String,
        val time: String,
        val typeRaw: String,
        val amount: Long,
        val categoryId: String,
        val sceneId: String?,
        val remark: String?,
        val hasReimbursement: Boolean,
        val sourceId: String?,
        val isUserModified: Boolean,
        val createdAt: String,
        val updatedAt: String
    )

    fun parseAnyImport(
        bytes: ByteArray,
        existingTransactions: List<TransactionRecord>,
        existingCategories: List<CategoryRecord>,
        existingScenes: List<LedgerScene>
    ): Pair<DetectedImportFormat, BackupImportPreview> {
        val clean = stripUtf8Bom(bytes)
        if (clean.isEmpty()) throw BackupParseException("文件内容为空。")
        val text = clean.toString(Charsets.UTF_8).trim()
        if (text.isEmpty()) throw BackupParseException("文件内容为空。")

        if (text.startsWith("[")) {
            val existingIds = existingTransactions.map { it.id }.toSet()
            val legacy = JsonImportParser.parse(clean, existingIds)
            val dates = legacy.validItems.map { it.dateKey }.sorted()
            val rangeText = if (dates.isEmpty()) "无有效日期" else "${dates.first()} — ${dates.last()}"
            val preview = BackupImportPreview(
                formatLabel = "历史 JSON 数组",
                schemaVersion = 0,
                exportedAt = "-",
                dateRangeText = rangeText,
                totalRecordCount = legacy.validCount + legacy.duplicateCount + legacy.errorCount,
                newTransactionCount = legacy.validCount,
                duplicateCount = legacy.duplicateCount,
                conflictCount = 0,
                errorCount = legacy.errorCount,
                newCategoryCount = 0,
                newSceneCount = 0,
                archivedCategoryCount = 0,
                archivedSceneCount = 0,
                sceneAmbiguityCount = 0,
                errors = legacy.errors,
                canFullRestore = false,
                fullRestoreBlockedReason = "历史 JSON 仅支持合并导入，不支持全量恢复。",
                categoriesToInsert = emptyList(),
                scenesToInsert = emptyList(),
                transactionsToInsert = emptyList(),
                fullRestoreCategories = emptyList(),
                fullRestoreScenes = emptyList(),
                fullRestoreTransactions = emptyList(),
                preferences = null
            )
            return DetectedImportFormat.LegacyArray(legacy) to preview
        }

        val root = try {
            JSONObject(text)
        } catch (e: Exception) {
            throw BackupParseException("JSON 解析失败：${e.message ?: "格式错误"}")
        }

        val format = root.optString("format", "")
        val schemaVer = root.optInt("schemaVersion", 0)
        if (schemaVer > CURRENT_SCHEMA_VERSION) {
            throw BackupParseException("备份版本过高（v$schemaVer），请升级余白至最新版本后再恢复。")
        }
        if (schemaVer < 1 || format.isEmpty()) {
            throw BackupParseException("不支持的文件格式，请选择余白备份、通用账单或历史账单文件。")
        }

        val currency = root.optString("currency", "CNY")
        if (currency != "CNY") {
            throw BackupParseException("当前仅支持 CNY 币种，检测到不支持的币种：$currency。")
        }

        val exportedAt = root.optString("exportedAt", "-")
        val categories = parseCategoriesArray(root.optJSONArray("categories") ?: JSONArray())
        val scenes = parseScenesArray(root.optJSONArray("scenes") ?: JSONArray())
        val txArray = root.optJSONArray("transactions") ?: throw BackupParseException("缺少 transactions 字段")

        return when (format) {
            "balance.backup" -> {
                val txInputs = parseTransactionsArray(txArray, amountField = "amount")
                val prefObj = root.optJSONObject("preferences")
                val prefs = prefObj?.let { p ->
                    BackupPreferencesDTO(
                        themeMode = p.optStringOrNull("themeMode"),
                        selectedTheme = p.optStringOrNull("selectedTheme"),
                        defaultLedgerView = p.optStringOrNull("defaultLedgerView"),
                        showLunarCalendar = p.optBooleanOrNull("showLunarCalendar"),
                        hapticsEnabled = p.optBooleanOrNull("hapticsEnabled"),
                        soundEnabled = p.optBooleanOrNull("soundEnabled"),
                        activeSceneId = p.optStringOrNull("activeSceneId"),
                        receiptPaperStyle = p.optStringOrNull("receiptPaperStyle"),
                        receiptPrivacyMode = p.optStringOrNull("receiptPrivacyMode"),
                        receiptPrintAnimationEnabled = p.optBooleanOrNull("receiptPrintAnimationEnabled"),
                        receiptTearEnabled = p.optBooleanOrNull("receiptTearEnabled"),
                        receiptExportBackground = p.optStringOrNull("receiptExportBackground")
                    )
                }
                val doc = BalanceBackupDocument(
                    format = format,
                    schemaVersion = schemaVer,
                    appVersion = root.optString("appVersion", "1.0.0"),
                    exportedAt = exportedAt,
                    currency = currency,
                    summary = null,
                    categories = categories,
                    scenes = scenes,
                    transactions = txInputs.map {
                        BackupTransactionDTO(it.id, it.dateKey, it.time, it.typeRaw, it.amount, it.categoryId, it.sceneId, it.remark, it.hasReimbursement, it.sourceId, it.isUserModified, it.createdAt, it.updatedAt)
                    },
                    preferences = prefs
                )
                val preview = planPreview(
                    formatLabel = "余白完整备份 (v$schemaVer)",
                    schemaVersion = schemaVer,
                    exportedAt = exportedAt,
                    categories = categories,
                    scenes = scenes,
                    txInputs = txInputs,
                    preferences = prefs,
                    allowFullRestore = true,
                    existingTransactions = existingTransactions,
                    existingCategories = existingCategories,
                    existingScenes = existingScenes
                )
                DetectedImportFormat.FullBackup(doc) to preview
            }
            "balance.transactions" -> {
                val txInputs = parseTransactionsArray(txArray, amountField = "amountCents")
                val preview = planPreview(
                    formatLabel = "余白通用账单 (v$schemaVer)",
                    schemaVersion = schemaVer,
                    exportedAt = exportedAt,
                    categories = categories,
                    scenes = scenes,
                    txInputs = txInputs,
                    preferences = null,
                    allowFullRestore = false,
                    existingTransactions = existingTransactions,
                    existingCategories = existingCategories,
                    existingScenes = existingScenes
                )
                DetectedImportFormat.UniversalTransactions(schemaVer, exportedAt) to preview
            }
            else -> throw BackupParseException("不支持的文件格式：$format")
        }
    }

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (has(key) && !isNull(key)) optString(key) else null

    private fun JSONObject.optBooleanOrNull(key: String): Boolean? =
        if (has(key) && !isNull(key)) optBoolean(key) else null

    private fun parseCategoriesArray(arr: JSONArray): List<BackupCategoryDTO> {
        val list = mutableListOf<BackupCategoryDTO>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            list.add(
                BackupCategoryDTO(
                    id = o.optString("id", ""),
                    name = o.optString("name", ""),
                    type = o.optString("type", ""),
                    icon = o.optString("icon", "other"),
                    sortOrder = o.optInt("sortOrder", 0),
                    archived = o.optBoolean("archived", false)
                )
            )
        }
        return list
    }

    private fun parseScenesArray(arr: JSONArray): List<BackupSceneDTO> {
        val list = mutableListOf<BackupSceneDTO>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            list.add(
                BackupSceneDTO(
                    id = o.optString("id", ""),
                    name = o.optString("name", ""),
                    sortOrder = o.optInt("sortOrder", 0),
                    archived = o.optBoolean("archived", false),
                    createdAt = o.optString("createdAt", "")
                )
            )
        }
        return list
    }

    private fun parseTransactionsArray(arr: JSONArray, amountField: String): List<TxInput> {
        val list = mutableListOf<TxInput>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            list.add(
                TxInput(
                    id = o.optString("id", ""),
                    dateKey = o.optString("dateKey", ""),
                    time = o.optString("time", "12:00:00"),
                    typeRaw = o.optString("type", ""),
                    amount = o.optLong(amountField, -1L),
                    categoryId = o.optString("categoryId", ""),
                    sceneId = o.optStringOrNull("sceneId"),
                    remark = o.optStringOrNull("remark"),
                    hasReimbursement = o.optBoolean("hasReimbursement", false),
                    sourceId = o.optStringOrNull("sourceId"),
                    isUserModified = o.optBoolean("isUserModified", false),
                    createdAt = o.optString("createdAt", ""),
                    updatedAt = o.optString("updatedAt", "")
                )
            )
        }
        return list
    }

    private fun planPreview(
        formatLabel: String,
        schemaVersion: Int,
        exportedAt: String,
        categories: List<BackupCategoryDTO>,
        scenes: List<BackupSceneDTO>,
        txInputs: List<TxInput>,
        preferences: BackupPreferencesDTO?,
        allowFullRestore: Boolean,
        existingTransactions: List<TransactionRecord>,
        existingCategories: List<CategoryRecord>,
        existingScenes: List<LedgerScene>
    ): BackupImportPreview {
        val errors = mutableListOf<ImportRowError>()
        var restoreBlockedReason: String? = if (allowFullRestore) null else "通用账单仅支持合并导入。"

        val seenCatIds = HashSet<String>()
        val parsedCats = mutableListOf<CategoryRecord>()
        categories.forEachIndexed { idx, c ->
            val type = TransactionType.entries.firstOrNull { it.rawValue == c.type }
            if (c.id.isBlank() || c.name.isBlank() || type == null) {
                errors.add(ImportRowError(idx + 1, c.id, "分类字段无效"))
                restoreBlockedReason = "备份中存在无效分类记录"
            } else {
                if (!seenCatIds.add(c.id)) restoreBlockedReason = "备份中存在重复分类 ID: ${c.id}"
                parsedCats.add(CategoryRecord(c.id, c.name, type, c.icon.ifEmpty { "other" }, c.sortOrder, c.archived))
            }
        }

        val seenSceneIds = HashSet<String>()
        val parsedScenes = mutableListOf<LedgerScene>()
        scenes.forEachIndexed { idx, s ->
            if (s.id.isBlank() || s.name.isBlank()) {
                errors.add(ImportRowError(idx + 1, s.id, "场景字段无效"))
                restoreBlockedReason = "备份中存在无效场景记录"
            } else {
                if (!seenSceneIds.add(s.id)) restoreBlockedReason = "备份中存在重复场景 ID: ${s.id}"
                val created = epochMillisFromIso(s.createdAt) ?: System.currentTimeMillis()
                parsedScenes.add(LedgerScene(s.id, s.name, s.sortOrder, s.archived, created))
            }
        }

        val backupCatIds = parsedCats.map { it.id }.toSet()
        val backupSceneIds = parsedScenes.map { it.id }.toSet()
        val seenTxIds = HashSet<String>()
        val parsedTxs = mutableListOf<TransactionRecord>()

        txInputs.forEachIndexed { idx, tx ->
            val trimmedId = tx.id.trim()
            val type = TransactionType.entries.firstOrNull { it.rawValue == tx.typeRaw }
            val epoch = reconstructEpochMillis(tx.dateKey, tx.time)
            when {
                trimmedId.isEmpty() -> {
                    errors.add(ImportRowError(idx + 1, null, "缺少账单 ID"))
                    restoreBlockedReason = "备份中存在缺少 ID 的账单"
                }
                !seenTxIds.add(trimmedId) -> {
                    errors.add(ImportRowError(idx + 1, trimmedId, "文件内存在重复账单 ID"))
                    restoreBlockedReason = "备份中存在重复账单 ID"
                }
                type == null -> {
                    errors.add(ImportRowError(idx + 1, trimmedId, "未知账单类型 ${tx.typeRaw}"))
                    restoreBlockedReason = "备份中存在未知账单类型"
                }
                tx.amount < 0L -> {
                    errors.add(ImportRowError(idx + 1, trimmedId, "账单金额不能为负数"))
                    restoreBlockedReason = "备份中存在非法金额"
                }
                epoch == null -> {
                    errors.add(ImportRowError(idx + 1, trimmedId, "非法日期或时间 ${tx.dateKey} ${tx.time}"))
                    restoreBlockedReason = "备份中存在非法日期"
                }
                else -> {
                    if (tx.categoryId !in backupCatIds) {
                        restoreBlockedReason = "备份中存在失效分类引用 (${tx.categoryId})"
                    }
                    if (!tx.sceneId.isNullOrEmpty() && tx.sceneId !in backupSceneIds) {
                        restoreBlockedReason = "备份中存在失效场景引用 (${tx.sceneId})"
                    }
                    val cMillis = epochMillisFromIso(tx.createdAt) ?: epoch
                    val uMillis = epochMillisFromIso(tx.updatedAt) ?: epoch
                    parsedTxs.add(
                        TransactionRecord(
                            id = trimmedId,
                            dateEpochMillis = epoch,
                            dateKey = tx.dateKey,
                            type = type,
                            amount = tx.amount,
                            categoryId = tx.categoryId,
                            sceneId = tx.sceneId?.takeIf { it.isNotEmpty() },
                            remark = tx.remark,
                            hasReimbursement = tx.hasReimbursement,
                            sourceId = tx.sourceId,
                            isUserModified = tx.isUserModified,
                            createdAtMillis = cMillis,
                            updatedAtMillis = uMillis
                        )
                    )
                }
            }
        }

        val localCatsById = existingCategories.associateBy { it.id }
        val catIdMap = mutableMapOf<String, String>()
        val catsToInsert = mutableListOf<CategoryRecord>()
        for (c in parsedCats) {
            if (localCatsById[c.id] != null) {
                catIdMap[c.id] = c.id
            } else {
                val sameNameLocal = existingCategories.firstOrNull { it.type == c.type && it.name == c.name }
                if (sameNameLocal != null) {
                    catIdMap[c.id] = sameNameLocal.id
                } else {
                    catIdMap[c.id] = c.id
                    catsToInsert.add(c)
                }
            }
        }

        val localScenesById = existingScenes.associateBy { it.id }
        val sceneIdMap = mutableMapOf<String, String>()
        val scenesToInsert = mutableListOf<LedgerScene>()
        var sceneAmbiguityCount = 0
        for (s in parsedScenes) {
            val localById = localScenesById[s.id]
            if (localById != null) {
                sceneIdMap[s.id] = s.id
                if (localById.name != s.name) sceneAmbiguityCount++
            } else {
                val sameNameLocal = existingScenes.firstOrNull { it.name == s.name }
                if (sameNameLocal != null) {
                    sceneIdMap[s.id] = sameNameLocal.id
                    sceneAmbiguityCount++
                } else {
                    sceneIdMap[s.id] = s.id
                    scenesToInsert.add(s)
                }
            }
        }

        val localTxsById = existingTransactions.associateBy { it.id }
        val txsToInsert = mutableListOf<TransactionRecord>()
        var duplicateCount = 0
        var conflictCount = 0
        for (tx in parsedTxs) {
            val mappedCatId = catIdMap[tx.categoryId] ?: DefaultCategories.fallbackCategoryId(tx.type)
            val mappedSceneId = tx.sceneId?.let { sceneIdMap[it] }
            val remapped = tx.copy(categoryId = mappedCatId, sceneId = mappedSceneId)
            val localTx = localTxsById[tx.id]
            if (localTx != null) {
                val sameContent = localTx.dateKey == remapped.dateKey &&
                    localTx.type == remapped.type &&
                    localTx.amount == remapped.amount &&
                    localTx.categoryId == remapped.categoryId &&
                    localTx.sceneId == remapped.sceneId &&
                    (localTx.remark ?: "") == (remapped.remark ?: "")
                if (sameContent) duplicateCount++ else conflictCount++
            } else {
                txsToInsert.add(remapped)
            }
        }

        val dates = parsedTxs.map { it.dateKey }.sorted()
        val rangeText = if (dates.isEmpty()) "无账单记录" else "${dates.first()} — ${dates.last()}"

        return BackupImportPreview(
            formatLabel = formatLabel,
            schemaVersion = schemaVersion,
            exportedAt = exportedAt,
            dateRangeText = rangeText,
            totalRecordCount = txInputs.size,
            newTransactionCount = txsToInsert.size,
            duplicateCount = duplicateCount,
            conflictCount = conflictCount,
            errorCount = errors.size,
            newCategoryCount = catsToInsert.size,
            newSceneCount = scenesToInsert.size,
            archivedCategoryCount = parsedCats.count { it.archived },
            archivedSceneCount = parsedScenes.count { it.archived },
            sceneAmbiguityCount = sceneAmbiguityCount,
            errors = errors,
            canFullRestore = allowFullRestore && restoreBlockedReason == null,
            fullRestoreBlockedReason = restoreBlockedReason,
            categoriesToInsert = catsToInsert,
            scenesToInsert = scenesToInsert,
            transactionsToInsert = txsToInsert,
            fullRestoreCategories = parsedCats,
            fullRestoreScenes = parsedScenes,
            fullRestoreTransactions = parsedTxs,
            preferences = preferences
        )
    }
}
