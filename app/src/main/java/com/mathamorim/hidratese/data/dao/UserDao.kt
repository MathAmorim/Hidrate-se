package com.mathamorim.hidratese.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mathamorim.hidratese.data.model.User
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Query("SELECT * FROM user_table LIMIT 1")
    suspend fun getUser(): User?

    @Query("SELECT * FROM user_table LIMIT 1")
    fun observeUser(): Flow<User?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUser(user: User)

    @Query("UPDATE user_table SET dailyGoal = :goal WHERE id = :id")
    suspend fun updateGoal(id: Int, goal: Int)

    @Query("DELETE FROM user_table")
    suspend fun deleteAll()
}
