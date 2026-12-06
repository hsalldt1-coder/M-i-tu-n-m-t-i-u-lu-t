package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LawAppDao {

    @Query("SELECT * FROM unit_config WHERE id = 1")
    fun observeUnitConfig(): Flow<UnitConfigEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUnitConfig(config: UnitConfigEntity)

    @Transaction
    @Query("SELECT * FROM guidance_batches ORDER BY updatedAt DESC")
    fun observeAllBatches(): Flow<List<BatchWithWeeks>>

    @Transaction
    @Query("SELECT * FROM guidance_batches WHERE id = :batchId")
    suspend fun getBatchById(batchId: Long): BatchWithWeeks?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBatch(batch: GuidanceBatchEntity): Long

    @Update
    suspend fun updateBatch(batch: GuidanceBatchEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWeeks(weeks: List<WeeklyReportEntity>)

    @Update
    suspend fun updateWeek(week: WeeklyReportEntity)

    @Query("DELETE FROM weekly_reports WHERE batchId = :batchId")
    suspend fun deleteWeeksByBatchId(batchId: Long)

    @Query("DELETE FROM guidance_batches WHERE id = :batchId")
    suspend fun deleteBatchById(batchId: Long)

    @Transaction
    suspend fun saveFullBatch(
        batch: GuidanceBatchEntity,
        weeks: List<WeeklyReportEntity>
    ): Long {
        val finalBatchId = if (batch.id == 0L) {
            insertBatch(batch)
        } else {
            updateBatch(batch)
            deleteWeeksByBatchId(batch.id)
            batch.id
        }
        insertWeeks(weeks.map { it.copy(id = 0L, batchId = finalBatchId) })
        return finalBatchId
    }
}
