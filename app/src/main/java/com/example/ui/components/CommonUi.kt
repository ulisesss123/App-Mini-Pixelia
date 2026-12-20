package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Draws a crisp studio transparency checkerboard behind cutouts.
 */
@Composable
fun CheckerboardBackground(
    modifier: Modifier = Modifier,
    cellSize: Dp = 10.dp,
    lightColor: Color = Color(0xFF2B3140),
    darkColor: Color = Color(0xFF1C202B)
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val cellPx = cellSize.toPx()
        val cols = (size.width / cellPx).toInt() + 1
        val rows = (size.height / cellPx).toInt() + 1
        drawRect(darkColor)
        for (row in 0 until rows) {
            for (col in 0 until cols) {
                if ((row + col) % 2 == 0) {
                    drawRect(
                        color = lightColor,
                        topLeft = Offset(col * cellPx, row * cellPx),
                        size = Size(cellPx, cellPx)
                    )
                }
            }
        }
    }
}
