package com.campostock.feature.orders

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.campostock.domain.model.Customer
import com.campostock.domain.model.Order
import com.campostock.domain.model.OrderLine
import com.campostock.domain.model.OrderStatus
import com.campostock.domain.model.OrderWriteResult
import com.campostock.domain.model.Product
import com.campostock.domain.model.UserRole
import com.campostock.domain.repository.InventoryRepository
import com.campostock.domain.repository.OrdersRepository
import com.campostock.domain.sync.WorkspaceFailure
import com.campostock.domain.sync.WorkspaceRequestException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OrdersViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val viewModelStore = ViewModelStore()
    private val product = Product(
        sku = "SKU-1",
        name = "Semillas",
        description = "Semillas para huerto",
        category = "Semillas",
        unit = "Bolsa",
        priceInCents = 1500,
        stock = 2,
        warehouse = "Central",
        emoji = ""
    )
    private val customer = Customer("CLI-1", "Bodega de prueba", "", "", "", "")
    private val inventory = FakeInventoryRepository(product)
    private val orders = FakeOrdersRepository()
    private var seedCount = 0
    private var closeCount = 0

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun localWorkspaceSeedsAndObservesRepositoriesAndClosesDatabase() = runTest {
        val viewModel = createViewModel()
        runCurrent()
        assertEquals(1, seedCount)
        assertEquals(listOf(product), viewModel.products.value)

        val updatedProduct = product.copy(stock = 5)
        inventory.products.value = listOf(updatedProduct)
        viewModel.addToCart(product)
        viewModel.submitOrder(customer)
        runCurrent()

        assertEquals(listOf(updatedProduct), viewModel.products.value)
        assertEquals(orders.submitted, viewModel.orders.value)
        assertEquals(1, viewModel.orders.value.size)
        viewModelStore.clear()
        assertEquals(1, closeCount)
    }

    @Test
    fun cartUsesCurrentStockAndRespectsRoleChanges() = runTest {
        val viewModel = createViewModel()
        val updatedProduct = product.copy(stock = 1)
        inventory.products.value = listOf(updatedProduct)
        runCurrent()

        viewModel.addToCart(product)
        assertEquals(OrdersViewModel.CartLine(updatedProduct, 1), viewModel.cart.value[product.sku])

        viewModel.updateCartQuantity(product.sku, 2)
        assertEquals(1, viewModel.cart.value[product.sku]?.quantity)
        assertEquals(
            OrdersViewModel.OrderEvent.Message("No hay más unidades disponibles de Semillas."),
            viewModel.nextEvent()
        )

        viewModel.selectRole(UserRole.ADMIN)
        viewModel.updateCartQuantity(product.sku, 0)
        viewModel.submitOrder(customer)
        runCurrent()
        assertEquals(1, viewModel.cart.value[product.sku]?.quantity)
        assertTrue(orders.submitted.isEmpty())
        assertEquals(
            OrdersViewModel.OrderEvent.Message("Tu rol actual no permite esta operación."),
            viewModel.nextEvent()
        )

        viewModel.selectRole(UserRole.SELLER)
        viewModel.updateCartQuantity(product.sku, 0)
        assertTrue(viewModel.cart.value.isEmpty())
    }

    @Test
    fun sellerSavesOnePendingOrderAndCartClearsAfterPersistence() = runTest {
        val completion = CompletableDeferred<OrderWriteResult>()
        orders.saveResult = { completion.await() }
        val viewModel = createViewModel()
        runCurrent()
        viewModel.addToCart(product)
        viewModel.addToCart(product)
        viewModel.submitOrder(customer)
        viewModel.submitOrder(customer)
        viewModel.updateCartQuantity(product.sku, 0)
        runCurrent()

        val order = orders.submitted.single()
        assertEquals(customer, order.customer)
        assertEquals("Alex Rivera", order.sellerName)
        assertEquals(OrderStatus.PENDING_APPROVAL, order.status)
        assertEquals(listOf(OrderLine(product.sku, product.name, 2, 1500)), order.lines)
        assertEquals(3000L, order.totalInCents)
        assertTrue(order.pendingSync)
        assertTrue(viewModel.orderActions.value.saving)
        assertEquals(2, viewModel.cart.value[product.sku]?.quantity)

        completion.complete(OrderWriteResult.Success)
        runCurrent()
        assertFalse(viewModel.orderActions.value.saving)
        assertTrue(viewModel.cart.value.isEmpty())
        assertEquals(OrdersViewModel.OrderEvent.Saved, viewModel.nextEvent())
    }

    @Test
    fun stockFailurePreservesCartAndAllowsAnotherAttempt() = runTest {
        orders.saveResult = { OrderWriteResult.InsufficientStock(product.sku, 1) }
        val viewModel = createViewModel()
        runCurrent()
        viewModel.addToCart(product)
        viewModel.addToCart(product)
        viewModel.submitOrder(customer)
        runCurrent()

        assertFalse(viewModel.orderActions.value.saving)
        assertEquals(2, viewModel.cart.value[product.sku]?.quantity)
        assertTrue(viewModel.orders.value.isEmpty())
        assertEquals(
            OrdersViewModel.OrderEvent.Message("Stock insuficiente para SKU-1 (1 disponibles)."),
            viewModel.nextEvent()
        )

        orders.saveResult = { OrderWriteResult.Success }
        viewModel.updateCartQuantity(product.sku, 1)
        viewModel.submitOrder(customer)
        runCurrent()
        assertEquals(OrdersViewModel.OrderEvent.Saved, viewModel.nextEvent())
        assertEquals(1, orders.submitted.last().lines.single().quantity)
    }

    @Test
    fun connectedSellerCanRetryUploadAfterSchedulingFails() = runTest {
        val workspace = FakeOrderWorkspace()
        workspace.customers.value = listOf(customer)
        workspace.scheduleFailure = IllegalStateException("Scheduling failed")
        val viewModel = createViewModel(workspace = workspace)
        runCurrent()
        assertEquals(0, seedCount)
        assertEquals(1, workspace.schedulePendingCount)
        assertEquals(1, workspace.refreshCount)
        val customers = withTimeout(1_000) { viewModel.customers.first { it.isNotEmpty() } }
        assertEquals(listOf(customer), customers)

        viewModel.addToCart(product)
        viewModel.submitOrder(customer)
        runCurrent()
        val orderId = orders.submitted.single().id
        assertEquals(listOf(orderId), workspace.scheduled)
        assertTrue(viewModel.cart.value.isEmpty())
        assertEquals(OrdersViewModel.OrderEvent.Saved, viewModel.nextEvent())
        assertEquals(
            OrdersViewModel.OrderEvent.Message("Puedes reanudar el envío desde Actualizar."),
            viewModel.nextEvent()
        )

        viewModel.selectRole(UserRole.SUPERVISOR)
        viewModel.retryUpload(orderId)
        runCurrent()
        assertEquals(UserRole.SELLER, viewModel.role.value)
        assertEquals(listOf(orderId), workspace.retries)
    }

    @Test
    fun connectedSupervisorRefreshesAfterDecisionAndConflict() = runTest {
        val workspace = FakeOrderWorkspace()
        val viewModel = createViewModel(UserRole.SUPERVISOR, workspace)
        runCurrent()
        assertEquals(1, workspace.refreshCount)

        viewModel.retryUpload("PED-1")
        viewModel.adjustStock(product.sku, 1)
        viewModel.updateOrderStatus("PED-1", OrderStatus.APPROVED)
        viewModel.updateOrderStatus("PED-1", OrderStatus.APPROVED)
        assertEquals(setOf("PED-1"), viewModel.orderActions.value.decidingOrderIds)
        runCurrent()
        assertTrue(viewModel.orderActions.value.decidingOrderIds.isEmpty())
        assertTrue(workspace.retries.isEmpty())
        assertTrue(workspace.adjustments.isEmpty())
        assertEquals(listOf("PED-1" to OrderStatus.APPROVED), workspace.decisions)
        assertEquals(2, workspace.refreshCount)
        assertEquals(
            OrdersViewModel.OrderEvent.Message("Pedido aprobado. Se descontó el stock."),
            viewModel.nextEvent()
        )

        workspace.decisionFailure = WorkspaceRequestException(WorkspaceFailure.CONFLICT)
        viewModel.updateOrderStatus("PED-2", OrderStatus.REJECTED)
        runCurrent()
        assertEquals(3, workspace.refreshCount)
        assertTrue(viewModel.orderActions.value.decidingOrderIds.isEmpty())
        assertEquals(
            OrdersViewModel.OrderEvent.Message(
                "El pedido cambió en Supabase. Actualiza la lista e inténtalo."
            ),
            viewModel.nextEvent()
        )
    }

    @Test
    fun connectedWorkspaceReportsRefreshErrorsAndCanRecover() = runTest {
        val workspace = FakeOrderWorkspace()
        workspace.refreshFailure = WorkspaceRequestException(WorkspaceFailure.RETRYABLE)
        val viewModel = createViewModel(UserRole.ADMIN, workspace)
        assertTrue(viewModel.sync.value.refreshing)
        runCurrent()

        assertEquals(
            OrdersViewModel.SyncUiState(
                message = "Conexión no disponible. Mostrando datos guardados."
            ),
            viewModel.sync.value
        )

        workspace.refreshFailure = null
        viewModel.refreshWorkspace()
        viewModel.adjustStock(product.sku, 3)
        runCurrent()
        assertEquals(2, workspace.schedulePendingCount)
        assertEquals(2, workspace.refreshCount)
        assertEquals(OrdersViewModel.SyncUiState(), viewModel.sync.value)
        assertEquals(listOf(product.sku to 3), workspace.adjustments)
    }

    private fun createViewModel(
        role: UserRole = UserRole.SELLER,
        workspace: OrderWorkspace? = null
    ): OrdersViewModel {
        val factory = viewModelFactory {
            initializer {
                OrdersViewModel(
                    inventoryRepository = inventory,
                    ordersRepository = orders,
                    seedData = { seedCount++ },
                    initialRole = role,
                    sellerName = "Alex Rivera",
                    closeDatabase = { closeCount++ },
                    connectedWorkspace = workspace
                )
            }
        }
        return ViewModelProvider.create(viewModelStore, factory)[OrdersViewModel::class]
    }

    private suspend fun OrdersViewModel.nextEvent(): OrdersViewModel.OrderEvent =
        withTimeout(1_000) { orderEvents.first() }
}

private class FakeInventoryRepository(product: Product) : InventoryRepository {
    val products = MutableStateFlow(listOf(product))

    override fun observeProducts() = products

    override suspend fun searchProducts(query: String) = products.value

    override suspend fun adjustStock(sku: String, difference: Int) = Unit
}

private class FakeOrdersRepository : OrdersRepository {
    private val orders = MutableStateFlow<List<Order>>(emptyList())
    val submitted = mutableListOf<Order>()
    var saveResult: suspend () -> OrderWriteResult = { OrderWriteResult.Success }

    override fun observeOrders() = orders

    override suspend fun saveOrder(order: Order): OrderWriteResult {
        submitted += order
        val result = saveResult()
        if (result == OrderWriteResult.Success) orders.value += order
        return result
    }

    override suspend fun updateStatus(orderId: String, status: OrderStatus) =
        OrderWriteResult.Success
}

private class FakeOrderWorkspace : OrderWorkspace {
    override val customers = MutableStateFlow<List<Customer>>(emptyList())
    override val outboxErrors = MutableStateFlow<Map<String, String>>(emptyMap())

    var schedulePendingCount = 0
    var refreshCount = 0
    var scheduleFailure: Exception? = null
    var refreshFailure: Exception? = null
    var decisionFailure: Exception? = null
    val scheduled = mutableListOf<String>()
    val retries = mutableListOf<String>()
    val decisions = mutableListOf<Pair<String, OrderStatus>>()
    val adjustments = mutableListOf<Pair<String, Int>>()

    override suspend fun schedulePending() {
        schedulePendingCount++
    }

    override suspend fun refresh() {
        refreshCount++
        refreshFailure?.let { throw it }
    }

    override suspend fun scheduleOrder(orderId: String) {
        scheduled += orderId
        scheduleFailure?.let { throw it }
    }

    override suspend fun retryOrder(orderId: String) {
        retries += orderId
    }

    override suspend fun decideOrder(orderId: String, status: OrderStatus) {
        decisions += orderId to status
        decisionFailure?.let { throw it }
    }

    override suspend fun adjustStock(sku: String, difference: Int) {
        adjustments += sku to difference
    }
}
