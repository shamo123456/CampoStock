package com.campostock.domain.usecase

import com.campostock.domain.model.Customer
import com.campostock.domain.model.Order
import com.campostock.domain.model.OrderLine
import com.campostock.domain.model.OrderStatus
import com.campostock.domain.model.OrderWriteResult
import com.campostock.domain.model.Product
import com.campostock.domain.repository.InventoryRepository
import com.campostock.domain.repository.OrdersRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class ReadUseCasesTest {
    private val product = Product(
        sku = "SKU-1",
        name = "Aceite de oliva",
        description = "Botella de 1 L",
        category = "Abarrotes",
        unit = "unidad",
        priceInCents = 2500,
        stock = 10,
        warehouse = "Almacén central",
        emoji = ""
    )

    @Test
    fun searchTrimsWhitespaceAndReturnsRepositoryResults() = runBlocking {
        val results = listOf(product)
        val repository = InventoryRepositoryStub { query ->
            assertEquals("aceite de oliva", query)
            results
        }

        assertEquals(results, SearchProductsUseCase(repository)("\t aceite de oliva  \n"))
    }

    @Test
    fun searchForwardsAWhitespaceOnlyQueryAsEmpty() = runBlocking {
        val queries = mutableListOf<String>()
        val repository = InventoryRepositoryStub { query ->
            queries.add(query)
            emptyList()
        }

        assertEquals(emptyList<Product>(), SearchProductsUseCase(repository)("  \t\n"))
        assertEquals(listOf(""), queries)
    }

    @Test
    fun searchPropagatesRepositoryFailures() {
        val failure = IllegalStateException("Cannot search products")
        val repository = InventoryRepositoryStub { throw failure }

        val thrown = assertThrows(IllegalStateException::class.java) {
            runBlocking { SearchProductsUseCase(repository)("aceite") }
        }

        assertSame(failure, thrown)
    }

    @Test
    fun observeProductsEmitsInventoryUpdates() = runBlocking {
        val initialProducts = listOf(product)
        val updatedProducts = listOf(product.copy(stock = 3))
        val repository = InventoryRepositoryStub(
            products = flowOf(emptyList(), initialProducts, updatedProducts)
        )

        assertEquals(
            listOf(emptyList(), initialProducts, updatedProducts),
            ObserveProductsUseCase(repository)().toList()
        )
    }

    @Test
    fun observeProductsPropagatesRepositoryFailures() {
        val failure = IllegalStateException("Cannot observe products")
        val repository = InventoryRepositoryStub(products = flow { throw failure })

        val thrown = assertThrows(IllegalStateException::class.java) {
            runBlocking { ObserveProductsUseCase(repository)().first() }
        }

        assertSame(failure, thrown)
    }

    @Test
    fun observeOrdersEmitsOrderUpdates() = runBlocking {
        val order = Order(
            id = "PED-1",
            customer = Customer("cliente-1", "Bodega Norte", "", "", "", ""),
            sellerName = "Vendedor demo",
            createdAtEpochMillis = 1_800_000_000_000L,
            status = OrderStatus.PENDING_APPROVAL,
            lines = listOf(OrderLine(product.sku, product.name, 2, product.priceInCents)),
            totalInCents = 2 * product.priceInCents,
            pendingSync = true
        )
        val pending = listOf(order)
        val approved = listOf(order.copy(status = OrderStatus.APPROVED))
        val repository = OrdersRepositoryStub(flowOf(emptyList(), pending, approved))

        assertEquals(
            listOf(emptyList(), pending, approved),
            ObserveOrdersUseCase(repository)().toList()
        )
    }

    @Test
    fun observeOrdersPropagatesRepositoryFailures() {
        val failure = IllegalStateException("Cannot observe orders")
        val repository = OrdersRepositoryStub(flow { throw failure })

        val thrown = assertThrows(IllegalStateException::class.java) {
            runBlocking { ObserveOrdersUseCase(repository)().first() }
        }

        assertSame(failure, thrown)
    }
}

private class InventoryRepositoryStub(
    private val products: Flow<List<Product>> = emptyFlow(),
    private val search: suspend (String) -> List<Product> = { error("Unexpected product search") }
) : InventoryRepository {
    override fun observeProducts(): Flow<List<Product>> = products

    override suspend fun searchProducts(query: String): List<Product> = search(query)

    override suspend fun adjustStock(sku: String, difference: Int) {
        error("Unexpected stock adjustment")
    }
}

private class OrdersRepositoryStub(private val orders: Flow<List<Order>>) : OrdersRepository {
    override fun observeOrders(): Flow<List<Order>> = orders

    override suspend fun saveOrder(order: Order): OrderWriteResult = error("Unexpected order save")

    override suspend fun updateStatus(orderId: String, status: OrderStatus): OrderWriteResult =
        error("Unexpected order status change")
}
