package com.campostock.domain.usecase

import com.campostock.domain.model.Order
import com.campostock.domain.model.OrderStatus
import com.campostock.domain.model.OrderWriteResult
import com.campostock.domain.model.UserRole
import com.campostock.domain.repository.OrdersRepository

class SubmitOrderUseCase(private val ordersRepository: OrdersRepository) {
    suspend operator fun invoke(order: Order, role: UserRole): OrderWriteResult {
        if (role != UserRole.SELLER) return OrderWriteResult.Forbidden
        if (
            order.id.isBlank() ||
            order.status != OrderStatus.PENDING_APPROVAL ||
            order.lines.isEmpty() ||
            order.lines.any { it.sku.isBlank() || it.quantity <= 0 }
        ) {
            return OrderWriteResult.InvalidOrder
        }
        return ordersRepository.saveOrder(order)
    }
}
