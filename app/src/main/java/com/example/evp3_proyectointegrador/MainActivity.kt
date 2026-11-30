package com.example.evp3_proyectointegrador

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
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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

private val Ink = Color(0xFF17251F)
private val Muted = Color(0xFF7A8981)
private val Green = Color(0xFF176B4B)
private val GreenSoft = Color(0xFFE8F3EC)
private val Canvas = Color(0xFFF7F8F5)
private val Orange = Color(0xFFE6A142)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { CampoStockApp() }
    }
}

@Composable
private fun CampoStockApp() {
    var selectedTab by remember { mutableIntStateOf(0) }
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(
            primary = Green,
            onPrimary = Color.White,
            background = Canvas,
            surface = Color.White,
            onSurface = Ink,
            secondary = Orange,
        ),
    ) {
        Scaffold(
            containerColor = Canvas,
            topBar = { CampoTopBar() },
            bottomBar = {
                NavigationBar(containerColor = Color.White) {
                    val items = listOf(
                        "Inicio" to Icons.Outlined.Storefront,
                        "Catálogo" to Icons.Outlined.Inventory2,
                        "Pedidos" to Icons.Outlined.ShoppingBag,
                        "Perfil" to Icons.Outlined.PersonOutline,
                    )
                    items.forEachIndexed { index, item ->
                        NavigationBarItem(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            icon = { Icon(item.second, contentDescription = item.first) },
                            label = { Text(item.first) },
                        )
                    }
                }
            },
        ) { padding ->
            when (selectedTab) {
                0 -> DashboardScreen(Modifier.padding(padding))
                1 -> CatalogScreen(Modifier.padding(padding))
                2 -> OrdersScreen(Modifier.padding(padding))
                else -> ProfileScreen(Modifier.padding(padding))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CampoTopBar() {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Canvas),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Green),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Inventory2, null, tint = Color.White, modifier = Modifier.size(21.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("CampoStock", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("VENTAS EN CAMPO", fontSize = 9.sp, letterSpacing = 1.4.sp, color = Muted)
                }
            }
        },
        actions = {
            IconButton(onClick = {}) {
                Box {
                    Icon(Icons.Outlined.ShoppingCart, "Carrito", tint = Ink)
                    Box(
                        Modifier.align(Alignment.TopEnd).size(8.dp).clip(CircleShape).background(Orange),
                    )
                }
            }
        },
    )
}

@Composable
private fun DashboardScreen(modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("LUNES, 30 DE NOVIEMBRE", fontSize = 10.sp, letterSpacing = 1.2.sp, color = Muted)
                    Spacer(Modifier.height(5.dp))
                    Text("Hola, Alex 👋", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text("¿Qué necesitas hoy?", fontSize = 14.sp, color = Muted)
                }
                Box(Modifier.size(46.dp).clip(CircleShape).background(Color(0xFFE8D5BC)), contentAlignment = Alignment.Center) {
                    Text("AR", color = Color(0xFF70523A), fontWeight = FontWeight.Bold)
                }
            }
        }
        item { OfflineBanner() }
        item { SalesSummary() }
        item {
            SectionHeader("Accesos rápidos", "Ver más")
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickAction("Nuevo pedido", Icons.Outlined.ShoppingCart, Modifier.weight(1f), Green)
                QuickAction("Ver catálogo", Icons.Outlined.Inventory2, Modifier.weight(1f), Color(0xFF52728D))
                QuickAction("Clientes", Icons.Outlined.PersonOutline, Modifier.weight(1f), Color(0xFFB17639))
            }
        }
        item {
            SectionHeader("Pedidos recientes", "Ver todos")
            Spacer(Modifier.height(10.dp))
        }
        items(sampleOrders, key = { it.code }) { order -> OrderCard(order) }
        item {
            SectionHeader("Productos destacados", "Catálogo")
            Spacer(Modifier.height(10.dp))
        }
        items(sampleProducts.take(2), key = { it.sku }) { product -> ProductCard(product) }
    }
}

@Composable
private fun OfflineBanner() {
    Surface(color = Color(0xFFFFF4E2), shape = RoundedCornerShape(12.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.WifiOff, null, tint = Color(0xFF9B681D), modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(9.dp))
            Text("Modo sin conexión", fontSize = 12.sp, color = Color(0xFF79551F), fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text("Datos actualizados 9:41", fontSize = 10.sp, color = Color(0xFF9B681D))
        }
    }
}

@Composable
private fun SalesSummary() {
    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Green)) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("RESUMEN DE HOY", color = Color(0xFFD4E9DC), fontSize = 10.sp, letterSpacing = 1.2.sp, modifier = Modifier.weight(1f))
                Text("•••", color = Color.White.copy(alpha = .8f), fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            Text("S/ 2,840.00", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("+12.5%", color = Color(0xFFC7E7B1), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("  frente a ayer", color = Color(0xFFD4E9DC), fontSize = 12.sp)
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryMetric("Pedidos", "08", Modifier.weight(1f))
                SummaryMetric("Por aprobar", "03", Modifier.weight(1f))
                SummaryMetric("Clientes", "12", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SummaryMetric(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = .12f)).padding(10.dp)) {
        Text(value, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Text(label, color = Color(0xFFD4E9DC), fontSize = 10.sp)
    }
}

@Composable
private fun SectionHeader(title: String, action: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(action, color = Green, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun QuickAction(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, tint: Color) {
    Card(onClick = {}, modifier = modifier, shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = .10f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(8.dp))
            Text(title, fontSize = 10.sp, color = Ink, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun OrderCard(order: DemoOrder) {
    Card(shape = RoundedCornerShape(15.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(GreenSoft), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.ShoppingBag, null, tint = Green, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(order.customer, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("${order.code} · ${order.items} productos", color = Muted, fontSize = 11.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(order.total, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(order.status, color = order.statusColor, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun CatalogScreen(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Text("Catálogo", fontSize = 25.sp, color = Ink, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
        Text("Productos y existencias", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(16.dp))
        Surface(color = Color.White, shape = RoundedCornerShape(14.dp)) {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Search, null, tint = Muted)
                Spacer(Modifier.width(10.dp))
                Text("Buscar producto o SKU", color = Muted, fontSize = 14.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("TODAS LAS CATEGORÍAS     BEBIDAS     ABARROTES", color = Green, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
            items(sampleProducts, key = { it.sku }) { ProductCard(it) }
        }
    }
}

@Composable
private fun ProductCard(product: DemoProduct) {
    Card(shape = RoundedCornerShape(15.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(13.dp)).background(product.tint), contentAlignment = Alignment.Center) {
                Text(product.emoji, fontSize = 27.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(product.name, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("SKU ${product.sku} · ${product.unit}", color = Muted, fontSize = 10.sp)
                Spacer(Modifier.height(5.dp))
                Text("Stock: ${product.stock} unidades", color = if (product.stock < 20) Color(0xFFB66A2A) else Green, fontSize = 10.sp, fontWeight = FontWeight.Medium)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(product.price, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("por unidad", color = Muted, fontSize = 9.sp)
            }
        }
    }
}

@Composable
private fun OrdersScreen(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Text("Pedidos", fontSize = 25.sp, color = Ink, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
        Text("Seguimiento de tus ventas", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(16.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
            items(sampleOrders, key = { it.code }) { OrderCard(it) }
        }
    }
}

@Composable
private fun ProfileScreen(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(20.dp)) {
        Text("Mi perfil", fontSize = 25.sp, color = Ink, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(20.dp))
        Text("Alex Rivera", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Ink)
        Text("Vendedor · Lima Metropolitana", fontSize = 13.sp, color = Muted)
        Spacer(Modifier.height(20.dp))
        Text("Cuenta de demostración", color = Green, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text("En la versión completa, el administrador podrá asignar roles y zonas de venta.", color = Muted, fontSize = 13.sp)
    }
}

private data class DemoOrder(val code: String, val customer: String, val items: Int, val total: String, val status: String, val statusColor: Color)
private data class DemoProduct(val sku: String, val name: String, val unit: String, val price: String, val stock: Int, val emoji: String, val tint: Color)

private val sampleOrders = listOf(
    DemoOrder("PED-1048", "Bodega San Martín", 6, "S/ 486.50", "Pendiente", Color(0xFFB17639)),
    DemoOrder("PED-1047", "Minimarket El Sol", 4, "S/ 328.00", "Aprobado", Green),
    DemoOrder("PED-1046", "Comercial Rivera", 9, "S/ 1,245.90", "En ruta", Color(0xFF52728D)),
)

private val sampleProducts = listOf(
    DemoProduct("BEB-001", "Agua mineral 625 ml", "Pack x 12", "S/ 18.50", 84, "💧", Color(0xFFE6F2F8)),
    DemoProduct("BEB-014", "Jugo de naranja 1 L", "Caja x 6", "S/ 32.00", 16, "🍊", Color(0xFFFFF0DB)),
    DemoProduct("ABA-021", "Arroz extra 5 kg", "Bolsa", "S/ 24.90", 42, "🌾", Color(0xFFF3EEDC)),
    DemoProduct("LIM-008", "Detergente limón 900 g", "Unidad", "S/ 12.40", 28, "🧼", Color(0xFFEAF3DF)),
)
