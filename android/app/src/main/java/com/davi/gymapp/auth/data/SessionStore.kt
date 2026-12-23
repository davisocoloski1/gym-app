package com.davi.gymapp.auth.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject

@Serializable
data class SessionTokens(
    val accessToken: String,
    val refreshToken: String,
    val accessExpiresAt: Long,
    val sessionExpiresAt: Long,
)

@Serializable
data class StoredSession(
    val key: String,
    val tokens: SessionTokens? = null,
    val account: Account? = null,
    val previousUserId: String? = null,
    val refreshStarted: Boolean = false,
    val refreshRecoveryKey: String? = null,
)

interface SessionStore {
    fun read(): StoredSession?

    fun write(session: StoredSession?)
}

class SessionStorageException(
    cause: Throwable,
) : IOException("Session storage unavailable", cause)

class EncryptedSessionStore
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : SessionStore {
        private val file = AtomicFile(File(context.noBackupFilesDir, "auth-session"))
        private val keyAlias = "${context.packageName}.auth-session"
        private val json = Json { ignoreUnknownKeys = true }

        override fun read(): StoredSession? =
            storageOperation {
                val bytes =
                    try {
                        file.readFully()
                    } catch (_: FileNotFoundException) {
                        return@storageOperation null
                    }
                require(bytes.size > IV_SIZE)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, key(create = false), GCMParameterSpec(128, bytes.copyOfRange(0, IV_SIZE)))
                json.decodeFromString<StoredSession>(cipher.doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE).decodeToString())
            }

        override fun write(session: StoredSession?) {
            storageOperation {
                if (session == null) {
                    file.delete()
                    check(!file.baseFile.exists())
                    KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(keyAlias)
                } else {
                    val cipher = Cipher.getInstance(TRANSFORMATION)
                    cipher.init(Cipher.ENCRYPT_MODE, key(create = true))
                    val bytes = cipher.iv + cipher.doFinal(json.encodeToString(session).encodeToByteArray())
                    val output = file.startWrite()
                    try {
                        output.write(bytes)
                        file.finishWrite(output)
                    } catch (error: IOException) {
                        file.failWrite(output)
                        throw error
                    }
                    check(file.readFully().contentEquals(bytes))
                }
            }
        }

        private fun key(create: Boolean): SecretKey {
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val existing = keyStore.getKey(keyAlias, null) as? SecretKey
            if (existing != null) return existing
            check(create)
            return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
                init(
                    KeyGenParameterSpec
                        .Builder(keyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                        .setKeySize(256)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setRandomizedEncryptionRequired(true)
                        .build(),
                )
                generateKey()
            }
        }

        private inline fun <T> storageOperation(operation: () -> T): T =
            try {
                operation()
            } catch (error: Exception) {
                when (error) {
                    is IOException, is GeneralSecurityException, is SerializationException, is ProviderException,
                    is IllegalArgumentException, is IllegalStateException, is SecurityException,
                    -> throw SessionStorageException(error)
                    else -> throw error
                }
            }

        private companion object {
            const val TRANSFORMATION = "AES/GCM/NoPadding"
            const val IV_SIZE = 12
        }
    }
