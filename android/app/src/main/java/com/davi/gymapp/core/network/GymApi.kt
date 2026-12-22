package com.davi.gymapp.core.network

import kotlinx.serialization.Serializable
import retrofit2.http.GET

@Serializable
data class HealthResponse(
    val status: String,
)

interface GymApi {
    @GET("health")
    suspend fun health(): HealthResponse
}
