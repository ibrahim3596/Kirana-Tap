package com.retailpos.app.ui

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Scale
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.retailpos.app.camera.LiveBarcodeScannerCard
import com.retailpos.app.data.GlobalCatalogEntry
import com.retailpos.app.data.GlobalCatalogRepository
import com.retailpos.app.domain.RetailMoney
import com.retailpos.app.domain.RetailUnits
import com.retailpos.app.share.BillShareFormatter
import com.retailpos.app.share.PickContactButton
import com.retailpos.app.share.ReportCsvExporter
import com.retailpos.app.share.ReportCsvKind
import com.retailpos.app.share.UpiPaymentHelper
import com.retailpos.app.share.UpiQrCodeView
import com.retailpos.app.share.WhatsAppShareHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.retailpos.app.ui.theme.LocalRetailSemanticColors
import com.retailpos.app.ui.theme.RetailRadii
import com.retailpos.app.ui.theme.RetailSpacing
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

private enum class ShopSegment { Items, Pending }
private enum class ShopFilter(val label: String) {
    All("All"),
    Packed("Packed"),
    Loose("Loose"),
    LowStock("Low Stock")
}

private enum class SalesSegment(val label: String) {
    Sales("Sales"),
    Udhaar("Udhaar"),
    Best("Best")
}

@Composable
internal fun SegmentedPillBar(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    badgeCounts: Map<Int, Int> = emptyMap(),
) {
    Surface(
        shape = RoundedCornerShape(RetailRadii.field),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .padding(4.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            labels.forEachIndexed { idx, label ->
                val selected = idx == selectedIndex
                val badge = badgeCounts[idx] ?: 0
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .selectable(
                            selected = selected,
                            role = androidx.compose.ui.semantics.Role.Tab,
                            onClick = { onSelect(idx) },
                        ),
                    shape = RoundedCornerShape(RetailRadii.small),
                    color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant,
                    border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (badge > 0) {
                            Box(
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f), CircleShape)
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    badge.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyShopTab(
    store: RetailStoreContract,
    onSettings: () -> Unit,
    onProduct: (String) -> Unit,
    onNewProduct: () -> Unit,
    onCapture: () -> Unit,
    onStockBarcode: () -> Unit,
    onStockLoose: () -> Unit,
    onReceive: (String?) -> Unit,
    onAdjust: (String?) -> Unit,
    onNotify: (String) -> Unit = {},
    onOpenPlans: () -> Unit = {},
) {
    val context = LocalContext.current
    val globalCatalog = remember(context) { GlobalCatalogRepository.getInstance(context) }
    val localPrefs = remember(context) { context.getSharedPreferences("retailpos_local_prefs", Context.MODE_PRIVATE) }
    val shopCloudCoordinator = remember(store.isPrototypePreview, context) {
        if (store.isPrototypePreview) null
        else com.retailpos.app.cloud.CloudSyncCoordinator.getInstance(context)
    }
    val shopCloudState = shopCloudCoordinator?.state?.collectAsState()?.value
    val canUseSmartScan = if (store.isPrototypePreview) true else (shopCloudState?.entitlement()?.canUseSmartScan ?: true)
    var shopUpgradePrompt by remember { mutableStateOf<ProLockPrompt?>(null) }
    var segment by rememberSaveable { mutableStateOf(ShopSegment.Items) }
    var filter by rememberSaveable { mutableStateOf(ShopFilter.All) }
    var shopSearchQuery by rememberSaveable { mutableStateOf("") }
    var showShopVoiceSheet by remember { mutableStateOf(false) }
    var showReorderDialog by remember { mutableStateOf(false) }
    var distributorPhone by remember { mutableStateOf(localPrefs.getString("distributor_phone", "").orEmpty()) }
    var globalMatches by remember { mutableStateOf<List<GlobalCatalogEntry>>(emptyList()) }
    var quickAddEntry by remember { mutableStateOf<GlobalCatalogEntry?>(null) }

    LaunchedEffect(shopSearchQuery, segment) {
        val q = shopSearchQuery.trim()
        globalMatches = if (segment == ShopSegment.Items && q.length >= 2) {
            globalCatalog.search(q, limit = 15)
        } else {
            emptyList()
        }
    }

    val pendingList by remember(store) { derivedStateOf { store.pendingProducts() } }
    val allItems by remember(store, shopSearchQuery) { derivedStateOf { store.filteredProducts(shopSearchQuery) } }
    val lowStock by remember(store) { derivedStateOf { store.lowStockProducts() } }
    val hasActiveProducts by remember(store) { derivedStateOf { store.products.any { !it.archived } } }
    val filteredGlobalMatches by remember(store, globalMatches) {
        derivedStateOf {
            val activeShopProducts = store.products.filter { !it.archived }
            val stockedBarcodes = activeShopProducts
                .mapNotNull { it.barcode.trim().takeIf(String::isNotEmpty) }
                .toSet()
            val stockedNameBrands = activeShopProducts
                .map { it.name.trim().lowercase() to it.brand.trim().lowercase() }
                .toSet()
            globalMatches.filter { entry ->
                val barcodeTaken = entry.barcode.isNotBlank() && entry.barcode.trim() in stockedBarcodes
                val nameBrandTaken = (entry.productName.trim().lowercase() to entry.brand.trim().lowercase()) in stockedNameBrands
                !barcodeTaken && !nameBrandTaken
            }
        }
    }
    val filteredItems = remember(allItems, filter) {
        when (filter) {
            ShopFilter.All -> allItems
            ShopFilter.Packed -> allItems.filter { !it.isLoose }
            ShopFilter.Loose -> allItems.filter { it.isLoose }
            ShopFilter.LowStock -> allItems.filter { it.stock <= it.lowStockAt }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = RetailSpacing.screenHorizontal)
            .imePadding()
            .testTag("shop-scroll"),
        verticalArrangement = Arrangement.spacedBy(RetailSpacing.cardGap)
    ) {
        item {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    KiranaTapBrandBadge(size = 34.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            store.shopName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${store.products.count { !it.archived }} items · ${store.lowStockProducts().size} low stock",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = onSettings,
                    modifier = Modifier
                        .testTag("shop-settings-btn")
                        .semantics { contentDescription = "Settings" }
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                }
            }
        }

        item {
            SegmentedPillBar(
                labels = listOf("Items (${allItems.size})", "Pending (${pendingList.size})"),
                selectedIndex = if (segment == ShopSegment.Items) 0 else 1,
                onSelect = { idx -> segment = if (idx == 0) ShopSegment.Items else ShopSegment.Pending },
                badgeCounts = if (pendingList.isNotEmpty()) mapOf(1 to pendingList.size) else emptyMap()
            )
        }

        if (segment == ShopSegment.Items) {
            item {
                val semantic = LocalRetailSemanticColors.current
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Row 1 — Primary quick-stock actions (wider tinted cards)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = onStockBarcode,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            color = semantic.successContainer,
                            border = BorderStroke(1.dp, semantic.success.copy(alpha = 0.25f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.QrCodeScanner,
                                    contentDescription = null,
                                    tint = semantic.success,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    "Barcode",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = semantic.onSuccessContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Surface(
                            onClick = onStockLoose,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            color = semantic.marigoldContainer,
                            border = BorderStroke(1.dp, semantic.marigold.copy(alpha = 0.30f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.Scale,
                                    contentDescription = null,
                                    tint = semantic.marigold,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    "Loose",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = semantic.onMarigoldContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    // Row 2 — Secondary quick-stock pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = {
                                if (canUseSmartScan) {
                                    onCapture()
                                } else {
                                    shopUpgradePrompt = ProLockPrompt(
                                        title = "Smart Scan paused",
                                        message = "Camera pack & MRP scanning requires an active Solo Pro or Family Pro pass. Renew anytime with a one-time UPI payment.",
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(RetailRadii.pill),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.DocumentScanner,
                                    contentDescription = null,
                                    tint = semantic.info,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    "Capture",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Surface(
                            onClick = onNewProduct,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(RetailRadii.pill),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.EditNote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    "Manual",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            item {
                SearchField(
                    value = shopSearchQuery,
                    onValueChange = { shopSearchQuery = it },
                    placeholder = "Search items, Hinglish or barcode",
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        VoiceMicIconButton(
                            onMicReady = { showShopVoiceSheet = true },
                            contentDescription = "Voice search or stock in",
                            onPermissionDenied = { onNotify("Microphone permission is required for voice input") }
                        )
                    }
                )
            }

            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ShopFilter.entries.forEach { option ->
                        FilterChip(
                            selected = filter == option,
                            onClick = { filter = option },
                            label = { Text(option.label, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }

            if (hasActiveProducts) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistChip(
                            onClick = { onReceive(null) },
                            label = { Text("Receive stock", maxLines = 1, softWrap = false) }
                        )
                        AssistChip(
                            onClick = { onAdjust(null) },
                            label = { Text("Adjust stock", maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }

            if (lowStock.isNotEmpty()) {
                item {
                    val semantic = LocalRetailSemanticColors.current
                    OutlinedButton(
                        onClick = {
                            distributorPhone = localPrefs.getString("distributor_phone", "").orEmpty()
                            showReorderDialog = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = RetailSpacing.actionHeight),
                        shape = RoundedCornerShape(RetailRadii.field),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = semantic.marigoldContainer,
                            contentColor = semantic.marigold
                        ),
                        border = BorderStroke(1.dp, semantic.marigold)
                    ) {
                        Text("WhatsApp Reorder (${lowStock.size})", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (filteredItems.isEmpty() && filteredGlobalMatches.isEmpty()) {
                val hasActiveCatalog = hasActiveProducts
                val isEmptyShop = shopSearchQuery.isBlank() && !hasActiveCatalog
                item {
                    EmptyPanel(
                        title = if (isEmptyShop) "No items yet" else "No matching items",
                        message = if (isEmptyShop) {
                            "Tap a quick action above or search the global catalog to start stocking your shop."
                        } else {
                            "Try a different search or use a quick action above to stock new items."
                        },
                        action = "Stock Barcode Items",
                        onAction = onStockBarcode
                    )
                }
            } else {
                items(filteredItems, key = { it.id }) { product ->
                    val isOut = product.stock <= 0.0
                    val isLow = product.stock <= product.lowStockAt
                    SurfaceCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onProduct(product.id) },
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ProductAvatar(
                                emoji = product.image,
                                size = 44,
                                name = product.name,
                                unit = product.unit
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    product.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    listOf(product.brand.ifBlank { "Local" }, product.variant)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    moneyPaise(product.sellingPricePaise),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                StatusTag(
                                    text = if (isOut) "Out · 0 ${product.unit}" else "${quantityLabel(product.stock)} ${product.unit}",
                                    tone = when {
                                        isOut -> TagTone.Danger
                                        isLow -> TagTone.Warning
                                        else -> TagTone.Neutral
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (filteredGlobalMatches.isNotEmpty()) {
                item { SectionTitle("Global Kirana Catalog", "${filteredGlobalMatches.size} matches · tap to add") }
                items(filteredGlobalMatches, key = { "gc_${it.id}" }) { entry ->
                    val mrpPaise = entry.mrpPaise?.takeIf { it > 0L }
                    val sellingPaise = entry.sellingPricePaise?.takeIf { it > 0L }
                    val displayPrice = mrpPaise ?: sellingPaise
                    SurfaceCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { quickAddEntry = entry },
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ProductAvatar(
                                emoji = "",
                                size = 44,
                                name = entry.productName,
                                unit = entry.billingUnit
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    listOf(entry.productName, entry.packSize).filter { it.isNotBlank() }.joinToString(" · "),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${entry.brand.ifBlank { entry.category }} · ${entry.billingUnit}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (displayPrice != null) {
                                    Text(
                                        moneyPaise(displayPrice),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    StatusTag(
                                        if (entry.itemType == "LOOSE") "Loose" else "Add",
                                        if (entry.itemType == "LOOSE") TagTone.Warning else TagTone.Success
                                    )
                                } else {
                                    StatusTag("Set rate", TagTone.Warning)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (pendingList.isEmpty()) {
                item {
                    EmptyPanel(
                        title = "No pending items",
                        message = "Unknown barcodes sold quickly during rush hours appear here for cost & stock completion."
                    )
                }
            } else {
                items(pendingList, key = { it.id }) { product ->
                    PendingItemCard(store = store, product = product, onSaved = {})
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    if (shopUpgradePrompt != null) {
        ProUpgradeDialog(
            prompt = shopUpgradePrompt!!,
            onDismiss = { shopUpgradePrompt = null },
            onViewPlans = onOpenPlans,
        )
    }
    if (showReorderDialog) {
        var phoneError by remember { mutableStateOf<String?>(null) }
        val reorderText = BillShareFormatter.formatDistributorReorderList(
            shopName = store.shopName,
            shopPhone = store.shopPhone,
            lowStockProducts = lowStock,
        )
        AlertDialog(
            onDismissRequest = { showReorderDialog = false },
            title = { Text("Distributor WhatsApp Reorder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = distributorPhone,
                        onValueChange = {
                            distributorPhone = it.filter(Char::isDigit).take(10)
                            phoneError = null
                        },
                        label = { Text("Distributor phone (optional)") },
                        placeholder = { Text("10-digit mobile number") },
                        singleLine = true,
                        isError = phoneError != null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (phoneError != null) {
                        Text(
                            phoneError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    PickContactButton(
                        label = "Pick distributor contact",
                        modifier = Modifier.fillMaxWidth(),
                        onPicked = { _, pickedPhone ->
                            distributorPhone = pickedPhone
                            phoneError = null
                        },
                        onError = { phoneError = it },
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(reorderText, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val validPhone = if (distributorPhone.isBlank()) {
                            null
                        } else {
                            BillShareFormatter.normalizeIndianPhone(distributorPhone)
                        }
                        if (distributorPhone.isNotBlank() && validPhone == null) {
                            phoneError = "Enter a valid 10-digit Indian mobile number or leave blank to choose in WhatsApp."
                        } else {
                            phoneError = null
                            if (validPhone != null) {
                                localPrefs.edit().putString("distributor_phone", validPhone).apply()
                            }
                            showReorderDialog = false
                            if (!WhatsAppShareHelper.shareText(context, reorderText, validPhone)) {
                                onNotify("No sharing app is available on this device.")
                            }
                        }
                    }
                ) { Text("Open WhatsApp") }
            },
            dismissButton = {
                TextButton(onClick = { showReorderDialog = false }) { Text("Cancel") }
            },
        )
    }

    val activeQuickAdd = quickAddEntry
    if (activeQuickAdd != null) {
        val unit = activeQuickAdd.billingUnit.ifBlank { if (activeQuickAdd.itemType == "LOOSE") "kg" else "pc" }
        val isLoose = unit in listOf("kg", "g", "L", "ml")
        val defaultOpeningStock = when (unit) {
            "g", "ml" -> "500"
            "kg", "L" -> "5"
            else -> "10"
        }
        val defaultLowStockAt = when (unit) {
            "g", "ml" -> 200.0
            "kg", "L" -> 2.0
            else -> 5.0
        }
        val initialMrp = activeQuickAdd.mrpPaise?.takeIf { it > 0L } ?: activeQuickAdd.sellingPricePaise?.takeIf { it > 0L }
        var sellingInput by remember(activeQuickAdd.id) {
            mutableStateOf(if (initialMrp != null) formatRupeesInput(initialMrp) else "")
        }
        var totalPaidInput by remember(activeQuickAdd.id) { mutableStateOf("") }
        var openingStockInput by remember(activeQuickAdd.id) {
            mutableStateOf(defaultOpeningStock)
        }
        var quickAddError by remember(activeQuickAdd.id) { mutableStateOf<String?>(null) }
        var saving by remember(activeQuickAdd.id) { mutableStateOf(false) }
        val quickAddSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

        ModalBottomSheet(
            onDismissRequest = { quickAddEntry = null },
            sheetState = quickAddSheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = RetailSpacing.screenHorizontal)
                    .padding(bottom = 28.dp)
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProductAvatar(
                        emoji = "",
                        size = 44,
                        name = activeQuickAdd.productName,
                        unit = unit,
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            activeQuickAdd.productName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            listOf(activeQuickAdd.brand.ifBlank { activeQuickAdd.category }, activeQuickAdd.packSize)
                                .filter { it.isNotBlank() }
                                .joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    StatusTag(unit, if (isLoose) TagTone.Warning else TagTone.Neutral)
                }
                OutlinedTextField(
                    value = sellingInput,
                    onValueChange = { sellingInput = it; quickAddError = null },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Selling price per $unit (₹)") },
                    placeholder = { Text(if (initialMrp != null) formatRupeesInput(initialMrp) else "Enter price") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(
                    value = openingStockInput,
                    onValueChange = { openingStockInput = it; quickAddError = null },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Opening stock ($unit)") },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (unit == "pc") KeyboardType.Number else KeyboardType.Decimal
                    ),
                )
                OutlinedTextField(
                    value = totalPaidInput,
                    onValueChange = { totalPaidInput = it; quickAddError = null },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Total paid to distributor (₹, optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                if (quickAddError != null) {
                    Text(
                        quickAddError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                PrimaryAction("Add to shop stock", Modifier.fillMaxWidth(), enabled = !saving) {
                    if (saving) return@PrimaryAction
                    val sellingPaise = RetailMoney.parseRupeesToPaise(sellingInput)
                    val stockVal = openingStockInput.toDoubleOrNull()
                    val totalPaidPaise = if (totalPaidInput.isBlank()) null else RetailMoney.parseRupeesToPaise(totalPaidInput)
                    when {
                        sellingPaise == null || sellingPaise <= 0L ->
                            quickAddError = "Enter a valid selling price greater than ₹0."
                        stockVal == null || !stockVal.isFinite() || stockVal <= 0.0 ->
                            quickAddError = "Enter an opening stock greater than 0."
                        unit == "pc" && !hasValidUnitPrecision(unit, stockVal) ->
                            quickAddError = "Piece stock must be a whole number."
                        totalPaidInput.isNotBlank() && (totalPaidPaise == null || totalPaidPaise < 0L) ->
                            quickAddError = "Enter a valid distributor total or leave blank."
                        else -> {
                            saving = true
                            val unitCostPaise = if (totalPaidPaise != null) {
                                BigDecimal.valueOf(totalPaidPaise)
                                    .divide(BigDecimal.valueOf(stockVal), 0, RoundingMode.HALF_UP)
                                    .toLong()
                            } else {
                                activeQuickAdd.estimatedPurchaseCostPaise ?: 0L
                            }
                            val saved = store.saveProduct(
                                id = null,
                                name = activeQuickAdd.productName,
                                brand = activeQuickAdd.brand,
                                variant = activeQuickAdd.packSize,
                                barcode = activeQuickAdd.barcode,
                                sku = "",
                                mrpPaise = activeQuickAdd.mrpPaise ?: sellingPaise,
                                unit = unit,
                                sellingPricePaise = sellingPaise,
                                unitCostPaise = unitCostPaise,
                                stock = stockVal,
                                lowStockAt = defaultLowStockAt,
                                image = "",
                                category = activeQuickAdd.category.takeIf { it.isNotBlank() },
                            )
                            if (saved != null) {
                                quickAddEntry = null
                                onNotify("Added to shop")
                            } else {
                                saving = false
                                quickAddError = "Could not add this item. Check the values and try again."
                            }
                        }
                    }
                }
            }
        }
    }
    if (showShopVoiceSheet) {
        VoiceInputSheet(
            mode = VoiceSheetMode.INVENTORY,
            store = store,
            onDismiss = { showShopVoiceSheet = false },
            onSearchQuery = { q ->
                shopSearchQuery = q
                segment = ShopSegment.Items
            },
            onDraftStockIn = { items ->
                var updated = 0
                items.forEach { (productId, qty, unitCostPaise) ->
                    val ok = if (unitCostPaise > 0L) {
                        store.receiveStock(productId, qty, unitCostPaise)
                    } else {
                        val prod = store.product(productId)
                        val totalCost = if (prod != null && prod.unitCostPaise > 0L) {
                            RetailMoney.lineTotalPaise(prod.unitCostPaise, qty)
                        } else {
                            0L
                        }
                        store.receiveStockBatch(productId, qty, totalCost)
                    }
                    if (ok) updated += 1
                }
                if (updated > 0) {
                    onNotify("Stock updated for $updated ${if (updated == 1) "item" else "items"}")
                } else {
                    onNotify("Could not update stock. Check item quantities.")
                }
            },
            onNotify = onNotify
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MakeBillTab(
    store: RetailStoreContract,
    onScanBarcode: () -> Unit,
    onUnknownBarcode: (String) -> Unit,
    onReceipt: (String) -> Unit,
    onStockLoose: () -> Unit,
    onNotify: (String) -> Unit = {},
    onNotifyWithAction: (String, String, () -> Unit) -> Unit = { _, _, _ -> },
    onOpenPlans: () -> Unit = {},
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val compact = configuration.screenHeightDp < 700 || configuration.screenWidthDp < 360
    val globalCatalog = remember(context) { GlobalCatalogRepository.getInstance(context) }
    val billCloudCoordinator = remember(store.isPrototypePreview, context) {
        if (store.isPrototypePreview) null
        else com.retailpos.app.cloud.CloudSyncCoordinator.getInstance(context)
    }
    val billCloudState = billCloudCoordinator?.state?.collectAsState()?.value
    val billEval = if (store.isPrototypePreview) null else billCloudState?.entitlement()
    val dailyBillLimit = billEval?.dailyBillLimit
    val today = LocalDate.now()
    val todayBillCount = remember(store.bills, today) { store.billsForPeriod("Today").size }
    var billUpgradePrompt by remember { mutableStateOf<ProLockPrompt?>(null) }
    val checkDailyBillLimit: () -> Boolean = {
        if (dailyBillLimit != null && todayBillCount >= dailyBillLimit) {
            billUpgradePrompt = ProLockPrompt(
                title = "Daily free limit reached ($dailyBillLimit/$dailyBillLimit)",
                message = "You've created all $dailyBillLimit free bills for today. Your limit resets at midnight — or renew Solo/Family Pro for unlimited billing right now.",
                actionLabel = "View Pro Plans",
            )
            false
        } else {
            true
        }
    }

    var showSearch by remember { mutableStateOf(false) }
    var billSearchQuery by rememberSaveable { mutableStateOf("") }
    var showBillVoiceSheet by remember { mutableStateOf(false) }
    var showLooseSheet by remember { mutableStateOf(false) }
    var initialLoosePickerProduct by remember { mutableStateOf<DemoProduct?>(null) }
    var showDiscount by remember { mutableStateOf(false) }
    var showUpiSheet by remember { mutableStateOf(false) }
    var showUdhaarSheet by remember { mutableStateOf(false) }
    var checkoutError by remember { mutableStateOf<String?>(null) }
    var pendingRateEntry by remember { mutableStateOf<GlobalCatalogEntry?>(null) }
    var discountInput by remember {
        mutableStateOf(if (store.billDiscountPaise > 0L) formatRupeesInput(store.billDiscountPaise) else "")
    }
    var discountError by remember { mutableStateOf<String?>(null) }
    var quantityEditorProductId by remember { mutableStateOf<String?>(null) }
    var quantityEditorValue by remember { mutableStateOf("") }
    var quantityDialogError by remember { mutableStateOf<String?>(null) }
    var globalSearchMatches by remember { mutableStateOf<List<GlobalCatalogEntry>>(emptyList()) }

    LaunchedEffect(showDiscount, store.cart.isEmpty()) {
        if (showDiscount || store.cart.isEmpty()) {
            discountInput = if (store.billDiscountPaise > 0L) formatRupeesInput(store.billDiscountPaise) else ""
            discountError = null
        }
    }

    LaunchedEffect(store.sellNotice) {
        val notice = store.sellNotice ?: return@LaunchedEffect
        onNotifyWithAction(notice, "OK", {})
        store.sellNotice = null
    }

    LaunchedEffect(billSearchQuery, showSearch) {
        val q = billSearchQuery.trim()
        globalSearchMatches = if (showSearch && q.length >= 2) {
            globalCatalog.search(q, limit = 10)
        } else {
            emptyList()
        }
    }

    val filteredGlobalSearchMatches by remember(store, globalSearchMatches) {
        derivedStateOf {
            val activeShopProducts = store.products.filter { !it.archived }
            val stockedBarcodes = activeShopProducts
                .mapNotNull { it.barcode.trim().takeIf(String::isNotEmpty) }
                .toSet()
            val stockedNameBrands = activeShopProducts
                .map { it.name.trim().lowercase() to it.brand.trim().lowercase() }
                .toSet()
            globalSearchMatches.filter { entry ->
                val barcodeTaken = entry.barcode.isNotBlank() && entry.barcode.trim() in stockedBarcodes
                val nameBrandTaken = (entry.productName.trim().lowercase() to entry.brand.trim().lowercase()) in stockedNameBrands
                !barcodeTaken && !nameBrandTaken
            }
        }
    }

    val total = store.cartTotalPaise()
    val itemCount = store.cart.size

    Column(modifier = Modifier.fillMaxSize().imePadding()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = RetailSpacing.screenHorizontal, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                KiranaTapBrandBadge(size = 34.dp)
                Text(
                    store.shopName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Collapsible embedded scanner with torch toggle & 30s idle auto-pause
        if (showSearch) {
            Surface(
                onClick = {
                    showSearch = false
                    billSearchQuery = ""
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = RetailSpacing.screenHorizontal, vertical = 4.dp),
                shape = RoundedCornerShape(RetailRadii.field),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.QrCodeScanner,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        "Tap to resume live scanner",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "Show",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = RetailSpacing.screenHorizontal, vertical = 6.dp)
            ) {
                LiveBarcodeScannerCard(
                    title = "Live Barcode Scanner",
                    subtitle = "Point at barcode to add to bill",
                    heightDp = if (compact) 150 else 185,
                    autoPauseMillis = 30_000L
                ) { detected ->
                    val match = store.productByBarcode(detected)
                    val pending = store.pendingProductByBarcode(detected)
                    when {
                        match != null -> store.addScannedProductToCart(match.id)
                        pending != null -> store.addScannedProductToCart(pending.id)
                        RetailUnits.isValidRetailBarcode(detected) -> onUnknownBarcode(detected)
                    }
                }
            }
        }

        // Live bill + search + sticky settlement footer
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = RetailSpacing.screenHorizontal)
        ) {
            // Live bill header
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Bill · $itemCount ${if (itemCount == 1) "item" else "items"}",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val semantic = LocalRetailSemanticColors.current
                    Surface(
                        onClick = { showLooseSheet = true },
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(RetailRadii.pill),
                        color = semantic.marigoldContainer,
                        border = BorderStroke(1.dp, semantic.marigold)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "+ Loose",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = semantic.onMarigoldContainer,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    VoiceMicIconButton(
                        onMicReady = { showBillVoiceSheet = true },
                        contentDescription = "Voice billing",
                        onPermissionDenied = { onNotify("Microphone permission is required for voice billing") }
                    )
                    IconButton(onClick = {
                        if (showSearch) billSearchQuery = ""
                        showSearch = !showSearch
                    }) {
                        Icon(
                            if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = "Search items"
                        )
                    }
                    IconButton(onClick = onScanBarcode) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = "Scan barcode")
                    }
                    if (store.cart.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                val savedCart = store.cart.toList()
                                val savedDiscount = store.billDiscountPaise
                                store.clearCart()
                                onNotifyWithAction("Bill cleared", "Undo") {
                                    savedCart.forEach { line ->
                                        store.setCartQuantity(line.productId, line.quantity)
                                    }
                                    if (savedDiscount > 0L) store.setBillDiscountPaise(savedDiscount)
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("Clear", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            if (showSearch) {
                SearchField(
                    value = billSearchQuery,
                    onValueChange = { billSearchQuery = it },
                    placeholder = "Search shop items or barcode",
                    modifier = Modifier.padding(bottom = 6.dp),
                    trailingIcon = {
                        VoiceMicIconButton(
                            onMicReady = { showBillVoiceSheet = true },
                            contentDescription = "Voice billing search",
                            onPermissionDenied = { onNotify("Microphone permission is required for voice billing") }
                        )
                    }
                )
            }

            val quickGridItems = remember(store.products.toList(), billSearchQuery) {
                if (billSearchQuery.isNotBlank()) emptyList()
                else {
                    val active = store.products.filter { !it.archived && !it.pendingSetup }
                    val fastLooseOrSachet = active.filter { p ->
                        p.isLoose || p.unit in RetailUnits.looseUnits || p.sellingPricePaise in 100L..1000L
                    }
                    val rest = active.filter { it !in fastLooseOrSachet }
                    (fastLooseOrSachet + rest).take(8)
                }
            }
            if (quickGridItems.isNotEmpty()) {
                val topRow = quickGridItems.filterIndexed { idx, _ -> idx % 2 == 0 }
                val bottomRow = quickGridItems.filterIndexed { idx, _ -> idx % 2 == 1 }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(topRow, bottomRow).filter { it.isNotEmpty() }.forEach { rowItems ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            rowItems.forEach { p ->
                                Surface(
                                    onClick = {
                                        if (p.isLoose || p.unit in RetailUnits.looseUnits) {
                                            initialLoosePickerProduct = p
                                            showLooseSheet = true
                                        } else {
                                            if (store.addToCart(p.id)) {
                                                onNotify("Added ${p.name}")
                                            } else {
                                                onNotify("Could not add ${p.name} (check stock)")
                                            }
                                        }
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(RetailRadii.field),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            p.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            moneyPaise(p.sellingPricePaise),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("sell-scroll"),
                verticalArrangement = Arrangement.spacedBy(RetailSpacing.cardGap)
            ) {
                if (store.cart.isNotEmpty()) {
                    items(store.cart, key = { "cart_${it.productId}" }) { line ->
                        val product = store.product(line.productId) ?: return@items
                        val lineTotal = RetailMoney.lineTotalPaise(product.sellingPricePaise, line.quantity)
                        SurfaceCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(product.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${moneyPaise(product.sellingPricePaise)} / ${product.unit}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(moneyPaise(lineTotal), fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val allowUntrackedStock = product.pendingSetup || product.isLoose || product.unit in RetailUnits.looseUnits
                                OutlinedIconButton(
                                    onClick = {
                                        if (line.quantity <= 1.0) store.removeFromCart(product.id)
                                        else store.setCartQuantity(product.id, RetailUnits.addLooseQuantity(line.quantity, -1.0))
                                    }
                                ) {
                                    Icon(
                                        Icons.Rounded.Remove,
                                        contentDescription = "Decrease quantity",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                TextButton(onClick = {
                                    if (product.isLoose || product.unit in listOf("kg", "g", "L", "ml")) {
                                        initialLoosePickerProduct = product
                                        showLooseSheet = true
                                    } else {
                                        quantityEditorProductId = product.id
                                        quantityEditorValue = quantityLabel(line.quantity)
                                        quantityDialogError = null
                                    }
                                }) {
                                    Text("${quantityLabel(line.quantity)} ${product.unit}", fontWeight = FontWeight.Bold)
                                }
                                OutlinedIconButton(
                                    onClick = {
                                        if (!store.addToCart(product.id)) {
                                            onNotifyWithAction("Only ${quantityLabel(product.stock)} ${product.unit} in stock.", "OK", {})
                                        }
                                    },
                                    enabled = allowUntrackedStock || line.quantity < product.stock
                                ) {
                                    Icon(
                                        Icons.Rounded.Add,
                                        contentDescription = "Increase quantity",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (product.isLoose || product.unit in listOf("kg", "g", "L", "ml")) {
                                val semantic = LocalRetailSemanticColors.current
                                val addPresets = when (product.unit) {
                                    "kg" -> listOf("+250g" to 0.25, "+500g" to 0.5, "+1kg" to 1.0, "+2kg" to 2.0)
                                    "L" -> listOf("+250ml" to 0.25, "+500ml" to 0.5, "+1L" to 1.0, "+2L" to 2.0)
                                    else -> listOf(
                                        "+100${product.unit}" to 100.0,
                                        "+250${product.unit}" to 250.0,
                                        "+500${product.unit}" to 500.0
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    addPresets.forEach { (label, delta) ->
                                        Surface(
                                            onClick = {
                                                val nextQty = RetailUnits.addLooseQuantity(line.quantity, delta)
                                                store.setCartQuantity(product.id, nextQty)
                                            },
                                            modifier = Modifier.heightIn(min = 48.dp),
                                            shape = CircleShape,
                                            color = semantic.marigoldContainer,
                                            border = BorderStroke(1.dp, semantic.marigold)
                                        ) {
                                            Box(
                                                modifier = Modifier.padding(horizontal = 10.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = semantic.onMarigoldContainer,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                )
                                            }
                                        }
                                    }
                                    Surface(
                                        onClick = {
                                            initialLoosePickerProduct = product
                                            showLooseSheet = true
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .semantics { contentDescription = "Enter custom rupee amount" },
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                "₹",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        SurfaceCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { showDiscount = !showDiscount },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Bill discount", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    if (store.billDiscountPaise > 0L) "−${moneyPaise(store.billDiscountPaise)}" else "Add",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (showDiscount) {
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = discountInput,
                                    onValueChange = { raw ->
                                        discountInput = raw
                                        if (raw.isBlank()) {
                                            store.setBillDiscountPaise(0L)
                                            discountError = null
                                        } else {
                                            val parsed = RetailMoney.parseRupeesToPaise(raw)
                                            when {
                                                parsed == null || parsed < 0L -> {
                                                    discountError = "Enter a valid discount amount."
                                                }
                                                !store.setBillDiscountPaise(parsed) -> {
                                                    discountError = "Discount cannot exceed bill subtotal."
                                                }
                                                else -> {
                                                    discountError = null
                                                }
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    isError = discountError != null,
                                    label = { Text("Discount amount (₹)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                                )
                                if (discountError != null) {
                                    Text(
                                        discountError.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }

                // Show quick-add shop catalog items when cart is empty or search is open
                if (store.cart.isEmpty() || showSearch) {
                    val catalogItems = store.filteredProducts(billSearchQuery)
                    item {
                        SectionTitle(
                            if (showSearch) "Matching shop items" else "Quick add from shop",
                            "${catalogItems.size}"
                        )
                    }
                    items(catalogItems.take(if (showSearch) 25 else 8), key = { "add_${it.id}" }) { product ->
                        val allowUntrackedStock = product.pendingSetup || product.isLoose || product.unit in RetailUnits.looseUnits
                        val currentQty = store.cart.firstOrNull { it.productId == product.id }?.quantity ?: 0.0
                        val canAdd = allowUntrackedStock || currentQty < product.stock
                        SurfaceCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(product.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${moneyPaise(product.sellingPricePaise)} / ${product.unit} · ${quantityLabel(product.stock)} left",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(
                                    onClick = {
                                        if (!store.addToCart(product.id)) {
                                            onNotifyWithAction("Only ${quantityLabel(product.stock)} ${product.unit} in stock.", "OK", {})
                                        }
                                    },
                                    enabled = canAdd,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("sell-add-${product.id}"),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                ) {
                                    Text("Add")
                                }
                            }
                        }
                    }

                    if (filteredGlobalSearchMatches.isNotEmpty()) {
                        item { SectionTitle("Global Catalog", "${filteredGlobalSearchMatches.size} matches") }
                        items(filteredGlobalSearchMatches, key = { "bill_gc_${it.id}" }) { entry ->
                            val pricePaise = entry.sellingPricePaise ?: entry.mrpPaise ?: 0L
                            val entryUnit = entry.billingUnit.ifBlank { if (entry.itemType == "LOOSE") "kg" else "pc" }
                            SurfaceCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.productName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            listOf(
                                                entry.brand.ifBlank { entry.category },
                                                entry.packSize,
                                                if (pricePaise > 0L) moneyPaise(pricePaise) else "Set rate",
                                            ).filter { it.isNotBlank() }.joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    OutlinedButton(onClick = {
                                        if (pricePaise <= 0L) {
                                            pendingRateEntry = entry
                                        } else {
                                            val saved = store.saveProduct(
                                                id = null,
                                                name = entry.productName,
                                                brand = entry.brand,
                                                variant = entry.packSize,
                                                barcode = entry.barcode,
                                                sku = "",
                                                mrpPaise = entry.mrpPaise,
                                                unit = entryUnit,
                                                sellingPricePaise = pricePaise,
                                                unitCostPaise = entry.estimatedPurchaseCostPaise ?: (pricePaise * 85L / 100L),
                                                stock = 0.0,
                                                lowStockAt = 5.0,
                                                image = "",
                                                category = entry.category.takeIf { it.isNotBlank() },
                                            )
                                            saved?.let { store.addToCart(it.id) }
                                        }
                                    }) {
                                        Text(if (pricePaise <= 0L) "Set rate" else "Add")
                                    }
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(6.dp)) }
            }

            // Elevated Tactile Docked Register Bar
            val semanticDock = LocalRetailSemanticColors.current
            val stackDockLabels = configuration.screenWidthDp < 380 || configuration.fontScale > 1.1f
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                "Total",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (store.billDiscountPaise > 0L) {
                                Text(
                                    "Discount −${moneyPaise(store.billDiscountPaise)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Text(
                            moneyPaise(total),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (dailyBillLimit != null && todayBillCount >= 10) {
                        val remaining = (dailyBillLimit - todayBillCount).coerceAtLeast(0)
                        Surface(
                            shape = CircleShape,
                            color = if (remaining == 0) MaterialTheme.colorScheme.errorContainer else semanticDock.udhaarContainer,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable { onOpenPlans() },
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (remaining == 0) "Daily limit reached ($dailyBillLimit/$dailyBillLimit) · View Pro Plans" else "$remaining free bills left today",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (remaining == 0) MaterialTheme.colorScheme.onErrorContainer else semanticDock.onUdhaarContainer,
                                )
                            }
                        }
                    }
                    if (checkoutError != null) {
                        Text(
                            checkoutError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (!checkDailyBillLimit()) return@Button
                                val sale = store.completeDemoSale("Cash", null)
                                if (sale != null) {
                                    checkoutError = null
                                    onReceipt(sale.id)
                                } else {
                                    checkoutError = "Could not complete sale. Check stock for packaged items and try again."
                                }
                            },
                            enabled = total > 0L,
                            modifier = Modifier.weight(1f).heightIn(min = RetailSpacing.fieldHeight),
                            shape = RoundedCornerShape(RetailRadii.field),
                            contentPadding = PaddingValues(horizontal = if (stackDockLabels) 2.dp else 4.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp, pressedElevation = 0.dp)
                        ) {
                            if (stackDockLabels) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text("Cash", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            } else {
                                Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Cash", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        OutlinedButton(
                            onClick = { if (checkDailyBillLimit()) showUpiSheet = true },
                            enabled = total > 0L,
                            modifier = Modifier.weight(1f).heightIn(min = RetailSpacing.fieldHeight),
                            shape = RoundedCornerShape(RetailRadii.field),
                            contentPadding = PaddingValues(horizontal = if (stackDockLabels) 2.dp else 4.dp, vertical = 8.dp),
                            border = BorderStroke(1.dp, if (total > 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            if (stackDockLabels) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text("UPI", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            } else {
                                Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("UPI", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        OutlinedButton(
                            onClick = { if (checkDailyBillLimit()) showUdhaarSheet = true },
                            enabled = total > 0L,
                            modifier = Modifier.weight(1f).heightIn(min = RetailSpacing.fieldHeight),
                            shape = RoundedCornerShape(RetailRadii.field),
                            contentPadding = PaddingValues(horizontal = if (stackDockLabels) 2.dp else 4.dp, vertical = 8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (total > 0L) semanticDock.udhaarContainer else Color.Transparent,
                                contentColor = if (total > 0L) semanticDock.udhaar else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            ),
                            border = BorderStroke(1.dp, if (total > 0L) semanticDock.udhaar.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            if (stackDockLabels) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text("Udhaar", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            } else {
                                Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Udhaar", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }

    // Quantity Editor Dialog (with 0.25, 0.5, 1, 2 chips for kg/L)
    val editingProduct = quantityEditorProductId?.let { store.product(it) }
    if (editingProduct != null) {
        AlertDialog(
            onDismissRequest = {
                quantityEditorProductId = null
                quantityDialogError = null
            },
            title = { Text("Change quantity") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(editingProduct.name, fontWeight = FontWeight.SemiBold)
                    if (editingProduct.unit == "kg" || editingProduct.unit == "L") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("0.25", "0.5", "1", "2").forEach { preset ->
                                OutlinedButton(
                                    onClick = { quantityEditorValue = preset },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                                ) {
                                    Text("$preset${editingProduct.unit}", maxLines = 1)
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = quantityEditorValue,
                        onValueChange = { quantityEditorValue = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Quantity (${editingProduct.unit})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    if (quantityDialogError != null) {
                        Text(quantityDialogError.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val parsed = quantityEditorValue.toDoubleOrNull()
                    if (parsed == null || !parsed.isFinite() || parsed <= 0.0 || !store.setCartQuantity(editingProduct.id, parsed)) {
                        quantityDialogError = "Enter a valid quantity for ${editingProduct.unit}."
                    } else {
                        quantityEditorProductId = null
                        quantityDialogError = null
                    }
                }) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = {
                    quantityEditorProductId = null
                    quantityDialogError = null
                }) { Text("Cancel") }
            }
        )
    }

    // Quick-Rate Dialog for unpriced / loose Global Catalog items in Make Bill
    val rateEntry = pendingRateEntry
    if (rateEntry != null) {
        val entryUnit = rateEntry.billingUnit.ifBlank { if (rateEntry.itemType == "LOOSE") "kg" else "pc" }
        var rateInput by remember(rateEntry.id) { mutableStateOf("") }
        var rateError by remember(rateEntry.id) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { pendingRateEntry = null },
            title = { Text("Set selling rate") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${rateEntry.productName} (${entryUnit})",
                        fontWeight = FontWeight.SemiBold,
                    )
                    OutlinedTextField(
                        value = rateInput,
                        onValueChange = { rateInput = it; rateError = null },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Selling rate (₹ / $entryUnit)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    if (rateError != null) {
                        Text(
                            rateError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val paise = RetailMoney.parseRupeesToPaise(rateInput)
                    if (paise == null || paise <= 0L) {
                        rateError = "Enter a valid rate greater than ₹0."
                    } else {
                        val saved = store.saveProduct(
                            id = null,
                            name = rateEntry.productName,
                            brand = rateEntry.brand,
                            variant = rateEntry.packSize,
                            barcode = rateEntry.barcode,
                            sku = "",
                            mrpPaise = rateEntry.mrpPaise,
                            unit = entryUnit,
                            sellingPricePaise = paise,
                            unitCostPaise = rateEntry.estimatedPurchaseCostPaise ?: 0L,
                            stock = 0.0,
                            lowStockAt = if (entryUnit in listOf("kg", "g", "L", "ml")) 2.0 else 5.0,
                            image = "",
                            category = rateEntry.category.takeIf { it.isNotBlank() },
                        )
                        if (saved != null) {
                            store.addToCart(saved.id)
                            pendingRateEntry = null
                        } else {
                            rateError = "Could not add this item."
                        }
                    }
                }) { Text("Save & Add") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRateEntry = null }) { Text("Cancel") }
            },
        )
    }

    // Loose Items Picker Modal (2-Mode: Weight/Volume & By Amount ₹)
    if (billUpgradePrompt != null) {
        ProUpgradeDialog(
            prompt = billUpgradePrompt!!,
            onDismiss = { billUpgradePrompt = null },
            onViewPlans = onOpenPlans,
        )
    }
    if (showLooseSheet) {
        val closeLooseSheet = {
            showLooseSheet = false
            initialLoosePickerProduct = null
        }
        var selectedLooseProduct by remember(initialLoosePickerProduct?.id) {
            mutableStateOf(initialLoosePickerProduct)
        }
        var looseMode by remember { mutableStateOf(0) } // 0 = Weight/Volume, 1 = Amount (₹)
        var customQtyInput by remember(selectedLooseProduct?.id) { mutableStateOf("") }
        var customAmountInput by remember(selectedLooseProduct?.id) { mutableStateOf("") }
        var loosePickerError by remember(selectedLooseProduct?.id, looseMode) { mutableStateOf<String?>(null) }

        ModalBottomSheet(
            onDismissRequest = closeLooseSheet,
        ) {
            val looseItems = store.products.filter { !it.archived && (it.isLoose || it.unit in listOf("kg", "g", "L", "ml")) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = RetailSpacing.screenHorizontal)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        selectedLooseProduct?.name ?: "Add Loose Item",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (selectedLooseProduct != null) {
                        TextButton(onClick = { selectedLooseProduct = null }) {
                            Text("All items")
                        }
                    } else {
                        TextButton(onClick = { closeLooseSheet(); onStockLoose() }) {
                            Text("+ New Loose Item")
                        }
                    }
                }
                val activeLoose = selectedLooseProduct
                if (activeLoose != null) {
                    Text(
                        "${moneyPaise(activeLoose.sellingPricePaise)} / ${activeLoose.unit}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SegmentedPillBar(
                        labels = listOf("By Weight", "By Amount (₹)"),
                        selectedIndex = looseMode,
                        onSelect = { looseMode = it },
                    )
                    if (looseMode == 0) {
                        val presets = when (activeLoose.unit) {
                            "kg" -> listOf("100g" to 0.1, "250g" to 0.25, "500g" to 0.5, "1kg" to 1.0, "2kg" to 2.0)
                            "L" -> listOf("250ml" to 0.25, "500ml" to 0.5, "1L" to 1.0, "2L" to 2.0)
                            else -> listOf("100${activeLoose.unit}" to 100.0, "250${activeLoose.unit}" to 250.0, "500${activeLoose.unit}" to 500.0)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            presets.forEach { (label, qty) ->
                                AssistChip(
                                    onClick = {
                                        if (store.setCartQuantity(activeLoose.id, qty)) {
                                            closeLooseSheet()
                                        } else {
                                            loosePickerError = "Could not set quantity for ${activeLoose.name}."
                                        }
                                    },
                                    label = { Text(label, maxLines = 1, softWrap = false) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = customQtyInput,
                            onValueChange = { customQtyInput = it; loosePickerError = null },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Custom quantity (${activeLoose.unit})") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                        if (loosePickerError != null) {
                            Text(loosePickerError.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        PrimaryAction("Add to bill", Modifier.fillMaxWidth()) {
                            val parsed = customQtyInput.toDoubleOrNull()
                            if (parsed == null || !parsed.isFinite() || parsed <= 0.0) {
                                loosePickerError = "Enter a valid quantity greater than 0."
                            } else if (store.setCartQuantity(activeLoose.id, parsed)) {
                                closeLooseSheet()
                            } else {
                                loosePickerError = "Could not set quantity for ${activeLoose.name}."
                            }
                        }
                    } else {
                        val amountChips = listOf(10L, 20L, 50L, 100L)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            amountChips.forEach { rupees ->
                                FilterChip(
                                    selected = customAmountInput == rupees.toString(),
                                    onClick = {
                                        customAmountInput = rupees.toString()
                                        loosePickerError = null
                                    },
                                    label = { Text("₹$rupees", maxLines = 1, softWrap = false) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = customAmountInput,
                            onValueChange = { customAmountInput = it; loosePickerError = null },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Amount (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                        val previewPaise = RetailMoney.parseRupeesToPaise(customAmountInput)
                        val previewQty = if (previewPaise != null && previewPaise > 0L) {
                            RetailMoney.quantityFromAmountPaise(previewPaise, activeLoose.sellingPricePaise)
                        } else null
                        if (previewQty != null && previewPaise != null) {
                            InfoBanner("${moneyPaise(previewPaise)} → ${quantityLabel(previewQty)} ${activeLoose.unit}")
                        }
                        if (loosePickerError != null) {
                            Text(loosePickerError.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        PrimaryAction("Add to bill", Modifier.fillMaxWidth()) {
                            val paise = RetailMoney.parseRupeesToPaise(customAmountInput)
                            val qty = paise?.let { RetailMoney.quantityFromAmountPaise(it, activeLoose.sellingPricePaise) }
                            if (qty == null) {
                                loosePickerError = "Enter a valid amount greater than ₹0."
                            } else if (store.setCartQuantity(activeLoose.id, qty)) {
                                closeLooseSheet()
                            } else {
                                loosePickerError = "Could not set quantity for ${activeLoose.name}."
                            }
                        }
                    }
                } else if (looseItems.isEmpty()) {
                    EmptyPanel("No loose items yet", "Add loose rice, atta, oil, or sugar to bill by weight or ₹ amount.", "Stock Loose Items") {
                        closeLooseSheet()
                        onStockLoose()
                    }
                } else {
                    looseItems.forEach { product ->
                        SurfaceCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedLooseProduct = product
                                        looseMode = 0
                                    },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(product.name, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${moneyPaise(product.sellingPricePaise)} / ${product.unit}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                val quickPresets = when (product.unit) {
                                    "kg" -> listOf("250g" to 0.25, "500g" to 0.5, "1kg" to 1.0)
                                    "L" -> listOf("250ml" to 0.25, "500ml" to 0.5, "1L" to 1.0)
                                    else -> listOf(
                                        "100${product.unit}" to 100.0,
                                        "250${product.unit}" to 250.0,
                                        "500${product.unit}" to 500.0
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    quickPresets.forEach { (label, qty) ->
                                        AssistChip(
                                            onClick = {
                                                if (store.setCartQuantity(product.id, qty)) {
                                                    closeLooseSheet()
                                                } else {
                                                    onNotifyWithAction("Could not set quantity for ${product.name}.", "OK", {})
                                                }
                                            },
                                            label = { Text(label, maxLines = 1, softWrap = false) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // UPI QR Settlement Sheet
    if (showUpiSheet) {
        ModalBottomSheet(onDismissRequest = { showUpiSheet = false }) {
            val savedVpa = store.shopUpiVpa.trim()
            val hasValidSavedVpa = UpiPaymentHelper.isValidVpa(savedVpa)
            var upiInput by remember(store.shopUpiVpa) { mutableStateOf(savedVpa) }
            var editingUpi by remember(store.shopUpiVpa) { mutableStateOf(!hasValidSavedVpa) }
            var upiError by remember { mutableStateOf<String?>(null) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = RetailSpacing.screenHorizontal)
                    .padding(bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("UPI Payment · ${moneyPaise(total)}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (!editingUpi && hasValidSavedVpa) {
                    val upiUri = UpiPaymentHelper.buildUpiPayUri(
                        vpa = savedVpa,
                        payeeName = store.shopName,
                        amountPaise = total
                    )
                    UpiQrCodeView(upiUri = upiUri)
                    Text(
                        "Scan with GPay / PhonePe / Paytm",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = {
                        upiInput = savedVpa
                        editingUpi = true
                        upiError = null
                    }) {
                        Text("Edit UPI ID")
                    }
                } else {
                    FormField(
                        "Shop UPI ID (VPA)",
                        upiInput,
                        {
                            upiInput = it
                            upiError = null
                        },
                        "e.g. sharmakirana@okaxis"
                    )
                    SecondaryAction("Save UPI ID & Show QR", Modifier.fillMaxWidth()) {
                        val clean = upiInput.trim()
                        if (UpiPaymentHelper.isValidVpa(clean)) {
                            store.shopUpiVpa = clean
                            upiInput = clean
                            editingUpi = false
                            upiError = null
                        } else {
                            upiError = "Enter a valid UPI ID (example: shopname@okaxis)."
                        }
                    }
                }
                if (upiError != null) {
                    Text(upiError.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                PrimaryAction("Mark Paid", Modifier.fillMaxWidth()) {
                    val sale = store.completeDemoSale("UPI", null)
                    if (sale != null) {
                        showUpiSheet = false
                        onReceipt(sale.id)
                    } else {
                        upiError = "Could not complete sale. Check stock for packaged items and try again."
                    }
                }
            }
        }
    }

    // Udhaar Customer Picker / Quick-Create Sheet
    if (showUdhaarSheet) {
        ModalBottomSheet(onDismissRequest = { showUdhaarSheet = false }) {
            var customerSearch by remember { mutableStateOf("") }
            var newName by remember { mutableStateOf("") }
            var newPhone by remember { mutableStateOf("") }
            var udhaarError by remember { mutableStateOf<String?>(null) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = RetailSpacing.screenHorizontal)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Udhaar · ${moneyPaise(total)}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                SearchField(customerSearch, { customerSearch = it }, "Search customer by name or phone")
                val matchingCustomers = store.customers.filter {
                    val q = customerSearch.trim()
                    q.isBlank() || it.name.contains(q, true) || it.phone.contains(q)
                }
                matchingCustomers.take(5).forEach { customer ->
                    SurfaceCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val sale = store.completeDemoSale("Udhaar", customer.id)
                                    if (sale != null) {
                                        udhaarError = null
                                        showUdhaarSheet = false
                                        onReceipt(sale.id)
                                    } else {
                                        udhaarError = "Could not complete sale. Check stock for packaged items and try again."
                                    }
                                },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(customer.name, fontWeight = FontWeight.SemiBold)
                                Text(customer.phone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("Bal: ${moneyPaise(customer.balancePaise)}", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                SectionTitle("Or add new customer")
                FormField("Customer name", newName, { newName = it; udhaarError = null }, "e.g. Ramesh Verma")
                FormField("Phone number", newPhone, { newPhone = it; udhaarError = null }, "10-digit mobile", numeric = true)
                if (udhaarError != null) Text(udhaarError.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                PrimaryAction("Save Customer & Complete Udhaar", Modifier.fillMaxWidth()) {
                    val saved = store.saveCustomer(newName, newPhone)
                    if (saved == null) {
                        udhaarError = "Enter a valid customer name and phone number."
                    } else {
                        val sale = store.completeDemoSale("Udhaar", saved.id)
                        if (sale != null) {
                            udhaarError = null
                            showUdhaarSheet = false
                            onReceipt(sale.id)
                        } else {
                            udhaarError = "Could not complete sale. Check stock for packaged items and try again."
                        }
                    }
                }
            }
        }
    }
    if (showBillVoiceSheet) {
        VoiceInputSheet(
            mode = VoiceSheetMode.BILL,
            store = store,
            onDismiss = { showBillVoiceSheet = false },
            onSearchQuery = { q ->
                billSearchQuery = q
                showSearch = true
            },
            onAddItemsToBill = { items ->
                val prevCart = store.cart.associate { it.productId to it.quantity }
                var addedCount = 0
                items.forEach { (productId, qty) ->
                    val existingQty = store.cart.firstOrNull { it.productId == productId }?.quantity ?: 0.0
                    val ok = if (existingQty > 0.0) {
                        store.setCartQuantity(productId, RetailUnits.addLooseQuantity(existingQty, qty))
                    } else {
                        if (qty == 1.0) store.addToCart(productId)
                        else store.setCartQuantity(productId, qty)
                    }
                    if (ok) addedCount += 1
                }
                if (addedCount > 0) {
                    onNotifyWithAction("Added $addedCount ${if (addedCount == 1) "item" else "items"} by voice", "Undo") {
                        items.forEach { (productId, _) ->
                            val prev = prevCart[productId]
                            if (prev == null) store.removeFromCart(productId)
                            else store.setCartQuantity(productId, prev)
                        }
                    }
                }
            },
            onApplyCartAdjust = { actions ->
                val catalog = store.cart.mapNotNull { line ->
                    val p = store.product(line.productId) ?: return@mapNotNull null
                    com.retailpos.app.voice.VoiceSkuCandidate(
                        id = p.id,
                        name = p.name,
                        sellingPricePaise = p.sellingPricePaise,
                        unit = p.unit
                    )
                }
                var adjusted = 0
                actions.forEach { act ->
                    val hit = com.retailpos.app.voice.VoiceSkuMatcher.match(act.query, catalog).best?.candidate
                        ?: return@forEach
                    val curQty = store.cart.firstOrNull { it.productId == hit.id }?.quantity ?: return@forEach
                    val delta = act.quantity ?: 1.0
                    when (act.type) {
                        com.retailpos.app.voice.CartAdjustType.REMOVE -> {
                            store.removeFromCart(hit.id)
                            adjusted += 1
                        }
                        com.retailpos.app.voice.CartAdjustType.DECREMENT -> {
                            val next = RetailUnits.addLooseQuantity(curQty, -delta)
                            if (next <= 0.0) store.removeFromCart(hit.id)
                            else store.setCartQuantity(hit.id, next)
                            adjusted += 1
                        }
                        com.retailpos.app.voice.CartAdjustType.INCREMENT -> {
                            if (store.setCartQuantity(hit.id, RetailUnits.addLooseQuantity(curQty, delta))) {
                                adjusted += 1
                            }
                        }
                    }
                }
                if (adjusted > 0) onNotify("Updated $adjusted cart ${if (adjusted == 1) "item" else "items"}")
            },
            onNotify = onNotify
        )
    }
}

@Composable
fun MySalesTab(
    store: RetailStoreContract,
    onSettings: () -> Unit,
    onReceipt: (String) -> Unit,
    onExpense: () -> Unit,
    onReturn: () -> Unit,
    onCustomer: (String) -> Unit,
    onAddCustomer: () -> Unit,
    onPaid: (String) -> Unit,
    onNotify: (String) -> Unit = {},
    onOpenPlans: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var segment by rememberSaveable { mutableStateOf(SalesSegment.Sales) }
    var reportRange by rememberSaveable { mutableStateOf("Today") }
    var showBills by rememberSaveable { mutableStateOf(true) }
    var udhaarFilter by rememberSaveable { mutableStateOf("All") }
    var customerSearchQuery by rememberSaveable { mutableStateOf("") }
    var showUdhaarVoiceSheet by remember { mutableStateOf(false) }
    var reminderCustomer by remember { mutableStateOf<DemoCustomer?>(null) }
    var confirmMarkPaidBill by remember { mutableStateOf<DemoBill?>(null) }
    var pendingCsvKind by rememberSaveable { mutableStateOf<ReportCsvKind?>(null) }
    val saveCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val kind = pendingCsvKind ?: return@rememberLauncherForActivityResult
        pendingCsvKind = null
        if (uri != null) {
            val payload = when (kind) {
                ReportCsvKind.SALES -> ReportCsvExporter.salesRegisterCsv(store.billsForPeriod(reportRange), store::customer)
                ReportCsvKind.STOCK -> ReportCsvExporter.stockValuationCsv(store.products)
                ReportCsvKind.UDHAAR -> ReportCsvExporter.udhaarLedgerCsv(store.customers)
            }
            scope.launch(Dispatchers.IO) {
                val saved = runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                    }
                }.isSuccess
                withContext(Dispatchers.Main) {
                    onNotify(if (saved) "CSV exported." else "Unable to write CSV file.")
                }
            }
        }
    }

    val periodBills = store.billsForPeriod(reportRange)
    val periodExpenses = store.expensesForPeriod(reportRange)
    val periodSales = store.netSalesPaise(periodBills)
    val periodProfit = store.grossProfitPaise(periodBills)
    val costCoverage = store.knownCostCoveragePercent(periodBills)
    val periodExpenseTotal = periodExpenses.sumOf { it.amountPaise }
    val periodNetProfit = periodProfit - periodExpenseTotal
    val periodCollections = store.collectionsReceivedPaise(reportRange)
    val cloudCoordinator = remember(store.isPrototypePreview, context) {
        if (store.isPrototypePreview) null
        else com.retailpos.app.cloud.CloudSyncCoordinator.getInstance(context)
    }
    val cloudState = cloudCoordinator?.state?.collectAsState()?.value
    val subscriptionEval = remember(cloudState?.subscription, cloudState?.localTrialStartedAtEpochMs, store.isPrototypePreview) {
        if (store.isPrototypePreview) null
        else cloudState?.entitlement(System.currentTimeMillis())
    }
    val canExportCsv = subscriptionEval?.canExportCsv ?: true
    val canViewProfitAnalytics = subscriptionEval?.canViewProfitAnalytics ?: true
    var salesUpgradePrompt by remember { mutableStateOf<ProLockPrompt?>(null) }
    val customerAgings by remember(store, segment) {
        derivedStateOf {
            if (segment == SalesSegment.Udhaar) {
                store.customers.associate { it.id to store.customerAging(it.id) }
            } else {
                emptyMap()
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = RetailSpacing.screenHorizontal)
            .imePadding()
            .testTag("reports-scroll"),
        verticalArrangement = Arrangement.spacedBy(RetailSpacing.cardGap)
    ) {
        item {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    KiranaTapBrandBadge(size = 34.dp)
                    Text("My Sales", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = onSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                }
            }
        }

        item {
            SegmentedPillBar(
                labels = SalesSegment.entries.map { it.label },
                selectedIndex = SalesSegment.entries.indexOf(segment),
                onSelect = { idx -> segment = SalesSegment.entries[idx] }
            )
        }

        subscriptionEval?.bannerText?.let { bannerText ->
            item {
                SubscriptionStatusBanner(
                    text = bannerText,
                    isUrgent = subscriptionEval.state == com.retailpos.app.domain.EntitlementState.SoftExpired,
                    ctaLabel = if (subscriptionEval.state == com.retailpos.app.domain.EntitlementState.Trial) "Upgrade" else "Renew",
                    onAction = onOpenPlans,
                )
            }
        }

        when (segment) {
            SalesSegment.Sales -> {
                item {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Today", "Week", "All time").forEach { range ->
                            FilterChip(
                                selected = reportRange == range,
                                onClick = { reportRange = range },
                                label = { Text(range, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }

                item {
                    val pendingUdhaar = store.totalReceivablePaise()
                    val semanticHero = LocalRetailSemanticColors.current
                    val udhaarPillBg = if (pendingUdhaar > 0L) {
                        semanticHero.udhaarContainer
                    } else {
                        semanticHero.onHeroContainer.copy(alpha = 0.16f)
                    }
                    val udhaarPillFg = if (pendingUdhaar > 0L) {
                        semanticHero.onUdhaarContainer
                    } else {
                        semanticHero.onHeroContainer
                    }
                    HeroCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    "$reportRange Sales",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = semanticHero.onHeroContainer.copy(alpha = 0.80f)
                                )
                                Text(
                                    moneyPaise(periodSales),
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = semanticHero.onHeroContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "Collected ${moneyPaise(periodCollections)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semanticHero.onHeroContainer.copy(alpha = 0.78f)
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = semanticHero.onHeroContainer.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    "${periodBills.size} ${if (periodBills.size == 1) "bill" else "bills"}",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = semanticHero.onHeroContainer
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(semanticHero.onHeroContainer.copy(alpha = 0.22f))
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (canViewProfitAnalytics) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "Net Profit",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semanticHero.onHeroContainer.copy(alpha = 0.76f)
                                    )
                                    Text(
                                        moneyPaise(periodNetProfit),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = semanticHero.onHeroContainer
                                    )
                                    val profitBreakdown = buildList {
                                        add("Gross ${moneyPaise(periodProfit)}")
                                        if (periodExpenseTotal > 0L) add("− Expenses ${moneyPaise(periodExpenseTotal)}")
                                        add("$costCoverage% cost known")
                                    }.joinToString(" · ")
                                    Text(
                                        profitBreakdown,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semanticHero.onHeroContainer.copy(alpha = 0.70f)
                                    )
                                }
                            } else {
                                Column(
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clickable {
                                            salesUpgradePrompt = ProLockPrompt(
                                                title = "Profit analytics paused",
                                                message = "Profit & expense analytics require an active Solo Pro or Family Pro pass. Your bills and Khata remain unlocked forever.",
                                            )
                                        },
                                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Rounded.Lock,
                                            contentDescription = null,
                                            tint = semanticHero.onHeroContainer.copy(alpha = 0.85f),
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            "Net Profit",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = semanticHero.onHeroContainer.copy(alpha = 0.76f),
                                        )
                                    }
                                    Text(
                                        "Tap to unlock",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = semanticHero.onHeroContainer,
                                    )
                                }
                            }
                            Surface(
                                onClick = { segment = SalesSegment.Udhaar },
                                shape = RoundedCornerShape(12.dp),
                                color = udhaarPillBg
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Text(
                                        "Pending Udhaar",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = udhaarPillFg.copy(alpha = 0.85f)
                                    )
                                    Text(
                                        moneyPaise(pendingUdhaar),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = udhaarPillFg
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    var showExportMenu by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onExpense,
                            modifier = Modifier.weight(1f).heightIn(min = RetailSpacing.actionHeight),
                            shape = RoundedCornerShape(RetailRadii.field),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Expense", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onReturn,
                            modifier = Modifier.weight(0.85f).heightIn(min = RetailSpacing.actionHeight),
                            shape = RoundedCornerShape(RetailRadii.field),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Text("Return", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Box {
                            OutlinedButton(
                                onClick = { showExportMenu = true },
                                modifier = Modifier.heightIn(min = RetailSpacing.actionHeight),
                                shape = RoundedCornerShape(RetailRadii.field),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Export", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                            }
                            DropdownMenu(
                                expanded = showExportMenu,
                                onDismissRequest = { showExportMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Sales CSV") },
                                    onClick = {
                                        showExportMenu = false
                                        if (!canExportCsv) {
                                            salesUpgradePrompt = ProLockPrompt(
                                                title = "CSV export paused",
                                                message = "Sales, Stock, and Udhaar CSV exports require an active Solo Pro or Family Pro pass. Renew anytime with a one-time UPI payment.",
                                            )
                                        } else {
                                            pendingCsvKind = ReportCsvKind.SALES
                                            saveCsvLauncher.launch(ReportCsvKind.SALES.defaultFileName)
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Stock CSV") },
                                    onClick = {
                                        showExportMenu = false
                                        if (!canExportCsv) {
                                            salesUpgradePrompt = ProLockPrompt(
                                                title = "CSV export paused",
                                                message = "Sales, Stock, and Udhaar CSV exports require an active Solo Pro or Family Pro pass. Renew anytime with a one-time UPI payment.",
                                            )
                                        } else {
                                            pendingCsvKind = ReportCsvKind.STOCK
                                            saveCsvLauncher.launch(ReportCsvKind.STOCK.defaultFileName)
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Udhaar CSV") },
                                    onClick = {
                                        showExportMenu = false
                                        if (!canExportCsv) {
                                            salesUpgradePrompt = ProLockPrompt(
                                                title = "CSV export paused",
                                                message = "Sales, Stock, and Udhaar CSV exports require an active Solo Pro or Family Pro pass. Renew anytime with a one-time UPI payment.",
                                            )
                                        } else {
                                            pendingCsvKind = ReportCsvKind.UDHAAR
                                            saveCsvLauncher.launch(ReportCsvKind.UDHAAR.defaultFileName)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                item {
                    SectionTitle(
                        title = "Bills (${periodBills.size})",
                        action = if (showBills) "Hide" else "Show",
                        onAction = { showBills = !showBills }
                    )
                }

                if (showBills) {
                    if (periodBills.isEmpty()) {
                        item { EmptyPanel("No bills yet", "Completed sales will appear here.") }
                    } else {
                        items(periodBills, key = { it.id }) { bill ->
                            val customer = bill.customerId?.let { store.customer(it) }
                            SurfaceCard {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onReceipt(bill.id) },
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("${bill.number} · ${bill.method}", fontWeight = FontWeight.SemiBold)
                                        Text(
                                            listOfNotNull(bill.timeLabel, customer?.name).joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(moneyPaise(bill.totalPaise), fontWeight = FontWeight.Bold)
                                        if (bill.method == "Udhaar" && bill.id !in store.paidCreditBillIds) {
                                            OutlinedButton(
                                                onClick = { confirmMarkPaidBill = bill },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                shape = RoundedCornerShape(RetailRadii.pill),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                            ) {
                                                Text("Mark Paid", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                            }
                                        } else {
                                            StatusTag("Settled", TagTone.Success)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            SalesSegment.Udhaar -> {
                val overdue7dCustomers = store.customers.filter {
                    it.balancePaise > 0L && (customerAgings[it.id]?.overdueDays ?: 0) >= 7
                }
                val overdue7dTotalPaise = overdue7dCustomers.sumOf { it.balancePaise }
                val dueCount = store.customers.count { it.balancePaise > 0L }
                item {
                    MetricCard(
                        label = "Total Udhaar Receivable",
                        value = moneyPaise(store.totalReceivablePaise()),
                        supporting = if (overdue7dTotalPaise > 0L) {
                            "$dueCount customers · ${moneyPaise(overdue7dTotalPaise)} overdue 7d+"
                        } else {
                            "$dueCount customers with balance"
                        },
                        modifier = Modifier.fillMaxWidth(),
                        accent = if (store.totalReceivablePaise() > 0L) LocalRetailSemanticColors.current.udhaar else MaterialTheme.colorScheme.primary
                    )
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SearchField(
                            value = customerSearchQuery,
                            onValueChange = { customerSearchQuery = it },
                            placeholder = "Search by name or phone",
                            modifier = Modifier.weight(1f),
                            trailingIcon = {
                                VoiceMicIconButton(
                                    onMicReady = { showUdhaarVoiceSheet = true },
                                    contentDescription = "Voice search or Udhaar entry",
                                    onPermissionDenied = { onNotify("Microphone permission is required for voice input") }
                                )
                            }
                        )
                        Button(
                            onClick = onAddCustomer,
                            shape = RoundedCornerShape(RetailRadii.field),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Add")
                        }
                    }
                }
                item {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("All", "Overdue 7d+", "30d+").forEach { option ->
                            FilterChip(
                                selected = udhaarFilter == option,
                                onClick = { udhaarFilter = option },
                                label = { Text(option, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }
                val matchingCustomers = store.customers
                    .filter {
                        val q = customerSearchQuery.trim()
                        val matchesQuery = q.isBlank() || it.name.contains(q, true) || it.phone.contains(q)
                        val aging = customerAgings[it.id]
                        val matchesFilter = when (udhaarFilter) {
                            "Overdue 7d+" -> it.balancePaise > 0L && (aging?.overdueDays ?: 0) >= 7
                            "30d+" -> it.balancePaise > 0L && aging?.bucket == com.retailpos.app.domain.UdhaarAgingBucket.Critical30Plus
                            else -> true
                        }
                        matchesQuery && matchesFilter
                    }
                    .sortedWith(
                        compareByDescending<DemoCustomer> { it.balancePaise > 0L }
                            .thenByDescending { customerAgings[it.id]?.overdueDays ?: 0 }
                            .thenByDescending { it.balancePaise }
                    )
                if (matchingCustomers.isEmpty()) {
                    item { EmptyPanel("No customers found", "Tap + Add to create a customer Udhaar account.") }
                } else {
                    items(matchingCustomers, key = { it.id }) { customer ->
                        val aging = customerAgings[customer.id] ?: store.customerAging(customer.id)
                        SurfaceCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onCustomer(customer.id) },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(customer.name, fontWeight = FontWeight.SemiBold)
                                    Text(customer.phone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    moneyPaise(customer.balancePaise),
                                    fontWeight = FontWeight.Bold,
                                    color = if (customer.balancePaise > 0L) LocalRetailSemanticColors.current.udhaar else MaterialTheme.colorScheme.primary
                                )
                            }
                            if (customer.balancePaise > 0L) {
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val tagTone = when (aging.bucket) {
                                        com.retailpos.app.domain.UdhaarAgingBucket.Critical30Plus -> TagTone.Danger
                                        com.retailpos.app.domain.UdhaarAgingBucket.Overdue -> TagTone.Warning
                                        else -> TagTone.Neutral
                                    }
                                    StatusTag(aging.label.ifBlank { "Payment pending" }, tagTone)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        TextButton(onClick = { reminderCustomer = customer }) { Text("WhatsApp") }
                                        TextButton(onClick = { onCustomer(customer.id) }) { Text("Settle") }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            SalesSegment.Best -> {
                val best = store.bestSellerDetails()
                if (best.isEmpty()) {
                    item { EmptyPanel("No sales yet", "Top-selling items will appear after bills are completed.") }
                } else {
                    item {
                        Text(
                            "Top items by revenue · All time",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    items(best.withIndex().toList(), key = { "best_${it.value.product.id}" }) { (index, item) ->
                        SurfaceCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    "${index + 1}",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(item.product.name, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${quantityLabel(item.quantity)} ${item.product.unit} sold · Revenue ${moneyPaise(item.revenuePaise)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        "Profit",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        moneyPaise(item.profitPaise),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(14.dp)) }
    }

    confirmMarkPaidBill?.let { billToSettle ->
        val customerName = billToSettle.customerId?.let { store.customer(it)?.name } ?: "Customer"
        AlertDialog(
            onDismissRequest = { confirmMarkPaidBill = null },
            title = { Text("Mark Udhaar bill as paid?") },
            text = {
                Text("Settle ${billToSettle.number} for $customerName (${moneyPaise(billToSettle.totalPaise)}) as paid?")
            },
            dismissButton = {
                TextButton(onClick = { confirmMarkPaidBill = null }) { Text("Cancel") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmMarkPaidBill = null
                        onPaid(billToSettle.id)
                    }
                ) {
                    Text("Mark Paid")
                }
            },
        )
    }
    if (salesUpgradePrompt != null) {
        ProUpgradeDialog(
            prompt = salesUpgradePrompt!!,
            onDismiss = { salesUpgradePrompt = null },
            onViewPlans = onOpenPlans,
        )
    }
    reminderCustomer?.let { customer ->
        val reminderText = com.retailpos.app.share.BillShareFormatter.formatUdhaarReminder(
            shopName = store.shopName,
            customer = customer,
            shopUpiVpa = store.shopUpiVpa,
            overdueDays = store.customerAging(customer.id).overdueDays,
        )
        AlertDialog(
            onDismissRequest = { reminderCustomer = null },
            title = { Text("WhatsApp reminder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(reminderText)
                    if (store.shopUpiVpa.isBlank()) {
                        Text(
                            "Tip: Add your Shop UPI ID in Settings to include a 1-tap UPI payment link.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    reminderCustomer = null
                    com.retailpos.app.share.WhatsAppShareHelper.shareText(context, reminderText, customer.phone)
                }) { Text("Open WhatsApp") }
            },
            dismissButton = {
                TextButton(onClick = { reminderCustomer = null }) { Text("Cancel") }
            }
        )
    }
    if (showUdhaarVoiceSheet) {
        VoiceInputSheet(
            mode = VoiceSheetMode.UDHAAR,
            store = store,
            onDismiss = { showUdhaarVoiceSheet = false },
            onSearchQuery = { q -> customerSearchQuery = q },
            onConfirmUdhaarCredit = { customer, amountPaise ->
                if (store.collectPayment(customer.id, amountPaise)) {
                    onNotify("Recorded ${moneyPaise(amountPaise)} received from ${customer.name}")
                } else {
                    onNotify("Could not record payment for ${customer.name}")
                }
            },
            onConfirmUdhaarDebit = { customer, amountPaise ->
                onNotify("Open ${customer.name} to add ${moneyPaise(amountPaise)} Udhaar entry")
                onCustomer(customer.id)
            },
            onNotify = onNotify
        )
    }
}
