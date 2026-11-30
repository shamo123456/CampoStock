package com.campostock.network

import com.campostock.domain.auth.AuthAccount
import com.campostock.domain.auth.AuthResult
import com.campostock.domain.auth.AuthState
import com.campostock.domain.model.UserRole
import com.campostock.security.SessionStore
import com.campostock.security.StoredSession
import com.google.gson.JsonParser
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SupabaseAuthRepositoryTest {
    @get:Rule
    val server = MockWebServer()

    private val account = AuthAccount("demo-user", "seller@campostock.example", UserRole.SELLER)
    private val cached = StoredSession(account, "old-access", "old-refresh")

    @Test
    fun invalidCredentialsDoNotCreateSession() = runBlocking {
        val store = MemorySessionStore()
        val repository = repository(store)
        repository.restore()
        server.enqueue(json(400, """{"code":"invalid_credentials"}"""))

        assertEquals(AuthResult.INVALID_CREDENTIALS, repository.signIn(account.email, "incorrect"))
        assertEquals(AuthState.SignedOut, repository.state.value)
        assertNull(store.read())
        val request = nextRequest()
        assertEquals("POST", request.method)
        assertEquals("/auth/v1/token?grant_type=password", request.path)
        assertEquals("test-publishable", request.getHeader("apikey"))
        assertEquals("2024-01-01", request.getHeader("X-Supabase-Api-Version"))
        assertNull(request.getHeader("Authorization"))
        val body = JsonParser.parseString(request.body.readUtf8()).asJsonObject
        assertEquals(account.email, body.get("email").asString)
        assertEquals("incorrect", body.get("password").asString)
    }

    @Test
    fun successfulSignInUsesApplicationMetadata() = runBlocking {
        val store = MemorySessionStore()
        val repository = repository(store)
        repository.restore()
        server.enqueue(json(200, tokens("access", "refresh", user("supervisor"))))

        assertEquals(AuthResult.SUCCESS, repository.signIn(account.email, "demo-password"))
        val supervisor = account.copy(role = UserRole.SUPERVISOR)
        assertEquals(AuthState.SignedIn(supervisor), repository.state.value)
        assertEquals(StoredSession(supervisor, "access", "refresh"), store.read())
    }

    @Test
    fun editableUserMetadataCannotAssignRole() = runBlocking {
        val store = MemorySessionStore()
        val repository = repository(store)
        repository.restore()
        server.enqueue(json(200, tokens("access", "refresh", user(null))))

        assertEquals(AuthResult.UNASSIGNED_ROLE, repository.signIn(account.email, "demo-password"))
        assertEquals(AuthState.SignedOut, repository.state.value)
        assertNull(store.read())
    }

    @Test
    fun restoreRotatesBothTokensAndRetriesOriginalRequest() = runBlocking {
        val store = MemorySessionStore(cached)
        val repository = repository(store)
        server.enqueue(json(401, "{}"))
        server.enqueue(json(200, tokens("new-access", "new-refresh", user("seller"))))
        server.enqueue(json(200, user("seller")))

        repository.restore()

        val original = nextRequest()
        assertEquals("/auth/v1/user", original.path)
        assertEquals("Bearer old-access", original.getHeader("Authorization"))
        val refresh = nextRequest()
        assertEquals("/auth/v1/token?grant_type=refresh_token", refresh.path)
        assertEquals("test-publishable", refresh.getHeader("apikey"))
        assertNull(refresh.getHeader("Authorization"))
        val refreshBody = JsonParser.parseString(refresh.body.readUtf8()).asJsonObject
        assertEquals("old-refresh", refreshBody.get("refresh_token").asString)
        val retry = nextRequest()
        assertEquals(original.path, retry.path)
        assertEquals("Bearer new-access", retry.getHeader("Authorization"))
        assertEquals(StoredSession(account, "new-access", "new-refresh"), store.read())
        assertEquals(AuthState.SignedIn(account), repository.state.value)
    }

    @Test
    fun transientRefreshFailureRestoresCachedAccount() = runBlocking {
        val store = MemorySessionStore(cached)
        val repository = repository(store)
        server.enqueue(json(401, "{}"))
        server.enqueue(json(503, "{}"))

        repository.restore()

        assertEquals(AuthState.SignedIn(account), repository.state.value)
        assertEquals(cached, store.read())
        assertEquals(2, server.requestCount)
    }

    @Test
    fun rejectedRefreshClearsSession() = runBlocking {
        val store = MemorySessionStore(cached)
        val repository = repository(store)
        server.enqueue(json(401, "{}"))
        server.enqueue(json(400, """{"error_code":"refresh_token_not_found"}"""))

        repository.restore()

        assertEquals(AuthState.SignedOut, repository.state.value)
        assertNull(store.read())
        assertEquals(2, server.requestCount)
    }

    @Test
    fun secondUnauthorizedDoesNotRefreshAgain() = runBlocking {
        val store = MemorySessionStore(cached)
        val repository = repository(store)
        server.enqueue(json(401, "{}"))
        server.enqueue(json(200, tokens("new-access", "new-refresh", user("seller"))))
        server.enqueue(json(401, "{}"))

        repository.restore()

        assertEquals(AuthState.SignedOut, repository.state.value)
        assertNull(store.read())
        assertEquals(3, server.requestCount)
    }

    @Test
    fun signOutClearsLocalSessionWhenServerFails() = runBlocking {
        val store = MemorySessionStore(cached)
        val repository = repository(store)
        server.enqueue(json(200, user("seller")))
        server.enqueue(json(503, "{}"))
        repository.restore()

        repository.signOut()

        nextRequest()
        val logout = nextRequest()
        assertEquals("/auth/v1/logout?scope=local", logout.path)
        assertEquals("Bearer old-access", logout.getHeader("Authorization"))
        assertEquals(AuthState.SignedOut, repository.state.value)
        assertNull(store.read())
    }

    @Test
    fun refreshInFlightCannotRestoreSignedOutAccount() = runBlocking {
        val store = MemorySessionStore(cached)
        val repository = repository(store)
        val refreshStarted = CountDownLatch(1)
        val refreshMayFinish = CountDownLatch(1)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/auth/v1/user" -> json(401, "{}")
                "/auth/v1/token?grant_type=refresh_token" -> {
                    refreshStarted.countDown()
                    if (refreshMayFinish.await(5, TimeUnit.SECONDS)) {
                        json(200, tokens("new-access", "new-refresh", user("seller")))
                    } else {
                        json(503, "{}")
                    }
                }
                "/auth/v1/logout?scope=local" -> MockResponse().setResponseCode(204)
                else -> json(404, "{}")
            }
        }
        val restoring = launch(Dispatchers.Default) { repository.restore() }

        try {
            assertTrue(refreshStarted.await(5, TimeUnit.SECONDS))
            withTimeout(5000) { repository.signOut() }
        } finally {
            refreshMayFinish.countDown()
        }
        withTimeout(5000) { restoring.join() }

        assertEquals(AuthState.SignedOut, repository.state.value)
        assertNull(store.read())
        assertEquals(3, server.requestCount)
    }

    private fun repository(store: SessionStore) =
        SupabaseAuthRepository(server.url("/"), "test-publishable", store)

    private fun nextRequest(): RecordedRequest =
        requireNotNull(server.takeRequest(5, TimeUnit.SECONDS))

    private fun json(code: Int, body: String): MockResponse = MockResponse()
        .setResponseCode(code)
        .addHeader("Content-Type", "application/json")
        .setBody(body)

    private fun user(role: String?): String {
        val metadata = role?.let { """{"campostock_role":"$it"}""" } ?: "{}"
        return """{"id":"${account.id}","email":"${account.email}","role":"authenticated",
            |"app_metadata":$metadata,"user_metadata":{"campostock_role":"admin"}}
        """.trimMargin()
    }

    private fun tokens(access: String, refresh: String, user: String): String =
        """{"access_token":"$access","refresh_token":"$refresh","user":$user}"""

    private class MemorySessionStore(initial: StoredSession? = null) : SessionStore {
        @Volatile
        private var session = initial

        override suspend fun read(): StoredSession? = session

        override suspend fun write(session: StoredSession) {
            this.session = session
        }

        override suspend fun clear() {
            session = null
        }
    }
}
