package com.campostock.feature.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.campostock.domain.model.Product
import com.campostock.domain.model.UserRole
import com.campostock.ui.Ink
import com.campostock.ui.Muted

@Composable
fun CatalogScreen(
    products: List<Product>,
    role: UserRole,
    onStockChange: (String, Int) -> Unit,
    onAddToCart: (Product) -> Unit,
    modifier: Modifier = Modifier
) {
    var query by rememberSaveable { mutableStateOf("") }
    val filteredProducts = remember(products, query) {
        val term = query.trim()
        products.filter {
            it.name.contains(term, ignoreCase = true) || it.sku.contains(term, ignoreCase = true)
        }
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
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().testTag("catalog_search"),
            singleLine = true,
            placeholder = { Text("Buscar producto o SKU") },
            leadingIcon = { Icon(Icons.Outlined.Search, null, tint = Muted) },
            shape = RoundedCornerShape(14.dp)
        )
        Spacer(Modifier.height(12.dp))

        if (filteredProducts.isEmpty()) {
            Text(
                text = if (products.isEmpty()) {
                    "Todavía no hay productos en el catálogo."
                } else {
                    "No encontramos productos para esta búsqueda."
                },
                color = Muted,
                fontSize = 14.sp
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                items(filteredProducts, key = { it.sku }) { product ->
                    ProductCard(product, role, onStockChange, onAddToCart)
                }
            }
        }
    }
}
