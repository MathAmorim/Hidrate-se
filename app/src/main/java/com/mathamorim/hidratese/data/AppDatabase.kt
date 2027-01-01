package com.mathamorim.hidratese.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.mathamorim.hidratese.data.dao.UserDao
import com.mathamorim.hidratese.data.dao.WaterRecordDao
import com.mathamorim.hidratese.data.model.User
import com.mathamorim.hidratese.data.model.WaterRecord
import java.util.UUID

@Database(entities = [User::class, WaterRecord::class], version = 8, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun waterRecordDao(): WaterRecordDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_table ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE water_record_table ADD COLUMN cloudId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE water_record_table ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE water_record_table ADD COLUMN deletedAt INTEGER")
                db.execSQL("ALTER TABLE water_record_table ADD COLUMN pendingSync INTEGER NOT NULL DEFAULT 1")

                val fallbackNow = System.currentTimeMillis()
                val cursor = db.query("SELECT id, timestamp FROM water_record_table")
                try {
                    while (cursor.moveToNext()) {
                        val id = cursor.getInt(0)
                        val ts = cursor.getLong(1)
                        val uuid = UUID.randomUUID().toString()
                        db.execSQL(
                            "UPDATE water_record_table SET cloudId = ?, updatedAt = ? WHERE id = ?",
                            arrayOf<Any>(uuid, if (ts > 0L) ts else fallbackNow, id)
                        )
                    }
                } finally {
                    cursor.close()
                }
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_water_record_table_cloudId ON water_record_table(cloudId)"
                )
            }
        }

        /**
         * Register explicit Room [Migration] instances here whenever [version] is incremented
         * so user hydration history is preserved across updates.
         */
        val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_7_8)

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
