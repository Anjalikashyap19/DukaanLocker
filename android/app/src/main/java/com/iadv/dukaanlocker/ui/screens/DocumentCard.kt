package com.iadv.dukaanlocker.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iadv.dukaanlocker.*
import com.iadv.dukaanlocker.R
import com.iadv.dukaanlocker.ui.strings.AppStrings
import com.iadv.dukaanlocker.ui.strings.LocalAppLanguage
import com.iadv.dukaanlocker.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Locale

// ── Apply-for-service URLs (IndiaAdvocacy service pages from text.txt) ───────
fun applyUrlFor(type: String): String? = when (type) {
    "PAN" -> "https://indiaadvocacy.in/compliances/pan-registration/"
    "TAN" -> "https://indiaadvocacy.in/compliances/tan-registration/"
    "MSME_CERTIFICATE", "MSME", "Udyam", "UDYAM" -> "https://indiaadvocacy.in/compliances/msme-emp/"
    "FSSAI_FOOD_LICENSE", "FSSAI", "FOOD_LICENSE" -> "https://indiaadvocacy.in/license/food-license/"
    "TRADE_LICENSE", "TradeLicense" -> "https://indiaadvocacy.in/license/tradelicence/"
    "DRUG_LICENSE", "DrugLicense" -> "https://indiaadvocacy.in/license/drug-license/"
    "GST" -> "https://indiaadvocacy.in/taxation/gst/"
    "SHOP_INSURANCE", "ShopInsurance" -> "https://indiaadvocacy.in/insurance/shopkeeper-insurance/"
    "SHOP_ESTABLISHMENT", "LabourLicense", "LABOUR_LICENSE" ->
        "https://indiaadvocacy.in/license/shop-establishment/"
    "PROFESSIONAL_TAX" -> "https://indiaadvocacy.in/taxation/professionaltax/"
    "POLLUTION_CONTROL", "POLLUTION_NOC", "PollutionControl" ->
        "https://indiaadvocacy.in/compliances/pollutioncontrolcertificate/"
    "TRADEMARK" -> "https://indiaadvocacy.in/startup/trademark/"
    "PROPERTY_TAX" -> "https://indiaadvocacy.in/taxation/propertytax/"
    "IEC" -> "https://indiaadvocacy.in/compliances/import-exportcode/"
    // Water testing, pollution control and labour (shop & establishment)
    // licences share the same public apply pages as the category list.
    "WaterTesting", "WATER_TESTING", "WATER_TESTING_CERTIFICATE", "WATER" ->
        "https://indiaadvocacy.in/license/water-testing/"
    "FIRE_SAFETY", "FIRE_NOC", "FireNOC" -> "https://indiaadvocacy.in/insurance/fireinsurance/"
    else -> null
}

// Doc types that must keep the "REQUIRED" badge (no self-apply flow)
private val applyExcludedTypes = setOf("LABOUR_LICENSE", "LabourLicense", "AADHAAR")

// Maps a document type code to its official logo drawable (if shipped).
// Used by the Docs list and document cards so a specific doc shows its real
// logo instead of the generic description icon.
fun docLogoRes(type: String): Int? {
    val t = type.uppercase()
    return when {
        t.contains("MSME") || t.contains("UDYAM") -> R.drawable.msme
        t.contains("FSSAI") || t.contains("FOOD_LICENSE") -> R.drawable.fssai
        t.contains("GST") -> R.drawable.gst
        t.contains("DRUG") -> R.drawable.drug
        t.contains("PAN") -> R.drawable.pan
        t.contains("AADHAAR") || t.contains("AADHAR") -> R.drawable.aadhaar
        // Specific matches that would otherwise be swallowed by TRADE/SHOP below.
        t.contains("TRADEMARK") -> R.drawable.trademark
        t.contains("INSURANCE") -> R.drawable.shop_insurance
        t.contains("TRADE") -> R.drawable.trade_license
        t.contains("SHOP") -> R.drawable.shop_esta
        t.contains("FIRE") -> R.drawable.fire_noc
        t.contains("POLLUTION") -> R.drawable.pollution_noc
        t.contains("LABOUR") -> R.drawable.labour_license
        t.contains("SEED") || t.contains("FERTILIZER") -> R.drawable.seed_fertilizer
        t.contains("BIS") || t.contains("ISI_MARK") -> R.drawable.bis_isi
        t.contains("WATER_TESTING") -> R.drawable.water_testing
        t.contains("IEC") -> R.drawable.iec
        t.contains("LEGAL_METROLOGY") -> R.drawable.legal_metrology
        t.contains("PSARA") -> R.drawable.psara
        t.contains("PROFESSIONAL_TAX") -> R.drawable.professional_tax
        t.contains("PROPERTY_TAX") -> R.drawable.property_tax
        t.contains("CUSTOM") -> R.drawable.custom
        else -> null
    }
}

// Some official logos are full-bleed circles while most ship with padding, so
// they read smaller inside the circular tile. Boost those a little so every
// logo looks optically the same size.
fun docLogoScale(type: String): Float {
    val t = type.uppercase()
    // GST's mark is a wide wordmark, so it needs to grow to optically match the
    // square logos around it.
    return if (t.contains("POLLUTION") || t.contains("GST")) 1.12f else 1f
}

// Server sends expiry as ISO LocalDateTime (e.g. "2026-01-02T00:00:00") or
// "yyyy-MM-dd". Formats it as "02 Jan" for the expiry badge; returns the raw
// string unchanged when blank or unparseable so the card never crashes.
fun formatExpiryBadgeDate(raw: String, locale: Locale = Locale.getDefault()): String {
    if (raw.isBlank()) return raw
    val datePart = raw.trim().take(10)
    return try {
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(datePart) ?: return raw
        SimpleDateFormat("dd MMM", locale).format(parsed)
    } catch (e: Exception) {
        raw
    }
}

// Formats expiry for the card body line: "02 Jan 2026"
fun formatExpiryBodyDate(raw: String, locale: Locale = Locale.getDefault()): String {
    if (raw.isBlank()) return raw
    val datePart = raw.trim().take(10)
    return try {
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(datePart) ?: return raw
        SimpleDateFormat("dd MMM yyyy", locale).format(parsed)
    } catch (e: Exception) {
        raw
    }
}

// ── Document Card ────────────────────────────────────────────────────────────
@Composable
fun DocumentCard(
    doc: DocumentItem,
    onFetch: () -> Unit,
    onUpload: () -> Unit,
    onView: () -> Unit,
    onDelete: () -> Unit = {},
    onRenew: () -> Unit = {},
    onApplyNew: (DocumentItem) -> Unit = {},
) {
    val colors = LocalAppColors.current
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    val applyUrl = applyUrlFor(doc.type)
    val needsApply = doc.status != "FETCHED" && doc.status != "UPLOADED"
    val showApply = needsApply && doc.type !in applyExcludedTypes
    // Renewal applies to FSSAI docs that are expiring soon or expired.
    val isRenewable = doc.status == "EXPIRING_SOON" || doc.status == "EXPIRED"
    val isRenewableFssai = isRenewable && doc.type.equals("FSSAI_FOOD_LICENSE", ignoreCase = true)
    // FSSAI doc expired more than 180 days: the licence is cancelled and a new
    // one has to be applied for instead of renewed.
    val daysExpired = calculateDaysExpired(doc.expiryDate)
    val isFssaiCancelled = doc.type.equals("FSSAI_FOOD_LICENSE", ignoreCase = true) &&
        doc.status == "EXPIRED" && daysExpired > 180
    val canRenew = isRenewableFssai && !isFssaiCancelled
    var showApplyDialog by remember { mutableStateOf(false) }
    var showActions by remember { mutableStateOf(false) }

    // Dark mode card look: the normal dark card surface with one pale gold
    // edge bar down the left side. Light mode keeps the normal card look.
    val darkCard = colors.isDark
    val cardBg = colors.cardBg
    val onCard = colors.textPrimary
    val onCardMuted = colors.textSecondary
    val actionBg = colors.primary.copy(alpha = 0.12f)
    val actionTint = colors.primary
    val fetchTint = Color(0xFFCD7F32)
    val uploadTint = colors.uploadGreen

    // Touch animation: the card presses down and its shadow drops while the
    // finger is held, then it springs back with a small bounce.
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "cardPress"
    )
    val pressShadow by animateDpAsState(
        targetValue = if (isPressed) 0.dp else 3.dp,
        label = "cardShadow"
    )

    // Scroll animation: the card fades in and grows from 96% while it rises
    // from the bottom edge of the screen.
    val density = LocalDensity.current
    val windowHeight = LocalWindowInfo.current.containerSize.height
    val enterPx = with(density) { 180.dp.toPx() }
    val risePx = with(density) { 28.dp.toPx() }
    var scrollFraction by remember { mutableFloatStateOf(1f) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                val bottom = coords.boundsInWindow().bottom
                scrollFraction = ((windowHeight - bottom) / enterPx).coerceIn(0f, 1f)
            }
            .graphicsLayer {
                // Read here, not in the body, so scrolling only redraws the layer.
                val reveal = scrollFraction
                val scale = pressScale * (0.92f + 0.08f * reveal)
                scaleX = scale
                scaleY = scale
                alpha = 0.15f + 0.85f * reveal
                translationY = risePx * (1f - reveal)
            }
            .clickable(
                enabled = doc.status != "MISSING",
                interactionSource = interactionSource,
                indication = LocalIndication.current
            ) { onView() },
        colors = CardDefaults.cardColors(containerColor = cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = pressShadow),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            1.dp,
            when (doc.status) {
                "FETCHED" -> colors.success.copy(alpha = 0.4f)
                "UPLOADED" -> colors.success.copy(alpha = 0.4f)
                "EXPIRED" -> colors.error.copy(alpha = 0.4f)
                "EXPIRING_SOON" -> colors.warning.copy(alpha = 0.4f)
                else -> colors.border
            }
        )
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
        // Light mode: one glass sheen starts at the left border and fades out
        // at 40% of the card.
        if (!darkCard) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colorStops = arrayOf(
                                0f to BrandDark.copy(alpha = 0.22f),
                                0.18f to BrandDark.copy(alpha = 0.10f),
                                0.40f to Color.Transparent,
                                1f to Color.Transparent
                            )
                        )
                    )
            )
        }
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            // One border bar on the left side. Dark mode keeps the dark gold;
            // light mode uses the bottom navigation bar colour so it shows on
            // the white card.
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(if (darkCard) Color(0xFFB8860B) else BrandDark)
            )
            Column(modifier = Modifier.weight(1f).padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.Top) {
                    val logo = docLogoRes(doc.type)
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(IconPlate),
                        contentAlignment = Alignment.Center
                    ) {
                        if (logo != null) {
                            Image(
                                painter = painterResource(id = logo),
                                contentDescription = null,
                                modifier = Modifier.size((32 * docLogoScale(doc.type)).dp),
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            Icon(Icons.Default.Description, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(22.dp))
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(doc.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = onCard)
                    Text(
                        docDescription(doc.type),
                        fontSize = 12.sp, color = onCardMuted,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                }

                // Status Badge
                val isExpired = doc.status == "EXPIRED"
                val isExpiringSoon = doc.status == "EXPIRING_SOON"
                val badgeColor = when {
                    isExpired -> colors.error
                    isExpiringSoon -> colors.warning
                    doc.status == "FETCHED" -> colors.success
                    doc.status == "UPLOADED" -> colors.success
                    else -> colors.error
                }
                // In dark mode the APPLY pill is a solid red button with white
                // text. Light mode keeps its original tinted badge, unchanged.
                val showsApplyRed = showApply && colors.isDark && !isExpired && !isExpiringSoon &&
                    doc.status != "FETCHED" && doc.status != "UPLOADED"
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (showsApplyRed) ErrorColor else badgeColor.copy(alpha = 0.15f))
                        .border(
                            width = 1.dp,
                            color = if (showsApplyRed) ErrorColor else badgeColor.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(6.dp)
                        )
                        .clickable(enabled = showApply && applyUrl != null && doc.status != "EXPIRED") { showApplyDialog = true }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        when {
                            isExpired -> {
                                val date = formatExpiryBadgeDate(doc.expiryDate)
                                if (date.isBlank()) AppStrings.get(lang, "Expired")
                                else "${AppStrings.get(lang, "Expired:")} $date"
                            }
                            isExpiringSoon -> {
                                val date = formatExpiryBadgeDate(doc.expiryDate)
                                if (date.isBlank()) AppStrings.get(lang, "Expiring")
                                else "${AppStrings.get(lang, "Expiring:")} $date"
                            }
                            doc.status == "FETCHED" -> AppStrings.get(lang, "FETCHED")
                            doc.status == "UPLOADED" -> AppStrings.get(lang, "UPLOADED")
                            else -> if (showApply) AppStrings.get(lang, "Apply New") else AppStrings.get(lang, "REQUIRED")
                        },
                        fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        color = if (showsApplyRed) Color.White else badgeColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (doc.status == "MISSING") {
                // Fire Safety, Shop Insurance and Water Testing cannot be
                // fetched. These show only a smaller, centered Upload button.
                val t = doc.type.uppercase()
                val hideFetch = t.contains("FIRE") || t.contains("INSURANCE") || t.contains("WATER")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (hideFetch) Arrangement.Center else Arrangement.spacedBy(8.dp)
                ) {
                    if (!hideFetch) {
                        Button(
                            onClick = onFetch,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = fetchTint.copy(alpha = 0.1f),
                                contentColor = fetchTint
                            ),
                            border = BorderStroke(1.dp, fetchTint.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(AppStrings.get(lang, "Auto-Fetch"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    // Upload is the "add a file yourself" path. It uses the deeper
                    // forest green so it carries the same weight as Auto-Fetch while
                    // staying distinct from the teal used for uploaded documents.
                    Button(
                        onClick = onUpload,
                        modifier = if (hideFetch) Modifier.fillMaxWidth(0.9f) else Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = uploadTint.copy(alpha = 0.1f),
                            contentColor = uploadTint
                        ),
                        border = BorderStroke(1.dp, uploadTint.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(AppStrings.get(lang, "Upload"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        if (doc.regNumber.isNotBlank()) {
                            Text("${AppStrings.get(lang, "REG:")} ${doc.regNumber}", fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = onCard)
                        }
                        if (doc.expiryDate.isNotBlank()) {
                            Text("${AppStrings.get(lang, "Exp:")} ${formatExpiryBodyDate(doc.expiryDate)}", fontSize = 12.sp, color = onCardMuted)
                        }
                        if (doc.status == "UPLOADED" && !doc.fileUrl.isNullOrBlank()) {
                            Text(AppStrings.get(lang, "✓ Certificate uploaded"), fontSize = 12.sp, color = colors.vineGreen, fontWeight = FontWeight.Medium)
                        }
                    }

                    // Compact actions: one menu holds every document action, so
                    // the card stays clean and the two similar circular arrows
                    // (re-upload vs renew) no longer sit side by side.
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(
                            onClick = { showActions = true },
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(actionBg)
                        ) {
                            Icon(
                                Icons.Default.MoreVert,
                                contentDescription = AppStrings.get(lang, "More Actions"),
                                tint = actionTint,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
        }
        }
    }

    if (showActions) {
        DocumentActionsSheet(
            docName = doc.name,
            colors = colors,
            lang = lang,
            canRenew = canRenew,
            canApplyNew = isFssaiCancelled,
            onDismiss = { showActions = false },
            onView = { showActions = false; onView() },
            onReupload = { showActions = false; onUpload() },
            onRenew = { showActions = false; onRenew() },
            onApplyNew = { showActions = false; onApplyNew(doc) }
        )
    }

    // ── Apply-now confirmation popup → open IndiaAdvocacy service page ──────
    if (showApplyDialog && applyUrl != null) {
        AlertDialog(
            onDismissRequest = { showApplyDialog = false },
            containerColor = colors.cardBg,
            shape = RoundedCornerShape(20.dp),
            title = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.primary.copy(alpha = 0.1f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Description, contentDescription = null, tint = colors.primary, modifier = Modifier.size(28.dp))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        doc.name,
                        fontWeight = FontWeight.Bold, fontSize = 17.sp,
                        color = colors.textPrimary, textAlign = TextAlign.Center
                    )
                }
            },
            text = {
                Text(
                    AppStrings.get(lang, "If you don't have") + " " + doc.name + " " +
                        AppStrings.get(lang, "yet, apply for it now on our website."),
                    fontSize = 13.sp, color = colors.textSecondary,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = { showApplyDialog = false },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, colors.border)
                    ) {
                        Text(
                            AppStrings.get(lang, "Cancel"),
                            fontWeight = FontWeight.SemiBold, color = colors.textPrimary
                        )
                    }
                    Button(
                        onClick = {
                            showApplyDialog = false
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(applyUrl)))
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (colors.isDark) colors.primary else BrandDark,
                            contentColor = if (colors.isDark) colors.textOnPrimary else Color.White
                        )
                    ) {
                        Text(AppStrings.get(lang, "Continue"), fontWeight = FontWeight.Bold)
                    }
                }
            }
        )
    }
}

// ── Manage Document sheet ────────────────────────────────────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DocumentActionsSheet(
    docName: String,
    colors: AppColors,
    lang: String,
    canRenew: Boolean,
    canApplyNew: Boolean,
    onDismiss: () -> Unit,
    onView: () -> Unit,
    onReupload: () -> Unit,
    onRenew: () -> Unit,
    onApplyNew: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.cardBg,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.border) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
        ) {
            Text(
                AppStrings.get(lang, "Manage Document"),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Text(
                docName,
                fontSize = 12.sp,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))

            DocumentActionRow(
                icon = Icons.Default.Visibility,
                title = AppStrings.get(lang, "View Document"),
                description = AppStrings.get(lang, "Open and check the existing document."),
                tint = colors.accent,
                colors = colors,
                onClick = onView
            )
            DocumentActionRow(
                icon = Icons.Default.CloudUpload,
                title = AppStrings.get(lang, "Re-upload Document"),
                description = AppStrings.get(lang, "Upload an updated document file."),
                tint = colors.vineGreen,
                colors = colors,
                onClick = onReupload
            )
            if (canRenew) {
                DocumentActionRow(
                    icon = Icons.Default.Autorenew,
                    title = AppStrings.get(lang, "Renew License"),
                    description = AppStrings.get(lang, "Start the existing renewal workflow."),
                    tint = colors.warning,
                    colors = colors,
                    onClick = onRenew
                )
            }
            if (canApplyNew) {
                DocumentActionRow(
                    icon = Icons.Default.Add,
                    title = AppStrings.get(lang, "Apply New Licence"),
                    description = AppStrings.get(lang, "This licence is cancelled - apply for a new one."),
                    tint = colors.primary,
                    colors = colors,
                    onClick = onApplyNew
                )
            }
        }
    }
}

@Composable
private fun DocumentActionRow(
    icon: ImageVector,
    title: String,
    description: String,
    tint: Color,
    colors: AppColors,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            Text(
                description,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = colors.textSecondary,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
fun CertificateField(
    label: String, value: String, isHighlight: Boolean = false,
    textColor: Color = Color.Unspecified,
    colors: AppColors = LocalAppColors.current
) {
    val effectiveTextColor = if (textColor == Color.Unspecified) colors.textPrimary else textColor
    Column {
        Text(label.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textSecondary.copy(alpha = 0.6f), letterSpacing = 0.5.sp)
        Text(value, fontSize = if (isHighlight) 14.sp else 12.sp, fontWeight = if (isHighlight) FontWeight.Bold else FontWeight.Normal,
            color = effectiveTextColor, fontFamily = if (isHighlight) FontFamily.Monospace else FontFamily.Default)
        Spacer(modifier = Modifier.height(2.dp))
        HorizontalDivider(color = colors.border.copy(alpha = 0.5f), thickness = 0.5.dp)
    }
}

fun calculateDaysExpired(expiryDate: String): Long {
    if (expiryDate.isBlank()) return 0
    val datePart = expiryDate.trim().take(10)
    return try {
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(datePart) ?: return 0
        val expiry = parsed.time
        val now = System.currentTimeMillis()
        val diffDays = (now - expiry) / (1000 * 60 * 60 * 24)
        if (diffDays > 0) diffDays else 0
    } catch (e: Exception) {
        0
    }
}
