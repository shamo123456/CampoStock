package com.campostock.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.campostock.domain.auth.AuthRepository
import com.campostock.domain.auth.AuthResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AuthFormState(val busy: Boolean = false, val message: String? = null)

class AuthViewModel(private val repository: AuthRepository) : ViewModel() {
    val session = repository.state

    private val _form = MutableStateFlow(AuthFormState())
    val form = _form.asStateFlow()

    init {
        restoreSession()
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
        if (!emailPattern.matches(address) || password.isBlank()) {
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
}

// Match android.util.Patterns.EMAIL_ADDRESS on both Android and the JVM.
private val emailPattern = Regex(
    """[a-zA-Z0-9+._%\-]{1,256}@[a-zA-Z0-9][a-zA-Z0-9\-]{0,64}""" +
        """(\.[a-zA-Z0-9][a-zA-Z0-9\-]{0,25})+"""
)
