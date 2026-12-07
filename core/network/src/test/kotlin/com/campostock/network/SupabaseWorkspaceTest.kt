package com.campostock.network

import com.campostock.domain.auth.AuthAccount
import com.campostock.domain.auth.AuthResult
import com.campostock.domain.model.Customer
import com.campostock.domain.model.Order
import com.campostock.domain.model.OrderLine
import com.campostock.domain.model.OrderStatus
import com.campostock.domain.model.OrderWriteResult
import com.campostock.domain.model.UserRole
import com.campostock.domain.sync.WorkspaceFailure
import com.campostock.domain.sync.WorkspaceRequestException
import com.campostock.security.SessionStore
import com.campostock.security.StoredSession
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.time.Instant
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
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

class SupabaseWorkspaceTest {
    @get:Rule
    val server = MockWebServer()

    private val seller = AuthAccount("seller-a", "ana@example.test", UserRole.SELLER)
    private val otherSeller = AuthAccount("seller-b", "elena@example.test", UserRole.SELLER)
    private val customer =
        Customer("CLI-001", "Bodega", "20111111111", "Jr. Uno", "Lima", "900000000")
    private val order = Order(
        id = "PED-2b89af5d-8718-441c-9efc-fd94c8cd2499",
        customer = customer,
        sellerName = "Ana",
        createdAtEpochMillis = Instant.parse("2026-11-30T13:20:30.123Z").toEpochMilli(),
        status = OrderStatus.PENDING_APPROVAL,
        lines = listOf(OrderLine("BEB-001", "Agua", 2, 1850)),
        totalInCents = 3700,
        pendingSync = true
    )

    @Test
    fun snapshotReadsEveryPageAndMapsRemoteOrders() = runBlocking {
        val repository = signedIn()
        server.enqueue(page("[${product("ABA-001")}]", total = 2))
        server.enqueue(page("[${product("BEB-001")}]", total = 1))
        server.enqueue(page("[$customerJson]", total = 1))
        server.enqueue(page("[${orderRow(withLines = true)}]", total = 1))

        val snapshot = repository.workspace.readWorkspace(seller.id)

        assertEquals(listOf("ABA-001", "BEB-001"), snapshot.products.map { it.sku })
        assertEquals(listOf(customer), snapshot.customers)
        assertEquals(listOf(order.copy(pendingSync = false)), snapshot.orders)
        val first = nextRequest()
        val second = nextRequest()
        val customers = nextRequest()
        val orders = nextRequest()
        assertEquals("/rest/v1/products", first.requestUrl?.encodedPath)
        assertEquals("sku.asc", first.requestUrl?.queryParameter("order"))
        assertEquals("200", first.requestUrl?.queryParameter("limit"))
        assertNull(first.requestUrl?.queryParameter("sku"))
        assertEquals("gt.ABA-001", second.requestUrl?.queryParameter("sku"))
        assertEquals("/rest/v1/customers", customers.requestUrl?.encodedPath)
        assertEquals("/rest/v1/orders", orders.requestUrl?.encodedPath)
        assertEquals("*,order_lines(*)", orders.requestUrl?.queryParameter("select"))
        for (request in listOf(first, second, customers, orders)) {
            assertEquals("count=exact", request.getHeader("Prefer"))
            assertEquals("test-publishable", request.getHeader("apikey"))
            assertEquals("Bearer old-access", request.getHeader("Authorization"))
        }
    }

    @Test
    fun snapshotRejectsAnOrderForAnotherSeller() = runBlocking {
        val repository = signedIn()
        server.enqueue(page("[${product("BEB-001")}]", total = 1))
        server.enqueue(page("[$customerJson]", total = 1))
        val otherOrder = orderRow(sellerId = otherSeller.id, withLines = true)
        server.enqueue(page("[$otherOrder]", total = 1))

        val error = captureFailure { repository.workspace.readWorkspace(seller.id) }

        assertEquals(WorkspaceFailure.UNEXPECTED, error.kind)
    }

    @Test
    fun submitOnlySendsOrderIdentityDateAndQuantities() = runBlocking {
        val repository = signedIn()
        server.enqueue(json(200, orderRow(status = OrderStatus.APPROVED)))

        repository.workspace.submitOrder(seller.id, order)

        val request = nextRequest()
        assertEquals("POST", request.method)
        assertEquals("/rest/v1/rpc/submit_order", request.path)
        val body = request.jsonBody()
        assertEquals(setOf("p_order_id", "p_customer_id", "p_created_at", "p_lines"), body.keySet())
        assertEquals(order.id, body.get("p_order_id").asString)
        assertEquals(customer.id, body.get("p_customer_id").asString)
        assertEquals("2026-11-30T13:20:30.123Z", body.get("p_created_at").asString)
        val line = body.getAsJsonArray("p_lines").single().asJsonObject
        assertEquals(setOf("sku", "quantity"), line.keySet())
        assertEquals("BEB-001", line.get("sku").asString)
        assertEquals(2, line.get("quantity").asInt)
    }

    @Test
    fun submitDoesNotAcceptAReceiptForAnotherOrder() = runBlocking {
        val repository = signedIn()
        server.enqueue(json(200, orderRow().replace(order.id, "other-order")))

        val error = captureFailure { repository.workspace.submitOrder(seller.id, order) }

        assertEquals(WorkspaceFailure.UNEXPECTED, error.kind)
    }

    @Test
    fun decisionParsesStockConflict() = runBlocking {
        val repository = signedIn(seller.copy(role = UserRole.SUPERVISOR))
        val error = JsonObject().apply {
            addProperty("code", "PT409")
            addProperty("message", "insufficient_stock")
            addProperty("details", """{"sku":"BEB-001","available":1}""")
        }
        server.enqueue(json(409, error.toString()))
        val failure = captureFailure {
            repository.workspace.decideOrder(seller.id, order.id, OrderStatus.APPROVED)
        }
        assertEquals(WorkspaceFailure.STOCK, failure.kind)
        assertEquals(OrderWriteResult.InsufficientStock("BEB-001", 1), failure.stock)
        val decision = nextRequest()
        assertEquals("/rest/v1/rpc/decide_order", decision.path)
        val decisionBody = decision.jsonBody()
        assertEquals(order.id, decisionBody.get("p_order_id").asString)
        assertEquals("APPROVED", decisionBody.get("p_decision").asString)
    }

    @Test
    fun adminAdjustmentReturnsServerProduct() = runBlocking {
        val admin = seller.copy(role = UserRole.ADMIN)
        val repository = signedIn(admin)
        server.enqueue(json(200, product("BEB-001", stock = 3)))

        val adjusted = repository.workspace.adjustStock(admin.id, "BEB-001", 2)

        assertEquals(3, adjusted.stock)
        val adjustment = nextRequest()
        assertEquals("/rest/v1/rpc/adjust_stock", adjustment.path)
        assertEquals(2, adjustment.jsonBody().get("p_difference").asInt)
    }

    @Test
    fun serviceFailuresCanRetryButAccessDenialCannot() = runBlocking {
        val repository = signedIn()
        server.enqueue(json(503, "{}"))
        val unavailable = captureFailure { repository.workspace.submitOrder(seller.id, order) }
        assertEquals(WorkspaceFailure.RETRYABLE, unavailable.kind)

        server.enqueue(json(403, """{"code":"42501"}"""))
        val forbidden = captureFailure { repository.workspace.submitOrder(seller.id, order) }
        assertEquals(WorkspaceFailure.FORBIDDEN, forbidden.kind)
    }

    @Test
    fun oldAccountCannotUseNewAccountsAuthorization() = runBlocking {
        val repository = signedIn(otherSeller)

        val error = captureFailure { repository.workspace.submitOrder(seller.id, order) }

        assertEquals(WorkspaceFailure.SESSION_CHANGED, error.kind)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun inFlightWorkspaceRetryDoesNotUseReplacementSession() = runBlocking {
        val repository = repository(seller)
        val refreshStarted = CountDownLatch(1)
        val releaseRefresh = CountDownLatch(1)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path == "/auth/v1/user" -> json(200, user(seller))
                request.path?.startsWith("/rest/v1/products") == true -> json(401, "{}")
                request.path == "/auth/v1/token?grant_type=refresh_token" -> {
                    refreshStarted.countDown()
                    if (releaseRefresh.await(5, TimeUnit.SECONDS)) {
                        json(200, token(seller, "rotated-access"))
                    } else {
                        json(503, "{}")
                    }
                }
                request.path == "/auth/v1/logout?scope=local" -> MockResponse().setResponseCode(204)
                request.path == "/auth/v1/token?grant_type=password" ->
                    json(200, token(otherSeller, "other-access"))
                else -> json(404, "{}")
            }
        }
        repository.restore()
        val read = async(Dispatchers.Default) {
            captureFailure { repository.workspace.readWorkspace(seller.id) }
        }

        try {
            assertTrue(refreshStarted.await(5, TimeUnit.SECONDS))
            withTimeout(5000) {
                repository.signOut()
                assertEquals(AuthResult.SUCCESS, repository.signIn(otherSeller.email, "password"))
            }
        } finally {
            releaseRefresh.countDown()
        }

        assertEquals(WorkspaceFailure.SESSION_CHANGED, withTimeout(5000) { read.await() }.kind)
        assertEquals(5, server.requestCount)
        val dataRequests = List(5) { nextRequest() }.filter {
            it.path?.startsWith("/rest/v1/") == true
        }
        assertEquals(1, dataRequests.size)
        assertEquals("Bearer old-access", dataRequests.single().getHeader("Authorization"))
    }

    private suspend fun signedIn(account: AuthAccount = seller): SupabaseAuthRepository {
        val repository = repository(account)
        server.enqueue(json(200, user(account)))
        repository.restore()
        assertEquals("/auth/v1/user", nextRequest().path)
        return repository
    }

    private fun repository(account: AuthAccount): SupabaseAuthRepository = SupabaseAuthRepository(
        server.url("/"),
        "test-publishable",
        WorkspaceSessionStore(StoredSession(account, "old-access", "old-refresh"))
    )

    private fun user(account: AuthAccount) = """{"id":"${account.id}","email":"${account.email}",
        |"app_metadata":{"campostock_role":"${account.role.name.lowercase()}"}}
    """.trimMargin()

    private fun token(account: AuthAccount, access: String): String =
        """{"access_token":"$access","refresh_token":"new-refresh","user":${user(account)}}"""

    private val customerJson = """{"id":"CLI-001","name":"Bodega","tax_id":"20111111111",
        |"address":"Jr. Uno","district":"Lima","phone":"900000000"}
    """.trimMargin()

    private fun product(sku: String, stock: Int = 84) =
        """{"sku":"$sku","name":"Agua","description":"Agua sin gas","category":"Bebidas",
            |"unit":"Pack","price_in_cents":1850,"stock":$stock,"warehouse":"Lima","emoji":"💧"}
        """.trimMargin()

    private fun orderRow(
        sellerId: String = seller.id,
        status: OrderStatus = OrderStatus.PENDING_APPROVAL,
        withLines: Boolean = false
    ): String {
        val line = """{"sku":"BEB-001","product_name":"Agua","quantity":2,
            |"unit_price_in_cents":1850}
        """.trimMargin()
        val lines = if (withLines) ""","order_lines":[$line]""" else ""
        return """{"id":"${order.id}","seller_id":"$sellerId","seller_name":"Ana",
            |"customer_id":"CLI-001","status":"${status.name}","total_in_cents":3700,
            |"created_at":"2026-11-30T08:20:30.123456-05:00"$lines}
        """.trimMargin()
    }

    private fun page(body: String, total: Int) =
        json(206, body).addHeader("Content-Range", "0-0/$total")

    private fun json(code: Int, body: String) = MockResponse()
        .setResponseCode(code)
        .addHeader("Content-Type", "application/json")
        .setBody(body)

    private fun nextRequest(): RecordedRequest =
        requireNotNull(server.takeRequest(5, TimeUnit.SECONDS))

    private fun RecordedRequest.jsonBody(): JsonObject =
        JsonParser.parseString(body.readUtf8()).asJsonObject

    private suspend fun captureFailure(action: suspend () -> Unit): WorkspaceRequestException {
        try {
            action()
        } catch (error: WorkspaceRequestException) {
            return error
        }
        throw AssertionError("Expected a workspace failure")
    }

    private class WorkspaceSessionStore(initial: StoredSession) : SessionStore {
        @Volatile
        private var value: StoredSession? = initial

        override suspend fun read(): StoredSession? = value

        override suspend fun write(session: StoredSession) {
            value = session
        }

        override suspend fun clear() {
            value = null
        }
    }
}
