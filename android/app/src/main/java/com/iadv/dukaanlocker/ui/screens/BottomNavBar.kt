package com.iadv.dukaanlocker.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iadv.dukaanlocker.ui.navigation.BottomTab
import com.iadv.dukaanlocker.ui.strings.AppStrings
import com.iadv.dukaanlocker.ui.strings.LocalAppLanguage
import com.iadv.dukaanlocker.ui.theme.*

sealed class BottomNavItem(
    val tab: BottomTab,
    val labelKey: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    data object Home : BottomNavItem(BottomTab.Home, "Home", Icons.Filled.Home, Icons.Outlined.Home)
    data object Business : BottomNavItem(BottomTab.Business, "Business", Icons.Filled.Business, Icons.Outlined.Business)
    data object Docs : BottomNavItem(BottomTab.Docs, "Docs", Icons.Filled.Description, Icons.Outlined.Description)
    data object Team : BottomNavItem(BottomTab.Team, "Team", Icons.Filled.People, Icons.Outlined.People)
    data object Settings : BottomNavItem(BottomTab.Settings, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
}

@Composable
fun BottomNavBar(
    currentTab: BottomTab,
    onNavigate: (BottomTab) -> Unit,
    showTeam: Boolean = true
) {
    val colors = LocalAppColors.current
    val language = LocalAppLanguage.current
    val isDark = colors.isDark

    // Light mode keeps the premium blue bar with white labels. Dark mode uses
    // the card surface and marks the selected tab with the pale gold accent.
    val navContainerColor = if (isDark) colors.cardBg else BrandDark
    val selectedIconColor = if (isDark) PaleGold else Color.White
    val unselectedIconColor = if (isDark) colors.textSecondary.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.70f)
    val selectedTextColor = if (isDark) PaleGold else Color.White
    val unselectedTextColor = if (isDark) colors.textSecondary.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.70f)
    // Dark mode shows the selected tab as a faint gold pill, so the warm
    // accent carries the selection without a bright plate.
    val pillColor = if (isDark) PaleGold.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.20f)
    val spotlightColor = if (isDark) PaleGold else Color.White

    val items = buildList {
        add(BottomNavItem.Home)
        add(BottomNavItem.Business)
        add(BottomNavItem.Docs)
        if (showTeam) add(BottomNavItem.Team)
        add(BottomNavItem.Settings)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .shadow(
                    elevation = 10.dp,
                    shape = RoundedCornerShape(22.dp),
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.35f else 0.25f),
                    spotColor = Color.Black.copy(alpha = if (isDark) 0.35f else 0.25f)
                ),
            colors = CardDefaults.cardColors(
                containerColor = navContainerColor
            ),
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(
                1.dp,
                if (isDark) colors.border else BrandDark.copy(alpha = 0.3f)
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val isSelected = currentTab == item.tab

                    val iconColor by animateColorAsState(
                        targetValue = if (isSelected) selectedIconColor else unselectedIconColor,
                        label = "iconColor"
                    )
                    val textColor by animateColorAsState(
                        targetValue = if (isSelected) selectedTextColor else unselectedTextColor,
                        label = "textColor"
                    )
                    val pillColor by animateColorAsState(
                        targetValue = if (isSelected) pillColor else Color.Transparent,
                        animationSpec = tween(200, easing = FastOutSlowInEasing),
                        label = "navPill"
                    )
                    // Spotlight: a soft glow that fades in behind the selected
                    // tab. White in light mode (kept low so the white label
                    // stays readable), pale gold in dark mode.
                    val spotlightAlpha by animateFloatAsState(
                        targetValue = if (!isSelected) 0f else if (isDark) 0.45f else 0.28f,
                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                        label = "navSpotlight"
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onNavigate(item.tab) }
                            .background(pillColor)
                            .drawBehind {
                                if (spotlightAlpha <= 0f) return@drawBehind
                                val w = size.width
                                val h = size.height

                                // A soft bloom just under the top edge.
                                val bloom = w * 1.10f
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            spotlightColor.copy(alpha = spotlightAlpha * 0.70f),
                                            Color.Transparent
                                        ),
                                        center = Offset(w / 2f, 0f),
                                        radius = bloom
                                    ),
                                    radius = bloom,
                                    center = Offset(w / 2f, 0f)
                                )

                                // The beam: narrow at the top, wide at the bottom.
                                val cone = Path().apply {
                                    moveTo(w * 0.34f, 0f)
                                    lineTo(w * 0.66f, 0f)
                                    lineTo(w, h)
                                    lineTo(0f, h)
                                    close()
                                }
                                drawPath(
                                    path = cone,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            spotlightColor.copy(alpha = spotlightAlpha * 0.85f),
                                            spotlightColor.copy(alpha = spotlightAlpha * 0.30f),
                                            Color.Transparent
                                        ),
                                        startY = 0f,
                                        endY = h
                                    )
                                )
                            }
                            .heightIn(min = 54.dp)
                            .padding(vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                            contentDescription = item.labelKey,
                            tint = iconColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = AppStrings.get(language, item.labelKey),
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = textColor
                        )
                    }
                }
            }
        }
    }
}
