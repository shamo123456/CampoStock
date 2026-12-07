package com.campostock.security

import com.campostock.domain.auth.AuthAccount

data class StoredSession(
    val account: AuthAccount,
    val accessToken: String,
    val refreshToken: String
) {
    override fun toString(): String = "StoredSession(redacted)"
}

interface SessionStore {
    suspend fun read(): StoredSession?

    suspend fun write(session: StoredSession)

    suspend fun clear()
}
