package com.campostock.domain.repository

import com.campostock.domain.model.Order
import com.campostock.domain.model.OrderStatus
import com.campostock.domain.model.OrderWriteResult
import kotlinx.coroutines.flow.Flow

interface OrdersRepository {
    fun observeOrders(): Flow<List<Order>>

    suspend fun saveOrder(order: Order): OrderWriteResult

    suspend fun updateStatus(orderId: String, status: OrderStatus): OrderWriteResult
}
