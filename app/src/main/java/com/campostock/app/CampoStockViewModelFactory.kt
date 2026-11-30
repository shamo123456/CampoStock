package com.campostock.app

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.campostock.data.CampoStockLocalData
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
        val localData = if (account == null) {
            CampoStockLocalData(context)
        } else {
            val accountKey = MessageDigest.getInstance("SHA-256")
                .digest("$projectUrl\n${account.id}".encodeToByteArray())
                .joinToString("") { "%02x".format(it) }
            CampoStockLocalData(context, "campostock-$accountKey.db")
        }
        return CampoStockViewModel(
            inventoryRepository = localData.inventoryRepository,
            ordersRepository = localData.ordersRepository,
            seedData = localData::seedDemoData,
            initialRole = account?.role ?: UserRole.SELLER,
            sellerName = account?.email?.substringBefore('@') ?: "Alex Rivera",
            isDemo = account == null,
            closeDatabase = localData::close
        ) as T
    }
}
