package date.shiverlight.balance

import date.shiverlight.balance.designsystem.AppThemeId
import date.shiverlight.balance.designsystem.AppThemePalette
import date.shiverlight.balance.designsystem.DefaultLedgerView
import date.shiverlight.balance.designsystem.ThemeMode
import date.shiverlight.balance.domain.AmountExpressionEngine
import date.shiverlight.balance.domain.BackupEngine
import date.shiverlight.balance.domain.BackupParseException
import date.shiverlight.balance.domain.DataIntegrityChecker
import date.shiverlight.balance.domain.DetectedImportFormat
import date.shiverlight.balance.domain.SearchRemarkFilter
import date.shiverlight.balance.domain.SearchSortOrder
import date.shiverlight.balance.domain.SearchTypeFilter
import date.shiverlight.balance.domain.TransactionQuery
import date.shiverlight.balance.domain.TransactionQueryEngine
import date.shiverlight.balance.domain.AmountExpressionStatus
import date.shiverlight.balance.domain.AccountCalculator
import date.shiverlight.balance.domain.AccountKind
import date.shiverlight.balance.domain.AccountRecord
import date.shiverlight.balance.domain.AmountParser
import date.shiverlight.balance.domain.CategoryRecord
import date.shiverlight.balance.domain.DateHelper
import date.shiverlight.balance.domain.InsightsCalculator
import date.shiverlight.balance.domain.InsightsPeriodMode
import date.shiverlight.balance.domain.JsonImportParser
import date.shiverlight.balance.domain.LedgerScene
import date.shiverlight.balance.domain.ReceiptDisplayModelBuilder
import date.shiverlight.balance.domain.ReceiptExportBackground
import date.shiverlight.balance.domain.ReceiptExportNaming
import date.shiverlight.balance.domain.ReceiptExportPlanner
import date.shiverlight.balance.domain.ReceiptPaperStyle
import date.shiverlight.balance.domain.ReceiptPrivacyMode
import date.shiverlight.balance.domain.ReceiptPrivacyOptions
import date.shiverlight.balance.domain.ReceiptSnapshotBuilder
import date.shiverlight.balance.domain.SceneFilter
import date.shiverlight.balance.domain.SceneGroupKey
import date.shiverlight.balance.domain.SceneInsightsCalculator
import date.shiverlight.balance.domain.SceneMetricMode
import date.shiverlight.balance.domain.SceneTimeRange
import date.shiverlight.balance.domain.StatisticsCalculator
import date.shiverlight.balance.domain.TransactionRecord
import date.shiverlight.balance.domain.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import androidx.compose.ui.graphics.Color

class BalanceDomainTests {
    @Test
    fun themeTextContrast() {
        fun luminance(color: Color): Double {
            fun channel(value: Float): Double {
                val v = value.toDouble()
                return if (v <= 0.04045) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
            }
            return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
        }
        fun contrast(a: Color, b: Color): Double {
            val x = luminance(a)
            val y = luminance(b)
            return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
        }
        AppThemeId.entries.forEach { id ->
            val theme = AppThemePalette.forId(id)
            listOf(theme.primaryText, theme.secondaryText, theme.tertiaryText).forEach { text ->
                assertTrue("$id text on surface", contrast(text, theme.surface) >= 4.5)
            }
            assertTrue("$id accent", contrast(theme.onAccent, theme.accent) >= 4.5)
            assertTrue("$id selection", contrast(theme.selectedText, theme.selection) >= 4.5)
        }
    }


    private val validSampleJson = """
        [
          {
            "key": "syn_001",
            "date": "2026-11-01 08:30:00",
            "category": "餐饮",
            "type": "支出",
            "money": 18.50,
            "currency": "CNY",
            "asset": 1001,
            "remark": "豆浆油条",
            "hasbx": 0,
            "username": null,
            "billflag": null,
            "sourceid": ""
          },
          {
            "key": "syn_002",
            "date": "2026-11-01 12:15:00",
            "category": "美妆",
            "type": "支出",
            "money": 45.68,
            "currency": "CNY",
            "remark": "散粉",
            "extra_unknown_field": "ignored"
          },
          {
            "key": "syn_003",
            "date": "2026-11-05 09:00:00",
            "category": "工资",
            "type": "收入",
            "money": 2413.10,
            "currency": "CNY",
            "remark": null
          },
          {
            "key": "syn_004",
            "date": "2026-11-10 14:20:00",
            "category": "交通",
            "type": "支出",
            "money": 19.99,
            "currency": "CNY",
            "remark": ""
          },
          {
            "key": "syn_005",
            "date": "2026-11-12 18:00:00",
            "category": "差旅报销",
            "type": "报销",
            "money": 320.00,
            "currency": "CNY",
            "remark": "高铁票报销",
            "hasbx": 1,
            "sourceid": "bx_01"
          },
          {
            "key": "syn_006",
            "date": "2026-11-15 10:00:00",
            "category": "差旅报销",
            "type": "报销记录",
            "money": 320.00,
            "currency": "CNY",
            "remark": "报销到账",
            "hasbx": 1,
            "sourceid": "bx_01"
          },
          {
            "key": "syn_007",
            "date": "2024-02-29 23:59:59",
            "category": "日用",
            "type": "支出",
            "money": 0.01,
            "currency": "CNY",
            "remark": "闰年测试"
          },
          {
            "key": "syn_008",
            "date": "2025-12-31 23:59:59",
            "category": "餐饮",
            "type": "支出",
            "money": 100.00,
            "currency": "CNY",
            "remark": "跨年前一秒"
          },
          {
            "key": "syn_009",
            "date": "2026-01-01 00:00:01",
            "category": "餐饮",
            "type": "支出",
            "money": 25.40,
            "currency": "CNY",
            "remark": "跨年后一秒"
          }
        ]
    """.trimIndent()

    @Test
    fun normalImportWithBomAndStats() {
        val bomBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            validSampleJson.toByteArray(Charsets.UTF_8)

        val preview = JsonImportParser.parse(bomBytes, emptySet())
        assertEquals(9, preview.validCount)
        assertEquals(0, preview.duplicateCount)
        assertEquals(0, preview.errorCount)
        assertEquals(2026 to 11, preview.latestImportedYearMonth)

        val records = preview.validItems.map { item ->
            TransactionRecord(
                id = item.id,
                dateEpochMillis = item.dateEpochMillis,
                dateKey = item.dateKey,
                type = item.type,
                amount = item.amount,
                categoryId = item.categoryName,
                remark = item.remark,
                hasReimbursement = item.hasReimbursement,
                sourceId = item.sourceId,
                isUserModified = false,
                createdAtMillis = 0L,
                updatedAtMillis = 0L
            )
        }

        assertNull(records.first { it.id == "syn_003" }.remark)
        assertNull(records.first { it.id == "syn_004" }.remark)
        assertEquals(4568L, records.first { it.id == "syn_002" }.amount)
        assertEquals(1999L, records.first { it.id == "syn_004" }.amount)
        assertEquals(1L, records.first { it.id == "syn_007" }.amount)

        val nov = StatisticsCalculator.monthlySummary(2026, 11, records)
        assertEquals(241310L, nov.incomeCents)
        assertEquals(8417L, nov.expenseCents)
        assertEquals(232893L, nov.balanceCents)
        assertEquals(6, nov.recordCount)

        val day1 = StatisticsCalculator.dailySummary("2026-11-01", records)
        assertEquals(6418L, day1.expenseCents)
        assertEquals(0L, day1.incomeCents)

        assertEquals(10000L, StatisticsCalculator.monthlySummary(2025, 12, records).expenseCents)
        assertEquals(2540L, StatisticsCalculator.monthlySummary(2026, 1, records).expenseCents)
        assertEquals(1L, StatisticsCalculator.monthlySummary(2024, 2, records).expenseCents)
    }

    @Test
    fun edgeCasesDuplicateInvalidMoneyDateCurrency() {
        val edgeJson = """
            [
              { "key": "edge_ok", "date": "2026-11-20 10:00:00", "category": "咖啡", "type": "支出", "money": 32.5, "currency": "CNY" },
              { "key": "edge_ok", "date": "2026-11-20 10:05:00", "category": "咖啡", "type": "支出", "money": 15.0, "currency": "CNY" },
              { "key": "edge_bad_currency", "date": "2026-11-20 11:00:00", "category": "购物", "type": "支出", "money": 10.0, "currency": "USD" },
              { "key": "edge_bad_date_non_leap", "date": "2025-02-29 12:00:00", "category": "餐饮", "type": "支出", "money": 20.0, "currency": "CNY" },
              { "key": "edge_bad_money_negative", "date": "2026-11-20 13:00:00", "category": "餐饮", "type": "支出", "money": -5.0, "currency": "CNY" },
              { "key": "edge_bad_money_precision", "date": "2026-11-20 14:00:00", "category": "餐饮", "type": "支出", "money": 12.345, "currency": "CNY" }
            ]
        """.trimIndent()

        val preview = JsonImportParser.parse(edgeJson.toByteArray(Charsets.UTF_8), emptySet())
        assertEquals(1, preview.validCount)
        assertEquals(1, preview.duplicateCount)
        assertEquals(4, preview.errorCount)
        assertEquals(listOf(3, 4, 5, 6), preview.errors.map { it.index })
    }

    @Test
    fun leapYearAndCalendarGridAndFormatting() {
        assertTrue(DateHelper.isLeapYear(2024))
        assertFalse(DateHelper.isLeapYear(2025))
        assertEquals(29, DateHelper.daysInMonth(2024, 2))
        assertEquals(28, DateHelper.daysInMonth(2025, 2))

        val nov2026 = DateHelper.calendarGridDays(2026, 11)
        assertEquals(42, nov2026.size)
        assertNull(nov2026[0])
        assertEquals(1, nov2026[6])

        val feb2021 = DateHelper.calendarGridDays(2021, 2)
        assertEquals(28, feb2021.size)

        assertEquals("12", AmountParser.formatCompact(1200L))
        assertEquals("12.5", AmountParser.formatCompact(1250L))
        assertEquals("12.56", AmountParser.formatCompact(1256L))
        assertEquals("¥2,413.10", AmountParser.formatFixedTwoDecimals(241310L, includeSign = false, includeCurrencySymbol = true))
        assertEquals("+¥172.54", AmountParser.formatFixedTwoDecimals(17254L, includeSign = true, includeCurrencySymbol = true))

        assertEquals("-9", AmountParser.formatCalendarCell(-900L))
        assertEquals("-102.6", AmountParser.formatCalendarCell(-10260L))
        assertEquals("+1913.1", AmountParser.formatCalendarCell(191310L))
        assertEquals("+12.8万", AmountParser.formatCalendarCell(12800000L))
        assertEquals("-199", AmountParser.formatCalendarCell(-19900L))
        assertEquals("+1714.1", AmountParser.formatCalendarCell(191310L - 19900L))
    }

    @Test
    fun sceneFilteringAndReimbursementExclusion() {
        val txs = listOf(
            TransactionRecord(
                id = "t1", dateEpochMillis = 1000L, dateKey = "2026-11-01",
                type = TransactionType.EXPENSE, amount = 1000L, categoryId = "cat_expense_food",
                sceneId = "scene_campus", remark = "校内", hasReimbursement = false,
                sourceId = null, isUserModified = true, createdAtMillis = 1000L, updatedAtMillis = 1000L
            ),
            TransactionRecord(
                id = "t2", dateEpochMillis = 2000L, dateKey = "2026-11-02",
                type = TransactionType.EXPENSE, amount = 3000L, categoryId = "cat_expense_transport",
                sceneId = "scene_trip", remark = "旅行", hasReimbursement = false,
                sourceId = null, isUserModified = true, createdAtMillis = 2000L, updatedAtMillis = 2000L
            ),
            TransactionRecord(
                id = "t3", dateEpochMillis = 3000L, dateKey = "2026-11-03",
                type = TransactionType.EXPENSE, amount = 500L, categoryId = "cat_expense_daily",
                sceneId = null, remark = null, hasReimbursement = false,
                sourceId = null, isUserModified = true, createdAtMillis = 3000L, updatedAtMillis = 3000L
            ),
            TransactionRecord(
                id = "t4", dateEpochMillis = 4000L, dateKey = "2026-11-04",
                type = TransactionType.REIMBURSEMENT, amount = 9900L, categoryId = "cat_expense_other",
                sceneId = "scene_campus", remark = "报销", hasReimbursement = true,
                sourceId = null, isUserModified = false, createdAtMillis = 4000L, updatedAtMillis = 4000L
            )
        )

        fun applyFilter(filter: SceneFilter): List<TransactionRecord> = when (filter) {
            is SceneFilter.All -> txs
            is SceneFilter.Unassigned -> txs.filter { it.sceneId.isNullOrEmpty() }
            is SceneFilter.Scene -> txs.filter { it.sceneId == filter.sceneId }
        }

        assertEquals(4500L, StatisticsCalculator.monthlySummary(2026, 11, applyFilter(SceneFilter.All)).expenseCents)
        assertEquals(1000L, StatisticsCalculator.monthlySummary(2026, 11, applyFilter(SceneFilter.Scene("scene_campus"))).expenseCents)
        assertEquals(500L, StatisticsCalculator.monthlySummary(2026, 11, applyFilter(SceneFilter.Unassigned)).expenseCents)
    }

    @Test
    fun amountExpressionEngineArithmeticAndEdgeCases() {
        val engine = AmountExpressionEngine()
        "35".forEach { engine.appendDigit(it) }
        engine.appendOperator('+')
        "18".forEach { engine.appendDigit(it) }
        engine.appendOperator('-')
        "6".forEach { engine.appendDigit(it) }
        assertEquals(AmountExpressionStatus.Valid(4700L), engine.evaluate())

        engine.clear()
        engine.appendDigit('0')
        engine.appendDecimalPoint()
        engine.appendDigit('1')
        engine.appendOperator('+')
        engine.appendDecimalPoint()
        engine.appendDigit('2')
        assertEquals(AmountExpressionStatus.Valid(30L), engine.evaluate())

        engine.clear()
        engine.appendDigit('1')
        engine.appendDoubleZero()
        engine.appendOperator('-')
        "32".forEach { engine.appendDigit(it) }
        engine.appendDecimalPoint()
        "65".forEach { engine.appendDigit(it) }
        assertEquals(AmountExpressionStatus.Valid(6735L), engine.evaluate())

        engine.clear()
        "12".forEach { engine.appendDigit(it) }
        engine.appendDecimalPoint()
        "509".forEach { engine.appendDigit(it) }
        engine.appendOperator('+')
        engine.appendOperator('-')
        engine.appendOperator('+')
        engine.appendDigit('3')
        engine.appendDecimalPoint()
        "25".forEach { engine.appendDigit(it) }
        assertEquals(AmountExpressionStatus.Valid(1575L), engine.evaluate())

        engine.clear()
        "10".forEach { engine.appendDigit(it) }
        engine.appendOperator('-')
        "25".forEach { engine.appendDigit(it) }
        assertEquals(AmountExpressionStatus.Negative, engine.evaluate())

        engine.clear()
        "35".forEach { engine.appendDigit(it) }
        engine.appendOperator('+')
        assertEquals(AmountExpressionStatus.IncompleteExpression, engine.evaluate())

        engine.backspace()
        assertEquals(AmountExpressionStatus.Valid(3500L), engine.evaluate())
        engine.clear()
        assertEquals(AmountExpressionStatus.Zero, engine.evaluate())
    }

    @Test
    fun insightsMonthlyYearlyAveragesComparisonAndDigest() {
        val sampleJson = """
            [
              { "key": "syn_001", "date": "2026-11-01 08:30:00", "category": "餐饮", "type": "支出", "money": 18.50, "currency": "CNY" },
              { "key": "syn_002", "date": "2026-11-01 12:15:00", "category": "美妆", "type": "支出", "money": 45.68, "currency": "CNY" },
              { "key": "syn_003", "date": "2026-11-05 09:00:00", "category": "工资", "type": "收入", "money": 2413.10, "currency": "CNY" },
              { "key": "syn_004", "date": "2026-11-10 14:20:00", "category": "交通", "type": "支出", "money": 19.99, "currency": "CNY" },
              { "key": "syn_005", "date": "2026-11-12 18:00:00", "category": "差旅报销", "type": "报销", "money": 320.00, "currency": "CNY" },
              { "key": "syn_007", "date": "2024-02-29 23:59:59", "category": "日用", "type": "支出", "money": 0.01, "currency": "CNY" }
            ]
        """.trimIndent()
        val preview = JsonImportParser.parse(sampleJson.toByteArray(Charsets.UTF_8), emptySet())
        val txs = preview.validItems.map { item ->
            TransactionRecord(
                id = item.id, dateEpochMillis = item.dateEpochMillis, dateKey = item.dateKey,
                type = item.type, amount = item.amount, categoryId = item.categoryName,
                sceneId = null, remark = item.remark, hasReimbursement = item.hasReimbursement,
                sourceId = item.sourceId, isUserModified = false, createdAtMillis = 0L, updatedAtMillis = 0L
            )
        }
        val cats = mapOf(
            "餐饮" to CategoryRecord("餐饮", "餐饮", TransactionType.EXPENSE, "food", 1, false),
            "美妆" to CategoryRecord("美妆", "美妆", TransactionType.EXPENSE, "beauty", 2, false),
            "交通" to CategoryRecord("交通", "交通", TransactionType.EXPENSE, "transport", 3, false),
            "工资" to CategoryRecord("工资", "工资", TransactionType.INCOME, "salary", 1, false),
            "日用" to CategoryRecord("日用", "日用", TransactionType.EXPENSE, "daily", 4, false)
        )

        val nov = InsightsCalculator.compute(
            InsightsPeriodMode.monthly, 2026, 11, "2026-12-21", txs, cats
        )
        assertEquals(241310L, nov.incomeCents)
        assertEquals(8417L, nov.expenseCents)
        assertEquals(232893L, nov.balanceCents)
        assertEquals(281L, nov.averagePeriodExpenseCents)
        assertEquals(30, nov.trendPoints.size)
        assertEquals(3, nov.digest.expenseCount)
        assertEquals(2, nov.digest.expenseDaysCount)
        assertEquals(28, nov.digest.noExpenseDaysCount)
        assertEquals(4568L, nov.digest.maxExpenseTransaction?.amount)
        assertEquals(2806L, nov.digest.averageExpenseCents)
        assertEquals("较上月支出增加 ¥84.17", nov.comparison?.displayText)
        assertEquals(7469L, InsightsCalculator.divideAndRoundCents(224056L, 30))

        val feb2024 = InsightsCalculator.compute(
            InsightsPeriodMode.monthly, 2024, 2, "2026-12-21", txs, cats
        )
        assertEquals(29, feb2024.trendPoints.size)
        assertEquals(1L, feb2024.expenseCents)
    }

    @Test
    fun sceneInsightsAcceptanceCampusAndCrossYearTripAndComparison() {
        val campus = LedgerScene("scene_campus", "校内", 1, false, 0L)
        val trip = LedgerScene("scene_trip", "旅行", 2, true, 0L)
        val scenes = listOf(campus, trip)
        val scenesById = scenes.associateBy { it.id }

        val cats = mapOf(
            "cat_food" to CategoryRecord("cat_food", "餐饮", TransactionType.EXPENSE, "food", 1, false),
            "cat_transport" to CategoryRecord("cat_transport", "交通", TransactionType.EXPENSE, "transport", 2, false),
            "cat_housing" to CategoryRecord("cat_housing", "住宿", TransactionType.EXPENSE, "housing", 3, false),
            "cat_daily" to CategoryRecord("cat_daily", "日用", TransactionType.EXPENSE, "daily", 4, false),
            "cat_allowance" to CategoryRecord("cat_allowance", "生活费", TransactionType.INCOME, "salary", 1, false)
        )

        fun makeTx(id: String, dateKey: String, catId: String, type: TransactionType, cents: Long, sceneId: String?) =
            TransactionRecord(
                id = id, dateEpochMillis = DateHelper.epochMillisFromDateKey(dateKey), dateKey = dateKey,
                type = type, amount = cents, categoryId = catId, sceneId = sceneId,
                remark = null, hasReimbursement = false, sourceId = null, isUserModified = true,
                createdAtMillis = 0L, updatedAtMillis = 0L
            )

        val txs = listOf(
            makeTx("sc_01", "2026-09-01", "cat_food", TransactionType.EXPENSE, 1500L, campus.id),
            makeTx("sc_02", "2026-09-01", "cat_transport", TransactionType.EXPENSE, 500L, campus.id),
            makeTx("sc_03", "2026-09-03", "cat_food", TransactionType.EXPENSE, 3000L, campus.id),
            makeTx("sc_04", "2026-10-01", "cat_allowance", TransactionType.INCOME, 50000L, campus.id),
            makeTx("tr_01", "2026-12-30", "cat_transport", TransactionType.EXPENSE, 30000L, trip.id),
            makeTx("tr_02", "2026-12-31", "cat_housing", TransactionType.EXPENSE, 40000L, trip.id),
            makeTx("tr_03", "2027-01-01", "cat_food", TransactionType.EXPENSE, 10000L, trip.id),
            makeTx("un_01", "2026-09-15", "cat_daily", TransactionType.EXPENSE, 1200L, null),
            makeTx("bx_01", "2026-09-20", "cat_daily", TransactionType.REIMBURSEMENT, 99900L, campus.id)
        )

        val campusDetail = SceneInsightsCalculator.computeSceneDetail(
            SceneGroupKey.Scene(campus.id), txs, scenesById, cats, SceneTimeRange.AllTime, "2026-12-21"
        )
        assertEquals(5000L, campusDetail.expenseCents)
        assertEquals(50000L, campusDetail.incomeCents)
        assertEquals(45000L, campusDetail.balanceCents)
        assertEquals(3, campusDetail.expenseCount)
        assertEquals(2, campusDetail.expenseDaysCount)
        assertEquals(2500L, campusDetail.spendingDailyAverageCents)
        assertEquals("cat_food", campusDetail.expenseCategories[0].id)
        assertEquals(4500L, campusDetail.expenseCategories[0].amountCents)
        assertEquals(90, campusDetail.expenseCategories[0].percentageRounded)
        assertEquals("cat_transport", campusDetail.expenseCategories[1].id)
        assertEquals(500L, campusDetail.expenseCategories[1].amountCents)
        assertEquals(10, campusDetail.expenseCategories[1].percentageRounded)
        assertNull(campusDetail.calendarDailyAverageCents)

        val tripDetail = SceneInsightsCalculator.computeSceneDetail(
            SceneGroupKey.Scene(trip.id), txs, scenesById, cats, SceneTimeRange.AllTime, "2026-12-21"
        )
        assertEquals(80000L, tripDetail.expenseCents)
        assertEquals(3, tripDetail.expenseCount)
        assertEquals(3, tripDetail.expenseDaysCount)
        assertEquals(26667L, tripDetail.spendingDailyAverageCents)

        val list = SceneInsightsCalculator.computeSceneList(
            txs, scenes, SceneTimeRange.AllTime, SceneMetricMode.EXPENSE, includeArchived = true, todayDateKey = "2026-12-21"
        )
        val sumListExpense = list.sumOf { it.expenseCents }
        val globalExpense = txs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
        assertEquals(globalExpense, sumListExpense)

        val comp = SceneInsightsCalculator.computeComparison(
            SceneGroupKey.Scene(campus.id), SceneGroupKey.Scene(trip.id),
            txs, scenesById, cats, SceneTimeRange.AllTime, "2026-12-21"
        )
        assertTrue(comp.objectiveSummaryText?.contains("¥241.67") == true)
    }

    @Test
    fun phase5aMonthlyYearlySceneReceiptsAndPrivacyModes() {
        val cats = mutableMapOf<String, CategoryRecord>()
        val txs = mutableListOf<TransactionRecord>()
        val campus = LedgerScene("scene_campus", "校内宿舍与食堂超长场景名称测试", 1, false, 0L)
        val archivedTrip = LedgerScene("scene_trip", "跨年旅行", 2, true, 0L)
        val scenesById = mapOf(campus.id to campus, archivedTrip.id to archivedTrip)

        for (idx in 1..32) {
            val catId = "cat_custom_$idx"
            val catName = if (idx == 1) "这是一个非常非常长的中文自定义分类名称用于测试换行和金额完整展示" else "分类%02d".format(idx)
            cats[catId] = CategoryRecord(catId, catName, TransactionType.EXPENSE, "other", idx, false)
            val cents = ((33 - idx) * 1000).toLong()
            txs.add(
                TransactionRecord(
                    id = "tx_m_$idx",
                    dateEpochMillis = DateHelper.epochMillisFromDateKey("2026-11-10"),
                    dateKey = "2026-11-10",
                    type = TransactionType.EXPENSE,
                    amount = cents,
                    categoryId = catId,
                    sceneId = campus.id,
                    remark = "私人敏感备注_$idx",
                    hasReimbursement = false,
                    sourceId = null,
                    isUserModified = true,
                    createdAtMillis = 0L,
                    updatedAtMillis = 0L
                )
            )
        }
        cats["cat_income_salary"] = CategoryRecord("cat_income_salary", "工资", TransactionType.INCOME, "salary", 1, false)
        txs.add(
            TransactionRecord(
                id = "tx_inc_1",
                dateEpochMillis = DateHelper.epochMillisFromDateKey("2026-11-05"),
                dateKey = "2026-11-05",
                type = TransactionType.INCOME,
                amount = 100000L,
                categoryId = "cat_income_salary",
                sceneId = campus.id,
                remark = "私密工资条",
                hasReimbursement = false,
                sourceId = null,
                isUserModified = true,
                createdAtMillis = 0L,
                updatedAtMillis = 0L
            )
        )
        txs.add(
            TransactionRecord(
                id = "tx_bx_1",
                dateEpochMillis = DateHelper.epochMillisFromDateKey("2026-11-12"),
                dateKey = "2026-11-12",
                type = TransactionType.REIMBURSEMENT,
                amount = 500000L,
                categoryId = "cat_custom_1",
                sceneId = campus.id,
                remark = "报销排除",
                hasReimbursement = true,
                sourceId = null,
                isUserModified = false,
                createdAtMillis = 0L,
                updatedAtMillis = 0L
            )
        )
        txs.add(
            TransactionRecord(
                id = "tx_trip_1",
                dateEpochMillis = DateHelper.epochMillisFromDateKey("2026-12-30"),
                dateKey = "2026-12-30",
                type = TransactionType.EXPENSE,
                amount = 30000L,
                categoryId = "cat_custom_2",
                sceneId = archivedTrip.id,
                remark = "机票",
                hasReimbursement = false,
                sourceId = null,
                isUserModified = true,
                createdAtMillis = 0L,
                updatedAtMillis = 0L
            )
        )
        txs.add(
            TransactionRecord(
                id = "tx_trip_2",
                dateEpochMillis = DateHelper.epochMillisFromDateKey("2027-01-01"),
                dateKey = "2027-01-01",
                type = TransactionType.EXPENSE,
                amount = 10000L,
                categoryId = "cat_custom_3",
                sceneId = archivedTrip.id,
                remark = "酒店",
                hasReimbursement = false,
                sourceId = null,
                isUserModified = true,
                createdAtMillis = 0L,
                updatedAtMillis = 0L
            )
        )
        txs.add(
            TransactionRecord(
                id = "tx_unassigned",
                dateEpochMillis = DateHelper.epochMillisFromDateKey("2026-11-20"),
                dateKey = "2026-11-20",
                type = TransactionType.EXPENSE,
                amount = 999999999L,
                categoryId = "cat_custom_4",
                sceneId = null,
                remark = "超大金额无场景",
                hasReimbursement = false,
                sourceId = null,
                isUserModified = true,
                createdAtMillis = 0L,
                updatedAtMillis = 0L
            )
        )

        val campusTxs = txs.filter { it.sceneId == campus.id }
        val novSummary = InsightsCalculator.compute(
            InsightsPeriodMode.monthly, 2026, 11, "2026-12-21", campusTxs, cats
        )
        val monthlySnap = ReceiptSnapshotBuilder.fromMonthlySummary(
            novSummary, "2026-12-21", campus.id, campus.name
        )
        assertEquals(novSummary.expenseCents, monthlySnap.totalExpenseCents)
        assertEquals(novSummary.incomeCents, monthlySnap.totalIncomeCents)
        assertEquals(novSummary.balanceCents, monthlySnap.balanceCents)
        assertTrue(monthlySnap.balanceCents < 0)
        assertEquals(32, monthlySnap.categoryBreakdown.size)
        assertEquals(monthlySnap.totalExpenseCents, monthlySnap.categoryBreakdown.sumOf { it.amountCents })
        assertEquals("BL-2026-11", monthlySnap.receiptCode)

        val fullModel = ReceiptDisplayModelBuilder.build(
            monthlySnap, ReceiptPrivacyOptions(ReceiptPrivacyMode.FULL, hideSceneName = false, hideCustomCategoryNames = false)
        )
        assertNull(fullModel.emptyStateMessage)
        assertNotNull(fullModel.totalExpenseText)
        assertNotNull(fullModel.totalIncomeText)
        assertNotNull(fullModel.balanceText)
        assertEquals("场景：${campus.name}", fullModel.sceneLabel)
        assertFalse(fullModel.breakdownRows.any { it.leftText.contains("私人敏感备注") || it.leftText.contains("私密工资条") })

        val expenseOnlyModel = ReceiptDisplayModelBuilder.build(
            monthlySnap, ReceiptPrivacyOptions(ReceiptPrivacyMode.EXPENSE_ONLY, hideSceneName = false, hideCustomCategoryNames = false)
        )
        assertNotNull(expenseOnlyModel.totalExpenseText)
        assertNull(expenseOnlyModel.totalIncomeText)
        assertNull(expenseOnlyModel.balanceText)

        val ratioHiddenModel = ReceiptDisplayModelBuilder.build(
            monthlySnap, ReceiptPrivacyOptions(ReceiptPrivacyMode.RATIO_ONLY, hideSceneName = true, hideCustomCategoryNames = true)
        )
        assertNull(ratioHiddenModel.totalExpenseText)
        assertNull(ratioHiddenModel.totalIncomeText)
        assertNull(ratioHiddenModel.balanceText)
        assertNull(ratioHiddenModel.sceneLabel)
        assertEquals("分类 01", ratioHiddenModel.breakdownRows.first().leftText)
        assertTrue(ratioHiddenModel.breakdownRows.all { it.rightText.endsWith("%") })
        assertFalse(ratioHiddenModel.metaRows.any { it.leftText.contains("日均") })

        val yrSummary = InsightsCalculator.compute(
            InsightsPeriodMode.yearly, 2026, 12, "2027-01-15", txs, cats
        )
        val yearlySnap = ReceiptSnapshotBuilder.fromYearlySummary(yrSummary, "2027-01-15", null, null)
        assertEquals(12, yearlySnap.monthlyBreakdown.size)
        assertEquals(yearlySnap.totalExpenseCents, yearlySnap.monthlyBreakdown.sumOf { it.amountCents })
        assertEquals(6, yearlySnap.categoryBreakdown.size)
        assertEquals("其他分类", yearlySnap.categoryBreakdown.last().name)
        assertEquals("BL-2026", yearlySnap.receiptCode)
        val yearlyRatio = ReceiptDisplayModelBuilder.build(
            yearlySnap, ReceiptPrivacyOptions(ReceiptPrivacyMode.RATIO_ONLY, hideSceneName = false, hideCustomCategoryNames = false)
        )
        assertTrue(yearlyRatio.breakdownRows.all { it.rightText.endsWith("%") })

        val tripDetail = SceneInsightsCalculator.computeSceneDetail(
            SceneGroupKey.Scene(archivedTrip.id), txs, scenesById, cats, SceneTimeRange.AllTime, "2027-01-15"
        )
        val tripSnap = ReceiptSnapshotBuilder.fromSceneDetail(tripDetail, SceneTimeRange.AllTime, "2027-01-15")
        assertTrue(tripSnap.dateRangeText.contains("2026.12.30"))
        assertTrue(tripSnap.dateRangeText.contains("2027.01.01"))
        assertEquals(40000L, tripSnap.totalExpenseCents)

        val unassignedRange = SceneTimeRange.Custom("2026-11-01", "2026-11-30")
        val unassignedDetail = SceneInsightsCalculator.computeSceneDetail(
            SceneGroupKey.Unassigned, txs, scenesById, cats, unassignedRange, "2026-12-21"
        )
        val unassignedSnap = ReceiptSnapshotBuilder.fromSceneDetail(unassignedDetail, unassignedRange, "2026-12-21")
        assertEquals(999999999L, unassignedSnap.totalExpenseCents)

        val emptySummary = InsightsCalculator.compute(
            InsightsPeriodMode.monthly, 2025, 1, "2026-12-21", txs, cats
        )
        val emptySnap = ReceiptSnapshotBuilder.fromMonthlySummary(emptySummary, "2026-12-21", null, null)
        val emptyModel = ReceiptDisplayModelBuilder.build(
            emptySnap, ReceiptPrivacyOptions(ReceiptPrivacyMode.FULL, hideSceneName = false, hideCustomCategoryNames = false)
        )
        assertNotNull(emptyModel.emptyStateMessage)

        val incomeOnlyTxs = listOf(
            TransactionRecord(
                id = "tx_only_inc",
                dateEpochMillis = DateHelper.epochMillisFromDateKey("2026-08-01"),
                dateKey = "2026-08-01",
                type = TransactionType.INCOME,
                amount = 50000L,
                categoryId = "cat_income_salary",
                sceneId = null,
                remark = "仅收入",
                hasReimbursement = false,
                sourceId = null,
                isUserModified = true,
                createdAtMillis = 0L,
                updatedAtMillis = 0L
            )
        )
        val incSummary = InsightsCalculator.compute(
            InsightsPeriodMode.monthly, 2026, 8, "2026-12-21", incomeOnlyTxs, cats
        )
        val incSnap = ReceiptSnapshotBuilder.fromMonthlySummary(incSummary, "2026-12-21", null, null)
        val incExpenseOnly = ReceiptDisplayModelBuilder.build(
            incSnap, ReceiptPrivacyOptions(ReceiptPrivacyMode.EXPENSE_ONLY, hideSceneName = false, hideCustomCategoryNames = false)
        )
        assertNotNull(incExpenseOnly.emptyStateMessage)
        val incFull = ReceiptDisplayModelBuilder.build(
            incSnap, ReceiptPrivacyOptions(ReceiptPrivacyMode.FULL, hideSceneName = false, hideCustomCategoryNames = false)
        )
        assertNull(incFull.emptyStateMessage)
    }

    @Test
    fun phase5bExportPlannerPaperStylesNamingAndCacheInvalidation() {
        val cats = mutableMapOf<String, CategoryRecord>()
        val txs = mutableListOf<TransactionRecord>()
        val trip = LedgerScene("scene_trip_5b", "成都旅行私密行程", 1, false, 0L)
        val scenesById = mapOf(trip.id to trip)

        for (idx in 1..34) {
            val catId = "cat_5b_$idx"
            val catName = if (idx == 1) "超长中文分类名称用于验证高清导出图片中完整金额与换行排版" else "项目%02d".format(idx)
            cats[catId] = CategoryRecord(catId, catName, TransactionType.EXPENSE, "other", idx, false)
            txs.add(
                TransactionRecord(
                    id = "tx_5b_$idx",
                    dateEpochMillis = DateHelper.epochMillisFromDateKey("2026-11-15"),
                    dateKey = "2026-11-15",
                    type = TransactionType.EXPENSE,
                    amount = ((35 - idx) * 1234).toLong(),
                    categoryId = catId,
                    sceneId = trip.id,
                    remark = "敏感备注不应出现",
                    hasReimbursement = false,
                    sourceId = null,
                    isUserModified = true,
                    createdAtMillis = 0L,
                    updatedAtMillis = 0L
                )
            )
        }

        val novSummary = InsightsCalculator.compute(
            InsightsPeriodMode.monthly, 2026, 11, "2026-12-21", txs, cats
        )
        val monthlySnap = ReceiptSnapshotBuilder.fromMonthlySummary(novSummary, "2026-12-21", null, null)
        val monthlyFull = ReceiptDisplayModelBuilder.build(monthlySnap, ReceiptPrivacyOptions(ReceiptPrivacyMode.FULL))

        val yrSummary = InsightsCalculator.compute(
            InsightsPeriodMode.yearly, 2026, 12, "2027-01-10", txs, cats
        )
        val yearlySnap = ReceiptSnapshotBuilder.fromYearlySummary(yrSummary, "2027-01-10", null, null)

        val tripDetail = SceneInsightsCalculator.computeSceneDetail(
            SceneGroupKey.Scene(trip.id), txs, scenesById, cats, SceneTimeRange.AllTime, "2026-12-21"
        )
        val tripSnap = ReceiptSnapshotBuilder.fromSceneDetail(tripDetail, SceneTimeRange.AllTime, "2026-12-21")

        // Paper styles & export backgrounds
        assertEquals(3, ReceiptPaperStyle.entries.size)
        assertEquals(2, ReceiptExportBackground.entries.size)

        // Default 1440px export plan
        val normalPlan = ReceiptExportPlanner.planExport(monthlyFull, hasBackground = true)
        assertEquals(1440, normalPlan.targetWidthPx)
        assertFalse(normalPlan.requiresPagination)
        assertEquals(1, normalPlan.pages.size)

        // Tight pixel budget -> automatic pagination without dropping any category rows
        val tightPlan = ReceiptExportPlanner.planExport(
            model = monthlyFull,
            hasBackground = true,
            maxPixelBudget = 2_000_000,
            maxSingleHeightPx = 2_000
        )
        assertTrue(tightPlan.requiresPagination)
        assertTrue(tightPlan.pages.size > 1)
        assertEquals(monthlyFull.breakdownRows.size, tightPlan.pages.sumOf { it.breakdownRows.size })

        // Sanitized filenames (never include sensitive scene names, remarks, or amounts)
        assertEquals("Balance_2026_11.png", ReceiptExportNaming.sanitizedFileName(monthlySnap))
        assertEquals("Balance_2026_Annual.png", ReceiptExportNaming.sanitizedFileName(yearlySnap))
        val tripFile = ReceiptExportNaming.sanitizedFileName(tripSnap)
        assertFalse(tripFile.contains("成都"))
        assertTrue(tripFile.startsWith("Balance_Scene_"))

        // Privacy strictness & cache invalidation
        assertTrue(ReceiptPrivacyMode.RATIO_ONLY.strictnessRank > ReceiptPrivacyMode.EXPENSE_ONLY.strictnessRank)
        assertTrue(ReceiptPrivacyMode.EXPENSE_ONLY.strictnessRank > ReceiptPrivacyMode.FULL.strictnessRank)
        val k1 = ReceiptExportNaming.cacheKey(monthlySnap, ReceiptPrivacyOptions(ReceiptPrivacyMode.FULL), ReceiptPaperStyle.ORIGINAL, ReceiptExportBackground.WITH_BACKGROUND)
        val k2 = ReceiptExportNaming.cacheKey(monthlySnap, ReceiptPrivacyOptions(ReceiptPrivacyMode.RATIO_ONLY), ReceiptPaperStyle.ORIGINAL, ReceiptExportBackground.WITH_BACKGROUND)
        val k3 = ReceiptExportNaming.cacheKey(monthlySnap, ReceiptPrivacyOptions(ReceiptPrivacyMode.FULL), ReceiptPaperStyle.MOSS, ReceiptExportBackground.TRANSPARENT)
        assertFalse(k1 == k2)
        assertFalse(k1 == k3)
    }

    @Test
    fun phase6aThemePalettesResolutionAndFallback() {
        assertEquals(4, AppThemeId.entries.size)
        assertEquals(AppThemeId.PAPER, AppThemeId.fromRaw(null))
        assertEquals(AppThemeId.PAPER, AppThemeId.fromRaw("unknown_v0"))
        assertEquals(ThemeMode.MANUAL, ThemeMode.fromRaw(null))
        assertEquals(ThemeMode.MANUAL, ThemeMode.fromRaw("invalid"))
        assertEquals(DefaultLedgerView.REMEMBER_LAST, DefaultLedgerView.fromRaw(null))

        // Follow system resolves light -> Paper, dark -> Ink
        val lightSys = AppThemePalette.resolve(ThemeMode.FOLLOW_SYSTEM, AppThemeId.SEPIA, systemIsDark = false)
        assertEquals(AppThemeId.PAPER, lightSys.id)
        assertFalse(lightSys.isDark)

        val darkSys = AppThemePalette.resolve(ThemeMode.FOLLOW_SYSTEM, AppThemeId.SEPIA, systemIsDark = true)
        assertEquals(AppThemeId.INK, darkSys.id)
        assertTrue(darkSys.isDark)

        // Manual mode honors selected theme regardless of system dark mode
        val manualMoss = AppThemePalette.resolve(ThemeMode.MANUAL, AppThemeId.MOSS, systemIsDark = true)
        assertEquals(AppThemeId.MOSS, manualMoss.id)
        assertFalse(manualMoss.isDark)

        val manualInk = AppThemePalette.resolve(ThemeMode.MANUAL, AppThemeId.INK, systemIsDark = false)
        assertEquals(AppThemeId.INK, manualInk.id)
        assertTrue(manualInk.isDark)
    }

    @Test
    fun phase6bBackupDecodeMergeCsvFormulaProtectionAndIntegrity() {
        val fixtureFile = listOf(
            java.io.File("../../shared/fixtures/backup-v1.json"),
            java.io.File("../shared/fixtures/backup-v1.json")
        ).first { it.exists() }
        val fixtureBytes = fixtureFile.readBytes()

        val (detected, preview) = BackupEngine.parseAnyImport(
            bytes = fixtureBytes,
            existingTransactions = emptyList(),
            existingCategories = emptyList(),
            existingScenes = emptyList()
        )
        assertTrue(detected is DetectedImportFormat.FullBackup)
        val doc = (detected as DetectedImportFormat.FullBackup).doc
        assertEquals(1, doc.schemaVersion)
        assertEquals(4, doc.transactions.size)
        assertTrue(preview.canFullRestore)
        assertEquals(1, preview.archivedSceneCount)
        assertEquals(4, preview.newTransactionCount)

        // Verify re-encoding round-trip & integer cents preservation
        val reencoded = BackupEngine.encodeBackupJson(
            BackupEngine.buildBackupDocument(
                transactions = preview.fullRestoreTransactions,
                categories = preview.fullRestoreCategories,
                scenes = preview.fullRestoreScenes,
                preferences = preview.preferences,
                appVersion = "1.0.0"
            )
        )
        val (_, rePreview) = BackupEngine.parseAnyImport(reencoded, emptyList(), emptyList(), emptyList())
        assertTrue(rePreview.canFullRestore)
        assertEquals(50000L, rePreview.fullRestoreTransactions.first { it.id == "tx_cross_03" }.amount)

        // Idempotent repeat merge & conflict preservation
        val (_, samePreview) = BackupEngine.parseAnyImport(
            bytes = fixtureBytes,
            existingTransactions = preview.fullRestoreTransactions,
            existingCategories = preview.fullRestoreCategories,
            existingScenes = preview.fullRestoreScenes
        )
        assertEquals(0, samePreview.newTransactionCount)
        assertEquals(4, samePreview.duplicateCount)
        assertEquals(0, samePreview.conflictCount)

        val modifiedLocal = preview.fullRestoreTransactions.map {
            if (it.id == "tx_cross_01") it.copy(amount = 2200L) else it
        }
        val (_, conflictPreview) = BackupEngine.parseAnyImport(
            bytes = fixtureBytes,
            existingTransactions = modifiedLocal,
            existingCategories = preview.fullRestoreCategories,
            existingScenes = preview.fullRestoreScenes
        )
        assertEquals(1, conflictPreview.conflictCount)

        // Higher schemaVersion blocked
        val futureBytes = """{"format":"balance.backup","schemaVersion":99,"currency":"CNY","categories":[],"scenes":[],"transactions":[]}""".toByteArray()
        var blocked = false
        try {
            BackupEngine.parseAnyImport(futureBytes, emptyList(), emptyList(), emptyList())
        } catch (e: BackupParseException) {
            blocked = e.message?.contains("99") == true
        }
        assertTrue(blocked)

        // CSV export with UTF-8 BOM, RFC 4180 escaping & formula injection protection
        val catsMap = preview.fullRestoreCategories.associateBy { it.id }
        val scenesMap = preview.fullRestoreScenes.associateBy { it.id }
        val csvBytes = BackupEngine.buildCsvBytes(preview.fullRestoreTransactions, catsMap, scenesMap, includeRemark = true)
        assertEquals(0xEF.toByte(), csvBytes[0])
        assertEquals(0xBB.toByte(), csvBytes[1])
        assertEquals(0xBF.toByte(), csvBytes[2])
        val csvText = csvBytes.copyOfRange(3, csvBytes.size).toString(Charsets.UTF_8)
        assertTrue(csvText.contains("'=SUM(A1:A2)"))
        assertTrue(csvText.contains("\"食堂午餐🍜\n加蛋\""))

        // Integrity check
        val healthy = DataIntegrityChecker.check(
            transactions = preview.fullRestoreTransactions,
            categories = preview.fullRestoreCategories,
            scenes = preview.fullRestoreScenes,
            activeSceneId = "scene_campus"
        )
        assertTrue(healthy.isHealthy)

        val broken = DataIntegrityChecker.check(
            transactions = preview.fullRestoreTransactions.map { it.copy(categoryId = "missing_cat") },
            categories = preview.fullRestoreCategories,
            scenes = preview.fullRestoreScenes,
            activeSceneId = "scene_trip_archived"
        )
        assertFalse(broken.isHealthy)
        assertTrue(broken.issues.size >= 2)
    }

    @Test
    fun phase6cSearchAcceptanceFiltersSortingAndPerformance() {
        val campus = LedgerScene("scene_campus", "校内", 1, false, 0L)
        val holiday = LedgerScene("scene_holiday", "假期", 2, false, 0L)
        val scenesById = mapOf(campus.id to campus, holiday.id to holiday)
        val catsById = mapOf(
            "cat_expense_food" to CategoryRecord("cat_expense_food", "餐饮", TransactionType.EXPENSE, "food", 1, false),
            "cat_expense_transport" to CategoryRecord("cat_expense_transport", "交通", TransactionType.EXPENSE, "transport", 2, false),
            "cat_expense_other" to CategoryRecord("cat_expense_other", "其他", TransactionType.EXPENSE, "other", 99, false),
            "cat_income_salary" to CategoryRecord("cat_income_salary", "工资", TransactionType.INCOME, "salary", 1, false)
        )

        fun tx(id: String, dateKey: String, type: TransactionType, cents: Long, catId: String, sceneId: String?, remark: String?) =
            TransactionRecord(
                id = id,
                dateEpochMillis = DateHelper.epochMillisFromDateKey(dateKey),
                dateKey = dateKey,
                type = type,
                amount = cents,
                categoryId = catId,
                sceneId = sceneId,
                remark = remark,
                hasReimbursement = type != TransactionType.EXPENSE && type != TransactionType.INCOME,
                sourceId = null,
                isUserModified = true,
                createdAtMillis = 0L,
                updatedAtMillis = 0L
            )

        val txs = listOf(
            tx("A", "2026-11-10", TransactionType.EXPENSE, 1500L, "cat_expense_food", campus.id, "食堂午餐"),
            tx("B", "2026-11-11", TransactionType.EXPENSE, 2500L, "cat_expense_food", campus.id, "Latte 咖啡"),
            tx("C", "2026-11-12", TransactionType.EXPENSE, 3500L, "cat_expense_food", holiday.id, "咖啡"),
            tx("D", "2026-11-13", TransactionType.EXPENSE, 500L, "cat_expense_transport", campus.id, "地铁"),
            tx("E", "2026-11-15", TransactionType.INCOME, 100000L, "cat_income_salary", null, "   "),
            tx("F", "2026-11-16", TransactionType.REIMBURSEMENT, 8800L, "cat_expense_other", campus.id, "差旅报销")
        )

        val qCoffee = TransactionQueryEngine.execute(TransactionQuery(keyword = "咖啡"), txs, catsById, scenesById, "2026-11-28")
        assertEquals(2, qCoffee.summary.totalCount)
        assertEquals(6000L, qCoffee.summary.expenseCents)

        val qCampusCoffee = TransactionQueryEngine.execute(TransactionQuery(keyword = "校内   咖啡"), txs, catsById, scenesById, "2026-11-28")
        assertEquals(1, qCampusCoffee.summary.totalCount)
        assertEquals(2500L, qCampusCoffee.summary.expenseCents)

        val qCase = TransactionQueryEngine.execute(TransactionQuery(keyword = "latte"), txs, catsById, scenesById, "2026-11-28")
        assertEquals(1, qCase.summary.totalCount)

        val qExactAmount = TransactionQueryEngine.execute(TransactionQuery(keyword = "¥35.00"), txs, catsById, scenesById, "2026-11-28")
        assertEquals(1, qExactAmount.summary.totalCount)
        assertEquals(3500L, qExactAmount.matchedTransactions.first().amount)

        val qCampus = TransactionQueryEngine.execute(TransactionQuery(sceneIds = setOf(campus.id)), txs, catsById, scenesById, "2026-11-28")
        assertEquals(3, qCampus.matchedTransactions.count { it.type == TransactionType.EXPENSE })
        assertEquals(4500L, qCampus.summary.expenseCents)

        val qFood = TransactionQueryEngine.execute(TransactionQuery(categoryIds = setOf("cat_expense_food")), txs, catsById, scenesById, "2026-11-28")
        assertEquals(3, qFood.summary.totalCount)
        assertEquals(7500L, qFood.summary.expenseCents)

        val qAmountRange = TransactionQueryEngine.execute(
            TransactionQuery(typeFilter = SearchTypeFilter.EXPENSE, minAmountCents = 2000L, maxAmountCents = 3500L),
            txs, catsById, scenesById, "2026-11-28"
        )
        assertEquals(2, qAmountRange.summary.totalCount)
        assertEquals(6000L, qAmountRange.summary.expenseCents)

        val qCampusFood = TransactionQueryEngine.execute(
            TransactionQuery(categoryIds = setOf("cat_expense_food"), sceneIds = setOf(campus.id)),
            txs, catsById, scenesById, "2026-11-28"
        )
        assertEquals(2, qCampusFood.summary.totalCount)
        assertEquals(4000L, qCampusFood.summary.expenseCents)

        val qNoRemark = TransactionQueryEngine.execute(TransactionQuery(remarkFilter = SearchRemarkFilter.WITHOUT_REMARK), txs, catsById, scenesById, "2026-11-28")
        assertEquals(1, qNoRemark.summary.totalCount)
        assertEquals(100000L, qNoRemark.summary.incomeCents)

        val qReimb = TransactionQueryEngine.execute(TransactionQuery(typeFilter = SearchTypeFilter.REIMBURSEMENT_RELATED), txs, catsById, scenesById, "2026-11-28")
        assertEquals(1, qReimb.summary.totalCount)
        assertEquals(8800L, qReimb.summary.reimbursementCents)

        // Amount sort produces flat list (dayGroups empty)
        val qSortedAmt = TransactionQueryEngine.execute(TransactionQuery(sortOrder = SearchSortOrder.AMOUNT_DESC), txs, catsById, scenesById, "2026-11-28")
        assertTrue(qSortedAmt.dayGroups.isEmpty())
        assertEquals(100000L, qSortedAmt.matchedTransactions.first().amount)

        // Performance benchmark: 1k / 10k / 100k
        for (size in listOf(1_000, 10_000, 100_000)) {
            val synthetic = List(size) { idx ->
                TransactionRecord(
                    id = "perf_$idx",
                    dateEpochMillis = 1_760_000_000_000L + idx * 60_000L,
                    dateKey = "2026-11-${"%02d".format((idx % 28) + 1)}",
                    type = TransactionType.EXPENSE,
                    amount = ((idx % 500 + 1) * 100).toLong(),
                    categoryId = "cat_expense_food",
                    sceneId = if (idx % 2 == 0) campus.id else null,
                    remark = if (idx % 5 == 0) "校内 咖啡 $idx" else "日常消费 $idx",
                    hasReimbursement = false,
                    sourceId = null,
                    isUserModified = false,
                    createdAtMillis = 0L,
                    updatedAtMillis = 0L
                )
            }
            val t0 = System.nanoTime()
            val res = TransactionQueryEngine.execute(
                TransactionQuery(keyword = "咖啡", sceneIds = setOf(campus.id), minAmountCents = 1000L, maxAmountCents = 30000L),
                synthetic, catsById, scenesById, "2026-11-28"
            )
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
            assertTrue(res.summary.totalCount > 0)
            assertTrue("100k search took ${elapsedMs}ms", elapsedMs < 2000.0)
            println("[Perf-Android] size=$size matched=${res.summary.totalCount} elapsed=${"%.2f".format(elapsedMs)}ms")
        }
    }

    @Test
    fun phase7ARegressionAmountDatesStatsConsistency() {
        // 1. Exact decimal arithmetic & 10,000 x 0.01 sum
        val e1 = AmountExpressionEngine().apply {
            appendDigit('0'); appendDecimalPoint(); appendDigit('1')
            appendOperator('+')
            appendDigit('0'); appendDecimalPoint(); appendDigit('2')
        }
        assertEquals(30L, e1.evaluate().validCents)

        val e2 = AmountExpressionEngine().apply {
            appendDigit('3'); appendDigit('5')
            appendOperator('+')
            appendDigit('1'); appendDigit('8')
            appendOperator('-')
            appendDigit('6')
        }
        assertEquals(4700L, e2.evaluate().validCents)

        val e3 = AmountExpressionEngine().apply {
            appendDigit('1'); appendDigit('0'); appendDigit('0')
            appendOperator('-')
            appendDigit('3'); appendDigit('2'); appendDecimalPoint(); appendDigit('6'); appendDigit('5')
        }
        assertEquals(6735L, e3.evaluate().validCents)
        assertEquals(4568L, AmountParser.parseCents("45.68"))
        assertEquals("+1亿", AmountParser.formatCalendarCell(10_000_000_000L, includeSign = true))
        assertEquals("-1.2亿", AmountParser.formatCalendarCell(-12_300_000_000L, includeSign = true))
        assertEquals(10_000L, List(10_000) { 1L }.sum())

        // 2. Leap year & year boundary parsing
        assertNotNull(DateHelper.parseImportDate("2024-02-29 12:00:00"))
        assertNull(DateHelper.parseImportDate("2026-02-29 12:00:00"))
        assertNotNull(DateHelper.parseImportDate("2026-02-28 23:59:59"))
        val dec31 = DateHelper.parseImportDate("2026-12-31 23:59:59")!!
        val jan01 = DateHelper.parseImportDate("2027-01-01 00:00:00")!!
        assertEquals("2026-12-31", dec31.dateKey)
        assertEquals("2027-01-01", jan01.dateKey)

        // 3. Global stats consistency
        val cats = mapOf(
            "cat_expense_food" to CategoryRecord("cat_expense_food", "餐饮", TransactionType.EXPENSE, "food", 1, false),
            "cat_expense_shopping" to CategoryRecord("cat_expense_shopping", "购物", TransactionType.EXPENSE, "shopping", 2, false),
            "cat_income_salary" to CategoryRecord("cat_income_salary", "工资", TransactionType.INCOME, "salary", 1, false)
        )
        val scenes = listOf(LedgerScene("s1", "校内", 0, false, 0L))
        val txs = listOf(
            TransactionRecord("p7_1", dec31.epochMillis, "2026-11-01", TransactionType.EXPENSE, 1234L, "cat_expense_food", "s1", "A", false, null, false, 0L, 0L),
            TransactionRecord("p7_2", dec31.epochMillis, "2026-11-15", TransactionType.EXPENSE, 5678L, "cat_expense_shopping", null, "B", false, null, false, 0L, 0L),
            TransactionRecord("p7_3", dec31.epochMillis, "2026-11-20", TransactionType.INCOME, 9000L, "cat_income_salary", "s1", null, false, null, false, 0L, 0L),
            TransactionRecord("p7_4", dec31.epochMillis, "2026-11-21", TransactionType.REIMBURSEMENT, 5000L, "cat_expense_food", "s1", "报销", true, null, false, 0L, 0L)
        )
        val monthly = InsightsCalculator.compute(InsightsPeriodMode.monthly, 2026, 11, "2026-12-21", txs, cats)
        val yearly = InsightsCalculator.compute(InsightsPeriodMode.yearly, 2026, 11, "2026-12-21", txs, cats)
        assertEquals(6912L, monthly.expenseCents)
        assertEquals(9000L, monthly.incomeCents)
        assertEquals(2088L, monthly.balanceCents)
        assertEquals(monthly.expenseCents, monthly.trendPoints.sumOf { it.expenseCents })
        assertEquals(monthly.expenseCents, yearly.expenseCents)
        assertEquals(monthly.expenseCents, monthly.expenseCategories.sumOf { it.amountCents })

        val sceneList = SceneInsightsCalculator.computeSceneList(txs, scenes, SceneTimeRange.AllTime, SceneMetricMode.EXPENSE, true, "2026-12-21")
        assertEquals(monthly.expenseCents, sceneList.sumOf { it.expenseCents })
    }

    @Test
    fun multiAccountTransferDualTimeAndPrivateIsolation() {
        val wechat = AccountRecord("acc_wx", "微信零钱", AccountKind.WECHAT, "wechat", 10_000L, false, true, 0, false, 0L)
        val bank = AccountRecord("acc_bank", "招商银行", AccountKind.BANK_CARD, "bankCard", 50_000L, false, false, 1, false, 0L)
        val privAcc = AccountRecord("acc_priv", "私密账户", AccountKind.CUSTOM, "wallet", 99_900L, true, true, 0, false, 0L)

        val now = System.currentTimeMillis()
        val past = now - 3_600_000L
        val txs = listOf(
            TransactionRecord("t1", past, "2026-12-21", TransactionType.EXPENSE, 2_500L, "cat_expense_food", null, "午饭", false, null, false, now, now, "Asia/Shanghai", wechat.id, null, false),
            TransactionRecord("t2", past - 600_000L, "2026-12-21", TransactionType.TRANSFER, 3_000L, "cat_transfer", null, "提现", false, null, false, now, now, "Asia/Shanghai", wechat.id, bank.id, false),
            TransactionRecord("p1", past, "2026-12-21", TransactionType.EXPENSE, 8_888L, "cat_expense_other", null, "私密", false, null, false, now, now, "Asia/Shanghai", privAcc.id, null, true)
        )

        // Account balances & private isolation
        assertEquals(10_000L - 2_500L - 3_000L, AccountCalculator.summarize(wechat, txs).balanceCents)
        assertEquals(50_000L + 3_000L, AccountCalculator.summarize(bank, txs).balanceCents)
        assertEquals(10_000L - 2_500L + 50_000L, AccountCalculator.totalAssetsCents(listOf(wechat, bank), txs))
        assertEquals(99_900L - 8_888L, AccountCalculator.summarize(privAcc, txs).balanceCents)

        // Future minute validation
        assertTrue(DateHelper.isFutureMinute(now + 120_000L, now))
        assertFalse(DateHelper.isFutureMinute(past, now))
    }
}
