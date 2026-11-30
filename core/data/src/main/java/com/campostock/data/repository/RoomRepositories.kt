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
        if (dao.productCount() == 0) dao.insertProducts(demoProducts)
    }
}

class RoomOrdersRepository(private val database: CampoStockDatabase) : OrdersRepository {
    private val dao = database.dao()

    suspend fun seedIfEmpty() {
        if (dao.orderCount() > 0) return
        listOf(
            demoOrder(
                "PED-1048",
                "Bodega San Martín",
                "20123456789",
                "Jr. Unión 430",
                "Cercado de Lima",
                "987654321",
                "Ana Rivera",
                OrderStatus.PENDING_APPROVAL,
                48650,
                6,
                true
            ),
            demoOrder(
                "PED-1047",
                "Minimarket El Sol",
                "20456789012",
                "Av. Brasil 1220",
                "Pueblo Libre",
                "987123456",
                "Alex Rivera",
                OrderStatus.APPROVED,
                32800,
                4,
                false
            ),
            demoOrder(
                "PED-1046",
                "Comercial Rivera",
                "20678901234",
                "Av. Próceres 480",
                "San Juan de Lurigancho",
                "986123456",
                "Alex Rivera",
                OrderStatus.IN_TRANSIT,
                124590,
                9,
                false
            )
        ).forEach { saveOrder(it) }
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
                lines = row.lines.map {
                    OrderLine(it.sku, it.productName, it.quantity, it.unitPriceInCents)
                },
                totalInCents = record.totalInCents,
                pendingSync = record.pendingSync
            )
        }
    }

    override suspend fun saveOrder(order: Order) {
        database.withTransaction {
            dao.insertOrder(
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
            dao.deleteLines(order.id)
            dao.insertLines(
                order.lines.map {
                    OrderLineRecord(
                        orderId = order.id,
                        sku = it.sku,
                        productName = it.productName,
                        quantity = it.quantity,
                        unitPriceInCents = it.unitPriceInCents
                    )
                }
            )
        }
    }

    override suspend fun updateStatus(orderId: String, status: OrderStatus) =
        dao.updateOrderStatus(orderId, status.name)
}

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

private fun demoOrder(
    id: String,
    customerName: String,
    taxId: String,
    address: String,
    district: String,
    phone: String,
    seller: String,
    status: OrderStatus,
    total: Long,
    quantity: Int,
    pendingSync: Boolean
) = Order(
    id = id,
    customer = Customer(id, customerName, taxId, address, district, phone),
    sellerName = seller,
    createdAtEpochMillis = System.currentTimeMillis() - (id.takeLast(2).toLong() * 60 * 60 * 1000),
    status = status,
    lines = listOf(OrderLine("BEB-001", "Agua mineral 625 ml", quantity, 1850)),
    totalInCents = total,
    pendingSync = pendingSync
)
