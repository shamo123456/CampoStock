package com.campostock.feature.orders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.campostock.domain.model.Customer
import com.campostock.domain.model.Order
import com.campostock.domain.model.OrderLine
import com.campostock.domain.model.OrderStatus
import com.campostock.domain.model.OrderWriteResult
import com.campostock.domain.model.Product
import com.campostock.domain.model.UserRole
import com.campostock.domain.repository.InventoryRepository
import com.campostock.domain.repository.OrdersRepository
import com.campostock.domain.sync.WorkspaceFailure
import com.campostock.domain.sync.WorkspaceRequestException
import com.campostock.domain.usecase.DecideOrderUseCase
import com.campostock.domain.usecase.ObserveOrdersUseCase
import com.campostock.domain.usecase.ObserveProductsUseCase
import com.campostock.domain.usecase.SubmitOrderUseCase
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class OrdersViewModel(
    private val inventoryRepository: InventoryRepository,
    ordersRepository: OrdersRepository,
    seedData: suspend () -> Unit,
    initialRole: UserRole,
    private val sellerName: String,
    private val closeDatabase: () -> Unit,
    private val connectedWorkspace: OrderWorkspace? = null
) : ViewModel() {
    data class CartLine(val product: Product, val quantity: Int)

    data class OrderActionsUiState(
        val saving: Boolean = false,
        val decidingOrderIds: Set<String> = emptySet()
    )

    data class SyncUiState(val refreshing: Boolean = false, val message: String? = null)

    sealed interface OrderEvent {
        data object Saved : OrderEvent
        data class Message(val text: String) : OrderEvent
    }

    private val submitOrderUseCase = SubmitOrderUseCase(ordersRepository)
    private val decideOrder = DecideOrderUseCase(ordersRepository)

    private val _products = MutableStateFlow<List<Product>>(emptyList())
    val products: StateFlow<List<Product>> = _products.asStateFlow()

    private val _orders = MutableStateFlow<List<Order>>(emptyList())
    val orders: StateFlow<List<Order>> = _orders.asStateFlow()

    private val _role = MutableStateFlow(initialRole)
    val role: StateFlow<UserRole> = _role.asStateFlow()

    private val _cart = MutableStateFlow<Map<String, CartLine>>(emptyMap())
    val cart: StateFlow<Map<String, CartLine>> = _cart.asStateFlow()

    private val _orderActions = MutableStateFlow(OrderActionsUiState())
    val orderActions: StateFlow<OrderActionsUiState> = _orderActions.asStateFlow()

    val isConnected = connectedWorkspace != null
    val customers = (connectedWorkspace?.customers ?: flowOf(emptyList()))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val outboxErrors = (connectedWorkspace?.outboxErrors ?: flowOf(emptyMap()))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _sync = MutableStateFlow(SyncUiState(refreshing = isConnected))
    val sync: StateFlow<SyncUiState> = _sync.asStateFlow()
    private val refreshRequests = Channel<Unit>(Channel.CONFLATED)

    private val _orderEvents = Channel<OrderEvent>(Channel.BUFFERED)
    val orderEvents = _orderEvents.receiveAsFlow()

    init {
        if (connectedWorkspace == null) {
            viewModelScope.launch { seedData() }
        } else {
            viewModelScope.launch {
                refreshRequests.receiveAsFlow().collect { refreshConnectedData(connectedWorkspace) }
            }
            refreshWorkspace()
        }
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
        if (!isConnected) _role.value = role
    }

    fun refreshWorkspace() {
        if (isConnected) refreshRequests.trySend(Unit)
    }

    fun retryUpload(orderId: String) {
        val workspace = connectedWorkspace ?: return
        if (_role.value != UserRole.SELLER) return
        viewModelScope.launch {
            try {
                workspace.retryOrder(orderId)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                showOrderMessage("No se pudo reprogramar el envío. Inténtalo de nuevo.")
            }
        }
    }

    fun updateOrderStatus(orderId: String, status: OrderStatus) {
        val role = _role.value
        if (orderId in _orderActions.value.decidingOrderIds) return
        _orderActions.value = _orderActions.value.copy(
            decidingOrderIds = _orderActions.value.decidingOrderIds + orderId
        )
        viewModelScope.launch {
            try {
                val result = if (connectedWorkspace == null) {
                    decideOrder(orderId, status, role)
                } else if (role == UserRole.SUPERVISOR) {
                    connectedWorkspace.decideOrder(orderId, status)
                    refreshWorkspace()
                    OrderWriteResult.Success
                } else {
                    OrderWriteResult.Forbidden
                }
                when (result) {
                    OrderWriteResult.Success -> showOrderMessage(
                        if (status == OrderStatus.APPROVED) {
                            "Pedido aprobado. Se descontó el stock."
                        } else {
                            "Pedido rechazado."
                        }
                    )

                    else -> showOrderMessage(result.message())
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: WorkspaceRequestException) {
                showOrderMessage(error.syncMessage("Conéctate a internet para decidir pedidos."))
                if (error.kind == WorkspaceFailure.CONFLICT) refreshWorkspace()
            } catch (_: Exception) {
                showOrderMessage("No se pudo actualizar el pedido. Inténtalo de nuevo.")
            } finally {
                _orderActions.value = _orderActions.value.copy(
                    decidingOrderIds = _orderActions.value.decidingOrderIds - orderId
                )
            }
        }
    }

    fun adjustStock(sku: String, difference: Int) {
        if (_role.value != UserRole.ADMIN) return
        viewModelScope.launch {
            try {
                if (connectedWorkspace == null) {
                    inventoryRepository.adjustStock(sku, difference)
                } else {
                    connectedWorkspace.adjustStock(sku, difference)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: WorkspaceRequestException) {
                showOrderMessage(error.syncMessage("Conéctate a internet para ajustar el stock."))
            } catch (_: Exception) {
                showOrderMessage("No se pudo ajustar el inventario.")
            }
        }
    }

    fun addToCart(product: Product) {
        if (_role.value != UserRole.SELLER || _orderActions.value.saving) return
        val latestProduct = _products.value.firstOrNull { it.sku == product.sku } ?: product
        val current = _cart.value.toMutableMap()
        val quantity = current[product.sku]?.quantity ?: 0
        if (quantity >= latestProduct.stock) {
            showOrderMessage("No hay más unidades disponibles de ${latestProduct.name}.")
            return
        }
        current[product.sku] = CartLine(latestProduct, quantity + 1)
        _cart.value = current
    }

    fun updateCartQuantity(sku: String, quantity: Int) {
        if (_role.value != UserRole.SELLER || _orderActions.value.saving) return
        val current = _cart.value.toMutableMap()
        val line = current[sku] ?: return
        val latestProduct = _products.value.firstOrNull { it.sku == sku } ?: line.product
        if (quantity <= 0) {
            current.remove(sku)
        } else if (quantity < line.quantity || quantity <= latestProduct.stock) {
            current[sku] = CartLine(latestProduct, quantity)
        } else {
            showOrderMessage("No hay más unidades disponibles de ${latestProduct.name}.")
            return
        }
        _cart.value = current
    }

    fun submitOrder(customer: Customer) {
        if (_orderActions.value.saving) return
        val role = _role.value
        val lines = _cart.value.values.toList()
        if (lines.isEmpty()) return
        _orderActions.value = _orderActions.value.copy(saving = true)
        viewModelScope.launch {
            try {
                val orderId = "PED-${UUID.randomUUID()}"
                val result = submitOrderUseCase(
                    Order(
                        id = orderId,
                        customer = customer,
                        sellerName = sellerName,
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
                    ),
                    role
                )
                if (result == OrderWriteResult.Success) {
                    _cart.value = emptyMap()
                    val scheduled = try {
                        connectedWorkspace?.scheduleOrder(orderId)
                        true
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        false
                    }
                    _orderEvents.send(OrderEvent.Saved)
                    if (!scheduled) showOrderMessage("Puedes reanudar el envío desde Actualizar.")
                } else {
                    showOrderMessage(result.message())
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                showOrderMessage("No se pudo guardar el pedido. Inténtalo de nuevo.")
            } finally {
                _orderActions.value = _orderActions.value.copy(saving = false)
            }
        }
    }

    private suspend fun refreshConnectedData(workspace: OrderWorkspace) {
        _sync.value = SyncUiState(refreshing = true)
        val schedulingMessage = try {
            workspace.schedulePending()
            null
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            "No se pudo reanudar el envío de pedidos."
        }
        val message = try {
            workspace.refresh()
            schedulingMessage
        } catch (error: CancellationException) {
            throw error
        } catch (error: WorkspaceRequestException) {
            android.util.Log.e("CampoStockSync", "Error de Supabase: ${error.kind}", error)
            error.syncMessage("Conexión no disponible. Mostrando datos guardados.")
        } catch (error: Exception) {
            android.util.Log.e("CampoStockSync", "Error al procesar la sincronización", error)
            "No se pudo actualizar. Mostrando datos guardados."
        }
        _sync.value = SyncUiState(message = message)
    }

    private fun showOrderMessage(message: String) {
        _orderEvents.trySend(OrderEvent.Message(message))
    }

    override fun onCleared() {
        closeDatabase()
    }

    private fun OrderWriteResult.message(): String = when (this) {
        OrderWriteResult.Success -> "Pedido guardado."
        OrderWriteResult.Forbidden -> "Tu rol actual no permite esta operación."
        OrderWriteResult.InvalidOrder -> "Revisa los datos y las cantidades del pedido."
        OrderWriteResult.AlreadyExists -> "El pedido ya existe. Intenta guardarlo de nuevo."
        OrderWriteResult.NoLongerPending -> "Este pedido ya no está pendiente de aprobación."
        is OrderWriteResult.InsufficientStock ->
            "Stock insuficiente para $sku ($available disponibles)."
    }
}
