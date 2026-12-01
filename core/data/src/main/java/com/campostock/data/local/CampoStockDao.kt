package com.campostock.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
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

    @Upsert
    suspend fun upsertProducts(products: List<ProductRecord>)

    @Query("DELETE FROM products")
    suspend fun clearProducts()

    @Query("SELECT * FROM customers ORDER BY name")
    fun observeCustomers(): Flow<List<CustomerRecord>>

    @Query("SELECT EXISTS(SELECT 1 FROM customers WHERE id = :id)")
    suspend fun hasCustomer(id: String): Boolean

    @Upsert
    suspend fun upsertCustomers(customers: List<CustomerRecord>)

    @Query("DELETE FROM customers")
    suspend fun clearCustomers()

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
    @Query(
        """
        SELECT orders.*, EXISTS(
            SELECT 1 FROM order_outbox WHERE orderId = orders.id
        ) AS queued
        FROM orders
        WHERE id NOT IN ('PED-1046', 'PED-1047', 'PED-1048')
            AND (cachedForRole = :role OR (cachedForRole IS NULL AND :role = 'SELLER'))
        ORDER BY createdAtEpochMillis DESC
        """
    )
    fun observeConnectedOrders(role: String): Flow<List<ConnectedOrderWithLines>>

    @Transaction
    @Query("SELECT * FROM orders WHERE id = :orderId")
    suspend fun orderById(orderId: String): OrderWithLines?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOrder(order: OrderRecord): Long

    @Upsert
    suspend fun upsertOrder(order: OrderRecord)

    @Insert
    suspend fun insertLines(lines: List<OrderLineRecord>)

    @Query("DELETE FROM order_lines WHERE orderId = :id")
    suspend fun deleteOrderLines(id: String)

    @Query(
        """
        DELETE FROM order_lines
        WHERE orderId IN (
            SELECT id FROM orders WHERE cachedForRole IS NOT NULL
                AND NOT EXISTS (SELECT 1 FROM order_outbox WHERE orderId = orders.id)
        )
        """
    )
    suspend fun clearCachedOrderLines()

    @Query(
        """
        DELETE FROM orders WHERE cachedForRole IS NOT NULL
            AND NOT EXISTS (SELECT 1 FROM order_outbox WHERE orderId = orders.id)
        """
    )
    suspend fun clearCachedOrders()

    @Query(
        """
        UPDATE orders SET status = :status
        WHERE id = :id AND cachedForRole = :role
            AND NOT EXISTS (SELECT 1 FROM order_outbox WHERE orderId = orders.id)
        """
    )
    suspend fun cacheDecision(id: String, role: String, status: String)

    @Insert
    suspend fun enqueueOrder(record: OutboxRecord)

    @Query("SELECT * FROM order_outbox WHERE errorMessage IS NOT NULL")
    fun observeOutboxErrors(): Flow<List<OutboxRecord>>

    @Query("SELECT orderId FROM order_outbox")
    suspend fun outboxIds(): List<String>

    @Query("SELECT orderId FROM order_outbox WHERE errorMessage IS NULL ORDER BY orderId")
    suspend fun pendingOrderIds(): List<String>

    @Transaction
    @Query(
        """
        SELECT orders.* FROM orders
        JOIN order_outbox ON order_outbox.orderId = orders.id
        WHERE orders.id = :id AND order_outbox.errorMessage IS NULL
        """
    )
    suspend fun outboxOrder(id: String): OrderWithLines?

    @Query("UPDATE order_outbox SET errorMessage = :message WHERE orderId = :id")
    suspend fun setOutboxError(id: String, message: String?)

    @Query("DELETE FROM order_outbox WHERE orderId = :id")
    suspend fun deleteOutboxOrder(id: String): Int

    @Query("UPDATE orders SET pendingSync = 0 WHERE id = :id")
    suspend fun clearPendingSync(id: String)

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
