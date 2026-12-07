package com.campostock.network

import com.campostock.domain.auth.AuthAccount
import com.campostock.domain.auth.AuthRepository
import com.campostock.domain.auth.AuthResult
import com.campostock.domain.auth.AuthState
import com.campostock.domain.sync.RemoteWorkspace
import com.campostock.domain.sync.WorkspaceFailure
import com.campostock.domain.sync.WorkspaceRequestException
import com.campostock.security.SessionStore
import com.campostock.security.StoredSession
import com.google.gson.JsonParseException
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.CertificatePinner
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class SupabaseAuthRepository(
    baseUrl: HttpUrl,
    publishableKey: String,
    private val sessionStore: SessionStore,
    certificatePinner: CertificatePinner = CertificatePinner.DEFAULT
) : AuthRepository {
    private data class ActiveSession(val generation: Long, val stored: StoredSession) {
        val authorization: String get() = "Bearer ${stored.accessToken}"
    }

    private data class RequestSession(val generation: Long, val retried: Boolean = false)

    private val mutableState = MutableStateFlow<AuthState>(AuthState.Restoring)
    override val state: StateFlow<AuthState> = mutableState.asStateFlow()
    private val restoreAttempts = Mutex()
    private val sessionChanges = Mutex()
    private val refreshes = Mutex()
    private var generation = 0L

    @Volatile
    private var activeSession: ActiveSession? = null

    private val authApi: SupabaseAuthApi
    private val userApi: SupabaseUserApi
    val workspace: RemoteWorkspace

    init {
        require(publishableKey.isNotBlank())
        val publicClient = OkHttpClient.Builder()
            .certificatePinner(certificatePinner)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .addInterceptor { chain ->
                val request = chain.request()
                if (request.url.scheme != baseUrl.scheme ||
                    request.url.host != baseUrl.host ||
                    request.url.port != baseUrl.port
                ) {
                    throw IOException("Unexpected Supabase origin")
                }
                chain.proceed(
                    request.newBuilder()
                        .header("apikey", publishableKey)
                        .header("X-Supabase-Api-Version", "2024-01-01")
                        .build()
                )
            }
            .build()

        val protectedClient = publicClient.newBuilder()
            .addInterceptor { chain ->
                val original = chain.request()
                val session = sessionFor(original.expectedAccount())
                val request = original.newBuilder()
                    .header("Authorization", session.authorization)
                    .tag(RequestSession::class.java, RequestSession(session.generation))
                    .build()
                chain.proceed(request)
            }
            .addNetworkInterceptor { chain ->
                val request = chain.request()
                sessionFor(request.expectedAccount())
                chain.proceed(request)
            }
            .authenticator { _, response -> retryUnauthorized(response) }
            .build()

        val retrofit = Retrofit.Builder().baseUrl(baseUrl)
            .addConverterFactory(GsonConverterFactory.create())
        authApi = retrofit.client(publicClient).build().create(SupabaseAuthApi::class.java)
        val protectedRetrofit = retrofit.client(protectedClient).build()
        userApi = protectedRetrofit.create(SupabaseUserApi::class.java)
        workspace = SupabaseWorkspace(
            api = protectedRetrofit.create(SupabaseWorkspaceApi::class.java),
            bindAccount = ::bindWorkspaceAccount,
            verifyAccount = { sessionFor(it) }
        )
    }

    override suspend fun restore() {
        restoreAttempts.withLock { restoreStoredSession() }
    }

    private suspend fun restoreStoredSession() {
        val restored = sessionChanges.withLock {
            if (state.value != AuthState.Restoring) return
            activeSession?.let { return@withLock it }
            val stored = sessionStore.read()
            if (stored == null) {
                mutableState.value = AuthState.SignedOut
                return
            }
            ActiveSession(++generation, stored).also { activeSession = it }
        }

        val response = try {
            userApi.getUser(ExpectedAccount(restored.stored.account.id, restored.generation))
        } catch (error: SSLException) {
            throw error
        } catch (_: IOException) {
            null
        }

        response?.errorBody()?.close()
        val account = response?.body()?.toAccount()
        if (response?.code() == 401 ||
            response?.code() == 403 ||
            (response?.isSuccessful == true && account?.id != restored.stored.account.id)
        ) {
            invalidate(restored.generation)
            return
        }

        sessionChanges.withLock {
            val current = activeSession?.takeIf { it.generation == restored.generation } ?: return
            val validated = account?.let { current.stored.copy(account = it) } ?: current.stored
            if (validated != current.stored) sessionStore.write(validated)
            activeSession = current.copy(stored = validated)
            mutableState.value = AuthState.SignedIn(validated.account)
        }
    }

    override suspend fun signIn(email: String, password: String): AuthResult {
        if (email.isBlank() || password.isBlank()) return AuthResult.INVALID_CREDENTIALS
        val attempt = sessionChanges.withLock { ++generation }
        val response = try {
            authApi.signIn(PasswordGrant(email.trim(), password))
        } catch (_: SSLException) {
            return AuthResult.SERVICE_UNAVAILABLE
        } catch (_: IOException) {
            return AuthResult.NETWORK_UNAVAILABLE
        } catch (_: JsonParseException) {
            return AuthResult.SERVICE_UNAVAILABLE
        }
        if (!response.isSuccessful) {
            val code = response.authErrorCode()
            return if (code == "invalid_credentials" || code == "email_not_confirmed") {
                AuthResult.INVALID_CREDENTIALS
            } else {
                AuthResult.SERVICE_UNAVAILABLE
            }
        }

        val tokens = response.body() ?: return AuthResult.SERVICE_UNAVAILABLE
        val user = tokens.user ?: return AuthResult.SERVICE_UNAVAILABLE
        if (user.role() == null) return AuthResult.UNASSIGNED_ROLE
        val account = user.toAccount() ?: return AuthResult.SERVICE_UNAVAILABLE
        val stored = tokens.toSession(account) ?: return AuthResult.SERVICE_UNAVAILABLE
        return sessionChanges.withLock {
            if (generation != attempt) return@withLock AuthResult.SERVICE_UNAVAILABLE
            try {
                sessionStore.write(stored)
            } catch (_: IOException) {
                return@withLock AuthResult.SERVICE_UNAVAILABLE
            }
            activeSession = ActiveSession(attempt, stored)
            mutableState.value = AuthState.SignedIn(account)
            AuthResult.SUCCESS
        }
    }

    override suspend fun signOut() {
        val previous = sessionChanges.withLock {
            val current = activeSession
            sessionStore.clear()
            generation++
            deactivate()
            current
        }
        if (previous == null) return
        try {
            authApi.signOut(previous.authorization).errorBody()?.close()
        } catch (_: IOException) {
            // Local sign-out already completed.
        }
    }

    private fun retryUnauthorized(response: Response): Request? {
        val request = response.request
        val expected = request.expectedAccount()
        val session = request.tag(RequestSession::class.java) ?: return null
        val body = request.body
        if (session.retried || body?.isOneShot() == true || body?.isDuplex() == true) return null
        val sentToken = request.header("Authorization") ?: return null
        val refreshed = runBlocking {
            refreshes.withLock {
                val current = activeSession ?: return@withLock null
                if (current.generation != session.generation || !current.matches(expected)) {
                    return@withLock null
                }
                if (current.authorization != sentToken) current else refresh(current)
            }
        } ?: return null
        if (activeSession?.matches(expected) != true) return null
        return request.newBuilder()
            .header("Authorization", refreshed.authorization)
            .tag(RequestSession::class.java, session.copy(retried = true))
            .build()
    }

    private fun bindWorkspaceAccount(accountId: String): ExpectedAccount {
        val account = (state.value as? AuthState.SignedIn)?.account
            ?: throw WorkspaceRequestException(WorkspaceFailure.AUTH_REQUIRED)
        val active = activeSession
            ?: throw WorkspaceRequestException(WorkspaceFailure.AUTH_REQUIRED)
        if (accountId != account.id || account != active.stored.account) {
            throw WorkspaceRequestException(WorkspaceFailure.SESSION_CHANGED)
        }
        return ExpectedAccount(accountId, active.generation, account.role)
    }

    private fun sessionFor(expected: ExpectedAccount): ActiveSession {
        val active = activeSession ?: throw AccountBindingException(WorkspaceFailure.AUTH_REQUIRED)
        if (!active.matches(expected)) {
            throw AccountBindingException(WorkspaceFailure.SESSION_CHANGED)
        }
        return active
    }

    private fun ActiveSession.matches(expected: ExpectedAccount): Boolean =
        generation == expected.generation &&
            stored.account.id == expected.id &&
            (expected.role == null || stored.account.role == expected.role)

    private fun Request.expectedAccount(): ExpectedAccount = tag(ExpectedAccount::class.java)
        ?: throw AccountBindingException(WorkspaceFailure.AUTH_REQUIRED)

    private suspend fun refresh(current: ActiveSession): ActiveSession? {
        val response = try {
            authApi.refresh(RefreshGrant(current.stored.refreshToken)).execute()
        } catch (_: JsonParseException) {
            throw IOException("Malformed Supabase refresh response")
        }
        if (!response.isSuccessful) {
            when (response.authErrorCode()) {
                "refresh_token_not_found", "refresh_token_already_used", "session_not_found" -> {
                    invalidate(current.generation)
                    return null
                }
                else -> throw IOException("Supabase refresh was unavailable")
            }
        }

        val tokens = response.body() ?: throw IOException("Missing Supabase tokens")
        val user = tokens.user ?: throw IOException("Missing Supabase user")
        val account = user.toAccount()
        if (account == null || account.id != current.stored.account.id) {
            invalidate(current.generation)
            return null
        }
        val stored = tokens.toSession(account) ?: throw IOException("Invalid Supabase tokens")
        return sessionChanges.withLock {
            if (activeSession?.generation != current.generation) return@withLock null
            sessionStore.write(stored)
            current.copy(stored = stored).also {
                activeSession = it
                if (state.value is AuthState.SignedIn) {
                    mutableState.value = AuthState.SignedIn(account)
                }
            }
        }
    }

    private suspend fun invalidate(expectedGeneration: Long) {
        sessionChanges.withLock {
            if (activeSession?.generation != expectedGeneration) return
            try {
                sessionStore.clear()
            } finally {
                deactivate()
            }
        }
    }

    private fun deactivate() {
        activeSession = null
        mutableState.value = AuthState.SignedOut
    }

    private fun TokenResponse.toSession(account: AuthAccount): StoredSession? {
        val access = accessToken ?: return null
        if (access.isEmpty() || !access.all { it in '!'..'~' }) return null
        val refresh = refreshToken?.takeIf { it.isNotBlank() } ?: return null
        return StoredSession(account, access, refresh)
    }
}
