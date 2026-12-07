package com.campostock.domain.sync

import com.campostock.domain.model.Customer
import com.campostock.domain.model.Order
import com.campostock.domain.model.OrderStatus
import com.campostock.domain.model.OrderWriteResult
import com.campostock.domain.model.Product

data class WorkspaceSnapshot(
    val products: List<Product>,
    val customers: List<Customer>,
    val orders: List<Order>
)

interface RemoteWorkspace {
    suspend fun readWorkspace(accountId: String): WorkspaceSnapshot

    suspend fun submitOrder(accountId: String, order: Order)

    suspend fun decideOrder(accountId: String, orderId: String, status: OrderStatus)

    suspend fun adjustStock(accountId: String, sku: String, difference: Int): Product
}

enum class WorkspaceFailure {
    SESSION_CHANGED,
    AUTH_REQUIRED,
    FORBIDDEN,
    STOCK,
    INVALID_INPUT,
    CONFLICT,
    NOT_FOUND,
    RETRYABLE,
    UNEXPECTED
}

class WorkspaceRequestException(
    val kind: WorkspaceFailure,
    val stock: OrderWriteResult.InsufficientStock? = null,
    detail: String? = null
) : Exception(detail ?: kind.name)
