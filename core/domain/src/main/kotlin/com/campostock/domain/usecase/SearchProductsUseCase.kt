package com.campostock.domain.usecase

import com.campostock.domain.repository.InventoryRepository

class SearchProductsUseCase(private val repository: InventoryRepository) {
    suspend operator fun invoke(query: String) = repository.searchProducts(query.trim())
}
