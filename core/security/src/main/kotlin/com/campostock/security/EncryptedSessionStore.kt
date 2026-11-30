package com.campostock.security

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.flow.first

class EncryptedSessionStore(context: Context, projectUrl: String) : SessionStore {
    private val store = createDataStore(context.applicationContext, projectUrl)

    override suspend fun read(): StoredSession? = store.data.first()

    override suspend fun write(session: StoredSession) {
        store.updateData { session }
    }

    override suspend fun clear() {
        store.updateData { null }
    }

    private companion object {
        val stores = mutableMapOf<String, DataStore<StoredSession?>>()

        fun createDataStore(context: Context, projectUrl: String): DataStore<StoredSession?> {
            val scope = "${context.packageName}\n${projectUrl.trim().trimEnd('/')}"
            val scopeId = MessageDigest.getInstance("SHA-256")
                .digest(scope.toByteArray(Charsets.UTF_8))
                .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
            val name = "campostock-session-$scopeId"
            val file = File(context.noBackupFilesDir, "$name.bin")

            return synchronized(stores) {
                stores.getOrPut(file.absolutePath) {
                    DataStoreFactory.create(
                        serializer = EncryptedSessionSerializer(name, scope),
                        corruptionHandler = ReplaceFileCorruptionHandler { null },
                        produceFile = { file }
                    )
                }
            }
        }
    }
}
