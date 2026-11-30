package com.campostock.ui

import java.math.BigDecimal
import java.util.Locale

private val peru = Locale.forLanguageTag("es-PE")

fun formatPrice(cents: Long): String = "S/ %,.2f".format(peru, BigDecimal.valueOf(cents, 2))
