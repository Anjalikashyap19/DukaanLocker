package com.iadv.dukaanlocker.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.iadv.dukaanlocker.ui.theme.AppColors
import com.iadv.dukaanlocker.ui.theme.BorderDark

/**
 * The page background used by every screen.
 *
 * By default it paints one flat page colour. Pass [glow] = true to add two soft
 * glows of #45404F (top-left, lower-right) on top in dark mode; only the
 * signed-out landing page uses that.
 *
 * A flat page keeps a screen's header band and the status-bar strip above it
 * the same colour, because both resolve the same header tint over one colour.
 */
fun Modifier.appBackground(colors: AppColors, glow: Boolean = false): Modifier = drawBehind {
    drawRect(colors.background)
    if (!colors.isDark || !glow) return@drawBehind
    drawGlow(
        center = Offset(size.width * 0.10f, size.height * -0.02f),
        radius = size.minDimension * 1.15f,
        alpha = 1f
    )
    drawGlow(
        center = Offset(size.width * 1.02f, size.height * 0.78f),
        radius = size.maxDimension * 0.70f,
        alpha = 0.6f
    )
}

private fun DrawScope.drawGlow(center: Offset, radius: Float, alpha: Float) {
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(BorderDark.copy(alpha = alpha), BorderDark.copy(alpha = 0f)),
            center = center,
            radius = radius
        )
    )
}
