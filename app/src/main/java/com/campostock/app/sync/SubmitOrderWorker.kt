package com.campostock.app.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.campostock.app.AuthenticationSetup
import com.campostock.app.CampoStockApplication
import com.campostock.data.CampoStockLocalData
import com.campostock.domain.auth.AuthRepository
import com.campostock.domain.auth.AuthState
import com.campostock.domain.model.UserRole
import com.campostock.domain.sync.RemoteWorkspace
import com.campostock.domain.sync.WorkspaceFailure
import com.campostock.domain.sync.WorkspaceRequestException
import java.io.IOException
import javax.net.ssl.SSLException
import kotlinx.coroutines.CancellationException

class SubmitOrderWorker(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val accountId = inputData.getString(ACCOUNT_ID) ?: return Result.failure()
        val workspaceKey = inputData.getString(WORKSPACE_KEY) ?: return Result.failure()
        val orderId = inputData.getString(ORDER_ID) ?: return Result.failure()
        val app = applicationContext as? CampoStockApplication ?: return Result.failure()
        val setup = app.authentication as? AuthenticationSetup.Connected ?: return Result.success()
        if (accountWorkspaceKey(setup.projectUrl, accountId) != workspaceKey) {
            return Result.success()
        }

        val auth = setup.repository
        try {
            if (auth.state.value == AuthState.Restoring) auth.restore()
        } catch (error: CancellationException) {
            throw error
        } catch (_: SSLException) {
            return Result.failure()
        } catch (_: IOException) {
            return Result.retry()
        } catch (_: Exception) {
            return Result.failure()
        }
        if (!auth.isSeller(accountId)) return Result.success()

        return try {
            CampoStockLocalData(
                applicationContext,
                workspaceDatabaseName(workspaceKey),
                UserRole.SELLER
            ).use { local ->
                submit(local, auth, setup.repository.workspace, accountId, orderId)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // Acknowledgment may fail after the server accepts the ID. Resubmission is safe.
            Result.retry()
        }
    }

    private suspend fun submit(
        local: CampoStockLocalData,
        auth: AuthRepository,
        remote: RemoteWorkspace,
        accountId: String,
        orderId: String
    ): Result {
        val order = local.outboxOrder(orderId) ?: return Result.success()
        if (!auth.isSeller(accountId)) return Result.success()

        try {
            remote.submitOrder(accountId, order)
        } catch (error: CancellationException) {
            throw error
        } catch (error: WorkspaceRequestException) {
            return when (error.kind) {
                WorkspaceFailure.SESSION_CHANGED, WorkspaceFailure.AUTH_REQUIRED -> Result.success()
                WorkspaceFailure.RETRYABLE -> Result.retry()
                else -> {
                    local.markOutboxFailed(orderId, error.syncMessage())
                    Result.failure()
                }
            }
        } catch (_: Exception) {
            local.markOutboxFailed(orderId, "No se pudo enviar el pedido a Supabase.")
            return Result.failure()
        }

        local.acknowledgeOutbox(orderId)
        return Result.success()
    }

    private fun AuthRepository.isSeller(accountId: String): Boolean {
        val active = (state.value as? AuthState.SignedIn)?.account ?: return false
        return active.id == accountId && active.role == UserRole.SELLER
    }

    internal companion object {
        const val ACCOUNT_ID = "account_id"
        const val WORKSPACE_KEY = "workspace_key"
        const val ORDER_ID = "order_id"
    }
}

internal fun WorkspaceRequestException.syncMessage(
    connectionMessage: String = "Supabase no responde. Verifica la conexión e inténtalo."
): String = when (kind) {
    WorkspaceFailure.SESSION_CHANGED, WorkspaceFailure.AUTH_REQUIRED ->
        "Vuelve a iniciar sesión para continuar."

    WorkspaceFailure.FORBIDDEN -> "Tu rol no permite esta operación."
    WorkspaceFailure.STOCK -> stock?.let {
        "Stock insuficiente para ${it.sku} (${it.available} disponibles)."
    } ?: "No hay stock suficiente para completar el pedido."

    WorkspaceFailure.INVALID_INPUT -> "Revisa el cliente y las cantidades del pedido."
    WorkspaceFailure.CONFLICT -> "El pedido cambió en Supabase. Actualiza la lista e inténtalo."
    WorkspaceFailure.NOT_FOUND -> "El registro ya no está disponible en Supabase."
    WorkspaceFailure.RETRYABLE -> connectionMessage
    WorkspaceFailure.UNEXPECTED -> "No se pudo completar la operación en Supabase."
}
