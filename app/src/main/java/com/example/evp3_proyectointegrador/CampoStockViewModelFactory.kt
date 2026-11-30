package com.example.evp3_proyectointegrador

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.campostock.domain.repository.InventoryRepository
import com.campostock.domain.repository.OrdersRepository

class CampoStockViewModelFactory(
    private val inventory: InventoryRepository,
    private val orders: OrdersRepository,
    private val seedData: suspend () -> Unit,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(CampoStockViewModel::class.java))
        return CampoStockViewModel(inventory, orders, seedData) as T
    }
}
