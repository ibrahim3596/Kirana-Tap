package com.retailpos.app.share

import com.retailpos.app.domain.RetailMoney
import com.retailpos.app.ui.DemoBill
import com.retailpos.app.ui.DemoCustomer
import com.retailpos.app.ui.quantityLabel
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import kotlin.math.abs

enum class ThermalPaperWidth(val mm: Int, val charsPerLine: Int) {
    MM58(58, 32),
    MM80(80, 48),
}

object EscPosReceiptEncoder {
    private val ESC_INIT = byteArrayOf(0x1B, 0x40)
    private val ALIGN_LEFT = byteArrayOf(0x1B, 0x61, 0x00)
    private val ALIGN_CENTER = byteArrayOf(0x1B, 0x61, 0x01)
    private val BOLD_ON = byteArrayOf(0x1B, 0x45, 0x01)
    private val BOLD_OFF = byteArrayOf(0x1B, 0x45, 0x00)
    private val FEED_AND_PARTIAL_CUT = byteArrayOf(0x0A, 0x0A, 0x0A, 0x1D, 0x56, 0x42, 0x00)

    fun encodeReceipt(
        shopName: String,
        shopPhone: String,
        receiptHeader: String,
        receiptFooter: String,
        bill: DemoBill,
        customer: DemoCustomer?,
        paperWidth: ThermalPaperWidth = ThermalPaperWidth.MM58,
    ): ByteArray {
        val width = paperWidth.charsPerLine
        val divider = "-".repeat(width)
        val out = ByteArrayOutputStream()

        out.write(ESC_INIT)
        out.write(ALIGN_CENTER)
        out.write(BOLD_ON)
        writeWrappedLines(out, shopName.ifBlank { "RetailPOS" }, width)
        out.write(BOLD_OFF)

        if (shopPhone.isNotBlank()) {
            writeWrappedLines(out, "Ph: ${shopPhone.trim()}", width)
        }
        if (receiptHeader.isNotBlank()) {
            writeWrappedLines(out, receiptHeader.trim(), width)
        }

        out.write(ALIGN_LEFT)
        writeAsciiLine(out, divider)
        writeWrappedLines(out, "Bill: ${bill.number}  ${bill.dateLabel} ${bill.timeLabel}", width)
        if (customer != null) {
            writeWrappedLines(out, "Cust: ${customer.name} (${customer.phone})", width)
        }
        writeAsciiLine(out, divider)

        bill.lines.forEach { line ->
            writeWrappedLines(out, line.name, width)
            val lineTotal = RetailMoney.lineTotalPaise(line.unitPricePaise, line.quantity)
            val qtyPart = "  ${quantityLabel(line.quantity)} ${line.unit} x ${formatRs(line.unitPricePaise)}"
            val totalPart = formatRs(lineTotal)
            writeAsciiLine(out, formatLeftRight(qtyPart, totalPart, width))
        }

        writeAsciiLine(out, divider)
        if (bill.discountPaise > 0L) {
            writeAsciiLine(out, formatLeftRight("Discount", "-${formatRs(bill.discountPaise)}", width))
        }
        out.write(BOLD_ON)
        writeAsciiLine(out, formatLeftRight("TOTAL", formatRs(bill.totalPaise), width))
        out.write(BOLD_OFF)
        writeAsciiLine(out, formatLeftRight("Payment", bill.method, width))

        if (receiptFooter.isNotBlank()) {
            writeAsciiLine(out, divider)
            out.write(ALIGN_CENTER)
            writeWrappedLines(out, receiptFooter.trim(), width)
        }

        out.write(ALIGN_LEFT)
        out.write(FEED_AND_PARTIAL_CUT)
        return out.toByteArray()
    }

    fun encodeTestPrint(
        shopName: String,
        paperWidth: ThermalPaperWidth = ThermalPaperWidth.MM58,
    ): ByteArray {
        val width = paperWidth.charsPerLine
        val divider = "-".repeat(width)
        val out = ByteArrayOutputStream()

        out.write(ESC_INIT)
        out.write(ALIGN_CENTER)
        out.write(BOLD_ON)
        writeWrappedLines(out, shopName.ifBlank { "RetailPOS" }, width)
        out.write(BOLD_OFF)
        writeWrappedLines(out, "THERMAL PRINTER TEST (${paperWidth.mm}mm)", width)

        out.write(ALIGN_LEFT)
        writeAsciiLine(out, divider)
        writeAsciiLine(out, formatLeftRight("Paper Width", "${paperWidth.mm}mm", width))
        writeAsciiLine(out, formatLeftRight("Line Width", "$width chars", width))
        writeAsciiLine(out, formatLeftRight("Sample Amount", formatRs(123450L), width))
        writeAsciiLine(out, formatLeftRight("Status", "OK", width))
        writeAsciiLine(out, divider)

        out.write(FEED_AND_PARTIAL_CUT)
        return out.toByteArray()
    }

    internal fun formatRs(paise: Long): String {
        val sign = if (paise < 0L) "-" else ""
        val absPaise = if (paise == Long.MIN_VALUE) Long.MAX_VALUE else abs(paise)
        val bd = BigDecimal.valueOf(absPaise, 2)
        val amount = if (absPaise % 100L == 0L) {
            bd.setScale(0).toPlainString()
        } else {
            bd.setScale(2).toPlainString()
        }
        return "${sign}Rs.$amount"
    }

    internal fun sanitizeAscii(input: String): String {
        if (input.isEmpty()) return ""
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                '₹' -> sb.append("Rs.")
                '—', '–', '−' -> sb.append('-')
                '·' -> sb.append('.')
                '×' -> sb.append('x')
                '“', '”' -> sb.append('"')
                '‘', '’' -> sb.append('\'')
                '\r', '\n', '\t' -> sb.append(' ')
                else -> if (ch.code in 0x20..0x7E) sb.append(ch) else sb.append(' ')
            }
        }
        return sb.toString().replace(Regex(" {2,}"), " ").trimEnd()
    }

    internal fun wrapLine(text: String, maxChars: Int): List<String> {
        val clean = sanitizeAscii(text).trim()
        if (clean.isEmpty()) return emptyList()
        if (clean.length <= maxChars) return listOf(clean)

        val lines = mutableListOf<String>()
        var remaining = clean
        while (remaining.length > maxChars) {
            val splitAt = remaining.lastIndexOf(' ', startIndex = maxChars)
            if (splitAt > 0) {
                lines.add(remaining.substring(0, splitAt).trimEnd())
                remaining = remaining.substring(splitAt + 1).trimStart()
            } else {
                lines.add(remaining.substring(0, maxChars))
                remaining = remaining.substring(maxChars).trimStart()
            }
        }
        if (remaining.isNotEmpty()) {
            lines.add(remaining)
        }
        return lines
    }

    internal fun formatLeftRight(left: String, right: String, maxChars: Int): String {
        val cleanRight = sanitizeAscii(right).trim().take(maxChars)
        val cleanLeft = sanitizeAscii(left)
        val maxLeft = (maxChars - cleanRight.length - 1).coerceAtLeast(0)
        val truncatedLeft = if (cleanLeft.length > maxLeft) {
            cleanLeft.take(maxLeft).trimEnd()
        } else {
            cleanLeft
        }
        val spaces = (maxChars - truncatedLeft.length - cleanRight.length).coerceAtLeast(1)
        val combined = truncatedLeft + " ".repeat(spaces) + cleanRight
        return combined.take(maxChars)
    }

    private fun writeWrappedLines(out: ByteArrayOutputStream, text: String, maxChars: Int) {
        val lines = wrapLine(text, maxChars)
        if (lines.isEmpty()) return
        lines.forEach { writeAsciiLine(out, it) }
    }

    private fun writeAsciiLine(out: ByteArrayOutputStream, asciiLine: String) {
        val bytes = asciiLine.toByteArray(Charsets.US_ASCII)
        out.write(bytes)
        out.write(0x0A)
    }
}
