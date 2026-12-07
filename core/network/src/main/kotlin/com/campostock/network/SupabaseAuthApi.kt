package com.campostock.network

import com.campostock.domain.auth.AuthAccount
import com.campostock.domain.model.UserRole
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import com.google.gson.annotations.SerializedName
import retrofit2.Call
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Tag

internal interface SupabaseAuthApi {
    @POST("auth/v1/token?grant_type=password")
    suspend fun signIn(@Body credentials: PasswordGrant): Response<TokenResponse>

    @POST("auth/v1/token?grant_type=refresh_token")
    fun refresh(@Body refreshToken: RefreshGrant): Call<TokenResponse>

    @POST("auth/v1/logout?scope=local")
    suspend fun signOut(@Header("Authorization") authorization: String): Response<Unit>
}

internal interface SupabaseUserApi {
    @GET("auth/v1/user")
    suspend fun getUser(@Tag account: ExpectedAccount): Response<SupabaseUser>
}

internal class PasswordGrant(
    @SerializedName("email") val email: String,
    @SerializedName("password") val password: String
)

internal class RefreshGrant(@SerializedName("refresh_token") val refreshToken: String)

internal class TokenResponse(
    @SerializedName("access_token") val accessToken: String? = null,
    @SerializedName("refresh_token") val refreshToken: String? = null,
    @SerializedName("user") val user: SupabaseUser? = null
)

internal class SupabaseUser(
    @SerializedName("id") val id: String? = null,
    @SerializedName("email") val email: String? = null,
    @SerializedName("app_metadata") val appMetadata: JsonObject? = null
) {
    fun role(): UserRole? = when (appMetadata?.string("campostock_role")) {
        "seller" -> UserRole.SELLER
        "supervisor" -> UserRole.SUPERVISOR
        "admin" -> UserRole.ADMIN
        else -> null
    }

    fun toAccount(): AuthAccount? {
        val userId = id?.takeIf { it.isNotBlank() } ?: return null
        val userEmail = email?.takeIf { it.isNotBlank() } ?: return null
        return AuthAccount(userId, userEmail, role() ?: return null)
    }
}

internal fun Response<*>.authErrorCode(): String? = errorBody()?.use {
    try {
        val error = JsonParser.parseReader(it.charStream()) as? JsonObject
        error?.string("error_code") ?: error?.string("code")
    } catch (_: JsonParseException) {
        null
    }
}

private fun JsonObject.string(name: String): String? =
    (get(name) as? JsonPrimitive)?.takeIf { it.isString }?.asString
