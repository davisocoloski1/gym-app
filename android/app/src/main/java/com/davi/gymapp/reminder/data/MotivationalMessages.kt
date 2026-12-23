package com.davi.gymapp.reminder.data

import android.content.Context
import com.davi.gymapp.auth.data.AuthRepository
import com.davi.gymapp.core.network.networkJson
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PUT
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class MotivationalMessage(
    val id: String,
    val text: String,
)

@Serializable
data class MotivationalMessages(
    val messages: List<MotivationalMessage>,
)

interface MotivationalMessagesApi {
    @GET("users/me/motivational-messages")
    suspend fun messages(
        @Header("Authorization") authorization: String,
    ): MotivationalMessages

    @PUT("users/me/motivational-messages")
    suspend fun save(
        @Header("Authorization") authorization: String,
        @Body data: MotivationalMessages,
    ): MotivationalMessages
}

data class MessageRotation(
    val message: MotivationalMessage,
    val deliveredIds: Set<String>,
)

fun nextMessage(
    messages: List<MotivationalMessage>,
    deliveredIds: Set<String>,
): MessageRotation {
    require(messages.isNotEmpty())
    val remaining = deliveredIds.intersect(messages.map { it.id }.toSet())
    val next = messages.firstOrNull { it.id !in remaining }
    return if (next == null) {
        MessageRotation(messages.first(), setOf(messages.first().id))
    } else {
        MessageRotation(next, remaining + next.id)
    }
}

@Singleton
class MotivationalMessagesRepository
    @Inject
    constructor(
        @ApplicationContext context: Context,
        private val api: MotivationalMessagesApi,
        private val auth: AuthRepository,
    ) {
        private val preferences = context.getSharedPreferences("motivational-messages", Context.MODE_PRIVATE)
        private val mutex = Mutex()

        fun cached(account: String): List<MotivationalMessage> =
            preferences.getString(account, null)?.let { networkJson.decodeFromString<MotivationalMessages>(it).messages }.orEmpty()

        suspend fun refresh(account: String): List<MotivationalMessage> =
            withContext(Dispatchers.IO) {
                mutex.withLock { cache(account, auth.authorized(account) { api.messages(it) }) }
            }

        suspend fun save(
            account: String,
            messages: List<MotivationalMessage>,
        ): List<MotivationalMessage> =
            withContext(Dispatchers.IO) {
                mutex.withLock { cache(account, auth.authorized(account) { api.save(it, MotivationalMessages(messages)) }) }
            }

        private fun cache(
            account: String,
            data: MotivationalMessages,
        ): List<MotivationalMessage> {
            if (!preferences
                    .edit()
                    .putString(
                        account,
                        networkJson.encodeToString(data),
                    ).commit()
            ) {
                throw IOException("Messages could not be saved locally")
            }
            return data.messages
        }
    }
