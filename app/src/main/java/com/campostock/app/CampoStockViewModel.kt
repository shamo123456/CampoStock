package com.campostock.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.campostock.domain.model.Customer
import com.campostock.domain.model.Order
import com.campostock.domain.model.OrderLine
import com.campostock.domain.model.OrderStatus
import com.campostock.domain.model.Product
import com.campostock.domain.model.UserRole
import com.campostock.domain.repository.InventoryRepository
import com.campostock.domain.repository.OrdersRepository
import com.campostock.domain.usecase.ObserveOrdersUseCase
import com.campostock.domain.usecase.ObserveProductsUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class CampoStockViewModel(
    private val inventoryRepository: InventoryRepository,
    private val ordersRepository: OrdersRepository,
    private val seedData: suspend () -> Unit
) : ViewModel() {
    data class CartLine(val product: Product, val quantity: Int)

    private val _products = MutableStateFlow<List<Product>>(emptyList())
    val products: StateFlow<List<Product>> = _products.asStateFlow()

    private val _orders = MutableStateFlow<List<Order>>(emptyList())
    val orders: StateFlow<List<Order>> = _orders.asStateFlow()

    private val _role = MutableStateFlow(UserRole.SELLER)
    val role: StateFlow<UserRole> = _role.asStateFlow()

    private val _cart = MutableStateFlow<Map<String, CartLine>>(emptyMap())
    val cart: StateFlow<Map<String, CartLine>> = _cart.asStateFlow()

    init {
        viewModelScope.launch { seedData() }
        viewModelScope.launch {
            ObserveProductsUseCase(inventoryRepository)().collect {
                _products.value =
                    it
            }
        }
        viewModelScope.launch {
            ObserveOrdersUseCase(ordersRepository)().collect {
                _orders.value =
                    it
            }
        }
    }

    fun selectRole(role: UserRole) {
        _role.value = role
    }

    fun updateOrderStatus(orderId: String, status: OrderStatus) {
        viewModelScope.launch { ordersRepository.updateStatus(orderId, status) }
    }

    fun adjustStock(sku: String, difference: Int) {
        viewModelScope.launch { inventoryRepository.adjustStock(sku, difference) }
    }

    fun addToCart(product: Product) {
        val current = _cart.value.toMutableMap()
        val existing = current[product.sku]
        val nextQuantity = (existing?.quantity ?: 0) + 1
        if (nextQuantity <= product.stock) current[product.sku] = CartLine(product, nextQuantity)
        _cart.value = current
    }

    fun updateCartQuantity(sku: String, quantity: Int) {
        val current = _cart.value.toMutableMap()
        val line = current[sku] ?: return
        if (quantity <= 0) {
            current.remove(sku)
        } else if (quantity <= line.product.stock) {
            current[sku] = line.copy(quantity = quantity)
        }
        _cart.value = current
    }

    fun submitDemoOrder(customer: Customer, onSaved: () -> Unit) {
        val lines = _cart.value.values.toList()
        if (lines.isEmpty()) return
        viewModelScope.launch {
            val idSuffix = System.currentTimeMillis().toString().takeLast(5)
            ordersRepository.saveOrder(
                Order(
                    id = "PED-$idSuffix",
                    customer = customer,
                    sellerName = "Alex Rivera",
                    createdAtEpochMillis = System.currentTimeMillis(),
                    status = OrderStatus.PENDING_APPROVAL,
                    lines = lines.map {
                        OrderLine(
                            it.product.sku,
                            it.product.name,
                            it.quantity,
                            it.product.priceInCents
                        )
                    },
                    totalInCents = lines.sumOf { it.product.priceInCents * it.quantity },
                    pendingSync = true
                )
            )
            _cart.value = emptyMap()
            onSaved()
        }
    }
}
