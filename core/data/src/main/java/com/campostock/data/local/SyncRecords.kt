package com.campostock.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

@Entity(tableName = "customers")
data class CustomerRecord(
    @PrimaryKey val id: String,
    val name: String,
    val taxId: String,
    val address: String,
    val district: String,
    val phone: String
)

@Entity(
    tableName = "order_outbox",
    foreignKeys = [
        ForeignKey(
            entity = OrderRecord::class,
            parentColumns = ["id"],
            childColumns = ["orderId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class OutboxRecord(@PrimaryKey val orderId: String, val errorMessage: String? = null)
