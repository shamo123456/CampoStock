package com.campostock.domain.repository

import com.campostock.domain.model.Order
import kotlinx.coroutines.flow.Flow

interface OrdersRepository {
    fun observeOrders(): Flow<List<Order>>

    suspend fun saveOrder(order: Order)

    suspend fun updateStatus(orderId: String, status: com.campostock.domain.model.OrderStatus)
}
