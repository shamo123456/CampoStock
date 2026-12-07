package com.campostock.domain.repository

import com.campostock.domain.model.Product
import kotlinx.coroutines.flow.Flow

interface InventoryRepository {
    fun observeProducts(): Flow<List<Product>>

    suspend fun searchProducts(query: String): List<Product>

    suspend fun adjustStock(sku: String, difference: Int)
}
