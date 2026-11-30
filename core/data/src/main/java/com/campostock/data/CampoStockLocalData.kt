package com.campostock.data

import android.content.Context
import com.campostock.data.local.CampoStockDatabase
import com.campostock.data.repository.RoomInventoryRepository
import com.campostock.data.repository.RoomOrdersRepository
import com.campostock.domain.repository.InventoryRepository
import com.campostock.domain.repository.OrdersRepository

class CampoStockLocalData(context: Context, databaseName: String = "campostock.db") :
    AutoCloseable {
    private val database = CampoStockDatabase.create(context, databaseName)
    private val inventory = RoomInventoryRepository(database)
    private val orders = RoomOrdersRepository(database)

    val inventoryRepository: InventoryRepository get() = inventory
    val ordersRepository: OrdersRepository get() = orders

    suspend fun seedDemoData() {
        inventory.seedIfEmpty()
        orders.seedIfEmpty()
    }

    override fun close() {
        database.close()
    }
}
