package com.mathamorim.hidratese.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import com.mathamorim.hidratese.data.dao.UserDao
import com.mathamorim.hidratese.data.dao.WaterRecordDao
import com.mathamorim.hidratese.data.model.User
import com.mathamorim.hidratese.data.model.WaterRecord

@Database(entities = [User::class, WaterRecord::class], version = 7, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun waterRecordDao(): WaterRecordDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * Register explicit Room [Migration] instances here whenever [version] is incremented
         * so user hydration history is preserved across updates.
         */
        val ALL_MIGRATIONS: Array<Migration> = emptyArray()

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "hidrate_se_database"
                )
                    .addMigrations(*ALL_MIGRATIONS)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
