package com.mathamorim.hidratese.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "water_record_table",
    indices = [Index(value = ["cloudId"], unique = true)]
)
data class WaterRecord(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val amount: Int,
    val date: String,
    val timestamp: Long,
    val source: String = "APP",
    val cloudId: String = UUID.randomUUID().toString(),
    val updatedAt: Long = timestamp,
    val deletedAt: Long? = null,
    val pendingSync: Boolean = true
)
