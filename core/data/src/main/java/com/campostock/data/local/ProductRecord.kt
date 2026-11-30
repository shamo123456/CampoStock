package com.campostock.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "products")
data class ProductRecord(
    @PrimaryKey val sku: String,
    val name: String,
    val description: String,
    val category: String,
    val unit: String,
    val priceInCents: Long,
    val stock: Int,
    val warehouse: String,
    val emoji: String,
)
