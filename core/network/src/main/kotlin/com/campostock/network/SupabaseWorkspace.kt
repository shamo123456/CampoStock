package com.campostock.network

import com.campostock.domain.model.Customer
import com.campostock.domain.model.Order
import com.campostock.domain.model.OrderLine
import com.campostock.domain.model.OrderStatus
import com.campostock.domain.model.OrderWriteResult
import com.campostock.domain.model.Product
import com.campostock.domain.model.UserRole
import com.campostock.domain.sync.RemoteWorkspace
import com.campostock.domain.sync.WorkspaceFailure
import com.campostock.domain.sync.WorkspaceRequestException
import com.campostock.domain.sync.WorkspaceSnapshot
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import com.google.gson.stream.MalformedJsonException
import java.io.IOException
import java.time.DateTimeException
import java.time.Instant
import java.time.OffsetDateTime
import javax.net.ssl.SSLException
import retrofit2.Response

private const val PAGE_SIZE = 200

internal class SupabaseWorkspace(
    private val api: SupabaseWorkspaceApi,
    private val bindAccount: (String) -> ExpectedAccount,
    private val verifyAccount: (ExpectedAccount) -> Unit
) : RemoteWorkspace {
    override suspend fun readWorkspace(accountId: String): WorkspaceSnapshot {
        val account = bindAccount(accountId)
        val products = readPages(account, { it.sku.requiredKey() }) { cursor ->
            api.products(account, PAGE_SIZE, cursor)
        }.map(ProductRow::toProduct)
        val customers = readPages(account, { it.id.requiredKey() }) { cursor ->
            api.customers(account, PAGE_SIZE, cursor)
        }.map(CustomerRow::toCustomer)
        val customersById = customers.associateBy(Customer::id)
        val orders = readPages(account, { it.id.requiredKey() }) { cursor ->
            api.orders(account, PAGE_SIZE, cursor)
        }.map { row ->
            if (account.role == UserRole.SELLER && row.sellerId != account.id) {
                invalidResponse()
            }
            row.toOrder(customersById)
        }
        checkAccount(account)
        return WorkspaceSnapshot(products, customers, orders)
    }

    override suspend fun submitOrder(accountId: String, order: Order) {
        val account = bindAccount(accountId)
        val request = SubmitOrderBody(
            order.id,
            order.customer.id,
            Instant.ofEpochMilli(order.createdAtEpochMillis).toString(),
            order.lines.map { SubmitOrderLine(it.sku, it.quantity) }
        )
        val result = checkedResponse(account) { api.submit(account, request) }.body().required()
        if (result.string("id") != order.id ||
            result.string("seller_id") != account.id ||
            result.string("customer_id") != order.customer.id ||
            timestamp(result.string("created_at").required()) != order.createdAtEpochMillis
        ) {
            invalidResponse()
        }
        orderStatus(result.string("status"))
    }

    override suspend fun decideOrder(accountId: String, orderId: String, status: OrderStatus) {
        if (status != OrderStatus.APPROVED && status != OrderStatus.REJECTED) {
            throw WorkspaceRequestException(WorkspaceFailure.INVALID_INPUT)
        }
        val account = bindAccount(accountId)
        val result = checkedResponse(account) {
            api.decide(account, DecideOrderBody(orderId, status.name))
        }.body().required()
        if (result.string("id") != orderId || result.string("status") != status.name) {
            invalidResponse()
        }
    }

    override suspend fun adjustStock(accountId: String, sku: String, difference: Int): Product {
        val account = bindAccount(accountId)
        val product = checkedResponse(account) {
            api.adjust(account, AdjustStockBody(sku, difference))
        }.body().required().toProduct()
        if (product.sku != sku) invalidResponse()
        return product
    }

    private suspend fun <T : Any> readPages(
        account: ExpectedAccount,
        keyOf: (T) -> String,
        fetch: suspend (String?) -> Response<List<T?>>
    ): List<T> {
        val records = mutableListOf<T>()
        val seen = mutableSetOf<String>()
        var cursor: String? = null
        while (true) {
            val response = checkedResponse(account) { fetch(cursor) }
            val page = response.body().required()
            if (page.isEmpty()) return records
            for (item in page) {
                val row = item.required()
                val key = keyOf(row)
                if (!seen.add(key)) invalidResponse()
                records.add(row)
                cursor = "gt.$key"
            }
            val remaining = response.headers()["Content-Range"]?.substringAfterLast('/')
                ?.toLongOrNull()
            if (remaining == page.size.toLong()) return records
        }
    }

    private suspend fun <T : Any> checkedResponse(
        account: ExpectedAccount,
        fetch: suspend () -> Response<T>
    ): Response<T> {
        checkAccount(account)
        val response = try {
            fetch()
        } catch (error: AccountBindingException) {
            throw WorkspaceRequestException(error.kind)
        } catch (_: SSLException) {
            invalidResponse()
        } catch (_: JsonParseException) {
            invalidResponse()
        } catch (_: MalformedJsonException) {
            invalidResponse()
        } catch (_: IOException) {
            checkAccount(account)
            throw WorkspaceRequestException(WorkspaceFailure.RETRYABLE)
        }
        try {
            checkAccount(account)
            if (!response.isSuccessful) throw response.failure()
            return response
        } finally {
            response.errorBody()?.close()
        }
    }

    private fun checkAccount(account: ExpectedAccount) {
        try {
            verifyAccount(account)
        } catch (error: AccountBindingException) {
            throw WorkspaceRequestException(error.kind)
        }
    }
}

private fun ProductRow.toProduct() = Product(
    sku = sku.requiredKey(),
    name = name.required(),
    description = description.required(),
    category = category.required(),
    unit = unit.required(),
    priceInCents = priceInCents?.takeIf { it >= 0 }.required(),
    stock = stock?.takeIf { it >= 0 }.required(),
    warehouse = warehouse.required(),
    emoji = emoji.required()
)

private fun CustomerRow.toCustomer() = Customer(
    id = id.requiredKey(),
    name = name.required(),
    taxId = taxId.required(),
    address = address.required(),
    district = district.required(),
    phone = phone.required()
)

private fun OrderRow.toOrder(customers: Map<String, Customer>): Order {
    val orderLines = lines.required().map { item ->
        val line = item.required()
        OrderLine(
            line.sku.requiredKey(),
            line.productName.required(),
            line.quantity?.takeIf { it > 0 }.required(),
            line.unitPriceInCents?.takeIf { it >= 0 }.required()
        )
    }
    val total = totalInCents?.takeIf { it >= 0 }.required()
    val calculatedTotal = try {
        orderLines.fold(0L) { subtotal, line ->
            val lineTotal = Math.multiplyExact(line.unitPriceInCents, line.quantity.toLong())
            Math.addExact(subtotal, lineTotal)
        }
    } catch (_: ArithmeticException) {
        invalidResponse()
    }
    if (orderLines.isEmpty() || calculatedTotal != total) invalidResponse()
    return Order(
        id = id.requiredKey(),
        customer = customers[customerId.requiredKey()].required(),
        sellerName = sellerName.required(),
        createdAtEpochMillis = timestamp(createdAt.required()),
        status = orderStatus(status),
        lines = orderLines,
        totalInCents = total,
        pendingSync = false
    )
}

private fun Response<*>.failure(): WorkspaceRequestException {
    val error = errorBody()?.let { body ->
        try {
            JsonParser.parseReader(body.charStream()) as? JsonObject
        } catch (_: JsonParseException) {
            null
        }
    }
    val sqlCode = error?.string("code")
    val kind = when {
        code() == 401 -> WorkspaceFailure.AUTH_REQUIRED
        code() == 403 || sqlCode == "42501" -> WorkspaceFailure.FORBIDDEN
        code() == 429 || code() in 500..599 -> WorkspaceFailure.RETRYABLE
        code() == 404 || sqlCode == "PT404" -> WorkspaceFailure.NOT_FOUND
        sqlCode == "PT409" && error?.string("message") == "insufficient_stock" ->
            WorkspaceFailure.STOCK
        code() == 409 || sqlCode == "PT409" -> WorkspaceFailure.CONFLICT
        sqlCode == "22023" || code() == 400 -> WorkspaceFailure.INVALID_INPUT
        else -> WorkspaceFailure.UNEXPECTED
    }
    val stock = if (kind == WorkspaceFailure.STOCK) error?.stockDetails() else null
    return WorkspaceRequestException(kind, stock)
}

private fun JsonObject.stockDetails(): OrderWriteResult.InsufficientStock? {
    val details = string("details") ?: return null
    val parsed = try {
        JsonParser.parseString(details) as? JsonObject
    } catch (_: JsonParseException) {
        null
    } ?: return null
    val sku = parsed.string("sku")?.takeIf(String::isNotBlank) ?: return null
    val available = (parsed.get("available") as? JsonPrimitive)?.takeIf { it.isNumber }
        ?.asString?.toIntOrNull()?.takeIf { it >= 0 } ?: return null
    return OrderWriteResult.InsufficientStock(sku, available)
}

private fun JsonObject.string(name: String): String? =
    (get(name) as? JsonPrimitive)?.takeIf { it.isString }?.asString

private fun orderStatus(value: String?): OrderStatus = when (value) {
    "PENDING_APPROVAL" -> OrderStatus.PENDING_APPROVAL
    "APPROVED" -> OrderStatus.APPROVED
    "REJECTED" -> OrderStatus.REJECTED
    else -> invalidResponse()
}

private fun timestamp(value: String): Long = try {
    val normalized = value
        .replace(' ', 'T')
        .replace(Regex("([+-]\\d{2})(\\d{2})$"), "$1:$2")
        .replace(Regex("([+-]\\d{2})$"), "$1:00")
    OffsetDateTime.parse(normalized).toInstant().toEpochMilli()
} catch (_: DateTimeException) {
    throw WorkspaceRequestException(
        WorkspaceFailure.UNEXPECTED,
        detail = "Formato de fecha no reconocido en created_at: [$value]"
    )
} catch (_: ArithmeticException) {
    invalidResponse()
}

private fun String?.requiredKey(): String = this?.takeIf(String::isNotBlank) ?: invalidResponse()

private fun <T : Any> T?.required(): T = this ?: invalidResponse()

private fun invalidResponse(): Nothing =
    throw WorkspaceRequestException(WorkspaceFailure.UNEXPECTED)
