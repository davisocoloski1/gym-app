package com.davi.gymapp.home.data

import com.davi.gymapp.core.network.GymApi
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

class HealthRepository
    @Inject
    constructor(
        private val api: GymApi,
    ) {
        suspend fun isServerAvailable(): Boolean =
            try {
                api.health().status == "ok"
            } catch (_: IOException) {
                false
            } catch (_: HttpException) {
                false
            } catch (_: SerializationException) {
                false
            }
    }
