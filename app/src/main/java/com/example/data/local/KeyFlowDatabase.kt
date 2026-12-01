package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [MacroEntity::class],
    version = 1,
    exportSchema = false
)
abstract class KeyFlowDatabase : RoomDatabase() {
    abstract fun macroDao(): MacroDao

    companion object {
        @Volatile
        private var INSTANCE: KeyFlowDatabase? = null

        fun getInstance(context: Context): KeyFlowDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    KeyFlowDatabase::class.java,
                    "keyflow_macros.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
