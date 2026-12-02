package com.campostock.feature.orders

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.campostock.domain.model.Order
import com.campostock.domain.model.OrderStatus
import com.campostock.domain.model.UserRole
import com.campostock.ui.Green
import com.campostock.ui.GreenSoft
import com.campostock.ui.Ink
import com.campostock.ui.Muted
import com.campostock.ui.formatPrice

@Composable
fun OrderCard(
    order: Order,
    role: UserRole,
    isDeciding: Boolean,
    onStatusChange: (String, OrderStatus) -> Unit,
    uploadError: String?,
    onRetryUpload: ((String) -> Unit)?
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
                if (onRetryUpload != null && order.pendingSync && uploadError == null) {
                    Text("Por enviar", color = Muted, fontSize = 10.sp)
                }
            }
        }
        if (role == UserRole.SELLER && uploadError != null && onRetryUpload != null) {
            Column(Modifier.padding(horizontal = 14.dp)) {
                Text(uploadError, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                TextButton(onClick = { onRetryUpload(order.id) }) { Text("Reintentar envío") }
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
fun OrdersScreen(
    orders: List<Order>,
    role: UserRole,
    decidingOrderIds: Set<String>,
    onStatusChange: (String, OrderStatus) -> Unit,
    outboxErrors: Map<String, String>,
    onRetryUpload: ((String) -> Unit)?,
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
        Text(
            if (role == UserRole.SUPERVISOR && onRetryUpload != null) {
                "Conéctate a internet para aprobar o rechazar pedidos."
            } else {
                "Seguimiento de tus pedidos"
            },
            color = Muted,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(16.dp))
        if (orders.isEmpty()) {
            Text("Todavía no hay pedidos.", color = Muted, fontSize = 14.sp)
        }
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 20.dp)
        ) {
            items(orders, key = { it.id }) { order ->
                OrderCard(
                    order,
                    role,
                    order.id in decidingOrderIds,
                    onStatusChange,
                    outboxErrors[order.id],
                    onRetryUpload
                )
            }
        }
    }
}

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
