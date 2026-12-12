package com.iadv.dukaanlocker.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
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

    // Dark mode: card surface bar with the gold accent on the selected tab.
    // Light mode: the blue bar (BrandDark navy) with white labels.
    val barGold = if (isDark) PaleGold else Color.White
    val navContainerColor = if (isDark) colors.cardBg else BrandDark
    val selectedIconColor = if (isDark) OnGold else Color.White
    val unselectedIconColor =
        if (isDark) colors.textSecondary.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.62f)
    val selectedTextColor = if (isDark) barGold else Color.White
    val unselectedTextColor =
        if (isDark) colors.textSecondary.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.62f)
    // Glow behind the bar: gold in both themes.
    val glowColor = if (isDark) PaleGold else colors.primary

    val items = buildList {
        add(BottomNavItem.Home)
        add(BottomNavItem.Business)
        add(BottomNavItem.Docs)
        if (showTeam) add(BottomNavItem.Team)
        add(BottomNavItem.Settings)
    }

    // One wide pool of light sits behind the bar, under the selected tab. It
    // slides with the selection so the whole nav area keeps the glow.
    val selectedIndex = items.indexOfFirst { it.tab == currentTab }.coerceAtLeast(0)
    val spotFraction by animateFloatAsState(
        targetValue = (selectedIndex + 0.5f) / items.size,
        animationSpec = tween(320, easing = FastOutSlowInEasing),
        label = "navSpotMove"
    )
    val poolAlpha = if (isDark) 0.26f else 0.18f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .drawBehind {
                val cx = (0.03f + 0.94f * spotFraction) * size.width
                val cy = if (isDark) size.height * 0.92f else size.height * 0.52f
                val radius = if (isDark) size.width * 0.38f else size.width * 0.60f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glowColor.copy(alpha = poolAlpha),
                            glowColor.copy(alpha = poolAlpha * 0.40f),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy),
                        radius = radius
                    ),
                    radius = radius,
                    center = Offset(cx, cy)
                )
            },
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
                if (isDark) colors.border else BrandDark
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
                    // Selected tab: a filled gold circle holds the icon, with a
                    // soft gold halo. No plate behind the whole cell.
                    val plateColor by animateColorAsState(
                        targetValue = when {
                            !isSelected -> Color.Transparent
                            isDark -> barGold
                            else -> Color.White.copy(alpha = 0.18f)
                        },
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        label = "navPlate"
                    )
                    val haloAlpha by animateFloatAsState(
                        targetValue = if (isSelected) (if (isDark) 0.42f else 0.22f) else 0f,
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        label = "navHalo"
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onNavigate(item.tab) }
                            .heightIn(min = 54.dp)
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .drawBehind {
                                    if (haloAlpha <= 0f) return@drawBehind
                                    val r = size.minDimension * 1.35f
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            colors = listOf(
                                                barGold.copy(alpha = haloAlpha),
                                                Color.Transparent
                                            ),
                                            center = center,
                                            radius = r
                                        ),
                                        radius = r,
                                        center = center
                                    )
                                }
                                .clip(CircleShape)
                                .background(plateColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.labelKey,
                                tint = iconColor,
                                modifier = Modifier.size(19.dp)
                            )
                        }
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
