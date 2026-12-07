package com.campostock.data

import android.content.Context
import androidx.room.withTransaction
import com.campostock.data.local.CampoStockDatabase
import com.campostock.data.local.CustomerRecord
import com.campostock.data.local.toDomain
import com.campostock.data.local.toRecord
import com.campostock.data.repository.RoomInventoryRepository
import com.campostock.data.repository.RoomOrdersRepository
import com.campostock.domain.model.Customer
import com.campostock.domain.model.Order
import com.campostock.domain.model.OrderStatus
import com.campostock.domain.model.Product
import com.campostock.domain.model.UserRole
import com.campostock.domain.repository.InventoryRepository
import com.campostock.domain.repository.OrdersRepository
import com.campostock.domain.sync.WorkspaceSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class CampoStockLocalData(
    context: Context,
    databaseName: String = "campostock.db",
    private val connectedRole: UserRole? = null
) : AutoCloseable {
    private val database = CampoStockDatabase.create(
        context,
        databaseName,
        multiInstanceInvalidation = connectedRole != null
    )
    private val dao = database.dao()
    private val inventory = RoomInventoryRepository(database, connected = connectedRole != null)
    private val orders = RoomOrdersRepository(database, connectedRole)

    val inventoryRepository: InventoryRepository get() = inventory
    val ordersRepository: OrdersRepository get() = orders

    val customers: Flow<List<Customer>> =
        dao.observeCustomers().map { records -> records.map(CustomerRecord::toDomain) }

    val outboxErrors: Flow<Map<String, String>> = dao.observeOutboxErrors().map { records ->
        records.associate { it.orderId to checkNotNull(it.errorMessage) }
    }

    suspend fun seedDemoData() {
        if (connectedRole != null) return
        inventory.seedIfEmpty()
        orders.seedIfEmpty()
    }

    suspend fun pendingOrderIds(): List<String> = dao.pendingOrderIds()

    suspend fun outboxOrder(id: String): Order? =
        dao.outboxOrder(id)?.let { it.order.toDomain(it.lines) }

    suspend fun markOutboxFailed(id: String, message: String) {
        dao.setOutboxError(id, message)
    }

    suspend fun retryOutbox(id: String) {
        dao.setOutboxError(id, null)
    }

    suspend fun acknowledgeOutbox(id: String) {
        database.withTransaction<Unit> {
            if (dao.deleteOutboxOrder(id) == 1) dao.clearPendingSync(id)
        }
    }

    suspend fun applySnapshot(snapshot: WorkspaceSnapshot) {
        val role = checkNotNull(connectedRole)
        database.withTransaction {
            dao.clearProducts()
            dao.upsertProducts(snapshot.products.map(Product::toRecord))
            dao.clearCustomers()
            dao.upsertCustomers(snapshot.customers.map(Customer::toRecord))

            val queuedOrderIds = dao.outboxIds().toHashSet()
            dao.clearCachedOrderLines()
            dao.clearCachedOrders()
            for (order in snapshot.orders) {
                if (order.id in queuedOrderIds) continue
                dao.deleteOrderLines(order.id)
                dao.upsertOrder(order.copy(pendingSync = false).toRecord(role))
                dao.insertLines(order.lines.map { it.toRecord(order.id) })
            }
        }
    }

    suspend fun updateCachedProduct(product: Product) {
        checkNotNull(connectedRole)
        dao.upsertProducts(listOf(product.toRecord()))
    }

    suspend fun cacheDecision(orderId: String, status: OrderStatus) {
        check(connectedRole == UserRole.SUPERVISOR)
        require(status == OrderStatus.APPROVED || status == OrderStatus.REJECTED)
        dao.cacheDecision(orderId, UserRole.SUPERVISOR.name, status.name)
    }

    override fun close() {
        database.close()
    }
}
