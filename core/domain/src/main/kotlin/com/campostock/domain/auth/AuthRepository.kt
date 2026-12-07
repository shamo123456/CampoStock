package com.campostock.domain.auth

import com.campostock.domain.model.UserRole
import kotlinx.coroutines.flow.StateFlow

data class AuthAccount(val id: String, val email: String, val role: UserRole)

sealed interface AuthState {
    data object Restoring : AuthState
    data object SignedOut : AuthState
    data class SignedIn(val account: AuthAccount) : AuthState
}

enum class AuthResult {
    SUCCESS,
    INVALID_CREDENTIALS,
    UNASSIGNED_ROLE,
    NETWORK_UNAVAILABLE,
    SERVICE_UNAVAILABLE
}

interface AuthRepository {
    val state: StateFlow<AuthState>

    suspend fun restore()

    suspend fun signIn(email: String, password: String): AuthResult

    suspend fun signOut()
}
