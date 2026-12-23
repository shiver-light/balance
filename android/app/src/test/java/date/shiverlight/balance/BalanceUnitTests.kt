package date.shiverlight.balance

import android.app.Application
import android.content.Context
import date.shiverlight.balance.presentation.LedgerViewModel
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import date.shiverlight.balance.data.BalanceDatabase
import date.shiverlight.balance.data.TransactionRepository
import date.shiverlight.balance.domain.AmountParser
import date.shiverlight.balance.domain.DateHelper
import date.shiverlight.balance.domain.JsonImportParser
import date.shiverlight.balance.domain.StatisticsCalculator
import date.shiverlight.balance.domain.TransactionRecord
import date.shiverlight.balance.domain.TransactionType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class BalanceUnitTests {

    @Test
    fun searchHistoryDefaultsAndPersistence() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val prefs = app.getSharedPreferences("balance_prefs", Context.MODE_PRIVATE)
        prefs.edit().remove("prefs_search_history_enabled").remove("prefs_recent_searches").commit()
        try {
            val first = LedgerViewModel(app)
            assertTrue(first.uiState.value.searchHistoryEnabled)
            first.recordSearchKeyword("  咖啡   牛奶  ")
            first.recordSearchKeyword("咖啡 牛奶")
            assertEquals(listOf("咖啡 牛奶"), first.uiState.value.recentSearches)
            first.clearRecentSearches()
            assertTrue(first.uiState.value.searchHistoryEnabled)
            assertTrue(first.uiState.value.recentSearches.isEmpty())
            first.setSearchHistoryEnabled(false)
            val second = LedgerViewModel(app)
            assertFalse(second.uiState.value.searchHistoryEnabled)
            second.setSearchHistoryEnabled(true)
            second.recordSearchKeyword("面包")
            assertEquals(listOf("面包"), LedgerViewModel(app).uiState.value.recentSearches)
        } finally {
            prefs.edit().remove("prefs_search_history_enabled").remove("prefs_recent_searches").commit()
        }
    }

    private fun makeInMemoryDb(): BalanceDatabase {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return Room.inMemoryDatabaseBuilder(context, BalanceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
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
    fun normalImportWithBomStatsAndCustomCategories() = runTest {
        val db = makeInMemoryDb()
        try {
            val repo = TransactionRepository(db)
            repo.seedDefaultCategoriesIfNeeded()

            val bomBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
                validSampleJson.toByteArray(Charsets.UTF_8)

            val preview = JsonImportParser.parse(bomBytes, repo.existingTransactionIds())
            assertEquals(9, preview.validCount)
            assertEquals(0, preview.duplicateCount)
            assertEquals(0, preview.errorCount)
            assertEquals(2026 to 11, preview.latestImportedYearMonth)

            val inserted = repo.commitImport(preview.validItems)
            assertEquals(9, inserted)

            val allTx = repo.fetchAllTransactions()
            assertEquals(9, allTx.size)

            val categories = repo.fetchAllCategories()
            assertTrue(categories.any { it.name == "差旅报销" && it.type == TransactionType.REIMBURSEMENT })

            assertNull(allTx.first { it.id == "syn_003" }.remark)
            assertNull(allTx.first { it.id == "syn_004" }.remark)

            assertEquals(4568L, allTx.first { it.id == "syn_002" }.amount)
            assertEquals(1999L, allTx.first { it.id == "syn_004" }.amount)
            assertEquals(1L, allTx.first { it.id == "syn_007" }.amount)

            val nov = StatisticsCalculator.monthlySummary(2026, 11, allTx)
            assertEquals(241310L, nov.incomeCents)
            assertEquals(8417L, nov.expenseCents)
            assertEquals(232893L, nov.balanceCents)
            assertEquals(6, nov.recordCount)

            val day1 = StatisticsCalculator.dailySummary("2026-11-01", allTx)
            assertEquals(6418L, day1.expenseCents)
            assertEquals(0L, day1.incomeCents)

            assertEquals(10000L, StatisticsCalculator.monthlySummary(2025, 12, allTx).expenseCents)
            assertEquals(2540L, StatisticsCalculator.monthlySummary(2026, 1, allTx).expenseCents)
            assertEquals(1L, StatisticsCalculator.monthlySummary(2024, 2, allTx).expenseCents)
        } finally {
            db.close()
        }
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
    fun reimportDoesNotOverwriteUserEditedRecord() = runTest {
        val db = makeInMemoryDb()
        try {
            val repo = TransactionRepository(db)
            repo.seedDefaultCategoriesIfNeeded()
            val initial = JsonImportParser.parse(validSampleJson.toByteArray(Charsets.UTF_8), emptySet())
            repo.commitImport(initial.validItems)

            val original = repo.fetchAllTransactions().first { it.id == "syn_001" }
            repo.saveTransaction(
                original.copy(amount = 9999L, remark = "用户已修改", isUserModified = true)
            )

            val reimport = JsonImportParser.parse(validSampleJson.toByteArray(Charsets.UTF_8), repo.existingTransactionIds())
            assertEquals(0, reimport.validCount)
            assertEquals(9, reimport.duplicateCount)

            val after = repo.fetchAllTransactions().first { it.id == "syn_001" }
            assertEquals(9999L, after.amount)
            assertEquals("用户已修改", after.remark)
        } finally {
            db.close()
        }
    }

    @Test
    fun importRollbackOnDatabaseFailure() = runTest {
        val db = makeInMemoryDb()
        try {
            val repo = TransactionRepository(db)
            repo.seedDefaultCategoriesIfNeeded()
            val preview = JsonImportParser.parse(validSampleJson.toByteArray(Charsets.UTF_8), emptySet())

            var threw = false
            try {
                repo.commitImport(preview.validItems) {
                    throw IllegalStateException("Simulated failure")
                }
            } catch (_: IllegalStateException) {
                threw = true
            }
            assertTrue(threw)
            assertEquals(0, repo.fetchAllTransactions().size)
        } finally {
            db.close()
        }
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
    }

    @Test
    fun persistenceAcrossDatabaseRestart() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.cacheDir, "balance_restart_test_${System.nanoTime()}.db")
        try {
            val db1 = Room.databaseBuilder(context, BalanceDatabase::class.java, dbFile.absolutePath)
                .allowMainThreadQueries()
                .build()
            val repo1 = TransactionRepository(db1)
            repo1.seedDefaultCategoriesIfNeeded()
            repo1.saveTransaction(
                TransactionRecord(
                    id = "persist_001",
                    dateEpochMillis = DateHelper.epochMillisFromDateKey("2026-11-18"),
                    dateKey = "2026-11-18",
                    type = TransactionType.EXPENSE,
                    amount = 3500L,
                    categoryId = "cat_expense_food",
                    remark = "持久化测试",
                    hasReimbursement = false,
                    sourceId = null,
                    isUserModified = true,
                    createdAtMillis = 1000L,
                    updatedAtMillis = 1000L
                )
            )
            db1.close()

            val db2 = Room.databaseBuilder(context, BalanceDatabase::class.java, dbFile.absolutePath)
                .allowMainThreadQueries()
                .build()
            val repo2 = TransactionRepository(db2)
            val fetched = repo2.fetchAllTransactions()
            assertEquals(1, fetched.size)
            assertEquals("persist_001", fetched.first().id)
            assertEquals(3500L, fetched.first().amount)
            db2.close()
        } finally {
            dbFile.delete()
        }
    }
}
