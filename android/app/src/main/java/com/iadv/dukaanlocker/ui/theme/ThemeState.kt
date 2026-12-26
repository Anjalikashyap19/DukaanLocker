package com.iadv.dukaanlocker.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

// ── Theme-aware color container ──
// Provides correct colors for dark/light modes so screens don't need
// to hardcode color values.
// ──────────────────────────────────────────────────────────────────────────

data class AppColors(
    val background: Color,
    val cardBg: Color,
    val primary: Color,
    val accent: Color,
    val textSecondary: Color,
    val border: Color,
    val secondary: Color,
    val success: Color,
    // Deeper green reserved for the Upload action, so it stays distinct from
    // the teal `success` used to mark documents that are already uploaded.
    val uploadGreen: Color,
    // Wine (bottle) green used by the uploaded mark and the Re-upload action.
    val vineGreen: Color,
    val warning: Color,
    val textPrimary: Color,
    val textOnPrimary: Color,
    val error: Color,
    // Dark mode paints everything from the six grey-purple swatches, so no
    // light-theme hue is allowed through the screens.
    val isDark: Boolean = false,
) {
    // Soft theme-blue band used by the sign-in footer and every in-app top
    // header, so the two surfaces always share one tint.
    val headerBar: Color get() = primary.copy(alpha = 0.10f)

    // ── Message panels ──
    // Dark mode has no red or green, so an alert and a confirmation are told
    // apart by their shape and tone:
    //   alert panel  = lifted #45404F plate, light text (warnings, inline errors)
    //   alert plate  = solid #E2DDE7 plate, dark text (a loud, one-off alert)
    //   success panel = inset #17151C well with a #45404F edge, light text
    val alertPanel: Color get() = if (isDark) SurfaceVariantDark else error.copy(alpha = 0.08f)
    val alertPanelBorder: Color get() = if (isDark) BorderDark else error.copy(alpha = 0.35f)
    val alertPanelContent: Color get() = if (isDark) TextPrimaryDark else error
    val errorPlate: Color get() = if (isDark) TextPrimaryDark else alertPanel
    val errorPlateContent: Color get() = if (isDark) BgDark else alertPanelContent
    val successPanel: Color get() = if (isDark) BgDark else success.copy(alpha = 0.08f)
    val successPanelBorder: Color get() = if (isDark) BorderDark else success.copy(alpha = 0.35f)
    val successPanelContent: Color get() = if (isDark) TextPrimaryDark else success

    /**
     * Puts any fixed accent on the dark palette: a bright accent becomes the
     * lightest swatch, a mid one becomes #AAA2B3, a deep one becomes #716879.
     * Light mode keeps the accent unchanged.
     */
    fun accentFor(base: Color): Color {
        if (!isDark) return base
        return when {
            base.luminance() >= 0.42f -> TextPrimaryDark
            base.luminance() >= 0.16f -> TextSecondaryDark
            else -> MutedDark
        }
    }
}

// Dark mode: near-black surfaces and one gold accent. The gold fills buttons,
// the selected tab and the document card edge, so the action is the loudest
// thing on the screen and the surfaces stay calm.
val DarkAppColors = AppColors(
    background = BgDark,
    cardBg = SurfaceDark,
    primary = GoldDark,
    // Keep the blue View icon and the green Upload/uploaded marks visible in
    // dark mode with lighter shades that read well on the dark surface.
    accent = Color(0xFF60A5FA),
    textSecondary = TextSecondaryDark,
    border = BorderDark,
    secondary = TextSecondaryDark,
    success = Color(0xFF34D399),
    uploadGreen = TextPrimaryDark,
    vineGreen = Color(0xFF3E9B6B),
    warning = MutedDark,
    textPrimary = TextPrimaryDark,
    textOnPrimary = OnGold,
    error = ErrorColor,
    isDark = true,
)

val LightAppColors = AppColors(
    background = BgLight,
    cardBg = SurfaceLight,
    primary = BrandDark,
    accent = BrandAction,
    textSecondary = TextSecondaryLight,
    border = BorderLight,
    secondary = TextPrimaryLight,
    success = SuccessColor,
    uploadGreen = ForestGreen,
    vineGreen = ForestGreen,
    warning = WarningColor,
    textPrimary = TextPrimaryLight,
    textOnPrimary = OnBlue,
    error = ErrorColor,
)

val LocalAppColors = staticCompositionLocalOf { LightAppColors }
