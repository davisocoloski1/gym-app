package com.davi.gymapp

import android.content.ContextWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.davi.gymapp.auth.data.Account
import com.davi.gymapp.auth.data.EncryptedSessionStore
import com.davi.gymapp.auth.data.SessionTokens
import com.davi.gymapp.auth.data.StoredSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class EncryptedSessionStoreTest {
    @Test
    fun credentialsAreEncryptedAndRecoverableAcrossInstances() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(target.noBackupFilesDir, "auth-storage-test").apply { mkdirs() }
        val context =
            object : ContextWrapper(target) {
                override fun getNoBackupFilesDir(): File = directory

                override fun getPackageName(): String = "${target.packageName}.storage-test"
            }
        val store = EncryptedSessionStore(context)
        val session =
            StoredSession(
                key = "test-session",
                tokens = SessionTokens("access-token-test", "refresh-token-test", 123, 456),
                account = Account("account-test", "Teste", "test@example.com", "user"),
            )
        try {
            store.write(session)
            val bytes = File(context.noBackupFilesDir, "auth-session").readBytes()
            assertFalse(bytes.decodeToString().contains("access-token-test"))
            assertFalse(bytes.decodeToString().contains("refresh-token-test"))
            assertEquals(session, EncryptedSessionStore(context).read())
            store.write(null)
            assertNull(EncryptedSessionStore(context).read())
        } finally {
            store.write(null)
            directory.delete()
        }
    }
}
