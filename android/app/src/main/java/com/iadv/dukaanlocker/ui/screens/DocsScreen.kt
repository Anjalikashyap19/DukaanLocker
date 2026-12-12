package com.iadv.dukaanlocker.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.iadv.dukaanlocker.ui.components.appBackground
import com.iadv.dukaanlocker.ui.components.SkeletonDocumentCard
import com.iadv.dukaanlocker.ui.components.EmptyStateView
import com.iadv.dukaanlocker.ui.components.ShimmerEffect
import androidx.compose.material.icons.Icons
import com.iadv.dukaanlocker.ui.components.CircularBackButton
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.iadv.dukaanlocker.*
import com.iadv.dukaanlocker.api.ShopResponse
import com.iadv.dukaanlocker.ui.strings.AppStrings
import com.iadv.dukaanlocker.ui.strings.LocalAppLanguage
import com.iadv.dukaanlocker.ui.theme.*

// ── Docs Screen (bottom-nav "Docs" tab) ───────────────────────────────────────
@Composable
fun DocsScreen(
    documents: List<DocumentItem>,
    onFetchDoc: (DocumentItem) -> Unit,
    onUploadDoc: (DocumentItem) -> Unit,
    onViewDoc: (DocumentItem) -> Unit,
    onDeleteDoc: (DocumentItem) -> Unit = {},
    onRenewDoc: (DocumentItem) -> Unit = {},
    onApplyNewLicence: (DocumentItem) -> Unit,
    businesses: List<ShopResponse> = emptyList(),
    isLoadingDocuments: Boolean = false,
    onAddCustomDoc: (String) -> Unit = {},
    targetMissingDocumentType: String? = null,
    onBack: () -> Unit = {}
) {
    val colors = LocalAppColors.current
    val lang = LocalAppLanguage.current
    val shopNameById = businesses.associate { it.id.toString() to it.shopName }
    val grouped = documents.groupBy { it.type }
    val orderedTypes = grouped.keys.sortedBy { grouped[it]?.first()?.name ?: it }

    // Auto-expand + scroll the section for the target missing document type
    val listState = rememberLazyListState()
    var expandedType by remember { mutableStateOf<String?>(targetMissingDocumentType) }
    var scrolledToTarget by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(targetMissingDocumentType) {
        expandedType = targetMissingDocumentType
        if (targetMissingDocumentType == null) scrolledToTarget = null
    }

    LaunchedEffect(targetMissingDocumentType, documents) {
        if (targetMissingDocumentType == null || scrolledToTarget == targetMissingDocumentType) return@LaunchedEffect
        val targetIndex = orderedTypes.indexOf(targetMissingDocumentType)
        if (targetIndex >= 0) {
            listState.scrollToItem(targetIndex)
            scrolledToTarget = targetMissingDocumentType
        }
    }

    Column(modifier = Modifier.fillMaxSize().appBackground(colors)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = colors.headerBar,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularBackButton(onClick = onBack)
                Column(modifier = Modifier.weight(1f).padding(start = 12.dp, end = 12.dp)) {
                    Text(
                        AppStrings.get(lang, "Documents"),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        if (isLoadingDocuments) AppStrings.get(lang, "Loading documents...")
                        else if (documents.isEmpty()) AppStrings.get(lang, "No documents yet")
                        else "${documents.size} ${AppStrings.get(lang, "document")}${if (documents.size == 1) "" else "s"} ${AppStrings.get(lang, "across")} ${businesses.size} ${AppStrings.get(lang, "business")}${if (businesses.size == 1) "" else "es"}",
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    )
                }
            }
        }

        if (isLoadingDocuments) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(4) {
                    SkeletonDocumentCard()
                }
                item { Spacer(modifier = Modifier.height(72.dp)) }
            }
        } else if (documents.isEmpty()) {
            EmptyStateView(
                title = AppStrings.get(lang, "No Documents"),
                subtitle = AppStrings.get(lang, "Upload or auto-fetch documents from a business")
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(orderedTypes) { type ->
                    val docs = grouped[type] ?: emptyList()
                    val isTargetMissing = targetMissingDocumentType != null && type == targetMissingDocumentType
                    DocTypeSection(
                        modifier = Modifier.animateItem(),
                        title = docs.first().name,
                        docType = type,
                        count = docs.size,
                        docs = docs,
                        shopNameById = shopNameById,
                        lang = lang,
                        onFetchDoc = onFetchDoc,
                        onUploadDoc = onUploadDoc,
                        onViewDoc = onViewDoc,
                        onDeleteDoc = onDeleteDoc,
                        onRenewDoc = onRenewDoc,
                        onApplyNewLicence = onApplyNewLicence,
                        isExpanded = expandedType == type,
                        onExpandChange = { expandedType = if (expandedType == type) null else type },
                        isTargetMissing = isTargetMissing
                    )
                }
                if (businesses.isNotEmpty()) {
                    item {
                        OutlinedButton(
                            onClick = { onAddCustomDoc(businesses.first().id.toString()) },
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.4f))
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(AppStrings.get(lang, "Add Custom Document"), color = colors.primary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        }
                    }
                }
                item { Spacer(modifier = Modifier.height(72.dp)) }
            }
        }
    }
}

@Composable
fun DocTypeSection(
    modifier: Modifier = Modifier,
    title: String,
    docType: String = "",
    count: Int,
    docs: List<DocumentItem>,
    shopNameById: Map<String, String>,
    lang: String,
    onFetchDoc: (DocumentItem) -> Unit,
    onUploadDoc: (DocumentItem) -> Unit,
    onViewDoc: (DocumentItem) -> Unit,
    onDeleteDoc: (DocumentItem) -> Unit = {},
    onRenewDoc: (DocumentItem) -> Unit = {},
    onApplyNewLicence: (DocumentItem) -> Unit = {},
    isExpanded: Boolean,
    onExpandChange: (Boolean) -> Unit,
    isTargetMissing: Boolean = false
) {
    val colors = LocalAppColors.current

    Card(
        modifier = modifier
            .fillMaxWidth()
            // The border must use the same rounded shape as the card, or its
            // four sharp corners stick out and look cut.
            .border(
                border = if (isTargetMissing) BorderStroke(2.dp, colors.alertPanelBorder) else BorderStroke(1.dp, colors.border),
                shape = RoundedCornerShape(14.dp)
            ),
        colors = CardDefaults.cardColors(
            containerColor = if (isTargetMissing) colors.alertPanel else colors.cardBg
        ),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onExpandChange(!isExpanded) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val logo = docLogoRes(docType)
                // Same soft plate as the landing page, so every document logo
                // sits on one background tone.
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
                            modifier = Modifier.size((34 * docLogoScale(docType)).dp),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Icon(
                            Icons.Default.Description,
                            contentDescription = null,
                            tint = if (isTargetMissing) colors.alertPanelContent else colors.textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isTargetMissing) colors.alertPanelContent else colors.textPrimary
                    )
                    Text(
                        "$count ${AppStrings.get(lang, "document")}${if (count == 1) "" else "s"}",
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    )
                }
                Icon(
                    if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (isExpanded) AppStrings.get(lang, "Collapse") else AppStrings.get(lang, "Expand"),
                    tint = colors.textSecondary
                )
            }

            if (isExpanded) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val applyNewCallback: (DocumentItem) -> Unit = onApplyNewLicence
                    docs.forEach { doc ->
                        Column {
                            val shopName = shopNameById[doc.businessId]
                            if (!shopName.isNullOrBlank()) {
                                Text(
                                    shopName,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.secondary,
                                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                                )
                            }
                            DocumentCard(
                                doc = doc,
                                onFetch = { onFetchDoc(doc) },
                                onUpload = { onUploadDoc(doc) },
                                onView = { onViewDoc(doc) },
                                onDelete = { onDeleteDoc(doc) },
                                onRenew = { onRenewDoc(doc) },
                                onApplyNew = { applyNewCallback(it) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}
