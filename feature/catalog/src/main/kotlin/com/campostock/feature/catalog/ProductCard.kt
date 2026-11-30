package com.campostock.feature.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.campostock.domain.model.Product
import com.campostock.domain.model.UserRole
import com.campostock.ui.Green
import com.campostock.ui.Ink
import com.campostock.ui.Muted
import com.campostock.ui.formatPrice

@Composable
fun ProductCard(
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
                Modifier.size(56.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(categoryTint(product.category)),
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
                    color = if (product.stock < 20) Color(0xFFB66A2A) else Green,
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
                        IconButton(
                            onClick = { onStockChange(product.sku, -1) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Text("−", color = Green, fontWeight = FontWeight.Bold)
                        }
                        Text("${product.stock}", color = Ink, fontSize = 11.sp)
                        IconButton(
                            onClick = { onStockChange(product.sku, 1) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Text("+", color = Green, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                if (role == UserRole.SELLER) {
                    Button(
                        onClick = { onAddToCart(product) },
                        enabled = product.stock > 0,
                        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 3.dp),
                        modifier = Modifier.padding(top = 3.dp)
                    ) {
                        Text("Agregar", fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

private fun categoryTint(category: String): Color = when (category) {
    "Bebidas" -> Color(0xFFE6F2F8)
    "Abarrotes" -> Color(0xFFF3EEDC)
    else -> Color(0xFFEAF3DF)
}
