package com.davi.gymapp.auth.data

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AuthModule {
    @Binds
    @Singleton
    abstract fun bindSessionStore(store: EncryptedSessionStore): SessionStore

    companion object {
        @Provides
        fun provideClock(): Clock = Clock.systemUTC()
    }
}
