package com.campostock.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.campostock.domain.model.Product
import com.campostock.domain.model.UserRole
import com.campostock.feature.catalog.CatalogScreen
import com.campostock.ui.CampoStockTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CatalogScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun displaysProductsAndFiltersBySku() {
        compose.setContent {
            CampoStockTheme {
                CatalogScreen(
                    products = listOf(product("BEB-1", "Agua"), product("ABA-2", "Arroz")),
                    role = UserRole.SELLER,
                    onStockChange = { _, _ -> },
                    onAddToCart = {}
                )
            }
        }

        compose.onNodeWithText("Agua").assertIsDisplayed()
        compose.onNodeWithText("Arroz").assertIsDisplayed()

        val search = compose.onNodeWithTag("catalog_search")
        search.performTextInput("  aba-2  ")
        compose.onNodeWithText("Agua").assertDoesNotExist()
        compose.onNodeWithText("Arroz").assertIsDisplayed()

        search.performTextClearance()
        search.performTextInput("inexistente")
        compose.onNodeWithText("No encontramos productos para esta búsqueda.").assertIsDisplayed()
    }

    private fun product(sku: String, name: String) = Product(
        sku = sku,
        name = name,
        description = "",
        category = "Alimentos",
        unit = "unidad",
        priceInCents = 150,
        stock = 5,
        warehouse = "Lima",
        emoji = ""
    )
}
