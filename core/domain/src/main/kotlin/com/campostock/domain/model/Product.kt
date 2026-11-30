package com.campostock.domain.model

data class Product(
    val sku: String,
    val name: String,
    val description: String,
    val category: String,
    val unit: String,
    val priceInCents: Long,
    val stock: Int,
    val warehouse: String,
    val emoji: String,
)
