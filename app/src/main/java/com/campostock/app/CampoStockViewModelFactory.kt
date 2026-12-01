package com.campostock.app

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.campostock.app.sync.ConnectedWorkspace
import com.campostock.data.CampoStockLocalData
import com.campostock.domain.auth.AuthAccount
import com.campostock.domain.model.UserRole

internal class CampoStockViewModelFactory(
    private val context: Context,
    private val account: AuthAccount? = null,
    private val configuration: AuthenticationSetup.Connected? = null
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(CampoStockViewModel::class.java))
        val workspace = configuration?.let {
            ConnectedWorkspace(
                context,
                it.projectUrl,
                checkNotNull(account),
                it.repository,
                it.repository.workspace
            )
        }
        val localData = workspace?.local ?: CampoStockLocalData(context)
        return CampoStockViewModel(
            inventoryRepository = localData.inventoryRepository,
            ordersRepository = localData.ordersRepository,
            seedData = localData::seedDemoData,
            initialRole = account?.role ?: UserRole.SELLER,
            sellerName = account?.email?.substringBefore('@') ?: "Alex Rivera",
            closeDatabase = workspace?.let { it::close } ?: localData::close,
            connectedWorkspace = workspace
        ) as T
    }
}
