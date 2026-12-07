package com.campostock.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ProductRecord::class,
        OrderRecord::class,
        OrderLineRecord::class,
        CustomerRecord::class,
        OutboxRecord::class
    ],
    version = 2,
    exportSchema = false
)
abstract class CampoStockDatabase : RoomDatabase() {
    abstract fun dao(): CampoStockDao

    companion object {
        fun create(
            context: Context,
            name: String = "campostock.db",
            multiInstanceInvalidation: Boolean = false
        ): CampoStockDatabase = Room.databaseBuilder(
            context.applicationContext,
            CampoStockDatabase::class.java,
            name
        ).addMigrations(migrationFrom1To2).apply {
            if (multiInstanceInvalidation) enableMultiInstanceInvalidation()
        }.build()
    }
}

private val migrationFrom1To2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE orders ADD COLUMN cachedForRole TEXT DEFAULT NULL")
        db.execSQL(
            """
            CREATE TABLE customers (
                id TEXT NOT NULL,
                name TEXT NOT NULL,
                taxId TEXT NOT NULL,
                address TEXT NOT NULL,
                district TEXT NOT NULL,
                phone TEXT NOT NULL,
                PRIMARY KEY(id)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE order_outbox (
                orderId TEXT NOT NULL,
                errorMessage TEXT,
                PRIMARY KEY(orderId),
                FOREIGN KEY(orderId) REFERENCES orders(id) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
    }
}
