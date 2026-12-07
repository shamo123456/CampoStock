package com.campostock.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "orders")
data class OrderRecord(
    @PrimaryKey val id: String,
    val customerId: String,
    val customerName: String,
    val customerTaxId: String,
    val customerAddress: String,
    val customerDistrict: String,
    val customerPhone: String,
    val sellerName: String,
    val createdAtEpochMillis: Long,
    val status: String,
    val totalInCents: Long,
    val pendingSync: Boolean,
    @ColumnInfo(defaultValue = "NULL") val cachedForRole: String? = null
)

@Entity(tableName = "order_lines", indices = [Index("orderId")])
data class OrderLineRecord(
    @PrimaryKey(autoGenerate = true) val lineId: Long = 0,
    val orderId: String,
    val sku: String,
    val productName: String,
    val quantity: Int,
    val unitPriceInCents: Long
)

data class OrderWithLines(
    @Embedded val order: OrderRecord,
    @Relation(parentColumn = "id", entityColumn = "orderId")
    val lines: List<OrderLineRecord>
)

data class ConnectedOrderWithLines(
    @Embedded val order: OrderRecord,
    @Relation(parentColumn = "id", entityColumn = "orderId")
    val lines: List<OrderLineRecord>,
    val queued: Boolean
)
