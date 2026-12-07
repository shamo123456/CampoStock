package com.campostock.data.local

import com.campostock.domain.model.Customer
import com.campostock.domain.model.Order
import com.campostock.domain.model.OrderLine
import com.campostock.domain.model.OrderStatus
import com.campostock.domain.model.Product
import com.campostock.domain.model.UserRole

internal fun CustomerRecord.toDomain() = Customer(id, name, taxId, address, district, phone)

internal fun Customer.toRecord() = CustomerRecord(id, name, taxId, address, district, phone)

internal fun ProductRecord.toDomain() =
    Product(sku, name, description, category, unit, priceInCents, stock, warehouse, emoji)

internal fun Product.toRecord() =
    ProductRecord(sku, name, description, category, unit, priceInCents, stock, warehouse, emoji)

internal fun OrderRecord.toDomain(lines: List<OrderLineRecord>) = Order(
    id = id,
    customer = Customer(
        customerId,
        customerName,
        customerTaxId,
        customerAddress,
        customerDistrict,
        customerPhone
    ),
    sellerName = sellerName,
    createdAtEpochMillis = createdAtEpochMillis,
    status = OrderStatus.valueOf(status),
    lines = lines.map(OrderLineRecord::toDomain),
    totalInCents = totalInCents,
    pendingSync = pendingSync
)

internal fun Order.toRecord(cachedForRole: UserRole? = null) = OrderRecord(
    id = id,
    customerId = customer.id,
    customerName = customer.name,
    customerTaxId = customer.taxId,
    customerAddress = customer.address,
    customerDistrict = customer.district,
    customerPhone = customer.phone,
    sellerName = sellerName,
    createdAtEpochMillis = createdAtEpochMillis,
    status = status.name,
    totalInCents = totalInCents,
    pendingSync = pendingSync,
    cachedForRole = cachedForRole?.name
)

internal fun OrderLineRecord.toDomain() = OrderLine(sku, productName, quantity, unitPriceInCents)

internal fun OrderLine.toRecord(orderId: String) = OrderLineRecord(
    orderId = orderId,
    sku = sku,
    productName = productName,
    quantity = quantity,
    unitPriceInCents = unitPriceInCents
)
