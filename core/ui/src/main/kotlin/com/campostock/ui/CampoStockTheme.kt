package com.campostock.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Ink = Color(0xFF17251F)
val Muted = Color(0xFF7A8981)
val Green = Color(0xFF176B4B)
val GreenSoft = Color(0xFFE8F3EC)
val Canvas = Color(0xFFF7F8F5)
val Orange = Color(0xFFE6A142)

@Composable
fun CampoStockTheme(content: @Composable () -> Unit) {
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
