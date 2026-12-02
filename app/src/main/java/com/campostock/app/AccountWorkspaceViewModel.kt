package com.campostock.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import com.campostock.domain.auth.AuthAccount
import com.campostock.domain.auth.AuthRepository
import com.campostock.domain.auth.AuthState
import kotlinx.coroutines.launch

internal class AccountWorkspaceViewModel(repository: AuthRepository) : ViewModel() {
    private var workspace: AccountWorkspace? = null

    init {
        viewModelScope.launch {
            repository.state.collect { current ->
                if (current !is AuthState.SignedIn) clearWorkspace()
            }
        }
    }

    fun workspaceFor(account: AuthAccount): ViewModelStoreOwner {
        val current = workspace
        if (current != null && current.account == account) return current
        clearWorkspace()
        return AccountWorkspace(account).also { workspace = it }
    }

    override fun onCleared() {
        clearWorkspace()
    }

    private fun clearWorkspace() {
        workspace?.viewModelStore?.clear()
        workspace = null
    }

    private class AccountWorkspace(val account: AuthAccount) : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }
}
