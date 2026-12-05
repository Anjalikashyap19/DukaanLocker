package com.iadv.dukaanlocker.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.iadv.dukaanlocker.ui.theme.AppColors

/** Distance over which the header tint fades into the page. */
private val FADE_HEIGHT = 44.dp

/**
 * Continues the status-bar header tint into the top of a screen that has no
 * header bar, then fades it out, so the strip reads as the top of the page
 * instead of a band pasted above it.
 *
 * Apply it after the screen's own `.background(...)`: it draws over that
 * background but behind the content, and it takes no layout space, so existing
 * spacing is unchanged.
 */
fun Modifier.headerTintFade(colors: AppColors, height: Dp = FADE_HEIGHT): Modifier = drawBehind {
    val fadeHeight = height.toPx()
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(colors.headerBar, Color.Transparent),
            startY = 0f,
            endY = fadeHeight
        ),
        size = Size(size.width, fadeHeight)
    )
}
