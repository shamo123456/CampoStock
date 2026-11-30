package com.campostock.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface CampoStockDao {
    @Query("SELECT * FROM products ORDER BY name")
    fun observeProducts(): Flow<List<ProductRecord>>

    @Query(
        "SELECT * FROM products WHERE name LIKE '%' || :query || '%' OR sku LIKE '%' || :query || '%' ORDER BY name"
    )
    suspend fun searchProducts(query: String): List<ProductRecord>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProducts(products: List<ProductRecord>)

    @Query("UPDATE products SET stock = MAX(0, stock + :difference) WHERE sku = :sku")
    suspend fun adjustStock(sku: String, difference: Int)

    @Transaction
    @Query("SELECT * FROM orders ORDER BY createdAtEpochMillis DESC")
    fun observeOrders(): Flow<List<OrderWithLines>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrder(order: OrderRecord)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLines(lines: List<OrderLineRecord>)

    @Query("DELETE FROM order_lines WHERE orderId = :orderId")
    suspend fun deleteLines(orderId: String)

    @Query("UPDATE orders SET status = :status WHERE id = :orderId")
    suspend fun updateOrderStatus(orderId: String, status: String)

    @Query("SELECT COUNT(*) FROM products")
    suspend fun productCount(): Int

    @Query("SELECT COUNT(*) FROM orders")
    suspend fun orderCount(): Int
}
