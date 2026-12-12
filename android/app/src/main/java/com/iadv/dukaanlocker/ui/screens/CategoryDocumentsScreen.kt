package com.iadv.dukaanlocker.ui.screens

import android.content.Intent
import android.net.Uri

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iadv.dukaanlocker.ui.components.appBackground
import com.iadv.dukaanlocker.R
import com.iadv.dukaanlocker.ui.components.CircularBackButton
import com.iadv.dukaanlocker.ui.model.BusinessCategories
import com.iadv.dukaanlocker.ui.strings.AppStrings
import com.iadv.dukaanlocker.ui.strings.LocalAppLanguage
import com.iadv.dukaanlocker.ui.theme.AppColors
import com.iadv.dukaanlocker.ui.theme.IconPlate
import com.iadv.dukaanlocker.ui.theme.LocalAppColors

// ── Category documents: docs required for a business category ────────────────

private data class CategoryDoc(
    val name: String,
    val type: String,
    val icon: ImageVector,
    val accent: Color,
    val subtitle: String,
    val logoRes: Int? = null
)

private val MSME_DOC = CategoryDoc("MSME Certificate", "MSME_CERTIFICATE", Icons.Default.Business, Color(0xFF3F51B5), "Entrepreneurship", R.drawable.msme)
private val GST_DOC = CategoryDoc("GST Registration", "GST", Icons.Default.Receipt, Color(0xFF2563EB), "Tax Registration", R.drawable.gst)
private val FSSAI_DOC = CategoryDoc("FSSAI Food License", "FSSAI_FOOD_LICENSE", Icons.Default.CheckCircle, Color(0xFFE91E63), "Food Safety License", R.drawable.fssai)
private val DRUG_LICENSE_DOC = CategoryDoc("Drug License", "DRUG_LICENSE", Icons.Default.Medication, Color(0xFF2196F3), "Health License", R.drawable.drug)
private val PAN_DOC = CategoryDoc("PAN Card", "PAN", Icons.Default.CreditCard, Color(0xFFF59E0B), "Income Tax", R.drawable.pan)
private val AADHAAR_DOC = CategoryDoc("Aadhaar Card", "AADHAAR", Icons.Default.Person, Color(0xFF0F766E), "Identity", R.drawable.aadhaar)
private val TRADE_LICENSE_DOC = CategoryDoc("Trade License", "TRADE_LICENSE", Icons.Default.Assignment, Color(0xFF7C3AED), "Municipal License", R.drawable.trade_license)
private val SHOP_ESTABLISHMENT_DOC = CategoryDoc("Shop & Establishment", "SHOP_ESTABLISHMENT", Icons.Default.Store, Color(0xFF009688), "Municipal License", R.drawable.shop_esta)
private val FIRE_SAFETY_DOC = CategoryDoc("Fire NOC", "FIRE_SAFETY", Icons.Default.LocalFireDepartment, Color(0xFFFF5722), "Fire Safety", R.drawable.fire_noc)
private val LABOUR_LICENSE_DOC = CategoryDoc("Labour License", "LABOUR_LICENSE", Icons.Default.Groups, Color(0xFF6D4C41), "Contract Labour / OSH Code")
private val WATER_TESTING_DOC = CategoryDoc("Water Testing Report", "WATER_TESTING", Icons.Default.WaterDrop, Color(0xFF0284C7), "IS 10500 Potability Test")
private val LEGAL_METROLOGY_DOC = CategoryDoc("Legal Metrology Registration", "LEGAL_METROLOGY", Icons.Default.Scale, Color(0xFF455A64), "Weights & Measures")
private val POLLUTION_NOC_DOC = CategoryDoc("Pollution NOC (CTE/CTO)", "POLLUTION_NOC", Icons.Default.Air, Color(0xFF43A047), "State Pollution Board")
private val PSARA_DOC = CategoryDoc("PSARA License", "PSARA", Icons.Default.Security, Color(0xFF5E35B1), "Private Security Agency")
private val BIS_DOC = CategoryDoc("BIS / ISI License", "BIS_ISI", Icons.Default.Verified, Color(0xFF1E88E5), "Product Certification")
private val SEED_FERTILIZER_DOC = CategoryDoc("Seed & Fertilizer License", "SEED_FERTILIZER", Icons.Default.Agriculture, Color(0xFF7CB342), "Agriculture Department")

private val CORE_DOCS = listOf(MSME_DOC, GST_DOC, PAN_DOC, AADHAAR_DOC, LABOUR_LICENSE_DOC)

private val OTHERS_DOCS = listOf(MSME_DOC, GST_DOC, PAN_DOC, AADHAAR_DOC, TRADE_LICENSE_DOC, FIRE_SAFETY_DOC, WATER_TESTING_DOC, LABOUR_LICENSE_DOC)

// Every establishment needs a Labour Licence (contract labour under the OSH Code / state labour rules),
// so it is included in every category. Water Testing applies wherever water is used as an ingredient
// or touches food, utensils or food-contact surfaces (FSSAI requires an IS 10500 report at least yearly).
private val requiredDocsByCategory: Map<String, List<CategoryDoc>> = mapOf(
    BusinessCategories.FOOD_RETAIL_GROCERY to listOf(MSME_DOC, GST_DOC, FSSAI_DOC, PAN_DOC, AADHAAR_DOC, TRADE_LICENSE_DOC, SHOP_ESTABLISHMENT_DOC, WATER_TESTING_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.RESTAURANTS_HOTELS_CATERING to listOf(FSSAI_DOC, GST_DOC, MSME_DOC, TRADE_LICENSE_DOC, SHOP_ESTABLISHMENT_DOC, WATER_TESTING_DOC, FIRE_SAFETY_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.BEAUTY_AND_PERSONAL_CARE to listOf(MSME_DOC, GST_DOC, PAN_DOC, AADHAAR_DOC, TRADE_LICENSE_DOC, SHOP_ESTABLISHMENT_DOC, WATER_TESTING_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.HEALTHCARE_CLINICS to listOf(DRUG_LICENSE_DOC, GST_DOC, MSME_DOC, PAN_DOC, AADHAAR_DOC, TRADE_LICENSE_DOC, WATER_TESTING_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.PHARMACY_MEDICAL to listOf(DRUG_LICENSE_DOC, GST_DOC, MSME_DOC, PAN_DOC, AADHAAR_DOC, TRADE_LICENSE_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.EDUCATION_TRAINING to listOf(MSME_DOC, GST_DOC, PAN_DOC, AADHAAR_DOC, TRADE_LICENSE_DOC, SHOP_ESTABLISHMENT_DOC, FIRE_SAFETY_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.GARMENTS_TEXTILE to listOf(MSME_DOC, GST_DOC, PAN_DOC, AADHAAR_DOC, TRADE_LICENSE_DOC, SHOP_ESTABLISHMENT_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.IT_SOFTWARE to listOf(MSME_DOC, GST_DOC, PAN_DOC, AADHAAR_DOC, SHOP_ESTABLISHMENT_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.ELECTRONICS_TELECOM to listOf(MSME_DOC, GST_DOC, PAN_DOC, AADHAAR_DOC, TRADE_LICENSE_DOC, BIS_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.AUTOMOBILE_TRANSPORT to listOf(MSME_DOC, GST_DOC, PAN_DOC, AADHAAR_DOC, TRADE_LICENSE_DOC, SHOP_ESTABLISHMENT_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.BANKING_FINANCE_INSURANCE to listOf(GST_DOC, PAN_DOC, AADHAAR_DOC, MSME_DOC, SHOP_ESTABLISHMENT_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.CONSTRUCTION_MATERIALS to listOf(MSME_DOC, GST_DOC, PAN_DOC, AADHAAR_DOC, TRADE_LICENSE_DOC, POLLUTION_NOC_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.COURIER_LOGISTICS to listOf(GST_DOC, MSME_DOC, PAN_DOC, AADHAAR_DOC, TRADE_LICENSE_DOC, SHOP_ESTABLISHMENT_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.PROFESSIONAL_CONSULTANCY to listOf(MSME_DOC, GST_DOC, PAN_DOC, AADHAAR_DOC, SHOP_ESTABLISHMENT_DOC, LABOUR_LICENSE_DOC),

    // Water-intensive / food businesses
    BusinessCategories.MARRIAGE_BANQUET_EVENTS to listOf(FSSAI_DOC, GST_DOC, MSME_DOC, TRADE_LICENSE_DOC, FIRE_SAFETY_DOC, WATER_TESTING_DOC, POLLUTION_NOC_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.FOOD_WHOLESALE_DISTRIBUTION to listOf(FSSAI_DOC, GST_DOC, MSME_DOC, TRADE_LICENSE_DOC, SHOP_ESTABLISHMENT_DOC, LEGAL_METROLOGY_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.FOOD_MANUFACTURING to listOf(FSSAI_DOC, GST_DOC, MSME_DOC, TRADE_LICENSE_DOC, WATER_TESTING_DOC, LEGAL_METROLOGY_DOC, POLLUTION_NOC_DOC, FIRE_SAFETY_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.BAKERY_CONFECTIONERY to listOf(FSSAI_DOC, GST_DOC, MSME_DOC, TRADE_LICENSE_DOC, SHOP_ESTABLISHMENT_DOC, WATER_TESTING_DOC, LEGAL_METROLOGY_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.BEVERAGES_DAIRY_WATER to listOf(FSSAI_DOC, GST_DOC, MSME_DOC, WATER_TESTING_DOC, BIS_DOC, LEGAL_METROLOGY_DOC, POLLUTION_NOC_DOC, TRADE_LICENSE_DOC, FIRE_SAFETY_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.MEAT_FISH_POULTRY to listOf(FSSAI_DOC, GST_DOC, MSME_DOC, TRADE_LICENSE_DOC, WATER_TESTING_DOC, POLLUTION_NOC_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.FRUITS_VEGETABLES to listOf(FSSAI_DOC, GST_DOC, MSME_DOC, TRADE_LICENSE_DOC, SHOP_ESTABLISHMENT_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.AGRICULTURE_INPUTS to listOf(SEED_FERTILIZER_DOC, GST_DOC, MSME_DOC, TRADE_LICENSE_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.HOTELS_LODGING to listOf(FSSAI_DOC, GST_DOC, MSME_DOC, TRADE_LICENSE_DOC, FIRE_SAFETY_DOC, WATER_TESTING_DOC, SHOP_ESTABLISHMENT_DOC, POLLUTION_NOC_DOC, LABOUR_LICENSE_DOC),

    // Offices, services and other trades
    BusinessCategories.CORPORATE_OFFICES to listOf(MSME_DOC, GST_DOC, PAN_DOC, AADHAAR_DOC, SHOP_ESTABLISHMENT_DOC, FIRE_SAFETY_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.CONTRACTORS_BUILDERS to listOf(MSME_DOC, GST_DOC, PAN_DOC, AADHAAR_DOC, TRADE_LICENSE_DOC, POLLUTION_NOC_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.LABOUR_SECURITY_MANPOWER to listOf(LABOUR_LICENSE_DOC, PSARA_DOC, MSME_DOC, GST_DOC, PAN_DOC, SHOP_ESTABLISHMENT_DOC),
    BusinessCategories.JEWELLERY_COSMETICS to listOf(BIS_DOC, GST_DOC, MSME_DOC, TRADE_LICENSE_DOC, SHOP_ESTABLISHMENT_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.GENERAL_RETAIL to listOf(MSME_DOC, GST_DOC, PAN_DOC, AADHAAR_DOC, TRADE_LICENSE_DOC, SHOP_ESTABLISHMENT_DOC, LEGAL_METROLOGY_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.STATIONERY_PRINTING to listOf(MSME_DOC, GST_DOC, PAN_DOC, AADHAAR_DOC, TRADE_LICENSE_DOC, SHOP_ESTABLISHMENT_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.REPAIR_MAINTENANCE to listOf(MSME_DOC, GST_DOC, PAN_DOC, AADHAAR_DOC, TRADE_LICENSE_DOC, SHOP_ESTABLISHMENT_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.MANUFACTURING_INDUSTRIAL to listOf(MSME_DOC, GST_DOC, TRADE_LICENSE_DOC, POLLUTION_NOC_DOC, FIRE_SAFETY_DOC, LEGAL_METROLOGY_DOC, BIS_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.NGO_RESEARCH to listOf(GST_DOC, MSME_DOC, TRADE_LICENSE_DOC, SHOP_ESTABLISHMENT_DOC, LABOUR_LICENSE_DOC),
    BusinessCategories.OTHERS to OTHERS_DOCS,
    BusinessCategories.OTHER_NOT_LISTED to OTHERS_DOCS
)

private fun requiredDocsFor(category: String?): List<CategoryDoc> =
    if (category.isNullOrBlank()) CORE_DOCS
    else requiredDocsByCategory[category] ?: CORE_DOCS

// ── Category Documents screen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryDocumentsScreen(
    categoryName: String,
    onBack: () -> Unit
) {
    val colors = LocalAppColors.current
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(categoryName) }
    var categoryExpanded by remember { mutableStateOf(false) }

    val docs = requiredDocsFor(selectedCategory).filter { doc ->
        searchQuery.isBlank() || doc.name.contains(searchQuery.trim(), ignoreCase = true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .appBackground(colors)
            .verticalScroll(rememberScrollState())
    ) {
        // Header: back button + search bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularBackButton(onClick = onBack)
            Spacer(modifier = Modifier.width(6.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                // Slightly shorter than the Material default (56dp) so the
                // search row sits tighter under the status bar. The default
                // 16dp vertical content padding still applies, so the text
                // line height is kept short enough (18dp) to fit 52 - 32dp
                // and the placeholder is never clipped.
                modifier = Modifier.weight(1f).height(52.dp),
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                textStyle = LocalTextStyle.current.copy(fontSize = 14.sp, lineHeight = 18.sp),
                placeholder = { Text(text = AppStrings.get(lang, "Search for documents"), fontSize = 14.sp, lineHeight = 18.sp) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.border,
                    focusedLabelColor = colors.primary,
                    unfocusedLabelColor = colors.textSecondary,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    cursorColor = colors.primary
                )
            )
        }

        // Filters: Category
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box {
                FilterChip(
                    selected = selectedCategory != null,
                    onClick = { categoryExpanded = true },
                    // Long category names must ellipsise inside the chip instead
                    // of pushing it past the screen edge.
                    modifier = Modifier.widthIn(max = 260.dp),
                    label = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = AppStrings.get(lang, selectedCategory ?: "Category"),
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                )
                DropdownMenu(expanded = categoryExpanded, onDismissRequest = { categoryExpanded = false }) {
                    DropdownMenuItem(text = { Text(text = AppStrings.get(lang, "All Documents")) }, onClick = { selectedCategory = null; categoryExpanded = false })
                    BusinessCategories.all.forEach { cat ->
                        DropdownMenuItem(text = { Text(text = AppStrings.get(lang, cat)) }, onClick = { selectedCategory = cat; categoryExpanded = false })
                    }
                }
            }
        }

        // Section header — full width, sharp edges, light tint of the theme blue
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp)
                .background(colors.primary.copy(alpha = 0.10f))
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Text(
                text = AppStrings.get(lang, selectedCategory ?: "All Documents"),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = colors.primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (docs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp)
                    .padding(top = 28.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = AppStrings.get(lang, "No documents found for this search"),
                    fontSize = 13.sp,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            docs.forEachIndexed { idx, doc ->
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(IconPlate),
                            contentAlignment = Alignment.Center
                        ) {
                            val logo = doc.logoRes ?: docLogoRes(doc.type)
                            if (logo != null) {
                                Image(
                                    painter = painterResource(id = logo),
                                    contentDescription = null,
                                    modifier = Modifier.size((40 * docLogoScale(doc.type)).dp),
                                    contentScale = ContentScale.Fit
                                )
                            } else {
                                Icon(
                                    imageVector = doc.icon,
                                    contentDescription = null,
                                    tint = doc.accent,
                                    // 87% of the 46dp tile, matching the home cards.
                                    modifier = Modifier.size(40.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = doc.name,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(text = doc.subtitle, fontSize = 12.sp, color = colors.textSecondary)
                        }
                        val applyUrl = applyUrlFor(doc.type)
                        if (applyUrl != null) {
                            TextButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(applyUrl)))
                                    }
                                }
                            ) {
                                Text(
                                    text = AppStrings.get(LocalAppLanguage.current, "Apply New"),
                                    color = colors.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                    if (idx < docs.lastIndex) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(colors.border)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))
    }
}
