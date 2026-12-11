package com.iadv.dukaanlocker.ui.theme

import androidx.compose.ui.graphics.Color

// ── DukaanLocker Brand Palette ───────────────────────────────────────────
// Light:  bg #F5F7FB, brand #173B70, action #3978ED
// Dark:   only the six grey-purple swatches: #17151C, #292531, #45404F,
//         #716879, #AAA2B3, #E2DDE7
// ─────────────────────────────────────────────────────────────────────────

// ── Light brand ──
val BrandDark = Color(0xFF173B70)   // deep navy — brand identity, structural
val BrandAction = Color(0xFF3978ED) // bright blue — primary actions, selected

// ── Dark palette (the six swatches) ──
val BgDark = Color(0xFF17151C)        // page background
val SurfaceDark = Color(0xFF292531)   // card surface, one step above the page
val BorderDark = Color(0xFF45404F)    // borders, raised panels, page glow
val MutedDark = Color(0xFF716879)     // quiet dividers, warning tone
val TextSecondaryDark = Color(0xFFAAA2B3) // captions, hints (7.4:1 on BgDark)
val TextPrimaryDark = Color(0xFFE2DDE7)   // headings, labels (14:1 on BgDark)

// ── Light surfaces and text ──
val BgLight = Color(0xFFF5F7FB)
val SurfaceLight = Color(0xFFFFFFFF)
val TextPrimaryLight = Color(0xFF172033)
val TextSecondaryLight = Color(0xFF7B8798)
val TextOnBrand = Color(0xFFFFFFFF)

// ── Light borders ──
val BorderLight = Color(0xFFDCE3EC)
val BorderFocused = BrandAction

// ── Pale gold accent (dark mode only) ──
// One warm accent on the grey-purple theme. It marks two things only: the
// document card edge bar and the selected bottom-nav tab. Light mode keeps
// its blue accent.
val PaleGold = Color(0xFFE8D6A6)

// ── Toast plate ──
// Dove gray behind every toast in dark mode (user override).
val DoveGray = Color(0xFF6D6C6A)

// ── Icon plate ──
// One calm tone behind document logos in both themes.
val IconPlate = Color(0xFFF1EFF8)

// ── Light semantic colours ──
val SuccessColor = Color(0xFF168A78)   // green
val ForestGreen = Color(0xFF2C6E49)    // deep forest green for the Upload action
val WarningColor = Color(0xFFD69B35)   // amber
val ErrorColor = Color(0xFFEF4444)     // red
