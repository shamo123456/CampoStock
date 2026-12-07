package com.campostock.feature.orders

import com.campostock.domain.model.Customer
import com.campostock.domain.model.OrderStatus
import kotlinx.coroutines.flow.Flow

interface OrderWorkspace {
    val customers: Flow<List<Customer>>
    val outboxErrors: Flow<Map<String, String>>

    suspend fun schedulePending()
    suspend fun refresh()
    suspend fun scheduleOrder(orderId: String)
    suspend fun retryOrder(orderId: String)
    suspend fun decideOrder(orderId: String, status: OrderStatus)
    suspend fun adjustStock(sku: String, difference: Int)
}
