package com.testradar.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.testradar.app.data.model.TestItem
import com.testradar.app.data.model.TestType

class TestRadarConverters {
    @TypeConverter
    fun fromTestType(value: TestType): String = value.name

    @TypeConverter
    fun toTestType(value: String): TestType =
        runCatching { TestType.valueOf(value) }.getOrDefault(TestType.SPRAWDZIAN)
}

@Database(
    entities = [TestItem::class],
    version = 2,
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

        @Volatile
        private var instance: TestRadarDatabase? = null

        fun getInstance(context: Context): TestRadarDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    TestRadarDatabase::class.java,
                    "testradar.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
