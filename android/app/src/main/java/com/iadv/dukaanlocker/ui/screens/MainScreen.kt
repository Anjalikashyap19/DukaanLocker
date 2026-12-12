package com.iadv.dukaanlocker.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.ui.res.painterResource

import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iadv.dukaanlocker.ui.components.appBackground
import com.iadv.dukaanlocker.ui.components.LauncherLogo
import com.iadv.dukaanlocker.R
import com.iadv.dukaanlocker.ui.model.BusinessCategories
import com.iadv.dukaanlocker.ui.strings.AppStrings
import com.iadv.dukaanlocker.ui.strings.LocalAppLanguage
import com.iadv.dukaanlocker.ui.strings.appLanguages
import com.iadv.dukaanlocker.ui.components.headerTintFade
import com.iadv.dukaanlocker.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ── Feature banner data ──
private data class FeatureBanner(
    val icon: ImageVector,
    val title: String,
    val desc: String,
    val gradient: List<Color>
)

private val featureBanners = listOf(
    FeatureBanner(
        icon = Icons.Default.Shield,
        title = "Your Business Document. One store",
        desc = "Organize and track your important business documents with Dukaanlocker.",
        gradient = listOf(Color(0xFF0F766E), Color(0xFF2563EB))
    ),
    FeatureBanner(
        icon = Icons.Default.Notifications,
        title = "Never miss a renewal",
        desc = "Get timely alerts before your licenses and certificates expire.",
        gradient = listOf(Color(0xFF2563EB), Color(0xFF7C3AED))
    )
)

// ── Document types carousel data ──
// Official logos (PNGs shipped in res/drawable) are preferred over the
// generic vector icons. Items without a logo fall back to their icon.
private data class DocType(
    val name: String,
    val logoRes: Int? = null,
    val icon: ImageVector? = null,
    val color: Color = Color(0xFF64748B),
    val iconSize: Dp? = null
)

private val docTypes = listOf(
    DocType("MSME Registration", R.drawable.msme, Icons.Default.Business, Color(0xFF3F51B5)),
    DocType("FSSAI License", R.drawable.fssai, Icons.Default.Verified, Color(0xFFE91E63)),
    DocType("GST Certificate", R.drawable.gst, Icons.Default.Receipt, Color(0xFF2563EB), iconSize = 60.dp),
    DocType("Drug License", R.drawable.drug, Icons.Default.Medication, Color(0xFF2196F3)),
    DocType("PAN Card", R.drawable.pan, Icons.Default.CreditCard, Color(0xFFF59E0B)),
    DocType("Aadhaar Card", R.drawable.aadhaar, Icons.Default.Person, Color(0xFF0F766E)),
    DocType("Trade License", R.drawable.trade_license, Icons.Default.Assignment, Color(0xFF7C3AED)),
    DocType("Shop & Establishment", R.drawable.shop_esta, Icons.Default.Store, Color(0xFF009688)),
    DocType("Fire NOC", R.drawable.fire_noc, Icons.Default.LocalFireDepartment, Color(0xFFFF5722))
)

// ── Dark mode banner gradient ──
private val darkBannerStart = Color(0xFF6334FA)
private val darkBannerEnd = Color(0xFFB9A5FF)

// ── Soft plate behind document and category icons ──
// Shared tone from the theme, so the brand colours of the logos sit on the
// same calm background everywhere.
private val iconPlate = IconPlate

// ── Auto-sliding flat feature banner carousel (DigiLocker style) ──

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    onGetStarted: () -> Unit,
    onLanguageChanged: (String) -> Unit = {},
    onCategoryClick: (String) -> Unit = {}
) {
    val colors = LocalAppColors.current

    val lang = LocalAppLanguage.current
    val selectedLang = appLanguages.firstOrNull { it.code == lang } ?: appLanguages[0]
    var langExpanded by remember { mutableStateOf(false) }

    val categories = remember { BusinessCategories.featured }

    val isDark = colors.isDark
    // MainScreen keeps the gold brand colour in both themes, even though the
    // rest of the app uses blue in light mode.
    val goldPrimary = if (isDark) colors.primary else GoldLight
    // Dark mode keeps the top bar on the grey-purple card surface instead of a
    // solid blue band, so the landing page matches the rest of the app.
    val navColor = if (isDark) colors.cardBg else goldPrimary
    val navContent = if (isDark) colors.textPrimary else colors.textPrimary
    val navChipBg = if (isDark) goldPrimary.copy(alpha = 0.18f) else colors.textOnPrimary.copy(alpha = 0.15f)

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val categoryChunk = if (isLandscape) 3 else 2

    Column(
        modifier = Modifier
            .fillMaxSize()
            // Only the signed-out landing page keeps the soft glow.
            .appBackground(colors, glow = true)
            .then(if (isDark) Modifier.headerTintFade(colors) else Modifier)
    ) {
        // ── Sticky top navbar ──
        Column(
            modifier = Modifier.fillMaxWidth().then(
                if (isDark) Modifier
                else Modifier.background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF6E6345).copy(alpha = 0.55f),
                            Color(0xFF6E6345).copy(alpha = 0.20f)
                        )
                    )
                )
            ).statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: app logo + name
                LauncherLogo(modifier = Modifier.size(44.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "DukaanLocker",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = navContent,
                    letterSpacing = 1.sp
                )

                Spacer(modifier = Modifier.weight(1f))

                // Right: language switcher
                Box {
                    ExposedDropdownMenuBox(
                        expanded = langExpanded,
                        onExpandedChange = { langExpanded = it }
                    ) {
            Row(
                modifier = Modifier
                    .menuAnchor()
                    .clip(RoundedCornerShape(20.dp))
                    .background(navChipBg)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Translate,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = navContent
                )
                            Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = selectedLang.native,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = navContent
                )
                Icon(
                    Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = navContent.copy(alpha = 0.8f)
                )
                        }
                        ExposedDropdownMenu(
                            expanded = langExpanded,
                            onDismissRequest = { langExpanded = false },
                            modifier = Modifier.width(240.dp)
                        ) {
                            appLanguages.forEach { appLang ->
                                DropdownMenuItem(
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = appLang.native,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = colors.textPrimary
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "(${appLang.label})",
                                                fontSize = 12.sp,
                                                color = colors.textSecondary
                                            )
                                            if (appLang.code == selectedLang.code) {
                                                Spacer(modifier = Modifier.weight(1f))
                                                Icon(
                                                    Icons.Default.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                    tint = goldPrimary
                                                )
                                            }
                                        }
                                    },
                                    onClick = {
                                        langExpanded = false
                                        onLanguageChanged(appLang.code)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // ── Scrollable content ──
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(16.dp))

            // ── Feature slider (auto-slides every 3s) ──
            FeatureSlider(lang = lang)

            Spacer(modifier = Modifier.height(22.dp))

            // ── Documents carousel (circular) ──
            DocumentsCarousel(lang = lang, colors = colors)

            Spacer(modifier = Modifier.height(28.dp))

            // ── Section header ──
            Text(
                text = AppStrings.get(lang, "Categories"),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = if (isDark) colors.primary else BrandDark,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(14.dp))

            // ── Categories list (2 columns, flexible height) ──
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                categories.chunked(categoryChunk).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        row.forEachIndexed { colIdx, cat ->
                            CategoryListCard(
                                name = AppStrings.get(lang, cat),
                                icon = BusinessCategories.iconFor(cat),
                                accent = BusinessCategories.accentFor(cat),
                                colors = colors,
                                categoryKey = cat,
                                onCategoryClick = onCategoryClick,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (row.size < categoryChunk) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }

        // ── Bottom CTA ──
        // Same flat, soft theme-blue band as the sign-in footer before it
        // becomes active: painted straight onto the screen with no Surface
        // elevation, so there is no shadow seam greying the top edge.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background((if (isDark) colors.primary else BrandDark).copy(alpha = 0.10f))
                .padding(horizontal = 20.dp, vertical = if (isLandscape) 8.dp else 16.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Button(
                onClick = onGetStarted,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isLandscape) 46.dp else 54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDark) goldPrimary else BrandDark,
                    contentColor = if (isDark) colors.textOnPrimary else Color.White
                ),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = if (isDark) 0.dp else 4.dp,
                    pressedElevation = if (isDark) 0.dp else 8.dp
                )
            ) {
                Text(
                    AppStrings.get(lang, "Get Started"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    letterSpacing = 1.5.sp
                )
            }

            Spacer(modifier = Modifier.height(if (isLandscape) 6.dp else 10.dp))

            TextButton(onClick = onGetStarted) {
                Text(
                    AppStrings.get(lang, "Already have an account? Sign In"),
                    fontSize = 12.sp,
                    // Same colour as the Get Started button label: the dark nav
                    // colour in light mode, white in dark mode.
                    color = if (isDark) Color.White else BrandDark,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

// ── Auto-sliding flat feature banner carousel (DigiLocker style) ──
@Composable
private fun FeatureSlider(lang: String) {
    val colors = LocalAppColors.current
    val pagerState = rememberPagerState(pageCount = { featureBanners.size })
    val scope = rememberCoroutineScope()

    LaunchedEffect(pagerState.currentPage) {
        delay(3000)
        scope.launch {
            pagerState.animateScrollToPage((pagerState.currentPage + 1) % featureBanners.size)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            val banner = featureBanners[page]
            // Dark mode uses one purple gradient; light mode keeps the
            // per-banner gradient. Content stays white in both.
            val bannerGradient = if (colors.isDark) {
                listOf(darkBannerStart, darkBannerEnd)
            } else {
                banner.gradient
            }
            val bannerContent = Color.White
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp)
                    .height(132.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Brush.horizontalGradient(bannerGradient))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = AppStrings.get(lang, banner.title),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = bannerContent
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = AppStrings.get(lang, banner.desc),
                            fontSize = 12.sp,
                            color = bannerContent,
                            lineHeight = 16.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(bannerContent.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            banner.icon,
                            contentDescription = null,
                            modifier = Modifier.size(36.dp),
                            tint = bannerContent
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            repeat(featureBanners.size) { index ->
                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .size(if (index == pagerState.currentPage) 10.dp else 6.dp)
                        .clip(CircleShape)
                        .background(
                            if (index == pagerState.currentPage) colorsActive(colors)
                            else colorsActive(colors).copy(alpha = 0.3f)
                        )
                )
            }
        }
    }
}

private fun colorsActive(colors: AppColors): Color = if (colors.isDark) colors.primary else GoldLight

// ── Documents carousel (circular) ──
@Composable
private fun DocumentsCarousel(lang: String, colors: AppColors) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = AppStrings.get(lang, "Documents You Can Store"),
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = if (colors.isDark) colors.primary else BrandDark,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(14.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp)
        ) {
            itemsIndexed(docTypes) { idx, doc ->
                Column(
                    modifier = Modifier.width(82.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(RoundedCornerShape(Radius.circle))
                            .background(
                                if (colors.isDark) iconPlate
                                else Color(0xFFE6E9ED).copy(alpha = 0.85f)
                            )
                            .then(
                                if (colors.isDark) Modifier
                                else Modifier.border(
                                    1.dp,
                                    Color(0xFFD3D8DE),
                                    RoundedCornerShape(Radius.circle)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        // Logos sit inside the plate with a little breathing
                        // room rather than filling it edge to edge.
                        val carouselDocIconSize = doc.iconSize ?: 54.dp

                        if (doc.logoRes != null) {
                            Image(
                                painter = painterResource(id = doc.logoRes),
                                contentDescription = null,
                                modifier = Modifier.size(carouselDocIconSize),
                                contentScale = ContentScale.Fit
                            )
                        } else if (doc.icon != null) {
                            Icon(
                                doc.icon,
                                contentDescription = null,
                                modifier = Modifier.size(carouselDocIconSize),
                                tint = doc.color
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(7.dp))
                    Text(
                        text = AppStrings.get(lang, doc.name),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        lineHeight = 16.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryListCard(
    name: String,
    icon: ImageVector,
    accent: Color,
    colors: AppColors,
    categoryKey: String,
    onCategoryClick: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()

    val cardShape = RoundedCornerShape(18.dp)

    val isDark = colors.isDark

    Surface(
        modifier = modifier
            .height(92.dp)
            .fillMaxWidth(),
        shape = cardShape,
        color = if (isDark) colors.cardBg else Color(0xFFF7F0F0),
        border = if (isDark) BorderStroke(1.dp, colors.border) else null,
        tonalElevation = 0.dp,
        shadowElevation = if (isDark) 0.dp else 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .clip(cardShape)
                .clickable {
                    // Small delay so the press ripple/click feedback is visible
                    // before navigating to the category documents screen.
                    scope.launch {
                        delay(300)
                        onCategoryClick(categoryKey)
                    }
                }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconPlate),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    // 90% of the 40dp tile so the glyph doesn't float in it.
                    modifier = Modifier.size(36.dp),
                    tint = accent
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = name,
                    // Long category names (e.g. "Construction Materials, Hardware &
                    // Industrial Goods") need four short lines to avoid a ragged
                    // mid-word ellipsis in the two-column grid.
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                    lineHeight = 16.sp,
                    maxLines = 4,
                    textAlign = TextAlign.Start
                )
            }
        }
    }
}
