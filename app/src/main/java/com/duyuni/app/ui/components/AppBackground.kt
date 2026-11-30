package com.duyuni.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Reusable screen background displaying Duyuni brand accent blobs
 * over the standard theme background.
 */
@Composable
fun AppBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = isSystemInDarkTheme()

    // Duyuni Brand Colors for background accents (Deep purple & sky blue)
    val brandNavy = if (isDark) Color(0xFFA78BFA) else Color(0xFF6D28D9)
    val brandTeal = if (isDark) Color(0xFF38BDF8) else Color(0xFF0EA5E9)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .clipToBounds()
            .drawBehind {
                val radius1 = 140.dp.toPx()
                val radius2 = 110.dp.toPx()
                val radius3 = 120.dp.toPx()
                val radius4 = 150.dp.toPx()
                drawCircle(color = brandTeal.copy(alpha = 0.08f), radius = radius1, center = Offset(-90.dp.toPx() + radius1, -70.dp.toPx() + radius1))
                drawCircle(color = brandNavy.copy(alpha = 0.06f), radius = radius2, center = Offset(size.width - radius2 + 70.dp.toPx(), -40.dp.toPx() + radius2))
                drawCircle(color = brandNavy.copy(alpha = 0.05f), radius = radius3, center = Offset(-70.dp.toPx() + radius3, size.height - radius3 + 70.dp.toPx()))
                drawCircle(color = brandTeal.copy(alpha = 0.07f), radius = radius4, center = Offset(size.width - radius4 + 90.dp.toPx(), size.height - radius4 + 90.dp.toPx()))
            }
    ) {
        content()
    }
}
