package com.mathamorim.hidratese.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mathamorim.hidratese.data.model.DailyTotal
import com.mathamorim.hidratese.data.model.WaterRecord
import kotlinx.coroutines.flow.Flow

@Dao
interface WaterRecordDao {
    @Insert
    suspend fun insert(record: WaterRecord)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplace(record: WaterRecord)

    @Delete
    suspend fun delete(record: WaterRecord)

    @Query("SELECT * FROM water_record_table WHERE date = :date AND deletedAt IS NULL")
    suspend fun getRecordsByDate(date: String): List<WaterRecord>

    @Query("SELECT * FROM water_record_table WHERE timestamp BETWEEN :start AND :end AND deletedAt IS NULL ORDER BY timestamp DESC")
    suspend fun getRecordsForDay(start: Long, end: Long): List<WaterRecord>

    @Query("SELECT * FROM water_record_table WHERE timestamp BETWEEN :start AND :end AND deletedAt IS NULL ORDER BY timestamp DESC")
    fun observeRecordsForDay(start: Long, end: Long): Flow<List<WaterRecord>>

    @Query("SELECT SUM(amount) FROM water_record_table WHERE timestamp BETWEEN :start AND :end AND deletedAt IS NULL")
    suspend fun getTotalForDay(start: Long, end: Long): Int?

    @Query("SELECT SUM(amount) FROM water_record_table WHERE timestamp BETWEEN :start AND :end AND deletedAt IS NULL")
    fun observeTotalForDay(start: Long, end: Long): Flow<Int?>

    @Query("SELECT date, SUM(amount) AS totalAmount FROM water_record_table WHERE deletedAt IS NULL GROUP BY date")
    fun observeDailyTotals(): Flow<List<DailyTotal>>

    @Query("SELECT date, SUM(amount) AS totalAmount FROM water_record_table WHERE deletedAt IS NULL GROUP BY date")
    suspend fun getDailyTotals(): List<DailyTotal>

    @Query("SELECT timestamp FROM water_record_table WHERE deletedAt IS NULL ORDER BY timestamp DESC")
    suspend fun getAllTimestamps(): List<Long>

    @Query("SELECT * FROM water_record_table WHERE timestamp BETWEEN :start AND :end AND deletedAt IS NULL ORDER BY timestamp ASC")
    suspend fun getRecordsBetween(start: Long, end: Long): List<WaterRecord>

    @Query("SELECT SUM(amount) FROM water_record_table WHERE deletedAt IS NULL")
    suspend fun getTotalVolume(): Long?

    @Query("SELECT * FROM water_record_table WHERE deletedAt IS NULL ORDER BY timestamp DESC")
    suspend fun getAllRecords(): List<WaterRecord>

    @Query("SELECT * FROM water_record_table ORDER BY timestamp DESC")
    suspend fun getAllRecordsIncludingDeleted(): List<WaterRecord>

    @Query("SELECT * FROM water_record_table WHERE pendingSync = 1 ORDER BY updatedAt ASC")
    suspend fun getPendingSyncRecords(): List<WaterRecord>

    @Query("SELECT * FROM water_record_table WHERE cloudId = :cloudId LIMIT 1")
    suspend fun getRecordByCloudId(cloudId: String): WaterRecord?

    @Query("UPDATE water_record_table SET deletedAt = :deletedAt, updatedAt = :updatedAt, pendingSync = 1 WHERE id = :id")
    suspend fun markAsDeleted(id: Int, deletedAt: Long, updatedAt: Long)

    @Query("UPDATE water_record_table SET pendingSync = 0 WHERE cloudId IN (:cloudIds)")
    suspend fun markSyncedByCloudIds(cloudIds: List<String>)

    @Query("UPDATE water_record_table SET pendingSync = 1")
    suspend fun markAllPendingSync()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<WaterRecord>)

    @Query("DELETE FROM water_record_table")
    suspend fun deleteAll()
}
