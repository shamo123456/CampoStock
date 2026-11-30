package com.campostock.app

import android.util.Patterns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import com.campostock.domain.auth.AuthAccount
import com.campostock.domain.auth.AuthRepository
import com.campostock.domain.auth.AuthResult
import com.campostock.domain.auth.AuthState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class AuthFormState(val busy: Boolean = false, val message: String? = null)

internal class AuthViewModel(private val repository: AuthRepository) : ViewModel() {
    val session = repository.state

    private val _form = MutableStateFlow(AuthFormState())
    val form = _form.asStateFlow()

    private var workspace: AccountWorkspace? = null

    init {
        viewModelScope.launch {
            session.collect { current ->
                if (current !is AuthState.SignedIn) clearWorkspace()
            }
        }
        restoreSession()
    }

    fun workspaceFor(account: AuthAccount): ViewModelStoreOwner {
        val current = workspace
        if (current != null && current.account == account) return current
        clearWorkspace()
        return AccountWorkspace(account).also { workspace = it }
    }

    fun restoreSession() {
        if (_form.value.busy) return
        _form.value = AuthFormState(busy = true)
        viewModelScope.launch {
            try {
                repository.restore()
                _form.value = AuthFormState()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _form.value = AuthFormState(message = "No se pudo recuperar la sesión.")
            }
        }
    }

    fun signIn(email: String, password: String) {
        if (_form.value.busy) return
        val address = email.trim()
        if (!Patterns.EMAIL_ADDRESS.matcher(address).matches() || password.isBlank()) {
            _form.value = AuthFormState(message = "Ingresa un correo válido y tu contraseña.")
            return
        }

        _form.value = AuthFormState(busy = true)
        viewModelScope.launch {
            try {
                val message = when (repository.signIn(address, password)) {
                    AuthResult.SUCCESS -> null
                    AuthResult.INVALID_CREDENTIALS -> "El correo o la contraseña son incorrectos."
                    AuthResult.UNASSIGNED_ROLE -> "Tu cuenta aún no tiene un rol en CampoStock."
                    AuthResult.NETWORK_UNAVAILABLE -> "Sin conexión. Intenta de nuevo con internet."
                    AuthResult.SERVICE_UNAVAILABLE ->
                        "El acceso no está disponible en este momento."
                }
                _form.value = AuthFormState(message = message)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _form.value = AuthFormState(message = "No se pudo iniciar sesión.")
            }
        }
    }

    fun signOut() {
        if (_form.value.busy) return
        _form.value = AuthFormState(busy = true)
        viewModelScope.launch {
            try {
                repository.signOut()
                _form.value = AuthFormState()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _form.value = AuthFormState(
                    message = "No se pudo cerrar la sesión. Intenta de nuevo."
                )
            }
        }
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

    class Factory(private val repository: AuthRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass == AuthViewModel::class.java)
            return AuthViewModel(repository) as T
        }
    }
}
