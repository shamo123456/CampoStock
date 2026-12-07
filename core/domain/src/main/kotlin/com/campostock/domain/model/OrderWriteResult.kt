package com.campostock.domain.model

sealed interface OrderWriteResult {
    data object Success : OrderWriteResult
    data object Forbidden : OrderWriteResult
    data object InvalidOrder : OrderWriteResult
    data object AlreadyExists : OrderWriteResult
    data object NoLongerPending : OrderWriteResult
    data class InsufficientStock(val sku: String, val available: Int) : OrderWriteResult
}
