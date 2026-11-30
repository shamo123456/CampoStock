package com.campostock.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.campostock.domain.auth.AuthState
import com.campostock.domain.model.Customer
import com.campostock.domain.model.Order
import com.campostock.domain.model.OrderStatus
import com.campostock.domain.model.Product
import com.campostock.domain.model.UserRole

private val Ink = Color(0xFF17251F)
private val Muted = Color(0xFF7A8981)
private val Green = Color(0xFF176B4B)
private val GreenSoft = Color(0xFFE8F3EC)
private val Canvas = Color(0xFFF7F8F5)
private val Orange = Color(0xFFE6A142)

class MainActivity : ComponentActivity() {
    private val demoViewModel: CampoStockViewModel by viewModels {
        CampoStockViewModelFactory(applicationContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val authentication = (application as CampoStockApplication).authentication
        setContent {
            CampoStockTheme {
                when (authentication) {
                    AuthenticationSetup.Demo -> CampoStockApp(demoViewModel)
                    AuthenticationSetup.Misconfigured -> AuthStartupScreen(
                        "La configuración de Supabase está incompleta o no es válida."
                    )

                    is AuthenticationSetup.Connected -> ConnectedApp(authentication)
                }
            }
        }
    }

    @Composable
    private fun ConnectedApp(configuration: AuthenticationSetup.Connected) {
        val factory = remember(configuration) { AuthViewModel.Factory(configuration.repository) }
        val authViewModel: AuthViewModel = viewModel(factory = factory)
        val session by authViewModel.session.collectAsStateWithLifecycle()
        val form by authViewModel.form.collectAsStateWithLifecycle()
        when (val current = session) {
            AuthState.Restoring -> AuthStartupScreen(form.message, authViewModel::restoreSession)
            AuthState.SignedOut -> SignInScreen(form, authViewModel::signIn)
            is AuthState.SignedIn -> key(current.account) {
                val workspace = authViewModel.workspaceFor(current.account)
                val workspaceFactory = remember(configuration, current.account) {
                    CampoStockViewModelFactory(
                        applicationContext,
                        current.account,
                        configuration.projectUrl
                    )
                }
                val workspaceViewModel: CampoStockViewModel = viewModel(
                    viewModelStoreOwner = workspace,
                    factory = workspaceFactory
                )
                CampoStockApp(
                    viewModel = workspaceViewModel,
                    accountEmail = current.account.email,
                    authForm = form,
                    onSignOut = authViewModel::signOut
                )
            }
        }
    }
}

@Composable
private fun CampoStockTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(
            primary = Green,
            onPrimary = Color.White,
            background = Canvas,
            surface = Color.White,
            onSurface = Ink,
            secondary = Orange
        ),
        content = content
    )
}

@Composable
private fun CampoStockApp(
    viewModel: CampoStockViewModel,
    accountEmail: String? = null,
    authForm: AuthFormState = AuthFormState(),
    onSignOut: () -> Unit = {}
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val products by viewModel.products.collectAsStateWithLifecycle()
    val orders by viewModel.orders.collectAsStateWithLifecycle()
    val role by viewModel.role.collectAsStateWithLifecycle()
    val cart by viewModel.cart.collectAsStateWithLifecycle()
    val orderActions by viewModel.orderActions.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.orderEvents.collect { event ->
            when (event) {
                CampoStockViewModel.OrderEvent.Saved -> {
                    if (selectedTab == 4) selectedTab = 2
                    snackbarHostState.showSnackbar("Pedido guardado en el dispositivo.")
                }

                is CampoStockViewModel.OrderEvent.Message -> {
                    snackbarHostState.showSnackbar(event.text)
                }
            }
        }
    }

    Scaffold(
        containerColor = Canvas,
        topBar = { CampoTopBar { selectedTab = 4 } },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                val items =
                    listOf(
                        "Inicio" to Icons.Outlined.Storefront,
                        "Catálogo" to Icons.Outlined.Inventory2,
                        "Pedidos" to Icons.Outlined.ShoppingBag,
                        "Perfil" to Icons.Outlined.PersonOutline
                    )
                items.forEachIndexed { index, item ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(item.second, contentDescription = item.first) },
                        label = { Text(item.first) }
                    )
                }
            }
        }
    ) { padding ->
        when (selectedTab) {
            0 -> DashboardScreen(
                products = products,
                orders = orders,
                role = role,
                decidingOrderIds = orderActions.decidingOrderIds,
                onOrderStatusChange = viewModel::updateOrderStatus,
                onStockChange = viewModel::adjustStock,
                onAddToCart = viewModel::addToCart,
                onCartClick = { selectedTab = 4 },
                onCatalogClick = { selectedTab = 1 },
                modifier = Modifier.padding(padding)
            )
            1 -> CatalogScreen(
                products,
                role,
                viewModel::adjustStock,
                viewModel::addToCart,
                Modifier.padding(padding)
            )
            2 -> OrdersScreen(
                orders,
                role,
                orderActions.decidingOrderIds,
                viewModel::updateOrderStatus,
                Modifier.padding(padding)
            )
            4 -> CartScreen(
                cart = cart,
                canEdit = role == UserRole.SELLER,
                isSaving = orderActions.saving,
                onQuantityChange = viewModel::updateCartQuantity,
                onSubmit = viewModel::submitDemoOrder,
                modifier = Modifier.padding(padding)
            )
            else -> ProfileScreen(
                role = role,
                onRoleSelected = viewModel::selectRole,
                accountEmail = accountEmail,
                authForm = authForm,
                onSignOut = onSignOut,
                modifier = Modifier.padding(padding)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CampoTopBar(onCartClick: () -> Unit) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Canvas),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Green),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Outlined.Inventory2,
                        null,
                        tint = Color.White,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("CampoStock", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("VENTAS EN CAMPO", fontSize = 9.sp, letterSpacing = 1.4.sp, color = Muted)
                }
            }
        },
        actions = {
            IconButton(onClick = onCartClick) {
                Box {
                    Icon(Icons.Outlined.ShoppingCart, "Carrito", tint = Ink)
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Orange)
                    )
                }
            }
        }
    )
}

@Composable
private fun DashboardScreen(
    products: List<Product>,
    orders: List<Order>,
    role: UserRole,
    decidingOrderIds: Set<String>,
    onOrderStatusChange: (String, OrderStatus) -> Unit,
    onStockChange: (String, Int) -> Unit,
    onAddToCart: (Product) -> Unit,
    onCartClick: () -> Unit,
    onCatalogClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "LUNES, 30 DE NOVIEMBRE",
                        fontSize = 10.sp,
                        letterSpacing = 1.2.sp,
                        color = Muted
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        "Hola, ${if (role == UserRole.SELLER) "Alex" else role.label} 👋",
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold,
                        color = Ink
                    )
                    Text(
                        if (role ==
                            UserRole.SELLER
                        ) {
                            "¿Qué necesitas hoy?"
                        } else {
                            "Panel de ${role.label.lowercase()}"
                        },
                        fontSize = 14.sp,
                        color = Muted
                    )
                }
                Box(
                    Modifier.size(46.dp).clip(CircleShape).background(Color(0xFFE8D5BC)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("AR", color = Color(0xFF70523A), fontWeight = FontWeight.Bold)
                }
            }
        }
        item { OfflineBanner(orders.count { it.pendingSync }) }
        item { SalesSummary(orders) }
        item {
            SectionHeader("Accesos rápidos", "Ver más")
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickAction(
                    "Nuevo pedido",
                    Icons.Outlined.ShoppingCart,
                    Modifier.weight(1f),
                    Green,
                    onCartClick
                )
                QuickAction(
                    "Ver catálogo",
                    Icons.Outlined.Inventory2,
                    Modifier.weight(1f),
                    Color(0xFF52728D),
                    onCatalogClick
                )
                QuickAction(
                    "Clientes",
                    Icons.Outlined.PersonOutline,
                    Modifier.weight(1f),
                    Color(0xFFB17639)
                )
            }
        }
        item {
            SectionHeader("Pedidos recientes", "Ver todos")
            Spacer(Modifier.height(10.dp))
        }
        items(orders.take(3), key = {
            it.id
        }) { order -> OrderCard(order, role, order.id in decidingOrderIds, onOrderStatusChange) }
        item {
            SectionHeader("Productos destacados", "Catálogo")
            Spacer(Modifier.height(10.dp))
        }
        items(products.take(2), key = { it.sku }) { product ->
            ProductCard(product, role, onStockChange, onAddToCart)
        }
    }
}

@Composable
private fun OfflineBanner(pendingSyncCount: Int) {
    Surface(color = Color(0xFFFFF4E2), shape = RoundedCornerShape(12.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Outlined.WifiOff,
                null,
                tint = Color(0xFF9B681D),
                modifier = Modifier.size(17.dp)
            )
            Spacer(Modifier.width(9.dp))
            Text(
                "Modo sin conexión",
                fontSize = 12.sp,
                color = Color(0xFF79551F),
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.weight(1f))
            Text(
                if (pendingSyncCount ==
                    0
                ) {
                    "Datos locales"
                } else {
                    "$pendingSyncCount por sincronizar"
                },
                fontSize = 10.sp,
                color = Color(0xFF9B681D)
            )
        }
    }
}

@Composable
private fun SalesSummary(orders: List<Order>) {
    val totalCents = orders.sumOf { it.totalInCents }
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Green)
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "RESUMEN DE HOY",
                    color = Color(0xFFD4E9DC),
                    fontSize = 10.sp,
                    letterSpacing = 1.2.sp,
                    modifier = Modifier.weight(1f)
                )
                Text("•••", color = Color.White.copy(alpha = .8f), fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                formatPrice(totalCents),
                color = Color.White,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "+12.5%",
                    color = Color(0xFFC7E7B1),
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
                Text("  frente a ayer", color = Color(0xFFD4E9DC), fontSize = 12.sp)
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryMetric(
                    "Pedidos",
                    orders.size.toString().padStart(2, '0'),
                    Modifier.weight(1f)
                )
                SummaryMetric(
                    "Por aprobar",
                    orders.count {
                        it.status == OrderStatus.PENDING_APPROVAL
                    }.toString().padStart(2, '0'),
                    Modifier.weight(1f)
                )
                SummaryMetric(
                    "Clientes",
                    orders
                        .map { it.customer.id }
                        .distinct()
                        .size
                        .toString()
                        .padStart(2, '0'),
                    Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SummaryMetric(label: String, value: String, modifier: Modifier) {
    Column(
        modifier.clip(
            RoundedCornerShape(12.dp)
        ).background(Color.White.copy(alpha = .12f)).padding(10.dp)
    ) {
        Text(value, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Text(label, color = Color(0xFFD4E9DC), fontSize = 10.sp)
    }
}

@Composable
private fun SectionHeader(title: String, action: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            Modifier.weight(1f),
            color = Ink,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )
        Text(action, color = Green, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun QuickAction(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier,
    tint: Color,
    onClick: () -> Unit = {}
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier.size(
                    38.dp
                ).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = .10f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(8.dp))
            Text(
                title,
                fontSize = 10.sp,
                color = Ink,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OrderCard(
    order: Order,
    role: UserRole,
    isDeciding: Boolean,
    onStatusChange: (String, OrderStatus) -> Unit
) {
    Card(
        shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(GreenSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Outlined.ShoppingBag,
                    null,
                    tint = Green,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    order.customer.name,
                    color = Ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "${order.id.take(12).uppercase()} · ${order.lines.sumOf {
                        it.quantity
                    }} unidades",
                    color = Muted,
                    fontSize = 11.sp
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    formatPrice(order.totalInCents),
                    color = Ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    order.status.label(),
                    color = order.status.color(),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        if (role == UserRole.SUPERVISOR && order.status == OrderStatus.PENDING_APPROVAL) {
            Row(
                Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        onStatusChange(order.id, OrderStatus.REJECTED)
                    },
                    enabled = !isDeciding,
                    modifier =
                    Modifier.weight(
                        1f
                    ),
                    colors =
                    ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFFCECEC),
                        contentColor = Color(0xFFB44141)
                    ),
                    contentPadding = PaddingValues(vertical = 7.dp)
                ) {
                    Text("Rechazar")
                }
                Button(
                    onClick = {
                        onStatusChange(order.id, OrderStatus.APPROVED)
                    },
                    enabled = !isDeciding,
                    modifier = Modifier.weight(
                        1f
                    ),
                    contentPadding = PaddingValues(vertical = 7.dp)
                ) {
                    Text("Aprobar")
                }
            }
        }
    }
}

@Composable
private fun CatalogScreen(
    products: List<Product>,
    role: UserRole,
    onStockChange: (String, Int) -> Unit,
    onAddToCart: (Product) -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    val filteredProducts = products.filter {
        it.name.contains(query, ignoreCase = true) ||
            it.sku.contains(query, ignoreCase = true)
    }
    Column(modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Text(
            "Catálogo",
            fontSize = 25.sp,
            color = Ink,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 10.dp)
        )
        Text("Productos y existencias", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(value = query, onValueChange = {
            query = it
        }, modifier = Modifier.fillMaxWidth(), singleLine = true, placeholder = {
            Text("Buscar producto o SKU")
        }, leadingIcon = {
            Icon(Icons.Outlined.Search, null, tint = Muted)
        }, shape = RoundedCornerShape(14.dp))
        Spacer(Modifier.height(12.dp))
        Text(
            "TODAS LAS CATEGORÍAS     BEBIDAS     ABARROTES",
            color = Green,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(12.dp))
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 20.dp)
        ) {
            items(filteredProducts, key = {
                it.sku
            }) { ProductCard(it, role, onStockChange, onAddToCart) }
        }
    }
}

@Composable
private fun ProductCard(
    product: Product,
    role: UserRole,
    onStockChange: (String, Int) -> Unit,
    onAddToCart: (Product) -> Unit
) {
    Card(
        shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(
                    56.dp
                ).clip(RoundedCornerShape(13.dp)).background(categoryTint(product.category)),
                contentAlignment = Alignment.Center
            ) {
                Text(product.emoji, fontSize = 27.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(product.name, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("SKU ${product.sku} · ${product.unit}", color = Muted, fontSize = 10.sp)
                Spacer(Modifier.height(5.dp))
                Text(
                    "Stock: ${product.stock} unidades",
                    color =
                    if (product.stock <
                        20
                    ) {
                        Color(0xFFB66A2A)
                    } else {
                        Green
                    },
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    formatPrice(product.priceInCents),
                    color = Ink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text("por unidad", color = Muted, fontSize = 9.sp)
                if (role == UserRole.ADMIN) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = {
                            onStockChange(product.sku, -1)
                        }, modifier = Modifier.size(28.dp)) {
                            Text("−", color = Green, fontWeight = FontWeight.Bold)
                        }
                        Text("${product.stock}", color = Ink, fontSize = 11.sp)
                        IconButton(onClick = {
                            onStockChange(product.sku, 1)
                        }, modifier = Modifier.size(28.dp)) {
                            Text("+", color = Green, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                if (role == UserRole.SELLER) {
                    Button(
                        onClick = {
                            onAddToCart(product)
                        },
                        enabled = product.stock > 0,
                        contentPadding = PaddingValues(
                            horizontal = 9.dp,
                            vertical = 3.dp
                        ),
                        modifier = Modifier.padding(top = 3.dp)
                    ) {
                        Text("Agregar", fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun OrdersScreen(
    orders: List<Order>,
    role: UserRole,
    decidingOrderIds: Set<String>,
    onStatusChange: (String, OrderStatus) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Text(
            "Pedidos",
            fontSize = 25.sp,
            color = Ink,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 10.dp)
        )
        Text("Seguimiento de tus ventas", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(16.dp))
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 20.dp)
        ) {
            items(orders, key = { it.id }) { order ->
                OrderCard(order, role, order.id in decidingOrderIds, onStatusChange)
            }
        }
    }
}

@Composable
private fun CartScreen(
    cart: Map<String, CampoStockViewModel.CartLine>,
    canEdit: Boolean,
    isSaving: Boolean,
    onQuantityChange: (String, Int) -> Unit,
    onSubmit: (Customer) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCustomer by remember { mutableStateOf(demoCustomers.first()) }
    val total = cart.values.sumOf { it.product.priceInCents * it.quantity }
    val editEnabled = canEdit && !isSaving
    Column(modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Text(
            "Nuevo pedido",
            fontSize = 25.sp,
            color = Ink,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 10.dp)
        )
        Text(
            if (canEdit) {
                "El stock se descuenta cuando un supervisor aprueba el pedido."
            } else {
                "Solo un vendedor puede editar y guardar pedidos."
            },
            color = Muted,
            fontSize = 12.sp
        )
        Spacer(Modifier.height(16.dp))
        if (cart.isEmpty()) {
            Text(
                "Tu carrito está vacío. Agrega productos desde el catálogo.",
                color = Muted,
                fontSize = 14.sp
            )
            return@Column
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            items(cart.values.toList(), key = { it.product.sku }) { line ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(line.product.emoji, fontSize = 24.sp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                line.product.name,
                                color = Ink,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                formatPrice(line.product.priceInCents * line.quantity),
                                color = Green,
                                fontSize = 11.sp
                            )
                        }
                        IconButton(
                            onClick = { onQuantityChange(line.product.sku, line.quantity - 1) },
                            enabled = editEnabled,
                            modifier = Modifier.size(30.dp)
                        ) { Text("−") }
                        Text(line.quantity.toString(), color = Ink, fontSize = 13.sp)
                        IconButton(
                            onClick = { onQuantityChange(line.product.sku, line.quantity + 1) },
                            enabled = editEnabled,
                            modifier = Modifier.size(30.dp)
                        ) { Text("+") }
                    }
                }
            }
            item {
                Spacer(Modifier.height(4.dp))
                Text("Cliente", color = Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(Modifier.height(6.dp))
            }
            items(demoCustomers, key = { it.id }) { customer ->
                val selected = selectedCustomer.id == customer.id
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable(enabled = editEnabled) {
                        selectedCustomer = customer
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) GreenSoft else Color.White
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            customer.name,
                            color = if (selected) Green else Ink,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "${customer.district} · RUC ${customer.taxId}",
                            color = Muted,
                            fontSize = 10.sp
                        )
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("TOTAL DEL PEDIDO", color = Muted, fontSize = 10.sp)
                Text(
                    formatPrice(total),
                    color = Ink,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Button(onClick = { onSubmit(selectedCustomer) }, enabled = editEnabled) {
                Text(if (isSaving) "Guardando…" else "Guardar pedido")
            }
        }
    }
}

private val demoCustomers =
    listOf(
        Customer(
            "CLI-001",
            "Bodega San Martín",
            "20123456789",
            "Jr. Unión 430",
            "Cercado de Lima",
            "987654321"
        ),
        Customer(
            "CLI-002",
            "Minimarket El Sol",
            "20456789012",
            "Av. Brasil 1220",
            "Pueblo Libre",
            "987123456"
        ),
        Customer(
            "CLI-003",
            "Comercial Rivera",
            "20678901234",
            "Av. Próceres 480",
            "San Juan de Lurigancho",
            "986123456"
        )
    )

@Composable
private fun ProfileScreen(
    role: UserRole,
    onRoleSelected: (UserRole) -> Unit,
    accountEmail: String?,
    authForm: AuthFormState,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize().padding(20.dp)) {
        Text("Mi perfil", fontSize = 25.sp, color = Ink, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(20.dp))
        if (accountEmail != null) {
            Text(accountEmail, color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text(role.label, color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(20.dp))
            Text("Sesión de Supabase. Los pedidos se guardan en este dispositivo.", color = Muted)
            Spacer(Modifier.height(12.dp))
            authForm.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = onSignOut, enabled = !authForm.busy) {
                Text(if (authForm.busy) "Cerrando sesión…" else "Cerrar sesión")
            }
            return@Column
        }
        Text(
            if (role ==
                UserRole.SELLER
            ) {
                "Alex Rivera"
            } else {
                "Usuario de ${role.label.lowercase()}"
            },
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            color = Ink
        )
        Text("${role.label} · Lima Metropolitana", fontSize = 13.sp, color = Muted)
        Spacer(Modifier.height(20.dp))
        Text(
            "Cambiar rol de demostración",
            color = Green,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(8.dp))
        UserRole.entries.forEach { availableRole ->
            Button(
                onClick = { onRoleSelected(availableRole) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                colors =
                ButtonDefaults.buttonColors(
                    containerColor =
                    if (availableRole ==
                        role
                    ) {
                        Green
                    } else {
                        GreenSoft
                    },
                    contentColor = if (availableRole == role) Color.White else Green
                )
            ) {
                Text(availableRole.label)
            }
        }
    }
}

private fun formatPrice(cents: Long): String = "S/ %,.2f".format(cents / 100.0)

private fun OrderStatus.label(): String = when (this) {
    OrderStatus.DRAFT -> "Borrador"
    OrderStatus.PENDING_APPROVAL -> "Pendiente"
    OrderStatus.APPROVED -> "Aprobado"
    OrderStatus.REJECTED -> "Rechazado"
    OrderStatus.READY -> "Preparando"
    OrderStatus.IN_TRANSIT -> "En ruta"
    OrderStatus.DELIVERED -> "Entregado"
}

private fun OrderStatus.color(): Color = when (this) {
    OrderStatus.PENDING_APPROVAL -> Color(0xFFB17639)
    OrderStatus.REJECTED -> Color(0xFFB44141)
    OrderStatus.IN_TRANSIT -> Color(0xFF52728D)
    else -> Green
}

private fun categoryTint(category: String): Color = when (category) {
    "Bebidas" -> Color(0xFFE6F2F8)
    "Abarrotes" -> Color(0xFFF3EEDC)
    else -> Color(0xFFEAF3DF)
}
