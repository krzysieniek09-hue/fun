package com.testradar.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.testradar.app.data.model.TestItem
import com.testradar.app.data.model.TestPriority
import com.testradar.app.data.model.TestType

class TestRadarConverters {
    @TypeConverter
    fun fromTestType(value: TestType): String = value.name

    @TypeConverter
    fun toTestType(value: String): TestType =
        runCatching { TestType.valueOf(value) }.getOrDefault(TestType.SPRAWDZIAN)

    @TypeConverter
    fun fromTestPriority(value: TestPriority): String = value.name

    @TypeConverter
    fun toTestPriority(value: String): TestPriority =
        runCatching { TestPriority.valueOf(value) }.getOrDefault(TestPriority.MEDIUM)
}

@Database(
    entities = [TestItem::class],
    version = 4,
    exportSchema = false
)
@TypeConverters(TestRadarConverters::class)
abstract class TestRadarDatabase : RoomDatabase() {
    abstract fun testDao(): TestDao

    companion object {
        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tests ADD COLUMN checklistJson TEXT NOT NULL DEFAULT '[]'")
            }
        }

        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tests_dateIso` ON `tests` (`dateIso`)")
            }
        }

        val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tests ADD COLUMN priority TEXT NOT NULL DEFAULT 'MEDIUM'")
                db.execSQL("ALTER TABLE tests ADD COLUMN customReminderOffsetsCsv TEXT")
                db.execSQL("ALTER TABLE tests ADD COLUMN studiedAt INTEGER")
            }
        }

        @Volatile
        private var instance: TestRadarDatabase? = null

        fun getInstance(context: Context): TestRadarDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    TestRadarDatabase::class.java,
                    "testradar.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
