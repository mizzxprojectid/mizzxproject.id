package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [ShellScriptEntity::class, ExecutionLogEntity::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(ShellConverters::class)
abstract class ShellBridgeDatabase : RoomDatabase() {
    abstract fun shellBridgeDao(): ShellBridgeDao

    companion object {
        @Volatile
        private var INSTANCE: ShellBridgeDatabase? = null

        fun getInstance(context: Context): ShellBridgeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ShellBridgeDatabase::class.java,
                    "shellbridge_db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
