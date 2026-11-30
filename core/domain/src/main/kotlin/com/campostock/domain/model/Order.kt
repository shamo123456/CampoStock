package com.campostock.domain.model

enum class OrderStatus { DRAFT, PENDING_APPROVAL, APPROVED, REJECTED, READY, IN_TRANSIT, DELIVERED }

data class OrderLine(
    val sku: String,
    val productName: String,
    val quantity: Int,
    val unitPriceInCents: Long,
)

data class Customer(
    val id: String,
    val name: String,
    val taxId: String,
    val address: String,
    val district: String,
    val phone: String,
)

data class Order(
    val id: String,
    val customer: Customer,
    val sellerName: String,
    val createdAtEpochMillis: Long,
    val status: OrderStatus,
    val lines: List<OrderLine>,
    val totalInCents: Long,
    val pendingSync: Boolean,
)
