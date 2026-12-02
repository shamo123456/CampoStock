package com.campostock.feature.orders

import com.campostock.domain.sync.WorkspaceFailure
import com.campostock.domain.sync.WorkspaceRequestException

fun WorkspaceRequestException.syncMessage(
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
