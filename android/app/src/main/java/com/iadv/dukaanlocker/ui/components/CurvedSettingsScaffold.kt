package com.iadv.dukaanlocker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iadv.dukaanlocker.ui.components.appBackground
import com.iadv.dukaanlocker.ui.theme.AppColors
import com.iadv.dukaanlocker.ui.theme.LocalAppColors

/** Radius of the content sheet's top corners. */
private val SHEET_CORNER_RADIUS = 32.dp

/** Gap between the title bar and the content sheet, where the curve shows. */
private val HEADER_CURVE_GAP = 0.dp

/** Vertical rhythm shared by the Settings and App Settings lists. The bottom
 * inset also clears the floating bottom navigation bar on the Settings tab.
 */
val SettingsListSpacing = 12.dp
val SettingsListContentPadding = PaddingValues(top = 8.dp, bottom = 40.dp)

/** One flat colour equal to [tint] painted over [base], for surfaces that cannot
 * blend their own background (the status-bar strip paints a single colour).
 */
private fun tintOver(tint: Color, base: Color): Color = Color(
    red = tint.red * tint.alpha + base.red * (1f - tint.alpha),
    green = tint.green * tint.alpha + base.green * (1f - tint.alpha),
    blue = tint.blue * tint.alpha + base.blue * (1f - tint.alpha),
    alpha = 1f
)

/** [AppColors.headerBar] flattened over [base]: the colour a screen's header
 * band resolves to on that screen's own background, so the status-bar strip
 * above it is seamless.
 */
fun headerBarOver(colors: AppColors, base: Color): Color =
    tintOver(colors.headerBar, base)

/**
 * Layout shared by Settings and App Settings: the app-wide [AppColors.headerBar]
 * band with a back button and title, and a [content] sheet whose large rounded
 * top corners sit on that band.
 */
@Composable
fun CurvedSettingsScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalAppColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .appBackground(colors)
            .background(colors.headerBar)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularBackButton(onClick = onBack)
            Column(modifier = Modifier.weight(1f).padding(start = 12.dp, end = 12.dp)) {
                Text(
                    title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        fontSize = 12.sp,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(HEADER_CURVE_GAP))

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = SHEET_CORNER_RADIUS, topEnd = SHEET_CORNER_RADIUS))
                .appBackground(colors),
            content = content
        )
    }
}
