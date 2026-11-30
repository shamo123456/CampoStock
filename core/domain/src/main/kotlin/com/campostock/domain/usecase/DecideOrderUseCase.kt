package com.campostock.domain.usecase

import com.campostock.domain.model.OrderStatus
import com.campostock.domain.model.OrderWriteResult
import com.campostock.domain.model.UserRole
import com.campostock.domain.repository.OrdersRepository

class DecideOrderUseCase(private val ordersRepository: OrdersRepository) {
    suspend operator fun invoke(
        orderId: String,
        decision: OrderStatus,
        role: UserRole
    ): OrderWriteResult {
        if (role != UserRole.SUPERVISOR) return OrderWriteResult.Forbidden
        if (decision != OrderStatus.APPROVED && decision != OrderStatus.REJECTED) {
            return OrderWriteResult.InvalidOrder
        }
        return ordersRepository.updateStatus(orderId, decision)
    }
}
