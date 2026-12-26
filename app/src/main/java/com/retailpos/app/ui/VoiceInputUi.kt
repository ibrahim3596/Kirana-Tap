package com.retailpos.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.retailpos.app.domain.RetailUnits
import com.retailpos.app.ui.theme.LocalRetailSemanticColors
import com.retailpos.app.ui.theme.RetailRadii
import com.retailpos.app.ui.theme.RetailSpacing
import com.retailpos.app.voice.AliasTargetType
import com.retailpos.app.voice.AndroidVoiceRecognizerController
import com.retailpos.app.voice.CartAdjustAction
import com.retailpos.app.voice.CartAdjustType
import com.retailpos.app.voice.CheckType
import com.retailpos.app.voice.HinglishVoiceParser
import com.retailpos.app.voice.MatchAction
import com.retailpos.app.voice.ParsedVoiceItem
import com.retailpos.app.voice.VoiceAliasRepository
import com.retailpos.app.voice.VoiceIntent
import com.retailpos.app.voice.VoiceRecognizerState
import com.retailpos.app.voice.VoiceSkuCandidate
import com.retailpos.app.voice.VoiceSkuMatcher
import kotlin.math.roundToLong

enum class VoiceSheetMode(val title: String, val hint: String, val primaryActionLabel: String) {
    BILL(
        title = "Voice billing",
        hint = "Try: \"2 maggi aur 5 wala parle g 4 packet\"",
        primaryActionLabel = "Add to bill"
    ),
    INVENTORY(
        title = "Voice stock & search",
        hint = "Try: \"10 packet surf excel aaya\" or \"toor dal rate\"",
        primaryActionLabel = "Draft stock"
    ),
    UDHAAR(
        title = "Voice Udhaar",
        hint = "Try: \"Ramesh ko 250 udhaar\" or \"Sharma ji ne 500 jama kiye\"",
        primaryActionLabel = "Confirm"
    ),
}

private data class ResolvedVoiceLine(
    val spokenQuery: String,
    val candidate: VoiceSkuCandidate,
    val quantity: Double,
    val unit: String,
    val unitCostPaise: Long = 0L,
)

private data class AmbiguousVoiceLine(
    val spokenQuery: String,
    val quantity: Double,
    val unit: String,
    val unitCostPaise: Long = 0L,
    val options: List<VoiceSkuCandidate>,
)

private data class VoiceUdhaarProposal(
    val isCredit: Boolean,
    val customerHint: String,
    val matchedCustomer: DemoCustomer?,
    val amountPaise: Long,
)

/**
 * Compact 48dp microphone button that requests RECORD_AUDIO in context,
 * plays subtle haptic feedback, and invokes [onMicReady].
 */
@Composable
fun VoiceMicIconButton(
    onMicReady: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = "Voice input",
    onPermissionDenied: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val aliasRepo = remember(context) { VoiceAliasRepository.getInstance(context) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (aliasRepo.isHapticEnabled()) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            onMicReady()
        } else {
            onPermissionDenied?.invoke()
        }
    }

    IconButton(
        onClick = {
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPermission) {
                if (aliasRepo.isHapticEnabled()) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                onMicReady()
            } else {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        modifier = modifier.size(48.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Mic,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.primary
        )
    }
}

/**
 * Material 3 ModalBottomSheet for Hinglish / regional voice commands.
 * Safety invariant: NEVER auto-calls `completeDemoSale` or `collectPayment`
 * without an explicit merchant confirmation tap.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VoiceInputSheet(
    mode: VoiceSheetMode,
    store: RetailStoreContract,
    onDismiss: () -> Unit,
    onAddItemsToBill: (List<Pair<String, Double>>) -> Unit = {},
    onApplyCartAdjust: (List<CartAdjustAction>) -> Unit = {},
    onDraftStockIn: (List<Triple<String, Double, Long>>) -> Unit = {},
    onSearchQuery: (String) -> Unit = {},
    onConfirmUdhaarCredit: (DemoCustomer, Long) -> Unit = { _, _ -> },
    onConfirmUdhaarDebit: (DemoCustomer, Long) -> Unit = { _, _ -> },
    onNotify: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val semantic = LocalRetailSemanticColors.current
    val aliasRepo = remember(context) { VoiceAliasRepository.getInstance(context) }
    val controller = remember(context) { AndroidVoiceRecognizerController(context) }
    val recognizerState by controller.state.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedLocale by remember { mutableStateOf(aliasRepo.getPreferredLocale()) }
    var lastTranscript by remember { mutableStateOf("") }
    var priceStockCheckResult by remember { mutableStateOf<Pair<CheckType, List<VoiceSkuCandidate>>?>(null) }
    var udhaarProposal by remember { mutableStateOf<VoiceUdhaarProposal?>(null) }
    var pendingAdjustActions by remember { mutableStateOf<List<CartAdjustAction>>(emptyList()) }
    var unmatchedQueries by remember { mutableStateOf<List<String>>(emptyList()) }
    val resolvedLines = remember { mutableStateListOf<ResolvedVoiceLine>() }
    val ambiguousLines = remember { mutableStateListOf<AmbiguousVoiceLine>() }

    val catalog = remember(store.products.toList()) {
        store.products
            .filter { !it.archived }
            .map { p ->
                VoiceSkuCandidate(
                    id = p.id,
                    name = p.name,
                    sellingPricePaise = p.sellingPricePaise,
                    unit = p.unit,
                    isLoose = p.isLoose || p.unit in RetailUnits.looseUnits,
                    salesCount30d = 0
                )
            }
    }
    val biasingNames = remember(catalog) { catalog.take(100).map { it.name } }

    DisposableEffect(controller) {
        onDispose { controller.destroy() }
    }

    fun clearParsedResults() {
        resolvedLines.clear()
        ambiguousLines.clear()
        unmatchedQueries = emptyList()
        priceStockCheckResult = null
        udhaarProposal = null
        pendingAdjustActions = emptyList()
    }

    fun processTranscript(hypotheses: List<String>, scores: FloatArray) {
        clearParsedResults()
        val topUtterance = hypotheses.firstOrNull().orEmpty().trim()
        if (topUtterance.isBlank()) return
        lastTranscript = topUtterance

        val learnedAliases = aliasRepo.allAliases()
        val parsedHypotheses = hypotheses.mapIndexedNotNull { i, raw ->
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) null
            else Triple(HinglishVoiceParser.parse(trimmed), trimmed, scores.getOrNull(i) ?: 0f)
        }
        when (val intent = HinglishVoiceParser.parse(topUtterance)) {
            is VoiceIntent.PriceStockCheck -> {
                val queryPairs = parsedHypotheses.mapNotNull { (p, _, sc) ->
                    if (p is VoiceIntent.PriceStockCheck) p.query to sc else null
                }.ifEmpty { listOf(intent.query to (scores.getOrNull(0) ?: 0f)) }
                val match = VoiceSkuMatcher.matchNBest(
                    hypotheses = queryPairs.map { it.first },
                    confidenceScores = queryPairs.map { it.second }.toFloatArray(),
                    catalog = catalog,
                    learnedAliases = learnedAliases
                )
                val hits = match.candidates.take(3).map { it.candidate }
                priceStockCheckResult = intent.checkType to hits
                if (mode == VoiceSheetMode.INVENTORY) {
                    onSearchQuery(intent.query)
                }
            }
            is VoiceIntent.UdhaarCredit -> {
                val customer = findBestMatchingCustomer(store.customers, intent.customerHint)
                udhaarProposal = VoiceUdhaarProposal(
                    isCredit = true,
                    customerHint = intent.customerHint,
                    matchedCustomer = customer,
                    amountPaise = (intent.amountInr * 100.0).roundToLong()
                )
            }
            is VoiceIntent.UdhaarDebit -> {
                val customer = findBestMatchingCustomer(store.customers, intent.customerHint)
                udhaarProposal = VoiceUdhaarProposal(
                    isCredit = false,
                    customerHint = intent.customerHint,
                    matchedCustomer = customer,
                    amountPaise = (intent.amountInr * 100.0).roundToLong()
                )
            }
            is VoiceIntent.CartAdjust -> {
                pendingAdjustActions = intent.actions
            }
            is VoiceIntent.StockIn -> {
                val nBestItemLists = parsedHypotheses.mapNotNull { (p, _, sc) ->
                    if (p is VoiceIntent.StockIn && p.items.size == intent.items.size) p.items to sc else null
                }
                parseItemsIntoState(intent.items, nBestItemLists, catalog, learnedAliases, resolvedLines, ambiguousLines) {
                    unmatchedQueries = it
                }
            }
            is VoiceIntent.AddToBill -> {
                if (mode == VoiceSheetMode.UDHAAR && intent.items.size == 1) {
                    val hint = intent.items.first().query
                    onSearchQuery(hint)
                    onNotify("Searching customer: $hint")
                    onDismiss()
                    return
                }
                val nBestItemLists = parsedHypotheses.mapNotNull { (p, _, sc) ->
                    if (p is VoiceIntent.AddToBill && p.items.size == intent.items.size) p.items to sc else null
                }
                parseItemsIntoState(intent.items, nBestItemLists, catalog, learnedAliases, resolvedLines, ambiguousLines) {
                    unmatchedQueries = it
                }
            }
        }
    }

    LaunchedEffect(recognizerState) {
        val current = recognizerState
        if (current is VoiceRecognizerState.Result) {
            processTranscript(current.hypotheses, current.scores)
            controller.resetToIdle()
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            controller.cancel()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = RetailSpacing.screenHorizontal)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        mode.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        mode.hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = {
                        controller.cancel()
                        onDismiss()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close voice input")
                }
            }

            // Locale selector chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VoiceAliasRepository.SUPPORTED_LOCALES.forEach { locale ->
                    FilterChip(
                        selected = selectedLocale == locale,
                        onClick = {
                            selectedLocale = locale
                            aliasRepo.setPreferredLocale(locale)
                        },
                        label = {
                            Text(
                                localeLabel(locale),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }

            // Listening state & Tap-to-Speak / Stop button
            val isListening = recognizerState is VoiceRecognizerState.Listening
            val partialText = (recognizerState as? VoiceRecognizerState.Listening)?.partialText.orEmpty()
            val errorMsg = (recognizerState as? VoiceRecognizerState.Error)?.userFriendlyMessage

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(RetailRadii.card),
                color = if (isListening) semantic.marigoldContainer else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(
                    1.dp,
                    if (isListening) semantic.marigold else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (isListening) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = semantic.marigold
                        )
                    }
                    Text(
                        text = when {
                            isListening && partialText.isNotBlank() -> partialText
                            isListening -> "Listening in ${localeLabel(selectedLocale)}..."
                            errorMsg != null -> errorMsg
                            lastTranscript.isNotBlank() -> "\"$lastTranscript\""
                            else -> "Tap mic and speak naturally"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (errorMsg != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                    )
                    Button(
                        onClick = {
                            if (isListening) {
                                controller.stopListening()
                            } else {
                                controller.startListening(
                                    locale = selectedLocale,
                                    biasingSkuNames = biasingNames
                                )
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isListening) semantic.udhaar else MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(if (isListening) "Stop" else "Tap to Speak")
                    }
                }
            }

            // Price / Stock Check inline card
            priceStockCheckResult?.let { (checkType, hits) ->
                SurfaceCard {
                    Text(
                        if (checkType == CheckType.PRICE) "Price check" else "Stock check",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (hits.isEmpty()) {
                        Text(
                            "No matching shop item found.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        hits.forEach { sku ->
                            val product = store.product(sku.id)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    sku.name,
                                    modifier = Modifier.weight(1f),
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                StatusTag(
                                    "${moneyPaise(sku.sellingPricePaise)} · ${quantityLabel(product?.stock ?: 0.0)} ${sku.unit}",
                                    TagTone.Success
                                )
                            }
                        }
                    }
                }
            }

            // Udhaar confirmation card (safety-gated)
            udhaarProposal?.let { proposal ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(RetailRadii.card),
                    color = if (proposal.isCredit) MaterialTheme.colorScheme.primaryContainer else semantic.udhaarContainer,
                    border = BorderStroke(
                        1.dp,
                        if (proposal.isCredit) MaterialTheme.colorScheme.primary else semantic.udhaar
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusTag(
                                if (proposal.isCredit) "Got (Payment)" else "Gave (Udhaar)",
                                if (proposal.isCredit) TagTone.Success else TagTone.Danger
                            )
                            Text(
                                moneyPaise(proposal.amountPaise),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        val matched = proposal.matchedCustomer
                        if (matched != null) {
                            Text(
                                "${matched.name} · ${matched.phone}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "Current balance: ${moneyPaise(matched.balancePaise)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            PrimaryAction(
                                text = if (proposal.isCredit) "Confirm payment received" else "Confirm Udhaar entry",
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (proposal.isCredit) {
                                    onConfirmUdhaarCredit(matched, proposal.amountPaise)
                                } else {
                                    onConfirmUdhaarDebit(matched, proposal.amountPaise)
                                }
                                onDismiss()
                            }
                        } else {
                            Text(
                                "Customer \"${proposal.customerHint}\" not found. Search manually in Udhaar.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                            OutlinedButton(
                                onClick = {
                                    onSearchQuery(proposal.customerHint)
                                    onDismiss()
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("Search \"${proposal.customerHint}\"")
                            }
                        }
                    }
                }
            }

            // Cart adjust preview
            if (pendingAdjustActions.isNotEmpty()) {
                SurfaceCard {
                    Text(
                        "Confirm cart change",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    pendingAdjustActions.forEach { act ->
                        val verb = when (act.type) {
                            CartAdjustType.REMOVE -> "Remove"
                            CartAdjustType.DECREMENT -> "Decrease"
                            CartAdjustType.INCREMENT -> "Increase"
                        }
                        Text(
                            "$verb: ${act.query}${act.quantity?.let { " (${quantityLabel(it)} ${act.unit.orEmpty()})" }.orEmpty()}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    PrimaryAction("Apply changes", Modifier.fillMaxWidth()) {
                        onApplyCartAdjust(pendingAdjustActions)
                        onDismiss()
                    }
                }
            }

            // Ambiguous Top-3 disambiguation chips (tapping learns alias!)
            ambiguousLines.forEach { amb ->
                SurfaceCard {
                    Text(
                        "Which \"${amb.spokenQuery}\"?",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        amb.options.take(3).forEach { opt ->
                            AssistChip(
                                onClick = {
                                    aliasRepo.recordAlias(
                                        spokenPhrase = amb.spokenQuery,
                                        targetId = opt.id,
                                        targetType = AliasTargetType.PRODUCT
                                    )
                                    if (ambiguousLines.remove(amb)) {
                                        resolvedLines.add(
                                            ResolvedVoiceLine(
                                                spokenQuery = amb.spokenQuery,
                                                candidate = opt,
                                                quantity = amb.quantity,
                                                unit = amb.unit.ifBlank { opt.unit },
                                                unitCostPaise = amb.unitCostPaise
                                            )
                                        )
                                        onNotify("Learned \"${amb.spokenQuery}\" → ${opt.name}")
                                    }
                                },
                                label = {
                                    Text(
                                        "${opt.name} (${moneyPaise(opt.sellingPricePaise)})",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }
            }

            // Auto-matched editable items
            if (resolvedLines.isNotEmpty()) {
                Text(
                    "Matched items (${resolvedLines.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                resolvedLines.forEach { line ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(RetailRadii.field),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    line.candidate.name,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${moneyPaise(line.candidate.sellingPricePaise)} / ${line.candidate.unit}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedIconButton(
                                onClick = {
                                    val curIdx = resolvedLines.indexOfFirst { it === line }
                                    if (curIdx >= 0) {
                                        val nextQty = (line.quantity - 1.0).coerceAtLeast(0.0)
                                        if (nextQty <= 0.0) resolvedLines.removeAt(curIdx)
                                        else resolvedLines[curIdx] = line.copy(quantity = nextQty)
                                    }
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Decrease", modifier = Modifier.size(18.dp))
                            }
                            Text(
                                quantityLabel(line.quantity),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            OutlinedIconButton(
                                onClick = {
                                    val curIdx = resolvedLines.indexOfFirst { it === line }
                                    if (curIdx >= 0) {
                                        resolvedLines[curIdx] = line.copy(quantity = line.quantity + 1.0)
                                    }
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Increase", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { resolvedLines.remove(line) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                PrimaryAction(
                    text = if (mode == VoiceSheetMode.INVENTORY) "Draft Stock (${resolvedLines.size})" else "Add to Bill (${resolvedLines.size})",
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (mode == VoiceSheetMode.INVENTORY) {
                        onDraftStockIn(
                            resolvedLines.map { Triple(it.candidate.id, it.quantity, it.unitCostPaise) }
                        )
                    } else {
                        onAddItemsToBill(
                            resolvedLines.map { it.candidate.id to it.quantity }
                        )
                    }
                    onDismiss()
                }
            }

            if (unmatchedQueries.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Not found: ${unmatchedQueries.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    TextButton(
                        onClick = {
                            onSearchQuery(unmatchedQueries.first())
                            onDismiss()
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Text("Search")
                    }
                }
            }
        }
    }
}

private fun parseItemsIntoState(
    items: List<ParsedVoiceItem>,
    nBestItemLists: List<Pair<List<ParsedVoiceItem>, Float>>,
    catalog: List<VoiceSkuCandidate>,
    learnedAliases: Map<String, com.retailpos.app.voice.VoiceAliasEntry>,
    resolvedOut: MutableList<ResolvedVoiceLine>,
    ambiguousOut: MutableList<AmbiguousVoiceLine>,
    onUnmatched: (List<String>) -> Unit,
) {
    val unmatched = mutableListOf<String>()
    items.forEachIndexed { itemIdx, item ->
        val aligned = nBestItemLists.mapNotNull { (list, score) ->
            list.getOrNull(itemIdx)?.let { it.query to score }
        }.ifEmpty { listOf(item.query to 0f) }
        val result = VoiceSkuMatcher.matchNBest(
            hypotheses = aligned.map { it.first },
            confidenceScores = aligned.map { it.second }.toFloatArray(),
            catalog = catalog,
            targetMrpInr = item.targetMrpInr,
            learnedAliases = learnedAliases
        )
        val unitCostPaise = item.unitCostInr?.let { (it * 100.0).roundToLong() } ?: 0L
        when (result.action) {
            MatchAction.AUTO_ADD -> {
                val best = result.best?.candidate
                if (best != null) {
                    resolvedOut.add(
                        ResolvedVoiceLine(
                            spokenQuery = item.query,
                            candidate = best,
                            quantity = item.quantity,
                            unit = item.unit.ifBlank { best.unit },
                            unitCostPaise = unitCostPaise
                        )
                    )
                }
            }
            MatchAction.DISAMBIGUATE -> {
                val options = result.candidates.take(3).map { it.candidate }
                if (options.isNotEmpty()) {
                    ambiguousOut.add(
                        AmbiguousVoiceLine(
                            spokenQuery = item.query,
                            quantity = item.quantity,
                            unit = item.unit,
                            unitCostPaise = unitCostPaise,
                            options = options
                        )
                    )
                } else {
                    unmatched.add(item.query)
                }
            }
            MatchAction.UNMATCHED -> {
                val closeFallback = result.candidates
                    .filter { it.score >= 0.28f }
                    .take(3)
                    .map { it.candidate }
                if (closeFallback.isNotEmpty()) {
                    ambiguousOut.add(
                        AmbiguousVoiceLine(
                            spokenQuery = item.query,
                            quantity = item.quantity,
                            unit = item.unit,
                            unitCostPaise = unitCostPaise,
                            options = closeFallback
                        )
                    )
                } else {
                    unmatched.add(item.query)
                }
            }
        }
    }
    onUnmatched(unmatched)
}

private fun findBestMatchingCustomer(
    customers: List<DemoCustomer>,
    hint: String,
): DemoCustomer? {
    val clean = hint.trim().lowercase()
    if (clean.isEmpty()) return null
    return customers.firstOrNull { it.name.lowercase() == clean }
        ?: customers.firstOrNull { it.name.lowercase().contains(clean) }
        ?: customers.firstOrNull { clean.contains(it.name.lowercase()) }
        ?: customers.firstOrNull { c ->
            val firstToken = clean.split(Regex("\\s+")).firstOrNull().orEmpty()
            firstToken.length >= 3 && c.name.lowercase().contains(firstToken)
        }
}

private fun localeLabel(locale: String): String = when (locale) {
    "hi-IN" -> "हिन्दी"
    "en-IN" -> "English"
    "te-IN" -> "తెలుగు"
    "ta-IN" -> "தமிழ்"
    "mr-IN" -> "मराठी"
    "kn-IN" -> "ಕನ್ನಡ"
    else -> locale
}
