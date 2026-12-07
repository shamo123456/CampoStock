package com.campostock.app

import com.campostock.app.sync.ConnectedWorkspace
import com.campostock.data.CampoStockLocalData
import com.campostock.domain.auth.AuthAccount
import com.campostock.domain.auth.AuthRepository
import com.campostock.domain.model.UserRole
import com.campostock.feature.auth.AuthViewModel
import com.campostock.feature.orders.OrdersViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module

internal sealed interface OrderSession {
    data object Demo : OrderSession
    data class Connected(
        val account: AuthAccount,
        val configuration: AuthenticationSetup.Connected
    ) : OrderSession
}

internal val campoStockModule = module {
    factory { CampoStockLocalData(androidContext()) }
    factory { (session: OrderSession.Connected) ->
        ConnectedWorkspace(
            androidContext(),
            session.configuration.projectUrl,
            session.account,
            session.configuration.repository,
            session.configuration.repository.workspace
        )
    }

    viewModel { (repository: AuthRepository) -> AuthViewModel(repository) }
    viewModel { (repository: AuthRepository) -> AccountWorkspaceViewModel(repository) }
    viewModel { (session: OrderSession) ->
        val connected = session as? OrderSession.Connected
        val workspace = connected?.let { get<ConnectedWorkspace> { parametersOf(it) } }
        val localData = workspace?.local ?: get<CampoStockLocalData>()
        val account = connected?.account
        OrdersViewModel(
            inventoryRepository = localData.inventoryRepository,
            ordersRepository = localData.ordersRepository,
            seedData = localData::seedDemoData,
            initialRole = account?.role ?: UserRole.SELLER,
            sellerName = account?.email?.substringBefore('@') ?: "Alex Rivera",
            closeDatabase = workspace?.let { it::close } ?: localData::close,
            connectedWorkspace = workspace
        )
    }
}
