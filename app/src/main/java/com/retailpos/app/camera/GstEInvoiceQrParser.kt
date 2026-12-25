package com.retailpos.app.camera

import com.retailpos.app.domain.RetailUnits
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import java.util.Base64

data class GstEInvoiceQrData(
    val sellerGstin: String,
    val buyerGstin: String,
    val docNo: String,
    val docType: String,
    val docDate: String,
    val totalInvoiceValue: Double?,
    val itemCount: Int?,
    val mainHsnCode: String,
    val irn: String,
    val irnDate: String,
)

sealed class ScannedCodeRoute {
    data class GstEInvoice(val data: GstEInvoiceQrData) : ScannedCodeRoute()
    data class UpiPayment(val uri: String) : ScannedCodeRoute()
    data class WeighingScaleEan(
        val ean: String,
        val itemCode: String,
        val embeddedValue: Long,
    ) : ScannedCodeRoute()
    data class Gs1Structured(
        val gtin: String,
        val batch: String?,
        val expiryRaw: String?,
        val pricePaise: Long?,
    ) : ScannedCodeRoute()
    data class StandardBarcode(val barcode: String) : ScannedCodeRoute()
    data class Unknown(val rawValue: String) : ScannedCodeRoute()
}

/**
 * Pure Kotlin offline decoder for Indian B2B GST e-Invoice signed QR JWTs,
 * exact 15-character GSTIN Luhn Mod-36 validator, and unified smart router
 * for KiranaTap camera scans.
 */
object GstEInvoiceQrParser {
    private const val GSTIN_ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private val gstinStructureRegex = Regex("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$")
    private val gs1DigitalLinkRegex = Regex(
        pattern = """(?i)^https?://[^/\s]+/01/(\d{13,14})(?:/([^?\s]*))?(?:\?([^\s]*))?$"""
    )
    private val gs1AiParenRegex = Regex("""\((\d{2,4})\)([^(]+)""")
    private val digitsOnlyRegex = Regex("""^\d+$""")
    private val weighingScalePrefixRegex = Regex("""^2[0-9]\d{11}$""")

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /**
     * Computes the 15th check character for a 14-character Indian GSTIN prefix
     * using the official GSTN/NIC Luhn Mod-36 algorithm.
     */
    fun computeGstinCheckChar(first14: String): Char? {
        val upper = first14.trim().uppercase()
        if (upper.length != 14) return null
        var sum = 0
        for (i in 0 until 14) {
            val codePoint = GSTIN_ALPHABET.indexOf(upper[i])
            if (codePoint < 0) return null
            val factor = if (i % 2 == 0) 1 else 2
            val product = factor * codePoint
            sum += (product / 36) + (product % 36)
        }
        val checkCodePoint = (36 - (sum % 36)) % 36
        return GSTIN_ALPHABET[checkCodePoint]
    }

    /**
     * Validates a 15-character Indian GSTIN structure and Luhn Mod-36 check digit offline.
     */
    fun isValidGstin(gstin: String): Boolean {
        val normalized = gstin.trim().uppercase()
        if (normalized.length != 15) return false
        if (!gstinStructureRegex.matches(normalized)) return false
        val expectedCheck = computeGstinCheckChar(normalized.substring(0, 14)) ?: return false
        return normalized[14] == expectedCheck
    }

    /**
     * Offline decoder for 3-segment JWS JWT (`header.payload.signature`) Indian GST e-Invoice QR codes.
     * Supports both NIC IRP nested string-escaped `"data"` JSON and top-level claim JSON.
     */
    fun parseGstEInvoiceQr(rawValue: String): GstEInvoiceQrData? {
        val trimmed = rawValue.trim()
        val segments = trimmed.split('.')
        if (segments.size != 3) return null
        if (segments[0].isBlank() || segments[1].isBlank() || segments[2].isBlank()) return null

        val payloadJsonString = decodeBase64UrlToUtf8(segments[1]) ?: return null
        val rootElement = runCatching { json.parseToJsonElement(payloadJsonString) }.getOrNull()
        val rootObject = rootElement as? JsonObject ?: return null

        val dataObject: JsonObject = when (val dataField = rootObject["data"]) {
            is JsonObject -> dataField
            is JsonPrimitive -> {
                if (dataField.isString) {
                    val nested = dataField.contentOrNull ?: return null
                    (runCatching { json.parseToJsonElement(nested) }.getOrNull() as? JsonObject) ?: rootObject
                } else {
                    rootObject
                }
            }
            else -> rootObject
        }

        val sellerGstin = dataObject.firstString("SellerGstin", "sellerGstin", "seller_gstin").orEmpty()
        val buyerGstin = dataObject.firstString("BuyerGstin", "buyerGstin", "buyer_gstin").orEmpty()
        val docNo = dataObject.firstString("DocNo", "docNo", "doc_no").orEmpty()
        val docType = dataObject.firstString("DocTyp", "docType", "DocType", "doc_type").orEmpty()
        val docDate = dataObject.firstString("DocDt", "docDate", "DocDate", "doc_date").orEmpty()
        val totalInvoiceValue = dataObject.firstDouble("TotInvVal", "totalInvoiceValue", "tot_inv_val")
        val itemCount = dataObject.firstInt("ItemCnt", "itemCount", "item_cnt")
        val mainHsnCode = dataObject.firstString("MainHsnCode", "mainHsnCode", "main_hsn_code").orEmpty()
        val irn = dataObject.firstString("Irn", "irn").orEmpty()
        val irnDate = dataObject.firstString("IrnDt", "irnDate", "IrnDate", "irn_dt").orEmpty()

        // Require at least one core e-Invoice identifier so generic JWTs are not misclassified.
        if (sellerGstin.isBlank() && irn.isBlank()) return null
        if (docNo.isBlank() && totalInvoiceValue == null && irn.isBlank()) return null

        return GstEInvoiceQrData(
            sellerGstin = sellerGstin,
            buyerGstin = buyerGstin,
            docNo = docNo,
            docType = docType,
            docDate = docDate,
            totalInvoiceValue = totalInvoiceValue,
            itemCount = itemCount,
            mainHsnCode = mainHsnCode,
            irn = irn,
            irnDate = irnDate,
        )
    }

    /**
     * Unified smart router for barcodes and 2D codes decoded by ML Kit.
     */
    fun classifyScannedCode(rawValue: String, format: Int = -1): ScannedCodeRoute {
        val trimmed = rawValue.trim()
        if (trimmed.isEmpty()) return ScannedCodeRoute.Unknown(rawValue)

        // 1. 3-segment JWS JWT containing GST e-Invoice claims
        parseGstEInvoiceQr(trimmed)?.let { return ScannedCodeRoute.GstEInvoice(it) }

        // 2. UPI payment URI
        if (trimmed.startsWith("upi://pay?", ignoreCase = true)) {
            return ScannedCodeRoute.UpiPayment(trimmed)
        }

        // 3. Weighing-scale EAN-13 (prefix 20..29)
        if (weighingScalePrefixRegex.matches(trimmed) && RetailUnits.isValidRetailBarcode(trimmed)) {
            val itemCode = trimmed.substring(2, 7)
            val embeddedValue = trimmed.substring(7, 12).toLongOrNull() ?: 0L
            return ScannedCodeRoute.WeighingScaleEan(
                ean = trimmed,
                itemCode = itemCode,
                embeddedValue = embeddedValue,
            )
        }

        // 4. GS1 Digital Link or parenthesized GS1-128 AI string
        parseGs1Structured(trimmed)?.let { return it }

        // 5. Standard retail barcode (EAN-13 / EAN-8 / UPC-A / UPC-E)
        if (RetailUnits.isValidRetailBarcode(trimmed)) {
            return ScannedCodeRoute.StandardBarcode(trimmed)
        }

        // 6. Anything else (including unsupported format values)
        return ScannedCodeRoute.Unknown(trimmed)
    }

    private fun parseGs1Structured(trimmed: String): ScannedCodeRoute.Gs1Structured? {
        // Case A: GS1 Digital Link URL (https://domain/01/<gtin>/10/<batch>/17/<yyMMdd>?...)
        val urlMatch = gs1DigitalLinkRegex.matchEntire(trimmed)
        if (urlMatch != null) {
            val gtin = urlMatch.groupValues[1]
            val pathTail = urlMatch.groupValues[2]
            val queryTail = urlMatch.groupValues[3]
            val aiMap = linkedMapOf<String, String>()

            if (pathTail.isNotBlank()) {
                val parts = pathTail.split('/').filter { it.isNotBlank() }
                var idx = 0
                while (idx + 1 < parts.size) {
                    aiMap[parts[idx]] = parts[idx + 1]
                    idx += 2
                }
            }
            if (queryTail.isNotBlank()) {
                queryTail.split('&').forEach { pair ->
                    val eq = pair.indexOf('=')
                    if (eq > 0 && eq < pair.length - 1) {
                        aiMap[pair.substring(0, eq)] = pair.substring(eq + 1)
                    }
                }
            }
            val pricePaise = parseGs1PricePaise(aiMap)
            return ScannedCodeRoute.Gs1Structured(
                gtin = gtin,
                batch = aiMap["10"]?.takeIf { it.isNotBlank() },
                expiryRaw = aiMap["17"]?.takeIf { it.isNotBlank() },
                pricePaise = pricePaise,
            )
        }

        // Case B: Parenthesized GS1-128 AI format, e.g. (01)08901234567890(17)270630(10)BATCH42
        if (trimmed.contains("(01)")) {
            val aiMap = linkedMapOf<String, String>()
            gs1AiParenRegex.findAll(trimmed).forEach { match ->
                val ai = match.groupValues[1].trim()
                val value = match.groupValues[2].trim()
                if (ai.isNotEmpty() && value.isNotEmpty()) {
                    aiMap[ai] = value
                }
            }
            val gtin = aiMap["01"]?.takeIf { digitsOnlyRegex.matches(it) && it.length in 13..14 }
            if (gtin != null) {
                return ScannedCodeRoute.Gs1Structured(
                    gtin = gtin,
                    batch = aiMap["10"],
                    expiryRaw = aiMap["17"],
                    pricePaise = parseGs1PricePaise(aiMap),
                )
            }
        }
        return null
    }

    private fun parseGs1PricePaise(aiMap: Map<String, String>): Long? {
        // AI 3922 = payable amount with 2 implied decimal places (paise).
        aiMap["3922"]?.toLongOrNull()?.let { return it }
        // AI 3920 = payable amount in whole rupees.
        aiMap["3920"]?.toLongOrNull()?.let { return it * 100L }
        return null
    }

    private fun decodeBase64UrlToUtf8(segment: String): String? {
        return runCatching {
            val padded = when (segment.length % 4) {
                2 -> "$segment=="
                3 -> "$segment="
                else -> segment
            }
            String(Base64.getUrlDecoder().decode(padded), Charsets.UTF_8)
        }.getOrNull()
    }

    private fun JsonObject.firstString(vararg keys: String): String? {
        for (key in keys) {
            val primitive = this[key] as? JsonPrimitive ?: continue
            val value = primitive.contentOrNull?.trim()
            if (!value.isNullOrEmpty()) return value
        }
        return null
    }

    private fun JsonObject.firstDouble(vararg keys: String): Double? {
        for (key in keys) {
            val primitive = this[key] as? JsonPrimitive ?: continue
            primitive.doubleOrNull?.let { return it }
            primitive.contentOrNull?.trim()?.toDoubleOrNull()?.let { return it }
        }
        return null
    }

    private fun JsonObject.firstInt(vararg keys: String): Int? {
        for (key in keys) {
            val primitive = this[key] as? JsonPrimitive ?: continue
            primitive.intOrNull?.let { return it }
            primitive.contentOrNull?.trim()?.toIntOrNull()?.let { return it }
        }
        return null
    }
}
