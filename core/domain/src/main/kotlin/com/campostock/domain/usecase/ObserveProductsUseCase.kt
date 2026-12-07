package com.campostock.domain.usecase

import com.campostock.domain.repository.InventoryRepository

class ObserveProductsUseCase(private val repository: InventoryRepository) {
    operator fun invoke() = repository.observeProducts()
}
