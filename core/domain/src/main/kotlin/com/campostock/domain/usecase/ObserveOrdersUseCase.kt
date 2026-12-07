package com.campostock.domain.usecase

import com.campostock.domain.repository.OrdersRepository

class ObserveOrdersUseCase(private val repository: OrdersRepository) {
    operator fun invoke() = repository.observeOrders()
}
