package com.campostock.network

import com.campostock.domain.model.UserRole
import com.campostock.domain.sync.WorkspaceFailure
import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName
import java.io.IOException
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Query
import retrofit2.http.Tag

internal data class ExpectedAccount(
    val id: String,
    val generation: Long,
    val role: UserRole? = null
)

internal class AccountBindingException(val kind: WorkspaceFailure) : IOException()

internal interface SupabaseWorkspaceApi {
    @Headers("Prefer: count=exact")
    @GET("rest/v1/products?order=sku.asc")
    suspend fun products(
        @Tag account: ExpectedAccount,
        @Query("limit") limit: Int,
        @Query("sku") cursor: String?
    ): Response<List<ProductRow?>>

    @Headers("Prefer: count=exact")
    @GET("rest/v1/customers?order=id.asc")
    suspend fun customers(
        @Tag account: ExpectedAccount,
        @Query("limit") limit: Int,
        @Query("id") cursor: String?
    ): Response<List<CustomerRow?>>

    @Headers("Prefer: count=exact")
    @GET("rest/v1/orders?order=id.asc&select=*,order_lines(*)")
    suspend fun orders(
        @Tag account: ExpectedAccount,
        @Query("limit") limit: Int,
        @Query("id") cursor: String?
    ): Response<List<OrderRow?>>

    @POST("rest/v1/rpc/submit_order")
    suspend fun submit(
        @Tag account: ExpectedAccount,
        @Body order: SubmitOrderBody
    ): Response<JsonObject>

    @POST("rest/v1/rpc/decide_order")
    suspend fun decide(
        @Tag account: ExpectedAccount,
        @Body decision: DecideOrderBody
    ): Response<JsonObject>

    @POST("rest/v1/rpc/adjust_stock")
    suspend fun adjust(
        @Tag account: ExpectedAccount,
        @Body adjustment: AdjustStockBody
    ): Response<ProductRow>
}

internal class SubmitOrderBody(
    @SerializedName("p_order_id") val id: String,
    @SerializedName("p_customer_id") val customerId: String,
    @SerializedName("p_created_at") val createdAt: String,
    @SerializedName("p_lines") val lines: List<SubmitOrderLine>
)

internal class SubmitOrderLine(
    @SerializedName("sku") val sku: String,
    @SerializedName("quantity") val quantity: Int
)

internal class DecideOrderBody(
    @SerializedName("p_order_id") val id: String,
    @SerializedName("p_decision") val decision: String
)

internal class AdjustStockBody(
    @SerializedName("p_sku") val sku: String,
    @SerializedName("p_difference") val difference: Int
)

internal class ProductRow(
    @SerializedName("sku") val sku: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("description") val description: String? = null,
    @SerializedName("category") val category: String? = null,
    @SerializedName("unit") val unit: String? = null,
    @SerializedName("price_in_cents") val priceInCents: Long? = null,
    @SerializedName("stock") val stock: Int? = null,
    @SerializedName("warehouse") val warehouse: String? = null,
    @SerializedName("emoji") val emoji: String? = null
)

internal class CustomerRow(
    @SerializedName("id") val id: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("tax_id") val taxId: String? = null,
    @SerializedName("address") val address: String? = null,
    @SerializedName("district") val district: String? = null,
    @SerializedName("phone") val phone: String? = null
)

internal class OrderRow(
    @SerializedName("id") val id: String? = null,
    @SerializedName("seller_id") val sellerId: String? = null,
    @SerializedName("seller_name") val sellerName: String? = null,
    @SerializedName("customer_id") val customerId: String? = null,
    @SerializedName("status") val status: String? = null,
    @SerializedName("total_in_cents") val totalInCents: Long? = null,
    @SerializedName("created_at") val createdAt: String? = null,
    @SerializedName("order_lines") val lines: List<OrderLineRow?>? = null
)

internal class OrderLineRow(
    @SerializedName("sku") val sku: String? = null,
    @SerializedName("product_name") val productName: String? = null,
    @SerializedName("quantity") val quantity: Int? = null,
    @SerializedName("unit_price_in_cents") val unitPriceInCents: Long? = null
)
