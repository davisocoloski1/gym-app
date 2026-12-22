package com.davi.gymapp.core.network

import com.davi.gymapp.BuildConfig
import com.davi.gymapp.auth.data.AuthApi
import com.davi.gymapp.auth.data.RefreshAttempt
import com.davi.gymapp.execution.data.SyncApi
import com.davi.gymapp.history.data.HistoryApi
import com.davi.gymapp.training.data.TrainingApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

internal val networkJson = Json { ignoreUnknownKeys = true }

internal fun createRetrofit(
    baseUrl: String,
    client: OkHttpClient,
): Retrofit =
    Retrofit
        .Builder()
        .baseUrl(baseUrl)
        .client(client)
        .addConverterFactory(
            networkJson.asConverterFactory("application/json".toMediaType()),
        ).build()

internal fun createAuthHttpClient(client: OkHttpClient): OkHttpClient =
    client
        .newBuilder()
        .retryOnConnectionFailure(false)
        .followRedirects(false)
        .followSslRedirects(false)
        .eventListener(
            object : EventListener() {
                override fun requestHeadersStart(call: Call) {
                    call.request().tag(RefreshAttempt::class.java)?.requestStarted = true
                }
            },
        ).build()

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides
    @Singleton
    fun provideHttpClient(): OkHttpClient =
        OkHttpClient
            .Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .build()

    @Provides
    @Singleton
    fun provideGymApi(client: OkHttpClient): GymApi = createRetrofit(BuildConfig.API_BASE_URL, client).create(GymApi::class.java)

    @Provides
    @Singleton
    fun provideAuthApi(client: OkHttpClient): AuthApi =
        createRetrofit(
            BuildConfig.API_BASE_URL,
            createAuthHttpClient(client),
        ).create(AuthApi::class.java)

    @Provides
    @Singleton
    fun provideTrainingApi(client: OkHttpClient): TrainingApi =
        createRetrofit(BuildConfig.API_BASE_URL, createAuthHttpClient(client)).create(TrainingApi::class.java)

    @Provides
    @Singleton
    fun provideSyncApi(client: OkHttpClient): SyncApi =
        createRetrofit(BuildConfig.API_BASE_URL, createAuthHttpClient(client)).create(SyncApi::class.java)

    @Provides
    @Singleton
    fun provideHistoryApi(client: OkHttpClient): HistoryApi =
        createRetrofit(BuildConfig.API_BASE_URL, createAuthHttpClient(client)).create(HistoryApi::class.java)
}
