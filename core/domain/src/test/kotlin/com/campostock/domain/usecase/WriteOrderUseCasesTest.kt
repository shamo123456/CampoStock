package com.campostock.domain.usecase

import com.campostock.domain.model.Customer
import com.campostock.domain.model.Order
import com.campostock.domain.model.OrderLine
import com.campostock.domain.model.OrderStatus
import com.campostock.domain.model.OrderWriteResult
import com.campostock.domain.model.UserRole
import com.campostock.domain.repository.OrdersRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WriteOrderUseCasesTest {
    private val pendingOrder = Order(
        id = "PED-TEST",
        customer = Customer("CLI-1", "Bodega de prueba", "", "", "", ""),
        sellerName = "Alex Rivera",
        createdAtEpochMillis = 1L,
        status = OrderStatus.PENDING_APPROVAL,
        lines = listOf(OrderLine("SKU-1", "Producto de prueba", 2, 1500)),
        totalInCents = 3000,
        pendingSync = true
    )

    @Test
    fun sellerSubmitsPendingOrderAndReceivesStockFailure() = runBlocking {
        val stockFailure = OrderWriteResult.InsufficientStock("SKU-1", 1)
        val repository = OrderWritesStub(stockFailure)

        assertEquals(stockFailure, SubmitOrderUseCase(repository)(pendingOrder, UserRole.SELLER))
        assertEquals(listOf(pendingOrder), repository.submitted)
    }

    @Test
    fun submissionRejectsWrongRoleAndInvalidOrderBeforeSaving() = runBlocking {
        val repository = OrderWritesStub()
        val submit = SubmitOrderUseCase(repository)

        assertEquals(OrderWriteResult.Forbidden, submit(pendingOrder, UserRole.ADMIN))
        assertEquals(
            OrderWriteResult.InvalidOrder,
            submit(pendingOrder.copy(lines = emptyList()), UserRole.SELLER)
        )
        assertEquals(
            OrderWriteResult.InvalidOrder,
            submit(pendingOrder.copy(status = OrderStatus.APPROVED), UserRole.SELLER)
        )
        assertTrue(repository.submitted.isEmpty())
    }

    @Test
    fun onlySupervisorCanApproveOrReject() = runBlocking {
        val repository = OrderWritesStub()
        val decide = DecideOrderUseCase(repository)
        val orderId = pendingOrder.id

        assertEquals(
            OrderWriteResult.Forbidden,
            decide(orderId, OrderStatus.APPROVED, UserRole.SELLER)
        )
        assertEquals(
            OrderWriteResult.InvalidOrder,
            decide(orderId, OrderStatus.DELIVERED, UserRole.SUPERVISOR)
        )
        assertTrue(repository.decisions.isEmpty())
        assertEquals(
            OrderWriteResult.Success,
            decide(orderId, OrderStatus.APPROVED, UserRole.SUPERVISOR)
        )
        assertEquals(
            OrderWriteResult.Success,
            decide(orderId, OrderStatus.REJECTED, UserRole.SUPERVISOR)
        )
        assertEquals(
            listOf(orderId to OrderStatus.APPROVED, orderId to OrderStatus.REJECTED),
            repository.decisions
        )
    }
}

private class OrderWritesStub(
    private val submissionResult: OrderWriteResult = OrderWriteResult.Success
) : OrdersRepository {
    val submitted = mutableListOf<Order>()
    val decisions = mutableListOf<Pair<String, OrderStatus>>()

    override fun observeOrders(): Flow<List<Order>> = emptyFlow()

    override suspend fun saveOrder(order: Order): OrderWriteResult {
        submitted += order
        return submissionResult
    }

    override suspend fun updateStatus(orderId: String, status: OrderStatus): OrderWriteResult {
        decisions += orderId to status
        return OrderWriteResult.Success
    }
}
