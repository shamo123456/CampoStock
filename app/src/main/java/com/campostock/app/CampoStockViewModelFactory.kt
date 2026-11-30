package com.campostock.app

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.campostock.data.local.CampoStockDatabase
import com.campostock.data.repository.RoomInventoryRepository
import com.campostock.data.repository.RoomOrdersRepository
import com.campostock.domain.auth.AuthAccount
import com.campostock.domain.model.UserRole
import java.security.MessageDigest

class CampoStockViewModelFactory(
    private val context: Context,
    private val account: AuthAccount? = null,
    private val projectUrl: String = ""
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(CampoStockViewModel::class.java))
        val database = if (account == null) {
            CampoStockDatabase.create(context)
        } else {
            val accountKey = MessageDigest.getInstance("SHA-256")
                .digest("$projectUrl\n${account.id}".encodeToByteArray())
                .joinToString("") { "%02x".format(it) }
            CampoStockDatabase.create(context, "campostock-$accountKey.db")
        }
        val inventory = RoomInventoryRepository(database)
        val orders = RoomOrdersRepository(database)
        return CampoStockViewModel(
            inventoryRepository = inventory,
            ordersRepository = orders,
            seedData = {
                inventory.seedIfEmpty()
                orders.seedIfEmpty()
            },
            initialRole = account?.role ?: UserRole.SELLER,
            sellerName = account?.email?.substringBefore('@') ?: "Alex Rivera",
            isDemo = account == null,
            closeDatabase = database::close
        ) as T
    }
}
