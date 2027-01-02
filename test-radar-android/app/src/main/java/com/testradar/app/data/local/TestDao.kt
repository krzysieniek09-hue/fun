package com.testradar.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.testradar.app.data.model.TestItem
import kotlinx.coroutines.flow.Flow

@Dao
interface TestDao {

    @Query("SELECT * FROM tests ORDER BY dateIso ASC, subject ASC")
    fun observeAll(): Flow<List<TestItem>>

    @Query("SELECT * FROM tests ORDER BY dateIso ASC, subject ASC")
    suspend fun getAll(): List<TestItem>

    @Query("SELECT * FROM tests WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TestItem?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: TestItem): Long

    @Update
    suspend fun update(item: TestItem)

    @Query("UPDATE tests SET isStudied = :studied, studiedAt = :studiedAt WHERE id = :id")
    suspend fun setStudied(id: Long, studied: Boolean, studiedAt: Long? = null)

    @Query("UPDATE tests SET checklistJson = :checklistJson WHERE id = :id")
    suspend fun updateChecklist(id: Long, checklistJson: String)

    @Query("DELETE FROM tests WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM tests WHERE dateIso < :todayIso")
    suspend fun deletePastTests(todayIso: String): Int

    @Query("DELETE FROM tests")
    suspend fun deleteAll()
}
