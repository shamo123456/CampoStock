package com.campostock.data.repository

import androidx.room.withTransaction
import com.campostock.data.local.CampoStockDatabase
import com.campostock.data.local.OrderLineRecord
import com.campostock.data.local.OrderRecord
import com.campostock.data.local.ProductRecord
import com.campostock.domain.model.Customer
import com.campostock.domain.model.Order
import com.campostock.domain.model.OrderLine
import com.campostock.domain.model.OrderStatus
import com.campostock.domain.model.OrderWriteResult
import com.campostock.domain.model.Product
import com.campostock.domain.repository.InventoryRepository
import com.campostock.domain.repository.OrdersRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomInventoryRepository(private val database: CampoStockDatabase) : InventoryRepository {
    private val dao = database.dao()

    override fun observeProducts(): Flow<List<Product>> = dao.observeProducts().map { rows ->
        rows.map { it.toDomain() }
    }

    override suspend fun searchProducts(query: String): List<Product> =
        dao.searchProducts(query).map {
            it.toDomain()
        }

    override suspend fun adjustStock(sku: String, difference: Int) =
        dao.adjustStock(sku, difference)

    suspend fun seedIfEmpty() {
        database.withTransaction {
            if (dao.productCount() == 0) dao.insertProducts(demoProducts)
        }
    }
}

class RoomOrdersRepository(private val database: CampoStockDatabase) : OrdersRepository {
    private val dao = database.dao()

    suspend fun seedIfEmpty() {
        database.withTransaction {
            if (dao.orderCount() == 0) {
                demoOrders().forEach { order -> check(insertOrder(order)) }
            }
        }
    }

    override fun observeOrders(): Flow<List<Order>> = dao.observeOrders().map { rows ->
        rows.map { row ->
            val record = row.order
            Order(
                id = record.id,
                customer =
                Customer(
                    record.customerId,
                    record.customerName,
                    record.customerTaxId,
                    record.customerAddress,
                    record.customerDistrict,
                    record.customerPhone
                ),
                sellerName = record.sellerName,
                createdAtEpochMillis = record.createdAtEpochMillis,
                status = OrderStatus.valueOf(record.status),
                lines = row.lines.map(OrderLineRecord::toDomain),
                totalInCents = record.totalInCents,
                pendingSync = record.pendingSync
            )
        }
    }

    override suspend fun saveOrder(order: Order): OrderWriteResult = database.withTransaction {
        if (order.id.isBlank() || order.status != OrderStatus.PENDING_APPROVAL) {
            return@withTransaction OrderWriteResult.InvalidOrder
        }
        val quantities = order.lines.requestedQuantities()
            ?: return@withTransaction OrderWriteResult.InvalidOrder
        val unavailable = findInsufficientStock(quantities)
        if (unavailable != null) return@withTransaction unavailable

        if (insertOrder(order)) OrderWriteResult.Success else OrderWriteResult.AlreadyExists
    }

    override suspend fun updateStatus(orderId: String, status: OrderStatus): OrderWriteResult =
        database.withTransaction {
            if (status != OrderStatus.APPROVED && status != OrderStatus.REJECTED) {
                return@withTransaction OrderWriteResult.InvalidOrder
            }
            val order = dao.orderById(orderId)
                ?: return@withTransaction OrderWriteResult.NoLongerPending
            val pendingStatus = OrderStatus.PENDING_APPROVAL.name
            if (order.order.status != pendingStatus) {
                return@withTransaction OrderWriteResult.NoLongerPending
            }

            if (status == OrderStatus.APPROVED) {
                val quantities = order.lines.map(OrderLineRecord::toDomain).requestedQuantities()
                    ?: return@withTransaction OrderWriteResult.InvalidOrder
                val unavailable = findInsufficientStock(quantities)
                if (unavailable != null) return@withTransaction unavailable

                for ((sku, quantity) in quantities) {
                    check(dao.deductStock(sku, quantity.toInt()) == 1)
                }
            }

            check(dao.updateOrderStatus(orderId, pendingStatus, status.name) == 1)
            OrderWriteResult.Success
        }

    private suspend fun findInsufficientStock(
        quantities: Map<String, Long>
    ): OrderWriteResult.InsufficientStock? {
        for ((sku, quantity) in quantities) {
            val available = dao.stockBySku(sku) ?: 0
            if (quantity > available) return OrderWriteResult.InsufficientStock(sku, available)
        }
        return null
    }

    private suspend fun insertOrder(order: Order): Boolean {
        val rowId = dao.insertOrder(
            OrderRecord(
                id = order.id,
                customerId = order.customer.id,
                customerName = order.customer.name,
                customerTaxId = order.customer.taxId,
                customerAddress = order.customer.address,
                customerDistrict = order.customer.district,
                customerPhone = order.customer.phone,
                sellerName = order.sellerName,
                createdAtEpochMillis = order.createdAtEpochMillis,
                status = order.status.name,
                totalInCents = order.totalInCents,
                pendingSync = order.pendingSync
            )
        )
        if (rowId == -1L) return false

        dao.insertLines(
            order.lines.map { line ->
                OrderLineRecord(
                    orderId = order.id,
                    sku = line.sku,
                    productName = line.productName,
                    quantity = line.quantity,
                    unitPriceInCents = line.unitPriceInCents
                )
            }
        )
        return true
    }
}

private fun List<OrderLine>.requestedQuantities(): Map<String, Long>? {
    if (isEmpty() || any { it.sku.isBlank() || it.quantity <= 0 }) return null
    return groupingBy(OrderLine::sku).fold(0L) { total, line -> total + line.quantity }
}

private fun OrderLineRecord.toDomain() = OrderLine(sku, productName, quantity, unitPriceInCents)

private fun ProductRecord.toDomain() =
    Product(sku, name, description, category, unit, priceInCents, stock, warehouse, emoji)

private val demoProducts =
    listOf(
        ProductRecord(
            "BEB-001",
            "Agua mineral 625 ml",
            "Agua sin gas, botella personal",
            "Bebidas",
            "Pack x 12",
            1850,
            84,
            "Almacén Lima Centro",
            "💧"
        ),
        ProductRecord(
            "BEB-014",
            "Jugo de naranja 1 L",
            "Jugo de naranja en caja",
            "Bebidas",
            "Caja x 6",
            3200,
            16,
            "Almacén Lima Centro",
            "🍊"
        ),
        ProductRecord(
            "ABA-021",
            "Arroz extra 5 kg",
            "Arroz extra seleccionado",
            "Abarrotes",
            "Bolsa",
            2490,
            42,
            "Almacén Lima Norte",
            "🌾"
        ),
        ProductRecord(
            "LIM-008",
            "Detergente limón 900 g",
            "Detergente en polvo",
            "Limpieza",
            "Unidad",
            1240,
            28,
            "Almacén Lima Centro",
            "🧼"
        ),
        ProductRecord(
            "BEB-032",
            "Gaseosa cola 3 L",
            "Bebida gasificada familiar",
            "Bebidas",
            "Pack x 4",
            3650,
            55,
            "Almacén Lima Norte",
            "🥤"
        ),
        ProductRecord(
            "ABA-042",
            "Aceite vegetal 1 L",
            "Aceite vegetal premium",
            "Abarrotes",
            "Caja x 12",
            8950,
            7,
            "Almacén Lima Centro",
            "🫒"
        )
    )

private fun demoOrders() = listOf(
    demoOrder(
        "PED-1048",
        "CLI-001",
        "Bodega San Martín",
        "20123456789",
        "Jr. Unión 430",
        "Cercado de Lima",
        "987654321",
        "Ana Rivera",
        OrderStatus.PENDING_APPROVAL,
        6,
        true
    ),
    demoOrder(
        "PED-1047",
        "CLI-002",
        "Minimarket El Sol",
        "20456789012",
        "Av. Brasil 1220",
        "Pueblo Libre",
        "987123456",
        "Alex Rivera",
        OrderStatus.APPROVED,
        4,
        false
    ),
    demoOrder(
        "PED-1046",
        "CLI-003",
        "Comercial Rivera",
        "20678901234",
        "Av. Próceres 480",
        "San Juan de Lurigancho",
        "986123456",
        "Alex Rivera",
        OrderStatus.IN_TRANSIT,
        9,
        false
    )
)

private fun demoOrder(
    id: String,
    customerId: String,
    customerName: String,
    taxId: String,
    address: String,
    district: String,
    phone: String,
    seller: String,
    status: OrderStatus,
    quantity: Int,
    pendingSync: Boolean
): Order {
    val line = OrderLine("BEB-001", "Agua mineral 625 ml", quantity, 1850)
    val hoursSinceCreation = id.takeLast(2).toLong()
    return Order(
        id = id,
        customer = Customer(customerId, customerName, taxId, address, district, phone),
        sellerName = seller,
        createdAtEpochMillis = System.currentTimeMillis() - hoursSinceCreation * 60 * 60 * 1000,
        status = status,
        lines = listOf(line),
        totalInCents = line.quantity * line.unitPriceInCents,
        pendingSync = pendingSync
    )
}
