package com.campostock.data.repository

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.campostock.data.local.CampoStockDao
import com.campostock.data.local.CampoStockDatabase
import com.campostock.data.local.ProductRecord
import com.campostock.domain.model.Customer
import com.campostock.domain.model.Order
import com.campostock.domain.model.OrderLine
import com.campostock.domain.model.OrderStatus
import com.campostock.domain.model.OrderWriteResult
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomOrdersRepositoryTest {
    private lateinit var database: CampoStockDatabase
    private lateinit var dao: CampoStockDao
    private lateinit var orders: RoomOrdersRepository

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, CampoStockDatabase::class.java).build()
        dao = database.dao()
        orders = RoomOrdersRepository(database)
        runBlocking {
            dao.insertProducts(listOf(product("SKU-001", 10), product("SKU-002", 5)))
        }
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun saveOrderLeavesStockUnchanged() = runBlocking {
        val order = pendingOrder(line("SKU-001", 3))

        assertEquals(OrderWriteResult.Success, orders.saveOrder(order))

        assertEquals(10, dao.stockBySku("SKU-001"))
        assertEquals(order, storedOrder())
    }

    @Test
    fun concurrentApprovalsDeductStockOnlyOnce() = runBlocking {
        val order = pendingOrder(line("SKU-001", 3))
        assertEquals(OrderWriteResult.Success, orders.saveOrder(order))

        val results = listOf(
            async { orders.updateStatus(order.id, OrderStatus.APPROVED) },
            async { orders.updateStatus(order.id, OrderStatus.APPROVED) }
        ).awaitAll()

        assertEquals(
            setOf(OrderWriteResult.Success, OrderWriteResult.NoLongerPending),
            results.toSet()
        )
        assertEquals(7, dao.stockBySku("SKU-001"))
        assertEquals(OrderStatus.APPROVED, storedOrder().status)
        assertTrue(storedOrder().pendingSync)
    }

    @Test
    fun rejectOrderLeavesStockUnchanged() = runBlocking {
        val order = pendingOrder(line("SKU-001", 3))
        assertEquals(OrderWriteResult.Success, orders.saveOrder(order))

        assertEquals(OrderWriteResult.Success, orders.updateStatus(order.id, OrderStatus.REJECTED))

        assertEquals(10, dao.stockBySku("SKU-001"))
        assertEquals(OrderStatus.REJECTED, storedOrder().status)
        assertTrue(storedOrder().pendingSync)
    }

    @Test
    fun approvalWithInsufficientStockLeavesEveryLineAndOrderUnchanged() = runBlocking {
        val order = pendingOrder(line("SKU-001", 3), line("SKU-002", 4))
        assertEquals(OrderWriteResult.Success, orders.saveOrder(order))
        dao.adjustStock("SKU-002", -4)

        assertEquals(
            OrderWriteResult.InsufficientStock("SKU-002", 1),
            orders.updateStatus(order.id, OrderStatus.APPROVED)
        )

        assertEquals(10, dao.stockBySku("SKU-001"))
        assertEquals(1, dao.stockBySku("SKU-002"))
        assertEquals(OrderStatus.PENDING_APPROVAL, storedOrder().status)
    }

    @Test
    fun duplicateIdDoesNotReplaceOrderOrLines() = runBlocking {
        val original = pendingOrder(line("SKU-001", 3))
        val duplicate = pendingOrder(line("SKU-002", 2))
        assertEquals(OrderWriteResult.Success, orders.saveOrder(original))

        assertEquals(OrderWriteResult.AlreadyExists, orders.saveOrder(duplicate))

        assertEquals(original, storedOrder())
    }

    @Test
    fun saveOrderChecksTotalQuantityAcrossDuplicateSkuLines() = runBlocking {
        val order = pendingOrder(line("SKU-002", 3), line("SKU-002", 3))

        assertEquals(OrderWriteResult.InsufficientStock("SKU-002", 5), orders.saveOrder(order))

        assertTrue(orders.observeOrders().first().isEmpty())
        assertEquals(5, dao.stockBySku("SKU-002"))
    }

    private suspend fun storedOrder() = orders.observeOrders().first().single()

    private fun pendingOrder(vararg lines: OrderLine) = Order(
        id = "PED-001",
        customer = Customer("CLI-001", "Cliente", "20123456789", "Dirección", "Lima", "987654321"),
        sellerName = "Vendedor",
        createdAtEpochMillis = 1L,
        status = OrderStatus.PENDING_APPROVAL,
        lines = lines.toList(),
        totalInCents = lines.sumOf { it.quantity * it.unitPriceInCents },
        pendingSync = false
    )

    private fun line(sku: String, quantity: Int) = OrderLine(sku, "Producto $sku", quantity, 100)

    private fun product(sku: String, stock: Int) = ProductRecord(
        sku = sku,
        name = "Producto $sku",
        description = "",
        category = "",
        unit = "Unidad",
        priceInCents = 100,
        stock = stock,
        warehouse = "Lima",
        emoji = ""
    )
}
