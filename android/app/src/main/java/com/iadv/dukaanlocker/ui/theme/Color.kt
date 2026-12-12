package com.iadv.dukaanlocker.ui.theme

import androidx.compose.ui.graphics.Color

// ── DukaanLocker Brand Palette ───────────────────────────────────────────
// One design language in both themes. The same gold accent (#F5C542 dark,
// #E6B32A light) marks the selected tab, the primary button and the document
// card edge. Neutral surfaces stay near-black and near-white.
//
// Light: bg #F7F8FA, card #FFFFFF, text #111827 / #6B7280, border #E5E7EB
// Dark:  bg #0F0F0F, card #1C1C1E, raised #2C2C2E, border #3F3F46,
//        text #FFFFFF / #A1A1AA
// ─────────────────────────────────────────────────────────────────────────

// ── Gold accent ──
val GoldDark = Color(0xFFF5C542)  // dark mode accent, 9.4:1 on #0F0F0F
val GoldLight = Color(0xFFE6B32A) // gold accent kept for MainScreen (light mode)

// ── Blue accent (light mode) ──
// Replaces gold in light mode everywhere except MainScreen.
val BlueLight = Color(0xFF2563EB)  // light mode primary, holds up on white
val OnBlue = Color(0xFFFFFFFF)     // text/icons on the blue accent
val OnGold = Color(0xFF1A1A1A)    // text and icons on the gold accent

// Kept name: the dark theme uses gold only, so PaleGold is the dark accent.
val PaleGold = GoldDark

// ── Dark palette ──
val BgDark = Color(0xFF0F0F0F)             // page background
val SurfaceDark = Color(0xFF1C1C1E)        // card surface
val SurfaceVariantDark = Color(0xFF2C2C2E) // raised panels, wells
val BorderDark = Color(0xFF3F3F46)         // borders and outlines
val DividerDark = Color(0xFF2A2A2A)        // separators
val MutedDark = Color(0xFF71717A)          // quiet tone, warning
val TextSecondaryDark = Color(0xFFA1A1AA)  // captions, hints
val TextPrimaryDark = Color(0xFFFFFFFF)    // headings, labels

// ── Light surfaces and text ──
val BgLight = Color(0xFFF7F8FA)
val SurfaceLight = Color(0xFFFFFFFF)
val SurfaceVariantLight = Color(0xFFF1F3F5)
val TextPrimaryLight = Color(0xFF111827)
val TextSecondaryLight = Color(0xFF6B7280)
val TextOnBrand = Color(0xFFFFFFFF)

// ── Light borders ──
val BorderLight = Color(0xFFE5E7EB)
val DividerLight = BorderLight
val BorderFocused = TextPrimaryLight

// Ink used for structural marks (fallback document icon, old navy spots).
val BrandDark = TextPrimaryLight

// Informational blue, light mode only. It marks view/open actions so they stay
// apart from the gold brand accent.
val BrandAction = Color(0xFF3978ED)

// ── Toast plate ──
// Dove gray behind every toast in dark mode (user override).
val DoveGray = Color(0xFF6D6C6A)

// ── Icon plate ──
// One calm tone behind document logos in both themes.
val IconPlate = Color(0xFFF1F3F5)

// ── Semantic colours ──
val SuccessColor = Color(0xFF168A78)   // green
val ForestGreen = Color(0xFF2C6E49)    // deep forest green for the Upload action
val WarningColor = Color(0xFFD69B35)   // amber
val ErrorColor = Color(0xFFEF4444)     // red
