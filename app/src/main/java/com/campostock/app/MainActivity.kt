package com.campostock.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.campostock.domain.auth.AuthState
import com.campostock.domain.model.Customer
import com.campostock.domain.model.Order
import com.campostock.domain.model.OrderStatus
import com.campostock.domain.model.Product
import com.campostock.domain.model.UserRole
import com.campostock.feature.auth.AuthFormState
import com.campostock.feature.auth.AuthStartupScreen
import com.campostock.feature.auth.AuthViewModel
import com.campostock.feature.auth.SignInScreen
import com.campostock.feature.catalog.CatalogScreen
import com.campostock.feature.catalog.ProductCard
import com.campostock.feature.orders.CartScreen
import com.campostock.feature.orders.OrderCard
import com.campostock.feature.orders.OrdersScreen
import com.campostock.feature.orders.OrdersViewModel
import com.campostock.ui.CampoStockTheme
import com.campostock.ui.Canvas
import com.campostock.ui.Green
import com.campostock.ui.GreenSoft
import com.campostock.ui.Ink
import com.campostock.ui.Muted
import com.campostock.ui.Orange
import com.campostock.ui.formatPrice
import kotlinx.serialization.Serializable
import org.koin.androidx.compose.KoinAndroidContext
import org.koin.androidx.compose.koinViewModel
import org.koin.androidx.viewmodel.ext.android.viewModel
import org.koin.core.parameter.parametersOf

private sealed interface CampoRoute

@Serializable
private data object DashboardRoute : CampoRoute

@Serializable
private data object CatalogRoute : CampoRoute

@Serializable
private data object OrdersRoute : CampoRoute

@Serializable
private data object ProfileRoute : CampoRoute

@Serializable
private data object CartRoute : CampoRoute

private data class BottomTab(val label: String, val icon: ImageVector, val route: CampoRoute)

private val bottomTabs = listOf(
    BottomTab("Inicio", Icons.Outlined.Storefront, DashboardRoute),
    BottomTab("Catálogo", Icons.Outlined.Inventory2, CatalogRoute),
    BottomTab("Pedidos", Icons.Outlined.ShoppingBag, OrdersRoute),
    BottomTab("Perfil", Icons.Outlined.PersonOutline, ProfileRoute)
)
class MainActivity : ComponentActivity() {
    private val demoViewModel: OrdersViewModel by viewModel {
        parametersOf(OrderSession.Demo)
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

                    is AuthenticationSetup.Connected -> KoinAndroidContext {
                        ConnectedApp(authentication)
                    }
                }
            }
        }
    }

    @Composable
    private fun ConnectedApp(configuration: AuthenticationSetup.Connected) {
        val authViewModel: AuthViewModel = koinViewModel { parametersOf(configuration.repository) }
        val accountWorkspaces: AccountWorkspaceViewModel = koinViewModel {
            parametersOf(configuration.repository)
        }
        val session by authViewModel.session.collectAsStateWithLifecycle()
        val form by authViewModel.form.collectAsStateWithLifecycle()
        when (val current = session) {
            AuthState.Restoring -> AuthStartupScreen(form.message, authViewModel::restoreSession)
            AuthState.SignedOut -> SignInScreen(form, authViewModel::signIn)
            is AuthState.SignedIn -> key(current.account) {
                val workspace = accountWorkspaces.workspaceFor(current.account)
                val workspaceViewModel: OrdersViewModel =
                    koinViewModel(viewModelStoreOwner = workspace) {
                        parametersOf(OrderSession.Connected(current.account, configuration))
                    }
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
private fun CampoStockApp(
    viewModel: OrdersViewModel,
    accountEmail: String? = null,
    authForm: AuthFormState = AuthFormState(),
    onSignOut: () -> Unit = {}
) {
    val navController = rememberNavController()
    val entry by navController.currentBackStackEntryAsState()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val orders by viewModel.orders.collectAsStateWithLifecycle()
    val role by viewModel.role.collectAsStateWithLifecycle()
    val cart by viewModel.cart.collectAsStateWithLifecycle()
    val orderActions by viewModel.orderActions.collectAsStateWithLifecycle()
    val sync by viewModel.sync.collectAsStateWithLifecycle()
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val outboxErrors by viewModel.outboxErrors.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val onRetryUpload = if (viewModel.isConnected) viewModel::retryUpload else null

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshWorkspace() }
    LaunchedEffect(entry?.destination) {
        if (entry?.destination?.hasRoute<OrdersRoute>() == true) {
            viewModel.refreshWorkspace()
        }
    }

    LaunchedEffect(viewModel, navController) {
        viewModel.orderEvents.collect { event ->
            when (event) {
                OrdersViewModel.OrderEvent.Saved -> {
                    if (navController.currentDestination?.hasRoute<CartRoute>() == true) {
                        navController.openTab(OrdersRoute)
                    }
                    snackbarHostState.showSnackbar(
                        if (viewModel.isConnected) {
                            "Pedido guardado. Se enviará cuando haya conexión."
                        } else {
                            "Pedido guardado en el dispositivo."
                        }
                    )
                }

                is OrdersViewModel.OrderEvent.Message -> {
                    snackbarHostState.showSnackbar(event.text)
                }
            }
        }
    }

    Scaffold(
        containerColor = Canvas,
        topBar = {
            Column {
                CampoTopBar { navController.openCart() }
                if (viewModel.isConnected) {
                    WorkspaceSyncBar(
                        sync = sync,
                        queuedOrders = orders.count { it.pendingSync && it.id !in outboxErrors },
                        failedOrders = outboxErrors.size,
                        onRefresh = viewModel::refreshWorkspace
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                bottomTabs.forEach { tab ->
                    NavigationBarItem(
                        selected = entry?.destination?.hasRoute(tab.route::class) == true,
                        onClick = { navController.openTab(tab.route) },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = DashboardRoute,
            modifier = Modifier.padding(padding)
        ) {
            composable<DashboardRoute> {
                DashboardScreen(
                    products = products,
                    orders = orders,
                    role = role,
                    decidingOrderIds = orderActions.decidingOrderIds,
                    onOrderStatusChange = viewModel::updateOrderStatus,
                    onStockChange = viewModel::adjustStock,
                    onAddToCart = viewModel::addToCart,
                    onCartClick = { navController.openCart() },
                    onCatalogClick = { navController.openTab(CatalogRoute) },
                    onOrdersClick = { navController.openTab(OrdersRoute) },
                    accountEmail = accountEmail,
                    outboxErrors = outboxErrors,
                    onRetryUpload = onRetryUpload
                )
            }
            composable<CatalogRoute> {
                CatalogScreen(
                    products,
                    role,
                    viewModel::adjustStock,
                    viewModel::addToCart
                )
            }
            composable<OrdersRoute> {
                OrdersScreen(
                    orders = orders,
                    role = role,
                    decidingOrderIds = orderActions.decidingOrderIds,
                    onStatusChange = viewModel::updateOrderStatus,
                    outboxErrors = outboxErrors,
                    onRetryUpload = onRetryUpload
                )
            }
            composable<CartRoute> {
                CartScreen(
                    cart = cart,
                    customers = if (viewModel.isConnected) customers else demoCustomers,
                    canEdit = role == UserRole.SELLER,
                    isSaving = orderActions.saving,
                    onQuantityChange = viewModel::updateCartQuantity,
                    onSubmit = viewModel::submitOrder
                )
            }
            composable<ProfileRoute> {
                ProfileScreen(
                    role = role,
                    onRoleSelected = viewModel::selectRole,
                    accountEmail = accountEmail,
                    authForm = authForm,
                    onSignOut = onSignOut
                )
            }
        }
    }
}

@Composable
private fun WorkspaceSyncBar(
    sync: OrdersViewModel.SyncUiState,
    queuedOrders: Int,
    failedOrders: Int,
    onRefresh: () -> Unit
) {
    val message = sync.message
    val label: String = when {
        sync.refreshing -> "Actualizando datos…"
        message != null -> message
        failedOrders > 0 -> "Envíos pendientes de revisión: $failedOrders"
        queuedOrders > 0 -> "Pedidos por enviar: $queuedOrders"
        else -> "Datos de Supabase"
    }
    Surface(color = GreenSoft) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                label,
                modifier = Modifier.weight(1f),
                color = Ink,
                fontSize = 12.sp
            )
            TextButton(onClick = onRefresh, enabled = !sync.refreshing) { Text("Actualizar") }
        }
    }
}

private fun NavHostController.openTab(route: CampoRoute) {
    if (currentDestination?.hasRoute<CartRoute>() == true) popBackStack()
    if (currentDestination?.hasRoute(route::class) == true) return
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun NavHostController.openCart() {
    navigate(CartRoute) { launchSingleTop = true }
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
    onOrdersClick: () -> Unit,
    accountEmail: String?,
    outboxErrors: Map<String, String>,
    onRetryUpload: ((String) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val name = accountEmail?.substringBefore('@')
        ?: if (role == UserRole.SELLER) "Alex" else role.label
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Hola, $name",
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
                    Text(
                        accountEmail?.take(2)?.uppercase() ?: "AR",
                        color = Color(0xFF70523A),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        if (accountEmail == null) {
            item { OfflineBanner(orders.count { it.pendingSync }) }
        }
        item { SalesSummary(orders) }
        item {
            SectionHeader("Accesos rápidos")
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
            }
        }
        item {
            SectionHeader("Pedidos recientes", "Ver todos", onOrdersClick)
            Spacer(Modifier.height(10.dp))
        }
        items(orders.take(3), key = { it.id }) { order ->
            OrderCard(
                order,
                role,
                order.id in decidingOrderIds,
                onOrderStatusChange,
                outboxErrors[order.id],
                onRetryUpload
            )
        }
        item {
            SectionHeader("Productos destacados", "Catálogo", onCatalogClick)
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
                "Almacenamiento local",
                fontSize = 12.sp,
                color = Color(0xFF79551F),
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.weight(1f))
            Text(
                if (pendingSyncCount ==
                    0
                ) {
                    "Sin cambios pendientes"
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
            Text(
                "Importe de pedidos registrados",
                color = Color(0xFFD4E9DC),
                fontSize = 12.sp
            )
            Spacer(Modifier.height(8.dp))
            Text(
                formatPrice(totalCents),
                color = Color.White,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold
            )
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
private fun SectionHeader(title: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            Modifier.weight(1f),
            color = Ink,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )
        if (action != null && onAction != null) {
            TextButton(onClick = onAction) { Text(action, color = Green, fontSize = 12.sp) }
        }
    }
}

@Composable
private fun QuickAction(
    title: String,
    icon: ImageVector,
    modifier: Modifier,
    tint: Color,
    onClick: () -> Unit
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
            Text("Sesión de Supabase", color = Muted)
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
