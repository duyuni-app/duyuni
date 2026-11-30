package com.duyuni.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@Composable
fun GoogleLogo(modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier = modifier) {
        val size = this.size.minDimension
        val stroke = size * 0.22f
        val radius = (size - stroke) / 2f
        val center = Offset(size / 2f, size / 2f)

        val redColor = Color(0xFFEA4335)
        val blueColor = Color(0xFF4285F4)
        val greenColor = Color(0xFF34A853)
        val yellowColor = Color(0xFFFBBC05)

        // Red arc (top): from 180° to 315°
        drawArc(
            color = redColor,
            startAngle = 180f,
            sweepAngle = 135f,
            useCenter = false,
            topLeft = Offset(stroke / 2f, stroke / 2f),
            size = Size(radius * 2, radius * 2),
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        // Blue arc (top-right to right): from 315° to 45°
        drawArc(
            color = blueColor,
            startAngle = 315f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(stroke / 2f, stroke / 2f),
            size = Size(radius * 2, radius * 2),
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        // Green arc (bottom): from 45° to 135°
        drawArc(
            color = greenColor,
            startAngle = 45f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(stroke / 2f, stroke / 2f),
            size = Size(radius * 2, radius * 2),
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        // Yellow arc (bottom-left): from 135° to 180°
        drawArc(
            color = yellowColor,
            startAngle = 135f,
            sweepAngle = 45f,
            useCenter = false,
            topLeft = Offset(stroke / 2f, stroke / 2f),
            size = Size(radius * 2, radius * 2),
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        // Blue horizontal crossbar to the center
        drawRect(
            color = blueColor,
            topLeft = Offset(center.x - stroke * 0.15f, center.y - stroke / 2f),
            size = Size(radius + stroke * 0.15f, stroke)
        )
    }
}
