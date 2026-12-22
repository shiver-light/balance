package date.shiverlight.balance.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.util.TimeZone

@Database(
    entities = [
        TransactionEntity::class,
        CategoryEntity::class,
        SceneEntity::class,
        AccountEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class BalanceDatabase : RoomDatabase() {
    abstract fun balanceDao(): BalanceDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN sceneId TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS scenes (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        sortOrder INTEGER NOT NULL,
                        archived INTEGER NOT NULL,
                        createdAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val now = System.currentTimeMillis()
                val tzId = TimeZone.getDefault().id.replace("'", "''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS accounts (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        kindRaw TEXT NOT NULL,
                        icon TEXT NOT NULL,
                        initialBalanceCents INTEGER NOT NULL,
                        isPrivate INTEGER NOT NULL,
                        isDefault INTEGER NOT NULL,
                        sortOrder INTEGER NOT NULL,
                        archived INTEGER NOT NULL,
                        createdAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO accounts (
                        id, name, kindRaw, icon, initialBalanceCents, isPrivate, isDefault, sortOrder, archived, createdAtMillis
                    ) VALUES (
                        'acc_default_main', '日常账户', 'cash', 'cash', 0, 0, 1, 0, 0, $now
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS transactions_v3 (
                        id TEXT NOT NULL PRIMARY KEY,
                        dateEpochMillis INTEGER NOT NULL,
                        dateKey TEXT NOT NULL,
                        occurredTimeZoneId TEXT NOT NULL,
                        typeRaw TEXT NOT NULL,
                        amount INTEGER NOT NULL,
                        categoryId TEXT NOT NULL,
                        accountId TEXT NOT NULL,
                        toAccountId TEXT,
                        sceneId TEXT,
                        remark TEXT,
                        hasReimbursement INTEGER NOT NULL,
                        sourceId TEXT,
                        isUserModified INTEGER NOT NULL,
                        isPrivate INTEGER NOT NULL,
                        createdAtMillis INTEGER,
                        updatedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO transactions_v3 (
                        id, dateEpochMillis, dateKey, occurredTimeZoneId, typeRaw, amount,
                        categoryId, accountId, toAccountId, sceneId, remark,
                        hasReimbursement, sourceId, isUserModified, isPrivate,
                        createdAtMillis, updatedAtMillis
                    )
                    SELECT
                        id, dateEpochMillis, dateKey, '$tzId', typeRaw, amount,
                        categoryId, 'acc_default_main', NULL, sceneId, remark,
                        hasReimbursement, sourceId, isUserModified, 0,
                        NULL, updatedAtMillis
                    FROM transactions
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE transactions")
                db.execSQL("ALTER TABLE transactions_v3 RENAME TO transactions")
            }
        }

        @Volatile
        private var INSTANCE: BalanceDatabase? = null

        fun getInstance(context: Context): BalanceDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BalanceDatabase::class.java,
                    "balance.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
