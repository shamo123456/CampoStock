package com.campostock.security

import androidx.datastore.core.CorruptionException
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.campostock.domain.auth.AuthAccount
import com.campostock.domain.model.UserRole
import java.io.ByteArrayOutputStream
import java.security.KeyStore
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EncryptedSessionStoreTest {
    private val session = StoredSession(
        AuthAccount("demo-id", "campo@example.invalid", UserRole.SELLER),
        "fake-access-token-for-tests",
        "fake-refresh-token-for-tests"
    )

    @Test
    fun storesAndClearsASessionWithinItsProject() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val projectUrl = "https://${UUID.randomUUID()}.example.invalid"
        val store = EncryptedSessionStore(context, projectUrl)
        val sameProject = EncryptedSessionStore(context, "$projectUrl/")
        val otherProject = EncryptedSessionStore(context, "$projectUrl/other")

        assertNull(store.read())
        try {
            store.write(session)
            assertEquals(session, sameProject.read())
            assertNull(otherProject.read())
        } finally {
            store.clear()
        }
        assertNull(sameProject.read())
    }

    @Test
    fun encryptedRecordsUseRandomIvsAndRequireTheirOriginalScopeAndKey() = runBlocking {
        val alias = "campostock-session-test-${UUID.randomUUID()}"
        val serializer = EncryptedSessionSerializer(alias, "test-scope")
        val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

        try {
            val firstRecord = ByteArrayOutputStream().also { serializer.writeTo(session, it) }
                .toByteArray()
            val secondRecord = ByteArrayOutputStream().also { serializer.writeTo(session, it) }
                .toByteArray()
            val decodedAsText = firstRecord.toString(Charsets.ISO_8859_1)
            assertFalse(decodedAsText.contains(session.accessToken))
            assertFalse(decodedAsText.contains(session.refreshToken))
            assertFalse(session.toString().contains(session.accessToken))
            assertFalse(firstRecord.contentEquals(secondRecord))
            assertEquals(session, serializer.readFrom(firstRecord.inputStream()))

            val differentScope = EncryptedSessionSerializer(alias, "different-test-scope")
            val scopeFailure = runCatching { differentScope.readFrom(firstRecord.inputStream()) }
            assertTrue(scopeFailure.exceptionOrNull() is CorruptionException)

            keys.deleteEntry(alias)
            val missingKey = runCatching { serializer.readFrom(firstRecord.inputStream()) }
            assertTrue(missingKey.exceptionOrNull() is CorruptionException)
            assertFalse(keys.containsAlias(alias))
        } finally {
            keys.deleteEntry(alias)
        }
    }
}
