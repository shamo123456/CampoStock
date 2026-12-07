package com.campostock.feature.orders

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.campostock.domain.model.Customer
import com.campostock.ui.Green
import com.campostock.ui.GreenSoft
import com.campostock.ui.Ink
import com.campostock.ui.Muted
import com.campostock.ui.formatPrice

@Composable
fun CartScreen(
    cart: Map<String, OrdersViewModel.CartLine>,
    customers: List<Customer>,
    canEdit: Boolean,
    isSaving: Boolean,
    onQuantityChange: (String, Int) -> Unit,
    onSubmit: (Customer) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCustomerId by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedCustomer = customers.firstOrNull { it.id == selectedCustomerId }
        ?: customers.firstOrNull()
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
                if (customers.isEmpty()) {
                    Text("Actualiza los datos para descargar clientes.", color = Muted)
                }
            }
            items(customers, key = { it.id }) { customer ->
                val selected = selectedCustomer?.id == customer.id
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable(enabled = editEnabled) {
                        selectedCustomerId = customer.id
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
            Button(
                onClick = { selectedCustomer?.let(onSubmit) },
                enabled = editEnabled && selectedCustomer != null
            ) {
                Text(if (isSaving) "Guardando…" else "Guardar pedido")
            }
        }
    }
}
