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
    version = 1,
    exportSchema = false
)
@TypeConverters(TestRadarConverters::class)
abstract class TestRadarDatabase : RoomDatabase() {
    abstract fun testDao(): TestDao

    companion object {
        @Volatile
        private var instance: TestRadarDatabase? = null

        fun getInstance(context: Context): TestRadarDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    TestRadarDatabase::class.java,
                    "testradar.db"
                ).build().also { instance = it }
            }
        }
    }
}
