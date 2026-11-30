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

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertProducts(products: List<ProductRecord>)

    @Query("SELECT stock FROM products WHERE sku = :sku")
    suspend fun stockBySku(sku: String): Int?

    @Query("UPDATE products SET stock = MAX(0, stock + :difference) WHERE sku = :sku")
    suspend fun adjustStock(sku: String, difference: Int)

    @Query("UPDATE products SET stock = stock - :quantity WHERE sku = :sku AND stock >= :quantity")
    suspend fun deductStock(sku: String, quantity: Int): Int

    @Transaction
    @Query("SELECT * FROM orders ORDER BY createdAtEpochMillis DESC")
    fun observeOrders(): Flow<List<OrderWithLines>>

    @Transaction
    @Query("SELECT * FROM orders WHERE id = :orderId")
    suspend fun orderById(orderId: String): OrderWithLines?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOrder(order: OrderRecord): Long

    @Insert
    suspend fun insertLines(lines: List<OrderLineRecord>)

    @Query(
        "UPDATE orders SET status = :status, pendingSync = 1 " +
            "WHERE id = :orderId AND status = :expectedStatus"
    )
    suspend fun updateOrderStatus(orderId: String, expectedStatus: String, status: String): Int

    @Query("SELECT COUNT(*) FROM products")
    suspend fun productCount(): Int

    @Query("SELECT COUNT(*) FROM orders")
    suspend fun orderCount(): Int
}
