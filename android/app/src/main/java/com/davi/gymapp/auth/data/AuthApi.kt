package com.davi.gymapp.auth.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Tag

@Serializable
data class Account(
    val id: String,
    val name: String,
    val email: String,
    val role: String,
)

@Serializable
data class Credentials(
    val email: String,
    val password: String,
)

@Serializable
data class Registration(
    val name: String,
    val email: String,
    val password: String,
)

@Serializable
data class RefreshRequest(
    @SerialName("refresh_token") val refreshToken: String,
)

@Serializable
data class TokenResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("expires_in") val expiresIn: Long,
    @SerialName("session_expires_at") val sessionExpiresAt: String,
)

class RefreshAttempt {
    @Volatile
    var requestStarted: Boolean = false
}

interface AuthApi {
    @POST("auth/register")
    suspend fun register(
        @Body registration: Registration,
    ): Account

    @POST("auth/login")
    suspend fun login(
        @Body credentials: Credentials,
    ): TokenResponse

    @POST("auth/refresh")
    suspend fun refresh(
        @Body request: RefreshRequest,
        @Tag attempt: RefreshAttempt,
    ): TokenResponse

    @POST("auth/logout")
    suspend fun logout(
        @Header("Authorization") authorization: String,
    )

    @GET("users/me")
    suspend fun me(
        @Header("Authorization") authorization: String,
    ): Account
}
