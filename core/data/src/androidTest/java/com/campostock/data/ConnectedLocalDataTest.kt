package com.campostock.data

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.campostock.domain.model.Customer
import com.campostock.domain.model.Order
import com.campostock.domain.model.OrderLine
import com.campostock.domain.model.OrderStatus
import com.campostock.domain.model.OrderWriteResult
import com.campostock.domain.model.Product
import com.campostock.domain.model.UserRole
import com.campostock.domain.sync.WorkspaceSnapshot
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ConnectedLocalDataTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val databaseName = "campostock-test-${UUID.randomUUID()}.db"

    @After
    fun removeTestDatabase() {
        context.deleteDatabase(databaseName)
    }

    @Test
    fun queuedOrderSurvivesRefreshAndOnlyAcknowledgementClearsIt() = runBlocking {
        open(UserRole.SELLER).use { local ->
            val pending = order()
            local.applySnapshot(snapshot())
            assertEquals(OrderWriteResult.Success, local.ordersRepository.saveOrder(pending))
            assertEquals(listOf(pending.id), local.pendingOrderIds())
            assertTrue(local.ordersRepository.observeOrders().first().single().pendingSync)

            val approved = pending.copy(status = OrderStatus.APPROVED)
            local.applySnapshot(snapshot(stock = 7, orders = listOf(approved)))
            assertEquals(OrderStatus.PENDING_APPROVAL, local.outboxOrder(pending.id)?.status)
            assertEquals(
                OrderStatus.PENDING_APPROVAL,
                local.ordersRepository.observeOrders().first().single().status
            )

            local.acknowledgeOutbox(pending.id)
            assertTrue(local.pendingOrderIds().isEmpty())
            assertFalse(local.ordersRepository.observeOrders().first().single().pendingSync)

            local.applySnapshot(snapshot(stock = 7, orders = listOf(approved)))
            assertEquals(
                OrderStatus.APPROVED,
                local.ordersRepository.observeOrders().first().single().status
            )
            assertEquals(7, local.inventoryRepository.observeProducts().first().single().stock)
        }
    }

    @Test
    fun permanentFailureRemainsVisibleAndCanBeExplicitlyRetried() = runBlocking {
        val pending = order()
        open(UserRole.SELLER).use { local ->
            local.applySnapshot(snapshot())
            assertEquals(OrderWriteResult.Success, local.ordersRepository.saveOrder(pending))
            local.markOutboxFailed(pending.id, "Stock insuficiente")
        }

        open(UserRole.SELLER).use { local ->
            assertEquals(mapOf(pending.id to "Stock insuficiente"), local.outboxErrors.first())
            assertTrue(local.pendingOrderIds().isEmpty())
            assertNull(local.outboxOrder(pending.id))

            local.retryOutbox(pending.id)
            assertTrue(local.outboxErrors.first().isEmpty())
            assertEquals(listOf(pending.id), local.pendingOrderIds())
            assertEquals(pending.id, local.outboxOrder(pending.id)?.id)
        }
    }

    @Test
    fun connectedSupervisorCannotChangeLocalOrderOrStockWithoutServerReceipt() = runBlocking {
        val pending = order()
        open(UserRole.SUPERVISOR).use { local ->
            local.seedDemoData()
            assertTrue(local.ordersRepository.observeOrders().first().isEmpty())
            assertTrue(local.inventoryRepository.observeProducts().first().isEmpty())

            local.applySnapshot(snapshot(orders = listOf(pending)))
            assertEquals(
                OrderWriteResult.Forbidden,
                local.ordersRepository.updateStatus(pending.id, OrderStatus.APPROVED)
            )
            local.inventoryRepository.adjustStock(product.sku, -1)
            assertEquals(
                OrderStatus.PENDING_APPROVAL,
                local.ordersRepository.observeOrders().first().single().status
            )
            assertEquals(10, local.inventoryRepository.observeProducts().first().single().stock)

            local.cacheDecision(pending.id, OrderStatus.APPROVED)
            assertEquals(
                OrderStatus.APPROVED,
                local.ordersRepository.observeOrders().first().single().status
            )
            assertEquals(10, local.inventoryRepository.observeProducts().first().single().stock)
            assertTrue(local.pendingOrderIds().isEmpty())
        }
    }

    @Test
    fun sellerOnlySeesOwnLocalQueueAfterRoleChange() = runBlocking {
        val ownOrder = order()
        open(UserRole.SELLER).use { local ->
            local.applySnapshot(snapshot())
            assertEquals(OrderWriteResult.Success, local.ordersRepository.saveOrder(ownOrder))
        }
        open(UserRole.SUPERVISOR).use { local ->
            val remoteOrder = order()
            local.applySnapshot(snapshot(orders = listOf(remoteOrder)))
            assertEquals(
                listOf(remoteOrder.id),
                local.ordersRepository.observeOrders().first().map(Order::id)
            )
        }
        open(UserRole.SELLER).use { local ->
            assertEquals(
                listOf(ownOrder.id),
                local.ordersRepository.observeOrders().first().map(Order::id)
            )
            assertEquals(listOf(ownOrder.id), local.pendingOrderIds())
        }
    }

    @Test
    fun migrationKeepsLegacyOrdersButOnlyNewWritesEnterTheQueue() = runBlocking {
        val legacyOrder = order()
        createVersionOneDatabase(legacyOrder.id)

        open(UserRole.SELLER).use { local ->
            val stored = local.ordersRepository.observeOrders().first().single()
            assertEquals(legacyOrder.id, stored.id)
            assertEquals(legacyOrder.lines, stored.lines)
            assertFalse(stored.pendingSync)
            assertTrue(local.pendingOrderIds().isEmpty())

            local.applySnapshot(snapshot())
            val newOrder = order()
            assertEquals(OrderWriteResult.Success, local.ordersRepository.saveOrder(newOrder))
            assertEquals(listOf(newOrder.id), local.pendingOrderIds())
            assertEquals(
                setOf(legacyOrder.id, newOrder.id),
                local.ordersRepository.observeOrders().first().map(Order::id).toSet()
            )
        }
    }

    private fun createVersionOneDatabase(orderId: String) {
        context.openOrCreateDatabase(databaseName, Context.MODE_PRIVATE, null).use { database ->
            database.execSQL(
                """
                CREATE TABLE products (
                    sku TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, description TEXT NOT NULL,
                    category TEXT NOT NULL, unit TEXT NOT NULL, priceInCents INTEGER NOT NULL,
                    stock INTEGER NOT NULL, warehouse TEXT NOT NULL, emoji TEXT NOT NULL
                )
                """.trimIndent()
            )
            database.execSQL(
                """
                CREATE TABLE orders (
                    id TEXT NOT NULL PRIMARY KEY, customerId TEXT NOT NULL,
                    customerName TEXT NOT NULL, customerTaxId TEXT NOT NULL,
                    customerAddress TEXT NOT NULL, customerDistrict TEXT NOT NULL,
                    customerPhone TEXT NOT NULL, sellerName TEXT NOT NULL,
                    createdAtEpochMillis INTEGER NOT NULL, status TEXT NOT NULL,
                    totalInCents INTEGER NOT NULL, pendingSync INTEGER NOT NULL
                )
                """.trimIndent()
            )
            database.execSQL(
                """
                CREATE TABLE order_lines (
                    lineId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, orderId TEXT NOT NULL,
                    sku TEXT NOT NULL, productName TEXT NOT NULL, quantity INTEGER NOT NULL,
                    unitPriceInCents INTEGER NOT NULL
                )
                """.trimIndent()
            )
            database.execSQL(
                "CREATE INDEX index_order_lines_orderId ON order_lines (orderId)"
            )
            for (id in listOf(orderId, "PED-1048")) {
                database.execSQL(
                    """
                    INSERT INTO orders VALUES (
                        ?, 'CLI-001', 'Cliente', '20123456789', 'Calle 1', 'Surco', '',
                        'Vendedor de prueba', 1800000000000, 'PENDING_APPROVAL', 300, 1
                    )
                    """.trimIndent(),
                    arrayOf(id)
                )
                database.execSQL(
                    """
                    INSERT INTO order_lines (orderId, sku, productName, quantity, unitPriceInCents)
                    VALUES (?, 'SKU-001', 'Producto de prueba', 3, 100)
                    """.trimIndent(),
                    arrayOf(id)
                )
            }
            database.version = 1
        }
    }

    private fun open(role: UserRole) = CampoStockLocalData(context, databaseName, role)

    private fun snapshot(stock: Int = 10, orders: List<Order> = emptyList()) = WorkspaceSnapshot(
        products = listOf(product.copy(stock = stock)),
        customers = listOf(customer),
        orders = orders
    )

    private fun order() = Order(
        id = "PED-${UUID.randomUUID()}",
        customer = customer,
        sellerName = "Vendedor de prueba",
        createdAtEpochMillis = 1_800_000_000_000,
        status = OrderStatus.PENDING_APPROVAL,
        lines = listOf(OrderLine(product.sku, product.name, 3, product.priceInCents)),
        totalInCents = 300,
        pendingSync = false
    )

    private val product = Product(
        sku = "SKU-001",
        name = "Producto de prueba",
        description = "",
        category = "Prueba",
        unit = "Unidad",
        priceInCents = 100,
        stock = 10,
        warehouse = "Lima",
        emoji = ""
    )

    private val customer = Customer("CLI-001", "Cliente", "20123456789", "Calle 1", "Surco", "")
}
