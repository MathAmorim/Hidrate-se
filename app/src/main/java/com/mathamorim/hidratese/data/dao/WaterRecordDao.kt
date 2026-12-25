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

    @Query("SELECT * FROM water_record_table WHERE date = :date")
    suspend fun getRecordsByDate(date: String): List<WaterRecord>

    @Query("SELECT * FROM water_record_table WHERE timestamp BETWEEN :start AND :end ORDER BY timestamp DESC")
    suspend fun getRecordsForDay(start: Long, end: Long): List<WaterRecord>

    @Query("SELECT * FROM water_record_table WHERE timestamp BETWEEN :start AND :end ORDER BY timestamp DESC")
    fun observeRecordsForDay(start: Long, end: Long): Flow<List<WaterRecord>>

    @Query("SELECT SUM(amount) FROM water_record_table WHERE timestamp BETWEEN :start AND :end")
    suspend fun getTotalForDay(start: Long, end: Long): Int?

    @Query("SELECT SUM(amount) FROM water_record_table WHERE timestamp BETWEEN :start AND :end")
    fun observeTotalForDay(start: Long, end: Long): Flow<Int?>

    @Query("SELECT date, SUM(amount) AS totalAmount FROM water_record_table GROUP BY date")
    fun observeDailyTotals(): Flow<List<DailyTotal>>

    @Query("SELECT date, SUM(amount) AS totalAmount FROM water_record_table GROUP BY date")
    suspend fun getDailyTotals(): List<DailyTotal>

    @Query("SELECT timestamp FROM water_record_table ORDER BY timestamp DESC")
    suspend fun getAllTimestamps(): List<Long>

    @Query("SELECT * FROM water_record_table WHERE timestamp BETWEEN :start AND :end ORDER BY timestamp ASC")
    suspend fun getRecordsBetween(start: Long, end: Long): List<WaterRecord>

    @Query("SELECT SUM(amount) FROM water_record_table")
    suspend fun getTotalVolume(): Long?

    @Query("SELECT * FROM water_record_table ORDER BY timestamp DESC")
    suspend fun getAllRecords(): List<WaterRecord>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<WaterRecord>)

    @Query("DELETE FROM water_record_table")
    suspend fun deleteAll()
}
