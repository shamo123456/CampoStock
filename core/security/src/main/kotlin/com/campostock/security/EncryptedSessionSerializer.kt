package com.campostock.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import com.campostock.domain.auth.AuthAccount
import com.campostock.domain.model.UserRole
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import javax.crypto.BadPaddingException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
private const val AES_GCM = "AES/GCM/NoPadding"
private const val FORMAT_VERSION = 1
private const val EMPTY_SESSION = 0
private const val ENCRYPTED_SESSION = 1
private const val IV_BYTES = 12
private const val TAG_BITS = 128
private const val TAG_BYTES = TAG_BITS / 8
private const val MAX_PAYLOAD_BYTES = 64 * 1024

internal class EncryptedSessionSerializer(
    private val keyAlias: String,
    scope: String
) : Serializer<StoredSession?> {
    override val defaultValue: StoredSession? = null

    private val associatedData = "CampoStock/session/$FORMAT_VERSION\n$scope"
        .toByteArray(Charsets.UTF_8)

    override suspend fun readFrom(input: InputStream): StoredSession? {
        val record = DataInputStream(input)
        val version = record.read()
        val type = record.read()
        if (version != FORMAT_VERSION) throw CorruptionException("Invalid session format")
        if (type == EMPTY_SESSION && record.read() == -1) return null
        if (type != ENCRYPTED_SESSION) throw CorruptionException("Invalid session record")

        val iv = ByteArray(IV_BYTES)
        val ciphertext = try {
            record.readFully(iv)
            val size = record.readInt()
            if (size !in TAG_BYTES..(MAX_PAYLOAD_BYTES + TAG_BYTES)) {
                throw CorruptionException("Invalid encrypted session size")
            }
            ByteArray(size).also { record.readFully(it) }
        } catch (error: EOFException) {
            throw CorruptionException("Incomplete encrypted session", error)
        }
        if (record.read() != -1) throw CorruptionException("Invalid session record length")

        val plaintext = decrypt(ciphertext, iv)
        return try {
            decodeSession(plaintext)
        } finally {
            plaintext.fill(0)
        }
    }

    override suspend fun writeTo(t: StoredSession?, output: OutputStream) {
        val record = DataOutputStream(output)
        record.writeByte(FORMAT_VERSION)
        if (t == null) {
            record.writeByte(EMPTY_SESSION)
            return
        }

        val plaintext = encodeSession(t)
        try {
            if (plaintext.size > MAX_PAYLOAD_BYTES) {
                throw IOException("Session exceeds storage limit")
            }
            val cipher = encryptionCipher()
            val iv = cipher.iv
            if (iv.size != IV_BYTES) throw IOException("Invalid session cipher parameters")
            val ciphertext = cipher.doFinal(plaintext)
            record.writeByte(ENCRYPTED_SESSION)
            record.write(iv)
            record.writeInt(ciphertext.size)
            record.write(ciphertext)
        } catch (error: GeneralSecurityException) {
            throw IOException("Cannot encrypt session", error)
        } catch (error: ProviderException) {
            throw IOException("Cannot encrypt session", error)
        } finally {
            plaintext.fill(0)
        }
    }

    private fun decrypt(ciphertext: ByteArray, iv: ByteArray): ByteArray = try {
        val key = loadKeyStore().sessionKey() ?: throw CorruptionException("Missing session key")
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(associatedData)
        cipher.doFinal(ciphertext)
    } catch (error: KeyPermanentlyInvalidatedException) {
        throw CorruptionException("Invalidated session key", error)
    } catch (error: BadPaddingException) {
        throw CorruptionException("Session authentication failed", error)
    } catch (error: GeneralSecurityException) {
        throw IOException("Cannot decrypt session", error)
    } catch (error: ProviderException) {
        throw IOException("Cannot decrypt session", error)
    }

    private fun encryptionCipher(): Cipher {
        val keys = loadKeyStore()
        val cipher = try {
            newEncryptionCipher(keys.sessionKey() ?: generateKey())
        } catch (_: KeyPermanentlyInvalidatedException) {
            keys.deleteEntry(keyAlias)
            newEncryptionCipher(generateKey())
        }
        cipher.updateAAD(associatedData)
        return cipher
    }

    private fun newEncryptionCipher(key: SecretKey): Cipher = Cipher.getInstance(AES_GCM).apply {
        init(Cipher.ENCRYPT_MODE, key)
    }

    private fun loadKeyStore(): KeyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply {
        load(null)
    }

    private fun KeyStore.sessionKey(): SecretKey? = try {
        getKey(keyAlias, null) as? SecretKey
    } catch (error: UnrecoverableKeyException) {
        // AndroidKeyStore can report permanent invalidation without preserving the cause.
        if (error.cause == null || error.cause is KeyPermanentlyInvalidatedException) {
            throw KeyPermanentlyInvalidatedException("Invalidated session key", error)
        }
        throw error
    }

    private fun generateKey(): SecretKey {
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .build()

        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER).run {
            init(spec)
            generateKey()
        }
    }

    private fun encodeSession(session: StoredSession): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).apply {
            writeUTF(session.account.id)
            writeUTF(session.account.email)
            writeUTF(session.account.role.name)
            writeUTF(session.accessToken)
            writeUTF(session.refreshToken)
        }
        return bytes.toByteArray()
    }

    private fun decodeSession(plaintext: ByteArray): StoredSession {
        val data = DataInputStream(ByteArrayInputStream(plaintext))
        val session = try {
            val id = data.readUTF()
            val email = data.readUTF()
            val roleName = data.readUTF()
            val role = UserRole.entries.firstOrNull { it.name == roleName }
                ?: throw CorruptionException("Invalid session role")
            StoredSession(AuthAccount(id, email, role), data.readUTF(), data.readUTF())
        } catch (error: IOException) {
            throw CorruptionException("Invalid session payload", error)
        }
        if (data.read() != -1) throw CorruptionException("Unexpected session payload data")
        return session
    }
}
