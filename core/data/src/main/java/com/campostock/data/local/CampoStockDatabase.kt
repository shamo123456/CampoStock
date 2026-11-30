package com.campostock.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ProductRecord::class, OrderRecord::class, OrderLineRecord::class],
    version = 1,
    exportSchema = false
)
abstract class CampoStockDatabase : RoomDatabase() {
    abstract fun dao(): CampoStockDao

    companion object {
        fun create(context: Context, name: String = "campostock.db"): CampoStockDatabase = Room
            .databaseBuilder(
                context.applicationContext,
                CampoStockDatabase::class.java,
                name
            ).build()
    }
}
