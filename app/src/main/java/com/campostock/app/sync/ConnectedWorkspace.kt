package com.campostock.app.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.await
import androidx.work.workDataOf
import com.campostock.data.CampoStockLocalData
import com.campostock.domain.auth.AuthAccount
import com.campostock.domain.auth.AuthRepository
import com.campostock.domain.auth.AuthState
import com.campostock.domain.model.OrderStatus
import com.campostock.domain.model.UserRole
import com.campostock.domain.sync.RemoteWorkspace
import com.campostock.domain.sync.WorkspaceFailure
import com.campostock.domain.sync.WorkspaceRequestException
import com.campostock.feature.orders.OrderWorkspace
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class ConnectedWorkspace(
    context: Context,
    projectUrl: String,
    private val account: AuthAccount,
    private val auth: AuthRepository,
    private val remote: RemoteWorkspace
) : OrderWorkspace,
    AutoCloseable {
    private val workspaceKey = accountWorkspaceKey(projectUrl, account.id)
    private val workManager by lazy { WorkManager.getInstance(context.applicationContext) }
    private val mutations = Mutex()

    val local = CampoStockLocalData(context, workspaceDatabaseName(workspaceKey), account.role)
    override val customers = local.customers
    override val outboxErrors = local.outboxErrors

    override suspend fun refresh() = mutations.withLock {
        requireSession()
        val snapshot = remote.readWorkspace(account.id)
        requireSession()
        local.applySnapshot(snapshot)
    }

    override suspend fun schedulePending() {
        if (account.role != UserRole.SELLER || !auth.matches(account)) return
        for (orderId in local.pendingOrderIds()) scheduleOrder(orderId)
    }

    override suspend fun scheduleOrder(orderId: String) {
        if (account.role == UserRole.SELLER && auth.matches(account)) {
            enqueueOrder(orderId, ExistingWorkPolicy.KEEP)
        }
    }

    override suspend fun retryOrder(orderId: String) {
        requireSession(UserRole.SELLER)
        local.retryOutbox(orderId)
        // The previous worker may still be finishing after persisting the visible error.
        try {
            enqueueOrder(orderId, ExistingWorkPolicy.REPLACE)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            local.markOutboxFailed(orderId, "No se pudo programar el envío.")
            throw error
        }
    }

    override suspend fun decideOrder(orderId: String, status: OrderStatus) = mutations.withLock {
        requireSession(UserRole.SUPERVISOR)
        remote.decideOrder(account.id, orderId, status)
        requireSession(UserRole.SUPERVISOR)
        local.cacheDecision(orderId, status)
    }

    override suspend fun adjustStock(sku: String, difference: Int) = mutations.withLock {
        requireSession(UserRole.ADMIN)
        val product = remote.adjustStock(account.id, sku, difference)
        requireSession(UserRole.ADMIN)
        local.updateCachedProduct(product)
    }

    override fun close() = local.close()

    private fun requireSession(role: UserRole = account.role) {
        val active = (auth.state.value as? AuthState.SignedIn)?.account
            ?: throw WorkspaceRequestException(WorkspaceFailure.AUTH_REQUIRED)
        if (active.id != account.id || active.role != account.role) {
            throw WorkspaceRequestException(WorkspaceFailure.SESSION_CHANGED)
        }
        if (active.role != role) throw WorkspaceRequestException(WorkspaceFailure.FORBIDDEN)
    }

    private suspend fun enqueueOrder(orderId: String, policy: ExistingWorkPolicy) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<SubmitOrderWorker>()
            .setInputData(
                workDataOf(
                    SubmitOrderWorker.ACCOUNT_ID to account.id,
                    SubmitOrderWorker.WORKSPACE_KEY to workspaceKey,
                    SubmitOrderWorker.ORDER_ID to orderId
                )
            )
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork("campostock-submit-$workspaceKey-$orderId", policy, request)
            .await()
    }
}

internal fun accountWorkspaceKey(projectUrl: String, accountId: String): String =
    MessageDigest.getInstance("SHA-256")
        .digest("$projectUrl\n$accountId".encodeToByteArray())
        .joinToString("") { "%02x".format(it) }

internal fun workspaceDatabaseName(workspaceKey: String): String = "campostock-$workspaceKey.db"

internal fun AuthRepository.matches(account: AuthAccount): Boolean {
    val active = (state.value as? AuthState.SignedIn)?.account ?: return false
    return active.id == account.id && active.role == account.role
}
